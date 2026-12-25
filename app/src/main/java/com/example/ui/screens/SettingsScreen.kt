package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.GameSettings
import com.example.data.model.QualityMode
import com.example.data.model.QualityProfile
import com.example.ui.components.TacticalTopBar
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.CommandSurfaceElevated
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline

@Composable
fun SettingsScreen(
    settings: GameSettings,
    effectiveTier: EffectiveQualityTier,
    onQualityModeChange: (QualityMode) -> Unit,
    onAutoDegradeChange: (Boolean) -> Unit,
    onShowFpsChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onAmbientVolumeChange: (Float) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val profile = QualityProfile.forTier(effectiveTier)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RadarVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TacticalTopBar(
            title = "Rendimiento y Audio",
            subtitle = "BAJO · MEDIO · ALTO · PCM OFFLINE",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CommandSurfaceElevated,
                border = BorderStroke(1.dp, RadarEmerald.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "HARDWARE DETECTADO: GAMA ${settings.detectedTier.label}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = RadarEmerald
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Activo: ${effectiveTier.label} · Hasta ${profile.maxAgents} entidades · Mapa ${profile.mapBitmapSize}px",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text("MODO GRÁFICO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            QualityMode.entries.forEach { mode ->
                val selected = settings.qualityMode == mode
                val accent = when (mode) {
                    QualityMode.AUTO, QualityMode.HIGH -> RadarEmerald
                    QualityMode.LOW -> OrdnanceAmber
                    QualityMode.MEDIUM -> AlliedCyan
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CommandSurface,
                    border = BorderStroke(1.dp, if (selected) accent else TacticalOutline),
                    modifier = Modifier.fillMaxWidth().clickable { onQualityModeChange(mode) }.testTag("quality_mode_${mode.name.lowercase()}")
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selected, onClick = { onQualityModeChange(mode) }, colors = RadioButtonDefaults.colors(selectedColor = accent))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.label, style = MaterialTheme.typography.titleMedium, color = if (selected) accent else MaterialTheme.colorScheme.onSurface)
                            Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Text("AUDIO PCM OFFLINE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

            SettingSwitchRow("Audio táctico", "Disparos, explosiones, sirenas y ambiente", settings.soundEnabled, onSoundChange)

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CommandSurface,
                border = BorderStroke(1.dp, TacticalOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Efectos de sonido (SFX)", style = MaterialTheme.typography.bodyMedium)
                        Text("${(settings.sfxVolume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = RadarEmerald)
                    }
                    Slider(
                        value = settings.sfxVolume,
                        onValueChange = onSfxVolumeChange,
                        enabled = settings.soundEnabled,
                        colors = SliderDefaults.colors(thumbColor = RadarEmerald, activeTrackColor = RadarEmerald)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Ambiente militar / radar", style = MaterialTheme.typography.bodyMedium)
                        Text("${(settings.ambientVolume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = AlliedCyan)
                    }
                    Slider(
                        value = settings.ambientVolume,
                        onValueChange = onAmbientVolumeChange,
                        enabled = settings.soundEnabled,
                        colors = SliderDefaults.colors(thumbColor = AlliedCyan, activeTrackColor = AlliedCyan)
                    )
                }
            }

            Text("OPCIONES TÁCTICAS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))

            SettingSwitchRow("Auto-ajuste por FPS", "Reduce carga visual automáticamente si bajan los FPS", settings.autoDegradeOnLowFps, onAutoDegradeChange)
            SettingSwitchRow("Mostrar contador de FPS", "Indicador discreto en la consola del campo de batalla", settings.showFpsCounter, onShowFpsChange)
            SettingSwitchRow("Vibración háptica", "Alertas de brote, puertas, despliegue y explosiones", settings.hapticsEnabled, onHapticsChange)

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CommandSurface,
                border = BorderStroke(1.dp, TacticalOutline),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("ATRIBUCIÓN Y PRIVACIDAD", style = MaterialTheme.typography.labelSmall, color = AlliedCyan)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Datos cartográficos: © OpenStreetMap contributors (ODbL). El progreso, récords y mapas descargados se almacenan únicamente en este dispositivo sin cuenta.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = CommandSurface,
        border = BorderStroke(1.dp, TacticalOutline),
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(checkedThumbColor = RadarVoid, checkedTrackColor = RadarEmerald)
            )
        }
    }
}
