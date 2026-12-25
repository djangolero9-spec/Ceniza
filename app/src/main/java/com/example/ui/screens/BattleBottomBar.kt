package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Fence
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Paragliding
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Polyline
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BattleCard
import com.example.data.model.BattlePhase
import com.example.data.model.EquipmentCard
import com.example.data.model.HudSnapshot
import com.example.data.model.InputMode
import com.example.data.model.LoadoutConfig
import com.example.data.model.TacticalAction
import com.example.data.model.ViewMode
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
fun BattleBottomBar(
    hud: HudSnapshot,
    loadout: LoadoutConfig,
    hasWater: Boolean,
    dockMode: Int,
    activeAction: TacticalAction,
    selectedEquipment: EquipmentCard?,
    selectedBattle: BattleCard?,
    viewMode: ViewMode,
    inputMode: InputMode,
    draftCorridorCount: Int,
    onSelectDockMode: (Int) -> Unit,
    onSelectEquipment: (EquipmentCard) -> Unit,
    onSelectBattle: (BattleCard) -> Unit,
    onSelectPerimeterTool: (TacticalAction) -> Unit,
    onToggleViewMode: () -> Unit,
    onToggleInputMode: () -> Unit,
    onStartWave: () -> Unit,
    onUndoDraftZone: () -> Unit,
    onClearDraftZone: () -> Unit,
    onCommitDraftZone: () -> Unit,
    onUndoCorridor: () -> Unit,
    onClearCorridor: () -> Unit,
    onCommitCorridor: () -> Unit,
    onRefundAllPlanning: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Barra de polígono de Zona Segura en trazado
        if (hud.draftPointsCount > 0 && activeAction == TacticalAction.DRAW_SAFE_ZONE) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CommandSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, if (hud.draftZoneValid || hud.draftPointsCount < 3) RadarEmerald else OutbreakCrimson),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${hud.draftPointsCount} pts · ${hud.draftBuildingsCount} edif. · +${hud.draftCoveragePercent.roundToInt()}% cob.",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = AlliedCyan
                        )
                        Text(
                            text = if (hud.draftPointsCount < 3) "Toca al menos 3 vértices para cerrar" else "Costo: $${hud.draftZoneCost}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hud.draftPointsCount >= 3 && !hud.draftZoneValid) OutbreakCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onUndoDraftZone) {
                        Icon(Icons.Default.Undo, contentDescription = "Deshacer punto")
                    }
                    IconButton(onClick = onClearDraftZone) {
                        Icon(Icons.Default.Close, contentDescription = "Cancelar zona")
                    }
                    Button(
                        onClick = onCommitDraftZone,
                        enabled = hud.draftZoneValid,
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RadarEmerald, contentColor = RadarVoid),
                        modifier = Modifier.height(48.dp).testTag("close_polygon_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CERRAR", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }

        // Barra de trazado de Corredor [Q]
        if (draftCorridorCount > 0 && activeAction == TacticalAction.DRAW_CORRIDOR) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CommandSurface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, AlliedCyan),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "CORREDOR [Q] · $draftCorridorCount puntos",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = AlliedCyan,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onUndoCorridor) {
                        Icon(Icons.Default.Undo, contentDescription = "Deshacer")
                    }
                    IconButton(onClick = onClearCorridor) {
                        Icon(Icons.Default.Close, contentDescription = "Cancelar")
                    }
                    Button(
                        onClick = onCommitCorridor,
                        enabled = draftCorridorCount >= 2,
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AlliedCyan, contentColor = RadarVoid),
                        modifier = Modifier.height(48.dp).testTag("commit_corridor_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("TRAZAR", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }

        // Botón LISTO / REEMBOLSAR en Planificación o Intermisión
        if ((hud.phase == BattlePhase.PLANNING || hud.phase == BattlePhase.INTERMISSION) &&
            hud.draftPointsCount == 0 && draftCorridorCount == 0
        ) {
            val waveNum = if (hud.phase == BattlePhase.PLANNING) 1 else hud.currentWave + 1
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onRefundAllPlanning,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, OrdnanceAmber.copy(alpha = 0.7f)),
                    modifier = Modifier.height(48.dp).testTag("refund_all_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reembolsar todo", tint = OrdnanceAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("REEMB.", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = OrdnanceAmber)
                }
                Button(
                    onClick = onStartWave,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hud.phase == BattlePhase.PLANNING) OutbreakCrimson else RadarEmerald,
                        contentColor = if (hud.phase == BattlePhase.PLANNING) Color.White else RadarVoid
                    ),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("start_wave_button")
                ) {
                    Icon(if (hud.phase == BattlePhase.PLANNING) Icons.Default.Warning else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "LISTO · INICIAR NIVEL $waveNum/${hud.totalWaves}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        // Barra principal del mazo + toggles de Pintura y Clases/Altura
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = CommandSurface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, TacticalOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ModeChip(
                        label = "EQUIP ($)",
                        selected = dockMode == 0,
                        accent = RadarEmerald,
                        testTag = "dock_tab_equipment",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectDockMode(0) }
                    )
                    ModeChip(
                        label = "BATALLA (${hud.phPoints}PH)",
                        selected = dockMode == 1,
                        accent = OrdnanceAmber,
                        testTag = "dock_tab_battle",
                        modifier = Modifier.weight(1.1f),
                        onClick = { onSelectDockMode(1) }
                    )
                    ModeChip(
                        label = "ZONAS",
                        selected = dockMode == 2,
                        accent = AlliedCyan,
                        testTag = "dock_tab_zones",
                        modifier = Modifier.weight(0.85f),
                        onClick = { onSelectDockMode(2) }
                    )
                    // Toggle Clases / Altura
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (viewMode == ViewMode.HEIGHT) AlliedCyan.copy(alpha = 0.22f) else CommandSurfaceElevated,
                        border = BorderStroke(1.dp, if (viewMode == ViewMode.HEIGHT) AlliedCyan else TacticalOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onToggleViewMode)
                            .testTag("view_mode_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                if (viewMode == ViewMode.HEIGHT) Icons.Default.Apartment else Icons.Default.Layers,
                                contentDescription = "Cambiar vista Clases o Altura",
                                tint = if (viewMode == ViewMode.HEIGHT) AlliedCyan else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = viewMode.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (viewMode == ViewMode.HEIGHT) AlliedCyan else Color.White
                            )
                        }
                    }
                    // Toggle Modo Clic / Modo Pintura
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (inputMode == InputMode.PAINT) OrdnanceAmber.copy(alpha = 0.25f) else CommandSurfaceElevated,
                        border = BorderStroke(1.dp, if (inputMode == InputMode.PAINT) OrdnanceAmber else TacticalOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onToggleInputMode)
                            .testTag("input_mode_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                if (inputMode == InputMode.PAINT) Icons.Default.Brush else Icons.Default.TouchApp,
                                contentDescription = "Alternar Modo Clic o Pintura",
                                tint = if (inputMode == InputMode.PAINT) OrdnanceAmber else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (inputMode == InputMode.PAINT) "Pintar" else "Clic",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (inputMode == InputMode.PAINT) OrdnanceAmber else Color.White
                            )
                        }
                    }
                }

                // Tira horizontal de cartas del mazo activo
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (dockMode) {
                        0 -> {
                            DeckStripCard(
                                icon = Icons.Default.ArrowUpward,
                                title = "MEJORAR",
                                subtitle = "NV1-3",
                                accent = Color.White,
                                selected = activeAction == TacticalAction.UPGRADE_MODE,
                                enabled = true,
                                testTag = "card_upgrade_mode",
                                onClick = { onSelectPerimeterTool(TacticalAction.UPGRADE_MODE) }
                            )
                            loadout.equipmentDeck.forEach { card ->
                                val waterOk = !card.waterOnly || hasWater
                                val minCost = if (card == EquipmentCard.GARRISON) 15 else card.cost
                                val canAfford = hud.budget >= minCost
                                val isSel = activeAction == TacticalAction.DEPLOY_EQUIPMENT && selectedEquipment == card
                                val sub = when {
                                    !waterOk -> "Sin río"
                                    card == EquipmentCard.GARRISON -> "$15+"
                                    else -> "$${card.cost}"
                                }
                                DeckStripCard(
                                    icon = equipmentIcon(card),
                                    title = card.shortLabel,
                                    subtitle = sub,
                                    accent = Color(card.colorHex),
                                    selected = isSel,
                                    enabled = waterOk && (canAfford || isSel),
                                    testTag = "equip_card_${card.name.lowercase()}",
                                    onClick = { onSelectEquipment(card) }
                                )
                            }
                        }

                        1 -> {
                            loadout.battleDeck.forEach { card ->
                                val uses = hud.battleUsesRemaining[card] ?: 0
                                val cd = hud.battleCooldowns[card] ?: 0f
                                val isSel = activeAction == TacticalAction.CAST_BATTLE && selectedBattle == card
                                val ready = uses > 0 && cd <= 0f && hud.phPoints >= card.phCost
                                val sub = when {
                                    uses <= 0 -> "0 usos"
                                    cd > 0f -> "${cd.roundToInt()}s"
                                    else -> "${card.phCost}PH · x$uses"
                                }
                                DeckStripCard(
                                    icon = battleIcon(card),
                                    title = card.shortLabel,
                                    subtitle = sub,
                                    accent = Color(card.colorHex),
                                    selected = isSel,
                                    enabled = ready || isSel,
                                    testTag = "battle_card_${card.name.lowercase()}",
                                    onClick = { onSelectBattle(card) }
                                )
                            }
                        }

                        else -> {
                            DeckStripCard(
                                icon = Icons.Default.Polyline,
                                title = "ZONA SEG.",
                                subtitle = "${hud.safeZonesActive}/${hud.maxSafeZones}",
                                accent = RadarEmerald,
                                selected = activeAction == TacticalAction.DRAW_SAFE_ZONE,
                                enabled = hud.phase == BattlePhase.PLANNING || hud.phase == BattlePhase.INTERMISSION,
                                testTag = "zone_tool_poly",
                                onClick = { onSelectPerimeterTool(TacticalAction.DRAW_SAFE_ZONE) }
                            )
                            DeckStripCard(
                                icon = Icons.Default.Fence,
                                title = "MURO",
                                subtitle = "$45",
                                accent = Color(0xFFC5D5E0),
                                selected = activeAction == TacticalAction.PLACE_WALL,
                                enabled = hud.budget >= 45 || activeAction == TacticalAction.PLACE_WALL,
                                testTag = "zone_tool_wall",
                                onClick = { onSelectPerimeterTool(TacticalAction.PLACE_WALL) }
                            )
                            DeckStripCard(
                                icon = Icons.Default.MeetingRoom,
                                title = "PUERTA",
                                subtitle = "$55",
                                accent = RadarEmerald,
                                selected = activeAction == TacticalAction.PLACE_GATE,
                                enabled = hud.budget >= 55 || activeAction == TacticalAction.PLACE_GATE,
                                testTag = "zone_tool_gate",
                                onClick = { onSelectPerimeterTool(TacticalAction.PLACE_GATE) }
                            )
                            DeckStripCard(
                                icon = Icons.Default.AltRoute,
                                title = "CORR [Q]",
                                subtitle = "${hud.corridorsCount} rutas",
                                accent = AlliedCyan,
                                selected = activeAction == TacticalAction.DRAW_CORRIDOR,
                                enabled = true,
                                testTag = "zone_tool_corridor",
                                onClick = { onSelectPerimeterTool(TacticalAction.DRAW_CORRIDOR) }
                            )
                            DeckStripCard(
                                icon = Icons.Default.PauseCircle,
                                title = "ESPERA[E]",
                                subtitle = "${hud.waitPointsCount} pts",
                                accent = OrdnanceAmber,
                                selected = activeAction == TacticalAction.PLACE_WAIT_POINT,
                                enabled = true,
                                testTag = "zone_tool_wait",
                                onClick = { onSelectPerimeterTool(TacticalAction.PLACE_WAIT_POINT) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else CommandSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) accent else TacticalOutline),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DeckStripCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.42f
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else CommandSurfaceElevated,
        border = BorderStroke(if (selected) 1.8.dp else 1.dp, if (selected) accent else TacticalOutline),
        modifier = Modifier
            .width(74.dp)
            .height(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(accent.copy(alpha = alpha)))
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent.copy(alpha = alpha), modifier = Modifier.size(18.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.copy(alpha = alpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun equipmentIcon(card: EquipmentCard): ImageVector = when (card) {
    EquipmentCard.GARRISON -> Icons.Default.MilitaryTech
    EquipmentCard.SNIPER -> Icons.Default.GpsFixed
    EquipmentCard.TURRET -> Icons.Default.TrackChanges
    EquipmentCard.MORTAR, EquipmentCard.FIRE_MORTAR -> Icons.Default.RocketLaunch
    EquipmentCard.FLAMETHROWER -> Icons.Default.LocalFireDepartment
    EquipmentCard.MLRS -> Icons.Default.RocketLaunch
    EquipmentCard.RAILGUN -> Icons.Default.GpsFixed
    EquipmentCard.RADIO_TOWER -> Icons.Default.Radio
    EquipmentCard.SUPPLY_DEPOT -> Icons.Default.Inventory2
    EquipmentCard.MINEFIELD -> Icons.Default.Warning
    EquipmentCard.CHEM_MINE -> Icons.Default.Science
    EquipmentCard.BARRIER -> Icons.Default.Shield
    EquipmentCard.HOWITZER -> Icons.Default.LocalFireDepartment
    EquipmentCard.TANK -> Icons.Default.Security
    EquipmentCard.BATTLESHIP -> Icons.Default.DirectionsBoat
}

private fun battleIcon(card: BattleCard): ImageVector = when (card) {
    BattleCard.PARATROOPERS -> Icons.Default.Paragliding
    BattleCard.AIRSTRIKE_B52, BattleCard.AC130_GUNSHIP -> Icons.Default.AirplanemodeActive
    BattleCard.HELI_HUNTER -> Icons.Default.FlightTakeoff
    BattleCard.GAS_BOMB -> Icons.Default.Science
    BattleCard.NAPALM_STRIKE, BattleCard.THERMOBARIC_NUKE -> Icons.Default.LocalFireDepartment
    BattleCard.CALL_TO_ARMS, BattleCard.SEARCH_DESTROY -> Icons.Default.LocalPolice
    BattleCard.APC_ARMORED -> Icons.Default.Security
    BattleCard.CONTROLLED_DEMO -> Icons.Default.Warning
    BattleCard.RALLY -> Icons.Default.MilitaryTech
    BattleCard.SAFETY_BUS -> Icons.Default.DirectionsBus
    BattleCard.CRUISE_MISSILE -> Icons.Default.RocketLaunch
    BattleCard.THE_CURE -> Icons.Default.Healing
}
