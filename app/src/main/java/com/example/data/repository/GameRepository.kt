package com.example.data.repository

import com.example.data.local.BroteCeroDao
import com.example.data.local.BundledSectors
import com.example.data.local.MatchResultEntity
import com.example.data.local.SectorCodec
import com.example.data.local.SettingsStore
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.GameMode
import com.example.data.model.GameSettings
import com.example.data.model.LoadoutConfig
import com.example.data.model.MatchRank
import com.example.data.model.MissionOutcome
import com.example.data.model.OsmSearchResult
import com.example.data.model.QualityMode
import com.example.data.model.SectorData
import com.example.data.network.OsmClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class GameRepository(
    private val dao: BroteCeroDao,
    private val settingsStore: SettingsStore,
    private val osmClient: OsmClient = OsmClient()
) {
    val settings: StateFlow<GameSettings> = settingsStore.settings
    val loadout: StateFlow<LoadoutConfig> = settingsStore.loadout
    val bundledSectors: List<SectorData> = BundledSectors.all

    val cachedSectors: Flow<List<SectorData>> = dao.observeCachedSectors()
        .map { entities ->
            entities.mapNotNull { runCatching { SectorCodec.decodeToSector(it) }.getOrNull() }
        }

    val matchHistory: Flow<List<MissionOutcome>> = dao.observeMatchResults()
        .map { list ->
            list.map { e ->
                MissionOutcome(
                    sectorId = e.sectorId,
                    sectorName = e.sectorName,
                    mode = runCatching { GameMode.valueOf(e.mode) }.getOrDefault(GameMode.CAMPAIGN),
                    difficulty = runCatching { DifficultyLevel.valueOf(e.difficulty) }.getOrDefault(DifficultyLevel.NORMAL),
                    victory = e.victory,
                    rank = runCatching { MatchRank.valueOf(e.rankCode) }.getOrDefault(MatchRank.F),
                    score = e.score,
                    wavesCleared = e.wavesCleared,
                    zonesFallen = e.zonesFallen,
                    civiliansSaved = e.civiliansSaved,
                    civiliansTotal = e.civiliansTotal,
                    civiliansInfected = e.civiliansInfected,
                    civiliansCollateral = e.civiliansCollateral,
                    zombiesEliminated = e.zombiesEliminated,
                    elapsedSeconds = e.elapsedSeconds,
                    usedQualityTier = runCatching { EffectiveQualityTier.valueOf(e.usedQualityTier) }
                        .getOrDefault(EffectiveQualityTier.MEDIUM),
                    timestampMs = e.timestampMs
                )
            }
        }

    fun resolveInitialTier(): EffectiveQualityTier = settingsStore.resolveInitialTier()

    fun setQualityMode(mode: QualityMode) = settingsStore.updateQualityMode(mode)
    fun setAutoDegrade(enabled: Boolean) = settingsStore.updateAutoDegrade(enabled)
    fun setShowFps(enabled: Boolean) = settingsStore.updateShowFps(enabled)
    fun setHaptics(enabled: Boolean) = settingsStore.updateHaptics(enabled)
    fun setSound(enabled: Boolean) = settingsStore.updateSound(enabled)
    fun setSfxVolume(vol: Float) = settingsStore.updateSfxVolume(vol)
    fun setAmbientVolume(vol: Float) = settingsStore.updateAmbientVolume(vol)
    fun updateLoadout(config: LoadoutConfig) = settingsStore.updateLoadout(config)

    suspend fun searchOsmCities(query: String): Result<List<OsmSearchResult>> =
        osmClient.searchCities(query)

    suspend fun downloadAndCacheSector(result: OsmSearchResult, radiusMeters: Int = 1400): Result<SectorData> {
        val fetched = osmClient.fetchSector(result.lat, result.lon, result.shortName, radiusMeters, result.population)
        fetched.onSuccess { sector ->
            withContext(Dispatchers.IO) {
                dao.insertSector(SectorCodec.toEntity(sector))
            }
        }
        return fetched
    }

    suspend fun saveProceduralSector(sector: SectorData) = withContext(Dispatchers.IO) {
        dao.insertSector(SectorCodec.toEntity(sector))
    }

    /**
     * Carga el mapa REAL de OpenStreetMap para una ciudad de la campaña "Liberar Colombia".
     * Si ya está guardado en caché local con datos OSM reales, lo abre al instante sin internet.
     * Si falla la descarga, devuelve Result.failure para caer al respaldo geométrico único offline.
     */
    suspend fun loadCampaignCity(bundledSector: SectorData, forceRefresh: Boolean = false): Result<SectorData> {
        if (!forceRefresh) {
            val cached = withContext(Dispatchers.IO) {
                dao.getSectorById(bundledSector.id)?.let { runCatching { SectorCodec.decodeToSector(it) }.getOrNull() }
            }
            if (cached != null &&
                cached.source == com.example.data.model.SectorSource.OSM &&
                cached.roads.size >= 14 &&
                cached.buildings.size >= 110 &&
                cached.worldSize >= 4700f
            ) {
                return Result.success(cached)
            }
        }
        val radius = if (bundledSector.id == "col_bogota") 2150 else 1850
        val fetched = osmClient.fetchSector(
            lat = bundledSector.latitude,
            lon = bundledSector.longitude,
            name = bundledSector.name,
            radiusMeters = radius,
            populationHint = bundledSector.realPopulation
        )
        return fetched.map { osm ->
            val merged = osm.copy(
                id = bundledSector.id,
                name = bundledSector.name,
                regionLabel = bundledSector.regionLabel,
                source = com.example.data.model.SectorSource.OSM,
                difficulty = bundledSector.difficulty,
                latitude = bundledSector.latitude,
                longitude = bundledSector.longitude,
                realPopulation = bundledSector.realPopulation,
                baseCivilians = maxOf(osm.baseCivilians, bundledSector.baseCivilians),
                initialZombies = bundledSector.initialZombies,
                startingBudget = bundledSector.startingBudget,
                landmarks = if (osm.landmarks.size >= 3) osm.landmarks else bundledSector.landmarks,
                orderIndex = bundledSector.orderIndex
            )
            withContext(Dispatchers.IO) {
                dao.insertSector(SectorCodec.toEntity(merged))
            }
            merged
        }
    }

    suspend fun deleteCachedSector(id: String) = withContext(Dispatchers.IO) {
        dao.deleteSectorById(id)
    }

    suspend fun saveMatchOutcome(outcome: MissionOutcome) = withContext(Dispatchers.IO) {
        dao.insertMatchResult(
            MatchResultEntity(
                sectorId = outcome.sectorId,
                sectorName = outcome.sectorName,
                mode = outcome.mode.name,
                difficulty = outcome.difficulty.name,
                victory = outcome.victory,
                rankCode = outcome.rank.name,
                score = outcome.score,
                wavesCleared = outcome.wavesCleared,
                zonesFallen = outcome.zonesFallen,
                civiliansSaved = outcome.civiliansSaved,
                civiliansTotal = outcome.civiliansTotal,
                civiliansInfected = outcome.civiliansInfected,
                civiliansCollateral = outcome.civiliansCollateral,
                zombiesEliminated = outcome.zombiesEliminated,
                elapsedSeconds = outcome.elapsedSeconds,
                usedQualityTier = outcome.usedQualityTier.name,
                timestampMs = outcome.timestampMs
            )
        )
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) { dao.clearMatchHistory() }

    suspend fun getBestScore(sectorId: String): Int? = withContext(Dispatchers.IO) {
        dao.getBestScoreForSector(sectorId)
    }

    fun generateProceduralSector(): SectorData = BundledSectors.generateProcedural()
}
