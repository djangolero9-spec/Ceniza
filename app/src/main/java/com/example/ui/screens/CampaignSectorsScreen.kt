package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ColombiaCampaign
import com.example.data.model.SectorData
import com.example.ui.components.DifficultyBars
import com.example.ui.components.SectorMiniMap
import com.example.ui.components.TacticalTopBar
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline

/**
 * Mapa interactivo de la Campaña 1: LIBERAR COLOMBIA.
 * Ordenado por población oficial ascendente DANE:
 * Bucaramanga (Santander) → Cúcuta → Barranquilla → Cali → Medellín → Bogotá (Capital).
 */
@Composable
fun CampaignSectorsScreen(
    sectors: List<SectorData>,
    cachedIds: Set<String> = emptySet(),
    liberatedIds: Set<String> = emptySet(),
    loadingCityId: String? = null,
    onSelectSector: (SectorData) -> Unit,
    onGenerateProcedural: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(enabled = loadingCityId == null, onBack = onBack)

    val orderedNodes = ColombiaCampaign.nodes
    val loadingCityName = sectors.firstOrNull { it.id == loadingCityId }?.name

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RadarVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TacticalTopBar(
                title = "Liberar Colombia",
                subtitle = "${liberatedIds.count { id -> orderedNodes.any { it.id == id } }}/${orderedNodes.size} CIUDADES · ESCALA POBLACIÓN 1:10",
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    ColombiaRadarMapCard(
                        liberatedIds = liberatedIds,
                        onSelectCityId = { cityId ->
                            if (loadingCityId == null) {
                                sectors.firstOrNull { it.id == cityId }?.let(onSelectSector)
                            }
                        }
                    )
                }

                items(sectors, key = { it.id }) { sector ->
                    val liberated = liberatedIds.contains(sector.id)
                    val hasOsmCache = cachedIds.contains(sector.id)
                    ColombiaCityCard(
                        sector = sector,
                        liberated = liberated,
                        hasOsmCache = hasOsmCache,
                        enabled = loadingCityId == null,
                        onClick = { onSelectSector(sector) }
                    )
                }
            }
        }

        if (loadingCityId != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(RadarVoid.copy(alpha = 0.78f))
                    .clickable(enabled = false) {}
                    .testTag("osm_loading_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CommandSurface,
                    border = BorderStroke(1.dp, AlliedCyan),
                    modifier = Modifier.padding(24.dp).widthIn(max = 320.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = AlliedCyan,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Descargando mapa real OSM…",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (loadingCityName != null) {
                            Text(
                                text = "Calles, edificios y ríos de $loadingCityName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColombiaRadarMapCard(
    liberatedIds: Set<String>,
    onSelectCityId: (String) -> Unit
) {
    val nodes = ColombiaCampaign.nodes
    val silhouette = listOf(
        0.41f to 0.08f, 0.56f to 0.05f, 0.62f to 0.14f, 0.59f to 0.24f,
        0.74f to 0.30f, 0.85f to 0.44f, 0.80f to 0.62f, 0.72f to 0.72f,
        0.66f to 0.90f, 0.54f to 0.82f, 0.38f to 0.72f, 0.21f to 0.62f,
        0.24f to 0.44f, 0.22f to 0.28f, 0.32f to 0.16f
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CommandSurface,
        border = BorderStroke(1.dp, TacticalOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("OPERACIÓN ANDES · COLOMBIA", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = RadarEmerald)
                Text("10% POBLACIÓN = HORDA", style = MaterialTheme.typography.labelSmall, color = AlliedCyan)
            }
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1.12f)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    val poly = Path().apply {
                        moveTo(silhouette[0].first * w, silhouette[0].second * h)
                        for (i in 1 until silhouette.size) lineTo(silhouette[i].first * w, silhouette[i].second * h)
                        close()
                    }
                    drawPath(poly, Color(0xFF0B1F2C))
                    drawPath(poly, RadarEmerald.copy(alpha = 0.55f), style = Stroke(width = 2.4f))

                    // Ruta táctica por orden poblacional
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    for (i in 0 until nodes.lastIndex) {
                        val a = nodes[i]
                        val b = nodes[i + 1]
                        val done = liberatedIds.contains(a.id)
                        drawLine(
                            color = if (done) RadarEmerald else OrdnanceAmber.copy(alpha = 0.65f),
                            start = Offset(a.mapX * w, a.mapY * h),
                            end = Offset(b.mapX * w, b.mapY * h),
                            strokeWidth = 2.4f,
                            cap = StrokeCap.Round,
                            pathEffect = if (done) null else dash
                        )
                    }

                    // Nodos de ciudades
                    nodes.forEach { n ->
                        val c = Offset(n.mapX * w, n.mapY * h)
                        val lib = liberatedIds.contains(n.id)
                        val isCapital = n.id == "col_bogota"
                        val col = when {
                            lib -> RadarEmerald
                            isCapital -> OutbreakCrimson
                            else -> OrdnanceAmber
                        }
                        val rad = if (isCapital) 12.dp.toPx() else 8.dp.toPx()
                        drawCircle(col.copy(alpha = 0.2f), radius = rad * 1.8f, center = c)
                        drawCircle(CommandSurface, radius = rad, center = c)
                        drawCircle(col, radius = rad, center = c, style = Stroke(width = 2.4f))
                        drawCircle(col, radius = rad * 0.42f, center = c)
                    }
                }
                // Etiquetas clicables sobre el mapa
                Row(
                    modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Inicio: Bucaramanga", style = MaterialTheme.typography.labelSmall, color = OrdnanceAmber)
                    Text("Final: Bogotá (794k z.)", style = MaterialTheme.typography.labelSmall, color = OutbreakCrimson)
                }
            }
        }
    }
}

@Composable
private fun ColombiaCityCard(
    sector: SectorData,
    liberated: Boolean,
    hasOsmCache: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CommandSurface,
        border = BorderStroke(1.dp, if (liberated) RadarEmerald else TacticalOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("sector_card_${sector.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectorMiniMap(sector = sector, modifier = Modifier.size(68.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "${sector.orderIndex}. ${sector.name}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (liberated) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Liberada", tint = RadarEmerald, modifier = Modifier.size(16.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = (if (hasOsmCache) AlliedCyan else OrdnanceAmber).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, (if (hasOsmCache) AlliedCyan else OrdnanceAmber).copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = if (hasOsmCache) "OSM REAL" else "OFFLINE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (hasOsmCache) AlliedCyan else OrdnanceAmber,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(sector.regionLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DifficultyBars(difficulty = sector.difficulty)
                    Text("${ColombiaCampaign.formatPopulation(sector.simulatedHordeTotal.toLong())} zombis", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = OutbreakCrimson)
                    Text(if (sector.hasWater) "AGUA" else "TIERRA", style = MaterialTheme.typography.labelSmall, color = if (sector.hasWater) AlliedCyan else OrdnanceAmber)
                    Text("$${sector.startingBudget}", style = MaterialTheme.typography.labelSmall, color = RadarEmerald)
                }
            }
            Icon(
                imageVector = if (liberated) Icons.Default.RadioButtonChecked else Icons.Default.ChevronRight,
                contentDescription = "Desplegar",
                tint = if (liberated) RadarEmerald else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SectorCard(
    sector: SectorData,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CommandSurface,
        border = BorderStroke(1.dp, TacticalOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("sector_card_${sector.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectorMiniMap(sector = sector, modifier = Modifier.size(68.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(sector.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sector.regionLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DifficultyBars(difficulty = sector.difficulty)
                    Text("${ColombiaCampaign.formatPopulation(sector.simulatedHordeTotal.toLong())} z", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = OutbreakCrimson)
                    Text("$${sector.startingBudget}", style = MaterialTheme.typography.labelSmall, color = RadarEmerald)
                }
            }
            if (trailing != null) trailing() else Icon(Icons.Default.ChevronRight, contentDescription = "Abrir sector", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
