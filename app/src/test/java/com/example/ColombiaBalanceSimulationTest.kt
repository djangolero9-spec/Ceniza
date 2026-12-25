package com.example

import com.example.data.local.ColombiaCampaign
import com.example.data.model.BattleCard
import com.example.data.model.BattlePhase
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.EquipmentCard
import com.example.data.model.GameMode
import com.example.data.model.LoadoutConfig
import com.example.data.model.PerkCard
import com.example.data.model.SectorData
import com.example.data.model.Vec2
import com.example.game.engine.EntityPool
import com.example.game.engine.SimulationEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Simulación de balance completa v7.0 para las 6 ciudades de "Liberar Colombia":
 * Bucaramanga, Cúcuta, Barranquilla, Cali, Medellín y Bogotá.
 */
class ColombiaBalanceSimulationTest {

    private enum class Playstyle(val label: String) {
        GARRISON_TURRET("Guarn+Torreta"),
        SNIPER_SUPPLY("Sniper+Sumin."),
        ARTILLERY_AIR("Mortero+AC130"),
        PASSIVE("Pasivo")
    }

    private data class SimReport(
        val city: String,
        val buildingsCount: Int,
        val horde1to10: Int,
        val style: Playstyle,
        val startBudget: Int,
        val endBudget: Int,
        val endPhase: BattlePhase,
        val savedCivs: Int,
        val totalCivs: Int,
        val realKills: Int,
        val destroyedBuildings: Int,
        val movedRatio: Float,
        val elapsedSec: Int
    )

    @Test
    fun simulateAllSixColombianCitiesAcrossFourDeckStrategies() {
        val allCities = ColombiaCampaign.cities
        val reports = mutableListOf<SimReport>()

        for (city in allCities) {
            assertTrue("${city.name}: mapa debe ser 4800m", city.worldSize == 4800f)
            assertTrue("${city.name}: debe tener al menos 120 edificios (${city.buildings.size})", city.buildings.size >= 120)
            for (style in Playstyle.entries) {
                reports.add(runSimulation(city, style))
            }
        }

        val signatures = allCities.map {
            "${it.roads.size}_${it.buildings.size}_${it.waterBodies.size}_${it.roads.firstOrNull()?.points?.firstOrNull()}"
        }.toSet()
        assertTrue("Las 6 ciudades offline deben ser geométricamente distintas", signatures.size == allCities.size)

        println("=== SIMULACIÓN v7.0 · 6 CIUDADES COLOMBIA (4800m · MAZO DE CARTAS) ===")
        println(
            String.format(
                "%-13s %4s %7s %-15s %6s %6s %-10s %9s %9s %4s %5s",
                "CIUDAD", "EDIF", "HORDA", "ESTRATEGIA", "INIC$", "FIN$", "FASE", "SALVADOS", "BAJAS", "DERR", "MOV%"
            )
        )
        for (r in reports) {
            println(
                String.format(
                    "%-13s %4d %7d %-15s %6d %6d %-10s %4d/%-4d %9d %4d %4.0f%%",
                    r.city,
                    r.buildingsCount,
                    r.horde1to10,
                    r.style.label,
                    r.startBudget,
                    r.endBudget,
                    r.endPhase.name,
                    r.savedCivs,
                    r.totalCivs,
                    r.realKills,
                    r.destroyedBuildings,
                    r.movedRatio * 100f
                )
            )
        }

        for (city in allCities) {
            val cityReports = reports.filter { it.city == city.name }
            val passive = cityReports.first { it.style == Playstyle.PASSIVE }
            val bestActiveKills = cityReports.filter { it.style != Playstyle.PASSIVE }.maxOf { it.realKills }

            assertTrue("${city.name}: presupuesto inicial >= 2500", passive.startBudget >= 2500)
            assertTrue(
                "${city.name}: estrategias activas ($bestActiveKills) deben superar ampliamente al estilo pasivo (${passive.realKills})",
                bestActiveKills > passive.realKills
            )
            for (r in cityReports) {
                assertFalse(r.endPhase == BattlePhase.PLANNING)
                assertTrue("${r.city}/${r.style}: entre 700 y 1400 civiles iniciales (${r.totalCivs})", r.totalCivs in 700..1400)
                assertTrue("${r.city}/${r.style}: economía sin inflación extrema (${r.endBudget})", r.endBudget < 8000)
            }
            val artillery = cityReports.first { it.style == Playstyle.ARTILLERY_AIR }
            assertTrue("${city.name} Mortero+AC130 debe lograr bajas reales (${artillery.realKills})", artillery.realKills > 450)
        }
    }

    private fun runSimulation(sector: SectorData, style: Playstyle): SimReport {
        val loadout = LoadoutConfig(
            equipmentDeck = listOf(
                EquipmentCard.GARRISON,
                EquipmentCard.SNIPER,
                EquipmentCard.TURRET,
                EquipmentCard.MORTAR,
                EquipmentCard.RAILGUN,
                EquipmentCard.RADIO_TOWER,
                EquipmentCard.SUPPLY_DEPOT
            ),
            battleDeck = listOf(
                BattleCard.AC130_GUNSHIP,
                BattleCard.AIRSTRIKE_B52,
                BattleCard.PARATROOPERS,
                BattleCard.SAFETY_BUS,
                BattleCard.GAS_BOMB,
                BattleCard.RALLY,
                BattleCard.THE_CURE
            ),
            perks = listOf(PerkCard.REINFORCED_CONCRETE, PerkCard.QUICK_DEPLOY, PerkCard.EXTRA_ZONES)
        )
        val engine = SimulationEngine(
            sector = sector,
            mode = GameMode.CAMPAIGN,
            difficulty = DifficultyLevel.NORMAL,
            loadout = loadout,
            initialTier = EffectiveQualityTier.MEDIUM
        )
        val startBudget = engine.budget
        val center = sector.suggestedSafeCenter
        val nearby = engine.buildingRoles.buildings
            .sortedBy { hypot(it.centerX - center.x, it.centerY - center.y) }

        when (style) {
            Playstyle.GARRISON_TURRET -> {
                nearby.getOrNull(0)?.let { engine.deployEquipment(EquipmentCard.SUPPLY_DEPOT, it.centerX, it.centerY) }
                nearby.getOrNull(1)?.let { engine.deployEquipment(EquipmentCard.RADIO_TOWER, it.centerX, it.centerY) }
                nearby.drop(2).take(5).forEach { engine.deployEquipment(EquipmentCard.GARRISON, it.centerX, it.centerY) }
                nearby.drop(7).take(4).forEach { engine.deployEquipment(EquipmentCard.TURRET, it.centerX, it.centerY) }
            }
            Playstyle.SNIPER_SUPPLY -> {
                nearby.getOrNull(0)?.let { engine.deployEquipment(EquipmentCard.SUPPLY_DEPOT, it.centerX, it.centerY) }
                nearby.getOrNull(1)?.let { engine.deployEquipment(EquipmentCard.RADIO_TOWER, it.centerX, it.centerY) }
                nearby.filter { it.heightLevel >= 2 }.take(5).ifEmpty { nearby.drop(2).take(5) }
                    .forEach { engine.deployEquipment(EquipmentCard.SNIPER, it.centerX, it.centerY) }
                nearby.drop(7).take(4).forEach { engine.deployEquipment(EquipmentCard.GARRISON, it.centerX, it.centerY) }
            }
            Playstyle.ARTILLERY_AIR -> {
                nearby.getOrNull(0)?.let { engine.deployEquipment(EquipmentCard.SUPPLY_DEPOT, it.centerX, it.centerY) }
                nearby.getOrNull(1)?.let { engine.deployEquipment(EquipmentCard.RADIO_TOWER, it.centerX, it.centerY) }
                nearby.drop(2).take(4).forEach { engine.deployEquipment(EquipmentCard.MORTAR, it.centerX, it.centerY) }
                nearby.drop(6).take(2).forEach { engine.deployEquipment(EquipmentCard.RAILGUN, it.centerX, it.centerY) }
                nearby.drop(8).take(3).forEach { engine.deployEquipment(EquipmentCard.GARRISON, it.centerX, it.centerY) }
            }
            Playstyle.PASSIVE -> {
                // Mínimo intencional
                nearby.firstOrNull()?.let { engine.deployEquipment(EquipmentCard.GARRISON, it.centerX, it.centerY) }
            }
        }

        engine.startFirstOrNextWave()

        val trackedAgents = mutableMapOf<Int, Pair<Float, Float>>()
        for (i in 0 until engine.pool.highWaterMark) {
            val st = engine.pool.state[i]
            if (st == EntityPool.STATE_EMPTY) continue
            if (EntityPool.isZombie(st) || st == EntityPool.STATE_CIVILIAN) {
                trackedAgents[i] = engine.pool.x[i] to engine.pool.y[i]
                if (trackedAgents.size >= 40) break
            }
        }

        val dt = 0.05f
        for (tick in 0 until 1200) {
            if (engine.phase == BattlePhase.VICTORY || engine.phase == BattlePhase.DEFEAT) break
            if (engine.phase == BattlePhase.INTERMISSION) engine.startFirstOrNextWave()

            if (style == Playstyle.ARTILLERY_AIR && tick == 140) {
                val target = engine.horde.threatBlips.firstOrNull()
                engine.castBattleAbility(
                    BattleCard.AC130_GUNSHIP,
                    target?.x ?: (center.x + 420f),
                    target?.y ?: center.y,
                    1f, 0f
                )
            }
            if (style == Playstyle.SNIPER_SUPPLY && tick == 200) {
                engine.castBattleAbility(BattleCard.PARATROOPERS, center.x + 260f, center.y)
            }
            if (style == Playstyle.GARRISON_TURRET && tick % 240 == 120) {
                nearby.firstOrNull { !it.isOccupied && it.id > 10 }?.let {
                    engine.deployEquipment(EquipmentCard.GARRISON, it.centerX, it.centerY)
                }
            }

            engine.step(dt)
        }

        var movedCount = 0
        for ((idx, startPos) in trackedAgents) {
            val dx = engine.pool.x[idx] - startPos.first
            val dy = engine.pool.y[idx] - startPos.second
            if (engine.pool.state[idx] == EntityPool.STATE_EMPTY || hypot(dx, dy) > 12f) movedCount++
        }
        val movedRatio = if (trackedAgents.isEmpty()) 1f else movedCount.toFloat() / trackedAgents.size

        val snap = engine.buildHudSnapshot()
        return SimReport(
            city = sector.name,
            buildingsCount = sector.buildings.size,
            horde1to10 = snap.hordeTargetTotal,
            style = style,
            startBudget = startBudget,
            endBudget = snap.budget,
            endPhase = snap.phase,
            savedCivs = snap.civiliansAlive,
            totalCivs = snap.civiliansTotal,
            realKills = snap.zombiesEliminated,
            destroyedBuildings = snap.buildingsDestroyed,
            movedRatio = movedRatio,
            elapsedSec = snap.elapsedSeconds
        )
    }
}
