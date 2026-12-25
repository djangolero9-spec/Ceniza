package com.example.game.engine

import com.example.data.model.LandmarkKind
import com.example.data.model.SectorData
import com.example.data.model.SectorLandmark
import com.example.data.model.Vec2

class SectorObjective(
    val districtIndex: Int,
    val name: String,
    val kind: LandmarkKind,
    val x: Float,
    val y: Float,
    var unlocked: Boolean = false,
    var liberated: Boolean = false
)

/**
 * Gestiona los sectores con nombre real de la ciudad (p. ej. Capitolio → La Esmeralda → El Dorado).
 * Ya NO provoca derrotas confusas por puntos amarillos frágiles: son zonas de interés táctico
 * que atraen civiles más rápido y se liberan al resistir cada oleada masiva.
 */
class DistrictCampaignSystem(private val sector: SectorData) {
    val objectives = ArrayList<SectorObjective>(3)
    var currentDistrict: Int = 1
        private set
    val totalDistricts: Int get() = objectives.size

    init {
        reset()
    }

    fun reset() {
        objectives.clear()
        val w = sector.worldSize
        val source = sector.landmarks.ifEmpty {
            listOf(
                SectorLandmark("Centro Urbano", LandmarkKind.CAPITOL, w * 0.5f, w * 0.5f),
                SectorLandmark("Estación / Río", LandmarkKind.STATION, w * 0.70f, w * 0.45f),
                SectorLandmark("Aeropuerto", LandmarkKind.HOSPITAL, w * 0.25f, w * 0.22f)
            )
        }
        source.take(3).forEachIndexed { idx, lm ->
            objectives.add(
                SectorObjective(
                    districtIndex = idx + 1,
                    name = lm.name,
                    kind = lm.kind,
                    x = lm.x,
                    y = lm.y,
                    unlocked = idx == 0,
                    liberated = false
                )
            )
        }
        currentDistrict = 1
    }

    fun activeObjectives(): List<SectorObjective> = objectives.filter { it.unlocked }

    fun currentDistrictObjective(): SectorObjective? =
        objectives.firstOrNull { it.districtIndex == currentDistrict } ?: objectives.firstOrNull()

    fun markCurrentLiberatedAndUnlockNext(): SectorObjective? {
        objectives.firstOrNull { it.districtIndex == currentDistrict }?.liberated = true
        if (currentDistrict >= objectives.size) return null
        currentDistrict++
        val next = objectives.firstOrNull { it.districtIndex == currentDistrict }
        next?.unlocked = true
        return next
    }

    fun flowTargets(): List<Vec2> = activeObjectives().map { Vec2(it.x, it.y) }
}
