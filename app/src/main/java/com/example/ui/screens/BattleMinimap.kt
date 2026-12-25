package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.data.model.Vec2
import com.example.game.engine.SimulationEngine
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline

@Composable
fun BattleMinimap(
    engine: SimulationEngine,
    frameTick: Int,
    camCenterWorld: Vec2,
    camSpanWorld: Float,
    camSpanHeightWorld: Float = camSpanWorld,
    onJumpToWorld: (Vec2) -> Unit,
    modifier: Modifier = Modifier
) {
    val worldSize = engine.sector.worldSize

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = RadarVoid.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, TacticalOutline),
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .size(88.dp)
                .background(RadarVoid)
                .pointerInput(worldSize) {
                    detectTapGestures { tap ->
                        val wx = (tap.x / size.width) * worldSize
                        val wy = (tap.y / size.height) * worldSize
                        onJumpToWorld(Vec2(wx.coerceIn(0f, worldSize), wy.coerceIn(0f, worldSize)))
                    }
                }
        ) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick
            val s = size.width / worldSize

            // Agua
            for (w in engine.sector.waterBodies) {
                if (w.points.size < 2) continue
                val path = Path().apply {
                    moveTo(w.points[0].x * s, w.points[0].y * s)
                    for (i in 1 until w.points.size) lineTo(w.points[i].x * s, w.points[i].y * s)
                    if (w.isPolygon) close()
                }
                if (w.isPolygon) drawPath(path, Color(0xFF0E3A58))
                else drawPath(path, Color(0xFF0E3A58), style = Stroke(width = (w.width * s).coerceAtLeast(2.2f)))
            }

            // Zonas seguras poligonales (activas en esmeralda, caídas en carmesí)
            for (z in engine.safeZones.zones) {
                if (z.vertices.size < 3) continue
                val path = Path().apply {
                    moveTo(z.vertices[0].x * s, z.vertices[0].y * s)
                    for (i in 1 until z.vertices.size) lineTo(z.vertices[i].x * s, z.vertices[i].y * s)
                    close()
                }
                drawPath(path, if (z.fallen) OutbreakCrimson.copy(alpha = 0.25f) else RadarEmerald.copy(alpha = 0.45f))
            }

            // Edificios derribados (nuevos atajos)
            for (b in engine.buildingRoles.buildings) {
                if (b.isDestroyed) {
                    drawCircle(Color(0xFF4F463D), radius = 1.6f, center = Offset(b.centerX * s, b.centerY * s))
                }
            }

            // Sectores estratégicos reales
            for (o in engine.districts.objectives) {
                val col = when {
                    o.liberated -> RadarEmerald
                    o.unlocked -> OrdnanceAmber
                    else -> Color(0xFF455A64)
                }
                drawCircle(col, radius = if (o.unlocked || o.liberated) 3.8f else 2.6f, center = Offset(o.x * s, o.y * s))
            }

            // Vehículos
            for (v in engine.vehicles.vehicles) {
                drawCircle(AlliedCyan, radius = 2.2f, center = Offset(v.x * s, v.y * s))
            }

            // Blips de amenaza
            for (b in engine.horde.threatBlips) {
                drawCircle(OutbreakCrimson, radius = 3.8f, center = Offset(b.x * s, b.y * s))
            }

            // Cámara actual
            val halfW = (camSpanWorld * 0.5f) * s
            val halfH = (camSpanHeightWorld * 0.5f) * s
            val cx = camCenterWorld.x * s
            val cy = camCenterWorld.y * s
            drawRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(cx - halfW, cy - halfH),
                size = Size(halfW * 2f, halfH * 2f),
                style = Stroke(width = 1.2f)
            )
        }
    }
}
