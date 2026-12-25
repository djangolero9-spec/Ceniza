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
    val enclosedBuildingCount: Int,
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
    var hp: Float = 440f,
    val maxHp: Float = 440f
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
    var isOpen: Boolean = true, // Pasiva: civiles/aliados SIEMPRE pasan; zombis quedan bloqueados hasta derribarla
    var hp: Float = 520f,
    val maxHp: Float = 520f
)

/**
 * Zonas seguras poligonales libres con puertas pasivas de un solo sentido:
 * Civiles, tropas y autobuses pasan libremente por las puertas sin trabarse;
 * los zombis son retenidos por muros y puertas hasta destruirlas.
 */
class SafeZoneManager {
    val zones = ArrayList<SafeZonePolygon>(10)
    val walls = ArrayList<WallSegment>(360)
    val gates = ArrayList<GateStructure>(48)

    private var nextZoneId = 1
    private var nextWallId = 1
    private var nextGateId = 1

    fun clear() {
        zones.clear()
        walls.clear()
        gates.clear()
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

    fun calculateZoneCost(vertices: List<Vec2>, enclosedBuildings: Int): Int {
        val perim = calculatePerimeter(vertices)
        val wallCost = (perim * 0.08f).toInt()
        val buildingCost = enclosedBuildings * 30
        return (wallCost + buildingCost).coerceAtLeast(120)
    }

    fun isValidPolygon(vertices: List<Vec2>, worldSize: Float): Boolean {
        if (vertices.size < 3) return false
        if (vertices.any { it.x < 30f || it.y < 30f || it.x > worldSize - 30f || it.y > worldSize - 30f }) return false
        val perim = calculatePerimeter(vertices)
        val area = calculatePolygonArea(vertices)
        return perim in 300f..5800f && area >= 12_000f
    }

    fun addPolygonZone(vertices: List<Vec2>, enclosedBuildings: Int, addDefaultGate: Boolean = true): SafeZonePolygon {
        var sx = 0f; var sy = 0f
        for (p in vertices) { sx += p.x; sy += p.y }
        val cx = sx / vertices.size
        val cy = sy / vertices.size
        val zone = SafeZonePolygon(
            id = nextZoneId++,
            vertices = vertices.toList(),
            centerX = cx,
            centerY = cy,
            enclosedBuildingCount = enclosedBuildings
        )
        zones.add(zone)

        val segLen = 115f
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            buildEdge(zone.id, a.x, a.y, b.x, b.y, segLen)
        }

        if (addDefaultGate && vertices.size >= 2) {
            // Añadir 2 puertas opuestas por defecto para fluidez de civiles desde ambos lados
            val a = vertices[0]; val b = vertices[1]
            placeGateNear((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
            if (vertices.size >= 3) {
                val c = vertices[vertices.size / 2]
                val d = vertices[(vertices.size / 2 + 1) % vertices.size]
                placeGateNear((c.x + d.x) * 0.5f, (c.y + d.y) * 0.5f)
            }
        }
        return zone
    }

    private fun buildEdge(zoneId: Int, x1: Float, y1: Float, x2: Float, y2: Float, maxLen: Float) {
        val dist = hypot(x2 - x1, y2 - y1)
        val count = max(1, (dist / maxLen).toInt())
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
                    y2 = y1 + (y2 - y1) * t1
                )
            )
        }
    }

    fun placeGateNear(x: Float, y: Float): GateStructure? {
        var bestWall: WallSegment? = null
        var bestDist = 96f
        for (w in walls) {
            if (w.isDestroyed) continue
            val zone = zones.firstOrNull { it.id == w.zoneId } ?: continue
            if (zone.fallen) continue
            val d = pointToSegDist(x, y, w.x1, w.y1, w.x2, w.y2)
            if (d < bestDist) { bestDist = d; bestWall = w }
        }
        val wall = bestWall ?: return null
        val len = max(1f, hypot(wall.x2 - wall.x1, wall.y2 - wall.y1))
        val gate = GateStructure(
            id = nextGateId++,
            zoneId = wall.zoneId,
            x = wall.midX,
            y = wall.midY,
            dirX = (wall.x2 - wall.x1) / len,
            dirY = (wall.y2 - wall.y1) / len,
            isOpen = true
        )
        walls.remove(wall)
        gates.add(gate)
        return gate
    }

    fun isInsideAnySafeZone(x: Float, y: Float): Boolean =
        zones.any { !it.fallen && it.contains(x, y) }

    fun nearestActiveZone(x: Float, y: Float): SafeZonePolygon? =
        zones.filter { !it.fallen }.minByOrNull { hypot(it.centerX - x, it.centerY - y) }

    fun nearestGate(x: Float, y: Float): GateStructure? =
        gates.filter { g -> g.hp > 0f && zones.any { it.id == g.zoneId && !it.fallen } }
            .minByOrNull { hypot(it.x - x, it.y - y) }

    /**
     * Puertas pasivas de un solo sentido:
     * - Civiles/aliados: pasan SIEMPRE por puertas intactas (y pueden entrar a la zona sin bloquearse).
     * - Zombis: bloqueados tanto por muros como por puertas intactas hasta destruirlos.
     */
    fun isBlockedByPerimeter(x: Float, y: Float, isZombie: Boolean): Boolean {
        if (!isZombie) {
            // Si está cerca de una puerta intacta, dejar pasar libremente
            for (g in gates) {
                if (g.hp > 0f && hypot(g.x - x, g.y - y) < 42f) return false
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
            if (g.hp > 0f && hypot(g.x - x, g.y - y) < 36f) {
                g.hp -= dmg
                if (g.hp <= 0f) {
                    zones.firstOrNull { it.id == g.zoneId }?.let { it.breachCount++ }
                }
                return true
            }
        }
        for (w in walls) {
            if (!w.isDestroyed && pointToSegDist(x, y, w.x1, w.y1, w.x2, w.y2) < 26f) {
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
            val z = zones.firstOrNull { it.id == w.zoneId } ?: continue
            if (z.fallen || w.isDestroyed || w.hp >= w.maxHp) continue
            val dx = w.midX - x; val dy = w.midY - y
            if (dx * dx + dy * dy <= r2) w.hp = min(w.maxHp, w.hp + amount)
        }
        for (g in gates) {
            val z = zones.firstOrNull { it.id == g.zoneId } ?: continue
            if (z.fallen || g.hp <= 0f || g.hp >= g.maxHp) continue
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
            if (zombiesInside >= 10) {
                z.integrity -= (zombiesInside * 0.7f) * dt
            } else if (z.integrity < 100f) {
                z.integrity = min(100f, z.integrity + 3.0f * dt)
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
        const val GATE_COST = 60
    }
}
