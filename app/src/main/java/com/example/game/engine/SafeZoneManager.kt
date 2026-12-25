package com.example.game.engine

import com.example.data.model.Vec2
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class SafeZonePolygon(
    val id: Int,
    val vertices: List<Vec2>,
    val centerX: Float,
    val centerY: Float,
    val areaSqMeters: Float,
    val enclosedBuildingCount: Int,
    val paidCost: Int,
    var fallen: Boolean = false,
    var breachCount: Int = 0,
    var integrity: Float = 100f
) {
    fun contains(x: Float, y: Float): Boolean =
        if (fallen) false else WorldMapSystem.pointInPoly(x, y, vertices)
}

class WallSegment(
    val id: Int,
    val zoneId: Int,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    var hp: Float = 1650f,
    val maxHp: Float = 1650f,
    val paidCost: Int = 0
) {
    val midX: Float get() = (x1 + x2) * 0.5f
    val midY: Float get() = (y1 + y2) * 0.5f
    val isDestroyed: Boolean get() = hp <= 0f
}

class GateStructure(
    val id: Int,
    val zoneId: Int,
    val x: Float,
    val y: Float,
    val dirX: Float,
    val dirY: Float,
    var isOpen: Boolean = true,
    var hp: Float = 1850f,
    val maxHp: Float = 1850f,
    val paidCost: Int = 0
)

class CorridorPath(
    val id: Int,
    val points: List<Vec2>
)

class WaitPoint(
    val id: Int,
    val x: Float,
    val y: Float,
    val radius: Float = 165f
)

/**
 * Zonas seguras poligonales con tope real de cobertura (29% o 37% con ventaja), máximo 4 zonas (5 con ventaja),
 * costo progresivo ($100 + contorno + área), puertas pasivas, Corredores [Q] y Puntos de Espera [E].
 */
class SafeZoneManager {
    val zones = ArrayList<SafeZonePolygon>(8)
    val walls = ArrayList<WallSegment>(380)
    val gates = ArrayList<GateStructure>(48)
    val corridors = ArrayList<CorridorPath>(24)
    val waitPoints = ArrayList<WaitPoint>(16)

    private var nextZoneId = 1
    private var nextWallId = 1
    private var nextGateId = 1
    private var nextCorridorId = 1
    private var nextWaitId = 1

    fun clear() {
        zones.clear()
        walls.clear()
        gates.clear()
        corridors.clear()
        waitPoints.clear()
    }

    fun calculatePerimeter(vertices: List<Vec2>): Float {
        if (vertices.size < 2) return 0f
        var sum = 0f
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            sum += hypot(b.x - a.x, b.y - a.y)
        }
        return sum
    }

    fun calculatePolygonArea(vertices: List<Vec2>): Float {
        if (vertices.size < 3) return 0f
        var sum = 0f
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            sum += (a.x * b.y) - (b.x * a.y)
        }
        return abs(sum) * 0.5f
    }

    fun activeCoverageRatio(worldSize: Float): Float {
        val totalArea = (worldSize * worldSize).coerceAtLeast(1f)
        val covered = zones.filter { !it.fallen }.sumOf { it.areaSqMeters.toDouble() }.toFloat()
        return (covered / totalArea).coerceIn(0f, 1f)
    }

    fun calculateZoneCost(vertices: List<Vec2>, enclosedBuildings: Int): Int {
        val perim = calculatePerimeter(vertices)
        val area = calculatePolygonArea(vertices)
        val contourCost = (perim * 0.22f).toInt()
        val areaCost = (area / 2600f).toInt()
        val bldgCost = enclosedBuildings * 10
        return (100 + contourCost + areaCost + bldgCost).coerceAtLeast(100)
    }

    fun canFitNewZone(
        vertices: List<Vec2>,
        worldSize: Float,
        maxZones: Int,
        maxCoverageRatio: Float
    ): Boolean {
        if (zones.count { !it.fallen } >= maxZones) return false
        if (!isValidPolygon(vertices, worldSize)) return false
        val newAreaRatio = calculatePolygonArea(vertices) / (worldSize * worldSize).coerceAtLeast(1f)
        return activeCoverageRatio(worldSize) + newAreaRatio <= maxCoverageRatio + 0.002f
    }

    fun isValidPolygon(vertices: List<Vec2>, worldSize: Float): Boolean {
        if (vertices.size < 3) return false
        if (vertices.any { it.x < 30f || it.y < 30f || it.x > worldSize - 30f || it.y > worldSize - 30f }) return false
        val perim = calculatePerimeter(vertices)
        val area = calculatePolygonArea(vertices)
        return perim in 260f..9000f && area >= 10_000f
    }

    fun addPolygonZone(
        vertices: List<Vec2>,
        enclosedBuildings: Int,
        paidCost: Int = calculateZoneCost(vertices, enclosedBuildings),
        hpScale: Float = 1f,
        addDefaultGate: Boolean = true
    ): SafeZonePolygon {
        var sx = 0f; var sy = 0f
        for (p in vertices) { sx += p.x; sy += p.y }
        val cx = sx / vertices.size
        val cy = sy / vertices.size
        val area = calculatePolygonArea(vertices)
        val zone = SafeZonePolygon(
            id = nextZoneId++,
            vertices = vertices.toList(),
            centerX = cx,
            centerY = cy,
            areaSqMeters = area,
            enclosedBuildingCount = enclosedBuildings,
            paidCost = paidCost
        )
        zones.add(zone)

        val segLen = 115f
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            buildEdge(zone.id, a.x, a.y, b.x, b.y, segLen, hpScale)
        }

        if (addDefaultGate && vertices.size >= 2) {
            val a = vertices[0]; val b = vertices[1]
            placeGateNear((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f, hpScale = hpScale, cost = 0)
            if (vertices.size >= 3) {
                val c = vertices[vertices.size / 2]
                val d = vertices[(vertices.size / 2 + 1) % vertices.size]
                placeGateNear((c.x + d.x) * 0.5f, (c.y + d.y) * 0.5f, hpScale = hpScale, cost = 0)
            }
        }
        return zone
    }

    fun addManualWall(x1: Float, y1: Float, x2: Float, y2: Float, hpScale: Float = 1f, cost: Int = MANUAL_WALL_COST): WallSegment {
        val w = WallSegment(
            id = nextWallId++,
            zoneId = -1,
            x1 = x1, y1 = y1, x2 = x2, y2 = y2,
            hp = 1650f * hpScale,
            maxHp = 1650f * hpScale,
            paidCost = cost
        )
        walls.add(w)
        return w
    }

    fun addCorridor(points: List<Vec2>): CorridorPath? {
        if (points.size < 2) return null
        val path = CorridorPath(id = nextCorridorId++, points = points.toList())
        corridors.add(path)
        return path
    }

    fun addWaitPoint(x: Float, y: Float): WaitPoint {
        val wp = WaitPoint(id = nextWaitId++, x = x, y = y)
        waitPoints.add(wp)
        return wp
    }

    fun refundAllZonesAndWalls(): Int {
        val total = zones.sumOf { it.paidCost } +
            walls.sumOf { it.paidCost } +
            gates.sumOf { it.paidCost }
        zones.clear()
        walls.clear()
        gates.clear()
        return total
    }

    private fun buildEdge(zoneId: Int, x1: Float, y1: Float, x2: Float, y2: Float, maxLen: Float, hpScale: Float) {
        val dist = hypot(x2 - x1, y2 - y1)
        val count = max(1, (dist / maxLen).toInt())
        val baseHp = 1650f * hpScale
        for (i in 0 until count) {
            val t0 = i.toFloat() / count
            val t1 = (i + 1).toFloat() / count
            walls.add(
                WallSegment(
                    id = nextWallId++,
                    zoneId = zoneId,
                    x1 = x1 + (x2 - x1) * t0,
                    y1 = y1 + (y2 - y1) * t0,
                    x2 = x1 + (x2 - x1) * t1,
                    y2 = y1 + (y2 - y1) * t1,
                    hp = baseHp,
                    maxHp = baseHp
                )
            )
        }
    }

    fun placeGateNear(x: Float, y: Float, hpScale: Float = 1f, cost: Int = GATE_COST): GateStructure? {
        var bestWall: WallSegment? = null
        var bestDist = 115f
        for (w in walls) {
            if (w.isDestroyed) continue
            if (w.zoneId != -1 && zones.none { it.id == w.zoneId && !it.fallen }) continue
            val d = pointToSegDist(x, y, w.x1, w.y1, w.x2, w.y2)
            if (d < bestDist) { bestDist = d; bestWall = w }
        }
        val wall = bestWall ?: return null
        val vx = wall.x2 - wall.x1
        val vy = wall.y2 - wall.y1
        val len = max(1f, hypot(vx, vy))
        val dirX = vx / len
        val dirY = vy / len

        val hpRatio = (wall.hp / wall.maxHp).coerceIn(0.25f, 1f)
        val gMaxHp = 1850f * hpScale
        walls.remove(wall)

        if (len <= 52f) {
            val gate = GateStructure(
                id = nextGateId++,
                zoneId = wall.zoneId,
                x = wall.midX,
                y = wall.midY,
                dirX = dirX,
                dirY = dirY,
                hp = gMaxHp,
                maxHp = gMaxHp,
                paidCost = cost
            )
            gates.add(gate)
            return gate
        }

        val halfGap = 22f
        val rawT = (((x - wall.x1) * vx + (y - wall.y1) * vy) / (len * len)).coerceIn(0f, 1f)
        val centerDist = (rawT * len).coerceIn(halfGap + 6f, len - halfGap - 6f)
        val gx = wall.x1 + dirX * centerDist
        val gy = wall.y1 + dirY * centerDist

        val leftEndDist = centerDist - halfGap
        if (leftEndDist >= 16f) {
            walls.add(
                WallSegment(
                    id = nextWallId++,
                    zoneId = wall.zoneId,
                    x1 = wall.x1, y1 = wall.y1,
                    x2 = wall.x1 + dirX * leftEndDist, y2 = wall.y1 + dirY * leftEndDist,
                    hp = wall.maxHp * hpRatio, maxHp = wall.maxHp
                )
            )
        }
        val rightStartDist = centerDist + halfGap
        if (len - rightStartDist >= 16f) {
            walls.add(
                WallSegment(
                    id = nextWallId++,
                    zoneId = wall.zoneId,
                    x1 = wall.x1 + dirX * rightStartDist, y1 = wall.y1 + dirY * rightStartDist,
                    x2 = wall.x2, y2 = wall.y2,
                    hp = wall.maxHp * hpRatio, maxHp = wall.maxHp
                )
            )
        }

        val gate = GateStructure(
            id = nextGateId++,
            zoneId = wall.zoneId,
            x = gx, y = gy, dirX = dirX, dirY = dirY,
            hp = gMaxHp, maxHp = gMaxHp,
            paidCost = cost
        )
        gates.add(gate)
        return gate
    }

    fun isInsideAnySafeZone(x: Float, y: Float): Boolean =
        zones.any { !it.fallen && it.contains(x, y) }

    fun nearestActiveZone(x: Float, y: Float): SafeZonePolygon? =
        zones.filter { !it.fallen }.minByOrNull { hypot(it.centerX - x, it.centerY - y) }

    fun nearestGate(x: Float, y: Float): GateStructure? =
        gates.filter { g -> g.hp > 0f && (g.zoneId == -1 || zones.any { it.id == g.zoneId && !it.fallen }) }
            .minByOrNull { hypot(it.x - x, it.y - y) }

    fun sampleCorridorGuide(x: Float, y: Float): Vec2? {
        var bestTarget: Vec2? = null
        var bestD = 320f
        for (c in corridors) {
            for (i in 0 until c.points.lastIndex) {
                val a = c.points[i]
                val b = c.points[i + 1]
                val d = hypot(a.x - x, a.y - y)
                if (d < bestD) {
                    bestD = d
                    bestTarget = b
                }
            }
        }
        return bestTarget
    }

    fun nearestWaitPoint(x: Float, y: Float): WaitPoint? =
        waitPoints.filter { hypot(it.x - x, it.y - y) < 420f }
            .minByOrNull { hypot(it.x - x, it.y - y) }

    fun isBlockedByPerimeter(x: Float, y: Float, isZombie: Boolean): Boolean {
        if (!isZombie) {
            for (g in gates) {
                if (g.hp > 0f && hypot(g.x - x, g.y - y) < 44f) return false
            }
        }
        for (w in walls) {
            if (w.isDestroyed) continue
            if (pointToSegDist(x, y, w.x1, w.y1, w.x2, w.y2) < 12f) return true
        }
        if (isZombie) {
            for (g in gates) {
                if (g.hp > 0f && hypot(g.x - x, g.y - y) < 28f) return true
            }
        }
        return false
    }

    fun damagePerimeterNear(x: Float, y: Float, dmg: Float): Boolean {
        for (g in gates) {
            if (g.hp > 0f && hypot(g.x - x, g.y - y) < 38f) {
                g.hp -= dmg
                if (g.hp <= 0f) {
                    zones.firstOrNull { it.id == g.zoneId }?.let { it.breachCount++ }
                }
                return true
            }
        }
        for (w in walls) {
            if (!w.isDestroyed && pointToSegDist(x, y, w.x1, w.y1, w.x2, w.y2) < 28f) {
                w.hp -= dmg
                if (w.isDestroyed) {
                    zones.firstOrNull { it.id == w.zoneId }?.let { it.breachCount++ }
                }
                return true
            }
        }
        return false
    }

    fun repairWallsNear(x: Float, y: Float, radius: Float, amount: Float) {
        val r2 = radius * radius
        for (w in walls) {
            if (w.zoneId != -1 && zones.none { it.id == w.zoneId && !it.fallen }) continue
            if (w.isDestroyed || w.hp >= w.maxHp) continue
            val dx = w.midX - x; val dy = w.midY - y
            if (dx * dx + dy * dy <= r2) w.hp = min(w.maxHp, w.hp + amount)
        }
        for (g in gates) {
            if (g.zoneId != -1 && zones.none { it.id == g.zoneId && !it.fallen }) continue
            if (g.hp <= 0f || g.hp >= g.maxHp) continue
            val dx = g.x - x; val dy = g.y - y
            if (dx * dx + dy * dy <= r2) g.hp = min(g.maxHp, g.hp + amount)
        }
    }

    fun stepZoneCollapse(dt: Float, pool: EntityPool): List<SafeZonePolygon> {
        val newlyFallen = ArrayList<SafeZonePolygon>()
        for (z in zones) {
            if (z.fallen) continue
            var zombiesInside = 0
            for (i in 0 until pool.highWaterMark) {
                if (EntityPool.isZombie(pool.state[i]) && z.contains(pool.x[i], pool.y[i])) {
                    zombiesInside++
                }
            }
            if (zombiesInside >= 16) {
                z.integrity -= (zombiesInside * 0.36f) * dt
            } else if (z.integrity < 100f) {
                z.integrity = min(100f, z.integrity + 3.5f * dt)
            }
            if (z.integrity <= 0f) {
                z.fallen = true
                z.integrity = 0f
                walls.filter { it.zoneId == z.id }.forEach { it.hp = 0f }
                gates.filter { it.zoneId == z.id }.forEach { it.hp = 0f }
                newlyFallen.add(z)
            }
        }
        return newlyFallen
    }

    private fun pointToSegDist(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val vx = x2 - x1; val vy = y2 - y1
        val wx = px - x1; val wy = py - y1
        val c1 = vx * wx + vy * wy
        if (c1 <= 0f) return hypot(px - x1, py - y1)
        val c2 = vx * vx + vy * vy
        if (c2 <= c1) return hypot(px - x2, py - y2)
        val b = c1 / c2
        return hypot(px - (x1 + b * vx), py - (y1 + b * vy))
    }

    companion object {
        const val GATE_COST = 55
        const val MANUAL_WALL_COST = 45
        const val BASE_MAX_ZONES = 4
        const val BASE_MAX_COVERAGE = 0.29f
    }
}
