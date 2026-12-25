package com.example.game.engine

import com.example.data.model.DifficultyLevel
import com.example.data.model.GameMode
import com.example.data.model.QualityProfile
import com.example.data.model.SectorData
import com.example.data.model.Vec2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class ThreatBlip(
    val x: Float,
    val y: Float,
    var age: Float = 0f,
    val maxAge: Float = 9f
)

/**
 * Director de hordas v7.0:
 * - 4 niveles crecientes por ciudad (NIVEL 1/4 → 4/4).
 * - Genera las 5 mutaciones zombis (Normal, Corredor, Anfibio, Explosivo y Bruto Blindado).
 * - Soporta hasta 2,000 zombis simultáneos reales cazando sobrevivientes.
 */
class HordeDirector(
    private val sector: SectorData,
    val mode: GameMode,
    val difficulty: DifficultyLevel
) {
    var currentWave: Int = 1
        private set
    val totalWaves: Int = if (mode == GameMode.CAMPAIGN) 4 else 999
    var wavesCleared: Int = 0
        private set

    private val revealedZones = HashSet<Int>()
    val activeOutbreakOrigins = ArrayList<Vec2>(10)
    val threatBlips = ArrayList<ThreatBlip>(24)

    var waveElapsedSec: Float = 0f
        private set
    var waveTargetDurationSec: Float = difficulty.waveDurationSec
        private set

    val totalCityHordeTarget: Int = (sector.simulatedHordeTotal * difficulty.zombieScale).roundToInt()

    var totalScheduledDots: Int = 0
        private set
    var swarmWeight: Int = 1
        private set
    var totalRealEliminated: Int = 0

    private var pendingDots = 0
    private var spawnTimer = 0f
    private var rng = Random(sector.id.hashCode().toLong() + 1097L)

    fun reset() {
        rng = Random(sector.id.hashCode().toLong() + System.nanoTime())
        currentWave = 1
        wavesCleared = 0
        waveElapsedSec = 0f
        totalScheduledDots = 0
        totalRealEliminated = 0
        swarmWeight = 1
        pendingDots = 0
        spawnTimer = 0f
        revealedZones.clear()
        activeOutbreakOrigins.clear()
        threatBlips.clear()
    }

    fun startWave(wave: Int): Int {
        currentWave = wave
        waveElapsedSec = 0f
        revealedZones.clear()
        activeOutbreakOrigins.clear()

        val poolZones = sector.hiddenOutbreakZones.shuffled(rng)
        val originsCount = poolZones.size.coerceIn(6, 10)
        for (i in 0 until originsCount) activeOutbreakOrigins.add(poolZones[i])
        threatBlips.clear()
        activeOutbreakOrigins.take(6).forEach { threatBlips.add(ThreatBlip(it.x, it.y, maxAge = 12f)) }

        waveTargetDurationSec = (difficulty.waveDurationSec * 0.78f) + (wave - 1) * 14f

        val waveShare = when (wave) {
            1 -> 0.18f
            2 -> 0.24f
            3 -> 0.28f
            else -> 0.30f
        }
        val realForWave = if (mode == GameMode.CAMPAIGN) {
            (totalCityHordeTarget * waveShare).roundToInt().coerceAtLeast(5_500)
        } else {
            (totalCityHordeTarget * (0.16f + wave * 0.06f)).roundToInt()
        }

        val targetDots = ((820 + wave * 340) * difficulty.zombieScale).roundToInt().coerceIn(820, 2000)
        swarmWeight = ceil(realForWave.toDouble() / targetDots.toDouble()).toInt().coerceAtLeast(1)
        totalScheduledDots = ceil(realForWave.toDouble() / swarmWeight.toDouble()).toInt()
        pendingDots = totalScheduledDots
        spawnTimer = 0f
        return realForWave
    }

    fun remainingRealZombies(): Int =
        (totalCityHordeTarget - totalRealEliminated).coerceAtLeast(0)

    fun waveProgress(): Float {
        if (totalScheduledDots <= 0) return 0f
        val spawned = (totalScheduledDots - pendingDots).coerceAtLeast(0)
        return (spawned.toFloat() / totalScheduledDots).coerceIn(0f, 1f)
    }

    fun wavePhaseLabel(): String {
        val p = (waveElapsedSec / waveTargetDurationSec).coerceIn(0f, 1f)
        return when {
            pendingDots <= 0 -> "LIMPIEZA FINAL"
            p < 0.20f -> "NIVEL $currentWave/$totalWaves · BROTE"
            p < 0.52f -> "OLEADA MASIVA"
            p < 0.82f -> "ASEDIO TOTAL"
            else -> "¡PICO CRÍTICO!"
        }
    }

    fun beginIntermission(): Boolean {
        wavesCleared = currentWave
        return mode == GameMode.CAMPAIGN && currentWave >= totalWaves
    }

    fun pendingCount(): Int = pendingDots

    fun stepSpawning(
        dt: Float,
        world: WorldMapSystem,
        pool: EntityPool,
        profile: QualityProfile,
        currentAliveZombies: Int
    ) {
        waveElapsedSec += dt
        if (pendingDots <= 0 || activeOutbreakOrigins.isEmpty()) return
        if (currentAliveZombies >= profile.concurrentZombieCap) return

        val progress = (waveElapsedSec / waveTargetDurationSec).coerceIn(0f, 1.4f)
        val pulse = 0.85f + 0.55f * (sin(waveElapsedSec * 0.34f) * 0.5f + 0.5f)
        val baseRate = (totalScheduledDots / waveTargetDurationSec) * (1.40f + progress * 0.85f) * pulse
        val burstBoost = if (waveElapsedSec < 5f) 2.1f else 1.0f
        spawnTimer += dt * (baseRate * burstBoost).coerceIn(8f, 46f)

        val toSpawn = spawnTimer.toInt().coerceAtMost(pendingDots).coerceAtMost(38)
        if (toSpawn <= 0) return
        spawnTimer -= toSpawn

        val amphChance = if (sector.hasWater) (0.14f + currentWave * 0.03f).coerceAtMost(0.24f) else 0.04f
        val explosiveChance = (0.05f + currentWave * 0.025f).coerceAtMost(0.14f)
        val bruteChance = (0.08f + currentWave * 0.03f).coerceAtMost(0.20f)

        repeat(toSpawn) {
            if (currentAliveZombies + it >= profile.concurrentZombieCap) return@repeat
            val origin = activeOutbreakOrigins[rng.nextInt(activeOutbreakOrigins.size)]
            val ang = rng.nextFloat() * 6.2831855f
            val dist = rng.nextFloat() * 240f
            val rawX = (origin.x + cos(ang) * dist).coerceIn(40f, world.worldSize - 40f)
            val rawY = (origin.y + sin(ang) * dist).coerceIn(40f, world.worldSize - 40f)

            val roll = rng.nextFloat()
            val (state, baseHp) = when {
                roll < amphChance -> EntityPool.STATE_ZOMBIE_AMPHIBIOUS to 190f
                roll < amphChance + explosiveChance -> EntityPool.STATE_ZOMBIE_EXPLOSIVE to 145f
                roll < amphChance + explosiveChance + bruteChance -> EntityPool.STATE_ZOMBIE_BRUTE to 500f
                roll < amphChance + explosiveChance + bruteChance + 0.34f -> EntityPool.STATE_ZOMBIE_RUNNER to 118f
                else -> EntityPool.STATE_ZOMBIE to 155f
            }

            val pos = if (state == EntityPool.STATE_ZOMBIE_AMPHIBIOUS) {
                if (world.isWater(rawX, rawY) && !world.isBuilding(rawX, rawY)) {
                    Vec2(rawX, rawY)
                } else {
                    world.findNearestWalkable(rawX, rawY)
                }
            } else {
                world.findNearestWalkable(rawX, rawY)
            }

            if (pool.spawn(state, pos.x, pos.y, baseHp * difficulty.hpScale, maxAllowed = profile.maxAgents) != -1) {
                pendingDots--
            }
        }
    }

    fun updateFogDetection(
        dt: Float,
        pool: EntityPool,
        revealPoints: List<Pair<Vec2, Float>>,
        onNewThreatDetected: (Vec2) -> Unit
    ) {
        val it = threatBlips.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.age += dt
            if (b.age >= b.maxAge) it.remove()
        }

        for (i in activeOutbreakOrigins.indices) {
            if (revealedZones.contains(i)) continue
            val origin = activeOutbreakOrigins[i]
            val spotted = revealPoints.any { (pt, r) -> hypot(pt.x - origin.x, pt.y - origin.y) <= r }
            if (spotted) {
                revealedZones.add(i)
                threatBlips.add(ThreatBlip(origin.x, origin.y))
                onNewThreatDetected(origin)
            }
        }
    }

    internal fun clearPendingForWaveCheck() {
        pendingDots = 0
    }
}
