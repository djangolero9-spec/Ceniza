package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.OsmSearchResult
import com.example.ui.OsmUiState
import com.example.ui.components.TacticalTopBar
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.CommandSurfaceElevated
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline
import java.util.Locale

@Composable
fun OsmSearchScreen(
    state: OsmUiState,
    onQueryChange: (String) -> Unit,
    onRadiusChange: (Int) -> Unit,
    onSearchSubmit: () -> Unit,
    onDownloadSector: (OsmSearchResult) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val quickSuggestions = listOf("Bogotá", "Madrid", "Ciudad de México", "Buenos Aires", "Barcelona")
    val radiusOptions = listOf(900 to "900 m", 1300 to "1.3 km (ideal)", 1800 to "1.8 km (ciudad)")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RadarVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TacticalTopBar(
            title = "Buscar Ciudad Real",
            subtitle = "OPENSTREETMAP · SE GUARDA OFFLINE",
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
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Ciudad, barrio o código postal...") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AlliedCyan) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AlliedCyan,
                        unfocusedBorderColor = TacticalOutline,
                        focusedContainerColor = CommandSurface,
                        unfocusedContainerColor = CommandSurface,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("osm_query_input")
                )
            }

            item {
                Text(
                    text = "RADIO DEL SECTOR",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    radiusOptions.forEach { (rad, label) ->
                        FilterChip(
                            selected = state.radiusMeters == rad,
                            onClick = { onRadiusChange(rad) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RadarEmerald.copy(alpha = 0.2f),
                                selectedLabelColor = RadarEmerald
                            ),
                            modifier = Modifier.testTag("radius_chip_$rad")
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = onSearchSubmit,
                    enabled = !state.isSearching && !state.isDownloading,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlliedCyan,
                        contentColor = RadarVoid
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("osm_search_button")
                ) {
                    if (state.isSearching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = RadarVoid,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("CONSULTANDO NOMINATIM...", style = MaterialTheme.typography.labelLarge)
                    } else {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("BUSCAR COORDENADAS", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (state.isDownloading) {
                item {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CommandSurfaceElevated,
                        border = BorderStroke(1.dp, RadarEmerald.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = RadarEmerald,
                                strokeWidth = 2.dp
                            )
                            Column {
                                Text(
                                    text = "Descargando ${state.downloadingName ?: "sector"}...",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = RadarEmerald
                                )
                                Text(
                                    text = "Obteniendo calles y edificios desde Overpass API y guardando caché local.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            state.errorMessage?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = OutbreakCrimson.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, OutbreakCrimson.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodyMedium,
                            color = OutbreakCrimson,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            state.infoMessage?.let { msg ->
                item {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CommandSurfaceElevated,
                        border = BorderStroke(1.dp, TacticalOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (state.results.isEmpty() && !state.hasSearched) {
                item {
                    Text(
                        text = "CIUDADES SUGERIDAS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        quickSuggestions.forEach { city ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = CommandSurface,
                                border = BorderStroke(1.dp, TacticalOutline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onQueryChange(city)
                                        onSearchSubmit()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = AlliedCyan, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(city, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }

            items(state.results) { item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CommandSurface,
                    border = BorderStroke(1.dp, TacticalOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !state.isDownloading) { onDownloadSector(item) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = RadarEmerald,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.shortName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(Locale.US, "%.4f, %.4f", item.lat, item.lon),
                                style = MaterialTheme.typography.labelSmall,
                                color = AlliedCyan
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Descargar sector offline",
                            tint = RadarEmerald
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Datos cartográficos © OpenStreetMap contributors (ODbL). La búsqueda se realiza solo al pulsar Buscar para respetar el uso comunitario de Nominatim.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}
