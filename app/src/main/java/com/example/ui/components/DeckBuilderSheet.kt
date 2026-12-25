package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BattleCard
import com.example.data.model.EquipmentCard
import com.example.data.model.LoadoutConfig
import com.example.data.model.PerkCard
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.CommandSurfaceElevated
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline

@Composable
fun DeckBuilderOverlay(
    initialLoadout: LoadoutConfig,
    onSave: (LoadoutConfig) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    var eqDeck by remember(initialLoadout) { mutableStateOf(initialLoadout.equipmentDeck) }
    var btDeck by remember(initialLoadout) { mutableStateOf(initialLoadout.battleDeck) }
    var perks by remember(initialLoadout) { mutableStateOf(initialLoadout.perks) }
    var activeSection by remember { mutableStateOf(0) } // 0 = Equipamiento, 1 = Batalla PH, 2 = Ventajas

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RadarVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = CommandSurface,
            border = BorderStroke(1.dp, TacticalOutline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "CONSTRUCTOR DE MAZO · CATÁLOGO COMPLETO",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "Equipamiento ${eqDeck.size}/${LoadoutConfig.MAX_EQUIPMENT} · Batalla ${btDeck.size}/${LoadoutConfig.MAX_BATTLE} · Ventajas ${perks.size}/${LoadoutConfig.MAX_PERKS}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RadarEmerald
                    )
                }
                IconButton(
                    onClick = {
                        eqDeck = EquipmentCard.DEFAULT_DECK
                        btDeck = BattleCard.DEFAULT_DECK
                        perks = PerkCard.DEFAULT_PERKS
                    },
                    modifier = Modifier.testTag("deck_reset_button")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "Restablecer mazo predeterminado", tint = OrdnanceAmber)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("deck_close_button")) {
                    Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        // Pestañas de sección (>= 48.dp touch target)
        Row(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf(
                Triple(0, "EQUIPAMIENTO (${eqDeck.size}/7)", AlliedCyan),
                Triple(1, "BATALLA PH (${btDeck.size}/7)", OutbreakCrimson),
                Triple(2, "VENTAJAS (${perks.size}/3)", RadarEmerald)
            )
            tabs.forEach { (idx, label, col) ->
                val selected = activeSection == idx
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (selected) col.copy(alpha = 0.22f) else CommandSurface,
                    border = BorderStroke(1.dp, if (selected) col else TacticalOutline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clickable { activeSection = idx }
                        .testTag("deck_tab_$idx")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) col else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (activeSection) {
                0 -> {
                    Text(
                        "Toca para equipar/quitar hasta 7 cartas de despliegue ($). Todas disponibles desde el inicio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    EquipmentCard.entries.forEach { card ->
                        val equipped = card in eqDeck
                        val col = Color(card.colorHex)
                        DeckCardRow(
                            title = card.title,
                            badge = if (card == EquipmentCard.GARRISON) "$15-$270" else "$${card.cost}",
                            tag = when {
                                card.waterOnly -> "SOLO RÍO"
                                card.isBuildingUnit -> "EDIFICIO"
                                else -> "CALLE"
                            },
                            summary = card.summary,
                            accent = col,
                            selected = equipped,
                            onClick = {
                                eqDeck = if (equipped) {
                                    if (eqDeck.size > 1) eqDeck - card else eqDeck
                                } else if (eqDeck.size < LoadoutConfig.MAX_EQUIPMENT) {
                                    eqDeck + card
                                } else {
                                    eqDeck.drop(1) + card
                                }
                            }
                        )
                    }
                }
                1 -> {
                    Text(
                        "Toca para equipar/quitar hasta 7 habilidades tácticas de Batalla (consumen PH). Empiezas con 2 PH + 2 PH por nivel.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    BattleCard.entries.forEach { card ->
                        val equipped = card in btDeck
                        val col = Color(card.colorHex)
                        DeckCardRow(
                            title = card.title,
                            badge = "${card.phCost} PH",
                            tag = "${card.maxUsesPerMatch} USOS",
                            summary = card.summary,
                            accent = col,
                            selected = equipped,
                            onClick = {
                                btDeck = if (equipped) {
                                    if (btDeck.size > 1) btDeck - card else btDeck
                                } else if (btDeck.size < LoadoutConfig.MAX_BATTLE) {
                                    btDeck + card
                                } else {
                                    btDeck.drop(1) + card
                                }
                            }
                        )
                    }
                }
                else -> {
                    Text(
                        "Elige hasta 3 Ventajas globales para toda la ciudad.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PerkCard.entries.forEach { perk ->
                        val equipped = perk in perks
                        DeckCardRow(
                            title = perk.title,
                            badge = perk.tag,
                            tag = "REGLA GLOBAL",
                            summary = perk.summary,
                            accent = RadarEmerald,
                            selected = equipped,
                            onClick = {
                                perks = if (equipped) {
                                    perks - perk
                                } else if (perks.size < LoadoutConfig.MAX_PERKS) {
                                    perks + perk
                                } else {
                                    perks.drop(1) + perk
                                }
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Surface(color = CommandSurface, border = BorderStroke(1.dp, TacticalOutline), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(50.dp).testTag("deck_cancel_button"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("CANCELAR")
                }
                Button(
                    onClick = { onSave(LoadoutConfig(eqDeck, btDeck, perks)) },
                    colors = ButtonDefaults.buttonColors(containerColor = RadarEmerald, contentColor = RadarVoid),
                    modifier = Modifier.weight(1.6f).height(50.dp).testTag("deck_save_button"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("GUARDAR MAZO", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

@Composable
private fun DeckCardRow(
    title: String,
    badge: String,
    tag: String,
    summary: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else CommandSurfaceElevated,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else TacticalOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp, 38.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(accent)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) accent else MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = accent.copy(alpha = 0.18f),
                        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = "En mazo", tint = accent, modifier = Modifier.size(20.dp))
            }
        }
    }
}
