package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppScreen
import com.example.ui.MainViewModel
import com.example.ui.screens.BattleScreen
import com.example.ui.screens.BriefingScreen
import com.example.ui.screens.CachedSectorsScreen
import com.example.ui.screens.CampaignSectorsScreen
import com.example.ui.screens.CommandCenterScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.OsmSearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BroteCeroTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            BroteCeroTheme {
                val vm: MainViewModel = viewModel()
                val screen by vm.currentScreen.collectAsStateWithLifecycle()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val loadout by vm.loadout.collectAsStateWithLifecycle()
                val cachedSectors by vm.cachedSectors.collectAsStateWithLifecycle()
                val history by vm.matchHistory.collectAsStateWithLifecycle()
                val osmState by vm.osmState.collectAsStateWithLifecycle()
                val bestScore by vm.briefingBestScore.collectAsStateWithLifecycle()
                val loadingCityId by vm.loadingCityId.collectAsStateWithLifecycle()
                val cityLoadNotice by vm.cityLoadNotice.collectAsStateWithLifecycle()
                val effectiveTier = vm.resolveInitialTier()

                when (val current = screen) {
                    is AppScreen.CommandCenter -> CommandCenterScreen(
                        settings = settings,
                        effectiveTier = effectiveTier,
                        cachedCount = cachedSectors.size,
                        historyCount = history.size,
                        onQuickDeploy = { vm.quickDeploy() },
                        onOpenCampaign = { vm.navigateTo(AppScreen.CampaignSectors) },
                        onOpenOsmSearch = { vm.navigateTo(AppScreen.OsmSearch) },
                        onOpenCached = { vm.navigateTo(AppScreen.CachedSectors) },
                        onOpenHistory = { vm.navigateTo(AppScreen.History) },
                        onOpenSettings = { vm.navigateTo(AppScreen.Settings) }
                    )

                    is AppScreen.CampaignSectors -> CampaignSectorsScreen(
                        sectors = vm.bundledSectors,
                        cachedIds = cachedSectors.filter { it.source == com.example.data.model.SectorSource.OSM }.map { it.id }.toSet(),
                        liberatedIds = history.filter { it.victory }.map { it.sectorId }.toSet(),
                        loadingCityId = loadingCityId,
                        onSelectSector = { vm.selectCampaignCity(it) },
                        onGenerateProcedural = { vm.generateAndOpenProcedural() },
                        onBack = { vm.navigateBack() }
                    )

                    is AppScreen.OsmSearch -> OsmSearchScreen(
                        state = osmState,
                        onQueryChange = { vm.updateOsmQuery(it) },
                        onRadiusChange = { vm.updateOsmRadius(it) },
                        onSearchSubmit = { vm.submitOsmSearch() },
                        onDownloadSector = { vm.downloadOsmSector(it) },
                        onBack = { vm.navigateBack() }
                    )

                    is AppScreen.CachedSectors -> CachedSectorsScreen(
                        sectors = cachedSectors,
                        onSelectSector = { vm.navigateTo(AppScreen.Briefing(it)) },
                        onDeleteSector = { vm.deleteCachedSector(it) },
                        onOpenOsmSearch = { vm.navigateTo(AppScreen.OsmSearch) },
                        onBack = { vm.navigateBack() }
                    )

                    is AppScreen.History -> HistoryScreen(
                        history = history,
                        onClearHistory = { vm.clearHistory() },
                        onBack = { vm.navigateBack() }
                    )

                    is AppScreen.Settings -> SettingsScreen(
                        settings = settings,
                        effectiveTier = effectiveTier,
                        onQualityModeChange = { vm.setQualityMode(it) },
                        onAutoDegradeChange = { vm.setAutoDegrade(it) },
                        onShowFpsChange = { vm.setShowFps(it) },
                        onHapticsChange = { vm.setHaptics(it) },
                        onSoundChange = { vm.setSound(it) },
                        onSfxVolumeChange = { vm.setSfxVolume(it) },
                        onAmbientVolumeChange = { vm.setAmbientVolume(it) },
                        onBack = { vm.navigateBack() }
                    )

                    is AppScreen.Briefing -> BriefingScreen(
                        sector = current.sector,
                        bestScore = bestScore,
                        settings = settings,
                        loadout = loadout,
                        effectiveTier = effectiveTier,
                        isRefreshingOsm = loadingCityId == current.sector.id,
                        noticeMessage = cityLoadNotice,
                        onRefreshOsm = { vm.refreshCityFromOsm(current.sector) },
                        onUpdateLoadout = { vm.updateLoadout(it) },
                        onQualityModeChange = { vm.setQualityMode(it) },
                        onDeploy = { mode, diff, chosenLoadout ->
                            vm.navigateTo(AppScreen.Battle(current.sector, mode, diff, chosenLoadout))
                        },
                        onBack = { vm.navigateBack() }
                    )

                    is AppScreen.Battle -> BattleScreen(
                        sector = current.sector,
                        mode = current.mode,
                        difficulty = current.difficulty,
                        loadout = current.loadout,
                        initialTier = effectiveTier,
                        settings = settings,
                        onSaveOutcome = { vm.saveMatchOutcome(it) },
                        onExit = { vm.popToHome() }
                    )
                }
            }
        }
    }
}
