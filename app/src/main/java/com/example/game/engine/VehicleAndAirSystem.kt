package com.example.game.engine

import com.example.data.model.Vec2
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class VehicleKind { EVAC_BUS, TANK, BATTLESHIP }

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
    val maxPassengers: Int = 30,
    var ammo: Float = 12f,
    val maxAmmo: Float = 12f,
    var resupplying: Boolean = false,
    var kills: Int = 0,
    var returningToZone: Boolean = false,
    var prevX: Float = x,
    var prevY: Float = y,
    var stuckTimer: Float = 0f,
    var detourTimer: Float = 0f,
    var detourX: Float = 0f,
    var detourY: Float = 0f
)

class GunshipUnit(
    var active: Boolean = false,
    var centerX: Float = 0f,
    var centerY: Float = 0f,
    var x: Float = 0f,
    var y: Float = 0f,
    var angle: Float = 0f,
    var life: Float = 0f,
    var fireTimer: Float = 0f
)

enum class AirMissionKind { PARATROOPERS, AIRSTRIKE, CARPET_BOMB }

class AirMission(
    val kind: AirMissionKind,
    var x: Float,
    var y: Float,
    val startX: Float,
    val startY: Float,
    val targetX: Float,
    val targetY: Float,
    val endX: Float,
    val endY: Float,
    var progress: Float = 0f,
    val duration: Float = 3.2f,
    var payloadDropped: Boolean = false,
    var bombsDroppedMask: Int = 0
)

/**
 * Vehículos v4.0:
 * - Autobús inteligente anti-atasco con detector de esquina + flujo terrestre (carga hasta 30 civiles rápido).
 * - Tanque móvil con cañón que derrumba edificios.
 * - Acorazado naval de demolición en agua.
 * - Gunship, Paracaidistas, Bombardeo Aéreo y Bombardeo de Saturación Pesada (5 bombas).
 */
class VehicleAndAirSystem {
    val vehicles = ArrayList<VehicleState>(24)
    val gunships = Array(5) { GunshipUnit() }
    val airMissions = ArrayList<AirMission>(8)
    private var nextVehicleId = 1
    private val rng = Random(4207L)

    fun clear() {
        vehicles.clear()
        airMissions.clear()
        gunships.forEach { it.active = false }
    }

    fun spawnVehicle(kind: VehicleKind, x: Float, y: Float): VehicleState {
        val hp = when (kind) {
            VehicleKind.EVAC_BUS -> 380f
            VehicleKind.TANK -> 720f
            VehicleKind.BATTLESHIP -> 1300f
        }
        val maxAmmo = when (kind) {
            VehicleKind.EVAC_BUS -> 0f
            VehicleKind.TANK -> 12f
            VehicleKind.BATTLESHIP -> 24f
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

    fun launchGunship(cx: Float, cy: Float): Boolean {
        val slot = gunships.firstOrNull { !it.active } ?: return false
        slot.active = true; slot.centerX = cx; slot.centerY = cy
        slot.angle = 0f; slot.life = 14f; slot.fireTimer = 0f
        slot.x = cx + 130f; slot.y = cy
        return true
    }

    fun launchAirMission(kind: AirMissionKind, targetX: Float, targetY: Float, worldSize: Float) {
        val startX = -180f
        val startY = (targetY - 260f).coerceIn(140f, worldSize - 140f)
        val endX = worldSize + 200f
        val endY = (targetY + 260f).coerceIn(140f, worldSize - 140f)
        airMissions.add(
            AirMission(
                kind = kind, x = startX, y = startY,
                startX = startX, startY = startY,
                targetX = targetX, targetY = targetY,
                endX = endX, endY = endY,
                duration = when (kind) {
                    AirMissionKind.CARPET_BOMB -> 3.8f
                    AirMissionKind.AIRSTRIKE -> 2.9f
                    AirMissionKind.PARATROOPERS -> 3.2f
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
        onFireShell: (VehicleState, Float, Float, Float, Float) -> Unit,
        onCrushZombie: (Int, VehicleState) -> Unit,
        onUnloadCivilians: (Int) -> Unit
    ) {
        val it = vehicles.iterator()
        while (it.hasNext()) {
            val v = it.next()
            if (v.hp <= 0f) { it.remove(); continue }
            if (v.fireCooldown > 0f) v.fireCooldown -= dt

            // Recarga dentro del rango visible de un Depósito de Suministros
            if (v.maxAmmo > 0f && buildings.isInSupplyRange(v.x, v.y)) {
                v.ammo = (v.ammo + dt * (if (v.kind == VehicleKind.TANK) 3.5f else 5.0f)).coerceAtMost(v.maxAmmo)
                if (v.resupplying && v.ammo >= v.maxAmmo * 0.9f) v.resupplying = false
            }

            when (v.kind) {
                VehicleKind.EVAC_BUS -> updateBus(v, dt, world, zones, pool, onUnloadCivilians)
                VehicleKind.TANK -> updateTank(v, dt, world, buildings, pool, onFireShell, onCrushZombie)
                VehicleKind.BATTLESHIP -> updateBattleship(v, dt, world, buildings, pool, onFireShell)
            }
        }
    }

    private fun updateBus(
        v: VehicleState,
        dt: Float,
        world: WorldMapSystem,
        zones: SafeZoneManager,
        pool: EntityPool,
        onUnloadCivilians: (Int) -> Unit
    ) {
        // Recoger continuamente cualquier civil cercano al pasar por calles (rápido, sin frenar)
        if (v.passengers < v.maxPassengers) {
            pool.queryCivilians(v.x, v.y, 110f) { cIdx ->
                if (v.passengers < v.maxPassengers && pool.state[cIdx] == EntityPool.STATE_CIVILIAN &&
                    !zones.isInsideAnySafeZone(pool.x[cIdx], pool.y[cIdx])
                ) {
                    pool.despawn(cIdx)
                    v.passengers++
                }
            }
        }

        val zone = zones.nearestActiveZone(v.x, v.y)
        if (zone != null && (v.passengers >= v.maxPassengers || (v.passengers >= 14 && v.returningToZone))) {
            val gate = zones.nearestGate(v.x, v.y)
            v.targetX = gate?.x ?: zone.centerX
            v.targetY = gate?.y ?: zone.centerY
            val flow = world.sampleLandFlowDir(v.x, v.y)
            moveVehicleSmart(v, dt, 195f, world, waterOnly = false, hintDir = flow)
            if (hypot(v.x - v.targetX, v.y - v.targetY) < 88f || zones.isInsideAnySafeZone(v.x, v.y)) {
                onUnloadCivilians(v.passengers)
                v.passengers = 0
                v.returningToZone = false
            }
            return
        }

        // Buscar el grupo más cercano de civiles fuera de zona segura
        var bestCiv = -1
        var bestD = 1800f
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
        onFireShell: (VehicleState, Float, Float, Float, Float) -> Unit,
        onCrushZombie: (Int, VehicleState) -> Unit
    ) {
        if (v.ammo < 1f) {
            v.resupplying = true
            val depot = buildings.nearestSupplyDepot(v.x, v.y)
            if (depot != null) {
                v.targetX = depot.centerX
                v.targetY = depot.centerY
                val flow = world.sampleLandFlowDir(v.x, v.y)
                moveVehicleSmart(v, dt, 138f, world, waterOnly = false, hintDir = flow)
            }
            return
        }
        moveVehicleSmart(v, dt, 125f, world, waterOnly = false, hintDir = null)
        pool.queryZombies(v.x, v.y, 34f) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) onCrushZombie(zIdx, v)
        }
        if (v.fireCooldown > 0f) return
        var bestZ = -1; var bestD = 580f
        pool.queryZombies(v.x, v.y, 580f) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) {
                val d = hypot(pool.x[zIdx] - v.x, pool.y[zIdx] - v.y)
                if (d < bestD) { bestD = d; bestZ = zIdx }
            }
        }
        if (bestZ != -1) {
            v.fireCooldown = 1.45f
            v.ammo = (v.ammo - 1f).coerceAtLeast(0f)
            v.angle = atan2(pool.y[bestZ] - v.y, pool.x[bestZ] - v.x)
            onFireShell(v, pool.x[bestZ], pool.y[bestZ], 125f, 220f)
        }
    }

    private fun updateBattleship(
        v: VehicleState,
        dt: Float,
        world: WorldMapSystem,
        buildings: BuildingRoleSystem,
        pool: EntityPool,
        onFireShell: (VehicleState, Float, Float, Float, Float) -> Unit
    ) {
        moveVehicleSmart(v, dt, 58f, world, waterOnly = true, hintDir = null)
        // Acorazado recarga lento desde suministro naval o rápido cerca de Depósito
        if (!buildings.isInSupplyRange(v.x, v.y)) {
            v.ammo = (v.ammo + dt * 0.45f).coerceAtMost(v.maxAmmo)
        }
        if (v.fireCooldown > 0f || v.ammo < 1f) return
        var bestZ = -1; var bestD = 1350f
        pool.queryZombies(v.x, v.y, 1350f) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) {
                val d = hypot(pool.x[zIdx] - v.x, pool.y[zIdx] - v.y)
                if (d < bestD) { bestD = d; bestZ = zIdx }
            }
        }
        if (bestZ != -1) {
            v.fireCooldown = 2.2f
            v.ammo = (v.ammo - 1f).coerceAtLeast(0f)
            val tx = pool.x[bestZ]; val ty = pool.y[bestZ]
            v.angle = atan2(ty - v.y, tx - v.x)
            onFireShell(v, tx, ty, 165f, 320f)
            onFireShell(v, tx + 48f, ty - 38f, 145f, 240f)
        }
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
            v.detourTimer -= dt
            baseX = v.detourX
            baseY = v.detourY
        } else if (hintDir != null && dist > 140f) {
            baseX = hintDir.x * 0.78f + (dx / dist) * 0.22f
            baseY = hintDir.y * 0.78f + (dy / dist) * 0.22f
        } else {
            baseX = dx / dist
            baseY = dy / dist
        }

        val bLen = hypot(baseX, baseY).coerceAtLeast(0.01f)
        val nx = baseX / bLen
        val ny = baseY / bLen
        val sx = v.x + nx * speed * dt
        val sy = v.y + ny * speed * dt
        val canMove = if (waterOnly) world.isNavigableWater(sx, sy) else world.isWalkable(sx, sy)

        if (canMove) {
            v.x = sx; v.y = sy; v.angle = atan2(ny, nx)
        } else {
            // Probar deslizamiento y ángulos de rodeo para NO girar en círculos en una esquina
            val tryAngles = floatArrayOf(0.8f, -0.8f, 1.45f, -1.45f, 2.2f, -2.2f)
            val baseAng = atan2(ny, nx)
            var moved = false
            for (off in tryAngles) {
                val ax = cos(baseAng + off)
                val ay = sin(baseAng + off)
                val tx = v.x + ax * speed * dt
                val ty = v.y + ay * speed * dt
                if (if (waterOnly) world.isNavigableWater(tx, ty) else world.isWalkable(tx, ty)) {
                    v.x = tx; v.y = ty; v.angle = baseAng + off
                    if (v.detourTimer <= 0f) {
                        v.detourX = ax; v.detourY = ay; v.detourTimer = 0.6f
                    }
                    moved = true
                    break
                }
            }
            if (!moved && !waterOnly) {
                val tryX = world.isWalkable(sx, v.y)
                val tryY = world.isWalkable(v.x, sy)
                if (tryX) v.x = sx else if (tryY) v.y = sy
            }
        }

        v.stuckTimer += dt
        if (v.stuckTimer >= 0.7f) {
            v.stuckTimer = 0f
            val movedDist = hypot(v.x - v.prevX, v.y - v.prevY)
            v.prevX = v.x; v.prevY = v.y
            if (movedDist < 22f) {
                val ang = atan2(dy, dx) + (if (rng.nextBoolean()) 1.57f else -1.57f)
                v.detourX = cos(ang)
                v.detourY = sin(ang)
                v.detourTimer = 1.15f
            }
        }
    }

    fun stepAir(
        dt: Float,
        pool: EntityPool,
        onGunshipShot: (Float, Float, Int) -> Unit,
        onDropParatroopers: (Float, Float) -> Unit,
        onDropAirstrike: (Float, Float) -> Unit,
        onCarpetBombImpact: (Float, Float) -> Unit
    ) {
        for (g in gunships) {
            if (!g.active) continue
            g.life -= dt
            if (g.life <= 0f) { g.active = false; continue }
            g.angle += dt * 1.5f
            g.x = g.centerX + cos(g.angle) * 130f
            g.y = g.centerY + sin(g.angle) * 130f
            g.fireTimer -= dt
            if (g.fireTimer <= 0f) {
                g.fireTimer = 0.10f
                var target = -1; var bestD = 380f
                pool.queryZombies(g.centerX, g.centerY, 380f) { zIdx ->
                    if (EntityPool.isZombie(pool.state[zIdx])) {
                        val d = hypot(pool.x[zIdx] - g.centerX, pool.y[zIdx] - g.centerY)
                        if (d < bestD) { bestD = d; target = zIdx }
                    }
                }
                if (target != -1) onGunshipShot(g.x, g.y, target)
            }
        }

        val it = airMissions.iterator()
        while (it.hasNext()) {
            val m = it.next()
            m.progress += dt / m.duration
            val t = m.progress.coerceIn(0f, 1f)
            m.x = m.startX + (m.endX - m.startX) * t
            m.y = m.startY + (m.endY - m.startY) * t

            if (m.kind == AirMissionKind.CARPET_BOMB) {
                val offsets = floatArrayOf(-260f, -130f, 0f, 130f, 260f)
                val ts = floatArrayOf(0.36f, 0.42f, 0.48f, 0.54f, 0.60f)
                for (b in 0 until 5) {
                    val bit = 1 shl b
                    if ((m.bombsDroppedMask and bit) == 0 && t >= ts[b]) {
                        m.bombsDroppedMask = m.bombsDroppedMask or bit
                        onCarpetBombImpact(m.targetX + offsets[b], m.targetY + (b - 2) * 26f)
                    }
                }
            } else if (!m.payloadDropped && t >= 0.48f) {
                m.payloadDropped = true
                when (m.kind) {
                    AirMissionKind.PARATROOPERS -> onDropParatroopers(m.targetX, m.targetY)
                    AirMissionKind.AIRSTRIKE -> onDropAirstrike(m.targetX, m.targetY)
                    AirMissionKind.CARPET_BOMB -> Unit
                }
            }
            if (m.progress >= 1f) it.remove()
        }
    }

    fun selectVehicleAt(x: Float, y: Float, radius: Float = 48f): VehicleState? {
        val hit = vehicles.minByOrNull { hypot(it.x - x, it.y - y) } ?: return null
        return if (hypot(hit.x - x, hit.y - y) <= radius) hit else null
    }
}
