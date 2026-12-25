package com.example.game.engine

import com.example.data.model.BattleCard
import com.example.data.model.EquipmentCard
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class PlacedMine(
    val id: Int,
    val card: EquipmentCard,
    val x: Float,
    val y: Float,
    val triggerRadius: Float = 36f,
    var armed: Boolean = true
)

class FirePool(
    val x: Float,
    val y: Float,
    val radius: Float,
    var remainingSec: Float,
    val dps: Float
)

class GasCloud(
    val x: Float,
    val y: Float,
    val radius: Float,
    var remainingSec: Float,
    val dps: Float
)

class StreetUnit(
    val id: Int,
    val card: EquipmentCard,
    val x: Float,
    val y: Float,
    var hp: Float,
    var maxHp: Float,
    var ammo: Float,
    var maxAmmo: Float,
    var fireCooldown: Float = 0f,
    var aimAngle: Float = 0f,
    var kills: Int = 0,
    var rallyBuffTimer: Float = 0f,
    val investedCost: Int = card.cost
)

class PendingAirCall(
    val id: Int,
    val card: BattleCard,
    val x: Float,
    val y: Float,
    val dirX: Float,
    val dirY: Float,
    var remainingSec: Float,
    val totalSec: Float
)

class RailBeamVisual(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val colorHex: Long,
    var life: Float = 0.24f,
    val maxLife: Float = 0.24f
)

class ProjectileVisual(
    var x: Float,
    var y: Float,
    val startX: Float,
    val startY: Float,
    val targetX: Float,
    val targetY: Float,
    var progress: Float = 0f,
    val speed: Float = 600f,
    val damage: Float = 160f,
    val blastRadius: Float = 110f,
    val isExplosive: Boolean = true,
    val leavesFire: Boolean = false,
    val safeFriendly: Boolean = false,
    val sourceLabel: String = "Mortero",
    val sourceColor: Long = 0xFFFF8C42,
    val sourceBuildingId: Int = -1,
    val sourceVehicleId: Int = -1,
    val sourceStreetUnitId: Int = -1
)

class ActiveExplosion(
    val x: Float,
    val y: Float,
    val radius: Float,
    var life: Float,
    val maxLife: Float,
    val colorHex: Long = 0xFFFFB020
)

class ActiveParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val size: Float,
    val colorHex: Long
)

/**
 * Gestiona unidades estáticas de calle (Minas, Minas Químicas, Barricadas, Obuses),
 * charcos de Fuego/Napalm, nubes de Gas, rayos Railgun y cuentas regresivas aéreas ("Llega en Xs").
 */
class HazardAndBridgeSystem {
    val mines = ArrayList<PlacedMine>(160)
    val firePools = ArrayList<FirePool>(48)
    val gasClouds = ArrayList<GasCloud>(32)
    val streetUnits = ArrayList<StreetUnit>(48)
    val pendingCalls = ArrayList<PendingAirCall>(16)
    val railBeams = ArrayList<RailBeamVisual>(24)
    val projectiles = ArrayList<ProjectileVisual>(96)
    val explosions = ArrayList<ActiveExplosion>(64)
    val particles = ArrayList<ActiveParticle>(540)

    private var nextMineId = 1
    private var nextStreetId = 1
    private var nextCallId = 1
    private val rng = Random(7741L)

    fun clear() {
        mines.clear()
        firePools.clear()
        gasClouds.clear()
        streetUnits.clear()
        pendingCalls.clear()
        railBeams.clear()
        projectiles.clear()
        explosions.clear()
        particles.clear()
    }

    fun addMine(card: EquipmentCard, x: Float, y: Float): PlacedMine {
        val m = PlacedMine(id = nextMineId++, card = card, x = x, y = y)
        mines.add(m)
        return m
    }

    fun addStreetUnit(card: EquipmentCard, x: Float, y: Float, hpScale: Float): StreetUnit {
        val maxHp = if (card == EquipmentCard.BARRIER) 1450f * hpScale else 420f * hpScale
        val unit = StreetUnit(
            id = nextStreetId++,
            card = card,
            x = x,
            y = y,
            hp = maxHp,
            maxHp = maxHp,
            ammo = card.maxAmmo.toFloat(),
            maxAmmo = card.maxAmmo.toFloat(),
            investedCost = card.cost
        )
        streetUnits.add(unit)
        return unit
    }

    fun addFirePool(x: Float, y: Float, radius: Float, durationSec: Float, dps: Float) {
        if (firePools.size >= 44) firePools.removeAt(0)
        firePools.add(FirePool(x, y, radius, durationSec, dps))
    }

    fun addGasCloud(x: Float, y: Float, radius: Float, durationSec: Float, dps: Float) {
        if (gasClouds.size >= 28) gasClouds.removeAt(0)
        gasClouds.add(GasCloud(x, y, radius, durationSec, dps))
    }

    fun addPendingCall(card: BattleCard, x: Float, y: Float, dirX: Float, dirY: Float, delaySec: Float) {
        pendingCalls.add(PendingAirCall(nextCallId++, card, x, y, dirX, dirY, delaySec, max(delaySec, 0.1f)))
    }

    fun addRailBeam(x1: Float, y1: Float, x2: Float, y2: Float, colorHex: Long) {
        railBeams.add(RailBeamVisual(x1, y1, x2, y2, colorHex))
    }

    fun spawnExplosionVisual(x: Float, y: Float, radius: Float, colorHex: Long, maxParticles: Int) {
        if (explosions.size < 60) {
            explosions.add(ActiveExplosion(x, y, radius, 0.55f, 0.55f, colorHex))
        }
        val budget = (maxParticles - particles.size).coerceAtLeast(0).coerceAtMost(14)
        repeat(budget) { i ->
            val ang = rng.nextFloat() * 6.2831855f
            val spd = 45f + rng.nextFloat() * 195f
            val smoke = i % 3 == 0
            val pColor = if (smoke) 0xFF4C4C56 else colorHex
            val life = if (smoke) 0.72f else 0.36f
            particles.add(
                ActiveParticle(
                    x = x, y = y,
                    vx = kotlin.math.cos(ang) * spd,
                    vy = kotlin.math.sin(ang) * spd,
                    life = life, maxLife = life,
                    size = if (smoke) 9f + rng.nextFloat() * 7f else 4f + rng.nextFloat() * 4f,
                    colorHex = pColor
                )
            )
        }
    }

    fun stepVisualsAndHazards(
        dt: Float,
        pool: EntityPool,
        fireScale: Float,
        onMineDetonate: (PlacedMine) -> Unit,
        onDamageZombie: (Int, Float, String, Long) -> Unit,
        onPendingReady: (PendingAirCall) -> Unit
    ) {
        // Pending air countdowns
        val pIt = pendingCalls.iterator()
        while (pIt.hasNext()) {
            val call = pIt.next()
            call.remainingSec -= dt
            if (call.remainingSec <= 0f) {
                pIt.remove()
                onPendingReady(call)
            }
        }

        // Mines
        val mIt = mines.iterator()
        while (mIt.hasNext()) {
            val m = mIt.next()
            if (!m.armed) { mIt.remove(); continue }
            var triggered = false
            pool.queryZombies(m.x, m.y, m.triggerRadius) { zIdx ->
                if (!triggered && EntityPool.isZombie(pool.state[zIdx]) &&
                    hypot(pool.x[zIdx] - m.x, pool.y[zIdx] - m.y) <= m.triggerRadius
                ) {
                    triggered = true
                }
            }
            if (triggered) {
                m.armed = false
                mIt.remove()
                onMineDetonate(m)
            }
        }

        // Fire pools
        val fIt = firePools.iterator()
        while (fIt.hasNext()) {
            val fp = fIt.next()
            fp.remainingSec -= dt
            if (fp.remainingSec <= 0f) { fIt.remove(); continue }
            val tickDmg = fp.dps * fireScale * dt
            pool.queryZombies(fp.x, fp.y, fp.radius) { zIdx ->
                if (EntityPool.isZombie(pool.state[zIdx])) {
                    val d = hypot(pool.x[zIdx] - fp.x, pool.y[zIdx] - fp.y)
                    if (d <= fp.radius) {
                        onDamageZombie(zIdx, tickDmg, "Fuego / Napalm", EquipmentCard.FIRE_MORTAR.colorHex)
                    }
                }
            }
        }

        // Gas clouds (slow 65% + DoT)
        val gIt = gasClouds.iterator()
        while (gIt.hasNext()) {
            val gc = gIt.next()
            gc.remainingSec -= dt
            if (gc.remainingSec <= 0f) { gIt.remove(); continue }
            val tickDmg = gc.dps * fireScale * dt
            pool.queryZombies(gc.x, gc.y, gc.radius) { zIdx ->
                if (EntityPool.isZombie(pool.state[zIdx])) {
                    val d = hypot(pool.x[zIdx] - gc.x, pool.y[zIdx] - gc.y)
                    if (d <= gc.radius) {
                        pool.slowTimer[zIdx] = max(pool.slowTimer[zIdx], 1.2f)
                        onDamageZombie(zIdx, tickDmg, "Gas / Química", BattleCard.GAS_BOMB.colorHex)
                    }
                }
            }
        }

        // Visuals
        val rbIt = railBeams.iterator()
        while (rbIt.hasNext()) {
            val rb = rbIt.next()
            rb.life -= dt
            if (rb.life <= 0f) rbIt.remove()
        }
        val exIt = explosions.iterator()
        while (exIt.hasNext()) {
            val ex = exIt.next()
            ex.life -= dt
            if (ex.life <= 0f) exIt.remove()
        }
        val ptIt = particles.iterator()
        while (ptIt.hasNext()) {
            val pt = ptIt.next()
            pt.life -= dt
            if (pt.life <= 0f) { ptIt.remove(); continue }
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            pt.vx *= 0.92f
            pt.vy *= 0.92f
        }
    }

    fun selectStreetUnitAt(x: Float, y: Float, radius: Float = 44f): StreetUnit? =
        streetUnits.minByOrNull { hypot(it.x - x, it.y - y) }
            ?.takeIf { hypot(it.x - x, it.y - y) <= radius }

    fun nearestBarrier(x: Float, y: Float, radius: Float = 26f): StreetUnit? {
        for (u in streetUnits) {
            if (u.card == EquipmentCard.BARRIER && u.hp > 0f && hypot(u.x - x, u.y - y) <= radius) return u
        }
        return null
    }
}
