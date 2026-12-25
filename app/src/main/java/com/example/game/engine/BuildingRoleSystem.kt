package com.example.game.engine

import com.example.data.model.EquipmentCard
import com.example.data.model.SectorData
import com.example.data.model.Vec2
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

class OccupiedBuilding(
    val id: Int,
    val points: List<Vec2>,
    val centerX: Float,
    val centerY: Float,
    val heightLevel: Int,
    val areaSqMeters: Float,
    var capturedZoneId: Int = -1,
    var assignedCard: EquipmentCard? = null,
    var upgradeLevel: Int = 1,
    var investedCost: Int = 0,
    var hp: Float = 420f,
    var maxHp: Float = 420f,
    var isDestroyed: Boolean = false,
    var ammo: Float = 0f,
    var maxAmmo: Float = 0f,
    var fireCooldown: Float = 0f,
    var reloadTimer: Float = 0f,
    var aimAngle: Float = 0f,
    var kills: Int = 0,
    var doorHp: Float = 320f,
    var doorMaxHp: Float = 320f,
    var doorBreached: Boolean = false,
    var rallyBuffTimer: Float = 0f
) {
    val isCaptured: Boolean get() = capturedZoneId != -1 && !isDestroyed
    val isOccupied: Boolean get() = assignedCard != null && !isDestroyed && hp > 0f
    val canResupply: Boolean get() = assignedCard?.canResupply == true

    fun garrisonCost(): Int {
        // Escala realista $15..$270 según tamaño real de la manzana (Zombies Aren't Real)
        val norm = ((areaSqMeters - 3000f) / 42_000f).coerceIn(0f, 1f)
        return (15 + (norm * 255f).roundToInt()).coerceIn(15, 270)
    }

    fun placementCostFor(card: EquipmentCard): Int =
        if (card == EquipmentCard.GARRISON) garrisonCost() else card.cost

    fun effectiveRange(radioBoosted: Boolean = false): Float {
        val card = assignedCard ?: return 0f
        var r = card.range
        if (card == EquipmentCard.SNIPER) {
            r *= when (heightLevel) {
                3 -> 1.48f
                2 -> 1.24f
                else -> 1.0f
            }
        }
        if (upgradeLevel >= 3) r *= 1.18f
        if (radioBoosted && (card == EquipmentCard.MORTAR || card == EquipmentCard.FIRE_MORTAR || card == EquipmentCard.MLRS)) {
            r *= 1.22f
        }
        return r
    }

    fun effectiveFireRate(): Float {
        val card = assignedCard ?: return 0f
        var rate = card.fireRate
        if (assignedCard == EquipmentCard.GARRISON) {
            val sizeBoost = 0.85f + ((areaSqMeters / 22_000f).coerceIn(0f, 0.7f))
            rate *= sizeBoost
        }
        if (upgradeLevel >= 3) rate *= 1.38f
        if (rallyBuffTimer > 0f) rate *= 1.85f
        return rate
    }

    fun effectiveDamage(): Float {
        val card = assignedCard ?: return 0f
        var d = card.damage
        if (upgradeLevel >= 2) d *= 1.25f
        if (upgradeLevel >= 3) d *= 1.20f
        return d
    }

    fun nextUpgradeCost(): Int {
        val card = assignedCard ?: return 0
        return when (upgradeLevel) {
            1 -> if (card == EquipmentCard.GARRISON) max(45, (garrisonCost() * 1.4f).toInt()) else card.nv2Cost
            2 -> if (card == EquipmentCard.GARRISON) max(85, (garrisonCost() * 2.1f).toInt()) else card.nv3Cost
            else -> 0
        }
    }

    fun nextUpgradeDescription(): String? {
        val card = assignedCard ?: return null
        return when (upgradeLevel) {
            1 -> if (card == EquipmentCard.GARRISON) {
                "Mejorado a Nivel 2: 3x cargador y mayor daño"
            } else {
                "Nivel 2: +cargador y +25% daño"
            }
            2 -> "Nivel 3: +38% cadencia, +18% alcance y puerta blindada"
            else -> null
        }
    }
}

/**
 * Sistema unificado de ocupación de edificios v7.0:
 * Cada unidad de edificio (Guarnición, Francotirador, Torreta, Mortero, Mortero Incendiario,
 * Lanzallamas, MLRS, Railgun, Radio, Suministros) ocupa el edificio completo, lo pinta en su color
 * y escala de NV1 → NV2 → NV3 directamente.
 */
class BuildingRoleSystem(sector: SectorData) {
    val buildings = ArrayList<OccupiedBuilding>(sector.buildings.size)

    init {
        sector.buildings.forEachIndexed { idx, poly ->
            if (poly.points.size >= 3) {
                var sx = 0f; var sy = 0f
                for (p in poly.points) { sx += p.x; sy += p.y }
                val cx = sx / poly.points.size
                val cy = sy / poly.points.size
                val area = polygonArea(poly.points)
                buildings.add(
                    OccupiedBuilding(
                        id = idx + 1,
                        points = poly.points,
                        centerX = cx,
                        centerY = cy,
                        heightLevel = poly.heightLevel.coerceIn(1, 3),
                        areaSqMeters = area
                    )
                )
            }
        }
    }

    fun reset(hpScale: Float = 1f) {
        for (b in buildings) {
            b.capturedZoneId = -1
            b.assignedCard = null
            b.upgradeLevel = 1
            b.investedCost = 0
            b.maxHp = (380f + b.heightLevel * 95f) * hpScale
            b.hp = b.maxHp
            b.isDestroyed = false
            b.ammo = 0f
            b.maxAmmo = 0f
            b.fireCooldown = 0f
            b.reloadTimer = 0f
            b.kills = 0
            b.doorMaxHp = 340f * hpScale
            b.doorHp = b.doorMaxHp
            b.doorBreached = false
            b.rallyBuffTimer = 0f
        }
    }

    fun assignCard(b: OccupiedBuilding, card: EquipmentCard, costPaid: Int, hpScale: Float = 1f) {
        b.assignedCard = card
        b.upgradeLevel = 1
        b.investedCost = costPaid
        val mag = when (card) {
            EquipmentCard.GARRISON -> {
                val mult = (b.areaSqMeters / 10_000f).coerceIn(0.8f, 2.8f)
                (card.maxAmmo * mult).roundToInt().toFloat()
            }
            else -> card.maxAmmo.toFloat()
        }
        b.maxAmmo = mag
        b.ammo = mag
        b.fireCooldown = 0f
        b.reloadTimer = 0f
        b.doorMaxHp = 360f * hpScale
        b.doorHp = b.doorMaxHp
        b.doorBreached = false
    }

    fun upgradeBuilding(b: OccupiedBuilding, costPaid: Int, hpScale: Float = 1f): Boolean {
        val card = b.assignedCard ?: return false
        if (b.upgradeLevel >= 3) return false
        b.upgradeLevel++
        b.investedCost += costPaid
        if (b.upgradeLevel == 2) {
            b.maxAmmo = if (card == EquipmentCard.GARRISON) b.maxAmmo * 3f else (b.maxAmmo * 1.6f)
            b.ammo = b.maxAmmo
        } else if (b.upgradeLevel == 3) {
            b.maxAmmo *= 1.25f
            if (card != EquipmentCard.TURRET) {
                b.ammo = b.maxAmmo
            } else {
                b.ammo = max(b.ammo, b.maxAmmo * 0.45f)
            }
            b.doorMaxHp = 520f * hpScale
            b.doorHp = b.doorMaxHp
        }
        return true
    }

    fun refundBuilding(b: OccupiedBuilding): Int {
        val card = b.assignedCard ?: return 0
        val refund = (b.investedCost * 0.75f).roundToInt().coerceAtLeast(card.cost / 2)
        b.assignedCard = null
        b.upgradeLevel = 1
        b.investedCost = 0
        b.ammo = 0f
        b.maxAmmo = 0f
        b.reloadTimer = 0f
        return refund
    }

    fun refundAllAssignments(): Int {
        var total = 0
        for (b in buildings) {
            if (b.assignedCard != null && !b.isDestroyed) {
                total += b.investedCost
                b.assignedCard = null
                b.upgradeLevel = 1
                b.investedCost = 0
                b.ammo = 0f
                b.maxAmmo = 0f
            }
        }
        return total
    }

    fun activeRadioCount(): Int = buildings.count { it.isOccupied && it.assignedCard == EquipmentCard.RADIO_TOWER }
    fun activeSupplyCount(): Int = buildings.count { it.isOccupied && it.assignedCard == EquipmentCard.SUPPLY_DEPOT }
    fun destroyedCount(): Int = buildings.count { it.isDestroyed }

    fun isInRadioRange(x: Float, y: Float): Boolean =
        buildings.any { it.isOccupied && it.assignedCard == EquipmentCard.RADIO_TOWER && hypot(it.centerX - x, it.centerY - y) <= it.effectiveRange() }

    fun isInSupplyRange(x: Float, y: Float): Boolean =
        buildings.any { it.isOccupied && it.assignedCard == EquipmentCard.SUPPLY_DEPOT && hypot(it.centerX - x, it.centerY - y) <= it.effectiveRange() }

    fun nearestSupplyDepot(x: Float, y: Float): OccupiedBuilding? =
        buildings.filter { it.isOccupied && it.assignedCard == EquipmentCard.SUPPLY_DEPOT }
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
                b.assignedCard = null
                continue
            }
            val activeZone = zones.zones.firstOrNull { !it.fallen && it.contains(b.centerX, b.centerY) }
            b.capturedZoneId = activeZone?.id ?: -1
        }
    }

    fun damageBuildingsInRadius(cx: Float, cy: Float, radius: Float, blastDmg: Float): List<OccupiedBuilding> {
        val collapsed = ArrayList<OccupiedBuilding>()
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
                    b.assignedCard = null
                    b.doorBreached = true
                    collapsed.add(b)
                }
            }
        }
        return collapsed
    }

    fun findBuildingAt(x: Float, y: Float): OccupiedBuilding? {
        for (b in buildings) {
            if (!b.isDestroyed && WorldMapSystem.pointInPoly(x, y, b.points)) return b
        }
        val nearest = buildings.filter { !it.isDestroyed }.minByOrNull { hypot(it.centerX - x, it.centerY - y) } ?: return null
        return if (hypot(nearest.centerX - x, nearest.centerY - y) <= 42f) nearest else null
    }

    fun findById(id: Int): OccupiedBuilding? = buildings.firstOrNull { it.id == id }

    private fun polygonArea(pts: List<Vec2>): Float {
        if (pts.size < 3) return 0f
        var sum = 0f
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            sum += (a.x * b.y) - (b.x * a.y)
        }
        return abs(sum) * 0.5f
    }
}
