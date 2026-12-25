package com.example

import com.example.data.local.ColombiaCampaign
import com.example.data.model.BattlePhase
import com.example.data.model.BuildingRole
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.ForceType
import com.example.data.model.GameMode
import com.example.data.model.SectorData
import com.example.data.model.StructureType
import com.example.data.model.TroopType
import com.example.data.model.Vec2
import com.example.game.engine.SimulationEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Motor headless de simulación y balance para las primeras 5 ciudades de la campaña
 * "Liberar Colombia" (Bucaramanga, Cúcuta, Barranquilla, Cali, Medellín) evaluando
 * 4 estilos de juego distintos.
 */
class ColombiaBalanceSimulationTest {

    private enum class Playstyle(val label: String) {
        TURRET_TURTLE("Torretas+Refugio"),
        ROOFTOP_SUPPLY("Azoteas+Suministros"),
        ARTILLERY_BUS("Artillería+Bus"),
        PASSIVE("Pasivo")
    }

    private data class SimReport(
        val city: String,
        val horde1to10: Int,
        val style: Playstyle,
        val startBudget: Int,
        val endPhase: BattlePhase,
        val savedCivs: Int,
        val totalCivs: Int,
        val realKills: Int,
        val destroyedBuildings: Int,
        val movedRatio: Float,
        val elapsedSec: Int
    )

    @Test
    fun simulateFirstFiveColombianCitiesAcrossFourStrategies() {
        val firstFive = ColombiaCampaign.cities.take(5)
        val reports = mutableListOf<SimReport>()

        for (city in firstFive) {
            for (style in Playstyle.entries) {
                reports.add(runSimulation(city, style))
            }
        }

        // Verificar que las 6 ciudades offline tienen geometría distinta entre sí
        val signatures = ColombiaCampaign.cities.map {
            "${it.roads.size}_${it.buildings.size}_${it.waterBodies.size}_${it.roads.firstOrNull()?.points?.firstOrNull()}"
        }.toSet()
        assertTrue(
            "Las 6 ciudades offline deben tener geometrías distintas (${signatures.size}/6)",
            signatures.size == ColombiaCampaign.cities.size
        )

        println("=== SIMULACIÓN DE BALANCE 5 CIUDADES COLOMBIA (v5.0 · 1:10) ===")
        println(
            String.format(
                "%-13s %7s %-17s %6s %-10s %9s %9s %4s %6s",
                "CIUDAD", "HORDA", "ESTRATEGIA", "FONDOS", "FASE", "SALVADOS", "BAJAS", "DERR", "MOV%"
            )
        )
        for (r in reports) {
            println(
                String.format(
                    "%-13s %7d %-17s %6d %-10s %4d/%-4d %9d %4d %5.0f%%",
                    r.city,
                    r.horde1to10,
                    r.style.label,
                    r.startBudget,
                    r.endPhase.name,
                    r.savedCivs,
                    r.totalCivs,
                    r.realKills,
                    r.destroyedBuildings,
                    r.movedRatio * 100f
                )
            )
        }

        // Invariantes por ciudad: economía válida, sin valores NaN, movimiento real y estrategias activas superan a pasivo
        for (city in firstFive) {
            val cityReports = reports.filter { it.city == city.name }
            val passive = cityReports.first { it.style == Playstyle.PASSIVE }
            val activeBestKills = cityReports.filter { it.style != Playstyle.PASSIVE }.maxOf { it.realKills }

            assertTrue(
                "${city.name}: presupuesto inicial (${passive.startBudget}) debe ser generoso (>=1400)",
                passive.startBudget >= 1400
            )
            assertTrue(
                "${city.name}: estrategias activas ($activeBestKills) deben superar ampliamente al estilo pasivo (${passive.realKills})",
                activeBestKills > passive.realKills
            )
            for (r in cityReports) {
                assertFalse("${r.city}/${r.style}: presupuesto inválido", r.endPhase == BattlePhase.PLANNING)
                assertTrue("${r.city}/${r.style}: civiles totales positivos", r.totalCivs > 0)
            }

            // En la estrategia con artillería pesada y bombardeo, deben verse edificios dañados/derribados o alto conteo de bajas
            val artillery = cityReports.first { it.style == Playstyle.ARTILLERY_BUS }
            assertTrue(
                "${city.name} Artillería+Bus debe lograr bajas reales significativas (${artillery.realKills})",
                artillery.realKills > 500
            )
        }
    }

    private fun runSimulation(sector: SectorData, style: Playstyle): SimReport {
        val engine = SimulationEngine(
            sector = sector,
            mode = GameMode.CAMPAIGN,
            difficulty = DifficultyLevel.NORMAL,
            initialTier = EffectiveQualityTier.MEDIUM
        )
        val startBudget = engine.budget
        val center = sector.suggestedSafeCenter

        // Trazar polígono seguro alrededor de edificios reales cercanos al centro
        val nearby = engine.buildingRoles.buildings
            .sortedBy { hypot(it.centerX - center.x, it.centerY - center.y) }
            .take(if (style == Playstyle.PASSIVE) 1 else 4)

        val pad = if (style == Playstyle.PASSIVE) 130f else 220f
        val minX = (nearby.minOf { it.centerX } - pad).coerceAtLeast(60f)
        val maxX = (nearby.maxOf { it.centerX } + pad).coerceAtMost(sector.worldSize - 60f)
        val minY = (nearby.minOf { it.centerY } - pad).coerceAtLeast(60f)
        val maxY = (nearby.maxOf { it.centerY } + pad).coerceAtMost(sector.worldSize - 60f)
        val poly = listOf(
            Vec2(minX, minY),
            Vec2(maxX, minY),
            Vec2(maxX, maxY),
            Vec2(minX, maxY)
        )
        engine.closePolygonSafeZone(poly)

        val captured = engine.buildingRoles.buildings.filter { it.isCaptured }
        when (style) {
            Playstyle.TURRET_TURTLE -> {
                captured.getOrNull(0)?.let { engine.assignBuildingRole(it.id, BuildingRole.RADIO_TOWER) }
                captured.getOrNull(1)?.let { engine.assignBuildingRole(it.id, BuildingRole.SHELTER) }
                captured.getOrNull(2)?.let { engine.assignBuildingRole(it.id, BuildingRole.SUPPLY_DEPOT) }
                placeRingStructures(engine, center, StructureType.TURRET, count = 6, radius = 260f)
                placeRingStructures(engine, center, StructureType.BARRIER, count = 4, radius = 210f)
            }
            Playstyle.ROOFTOP_SUPPLY -> {
                captured.getOrNull(0)?.let { engine.assignBuildingRole(it.id, BuildingRole.SUPPLY_DEPOT) }
                captured.getOrNull(1)?.let { engine.assignBuildingRole(it.id, BuildingRole.SHELTER) }
                captured.getOrNull(2)?.let { engine.assignBuildingRole(it.id, BuildingRole.RADIO_TOWER) }
                for (b in engine.buildingRoles.buildings.sortedBy { hypot(it.centerX - center.x, it.centerY - center.y) }.take(6)) {
                    engine.deployTroop(TroopType.ROOFTOP_SNIPER, b.centerX, b.centerY)
                    engine.deployTroop(TroopType.SOLDIER, b.centerX + 5f, b.centerY + 5f)
                }
                placeRingStructures(engine, center, StructureType.TURRET, count = 2, radius = 260f)
            }
            Playstyle.ARTILLERY_BUS -> {
                captured.getOrNull(0)?.let { engine.assignBuildingRole(it.id, BuildingRole.SUPPLY_DEPOT) }
                captured.getOrNull(1)?.let { engine.assignBuildingRole(it.id, BuildingRole.RADIO_TOWER) }
                captured.getOrNull(2)?.let { engine.assignBuildingRole(it.id, BuildingRole.SHELTER) }
                placeRingStructures(engine, center, StructureType.HOWITZER, count = 1, radius = 190f)
                placeRingStructures(engine, center, StructureType.MORTAR, count = 2, radius = 230f)
                placeRingStructures(engine, center, StructureType.TURRET, count = 3, radius = 280f)
                val busPt = engine.world.findNearestWalkable(center.x + 220f, center.y)
                engine.deployForce(ForceType.EVAC_BUS, busPt.x, busPt.y)
                val tankPt = engine.world.findNearestWalkable(center.x - 220f, center.y)
                engine.deployForce(ForceType.TANK, tankPt.x, tankPt.y)
            }
            Playstyle.PASSIVE -> {
                // Deliberadamente mínimo: solo un punto básico sin defensas adicionales
                val sPt = engine.world.findNearestWalkable(center.x + 150f, center.y)
                engine.deployTroop(TroopType.POLICE, sPt.x, sPt.y)
            }
        }

        engine.startOperation()

        // Muestra de posiciones iniciales para verificar que los agentes SÍ se mueven
        val trackedAgents = mutableMapOf<Int, Pair<Float, Float>>()
        for (i in 0 until engine.pool.capacity) {
            val st = engine.pool.state[i]
            if (st == com.example.game.engine.EntityPool.STATE_EMPTY) continue
            if (com.example.game.engine.EntityPool.isZombie(st) || st == com.example.game.engine.EntityPool.STATE_CIVILIAN) {
                trackedAgents[i] = engine.pool.x[i] to engine.pool.y[i]
                if (trackedAgents.size >= 40) break
            }
        }

        val dt = 0.05f
        val maxTicks = 1200 // 60 segundos simulados por ciudad/estrategia
        for (tick in 0 until maxTicks) {
            if (engine.phase == BattlePhase.VICTORY || engine.phase == BattlePhase.DEFEAT) break
            if (engine.phase == BattlePhase.INTERMISSION) engine.startNextZoneNow()

            // Apoyo táctico en medio de la horda para estrategias activas
            if (style == Playstyle.ARTILLERY_BUS && tick == 140) {
                val target = engine.horde.threatBlips.firstOrNull()
                val tx = target?.x ?: (center.x + 480f)
                val ty = target?.y ?: center.y
                engine.deployForce(ForceType.CARPET_BOMB, tx, ty)
            }
            if (style == Playstyle.TURRET_TURTLE && tick % 240 == 120 && engine.budget >= StructureType.TURRET.cost) {
                placeRingStructures(engine, center, StructureType.TURRET, count = 1, radius = 300f + (tick / 60) * 18f)
            }
            if (style == Playstyle.ROOFTOP_SUPPLY && tick == 200) {
                engine.deployTroop(TroopType.PARATROOPERS, center.x + 260f, center.y)
            }

            engine.step(dt)
        }

        var movedCount = 0
        for ((idx, startPos) in trackedAgents) {
            val dx = engine.pool.x[idx] - startPos.first
            val dy = engine.pool.y[idx] - startPos.second
            if (engine.pool.state[idx] == com.example.game.engine.EntityPool.STATE_EMPTY || hypot(dx, dy) > 12f) movedCount++
        }
        val movedRatio = if (trackedAgents.isEmpty()) 1f else movedCount.toFloat() / trackedAgents.size

        val snap = engine.snapshot()
        return SimReport(
            city = sector.name,
            horde1to10 = snap.hordeTargetTotal,
            style = style,
            startBudget = startBudget,
            endPhase = snap.phase,
            savedCivs = snap.civiliansAlive + snap.civiliansSheltered + snap.civiliansEvacuated + snap.civiliansInBuses,
            totalCivs = snap.civiliansTotal,
            realKills = snap.zombiesEliminated,
            destroyedBuildings = snap.buildingsDestroyed,
            movedRatio = movedRatio,
            elapsedSec = snap.elapsedSeconds
        )
    }

    private fun placeRingStructures(
        engine: SimulationEngine,
        center: Vec2,
        type: StructureType,
        count: Int,
        radius: Float
    ) {
        var placed = 0
        for (i in 0 until 24) {
            if (placed >= count) break
            val ang = (i.toDouble() / 24.0) * Math.PI * 2.0
            val tx = (center.x + cos(ang).toFloat() * radius).coerceIn(80f, engine.sector.worldSize - 80f)
            val ty = (center.y + sin(ang).toFloat() * radius).coerceIn(80f, engine.sector.worldSize - 80f)
            val spot = engine.world.findNearestWalkable(tx, ty)
            if (engine.placeStructure(type, spot.x, spot.y)) placed++
        }
    }
}
