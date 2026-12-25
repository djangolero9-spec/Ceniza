package com.example.game.engine

import com.example.data.model.BattleCard
import com.example.data.model.EquipmentCard
import com.example.data.model.Vec2
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class VehicleKind { SAFETY_BUS, TANK, BATTLESHIP, APC }

class VehicleState(
    val id: Int,
    val kind: VehicleKind,
    var x: Float,
    var y: Float,
    var targetX: Float,
    var targetY: Float,
    var angle: Float = 0f,
    var hp: Float,
    val maxHp: Float,
    var fireCooldown: Float = 0f,
    var passengers: Int = 0,
    val maxPassengers: Int = 34,
    var ammo: Float = 14f,
    val maxAmmo: Float = 14f,
    var resupplying: Boolean = false,
    var rallyBuffTimer: Float = 0f,
    var kills: Int = 0,
    var returningToZone: Boolean = false,
    var prevX: Float = x,
    var prevY: Float = y,
    var stuckTimer: Float = 0f,
    var detourTimer: Float = 0f,
    var detourX: Float = 0f,
    var detourY: Float = 0f
)

class HeliHunterUnit(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var targetX: Float = 0f,
    var targetY: Float = 0f,
    var angle: Float = 0f,
    var life: Float = 0f,
    var fireTimer: Float = 0f
)

enum class AirMissionKind {
    B52_CARPET,
    AC130_PASS,
    NAPALM_PASS,
    GAS_DROP,
    CRUISE_STRIKE,
    THERMOBARIC_STRIKE
}

class AirMission(
    val kind: AirMissionKind,
    var x: Float,
    var y: Float,
    val startX: Float,
    val startY: Float,
    val targetX: Float,
    val targetY: Float,
    val dirX: Float,
    val dirY: Float,
    val endX: Float,
    val endY: Float,
    var progress: Float = 0f,
    val duration: Float = 3.2f,
    var payloadDropped: Boolean = false,
    var stepMask: Int = 0
)

/**
 * Vehículos y Apoyo Aéreo Pesado v7.0:
 * - Autobús Seguro: recoge civiles de las calles y los baja FÍSICAMENTE dentro de la Zona Segura.
 * - Tanque Móvil y Blindado APC (4 ametralladoras).
 * - Acorazado Naval en agua (alcance ampliado por Torre de Radio).
 * - Helicóptero Cazador que patrulla el mapa buscando clústeres de zombis.
 * - Pasadas en línea de B-52 (7 bombas destructivas), AC-130 (12 ráfagas sin fuego amigo) y Napalm.
 */
class VehicleAndAirSystem {
    val vehicles = ArrayList<VehicleState>(24)
    val helicopters = Array(4) { HeliHunterUnit() }
    val airMissions = ArrayList<AirMission>(12)
    private var nextVehicleId = 1
    private val rng = Random(4207L)

    fun clear() {
        vehicles.clear()
        airMissions.clear()
        helicopters.forEach { it.active = false }
    }

    fun spawnVehicle(kind: VehicleKind, x: Float, y: Float, hpScale: Float = 1f): VehicleState {
        val hp = when (kind) {
            VehicleKind.SAFETY_BUS -> 560f
            VehicleKind.TANK -> 1100f
            VehicleKind.BATTLESHIP -> 1650f
            VehicleKind.APC -> 940f
        } * hpScale
        val maxAmmo = when (kind) {
            VehicleKind.SAFETY_BUS -> 0f
            VehicleKind.TANK -> 14f
            VehicleKind.BATTLESHIP -> 24f
            VehicleKind.APC -> 180f
        }
        val v = VehicleState(
            id = nextVehicleId++,
            kind = kind,
            x = x, y = y, targetX = x, targetY = y,
            hp = hp, maxHp = hp,
            ammo = maxAmmo, maxAmmo = maxAmmo
        )
        vehicles.add(v)
        return v
    }

    fun launchHeliHunter(cx: Float, cy: Float): Boolean {
        val slot = helicopters.firstOrNull { !it.active } ?: return false
        slot.active = true
        slot.x = cx
        slot.y = cy
        slot.targetX = cx
        slot.targetY = cy
        slot.angle = 0f
        slot.life = 22f
        slot.fireTimer = 0f
        return true
    }

    fun launchAirMission(
        kind: AirMissionKind,
        targetX: Float,
        targetY: Float,
        dirX: Float,
        dirY: Float,
        worldSize: Float
    ) {
        val len = hypot(dirX, dirY).coerceAtLeast(0.01f)
        val nx = dirX / len
        val ny = dirY / len
        val span = worldSize * 0.72f
        val startX = targetX - nx * span
        val startY = targetY - ny * span
        val endX = targetX + nx * span
        val endY = targetY + ny * span
        airMissions.add(
            AirMission(
                kind = kind,
                x = startX, y = startY,
                startX = startX, startY = startY,
                targetX = targetX, targetY = targetY,
                dirX = nx, dirY = ny,
                endX = endX, endY = endY,
                duration = when (kind) {
                    AirMissionKind.B52_CARPET -> 3.6f
                    AirMissionKind.AC130_PASS -> 4.2f
                    AirMissionKind.NAPALM_PASS -> 2.8f
                    AirMissionKind.THERMOBARIC_STRIKE -> 2.6f
                    else -> 2.0f
                }
            )
        )
    }

    fun stepVehicles(
        dt: Float,
        world: WorldMapSystem,
        zones: SafeZoneManager,
        buildings: BuildingRoleSystem,
        pool: EntityPool,
        onFireShell: (VehicleState, Float, Float, Float, Float, Boolean) -> Unit,
        onApcShot: (VehicleState, Int) -> Unit,
        onCrushZombie: (Int, VehicleState) -> Unit,
        onDropCiviliansInZone: (Float, Float, Int) -> Unit
    ) {
        val it = vehicles.iterator()
        while (it.hasNext()) {
            val v = it.next()
            if (v.hp <= 0f) { it.remove(); continue }
            if (v.fireCooldown > 0f) v.fireCooldown -= dt
            if (v.rallyBuffTimer > 0f) v.rallyBuffTimer -= dt

            if (v.maxAmmo > 0f && buildings.isInSupplyRange(v.x, v.y)) {
                v.ammo = (v.ammo + dt * if (v.kind == VehicleKind.APC) 18f else 4f).coerceAtMost(v.maxAmmo)
                if (v.resupplying && v.ammo >= v.maxAmmo * 0.85f) v.resupplying = false
            }

            when (v.kind) {
                VehicleKind.SAFETY_BUS -> updateSafetyBus(v, dt, world, zones, pool, onDropCiviliansInZone)
                VehicleKind.TANK -> updateTank(v, dt, world, buildings, pool, onFireShell, onCrushZombie)
                VehicleKind.BATTLESHIP -> updateBattleship(v, dt, world, buildings, pool, onFireShell)
                VehicleKind.APC -> updateApc(v, dt, world, buildings, pool, onApcShot, onCrushZombie)
            }
        }
    }

    private fun updateSafetyBus(
        v: VehicleState,
        dt: Float,
        world: WorldMapSystem,
        zones: SafeZoneManager,
        pool: EntityPool,
        onDropCiviliansInZone: (Float, Float, Int) -> Unit
    ) {
        if (v.passengers < v.maxPassengers) {
            pool.queryCivilians(v.x, v.y, 115f) { cIdx ->
                if (v.passengers < v.maxPassengers &&
                    pool.state[cIdx] == EntityPool.STATE_CIVILIAN &&
                    !zones.isInsideAnySafeZone(pool.x[cIdx], pool.y[cIdx])
                ) {
                    pool.despawn(cIdx)
                    v.passengers++
                }
            }
        }

        val zone = zones.nearestActiveZone(v.x, v.y)
        if (zone != null && (v.passengers >= v.maxPassengers || (v.passengers >= 12 && v.returningToZone))) {
            val gate = zones.nearestGate(v.x, v.y)
            val insideX = zone.centerX
            val insideY = zone.centerY
            val outsideGate = gate != null && !zones.isInsideAnySafeZone(v.x, v.y) && hypot(v.x - gate.x, v.y - gate.y) > 75f
            v.targetX = if (outsideGate && gate != null) gate.x else insideX
            v.targetY = if (outsideGate && gate != null) gate.y else insideY
            val flow = world.sampleLandFlowDir(v.x, v.y)
            moveVehicleSmart(v, dt, 195f, world, waterOnly = false, hintDir = flow)
            if (zones.isInsideAnySafeZone(v.x, v.y) || hypot(v.x - insideX, v.y - insideY) < 95f) {
                onDropCiviliansInZone(zone.centerX, zone.centerY, v.passengers)
                v.passengers = 0
                v.returningToZone = false
            }
            return
        }

        var bestCiv = -1
        var bestD = 2600f
        for (i in 0 until pool.highWaterMark) {
            if (pool.state[i] != EntityPool.STATE_CIVILIAN) continue
            if (zones.isInsideAnySafeZone(pool.x[i], pool.y[i])) continue
            val d = hypot(pool.x[i] - v.x, pool.y[i] - v.y)
            if (d < bestD) { bestD = d; bestCiv = i }
        }
        if (bestCiv != -1) {
            v.targetX = pool.x[bestCiv]
            v.targetY = pool.y[bestCiv]
            v.returningToZone = false
            moveVehicleSmart(v, dt, 200f, world, waterOnly = false, hintDir = null)
        } else if (v.passengers > 0 && zone != null) {
            v.returningToZone = true
        }
    }

    private fun updateTank(
        v: VehicleState,
        dt: Float,
        world: WorldMapSystem,
        buildings: BuildingRoleSystem,
        pool: EntityPool,
        onFireShell: (VehicleState, Float, Float, Float, Float, Boolean) -> Unit,
        onCrushZombie: (Int, VehicleState) -> Unit
    ) {
        if (v.ammo < 1f) {
            v.resupplying = true
            val depot = buildings.nearestSupplyDepot(v.x, v.y)
            if (depot != null) {
                v.targetX = depot.centerX; v.targetY = depot.centerY
                moveVehicleSmart(v, dt, 138f, world, waterOnly = false, hintDir = world.sampleLandFlowDir(v.x, v.y))
            }
            return
        }
        moveVehicleTowardsCluster(v, dt, 128f, world, pool)
        pool.queryZombies(v.x, v.y, 38f) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) onCrushZombie(zIdx, v)
        }
        if (v.fireCooldown > 0f) return
        val range = EquipmentCard.TANK.range
        var bestZ = -1; var bestD = range
        pool.queryZombies(v.x, v.y, range) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) {
                val d = hypot(pool.x[zIdx] - v.x, pool.y[zIdx] - v.y)
                if (d < bestD) { bestD = d; bestZ = zIdx }
            }
        }
        if (bestZ != -1) {
            val rallyMult = if (v.rallyBuffTimer > 0f) 0.55f else 1f
            v.fireCooldown = (1f / EquipmentCard.TANK.fireRate) * rallyMult
            v.ammo = (v.ammo - 1f).coerceAtLeast(0f)
            v.angle = atan2(pool.y[bestZ] - v.y, pool.x[bestZ] - v.x)
            onFireShell(v, pool.x[bestZ], pool.y[bestZ], EquipmentCard.TANK.blastRadius, EquipmentCard.TANK.damage, false)
        }
    }

    private fun updateApc(
        v: VehicleState,
        dt: Float,
        world: WorldMapSystem,
        buildings: BuildingRoleSystem,
        pool: EntityPool,
        onApcShot: (VehicleState, Int) -> Unit,
        onCrushZombie: (Int, VehicleState) -> Unit
    ) {
        if (v.ammo < 4f) {
            v.resupplying = true
            val depot = buildings.nearestSupplyDepot(v.x, v.y)
            if (depot != null) {
                v.targetX = depot.centerX; v.targetY = depot.centerY
                moveVehicleSmart(v, dt, 155f, world, waterOnly = false, hintDir = world.sampleLandFlowDir(v.x, v.y))
            }
            return
        }
        moveVehicleTowardsCluster(v, dt, 150f, world, pool)
        pool.queryZombies(v.x, v.y, 34f) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) onCrushZombie(zIdx, v)
        }
        if (v.fireCooldown > 0f) return
        val rallyMult = if (v.rallyBuffTimer > 0f) 0.55f else 1f
        v.fireCooldown = 0.22f * rallyMult
        // 4 ametralladoras independientes
        var shots = 0
        pool.queryZombies(v.x, v.y, 390f) { zIdx ->
            if (shots < 4 && EntityPool.isZombie(pool.state[zIdx]) && v.ammo >= 1f) {
                val d = hypot(pool.x[zIdx] - v.x, pool.y[zIdx] - v.y)
                if (d <= 390f) {
                    v.ammo -= 1f
                    shots++
                    onApcShot(v, zIdx)
                }
            }
        }
    }

    private fun updateBattleship(
        v: VehicleState,
        dt: Float,
        world: WorldMapSystem,
        buildings: BuildingRoleSystem,
        pool: EntityPool,
        onFireShell: (VehicleState, Float, Float, Float, Float, Boolean) -> Unit
    ) {
        moveVehicleSmart(v, dt, 58f, world, waterOnly = true, hintDir = null)
        if (!buildings.isInSupplyRange(v.x, v.y)) {
            v.ammo = (v.ammo + dt * 0.55f).coerceAtMost(v.maxAmmo)
        }
        if (v.fireCooldown > 0f || v.ammo < 1f) return
        val radioBoost = if (buildings.isInRadioRange(v.x, v.y)) 1.32f else 1f
        val range = EquipmentCard.BATTLESHIP.range * radioBoost
        var bestZ = -1; var bestD = range
        pool.queryZombies(v.x, v.y, range) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) {
                val d = hypot(pool.x[zIdx] - v.x, pool.y[zIdx] - v.y)
                if (d < bestD) { bestD = d; bestZ = zIdx }
            }
        }
        if (bestZ != -1) {
            val rallyMult = if (v.rallyBuffTimer > 0f) 0.55f else 1f
            v.fireCooldown = 2.0f * rallyMult
            v.ammo = (v.ammo - 1f).coerceAtLeast(0f)
            val tx = pool.x[bestZ]; val ty = pool.y[bestZ]
            v.angle = atan2(ty - v.y, tx - v.x)
            onFireShell(v, tx, ty, EquipmentCard.BATTLESHIP.blastRadius, EquipmentCard.BATTLESHIP.damage, false)
            onFireShell(v, tx + 44f, ty - 36f, 145f, 240f, false)
        }
    }

    private fun moveVehicleTowardsCluster(
        v: VehicleState,
        dt: Float,
        speed: Float,
        world: WorldMapSystem,
        pool: EntityPool
    ) {
        if (hypot(v.targetX - v.x, v.targetY - v.y) < 120f || rng.nextFloat() < 0.04f) {
            var bestZ = -1; var bestD = 1400f
            for (i in 0 until pool.highWaterMark step 3) {
                if (!EntityPool.isZombie(pool.state[i])) continue
                val d = hypot(pool.x[i] - v.x, pool.y[i] - v.y)
                if (d > 200f && d < bestD) { bestD = d; bestZ = i }
            }
            if (bestZ != -1) {
                v.targetX = pool.x[bestZ]; v.targetY = pool.y[bestZ]
            }
        }
        moveVehicleSmart(v, dt, speed, world, waterOnly = false, hintDir = null)
    }

    private fun moveVehicleSmart(
        v: VehicleState,
        dt: Float,
        speed: Float,
        world: WorldMapSystem,
        waterOnly: Boolean,
        hintDir: Vec2?
    ) {
        val dx = v.targetX - v.x
        val dy = v.targetY - v.y
        val dist = hypot(dx, dy)
        if (dist < 18f) return

        val baseX: Float
        val baseY: Float
        if (v.detourTimer > 0f) {
            v.detourTimer -= dt; baseX = v.detourX; baseY = v.detourY
        } else if (hintDir != null && dist > 140f) {
            baseX = hintDir.x * 0.78f + (dx / dist) * 0.22f
            baseY = hintDir.y * 0.78f + (dy / dist) * 0.22f
        } else {
            baseX = dx / dist; baseY = dy / dist
        }

        val bLen = hypot(baseX, baseY).coerceAtLeast(0.01f)
        val nx = baseX / bLen; val ny = baseY / bLen
        val sx = v.x + nx * speed * dt; val sy = v.y + ny * speed * dt
        val canMove = if (waterOnly) world.isNavigableWater(sx, sy) else world.isWalkable(sx, sy)

        if (canMove) {
            v.x = sx; v.y = sy; v.angle = atan2(ny, nx)
        } else {
            val tryAngles = floatArrayOf(0.8f, -0.8f, 1.45f, -1.45f, 2.2f, -2.2f)
            val baseAng = atan2(ny, nx)
            var moved = false
            for (off in tryAngles) {
                val ax = cos(baseAng + off); val ay = sin(baseAng + off)
                val tx = v.x + ax * speed * dt; val ty = v.y + ay * speed * dt
                if (if (waterOnly) world.isNavigableWater(tx, ty) else world.isWalkable(tx, ty)) {
                    v.x = tx; v.y = ty; v.angle = baseAng + off
                    if (v.detourTimer <= 0f) { v.detourX = ax; v.detourY = ay; v.detourTimer = 0.6f }
                    moved = true; break
                }
            }
            if (!moved && !waterOnly) {
                if (world.isWalkable(sx, v.y)) v.x = sx else if (world.isWalkable(v.x, sy)) v.y = sy
            }
        }

        v.stuckTimer += dt
        if (v.stuckTimer >= 0.7f) {
            v.stuckTimer = 0f
            val movedDist = hypot(v.x - v.prevX, v.y - v.prevY)
            v.prevX = v.x; v.prevY = v.y
            if (movedDist < 22f) {
                val ang = atan2(dy, dx) + (if (rng.nextBoolean()) 1.57f else -1.57f)
                v.detourX = cos(ang); v.detourY = sin(ang); v.detourTimer = 1.1f
            }
        }
    }

    fun stepAir(
        dt: Float,
        pool: EntityPool,
        onHeliShot: (Float, Float, Int) -> Unit,
        onB52Bomb: (Float, Float) -> Unit,
        onAc130Shot: (Float, Float, Float, Float) -> Unit,
        onNapalmDrop: (Float, Float) -> Unit,
        onSingleStrike: (AirMission) -> Unit
    ) {
        // Helicóptero cazador patrulla todo el mapa
        for (h in helicopters) {
            if (!h.active) continue
            h.life -= dt
            if (h.life <= 0f) { h.active = false; continue }

            val dToTarget = hypot(h.targetX - h.x, h.targetY - h.y)
            if (dToTarget < 140f) {
                var bestZ = -1; var bestDist = 3200f
                for (i in 0 until pool.highWaterMark step 4) {
                    if (EntityPool.isZombie(pool.state[i])) {
                        val d = hypot(pool.x[i] - h.x, pool.y[i] - h.y)
                        if (d < bestDist) { bestDist = d; bestZ = i }
                    }
                }
                if (bestZ != -1) { h.targetX = pool.x[bestZ]; h.targetY = pool.y[bestZ] }
            }
            if (dToTarget > 40f) {
                val nx = (h.targetX - h.x) / dToTarget
                val ny = (h.targetY - h.y) / dToTarget
                h.x += nx * 240f * dt
                h.y += ny * 240f * dt
                h.angle = atan2(ny, nx)
            }
            h.fireTimer -= dt
            if (h.fireTimer <= 0f) {
                h.fireTimer = 0.09f
                var target = -1; var bestD = BattleCard.HELI_HUNTER.radius
                pool.queryZombies(h.x, h.y, BattleCard.HELI_HUNTER.radius) { zIdx ->
                    if (EntityPool.isZombie(pool.state[zIdx])) {
                        val d = hypot(pool.x[zIdx] - h.x, pool.y[zIdx] - h.y)
                        if (d < bestD) { bestD = d; target = zIdx }
                    }
                }
                if (target != -1) onHeliShot(h.x, h.y, target)
            }
        }

        val it = airMissions.iterator()
        while (it.hasNext()) {
            val m = it.next()
            m.progress += dt / m.duration
            val t = m.progress.coerceIn(0f, 1f)
            m.x = m.startX + (m.endX - m.startX) * t
            m.y = m.startY + (m.endY - m.startY) * t

            when (m.kind) {
                AirMissionKind.B52_CARPET -> {
                    for (b in 0 until 7) {
                        val bit = 1 shl b
                        val triggerT = 0.28f + b * 0.07f
                        if ((m.stepMask and bit) == 0 && t >= triggerT) {
                            m.stepMask = m.stepMask or bit
                            val off = (b - 3) * 145f
                            onB52Bomb(m.targetX + m.dirX * off, m.targetY + m.dirY * off)
                        }
                    }
                }
                AirMissionKind.AC130_PASS -> {
                    // 12 disparos pesados seguros en corredor sin dañar muros ni civiles
                    for (s in 0 until 12) {
                        val bit = 1 shl s
                        val triggerT = 0.16f + s * 0.06f
                        if ((m.stepMask and bit) == 0 && t >= triggerT) {
                            m.stepMask = m.stepMask or bit
                            val off = (s - 5.5f) * 95f
                            onAc130Shot(m.x, m.y, m.targetX + m.dirX * off, m.targetY + m.dirY * off)
                        }
                    }
                }
                AirMissionKind.NAPALM_PASS -> {
                    for (b in 0 until 6) {
                        val bit = 1 shl b
                        val triggerT = 0.26f + b * 0.08f
                        if ((m.stepMask and bit) == 0 && t >= triggerT) {
                            m.stepMask = m.stepMask or bit
                            val off = (b - 2.5f) * 120f
                            onNapalmDrop(m.targetX + m.dirX * off, m.targetY + m.dirY * off)
                        }
                    }
                }
                AirMissionKind.GAS_DROP,
                AirMissionKind.CRUISE_STRIKE,
                AirMissionKind.THERMOBARIC_STRIKE -> {
                    if (!m.payloadDropped && t >= 0.5f) {
                        m.payloadDropped = true
                        onSingleStrike(m)
                    }
                }
            }
            if (m.progress >= 1f) it.remove()
        }
    }

    fun selectVehicleAt(x: Float, y: Float, radius: Float = 52f): VehicleState? =
        vehicles.minByOrNull { hypot(it.x - x, it.y - y) }
            ?.takeIf { hypot(it.x - x, it.y - y) <= radius }
}
