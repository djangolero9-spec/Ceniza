package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.SectorData
import com.example.ui.components.TacticalTopBar
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline

@Composable
fun CachedSectorsScreen(
    sectors: List<SectorData>,
    onSelectSector: (SectorData) -> Unit,
    onDeleteSector: (String) -> Unit,
    onOpenOsmSearch: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_sector_empty_1798155790853)
    } else null

    val totalKb = sectors.sumOf { it.cacheSizeBytes } / 1024

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RadarVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TacticalTopBar(
            title = "Sectores en Caché",
            subtitle = "${sectors.size} GUARDADOS · $totalKb KB OFFLINE",
            onBack = onBack
        )

        if (sectors.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 480.dp)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CommandSurface,
                    border = BorderStroke(1.dp, TacticalOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AsyncImage(
                        model = R.drawable.img_sector_empty_1798155790853,
                        contentDescription = "Radar sin sectores guardados",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "Aún no hay ciudades guardadas",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Descarga cualquier barrio o ciudad desde OpenStreetMap para jugarlo sin conexión cuando quieras.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onOpenOsmSearch,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AlliedCyan, contentColor = RadarVoid),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("empty_open_osm_button")
                ) {
                    Icon(Icons.Default.Public, contentDescription = null)
                    Spacer(modifier = Modifier.padding(4.dp))
                    Text("BUSCAR CIUDAD (OSM)", style = MaterialTheme.typography.labelLarge)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(sectors, key = { it.id }) { sector ->
                    SectorCard(
                        sector = sector,
                        onClick = { onSelectSector(sector) },
                        trailing = {
                            IconButton(
                                onClick = { onDeleteSector(sector.id) },
                                modifier = Modifier.testTag("delete_sector_${sector.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Eliminar sector en caché",
                                    tint = OutbreakCrimson
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}
