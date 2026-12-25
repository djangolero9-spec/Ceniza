package com.example.game.engine

import com.example.data.model.BuildingRole
import com.example.data.model.SectorData
import com.example.data.model.Vec2
import kotlin.math.hypot
import kotlin.math.max

class FunctionalBuilding(
    val id: Int,
    val points: List<Vec2>,
    val centerX: Float,
    val centerY: Float,
    var capturedZoneId: Int = -1,
    var role: BuildingRole = BuildingRole.NONE,
    var hp: Float = 360f,
    var maxHp: Float = 360f,
    var isDestroyed: Boolean = false,
    var shelteredCivilians: Int = 0,
    val shelterCapacity: Int = 140,
    var doorHp: Float = 260f,
    val doorMaxHp: Float = 260f,
    var doorBreached: Boolean = false,
    var breachPulseTimer: Float = 0f,
    var timer: Float = 0f,
    var kills: Int = 0
) {
    val isCaptured: Boolean get() = capturedZoneId != -1 && !isDestroyed
    val isFunctional: Boolean get() = role != BuildingRole.NONE && hp > 0f && !isDestroyed
}

/**
 * Edificios reales v5.0:
 * - Solo 3 roles funcionales esenciales: RADIO_TOWER, SUPPLY_DEPOT, SHELTER.
 * - Integridad física (escombros que abren atajos) y puerta asediable para tropas en azotea.
 */
class BuildingRoleSystem(sector: SectorData) {
    val buildings = ArrayList<FunctionalBuilding>(sector.buildings.size)

    init {
        sector.buildings.forEachIndexed { idx, poly ->
            if (poly.points.size >= 3) {
                var sx = 0f; var sy = 0f
                for (p in poly.points) { sx += p.x; sy += p.y }
                val cx = sx / poly.points.size
                val cy = sy / poly.points.size
                buildings.add(FunctionalBuilding(id = idx + 1, points = poly.points, centerX = cx, centerY = cy))
            }
        }
    }

    fun reset() {
        for (b in buildings) {
            b.capturedZoneId = -1
            b.role = BuildingRole.NONE
            b.hp = 360f
            b.maxHp = 360f
            b.isDestroyed = false
            b.shelteredCivilians = 0
            b.doorHp = b.doorMaxHp
            b.doorBreached = false
            b.breachPulseTimer = 0f
            b.timer = 0f
            b.kills = 0
        }
    }

    fun totalShelteredCivilians(): Int =
        buildings.sumOf { if (it.isDestroyed) 0 else it.shelteredCivilians }

    fun activeRadioCount(): Int = buildings.count { it.isFunctional && it.role == BuildingRole.RADIO_TOWER }
    fun activeSupplyCount(): Int = buildings.count { it.isFunctional && it.role == BuildingRole.SUPPLY_DEPOT }
    fun activeShelterCount(): Int = buildings.count { it.isFunctional && it.role == BuildingRole.SHELTER }
    fun destroyedCount(): Int = buildings.count { it.isDestroyed }

    fun isInSupplyRange(x: Float, y: Float): Boolean =
        buildings.any { it.isFunctional && it.role == BuildingRole.SUPPLY_DEPOT && hypot(it.centerX - x, it.centerY - y) <= it.role.range }

    fun nearestSupplyDepot(x: Float, y: Float): FunctionalBuilding? =
        buildings.filter { it.isFunctional && it.role == BuildingRole.SUPPLY_DEPOT }
            .minByOrNull { hypot(it.centerX - x, it.centerY - y) }

    fun countBuildingsInsidePolygon(vertices: List<Vec2>): Int {
        if (vertices.size < 3) return 0
        var count = 0
        for (b in buildings) {
            if (!b.isDestroyed && WorldMapSystem.pointInPoly(b.centerX, b.centerY, vertices)) count++
        }
        return count
    }

    fun syncZoneCaptures(zones: SafeZoneManager) {
        for (b in buildings) {
            if (b.isDestroyed) {
                b.capturedZoneId = -1
                b.role = BuildingRole.NONE
                b.shelteredCivilians = 0
                continue
            }
            val activeZone = zones.zones.firstOrNull { !it.fallen && it.contains(b.centerX, b.centerY) }
            if (activeZone != null) {
                b.capturedZoneId = activeZone.id
            } else if (b.capturedZoneId != -1) {
                b.capturedZoneId = -1
                b.role = BuildingRole.NONE
            }
        }
    }

    fun damageBuildingsInRadius(cx: Float, cy: Float, radius: Float, blastDmg: Float): List<FunctionalBuilding> {
        val collapsed = ArrayList<FunctionalBuilding>()
        val effRadius = radius + 24f
        for (b in buildings) {
            if (b.isDestroyed) continue
            val d = hypot(b.centerX - cx, b.centerY - cy)
            if (d <= effRadius) {
                val falloff = (1f - (d / (effRadius * 1.15f))).coerceIn(0.32f, 1f)
                b.hp = max(0f, b.hp - blastDmg * falloff)
                if (b.hp <= 0f) {
                    b.isDestroyed = true
                    b.capturedZoneId = -1
                    b.role = BuildingRole.NONE
                    b.shelteredCivilians = 0
                    b.doorBreached = true
                    collapsed.add(b)
                }
            }
        }
        return collapsed
    }

    fun findBuildingAt(x: Float, y: Float): FunctionalBuilding? {
        for (b in buildings) {
            if (!b.isDestroyed && WorldMapSystem.pointInPoly(x, y, b.points)) return b
        }
        val nearest = buildings.filter { !it.isDestroyed }.minByOrNull { hypot(it.centerX - x, it.centerY - y) } ?: return null
        return if (hypot(nearest.centerX - x, nearest.centerY - y) <= 38f) nearest else null
    }

    fun findById(id: Int): FunctionalBuilding? = buildings.firstOrNull { it.id == id }
}
