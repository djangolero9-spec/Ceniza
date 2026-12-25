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
 * Director de hordas masivas v5.0 (escala real 1:10):
 * - Zombis más resistentes y numerosos en múltiples frentes alrededor de toda la ciudad.
 * - Corrección de aparición de zombis morados anfibios (agua o calle, NUNCA dentro de edificios).
 * - Espera manual entre zonas/oleadas sin temporizador automático.
 */
class HordeDirector(
    private val sector: SectorData,
    val mode: GameMode,
    val difficulty: DifficultyLevel
) {
    var currentWave: Int = 1
        private set
    val totalWaves: Int = if (mode == GameMode.CAMPAIGN) 3 else 999
    var wavesCleared: Int = 0
        private set

    private val revealedZones = HashSet<Int>()
    val activeOutbreakOrigins = ArrayList<Vec2>(10)
    val threatBlips = ArrayList<ThreatBlip>(24)

    var waveElapsedSec: Float = 0f
        private set
    var waveTargetDurationSec: Float = difficulty.waveDurationSec
        private set

    /** Total real de infectados (regla 1:10 de la ciudad) para toda la liberación */
    val totalCityHordeTarget: Int = (sector.simulatedHordeTotal * difficulty.zombieScale).roundToInt()

    /** Total de PUNTOS físicos que se spawnearán en la oleada actual */
    var totalScheduledDots: Int = 0
        private set

    /** Cuántos infectados reales representa cada punto de zombi en la oleada actual */
    var swarmWeight: Int = 1
        private set

    /** Conteo real (escalado) de infectados eliminados en toda la partida */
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

        // Usar TODOS los frentes perimetrales de la ciudad para presión real en 360°
        val poolZones = sector.hiddenOutbreakZones.shuffled(rng)
        val originsCount = poolZones.size.coerceIn(6, 10)
        for (i in 0 until originsCount) activeOutbreakOrigins.add(poolZones[i])
        // Añadir blips iniciales visibles en todos los frentes para lectura inmediata del asedio
        threatBlips.clear()
        activeOutbreakOrigins.take(6).forEach { threatBlips.add(ThreatBlip(it.x, it.y, maxAge = 12f)) }

        waveTargetDurationSec = (difficulty.waveDurationSec * 0.85f) + (wave - 1) * 18f

        val waveShare = when (wave) {
            1 -> 0.26f
            2 -> 0.34f
            else -> 0.40f
        }
        val realForWave = if (mode == GameMode.CAMPAIGN) {
            (totalCityHordeTarget * waveShare).roundToInt().coerceAtLeast(6_000)
        } else {
            (totalCityHordeTarget * (0.20f + wave * 0.08f)).roundToInt()
        }

        // Mucha más presión física simultánea en toda la ciudad
        val targetDots = ((680 + wave * 240) * difficulty.zombieScale).roundToInt().coerceIn(650, 1850)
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
            p < 0.20f -> "BROTE EN 360°"
            p < 0.52f -> "OLEADA MASIVA"
            p < 0.82f -> "ASEDIO TOTAL"
            else -> "¡PICO CRÍTICO!"
        }
    }

    /** Devuelve true si era la última oleada de campaña; si no, queda en pausa manual. */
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
        val baseRate = (totalScheduledDots / waveTargetDurationSec) * (1.35f + progress * 0.75f) * pulse
        // Arranque inmediato potente para que se sienta presión desde los primeros segundos
        val burstBoost = if (waveElapsedSec < 6f) 2.2f else 1.0f
        spawnTimer += dt * (baseRate * burstBoost).coerceIn(6.5f, 38f)

        val toSpawn = spawnTimer.toInt().coerceAtMost(pendingDots).coerceAtMost(28)
        if (toSpawn <= 0) return
        spawnTimer -= toSpawn

        val amphChance = if (sector.hasWater) (0.16f + currentWave * 0.03f).coerceAtMost(0.28f) else 0.05f

        repeat(toSpawn) {
            if (currentAliveZombies + it >= profile.concurrentZombieCap) return@repeat
            val origin = activeOutbreakOrigins[rng.nextInt(activeOutbreakOrigins.size)]
            val ang = rng.nextFloat() * 6.2831855f
            val dist = rng.nextFloat() * 190f
            val rawX = (origin.x + cos(ang) * dist).coerceIn(40f, world.worldSize - 40f)
            val rawY = (origin.y + sin(ang) * dist).coerceIn(40f, world.worldSize - 40f)

            val roll = rng.nextFloat()
            val (state, baseHp) = when {
                roll < amphChance ->
                    EntityPool.STATE_ZOMBIE_AMPHIBIOUS to 195f
                (currentWave >= 1 && roll < amphChance + (0.10f + currentWave * 0.03f).coerceAtMost(0.22f)) ->
                    EntityPool.STATE_ZOMBIE_BRUTE to 490f
                roll < amphChance + 0.42f ->
                    EntityPool.STATE_ZOMBIE_RUNNER to 118f
                else -> EntityPool.STATE_ZOMBIE to 158f
            }

            // Zombis morados anfibios: aparecen en agua O en calle despejada, NUNCA dentro de un edificio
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

        if (threatBlips.size < 14 && rng.nextFloat() < 0.16f) {
            for ((pt, r) in revealPoints) {
                var found: Vec2? = null
                pool.queryZombies(pt.x, pt.y, r * 0.9f) { zIdx ->
                    if (found == null && EntityPool.isZombie(pool.state[zIdx])) {
                        found = Vec2(pool.x[zIdx], pool.y[zIdx])
                    }
                }
                val f = found
                if (f != null && threatBlips.none { hypot(it.x - f.x, it.y - f.y) < 250f }) {
                    threatBlips.add(ThreatBlip(f.x, f.y))
                    break
                }
            }
        }
    }

    internal fun clearPendingForWaveCheck() {
        pendingDots = 0
    }
}
