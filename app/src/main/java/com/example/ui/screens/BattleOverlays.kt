package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.GameSettings
import com.example.data.model.MatchRank
import com.example.data.model.MissionOutcome
import com.example.ui.components.StatPill
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.CommandSurfaceElevated
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline

@Composable
fun BattlePauseOverlay(
    sectorName: String,
    effectiveTier: EffectiveQualityTier,
    settings: GameSettings,
    onSelectTier: (EffectiveQualityTier) -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RadarVoid.copy(alpha = 0.80f))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = CommandSurface,
            border = BorderStroke(1.dp, TacticalOutline),
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("OPERACIÓN EN PAUSA", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(sectorName, style = MaterialTheme.typography.labelSmall, color = RadarEmerald)

                Text("CALIDAD GRÁFICA EN VIVO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EffectiveQualityTier.entries.forEach { tier ->
                        FilterChip(
                            selected = effectiveTier == tier,
                            onClick = { onSelectTier(tier) },
                            label = { Text(tier.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RadarEmerald.copy(alpha = 0.22f),
                                selectedLabelColor = RadarEmerald
                            ),
                            modifier = Modifier.weight(1f).testTag("pause_tier_${tier.name.lowercase()}")
                        )
                    }
                }

                Text(
                    text = "Audio PCM: SFX ${(settings.sfxVolume * 100).toInt()}% · Ambiente ${(settings.ambientVolume * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onResume,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RadarEmerald, contentColor = RadarVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_resume_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("REANUDAR", style = MaterialTheme.typography.labelLarge)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onRestart,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, TacticalOutline),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_restart_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("REINICIAR", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onExit,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, OutbreakCrimson.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_exit_button")
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null, tint = OutbreakCrimson, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SALIR", color = OutbreakCrimson, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun MissionOutcomeOverlay(
    outcome: MissionOutcome,
    onRetry: () -> Unit,
    onExit: () -> Unit
) {
    val accent = when (outcome.rank) {
        MatchRank.S -> RadarEmerald
        MatchRank.A -> AlliedCyan
        MatchRank.B, MatchRank.C -> OrdnanceAmber
        MatchRank.F -> OutbreakCrimson
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RadarVoid.copy(alpha = 0.86f))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = CommandSurface,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(outcome.rank.code, style = MaterialTheme.typography.displayLarge, color = accent)
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (outcome.victory) "VICTORIA" else "CUARENTENA FALLIDA",
                            style = MaterialTheme.typography.headlineLarge,
                            color = accent
                        )
                        Text(outcome.rank.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = "${outcome.mode.label} · ${outcome.difficulty.label} · ${outcome.wavesCleared} nivel(es) · ${outcome.elapsedSeconds}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CommandSurfaceElevated,
                    border = BorderStroke(1.dp, TacticalOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("PUNTUACIÓN FINAL", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${outcome.score}", style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold), color = accent)
                    }
                }

                val formattedKills = java.text.NumberFormat.getIntegerInstance().format(outcome.zombiesEliminated)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatPill("SALVADOS", "${outcome.civiliansSaved}/${outcome.civiliansTotal}", AlliedCyan, Modifier.weight(1f))
                    StatPill("ZOMBIS", formattedKills, RadarEmerald, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatPill("INFECTADOS", "${outcome.civiliansInfected}", OrdnanceAmber, Modifier.weight(1f))
                    StatPill("COLATERAL", "${outcome.civiliansCollateral}", OutbreakCrimson, Modifier.weight(1f))
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RadarEmerald, contentColor = RadarVoid),
                        modifier = Modifier.weight(1f).height(50.dp).testTag("outcome_retry_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("REINTENTAR", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onExit,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, TacticalOutline),
                        modifier = Modifier.weight(1f).height(50.dp).testTag("outcome_exit_button")
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("MENÚ", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
