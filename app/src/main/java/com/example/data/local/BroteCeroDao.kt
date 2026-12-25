package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BroteCeroDao {
    @Query("SELECT * FROM sectors ORDER BY savedAtMs DESC")
    fun observeCachedSectors(): Flow<List<SectorEntity>>

    @Query("SELECT * FROM sectors WHERE id = :id LIMIT 1")
    suspend fun getSectorById(id: String): SectorEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSector(sector: SectorEntity)

    @Query("DELETE FROM sectors WHERE id = :id")
    suspend fun deleteSectorById(id: String)

    @Query("SELECT * FROM match_results ORDER BY timestampMs DESC LIMIT 60")
    fun observeMatchResults(): Flow<List<MatchResultEntity>>

    @Query("SELECT MAX(score) FROM match_results WHERE sectorId = :sectorId AND victory = 1")
    suspend fun getBestScoreForSector(sectorId: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatchResult(result: MatchResultEntity)

    @Query("DELETE FROM match_results")
    suspend fun clearMatchHistory()
}
