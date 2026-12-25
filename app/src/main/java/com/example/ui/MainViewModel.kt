package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsStore
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.GameMode
import com.example.data.model.GameSettings
import com.example.data.model.LoadoutConfig
import com.example.data.model.MissionOutcome
import com.example.data.model.OsmSearchResult
import com.example.data.model.QualityMode
import com.example.data.model.SectorData
import com.example.data.repository.GameRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AppScreen {
    data object CommandCenter : AppScreen
    data object CampaignSectors : AppScreen
    data object OsmSearch : AppScreen
    data object CachedSectors : AppScreen
    data object History : AppScreen
    data object Settings : AppScreen
    data class Briefing(val sector: SectorData) : AppScreen
    data class Battle(
        val sector: SectorData,
        val mode: GameMode,
        val difficulty: DifficultyLevel,
        val loadout: LoadoutConfig = LoadoutConfig()
    ) : AppScreen
}

data class OsmUiState(
    val query: String = "",
    val radiusMeters: Int = 1300,
    val isSearching: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadingName: String? = null,
    val results: List<OsmSearchResult> = emptyList(),
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val hasSearched: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val settingsStore = SettingsStore(application)
    val repository = GameRepository(database.broteCeroDao(), settingsStore)

    private val backStack = ArrayDeque<AppScreen>()
    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.CommandCenter)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    val settings: StateFlow<GameSettings> = repository.settings
    val loadout: StateFlow<LoadoutConfig> = repository.loadout
    val bundledSectors: List<SectorData> = repository.bundledSectors

    val cachedSectors: StateFlow<List<SectorData>> = repository.cachedSectors
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val matchHistory: StateFlow<List<MissionOutcome>> = repository.matchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _osmState = MutableStateFlow(OsmUiState())
    val osmState: StateFlow<OsmUiState> = _osmState.asStateFlow()

    private val _briefingBestScore = MutableStateFlow<Int?>(null)
    val briefingBestScore: StateFlow<Int?> = _briefingBestScore.asStateFlow()

    private val _loadingCityId = MutableStateFlow<String?>(null)
    val loadingCityId: StateFlow<String?> = _loadingCityId.asStateFlow()

    private val _cityLoadNotice = MutableStateFlow<String?>(null)
    val cityLoadNotice: StateFlow<String?> = _cityLoadNotice.asStateFlow()

    fun clearCityLoadNotice() { _cityLoadNotice.value = null }

    fun navigateTo(screen: AppScreen) {
        if (_currentScreen.value == screen) return
        backStack.addLast(_currentScreen.value)
        _currentScreen.value = screen
        if (screen is AppScreen.Briefing) {
            _briefingBestScore.value = null
            viewModelScope.launch {
                _briefingBestScore.value = repository.getBestScore(screen.sector.id)
            }
        }
    }

    fun selectCampaignCity(sector: SectorData) {
        if (_loadingCityId.value != null) return
        viewModelScope.launch {
            _loadingCityId.value = sector.id
            _cityLoadNotice.value = null
            val res = repository.loadCampaignCity(sector, forceRefresh = false)
            _loadingCityId.value = null
            res.fold(
                onSuccess = { realSector ->
                    navigateTo(AppScreen.Briefing(realSector))
                },
                onFailure = {
                    _cityLoadNotice.value = "Sin red OSM: usando traza offline propia de ${sector.name}"
                    navigateTo(AppScreen.Briefing(sector))
                }
            )
        }
    }

    fun refreshCityFromOsm(sector: SectorData) {
        if (_loadingCityId.value != null) return
        viewModelScope.launch {
            _loadingCityId.value = sector.id
            _cityLoadNotice.value = null
            val res = repository.loadCampaignCity(sector, forceRefresh = true)
            _loadingCityId.value = null
            res.fold(
                onSuccess = { realSector ->
                    _currentScreen.value = AppScreen.Briefing(realSector)
                    _cityLoadNotice.value = "Mapa real de ${sector.name} actualizado y guardado"
                },
                onFailure = { err ->
                    _cityLoadNotice.value = err.message ?: "No se pudo descargar el mapa real de ${sector.name}"
                }
            )
        }
    }

    fun navigateBack() {
        _currentScreen.value = backStack.removeLastOrNull() ?: AppScreen.CommandCenter
    }

    fun popToHome() {
        backStack.clear()
        _currentScreen.value = AppScreen.CommandCenter
    }

    fun quickDeploy() {
        val target = cachedSectors.value.firstOrNull() ?: bundledSectors.first()
        if (target.source == com.example.data.model.SectorSource.BUNDLED) {
            selectCampaignCity(target)
        } else {
            navigateTo(AppScreen.Briefing(target))
        }
    }

    fun generateAndOpenProcedural() {
        val generated = repository.generateProceduralSector()
        viewModelScope.launch { repository.saveProceduralSector(generated) }
        navigateTo(AppScreen.Briefing(generated))
    }

    fun resolveInitialTier(): EffectiveQualityTier = repository.resolveInitialTier()

    fun setQualityMode(mode: QualityMode) = repository.setQualityMode(mode)
    fun setAutoDegrade(enabled: Boolean) = repository.setAutoDegrade(enabled)
    fun setShowFps(enabled: Boolean) = repository.setShowFps(enabled)
    fun setHaptics(enabled: Boolean) = repository.setHaptics(enabled)
    fun setSound(enabled: Boolean) = repository.setSound(enabled)
    fun setSfxVolume(vol: Float) = repository.setSfxVolume(vol)
    fun setAmbientVolume(vol: Float) = repository.setAmbientVolume(vol)
    fun updateLoadout(config: LoadoutConfig) = repository.updateLoadout(config)

    fun updateOsmQuery(q: String) {
        _osmState.value = _osmState.value.copy(query = q, errorMessage = null)
    }

    fun updateOsmRadius(radius: Int) {
        _osmState.value = _osmState.value.copy(radiusMeters = radius)
    }

    fun submitOsmSearch() {
        val query = _osmState.value.query.trim()
        if (query.length < 2) {
            _osmState.value = _osmState.value.copy(errorMessage = "Ingresa al menos 2 letras.")
            return
        }
        if (_osmState.value.isSearching || _osmState.value.isDownloading) return

        viewModelScope.launch {
            _osmState.value = _osmState.value.copy(isSearching = true, errorMessage = null, infoMessage = null, hasSearched = true)
            repository.searchOsmCities(query).fold(
                onSuccess = { items ->
                    _osmState.value = _osmState.value.copy(
                        isSearching = false,
                        results = items,
                        infoMessage = if (items.isEmpty()) "No se encontraron resultados." else null
                    )
                },
                onFailure = { err ->
                    _osmState.value = _osmState.value.copy(
                        isSearching = false,
                        results = emptyList(),
                        errorMessage = err.message ?: "No se pudo consultar OpenStreetMap."
                    )
                }
            )
        }
    }

    fun downloadOsmSector(item: OsmSearchResult) {
        if (_osmState.value.isDownloading) return
        val radius = _osmState.value.radiusMeters
        viewModelScope.launch {
            _osmState.value = _osmState.value.copy(isDownloading = true, downloadingName = item.shortName, errorMessage = null)
            repository.downloadAndCacheSector(item, radius).fold(
                onSuccess = { sector ->
                    _osmState.value = _osmState.value.copy(isDownloading = false, downloadingName = null)
                    navigateTo(AppScreen.Briefing(sector))
                },
                onFailure = { err ->
                    _osmState.value = _osmState.value.copy(
                        isDownloading = false,
                        downloadingName = null,
                        errorMessage = err.message ?: "No se pudo descargar el mapa."
                    )
                }
            )
        }
    }

    fun deleteCachedSector(id: String) {
        viewModelScope.launch { repository.deleteCachedSector(id) }
    }

    fun saveMatchOutcome(outcome: MissionOutcome) {
        viewModelScope.launch { repository.saveMatchOutcome(outcome) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }
}
