package com.example.game.engine

import com.example.data.model.DifficultyLevel
import com.example.data.model.EquipmentCard
import com.example.data.model.Vec2
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class TracerSegment(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val colorHex: Long
)

interface CombatCallbacks {
    fun onDamageZombie(zIdx: Int, dmg: Float, sourceLabel: String, sourceColor: Long, buildingId: Int = -1, streetId: Int = -1)
    fun onDetonateExplosion(
        cx: Float, cy: Float, radius: Float, dmg: Float,
        sourceLabel: String, sourceColor: Long,
        canDamageBuildings: Boolean, leavesFire: Boolean,
        buildingId: Int = -1, streetId: Int = -1
    )
    fun onSpawnRailBeam(x1: Float, y1: Float, x2: Float, y2: Float, colorHex: Long)
    fun onBuildingOverrun(b: OccupiedBuilding)
    fun onBarrierDestroyed(u: StreetUnit)
    fun onCivilianInfected(x: Float, y: Float)
    fun onTracer(x1: Float, y1: Float, x2: Float, y2: Float, colorHex: Long)
}

/**
 * Núcleo de combate táctico y movimiento de agentes v7.0:
 * - Sobrevivientes visibles permanentes (blancos en calle, verdes en zona segura), guiados por Corredores y Espera.
 * - Zombis cazan sobrevivientes vivos prioritariamente, rompen barreras/muros/puertas y detonan (Explosivos).
 * - Todas las armas de edificio (Guarnición, Francotirador con bono de altura, Torreta sin recarga,
 *   Mortero, Mortero Incendiario, Lanzallamas, MLRS, Railgun, Radio, Suministros) + Obuses.
 */
object AgentSteerAndCombat {

    fun stepBuildingWeapons(
        dt: Float,
        buildings: BuildingRoleSystem,
        zones: SafeZoneManager,
        hazards: HazardAndBridgeSystem,
        pool: EntityPool,
        hpScale: Float,
        cb: CombatCallbacks
    ) {
        for (b in buildings.buildings) {
            if (b.isDestroyed) continue
            if (b.rallyBuffTimer > 0f) b.rallyBuffTimer -= dt
            val card = b.assignedCard ?: continue

            if (card == EquipmentCard.SUPPLY_DEPOT) {
                val repairAmt = (16f + b.upgradeLevel * 6f) * dt
                zones.repairWallsNear(b.centerX, b.centerY, b.effectiveRange(), repairAmt)
                for (u in hazards.streetUnits) {
                    if (u.card == EquipmentCard.BARRIER && u.hp > 0f && hypot(u.x - b.centerX, u.y - b.centerY) <= b.effectiveRange()) {
                        u.hp = min(u.maxHp, u.hp + repairAmt)
                    } else if (u.card == EquipmentCard.HOWITZER && hypot(u.x - b.centerX, u.y - b.centerY) <= b.effectiveRange()) {
                        u.ammo = min(u.maxAmmo, u.ammo + dt * 2.2f)
                    }
                }
                continue
            }

            if (card == EquipmentCard.RADIO_TOWER) continue

            // Recarga de munición en edificios: TORRETA NUNCA RECARGA
            if (b.ammo < b.maxAmmo && card.canResupply) {
                val inSupply = buildings.isInSupplyRange(b.centerX, b.centerY)
                if (b.ammo <= 0f) {
                    b.reloadTimer += dt * (if (inSupply) 2.2f else 0.72f)
                    if (b.reloadTimer >= 3.2f) {
                        b.ammo = b.maxAmmo
                        b.reloadTimer = 0f
                    }
                } else if (inSupply) {
                    b.ammo = min(b.maxAmmo, b.ammo + dt * 3.5f)
                }
            }

            if (b.fireCooldown > 0f) b.fireCooldown -= dt
            if (b.ammo < 1f || b.fireCooldown > 0f) continue

            val radioBoost = buildings.isInRadioRange(b.centerX, b.centerY)
            val range = b.effectiveRange(radioBoost)
            val targetIdx = findBuildingTarget(card, b.centerX, b.centerY, range, pool) ?: continue

            b.ammo = (b.ammo - 1f).coerceAtLeast(0f)
            b.fireCooldown = 1f / b.effectiveFireRate().coerceAtLeast(0.1f)
            val tx = pool.x[targetIdx]
            val ty = pool.y[targetIdx]
            b.aimAngle = atan2(ty - b.centerY, tx - b.centerX)
            val dmg = b.effectiveDamage()

            when (card) {
                EquipmentCard.GARRISON, EquipmentCard.SNIPER, EquipmentCard.TURRET -> {
                    cb.onTracer(b.centerX, b.centerY, tx, ty, card.colorHex)
                    cb.onDamageZombie(targetIdx, dmg, card.title, card.colorHex, buildingId = b.id)
                }
                EquipmentCard.FLAMETHROWER -> {
                    cb.onTracer(b.centerX, b.centerY, tx, ty, card.colorHex)
                    pool.queryZombies(tx, ty, card.blastRadius) { zIdx ->
                        if (EntityPool.isZombie(pool.state[zIdx]) && hypot(pool.x[zIdx] - tx, pool.y[zIdx] - ty) <= card.blastRadius) {
                            cb.onDamageZombie(zIdx, dmg, card.title, card.colorHex, buildingId = b.id)
                        }
                    }
                    if (hazards.firePools.size < 40) {
                        hazards.addFirePool(tx, ty, 58f, 3.6f, 24f)
                    }
                }
                EquipmentCard.MORTAR, EquipmentCard.FIRE_MORTAR -> {
                    hazards.projectiles.add(
                        ProjectileVisual(
                            x = b.centerX, y = b.centerY,
                            startX = b.centerX, startY = b.centerY,
                            targetX = tx, targetY = ty,
                            speed = 540f,
                            damage = dmg,
                            blastRadius = card.blastRadius + (if (b.upgradeLevel >= 2) 20f else 0f),
                            isExplosive = true,
                            leavesFire = card == EquipmentCard.FIRE_MORTAR,
                            safeFriendly = false,
                            sourceLabel = card.title,
                            sourceColor = card.colorHex,
                            sourceBuildingId = b.id
                        )
                    )
                }
                EquipmentCard.MLRS -> {
                    val offsets = floatArrayOf(-55f, 0f, 55f, -25f)
                    for (k in 0 until 4) {
                        if (k > 0 && b.ammo >= 1f) b.ammo -= 0.5f
                        val ox = tx + offsets[k]
                        val oy = ty + offsets[(k + 1) % 4]
                        hazards.projectiles.add(
                            ProjectileVisual(
                                x = b.centerX, y = b.centerY,
                                startX = b.centerX, startY = b.centerY,
                                targetX = ox, targetY = oy,
                                speed = 680f,
                                damage = dmg,
                                blastRadius = card.blastRadius,
                                isExplosive = true,
                                leavesFire = false,
                                safeFriendly = false,
                                sourceLabel = card.title,
                                sourceColor = card.colorHex,
                                sourceBuildingId = b.id
                            )
                        )
                    }
                }
                EquipmentCard.RAILGUN -> {
                    val ang = b.aimAngle
                    val ex = b.centerX + cos(ang) * range
                    val ey = b.centerY + sin(ang) * range
                    cb.onSpawnRailBeam(b.centerX, b.centerY, ex, ey, card.colorHex)
                    // Daño perforante en toda la línea de tiro
                    val steps = 14
                    val hitSet = HashSet<Int>()
                    for (s in 1..steps) {
                        val t = s.toFloat() / steps
                        val px = b.centerX + (ex - b.centerX) * t
                        val py = b.centerY + (ey - b.centerY) * t
                        pool.queryZombies(px, py, 36f) { zIdx ->
                            if (EntityPool.isZombie(pool.state[zIdx]) && hitSet.add(zIdx)) {
                                cb.onDamageZombie(zIdx, dmg, card.title, card.colorHex, buildingId = b.id)
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    private fun findBuildingTarget(
        card: EquipmentCard,
        cx: Float,
        cy: Float,
        range: Float,
        pool: EntityPool
    ): Int? {
        var best = -1
        var bestScore = Float.NEGATIVE_INFINITY
        pool.queryZombies(cx, cy, range) { zIdx ->
            val st = pool.state[zIdx]
            if (!EntityPool.isZombie(st)) return@queryZombies
            val d = hypot(pool.x[zIdx] - cx, pool.y[zIdx] - cy)
            if (d > range) return@queryZombies
            val score = if (card == EquipmentCard.SNIPER) {
                val mutatedBonus = if (EntityPool.isMutatedPriority(st)) 2000f else 0f
                mutatedBonus + pool.hp[zIdx] - d * 0.25f
            } else {
                -d
            }
            if (score > bestScore) {
                bestScore = score
                best = zIdx
            }
        }
        return if (best != -1) best else null
    }

    fun stepStreetHowitzers(
        dt: Float,
        hazards: HazardAndBridgeSystem,
        buildings: BuildingRoleSystem,
        pool: EntityPool
    ) {
        for (u in hazards.streetUnits) {
            if (u.hp <= 0f || u.card != EquipmentCard.HOWITZER) continue
            if (u.rallyBuffTimer > 0f) u.rallyBuffTimer -= dt
            if (u.fireCooldown > 0f) u.fireCooldown -= dt
            if (u.ammo < u.maxAmmo && buildings.isInSupplyRange(u.x, u.y)) {
                u.ammo = min(u.maxAmmo, u.ammo + dt * 2.5f)
            }
            if (u.fireCooldown > 0f || u.ammo < 1f) continue

            val range = EquipmentCard.HOWITZER.range * (if (buildings.isInRadioRange(u.x, u.y)) 1.25f else 1f)
            var bestZ = -1; var bestD = range
            pool.queryZombies(u.x, u.y, range) { zIdx ->
                if (EntityPool.isZombie(pool.state[zIdx])) {
                    val d = hypot(pool.x[zIdx] - u.x, pool.y[zIdx] - u.y)
                    if (d < bestD) { bestD = d; bestZ = zIdx }
                }
            }
            if (bestZ != -1) {
                u.ammo -= 1f
                val rallyMult = if (u.rallyBuffTimer > 0f) 0.55f else 1f
                u.fireCooldown = (1f / EquipmentCard.HOWITZER.fireRate) * rallyMult
                val tx = pool.x[bestZ]; val ty = pool.y[bestZ]
                u.aimAngle = atan2(ty - u.y, tx - u.x)
                hazards.projectiles.add(
                    ProjectileVisual(
                        x = u.x, y = u.y, startX = u.x, startY = u.y,
                        targetX = tx, targetY = ty, speed = 510f,
                        damage = EquipmentCard.HOWITZER.damage,
                        blastRadius = EquipmentCard.HOWITZER.blastRadius,
                        isExplosive = true, leavesFire = false, safeFriendly = false,
                        sourceLabel = EquipmentCard.HOWITZER.title,
                        sourceColor = EquipmentCard.HOWITZER.colorHex,
                        sourceStreetUnitId = u.id
                    )
                )
            }
        }
    }

    fun stepAgents(
        dt: Float,
        world: WorldMapSystem,
        zones: SafeZoneManager,
        buildings: BuildingRoleSystem,
        hazards: HazardAndBridgeSystem,
        pool: EntityPool,
        difficulty: DifficultyLevel,
        rng: Random,
        cb: CombatCallbacks
    ) {
        val radioList = buildings.buildings.filter { it.isOccupied && it.assignedCard == EquipmentCard.RADIO_TOWER }
        val maxWater = pool.highWaterMark

        for (i in 0 until maxWater) {
            val st = pool.state[i]
            if (st == EntityPool.STATE_EMPTY) continue
            if (pool.slowTimer[i] > 0f) pool.slowTimer[i] = max(0f, pool.slowTimer[i] - dt)
            if (pool.timer[i] > 0f) pool.timer[i] -= dt

            when (st) {
                EntityPool.STATE_CIVILIAN -> stepCivilian(i, dt, world, zones, radioList, pool, rng)
                EntityPool.STATE_SOLDIER,
                EntityPool.STATE_POLICE,
                EntityPool.STATE_PARATROOPER -> stepFriendlyTroop(i, dt, world, zones, buildings, pool, rng, cb)
                else -> stepZombie(i, st, dt, world, zones, buildings, hazards, pool, difficulty, rng, cb)
            }
        }
    }

    private fun stepCivilian(
        idx: Int,
        dt: Float,
        world: WorldMapSystem,
        zones: SafeZoneManager,
        radios: List<OccupiedBuilding>,
        pool: EntityPool,
        rng: Random
    ) {
        val x = pool.x[idx]
        val y = pool.y[idx]
        val inSafe = zones.isInsideAnySafeZone(x, y)

        if (inSafe) {
            // Sobrevivientes visibles dentro de la zona segura (verdes): patrullan suavemente sin desaparecer
            if (rng.nextFloat() < 0.04f) {
                val ang = rng.nextFloat() * 6.2831855f
                pool.vx[idx] = cos(ang) * 24f
                pool.vy[idx] = sin(ang) * 24f
            }
            val nx = (x + pool.vx[idx] * dt).coerceIn(30f, world.worldSize - 30f)
            val ny = (y + pool.vy[idx] * dt).coerceIn(30f, world.worldSize - 30f)
            if (world.isWalkable(nx, ny) && zones.isInsideAnySafeZone(nx, ny)) {
                pool.x[idx] = nx; pool.y[idx] = ny
            }
            return
        }

        // Huir de zombis cercanos
        var fleeX = 0f; var fleeY = 0f
        pool.queryZombies(x, y, 160f) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) {
                val dx = x - pool.x[zIdx]; val dy = y - pool.y[zIdx]
                val d = hypot(dx, dy)
                if (d in 1f..160f) {
                    fleeX += (dx / d) * (1f - d / 160f)
                    fleeY += (dy / d) * (1f - d / 160f)
                }
            }
        }

        var dirX = 0f; var dirY = 0f
        val waitPt = zones.nearestWaitPoint(x, y)
        val corridorTarget = zones.sampleCorridorGuide(x, y)
        val zone = zones.nearestActiveZone(x, y)

        when {
            hypot(fleeX, fleeY) > 0.2f -> {
                dirX = fleeX; dirY = fleeY
            }
            waitPt != null && hypot(waitPt.x - x, waitPt.y - y) < 300f -> {
                val d = hypot(waitPt.x - x, waitPt.y - y)
                if (d > 48f) { dirX = waitPt.x - x; dirY = waitPt.y - y }
                else return // esperando en Punto de Espera
            }
            corridorTarget != null -> {
                dirX = corridorTarget.x - x; dirY = corridorTarget.y - y
            }
            zone != null -> {
                val gate = zones.nearestGate(x, y)
                val radioBoost = radios.any { hypot(it.centerX - x, it.centerY - y) <= it.effectiveRange() }
                val nearGate = gate != null && hypot(gate.x - x, gate.y - y) < 85f
                val targetX = if (nearGate || gate == null) zone.centerX else gate.x
                val targetY = if (nearGate || gate == null) zone.centerY else gate.y
                if (nearGate || radioBoost || hypot(targetX - x, targetY - y) < 1150f) {
                    val flow = world.sampleLandFlowDir(x, y)
                    val dx = targetX - x
                    val dy = targetY - y
                    val dl = hypot(dx, dy).coerceAtLeast(1f)
                    if (nearGate) {
                        dirX = dx / dl; dirY = dy / dl
                    } else {
                        dirX = (flow?.x ?: (dx / dl)) * 0.65f + (dx / dl) * 0.35f
                        dirY = (flow?.y ?: (dy / dl)) * 0.65f + (dy / dl) * 0.35f
                    }
                }
            }
        }

        if (dirX == 0f && dirY == 0f) {
            if (rng.nextFloat() < 0.03f) {
                val ang = rng.nextFloat() * 6.2831855f
                pool.vx[idx] = cos(ang) * 34f
                pool.vy[idx] = sin(ang) * 34f
            }
            val nx = (x + pool.vx[idx] * dt).coerceIn(30f, world.worldSize - 30f)
            val ny = (y + pool.vy[idx] * dt).coerceIn(30f, world.worldSize - 30f)
            if (world.isWalkable(nx, ny) && !zones.isBlockedByPerimeter(nx, ny, isZombie = false)) {
                pool.x[idx] = nx; pool.y[idx] = ny
            }
            return
        }

        val len = hypot(dirX, dirY).coerceAtLeast(0.01f)
        val spd = 76f
        val nx = (x + (dirX / len) * spd * dt).coerceIn(30f, world.worldSize - 30f)
        val ny = (y + (dirY / len) * spd * dt).coerceIn(30f, world.worldSize - 30f)
        if (world.isWalkable(nx, ny) && !zones.isBlockedByPerimeter(nx, ny, isZombie = false)) {
            pool.x[idx] = nx; pool.y[idx] = ny
        } else if (world.isWalkable(nx, y)) {
            pool.x[idx] = nx
        } else if (world.isWalkable(x, ny)) {
            pool.y[idx] = ny
        }
    }

    private fun stepFriendlyTroop(
        idx: Int,
        dt: Float,
        world: WorldMapSystem,
        zones: SafeZoneManager,
        buildings: BuildingRoleSystem,
        pool: EntityPool,
        rng: Random,
        cb: CombatCallbacks
    ) {
        if (pool.parachuteAlt[idx] > 0f) {
            pool.parachuteAlt[idx] = max(0f, pool.parachuteAlt[idx] - dt * 110f)
            return
        }
        val x = pool.x[idx]; val y = pool.y[idx]
        if (pool.ammo[idx] <= 0f && buildings.isInSupplyRange(x, y)) {
            pool.ammo[idx] = pool.maxAmmo[idx]
        }

        var bestZ = -1; var bestD = 320f
        pool.queryZombies(x, y, 320f) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) {
                val d = hypot(pool.x[zIdx] - x, pool.y[zIdx] - y)
                if (d < bestD) { bestD = d; bestZ = zIdx }
            }
        }
        if (bestZ != -1 && pool.timer[idx] <= 0f && pool.ammo[idx] >= 1f) {
            pool.timer[idx] = 0.42f
            pool.ammo[idx] -= 1f
            cb.onTracer(x, y, pool.x[bestZ], pool.y[bestZ], 0xFF38E08E)
            cb.onDamageZombie(bestZ, 38f, "Tropas en Calle", 0xFF38E08E)
            return
        }

        // Patrullar hacia el zombi más cercano
        var huntX = 0f; var huntY = 0f
        if (bestZ != -1 && bestD > 130f) {
            huntX = pool.x[bestZ] - x; huntY = pool.y[bestZ] - y
        } else if (bestZ == -1) {
            for (k in 0 until pool.highWaterMark step 11) {
                if (EntityPool.isZombie(pool.state[k])) {
                    huntX = pool.x[k] - x; huntY = pool.y[k] - y; break
                }
            }
        }
        val len = hypot(huntX, huntY)
        if (len > 20f) {
            val spd = 92f
            val nx = (x + (huntX / len) * spd * dt).coerceIn(30f, world.worldSize - 30f)
            val ny = (y + (huntY / len) * spd * dt).coerceIn(30f, world.worldSize - 30f)
            if (world.isWalkable(nx, ny) && !zones.isBlockedByPerimeter(nx, ny, isZombie = false)) {
                pool.x[idx] = nx; pool.y[idx] = ny
            } else if (rng.nextFloat() < 0.25f) {
                if (world.isWalkable(nx, y)) pool.x[idx] = nx else if (world.isWalkable(x, ny)) pool.y[idx] = ny
            }
        }
    }

    private fun stepZombie(
        idx: Int,
        st: Byte,
        dt: Float,
        world: WorldMapSystem,
        zones: SafeZoneManager,
        buildings: BuildingRoleSystem,
        hazards: HazardAndBridgeSystem,
        pool: EntityPool,
        difficulty: DifficultyLevel,
        rng: Random,
        cb: CombatCallbacks
    ) {
        val x = pool.x[idx]; val y = pool.y[idx]
        val isAmph = st == EntityPool.STATE_ZOMBIE_AMPHIBIOUS
        val isExplosive = st == EntityPool.STATE_ZOMBIE_EXPLOSIVE
        val baseSpd = when (st) {
            EntityPool.STATE_ZOMBIE_RUNNER -> 118f
            EntityPool.STATE_ZOMBIE_AMPHIBIOUS -> 84f
            EntityPool.STATE_ZOMBIE_BRUTE -> 58f
            EntityPool.STATE_ZOMBIE_EXPLOSIVE -> 86f
            else -> 78f
        } * difficulty.speedScale * (if (pool.slowTimer[idx] > 0f) 0.35f else 1f)

        // 1) Buscar sobrevivientes vivos prioritariamente
        var targetCiv = -1
        var bestCivD = 460f
        pool.queryCivilians(x, y, 460f) { cIdx ->
            if (pool.state[cIdx] == EntityPool.STATE_CIVILIAN) {
                val d = hypot(pool.x[cIdx] - x, pool.y[cIdx] - y)
                if (d < bestCivD) { bestCivD = d; targetCiv = cIdx }
            }
        }
        if (targetCiv != -1 && bestCivD <= 22f) {
            val cx = pool.x[targetCiv]; val cy = pool.y[targetCiv]
            pool.despawn(targetCiv)
            cb.onCivilianInfected(cx, cy)
            return
        }

        // 2) Dirección de movimiento: civil cercano -> flow field -> zona segura cercana
        var dirX = 0f; var dirY = 0f
        if (targetCiv != -1) {
            val dx = pool.x[targetCiv] - x; val dy = pool.y[targetCiv] - y
            val len = hypot(dx, dy).coerceAtLeast(0.01f)
            dirX = dx / len; dirY = dy / len
        } else {
            val flow = if (isAmph) world.sampleAmphibiousFlowDir(x, y) else world.sampleLandFlowDir(x, y)
            if (flow != null) {
                dirX = flow.x; dirY = flow.y
            } else {
                val z = zones.nearestActiveZone(x, y)
                if (z != null) {
                    val dx = z.centerX - x; val dy = z.centerY - y
                    val len = hypot(dx, dy).coerceAtLeast(0.01f)
                    dirX = dx / len; dirY = dy / len
                }
            }
        }

        if (dirX == 0f && dirY == 0f) return
        val nx = (x + dirX * baseSpd * dt).coerceIn(28f, world.worldSize - 28f)
        val ny = (y + dirY * baseSpd * dt).coerceIn(28f, world.worldSize - 28f)

        // 3) Barricadas en calle
        val barrier = hazards.nearestBarrier(nx, ny, 24f)
        if (barrier != null) {
            if (isExplosive) {
                detonateExplosiveZombie(idx, x, y, pool, cb)
            } else {
                val dmg = (if (st == EntityPool.STATE_ZOMBIE_BRUTE) 95f else 36f) * difficulty.damageScale * dt
                barrier.hp -= dmg
                if (barrier.hp <= 0f) cb.onBarrierDestroyed(barrier)
            }
            return
        }

        // 4) Muros y puertas de Zona Segura
        if (zones.isBlockedByPerimeter(nx, ny, isZombie = true)) {
            if (isExplosive) {
                detonateExplosiveZombie(idx, nx, ny, pool, cb)
            } else {
                val wallDmg = (if (st == EntityPool.STATE_ZOMBIE_BRUTE) 105f else 42f) * difficulty.damageScale * dt
                zones.damagePerimeterNear(nx, ny, wallDmg)
            }
            return
        }

        // 5) Puertas de edificios ocupados cercanos
        val hitBldg = buildings.buildings.firstOrNull {
            !it.isDestroyed && it.isOccupied && hypot(it.centerX - nx, it.centerY - ny) <= 46f
        }
        if (hitBldg != null) {
            if (isExplosive) {
                hitBldg.doorHp -= 260f
                detonateExplosiveZombie(idx, nx, ny, pool, cb)
            } else {
                val dDmg = (if (st == EntityPool.STATE_ZOMBIE_BRUTE) 75f else 28f) * difficulty.damageScale * dt
                hitBldg.doorHp -= dDmg
            }
            if (hitBldg.doorHp <= 0f && !hitBldg.doorBreached) {
                hitBldg.doorBreached = true
                cb.onBuildingOverrun(hitBldg)
            }
            return
        }

        val canStep = if (isAmph) world.isWalkableAmphibious(nx, ny) else world.isWalkable(nx, ny)
        if (canStep) {
            pool.x[idx] = nx; pool.y[idx] = ny
        } else {
            if (if (isAmph) world.isWalkableAmphibious(nx, y) else world.isWalkable(nx, y)) {
                pool.x[idx] = nx
            } else if (if (isAmph) world.isWalkableAmphibious(x, ny) else world.isWalkable(x, ny)) {
                pool.y[idx] = ny
            } else if (rng.nextFloat() < 0.35f) {
                val sideAng = atan2(dirY, dirX) + (if (rng.nextBoolean()) 1.25f else -1.25f)
                val tx = (x + cos(sideAng) * baseSpd * dt).coerceIn(28f, world.worldSize - 28f)
                val ty = (y + sin(sideAng) * baseSpd * dt).coerceIn(28f, world.worldSize - 28f)
                if (if (isAmph) world.isWalkableAmphibious(tx, ty) else world.isWalkable(tx, ty)) {
                    pool.x[idx] = tx; pool.y[idx] = ty
                }
            }
        }
    }

    private fun detonateExplosiveZombie(
        zIdx: Int,
        cx: Float,
        cy: Float,
        pool: EntityPool,
        cb: CombatCallbacks
    ) {
        pool.despawn(zIdx)
        cb.onDetonateExplosion(
            cx = cx, cy = cy, radius = 115f, dmg = 410f,
            sourceLabel = "Zombi Explosivo", sourceColor = 0xFFFF2EE6,
            canDamageBuildings = true, leavesFire = false
        )
    }
}
