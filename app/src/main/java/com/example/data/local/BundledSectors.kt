package com.example.data.local

import com.example.data.model.SectorData

/**
 * Sustituye los mapas inventados antiguos por la única campaña inicial: LIBERAR COLOMBIA.
 */
object BundledSectors {
    val all: List<SectorData> get() = ColombiaCampaign.cities

    fun generateProcedural(seed: Long = System.currentTimeMillis()): SectorData {
        val list = ColombiaCampaign.cities
        val idx = ((seed and 0x7fffffffL) % list.size).toInt()
        return list[idx]
    }
}
