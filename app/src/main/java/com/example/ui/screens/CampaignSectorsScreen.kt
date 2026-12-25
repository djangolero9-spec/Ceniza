package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.minimumInteractiveComponentSize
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
                        cachedIds = cachedIds,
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
    cachedIds: Set<String>,
    onSelectCityId: (String) -> Unit
) {
    val nodes = ColombiaCampaign.nodes
    // Silueta geográfica detallada de Colombia (La Guajira, Urabá, Pacífico, Trapecio Amazónico, Orinoquía y Catatumbo)
    val silhouette = listOf(
        0.47f to 0.06f, 0.56f to 0.04f, 0.59f to 0.08f, 0.54f to 0.12f,
        0.52f to 0.18f, 0.59f to 0.22f, 0.58f to 0.29f, 0.65f to 0.30f,
        0.79f to 0.30f, 0.85f to 0.36f, 0.82f to 0.45f, 0.84f to 0.55f,
        0.76f to 0.61f, 0.78f to 0.69f, 0.70f to 0.73f, 0.68f to 0.84f,
        0.66f to 0.94f, 0.60f to 0.91f, 0.56f to 0.83f, 0.46f to 0.78f,
        0.34f to 0.71f, 0.24f to 0.68f, 0.20f to 0.63f, 0.25f to 0.55f,
        0.24f to 0.43f, 0.22f to 0.32f, 0.25f to 0.23f, 0.30f to 0.24f,
        0.33f to 0.19f, 0.39f to 0.15f, 0.44f to 0.10f
    )
    val cordilleraOcc = listOf(0.28f to 0.64f, 0.28f to 0.52f, 0.30f to 0.38f, 0.33f to 0.27f)
    val cordilleraCen = listOf(0.34f to 0.67f, 0.35f to 0.52f, 0.36f to 0.38f, 0.39f to 0.26f)
    val cordilleraOri = listOf(0.39f to 0.68f, 0.45f to 0.51f, 0.49f to 0.36f, 0.54f to 0.23f)
    val rioMagdalena = listOf(0.38f to 0.66f, 0.41f to 0.50f, 0.42f to 0.34f, 0.42f to 0.21f, 0.41f to 0.13f)
    val rioCauca = listOf(0.31f to 0.63f, 0.32f to 0.52f, 0.35f to 0.38f, 0.39f to 0.22f)
    val rioMeta = listOf(0.49f to 0.49f, 0.62f to 0.42f, 0.77f to 0.35f)
    val rioAmazonas = listOf(0.55f to 0.80f, 0.62f to 0.89f, 0.66f to 0.94f)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CommandSurface,
        border = BorderStroke(1.dp, TacticalOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("OPERACIÓN ANDES · COLOMBIA", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = RadarEmerald)
                Text("TOCA UNA CIUDAD", style = MaterialTheme.typography.labelSmall, color = AlliedCyan)
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.06f)
                    .background(Color(0xFF06111A), RoundedCornerShape(8.dp))
            ) {
                val boxW = maxWidth
                val boxH = maxHeight

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    // Cuadrícula geográfica sutil (lat/lon)
                    for (g in 1..4) {
                        val gx = w * (g / 5f)
                        val gy = h * (g / 5f)
                        drawLine(AlliedCyan.copy(alpha = 0.08f), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                        drawLine(AlliedCyan.copy(alpha = 0.08f), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                    }

                    // Océanos Caribe y Pacífico (sombreado costero)
                    drawCircle(AlliedCyan.copy(alpha = 0.06f), radius = w * 0.36f, center = Offset(w * 0.25f, h * 0.12f))
                    drawCircle(AlliedCyan.copy(alpha = 0.05f), radius = w * 0.30f, center = Offset(w * 0.12f, h * 0.48f))

                    // Territorio continental de Colombia
                    val poly = Path().apply {
                        moveTo(silhouette[0].first * w, silhouette[0].second * h)
                        for (i in 1 until silhouette.size) lineTo(silhouette[i].first * w, silhouette[i].second * h)
                        close()
                    }
                    drawPath(poly, Color(0xFF0C2330))
                    // Sombra interior de relieve amazónico/llanos vs andino
                    drawCircle(RadarEmerald.copy(alpha = 0.07f), radius = w * 0.24f, center = Offset(w * 0.63f, h * 0.56f))
                    drawPath(poly, RadarEmerald.copy(alpha = 0.68f), style = Stroke(width = 2.4f))

                    // Archipiélago San Andrés y Providencia
                    drawCircle(Color(0xFF0C2330), radius = 4.5.dp.toPx(), center = Offset(w * 0.12f, h * 0.11f))
                    drawCircle(RadarEmerald.copy(alpha = 0.65f), radius = 4.5.dp.toPx(), center = Offset(w * 0.12f, h * 0.11f), style = Stroke(width = 1.4f))
                    drawCircle(RadarEmerald.copy(alpha = 0.65f), radius = 3.dp.toPx(), center = Offset(w * 0.16f, h * 0.08f), style = Stroke(width = 1.2f))

                    // Tres Cordilleras de los Andes
                    fun drawGeoChain(pts: List<Pair<Float, Float>>, col: Color, sw: Float) {
                        val p = Path().apply {
                            moveTo(pts[0].first * w, pts[0].second * h)
                            for (k in 1 until pts.size) lineTo(pts[k].first * w, pts[k].second * h)
                        }
                        drawPath(p, col, style = Stroke(width = sw, cap = StrokeCap.Round))
                    }
                    drawGeoChain(cordilleraOcc, Color(0xFF3E5E52).copy(alpha = 0.55f), 5.dp.toPx())
                    drawGeoChain(cordilleraCen, Color(0xFF4B7162).copy(alpha = 0.65f), 6.dp.toPx())
                    drawGeoChain(cordilleraOri, Color(0xFF4B7162).copy(alpha = 0.65f), 6.dp.toPx())

                    // Ríos principales: Magdalena, Cauca, Meta y Amazonas
                    drawGeoChain(rioMagdalena, AlliedCyan.copy(alpha = 0.48f), 2.0.dp.toPx())
                    drawGeoChain(rioCauca, AlliedCyan.copy(alpha = 0.38f), 1.5.dp.toPx())
                    drawGeoChain(rioMeta, AlliedCyan.copy(alpha = 0.30f), 1.4.dp.toPx())
                    drawGeoChain(rioAmazonas, AlliedCyan.copy(alpha = 0.42f), 2.2.dp.toPx())

                    // Ruta táctica de liberación por orden poblacional
                    val dash = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))
                    for (i in 0 until nodes.lastIndex) {
                        val a = nodes[i]
                        val b = nodes[i + 1]
                        val done = liberatedIds.contains(a.id)
                        drawLine(
                            color = if (done) RadarEmerald else OrdnanceAmber.copy(alpha = 0.72f),
                            start = Offset(a.mapX * w, a.mapY * h),
                            end = Offset(b.mapX * w, b.mapY * h),
                            strokeWidth = 2.2f,
                            cap = StrokeCap.Round,
                            pathEffect = if (done) null else dash
                        )
                    }

                    // Nodos de ciudades reales
                    nodes.forEach { n ->
                        val c = Offset(n.mapX * w, n.mapY * h)
                        val lib = liberatedIds.contains(n.id)
                        val isCapital = n.id == "col_bogota"
                        val col = when {
                            lib -> RadarEmerald
                            isCapital -> OutbreakCrimson
                            else -> OrdnanceAmber
                        }
                        val rad = if (isCapital) 9.5.dp.toPx() else 6.8.dp.toPx()
                        drawCircle(col.copy(alpha = 0.24f), radius = rad * 1.9f, center = c)
                        drawCircle(CommandSurface, radius = rad, center = c)
                        drawCircle(col, radius = rad, center = c, style = Stroke(width = 2.2f))
                        drawCircle(col, radius = rad * 0.44f, center = c)
                    }
                }

                // Etiquetas clicables sobre cada ciudad (área táctil mínima de 48.dp)
                nodes.forEach { n ->
                    val lib = liberatedIds.contains(n.id)
                    val hasOsm = cachedIds.contains(n.id)
                    val isCapital = n.id == "col_bogota"
                    val accent = when {
                        lib -> RadarEmerald
                        isCapital -> OutbreakCrimson
                        else -> OrdnanceAmber
                    }
                    val labelXOffset = when (n.id) {
                        "col_cucuta", "col_bucaramanga", "col_bogota" -> 12.dp
                        "col_cali", "col_medellin" -> (-78).dp
                        else -> 12.dp
                    }
                    val labelYOffset = when (n.id) {
                        "col_bucaramanga" -> (-8).dp
                        "col_bogota" -> 4.dp
                        else -> (-18).dp
                    }
                    Box(
                        modifier = Modifier
                            .offset(
                                x = (boxW * n.mapX) - 24.dp,
                                y = (boxH * n.mapY) - 24.dp
                            )
                            .size(48.dp)
                            .clickable { onSelectCityId(n.id) }
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = CommandSurface.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
                        modifier = Modifier
                            .offset(
                                x = (boxW * n.mapX + labelXOffset).coerceIn(4.dp, boxW - 102.dp),
                                y = (boxH * n.mapY + labelYOffset).coerceIn(4.dp, boxH - 28.dp)
                            )
                            .minimumInteractiveComponentSize()
                            .clickable { onSelectCityId(n.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "${n.orderIndex}.${n.cityName.substringBefore(",")}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent
                            )
                            if (hasOsm) {
                                Text("OSM", style = MaterialTheme.typography.labelSmall, color = AlliedCyan)
                            }
                        }
                    }
                }

                // Etiquetas oceánicas sutiles
                Text(
                    "MAR CARIBE",
                    style = MaterialTheme.typography.labelSmall,
                    color = AlliedCyan.copy(alpha = 0.55f),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                )
                Text(
                    "AMAZONAS",
                    style = MaterialTheme.typography.labelSmall,
                    color = RadarEmerald.copy(alpha = 0.55f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                )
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
