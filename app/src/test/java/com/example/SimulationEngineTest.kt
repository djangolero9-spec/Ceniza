package com.example

import com.example.data.local.BundledSectors
import com.example.data.local.ColombiaCampaign
import com.example.data.model.BattlePhase
import com.example.data.model.BuildingRole
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.ForceType
import com.example.data.model.GameMode
import com.example.data.model.StructureType
import com.example.data.model.TroopType
import com.example.data.model.Vec2
import com.example.game.engine.EntityPool
import com.example.game.engine.SimulationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulationEngineTest {

    @Test
    fun qualityTiersRespectCivilianCaps() {
        val sector = BundledSectors.all.last()
        val low = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.LOW)
        val high = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.HIGH)

        assertTrue(low.snapshot().civiliansTotal <= 280)
        assertTrue(high.snapshot().civiliansTotal >= low.snapshot().civiliansTotal)
    }

    @Test
    fun polygonSafeZoneCapturesBuildingsAndUsesOnlyThreeFunctionalRoles() {
        val roles = BuildingRole.entries.toSet()
        assertEquals(
            setOf(BuildingRole.NONE, BuildingRole.RADIO_TOWER, BuildingRole.SUPPLY_DEPOT, BuildingRole.SHELTER),
            roles
        )

        val sector = BundledSectors.all.first() // Bucaramanga
        val engine = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.MEDIUM)
        val startBudget = engine.budget

        val center = sector.suggestedSafeCenter
        val bldgsNear = engine.buildingRoles.buildings
            .sortedBy { (it.centerX - center.x) * (it.centerX - center.x) + (it.centerY - center.y) * (it.centerY - center.y) }
            .take(4)
        val minX = bldgsNear.minOf { it.centerX } - 160f
        val maxX = bldgsNear.maxOf { it.centerX } + 160f
        val minY = bldgsNear.minOf { it.centerY } - 160f
        val maxY = bldgsNear.maxOf { it.centerY } + 160f

        val vertices = listOf(
            Vec2(minX.coerceAtLeast(40f), minY.coerceAtLeast(40f)),
            Vec2(maxX.coerceAtMost(3560f), minY.coerceAtLeast(40f)),
            Vec2(maxX.coerceAtMost(3560f), maxY.coerceAtMost(3560f)),
            Vec2(minX.coerceAtLeast(40f), maxY.coerceAtMost(3560f))
        )

        assertTrue(engine.closePolygonSafeZone(vertices))
        assertTrue(engine.budget < startBudget)
        assertEquals(1, engine.safeZones.zones.size)
        assertTrue(engine.safeZones.walls.isNotEmpty())
        val capturedList = engine.buildingRoles.buildings.filter { it.isCaptured }
        assertTrue(capturedList.isNotEmpty())

        val first = capturedList[0]
        assertTrue(engine.assignBuildingRole(first.id, BuildingRole.RADIO_TOWER))
        assertEquals(BuildingRole.RADIO_TOWER, first.role)
        assertEquals(1, engine.buildingRoles.activeRadioCount())

        if (capturedList.size >= 2) {
            assertTrue(engine.assignBuildingRole(capturedList[1].id, BuildingRole.SHELTER))
            assertEquals(BuildingRole.SHELTER, capturedList[1].role)
            assertEquals(1, engine.buildingRoles.activeShelterCount())
        }
        if (capturedList.size >= 3) {
            assertTrue(engine.assignBuildingRole(capturedList[2].id, BuildingRole.SUPPLY_DEPOT))
            assertEquals(BuildingRole.SUPPLY_DEPOT, capturedList[2].role)
            assertEquals(1, engine.buildingRoles.activeSupplyCount())
        }

        val wallMid = engine.safeZones.walls.first()
        val beforeGates = engine.snapshot().gatesTotalCount
        assertTrue(engine.placeGate(wallMid.midX, wallMid.midY))
        assertTrue(engine.snapshot().gatesTotalCount >= beforeGates)

        // Colapso real al invadir la zona segura con zombis
        val zone = engine.safeZones.zones.first()
        repeat(20) {
            engine.pool.spawn(EntityPool.STATE_ZOMBIE, zone.centerX, zone.centerY, 100f, maxAllowed = 2400)
        }
        repeat(40) {
            engine.safeZones.stepZoneCollapse(0.4f, engine.pool)
        }
        assertTrue(zone.fallen)
        engine.buildingRoles.syncZoneCaptures(engine.safeZones)
        assertFalse(first.isCaptured)
        assertEquals(BuildingRole.NONE, first.role)
    }

    @Test
    fun soldiersDeployDirectlyOnRooftopsAndVehiclesStayOnGround() {
        val sector = BundledSectors.all.first()
        val engine = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.MEDIUM)

        val targetBldg = engine.buildingRoles.buildings.first()
        val roofX = targetBldg.centerX
        val roofY = targetBldg.centerY
        val ground = engine.world.findNearestWalkable(roofX + 180f, roofY)

        // En v5.0 los soldados pueden desplegarse directamente en azotea o suelo sin Cuartel
        assertTrue(engine.deployTroop(TroopType.SOLDIER, roofX, roofY))
        assertTrue(engine.deployTroop(TroopType.SOLDIER, ground.x, ground.y))

        // Francotirador solo en azotea; Policía en ambas
        assertFalse(engine.deployTroop(TroopType.ROOFTOP_SNIPER, ground.x, ground.y))
        assertTrue(engine.deployTroop(TroopType.ROOFTOP_SNIPER, roofX + 3f, roofY + 3f))
        assertTrue(engine.deployTroop(TroopType.POLICE, roofX - 3f, roofY - 3f))
        assertTrue(engine.deployTroop(TroopType.POLICE, ground.x + 12f, ground.y))

        // Defensas y tanques prohibidos sobre edificios
        assertFalse(engine.placeStructure(StructureType.HOWITZER, roofX, roofY))
        assertTrue(engine.placeStructure(StructureType.HOWITZER, ground.x, ground.y))
        assertFalse(engine.deployForce(ForceType.TANK, roofX, roofY))
        val tankSpot = engine.world.findNearestWalkable(ground.x + 55f, ground.y)
        assertTrue(engine.deployForce(ForceType.TANK, tankSpot.x, tankSpot.y))
    }

    @Test
    fun supplyDepotReloadsAmmoAndEmptyTroopsAndTanksSeekDepot() {
        val sector = BundledSectors.all.first()
        val engine = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.MEDIUM)
        val center = sector.suggestedSafeCenter

        val bldgs = engine.buildingRoles.buildings
            .sortedBy { (it.centerX - center.x) * (it.centerX - center.x) + (it.centerY - center.y) * (it.centerY - center.y) }
            .take(3)
        val minX = (bldgs.minOf { it.centerX } - 160f).coerceAtLeast(40f)
        val maxX = (bldgs.maxOf { it.centerX } + 160f).coerceAtMost(3560f)
        val minY = (bldgs.minOf { it.centerY } - 160f).coerceAtLeast(40f)
        val maxY = (bldgs.maxOf { it.centerY } + 160f).coerceAtMost(3560f)
        assertTrue(
            engine.closePolygonSafeZone(
                listOf(Vec2(minX, minY), Vec2(maxX, minY), Vec2(maxX, maxY), Vec2(minX, maxY))
            )
        )
        val depot = engine.buildingRoles.buildings.first { it.isCaptured }
        assertTrue(engine.assignBuildingRole(depot.id, BuildingRole.SUPPLY_DEPOT))

        // Torreta dentro del rango de Suministros recarga automáticamente
        val turretSpot = engine.world.findNearestWalkable(depot.centerX + 90f, depot.centerY)
        assertTrue(engine.placeStructure(StructureType.TURRET, turretSpot.x, turretSpot.y))
        val turret = engine.structures.first()
        turret.ammo = 0f

        // Soldado y tanque fuera de munición FUERA del rango (720m) deben desplazarse hacia el depósito
        val farSpot = engine.world.findNearestWalkable(depot.centerX + 860f, depot.centerY)
        assertTrue(engine.deployTroop(TroopType.SOLDIER, farSpot.x, farSpot.y))
        var soldierIdx = -1
        for (i in 0 until engine.pool.capacity) {
            if (engine.pool.state[i] == EntityPool.STATE_SOLDIER) {
                soldierIdx = i
                engine.pool.ammo[i] = 0f
                break
            }
        }
        assertTrue(soldierIdx >= 0)
        val tankSpot = engine.world.findNearestWalkable(depot.centerX + 900f, depot.centerY + 40f)
        assertTrue(engine.deployForce(ForceType.TANK, tankSpot.x, tankSpot.y))
        val tank = engine.vehiclesAir.vehicles.first()
        tank.ammo = 0f

        val startSoldierDist = kotlin.math.hypot(engine.pool.x[soldierIdx] - depot.centerX, engine.pool.y[soldierIdx] - depot.centerY)
        val startTankDist = kotlin.math.hypot(tank.x - depot.centerX, tank.y - depot.centerY)

        assertTrue(engine.snapshot().outOfAmmoCount >= 2)
        engine.startOperation()
        repeat(50) { engine.step(0.05f) }

        val endSoldierDist = kotlin.math.hypot(engine.pool.x[soldierIdx] - depot.centerX, engine.pool.y[soldierIdx] - depot.centerY)
        val endTankDist = kotlin.math.hypot(tank.x - depot.centerX, tank.y - depot.centerY)

        assertTrue("Torreta en rango debe recargar (${turret.ammo})", turret.ammo > 5f)
        assertTrue("Soldado sin munición debe acercarse al depósito ($startSoldierDist -> $endSoldierDist)", endSoldierDist < startSoldierDist - 60f)
        assertTrue("Tanque sin munición debe acercarse al depósito ($startTankDist -> $endTankDist)", endTankDist < startTankDist - 40f)
    }

    @Test
    fun zombieBreachesRooftopDoorAndEliminatesDefender() {
        val sector = BundledSectors.all.first()
        val engine = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.MEDIUM)

        val bldg = engine.buildingRoles.buildings.first()
        assertTrue(engine.deployTroop(TroopType.ROOFTOP_SNIPER, bldg.centerX, bldg.centerY))
        assertEquals(1, engine.rooftopUnits.count { it.buildingId == bldg.id })

        val spawnPt = engine.world.findNearestWalkable(bldg.centerX + 55f, bldg.centerY)
        repeat(16) {
            engine.pool.spawn(EntityPool.STATE_ZOMBIE_BRUTE, spawnPt.x, spawnPt.y, 490f, maxAllowed = 2400)
        }
        val initialDoorHp = bldg.doorHp
        engine.startOperation()
        repeat(80) { engine.step(0.08f) }

        assertTrue("Zombis deben dañar la puerta de la azotea ($initialDoorHp -> ${bldg.doorHp})", bldg.doorHp < initialDoorHp)
        assertTrue("Puerta debe vulnerarse bajo asedio fuerte", bldg.doorBreached)
    }

    @Test
    fun manualIntermissionWaitsUntilStartNextZoneNow() {
        val sector = BundledSectors.all.first()
        val engine = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.MEDIUM)
        engine.startOperation()
        assertEquals(BattlePhase.ACTIVE, engine.phase)

        // Limpiar oleada actual para disparar transición real a INTERMISSION
        engine.horde.clearPendingForWaveCheck()
        for (i in 0 until engine.pool.capacity) {
            if (EntityPool.isZombie(engine.pool.state[i])) engine.pool.state[i] = EntityPool.STATE_EMPTY
        }
        engine.step(0.05f)
        assertEquals("Al limpiar la oleada debe entrar en INTERMISSION manual", BattlePhase.INTERMISSION, engine.phase)

        repeat(120) { engine.step(0.1f) }
        assertEquals("INTERMISSION no debe avanzar por temporizador", BattlePhase.INTERMISSION, engine.phase)

        engine.startNextZoneNow()
        assertEquals(BattlePhase.ACTIVE, engine.phase)
        assertEquals(2, engine.horde.currentWave)
    }

    @Test
    fun civiliansRequireShelterAndRadioBeforeSheltering() {
        val sector = BundledSectors.all.first()
        val engine = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.MEDIUM)
        val center = sector.suggestedSafeCenter
        val bldgs = engine.buildingRoles.buildings
            .sortedBy { (it.centerX - center.x) * (it.centerX - center.x) + (it.centerY - center.y) * (it.centerY - center.y) }
            .take(3)
        val minX = (bldgs.minOf { it.centerX } - 160f).coerceAtLeast(40f)
        val maxX = (bldgs.maxOf { it.centerX } + 160f).coerceAtMost(3560f)
        val minY = (bldgs.minOf { it.centerY } - 160f).coerceAtLeast(40f)
        val maxY = (bldgs.maxOf { it.centerY } + 160f).coerceAtMost(3560f)
        assertTrue(engine.closePolygonSafeZone(listOf(Vec2(minX, minY), Vec2(maxX, minY), Vec2(maxX, maxY), Vec2(minX, maxY))))

        // Sin Refugio ni Radio: ningún civil entra a refugio aunque se acerque
        engine.startOperation()
        repeat(60) { engine.step(0.05f) }
        assertEquals("Sin Refugio asignado, nadie debe aparecer refugiado", 0, engine.snapshot().civiliansSheltered)

        // Asignar Radio y Refugio habilita refugio real
        val captured = engine.buildingRoles.buildings.filter { it.isCaptured }
        assertTrue(engine.assignBuildingRole(captured[0].id, BuildingRole.RADIO_TOWER))
        assertTrue(engine.assignBuildingRole(captured[1].id, BuildingRole.SHELTER))
        val zone = engine.safeZones.zones.first()
        repeat(10) {
            engine.pool.spawn(EntityPool.STATE_CIVILIAN, zone.centerX, zone.centerY, 80f, maxAllowed = 2400)
        }
        repeat(40) { engine.step(0.05f) }
        assertTrue("Con Refugio activo, los civiles dentro de la zona deben refugiarse", engine.snapshot().civiliansSheltered > 0)
    }

    @Test
    fun demolishingRealBuildingOpensWalkableShortcut() {
        val sector = BundledSectors.all.first()
        val engine = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.MEDIUM)

        val bldg = engine.buildingRoles.buildings.first()
        assertFalse(bldg.isDestroyed)
        assertTrue(engine.deployTroop(TroopType.ROOFTOP_SNIPER, bldg.centerX, bldg.centerY))
        assertTrue(engine.rooftopUnits.count { it.buildingId == bldg.id } >= 1)

        val collapsed = engine.buildingRoles.damageBuildingsInRadius(bldg.centerX, bldg.centerY, 160f, 1200f)
        assertTrue(collapsed.any { it.id == bldg.id })
        assertTrue(bldg.isDestroyed)
        engine.world.destroyBuildingArea(bldg.points)
        engine.world.rebuildFlowFields(engine.safeZones.zones.map { Vec2(it.centerX, it.centerY) }.ifEmpty { listOf(sector.suggestedSafeCenter) })

        assertTrue(engine.buildingRoles.destroyedCount() >= 1)
        assertTrue(engine.world.canPlaceGround(bldg.centerX, bldg.centerY))
    }

    @Test
    fun battleshipRequiresWaterAndAmphibiousNeverSpawnsInsideIntactBuilding() {
        val riverSector = ColombiaCampaign.cities.first { it.hasWater } // Cúcuta
        val drySector = riverSector.copy(waterBodies = emptyList())

        val wetEngine = SimulationEngine(riverSector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.MEDIUM)
        val dryEngine = SimulationEngine(drySector, GameMode.CAMPAIGN, DifficultyLevel.NORMAL, EffectiveQualityTier.MEDIUM)

        val riverPt = riverSector.waterBodies.first().points.first()
        assertTrue(wetEngine.deployForce(ForceType.BATTLESHIP, riverPt.x, riverPt.y))
        assertEquals(1, wetEngine.vehiclesAir.vehicles.size)
        assertFalse(dryEngine.deployForce(ForceType.BATTLESHIP, riverPt.x, riverPt.y))
        assertEquals(0, dryEngine.vehiclesAir.vehicles.size)

        wetEngine.world.rebuildFlowFields(listOf(riverSector.suggestedSafeCenter))
        val ampDir = wetEngine.world.sampleAmphibiousFlowDir(riverPt.x, riverPt.y)
        assertNotNull(ampDir)
        wetEngine.startOperation()
        repeat(80) { wetEngine.step(0.05f) }

        var amphInsideBldg = 0
        for (i in 0 until wetEngine.pool.capacity) {
            if (wetEngine.pool.state[i] == EntityPool.STATE_ZOMBIE_AMPHIBIOUS) {
                val ax = wetEngine.pool.x[i]
                val ay = wetEngine.pool.y[i]
                if (wetEngine.world.isBuilding(ax, ay)) amphInsideBldg++
            }
        }
        assertEquals("Ningún zombi morado debe aparecer dentro de edificios intactos", 0, amphInsideBldg)
    }

    @Test
    fun speedCycleMassiveWaveAndCarpetBombOperateCleanly() {
        val sector = ColombiaCampaign.cities[2] // Barranquilla (~1.27M → ~127.6k zombis)
        val engine = SimulationEngine(sector, GameMode.CAMPAIGN, DifficultyLevel.HARD, EffectiveQualityTier.HIGH)

        assertEquals(1, engine.speedMultiplier)
        engine.cycleSpeed()
        assertEquals(2, engine.speedMultiplier)
        engine.cycleSpeed()
        assertEquals(3, engine.speedMultiplier)
        engine.cycleSpeed()
        assertEquals(1, engine.speedMultiplier)

        val rPts = sector.roads.first().points
        val roadPt = engine.world.findNearestWalkable((rPts.first().x + rPts.last().x) * 0.5f, (rPts.first().y + rPts.last().y) * 0.5f)
        assertNotNull(engine.world.sampleFlowDir(roadPt.x, roadPt.y))
        assertEquals(
            kotlin.math.round(sector.simulatedHordeTotal * DifficultyLevel.HARD.zombieScale).toInt(),
            engine.snapshot().hordeTargetTotal
        )

        engine.startOperation()
        assertEquals(BattlePhase.ACTIVE, engine.phase)
        assertTrue(engine.deployTroop(TroopType.PARATROOPERS, 1800f, 1800f))
        assertTrue(engine.deployForce(ForceType.CARPET_BOMB, 1650f, 1800f))

        engine.applyQualityTier(EffectiveQualityTier.LOW)
        repeat(150) {
            engine.step(0.04f)
        }
        val snap = engine.snapshot()
        assertEquals(EffectiveQualityTier.LOW, engine.profile.tier)
        assertTrue(snap.elapsedSeconds >= 5)
        assertTrue(snap.zombiesTotalWave >= 300)
        assertTrue(snap.hordeTargetTotal > 100_000)
        assertTrue(snap.civiliansAlive + snap.civiliansSheltered + snap.civiliansEvacuated + snap.civiliansInBuses + snap.civiliansInfected + snap.civiliansCollateral > 0)
    }
}
