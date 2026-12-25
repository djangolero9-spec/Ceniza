package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BattlePhase
import com.example.data.model.EquipmentCard
import com.example.data.model.HudSnapshot
import com.example.data.model.SelectedEntityInfo
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.CommandSurfaceElevated
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline
import kotlin.math.roundToInt

@Composable
fun BattleTopHud(
    hud: HudSnapshot,
    showDatosPanel: Boolean,
    onToggleDatos: () -> Unit,
    onTogglePause: () -> Unit,
    onSelectSpeed: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = CommandSurface.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, TacticalOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onTogglePause,
                    modifier = Modifier.testTag("battle_pause_button")
                ) {
                    Icon(Icons.Default.Pause, contentDescription = "Pausar", tint = MaterialTheme.colorScheme.onSurface)
                }

                Column(modifier = Modifier.weight(1f)) {
                    val safePct = ((hud.civiliansSafeInZone.toFloat() / hud.civiliansTotal.coerceAtLeast(1)) * 100f).roundToInt()
                    Text(
                        text = "COBERTURA: ${hud.coveragePercent.roundToInt()}%/${hud.maxCoveragePercent.roundToInt()}% · ZONAS ${hud.safeZonesActive}/${hud.maxSafeZones} · A SALVO $safePct%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (hud.coveragePercent >= hud.maxCoveragePercent - 1f) OrdnanceAmber else RadarEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "NIVEL ${hud.currentWave}/${hud.totalWaves} · $${hud.budget} · ${hud.phPoints} PH · HORDA ${hud.zombiesActive} (${hud.civiliansAlive} civ)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Selector 1/2x · 1x · 2x · 4x
                val nextSpeed = when {
                    hud.speedMultiplier <= 0.6f -> 1f
                    hud.speedMultiplier <= 1.2f -> 2f
                    hud.speedMultiplier <= 2.5f -> 4f
                    else -> 0.5f
                }
                val speedLabel = when {
                    hud.speedMultiplier <= 0.6f -> "½x"
                    hud.speedMultiplier <= 1.2f -> "1x"
                    hud.speedMultiplier <= 2.5f -> "2x"
                    else -> "4x"
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = CommandSurfaceElevated,
                    border = BorderStroke(1.dp, AlliedCyan.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { onSelectSpeed(nextSpeed) }
                        .testTag("speed_toggle_button")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                        Text(speedLabel, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = AlliedCyan)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (showDatosPanel) RadarEmerald.copy(alpha = 0.22f) else CommandSurfaceElevated,
                    border = BorderStroke(1.dp, if (showDatosPanel) RadarEmerald else TacticalOutline),
                    modifier = Modifier
                        .height(48.dp)
                        .clickable(onClick = onToggleDatos)
                        .testTag("datos_toggle_button")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                        Text("Datos", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = if (showDatosPanel) RadarEmerald else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        if (hud.phase == BattlePhase.ACTIVE) {
            LinearProgressIndicator(
                progress = { hud.waveProgress },
                color = OutbreakCrimson,
                trackColor = CommandSurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
            )
        }
    }
}

@Composable
fun DatosTelemetryCard(
    hud: HudSnapshot,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val civPct = ((hud.civiliansAlive.toFloat() / hud.civiliansTotal.coerceAtLeast(1)) * 100f).roundToInt()
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = CommandSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, TacticalOutline),
        modifier = modifier.widthIn(min = 190.dp, max = 240.dp).testTag("datos_panel")
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("DATOS TÁCTICOS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = RadarEmerald)
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Cerrar Datos", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }
            Text("Civiles restantes: $civPct% (${hud.civiliansAlive}/${hud.civiliansTotal})", style = MaterialTheme.typography.bodySmall, color = Color.White)
            Text("A salvo en zonas: ${hud.civiliansSafeInZone}", style = MaterialTheme.typography.labelSmall, color = RadarEmerald)
            Text("Zombis activos: ${hud.zombiesActive} (Anf:${hud.zombiesAmphibiousActive} Exp:${hud.zombiesExplosiveActive})", style = MaterialTheme.typography.labelSmall, color = OutbreakCrimson)
            Text("Puentes: ${hud.bridgesIntact}/${hud.bridgesTotal} · FPS: ${hud.fps}", style = MaterialTheme.typography.labelSmall, color = AlliedCyan)
            if (hud.unitKills.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text("BAJAS POR UNIDAD", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = OrdnanceAmber)
                hud.unitKills.take(5).forEach { entry ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(entry.label, style = MaterialTheme.typography.labelSmall, color = Color(entry.colorHex), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${entry.kills}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun BuildingUpgradeInspectorCard(
    info: SelectedEntityInfo,
    budget: Int,
    deckEquipment: List<EquipmentCard>,
    onAssignCard: (EquipmentCard) -> Unit,
    onUpgrade: (Int) -> Unit,
    onRefund: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CommandSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, AlliedCyan.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .testTag("building_inspector_card")
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(info.title.uppercase(), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                    Text(info.subtitle, style = MaterialTheme.typography.labelSmall, color = AlliedCyan)
                }
                if (info.sellRefund > 0) {
                    OutlinedButton(
                        onClick = onRefund,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.height(48.dp).testTag("sell_entity_button")
                    ) {
                        Icon(Icons.Default.Sell, contentDescription = "Vender", modifier = Modifier.size(16.dp), tint = OrdnanceAmber)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("+$${info.sellRefund}", color = OrdnanceAmber, style = MaterialTheme.typography.labelMedium)
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Cerrar inspector", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (info.isBuilding && info.assignedCard == null) {
                // Ocupar rápidamente edificio seleccionado con cartas de edificio del mazo
                val buildingCards = deckEquipment.filter { it.isBuildingUnit }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    buildingCards.take(4).forEach { card ->
                        val col = Color(card.colorHex)
                        OutlinedButton(
                            onClick = { onAssignCard(card) },
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, col),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text(
                                text = card.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = col,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else if (info.isBuilding && info.assignedCard != null && info.upgradeLevel < info.maxUpgradeLevel) {
                val canAfford = budget >= info.nextUpgradeCost
                Button(
                    onClick = { onUpgrade(info.id) },
                    enabled = canAfford,
                    colors = ButtonDefaults.buttonColors(containerColor = RadarEmerald, contentColor = RadarVoid),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("upgrade_building_button")
                ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "MEJORAR A NV${info.upgradeLevel + 1} ($${info.nextUpgradeCost}) · ${info.nextUpgradeLabel ?: ""}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
