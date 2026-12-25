package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sectors")
data class SectorEntity(
    @PrimaryKey val id: String,
    val name: String,
    val regionLabel: String,
    val source: String,
    val difficulty: Int,
    val latitude: Double,
    val longitude: Double,
    val worldSize: Float,
    val baseCivilians: Int,
    val initialZombies: Int,
    val startingBudget: Int,
    val hasWater: Boolean,
    val geometryJson: String,
    val orderIndex: Int,
    val savedAtMs: Long,
    val cacheSizeBytes: Int
)

@Entity(tableName = "match_results")
data class MatchResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sectorId: String,
    val sectorName: String,
    val mode: String,
    val difficulty: String,
    val victory: Boolean,
    val rankCode: String,
    val score: Int,
    val wavesCleared: Int,
    val zonesFallen: Int,
    val civiliansSaved: Int,
    val civiliansTotal: Int,
    val civiliansInfected: Int,
    val civiliansCollateral: Int,
    val zombiesEliminated: Int,
    val elapsedSeconds: Int,
    val usedQualityTier: String,
    val timestampMs: Long
)
