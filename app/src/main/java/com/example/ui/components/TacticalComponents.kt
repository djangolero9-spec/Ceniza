package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.QualityMode
import com.example.data.model.SectorData
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.CommandSurfaceElevated
import com.example.ui.theme.MapBuildingFill
import com.example.ui.theme.MapBuildingStroke
import com.example.ui.theme.MapGridLine
import com.example.ui.theme.MapRoadMajor
import com.example.ui.theme.MapRoadMinor
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline

@Composable
fun TacticalTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    Surface(
        color = CommandSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, TacticalOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun DifficultyBars(difficulty: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 1..5) {
            val active = i <= difficulty
            val color = when {
                !active -> TacticalOutline
                difficulty >= 4 -> OutbreakCrimson
                difficulty == 3 -> OrdnanceAmber
                else -> RadarEmerald
            }
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun SectorMiniMap(
    sector: SectorData,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF211F2D))
    ) {
        val sx = size.width / sector.worldSize
        val sy = size.height / sector.worldSize

        for (w in sector.waterBodies) {
            if (w.points.size < 2) continue
            val path = Path().apply {
                moveTo(w.points[0].x * sx, w.points[0].y * sy)
                for (i in 1 until w.points.size) {
                    lineTo(w.points[i].x * sx, w.points[i].y * sy)
                }
                if (w.isPolygon) close()
            }
            if (w.isPolygon) {
                drawPath(path, color = Color(0xFF1E4C78))
            } else {
                drawPath(path, color = Color(0xFF1E4C78), style = Stroke(width = (w.width * sx).coerceAtLeast(3f), cap = StrokeCap.Round))
            }
        }

        for (i in 1..4) {
            val x = size.width * (i / 5f)
            val y = size.height * (i / 5f)
            drawLine(MapGridLine, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            drawLine(MapGridLine, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }

        for (r in sector.roads) {
            if (r.points.size < 2) continue
            val path = Path().apply {
                moveTo(r.points[0].x * sx, r.points[0].y * sy)
                for (i in 1 until r.points.size) {
                    lineTo(r.points[i].x * sx, r.points[i].y * sy)
                }
            }
            drawPath(
                path = path,
                color = if (r.isMajor) Color(0xFF3C4359) else Color(0xFF2E3244),
                style = Stroke(width = (r.width * sx * 0.9f).coerceAtLeast(1.1f), cap = StrokeCap.Round)
            )
        }

        for (b in sector.buildings) {
            if (b.points.size < 3) continue
            val path = Path().apply {
                moveTo(b.points[0].x * sx, b.points[0].y * sy)
                for (i in 1 until b.points.size) {
                    lineTo(b.points[i].x * sx, b.points[i].y * sy)
                }
                close()
            }
            val fill = when (b.heightLevel) {
                3 -> Color(0xFFB0A285)
                2 -> Color(0xFF9E8F72)
                else -> Color(0xFF85785F)
            }
            drawPath(path, color = fill)
            drawPath(path, color = Color(0xFF574E3E), style = Stroke(width = 0.7f))
        }

        val sc = Offset(sector.suggestedSafeCenter.x * sx, sector.suggestedSafeCenter.y * sy)
        drawCircle(RadarEmerald.copy(alpha = 0.22f), radius = 12f, center = sc)
        drawCircle(RadarEmerald, radius = 3.5f, center = sc)
    }
}

@Composable
fun QualityBadge(
    mode: QualityMode,
    effectiveTier: EffectiveQualityTier,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (effectiveTier) {
        EffectiveQualityTier.LOW -> OrdnanceAmber
        EffectiveQualityTier.MEDIUM -> AlliedCyan
        EffectiveQualityTier.HIGH -> RadarEmerald
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = CommandSurfaceElevated.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f)),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("quality_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeColor)
            )
            Text(
                text = if (mode == QualityMode.AUTO) "AUTO · ${effectiveTier.label}" else mode.label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = badgeColor
            )
        }
    }
}

@Composable
fun StatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = CommandSurfaceElevated,
        border = BorderStroke(1.dp, TacticalOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
        }
    }
}
