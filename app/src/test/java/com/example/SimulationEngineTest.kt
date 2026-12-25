package com.example

import com.example.data.local.BundledSectors
import com.example.data.local.ColombiaCampaign
import com.example.data.model.BattleCard
import com.example.data.model.BattlePhase
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.EquipmentCard
import com.example.data.model.GameMode
import com.example.data.model.LoadoutConfig
import com.example.data.model.PerkCard
import com.example.data.model.Vec2
import com.example.game.engine.EntityPool
import com.example.game.engine.SimulationEngine
import com.example.game.engine.VehicleKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class SimulationEngineTest {

    @Test
    fun civiliansStayPhysicallyVisibleInStreetsAndSafeZones_700to1400() {
        val sector = BundledSectors.all.last() // Bogotá
        val low = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, initialTier = EffectiveQualityTier.LOW)
        val high = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, initialTier = EffectiveQualityTier.HIGH)

        assertTrue("BAJO debe tener al menos 700 civiles (${low.civiliansInitialCount})", low.civiliansInitialCount >= 700)
        assertTrue("BAJO tope 700 (${low.civiliansInitialCount})", low.civiliansInitialCount <= 700)
        assertTrue("ALTO debe soportar hasta 1400 (${high.civiliansInitialCount})", high.civiliansInitialCount in 700..1400)

        // Sembrar civiles dentro de la zona segura y verificar que NO desaparecen sino que cuentan como a salvo
        val zone = low.safeZones.zones.first()
        repeat(12) {
            low.pool.spawn(EntityPool.STATE_CIVILIAN, zone.centerX + it * 2f, zone.centerY, 45f, maxAllowed = 2100)
        }
        val beforeAlive = low.countAliveCivilians()
        low.startFirstOrNextWave()
        repeat(40) { low.step(0.05f) }
        val snap = low.buildHudSnapshot()
        assertTrue("Los civiles dentro de la zona segura deben seguir visibles", snap.civiliansSafeInZone > 0)
        assertTrue("Los civiles en zona no desaparecen silenciosamente", snap.civiliansAlive >= beforeAlive - 40)
    }

    @Test
    fun safeZoneEnforcesCoverageCapMaxZonesAndRefundInPlanning() {
        val sector = BundledSectors.all.first()
        val baseEngine = SimulationEngine(
            sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL,
            loadout = LoadoutConfig(perks = emptyList())
        )
        val perkEngine = SimulationEngine(
            sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL,
            loadout = LoadoutConfig(perks = listOf(PerkCard.EXTRA_ZONES))
        )

        assertEquals(4, baseEngine.maxSafeZonesLimit)
        assertEquals(0.29f, baseEngine.maxCoverageRatioLimit, 0.001f)
        assertEquals(5, perkEngine.maxSafeZonesLimit)
        assertEquals(0.37f, perkEngine.maxCoverageRatioLimit, 0.001f)

        // Polígono enorme (>29% del mapa) debe ser rechazado
        baseEngine.addDraftVertex(200f, 200f)
        baseEngine.addDraftVertex(3600f, 200f)
        baseEngine.addDraftVertex(3600f, 3600f)
        baseEngine.addDraftVertex(200f, 3600f)
        assertFalse("Zona gigante >29% debe rechazarse", baseEngine.commitDraftZone())
        baseEngine.clearDraftZone()

        // Trazar zona pequeña válida y luego probar reembolso completo en planificación
        val startBudget = baseEngine.budget
        val b = baseEngine.buildingRoles.buildings.first()
        assertTrue(baseEngine.deployEquipment(EquipmentCard.GARRISON, b.centerX, b.centerY))
        assertTrue(baseEngine.budget < startBudget)
        assertTrue(baseEngine.refundAllInPlanning())
        assertEquals(startBudget, baseEngine.budget)
        assertFalse(b.isOccupied)
    }

    @Test
    fun buildingUnitsOccupyBuildingsScaleNV1to3AndTurretNeverResupplies() {
        val sector = BundledSectors.all.first()
        val engine = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL)

        val sortedByArea = engine.buildingRoles.buildings.sortedBy { it.areaSqMeters }
        val smallB = sortedByArea.first()
        val bigB = sortedByArea.last()
        assertTrue(
            "Guarnición debe costar entre $15 y $270 según tamaño (${smallB.garrisonCost()} vs ${bigB.garrisonCost()})",
            smallB.garrisonCost() in 15..270 && bigB.garrisonCost() >= smallB.garrisonCost()
        )

        // Guarnición NV1 -> NV2 (3x cargador) -> NV3
        assertTrue(engine.deployEquipment(EquipmentCard.GARRISON, smallB.centerX, smallB.centerY))
        val nv1Mag = smallB.maxAmmo
        assertTrue(engine.upgradeBuilding(smallB.id))
        assertEquals(2, smallB.upgradeLevel)
        assertEquals(nv1Mag * 3f, smallB.maxAmmo, 0.5f)
        assertTrue(engine.upgradeBuilding(smallB.id))
        assertEquals(3, smallB.upgradeLevel)

        // Suministros cerca + Torreta + Mortero: Mortero sí recarga, Torreta NUNCA recarga
        val nearBldgs = engine.buildingRoles.buildings
            .filter { !it.isOccupied }
            .sortedBy { hypot(it.centerX - smallB.centerX, it.centerY - smallB.centerY) }
        val supplyB = nearBldgs[0]
        val turretB = nearBldgs[1]
        val mortarB = nearBldgs[2]

        assertTrue(engine.deployEquipment(EquipmentCard.SUPPLY_DEPOT, supplyB.centerX, supplyB.centerY))
        assertTrue(engine.deployEquipment(EquipmentCard.TURRET, turretB.centerX, turretB.centerY))
        assertTrue(engine.deployEquipment(EquipmentCard.MORTAR, mortarB.centerX, mortarB.centerY))

        assertFalse("Torreta no debe poder reabastecerse", turretB.canResupply)
        assertTrue("Mortero sí debe poder reabastecerse", mortarB.canResupply)

        turretB.ammo = 0f
        mortarB.ammo = 0f
        engine.startFirstOrNextWave()
        repeat(80) { engine.step(0.08f) }

        assertEquals("Torreta sin munición debe permanecer en 0 incluso junto a Suministros", 0f, turretB.ammo, 0.01f)
        assertTrue("Mortero cerca de Suministros debe recuperar munición (${mortarB.ammo})", mortarB.ammo > 1f)
    }

    @Test
    fun allSixteenEquipmentCardsAndHeightSniperWorkCleanly() {
        val riverSector = ColombiaCampaign.cities.first { it.hasWater } // Cúcuta
        val engine = SimulationEngine(riverSector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL)

        // Verificar bono de altura del Francotirador
        val lowB = engine.buildingRoles.buildings.firstOrNull { it.heightLevel == 1 } ?: engine.buildingRoles.buildings[0]
        val tallB = engine.buildingRoles.buildings.firstOrNull { it.heightLevel >= 2 && it.id != lowB.id } ?: engine.buildingRoles.buildings[1]
        assertTrue(engine.deployEquipment(EquipmentCard.SNIPER, lowB.centerX, lowB.centerY))
        assertTrue(engine.deployEquipment(EquipmentCard.SNIPER, tallB.centerX, tallB.centerY))
        if (tallB.heightLevel > lowB.heightLevel) {
            assertTrue("Edificio más alto debe dar más alcance al Francotirador", tallB.effectiveRange() > lowB.effectiveRange())
        }

        // Probar el resto de tarjetas de edificio (FIRE_MORTAR, FLAMETHROWER, MLRS, RAILGUN, RADIO_TOWER)
        val freeB = engine.buildingRoles.buildings.filter { !it.isOccupied }
        val buildingCards = listOf(
            EquipmentCard.FIRE_MORTAR, EquipmentCard.FLAMETHROWER,
            EquipmentCard.MLRS, EquipmentCard.RAILGUN, EquipmentCard.RADIO_TOWER
        )
        buildingCards.forEachIndexed { idx, card ->
            val b = freeB[idx]
            assertTrue("Debe desplegar ${card.title}", engine.deployEquipment(card, b.centerX, b.centerY))
        }

        // Probar cartas de calle y agua (MINEFIELD, CHEM_MINE, BARRIER, HOWITZER, TANK, BATTLESHIP)
        val street = engine.world.findNearestWalkable(2400f, 2400f)
        assertTrue(engine.deployEquipment(EquipmentCard.MINEFIELD, street.x, street.y))
        assertTrue(engine.deployEquipment(EquipmentCard.CHEM_MINE, street.x + 65f, street.y))
        assertTrue(engine.deployEquipment(EquipmentCard.BARRIER, street.x - 65f, street.y))
        assertTrue(engine.deployEquipment(EquipmentCard.HOWITZER, street.x, street.y + 65f))
        assertTrue(engine.deployEquipment(EquipmentCard.TANK, street.x, street.y - 65f))

        val riverPt = riverSector.waterBodies.first().points.first()
        assertTrue(engine.deployEquipment(EquipmentCard.BATTLESHIP, riverPt.x, riverPt.y))
        assertTrue(engine.vehicles.vehicles.any { it.kind == VehicleKind.TANK })
        assertTrue(engine.vehicles.vehicles.any { it.kind == VehicleKind.BATTLESHIP })

        // Sembrar zombis alrededor para que Railgun, Flamer, Mina Química y Obús disparen
        repeat(16) {
            engine.pool.spawn(EntityPool.STATE_ZOMBIE_BRUTE, street.x + 65f, street.y + 10f, 220f, maxAllowed = 2500)
        }
        engine.startFirstOrNextWave()
        repeat(60) { engine.step(0.06f) }
        assertTrue("La mina química o fuego debe dejar efectos activos o causar bajas", engine.zombiesKilledTotal > 0 || engine.hazards.gasClouds.isNotEmpty())
    }

    @Test
    fun allBattleCardsAc130SafetyB52DemolitionCureAndSafetyBusWork() {
        val riverSector = ColombiaCampaign.cities.first { it.hasWater }
        val engine = SimulationEngine(
            riverSector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL,
            loadout = LoadoutConfig(perks = listOf(PerkCard.WEAK_BRIDGES, PerkCard.QUICK_DEPLOY, PerkCard.HOTTER_FIRE))
        )

        // Ventaja Puentes Débiles: puentes inician al 28% HP
        val bridge = engine.world.bridges.first()
        assertTrue("Puentes débiles deben iniciar cerca del 28% (${bridge.hp}/${bridge.maxHp})", bridge.hp <= bridge.maxHp * 0.30f)

        // Construir zona y edificios cerca para probar que AC-130 NO daña muros/edificios/civiles aliados
        val zone = engine.safeZones.zones.first()
        val wallBefore = engine.safeZones.walls.first().hp
        val allyBldg = engine.buildingRoles.buildings.minBy { hypot(it.centerX - zone.centerX, it.centerY - zone.centerY) }
        val allyHpBefore = allyBldg.hp

        // Damos PH suficientes lanzando oleadas intermedias o probando varias habilidades secuencialmente
        engine.startFirstOrNextWave()
        repeat(15) {
            engine.pool.spawn(EntityPool.STATE_ZOMBIE, zone.centerX + 20f, zone.centerY, 120f, maxAllowed = 2500)
        }

        assertTrue(engine.castBattleAbility(BattleCard.AC130_GUNSHIP, zone.centerX, zone.centerY, 1f, 0f))
        repeat(120) { engine.step(0.06f) }

        assertEquals("AC-130 no debe dañar muros aliados", wallBefore, engine.safeZones.walls.first().hp, 0.5f)
        assertEquals("AC-130 no debe dañar edificios aliados", allyHpBefore, allyBldg.hp, 0.5f)

        // Demolición controlada sobre puente lo destruye
        assertFalse(bridge.destroyed)
        // Avanzar a ola 2 para ganar +2 PH
        engine.forceClearWaveForTest()
        assertEquals(BattlePhase.INTERMISSION, engine.phase)
        engine.startFirstOrNextWave()
        assertTrue(engine.castBattleAbility(BattleCard.CONTROLLED_DEMO, bridge.x, bridge.y))
        repeat(25) { engine.step(0.05f) }
        assertTrue("Demolición controlada debe destruir el puente", bridge.destroyed)

        // Avanzar a ola 3 para ganar +2 PH y probar La Cura + Autobús Seguro + B-52
        engine.forceClearWaveForTest()
        engine.startFirstOrNextWave()
        val cureCenter = engine.world.findNearestWalkable(2600f, 2600f)
        repeat(20) {
            engine.pool.spawn(EntityPool.STATE_ZOMBIE, cureCenter.x + it * 2f, cureCenter.y, 120f, maxAllowed = 2500)
        }
        val civBeforeCure = engine.countAliveCivilians()
        assertTrue(engine.castBattleAbility(BattleCard.THE_CURE, cureCenter.x, cureCenter.y))
        repeat(35) { engine.step(0.05f) }
        assertTrue("La Cura debe revertir zombis en civiles vivos", engine.countAliveCivilians() > civBeforeCure)

        // Autobús Seguro y Paracaidistas
        engine.forceClearWaveForTest()
        engine.startFirstOrNextWave()
        assertTrue(engine.castBattleAbility(BattleCard.SAFETY_BUS, cureCenter.x, cureCenter.y))
        assertTrue(engine.castBattleAbility(BattleCard.PARATROOPERS, cureCenter.x + 80f, cureCenter.y))
        repeat(90) { engine.step(0.06f) }
        assertTrue(engine.vehicles.vehicles.any { it.kind == VehicleKind.SAFETY_BUS })

        // B-52 sobre edificio sí demuele edificios
        engine.forceClearWaveForTest()
        if (engine.phase == BattlePhase.VICTORY) return
        val demoB = engine.buildingRoles.buildings.last { !it.isDestroyed }
        // En supervivencia o si quedan olas, B-52 también funciona; probemos en una partida fresca dedicada para B-52 y otras cartas
        val b52Engine = SimulationEngine(riverSector, GameMode.SURVIVAL, DifficultyLevel.NORMAL)
        b52Engine.startFirstOrNextWave()
        assertTrue(b52Engine.castBattleAbility(BattleCard.AIRSTRIKE_B52, demoB.centerX, demoB.centerY, 1f, 0f))
        assertTrue(b52Engine.castBattleAbility(BattleCard.GAS_BOMB, demoB.centerX + 120f, demoB.centerY))
        b52Engine.step(0.05f)
        assertTrue("Deben haber llamadas pendientes", b52Engine.hazards.pendingCalls.isNotEmpty())
        repeat(160) { b52Engine.step(0.05f) }
        assertTrue("B-52 debe derribar edificios bajo su línea", b52Engine.buildingRoles.destroyedCount() >= 1)
        assertTrue("Bomba de Gas debe dejar nube tóxica", b52Engine.hazards.gasClouds.isNotEmpty())

        // Probar el resto de tarjetas de batalla en partidas de supervivencia
        val extraEngine = SimulationEngine(riverSector, GameMode.SURVIVAL, DifficultyLevel.NORMAL)
        extraEngine.startFirstOrNextWave()
        assertTrue(extraEngine.castBattleAbility(BattleCard.HELI_HUNTER, 2400f, 2400f))
        assertTrue(extraEngine.castBattleAbility(BattleCard.APC_ARMORED, streetOrCenter(extraEngine).x, streetOrCenter(extraEngine).y))
        assertTrue(extraEngine.castBattleAbility(BattleCard.RALLY, zone.centerX, zone.centerY))
        assertTrue(extraEngine.castBattleAbility(BattleCard.CALL_TO_ARMS, zone.centerX, zone.centerY))
        assertTrue(extraEngine.castBattleAbility(BattleCard.NAPALM_STRIKE, 2400f, 2400f, 1f, 0f))
        assertTrue(extraEngine.castBattleAbility(BattleCard.SEARCH_DESTROY, zone.centerX, zone.centerY))
        repeat(90) { extraEngine.step(0.05f) }
        assertTrue(extraEngine.vehicles.helicopters.any { it.active } || extraEngine.hazards.firePools.isNotEmpty())
        assertNotNull(extraEngine.buildHudSnapshot())
    }

    private fun streetOrCenter(engine: SimulationEngine): Vec2 =
        engine.world.findNearestWalkable(engine.sector.suggestedSafeCenter.x, engine.sector.suggestedSafeCenter.y)
}
