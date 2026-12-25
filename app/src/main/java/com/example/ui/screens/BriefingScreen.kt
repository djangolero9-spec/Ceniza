package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.GameMode
import com.example.data.model.GameSettings
import com.example.data.model.LoadoutConfig
import com.example.data.model.QualityMode
import com.example.data.model.SectorData
import com.example.data.model.SectorSource
import com.example.ui.components.DeckBuilderOverlay
import com.example.ui.components.DifficultyBars
import com.example.ui.components.SectorMiniMap
import com.example.ui.components.StatPill
import com.example.ui.components.TacticalTopBar
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline

@Composable
fun BriefingScreen(
    sector: SectorData,
    bestScore: Int?,
    settings: GameSettings,
    loadout: LoadoutConfig,
    effectiveTier: EffectiveQualityTier,
    isRefreshingOsm: Boolean = false,
    noticeMessage: String? = null,
    onRefreshOsm: () -> Unit = {},
    onUpdateLoadout: (LoadoutConfig) -> Unit = {},
    onQualityModeChange: (QualityMode) -> Unit,
    onDeploy: (GameMode, DifficultyLevel, LoadoutConfig) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var selectedMode by remember { mutableStateOf(GameMode.CAMPAIGN) }
    var selectedDifficulty by remember { mutableStateOf(DifficultyLevel.NORMAL) }
    var showDeckEditor by remember { mutableStateOf(false) }
    val adjustedBudget = (sector.startingBudget * selectedDifficulty.startingBudgetScale).toInt()
    val isRealOsm = sector.source == SectorSource.OSM

    if (showDeckEditor) {
        DeckBuilderOverlay(
            initialLoadout = loadout,
            onSave = { updated ->
                onUpdateLoadout(updated)
                showDeckEditor = false
            },
            onDismiss = { showDeckEditor = false }
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().background(RadarVoid).windowInsetsPadding(WindowInsets.safeDrawing).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TacticalTopBar(
            title = "Briefing de Misión",
            subtitle = "${sector.source.label} · ${sector.worldSize.toInt()}×${sector.worldSize.toInt()}m",
            onBack = onBack
        )

        Column(
            modifier = Modifier.weight(1f).widthIn(max = 600.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!noticeMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = OrdnanceAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, OrdnanceAmber.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth().testTag("briefing_notice_banner")
                ) {
                    Text(
                        text = noticeMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = OrdnanceAmber,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Surface(shape = RoundedCornerShape(10.dp), color = CommandSurface, border = BorderStroke(1.dp, TacticalOutline), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    SectorMiniMap(sector = sector, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 11f))
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sector.name, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface)
                            Text(sector.regionLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DifficultyBars(difficulty = sector.difficulty)
                    }
                    if (sector.hasWater) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(shape = RoundedCornerShape(4.dp), color = AlliedCyan.copy(alpha = 0.14f), border = BorderStroke(1.dp, AlliedCyan.copy(alpha = 0.5f))) {
                            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.DirectionsBoat, contentDescription = null, tint = AlliedCyan, modifier = Modifier.size(16.dp))
                                Text("AGUA NAVEGABLE · ACORAZADO DISPONIBLE", style = MaterialTheme.typography.labelSmall, color = AlliedCyan)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onRefreshOsm,
                        enabled = !isRefreshingOsm,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (isRealOsm) RadarEmerald.copy(alpha = 0.6f) else AlliedCyan.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("refresh_osm_button")
                    ) {
                        if (isRefreshingOsm) {
                            CircularProgressIndicator(
                                color = AlliedCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("DESCARGANDO MAPA OSM…", style = MaterialTheme.typography.labelLarge, color = AlliedCyan)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Actualizar mapa OpenStreetMap",
                                tint = if (isRealOsm) RadarEmerald else AlliedCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isRealOsm) "ACTUALIZAR MAPA OSM" else "DESCARGAR MAPA REAL OSM",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isRealOsm) RadarEmerald else AlliedCyan
                            )
                        }
                    }
                }
            }

            val hordeLabel = when {
                sector.simulatedHordeTotal >= 1_000 -> String.format("%.1fk", sector.simulatedHordeTotal / 1000f)
                else -> "${sector.simulatedHordeTotal}"
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatPill("HORDA 1:10", hordeLabel, OutbreakCrimson, Modifier.weight(1f))
                StatPill("CIVILES", "${sector.baseCivilians}", AlliedCyan, Modifier.weight(1f))
                StatPill("FONDOS", "$$adjustedBudget", RadarEmerald, Modifier.weight(1f))
                StatPill("RÉCORD", bestScore?.toString() ?: "—", OrdnanceAmber, Modifier.weight(1f))
            }

            // Mazo Táctico (Equipamiento 7 / Batalla PH 7 / Ventajas 3)
            Surface(shape = RoundedCornerShape(10.dp), color = CommandSurface, border = BorderStroke(1.dp, AlliedCyan.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("MAZO DE COMBATE LISTO", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = AlliedCyan)
                            Text(
                                "Equip: ${loadout.equipmentDeck.joinToString(" · ") { it.shortLabel }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Batalla PH: ${loadout.battleDeck.joinToString(" · ") { it.shortLabel }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = OutbreakCrimson
                            )
                            Text(
                                "Ventajas: ${if (loadout.perks.isEmpty()) "Ninguna" else loadout.perks.joinToString(" · ") { it.title }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RadarEmerald
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showDeckEditor = true },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, AlliedCyan),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("edit_deck_button")
                    ) {
                        Text("EDITAR MAZO (16 EQUIP · 15 PH · 6 VENTAJAS)", style = MaterialTheme.typography.labelLarge, color = AlliedCyan)
                    }
                }
            }

            Surface(shape = RoundedCornerShape(10.dp), color = CommandSurface, border = BorderStroke(1.dp, TacticalOutline), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MODO DE OPERACIÓN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GameMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = (if (mode == GameMode.SURVIVAL) OutbreakCrimson else RadarEmerald).copy(alpha = 0.22f),
                                    selectedLabelColor = if (mode == GameMode.SURVIVAL) OutbreakCrimson else RadarEmerald
                                ),
                                modifier = Modifier.weight(1f).testTag("mode_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Text(selectedMode.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(shape = RoundedCornerShape(10.dp), color = CommandSurface, border = BorderStroke(1.dp, TacticalOutline), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DIFICULTAD DEL BROTE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DifficultyLevel.entries.forEach { diff ->
                            val col = when (diff) {
                                DifficultyLevel.NORMAL -> RadarEmerald
                                DifficultyLevel.HARD -> OrdnanceAmber
                                DifficultyLevel.NIGHTMARE -> OutbreakCrimson
                            }
                            FilterChip(
                                selected = selectedDifficulty == diff,
                                onClick = { selectedDifficulty = diff },
                                label = { Text(diff.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = col.copy(alpha = 0.22f),
                                    selectedLabelColor = col
                                ),
                                modifier = Modifier.weight(1f).testTag("difficulty_chip_${diff.name.lowercase()}")
                            )
                        }
                    }
                    Text(selectedDifficulty.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(shape = RoundedCornerShape(10.dp), color = CommandSurface, border = BorderStroke(1.dp, TacticalOutline), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("PERFIL GRÁFICO (${effectiveTier.label})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QualityMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.qualityMode == mode,
                                onClick = { onQualityModeChange(mode) },
                                label = { Text(if (mode == QualityMode.AUTO) "AUTO" else mode.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = RadarEmerald.copy(alpha = 0.2f), selectedLabelColor = RadarEmerald),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        Surface(color = CommandSurface, border = BorderStroke(1.dp, TacticalOutline), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { onDeploy(selectedMode, selectedDifficulty, loadout) },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RadarEmerald, contentColor = RadarVoid),
                modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).padding(16.dp).height(54.dp).testTag("deploy_sector_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("DESPLEGAR (${selectedDifficulty.label})", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}
