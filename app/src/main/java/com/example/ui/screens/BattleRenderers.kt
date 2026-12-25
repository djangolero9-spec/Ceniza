package com.example.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import com.example.data.model.EquipmentCard
import com.example.data.model.MapRenderStyle
import com.example.data.model.Vec2
import com.example.data.model.ViewMode
import com.example.game.engine.AirMissionKind
import com.example.game.engine.EntityPool
import com.example.game.engine.SimulationEngine
import com.example.game.engine.VehicleKind
import com.example.game.engine.WorldMapSystem
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.MapSafeZoneFill
import com.example.ui.theme.MapTracerColor
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val AmphibiousPurple = Color(0xFFC04BFF)
private val ExplosiveFuchsia = Color(0xFFFF2EE6)
private val BruteCrimson = Color(0xFFB71C1C)
private val BruteGold = Color(0xFFFFD54F)

fun DrawScope.drawBridgesAndSafeZones(
    engine: SimulationEngine,
    scale: Float
) {
    // Puentes destructibles sobre ríos
    for (br in engine.world.bridges) {
        val c = Offset(br.x * scale, br.y * scale)
        val r = (br.radius * 0.52f * scale).coerceAtLeast(8f)
        if (br.destroyed) {
            drawCircle(Color(MapRenderStyle.WATER_FILL_HEX), radius = r * 1.15f, center = c)
            drawCircle(OutbreakCrimson.copy(alpha = 0.65f), radius = r * 0.8f, center = c, style = Stroke(width = 1.6f))
        } else {
            val hpR = (br.hp / br.maxHp).coerceIn(0f, 1f)
            val deckColor = if (hpR < 0.4f) Color(MapRenderStyle.BRIDGE_DAMAGED_HEX) else Color(MapRenderStyle.BRIDGE_DECK_HEX)
            drawRect(Color.Black.copy(alpha = 0.55f), Offset(c.x - r - 2f, c.y - r * 0.5f - 2f), Size(r * 2f + 4f, r + 4f))
            drawRect(deckColor, Offset(c.x - r, c.y - r * 0.5f), Size(r * 2f, r))
            drawRect(if (hpR < 0.4f) OutbreakCrimson else Color(0xFF9AA7C7), Offset(c.x - r, c.y - r * 0.5f), Size(r * 2f, r), style = Stroke(width = 1.5f))
            if (hpR < 0.99f) {
                drawRect(Color.Black, Offset(c.x - r, c.y - r * 0.7f - 4f), Size(r * 2f, 4f))
                drawRect(if (hpR < 0.35f) OutbreakCrimson else OrdnanceAmber, Offset(c.x - r, c.y - r * 0.7f - 3.5f), Size(r * 2f * hpR, 3f))
            }
        }
    }

    // Zonas Seguras
    for (z in engine.safeZones.zones) {
        if (z.vertices.size < 3) continue
        val path = Path().apply {
            moveTo(z.vertices[0].x * scale, z.vertices[0].y * scale)
            for (i in 1 until z.vertices.size) lineTo(z.vertices[i].x * scale, z.vertices[i].y * scale)
            close()
        }
        if (z.fallen) {
            drawPath(path, OutbreakCrimson.copy(alpha = 0.08f))
            drawPath(path, OutbreakCrimson.copy(alpha = 0.5f), style = Stroke(width = 2f))
        } else {
            val fill = if (z.integrity < 60f) OrdnanceAmber.copy(alpha = 0.14f) else MapSafeZoneFill
            drawPath(path, fill)
        }
    }

    // Corredores de evacuación [Q]
    val corrDash = Stroke(width = 2.6f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
    for (cor in engine.safeZones.corridors) {
        if (cor.points.size < 2) continue
        val path = Path().apply {
            moveTo(cor.points[0].x * scale, cor.points[0].y * scale)
            for (i in 1 until cor.points.size) lineTo(cor.points[i].x * scale, cor.points[i].y * scale)
        }
        drawPath(path, Color(0xFF40C4FF).copy(alpha = 0.75f), style = corrDash)
        val end = cor.points.last()
        drawCircle(Color(0xFF40C4FF), radius = 6f, center = Offset(end.x * scale, end.y * scale))
    }

    // Puntos de Espera [E]
    for (wp in engine.safeZones.waitPoints) {
        val c = Offset(wp.x * scale, wp.y * scale)
        val rr = (wp.radius * scale).coerceAtLeast(10f)
        drawCircle(Color(0xFFFFD54F).copy(alpha = 0.12f), radius = rr, center = c)
        drawCircle(Color(0xFFFFD54F), radius = rr, center = c, style = Stroke(width = 1.6f))
        drawCircle(Color(0xFFFFD54F), radius = 5f, center = c)
    }

    // Muros
    for (w in engine.safeZones.walls) {
        if (w.isDestroyed) continue
        val hpRatio = (w.hp / w.maxHp).coerceIn(0f, 1f)
        val wallColor = when {
            hpRatio > 0.6f -> Color(0xFFC5D5E0)
            hpRatio > 0.3f -> OrdnanceAmber
            else -> OutbreakCrimson
        }
        val strokeW = (6.8f * scale).coerceAtLeast(2.6f)
        val sPt = Offset(w.x1 * scale, w.y1 * scale)
        val ePt = Offset(w.x2 * scale, w.y2 * scale)
        drawLine(Color.Black.copy(alpha = 0.7f), start = sPt, end = ePt, strokeWidth = strokeW + 2.2f, cap = StrokeCap.Square)
        drawLine(wallColor, start = sPt, end = ePt, strokeWidth = strokeW, cap = StrokeCap.Square)
    }

    // Puertas pasivas
    for (g in engine.safeZones.gates) {
        if (g.hp <= 0f) continue
        val hpR = (g.hp / g.maxHp).coerceIn(0f, 1f)
        val color = if (hpR > 0.35f) RadarEmerald else OrdnanceAmber
        val c = Offset(g.x * scale, g.y * scale)
        val halfLen = (21f * scale).coerceIn(6f, 24f)
        val p1 = Offset(c.x - g.dirX * halfLen, c.y - g.dirY * halfLen)
        val p2 = Offset(c.x + g.dirX * halfLen, c.y + g.dirY * halfLen)
        drawLine(Color.Black.copy(alpha = 0.75f), start = p1, end = p2, strokeWidth = 5.2f, cap = StrokeCap.Round)
        drawLine(color, start = p1, end = p2, strokeWidth = 3.2f, cap = StrokeCap.Round)
    }
}

fun DrawScope.drawDraftPolygon(
    draftVertices: List<Vec2>,
    draftCorridor: List<Vec2>,
    engine: SimulationEngine,
    scale: Float,
    canAfford: Boolean
) {
    if (draftCorridor.size >= 2) {
        val cp = Path().apply {
            moveTo(draftCorridor[0].x * scale, draftCorridor[0].y * scale)
            for (i in 1 until draftCorridor.size) lineTo(draftCorridor[i].x * scale, draftCorridor[i].y * scale)
        }
        drawPath(cp, Color(0xFF40C4FF), style = Stroke(width = 3f, cap = StrokeCap.Round))
    }

    if (draftVertices.isEmpty()) return
    val lineColor = if (draftVertices.size >= 3 && !canAfford) OutbreakCrimson else RadarEmerald

    if (draftVertices.size >= 3) {
        for (b in engine.buildingRoles.buildings) {
            if (!b.isDestroyed && WorldMapSystem.pointInPoly(b.centerX, b.centerY, draftVertices)) {
                val bp = Path().apply {
                    moveTo(b.points[0].x * scale, b.points[0].y * scale)
                    for (i in 1 until b.points.size) lineTo(b.points[i].x * scale, b.points[i].y * scale)
                    close()
                }
                drawPath(bp, AlliedCyan.copy(alpha = 0.25f))
                drawPath(bp, AlliedCyan, style = Stroke(width = 1.6f))
            }
        }
        val polyPath = Path().apply {
            moveTo(draftVertices[0].x * scale, draftVertices[0].y * scale)
            for (i in 1 until draftVertices.size) lineTo(draftVertices[i].x * scale, draftVertices[i].y * scale)
            close()
        }
        drawPath(polyPath, lineColor.copy(alpha = 0.16f))
        drawPath(polyPath, lineColor, style = Stroke(width = 2.4f))
    } else if (draftVertices.size == 2) {
        drawLine(lineColor, Offset(draftVertices[0].x * scale, draftVertices[0].y * scale), Offset(draftVertices[1].x * scale, draftVertices[1].y * scale), strokeWidth = 2.4f)
    }

    draftVertices.forEachIndexed { idx, v ->
        val p = Offset(v.x * scale, v.y * scale)
        val isFirst = idx == 0
        drawCircle(if (isFirst) OrdnanceAmber else lineColor, radius = if (isFirst) 8.5f else 5.5f, center = p)
        drawCircle(CommandSurface, radius = if (isFirst) 4f else 2.2f, center = p)
    }
}

fun DrawScope.drawOccupiedBuildings(
    engine: SimulationEngine,
    scale: Float,
    radarAngle: Float,
    viewMode: ViewMode
) {
    val pulse = (radarAngle % 120f) / 120f
    val rubbleDash = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))
    val labelPaint = android.graphics.Paint().apply {
        color = android.graphics.Color.WHITE
        textSize = (18f * scale).coerceIn(18f, 30f)
        isFakeBoldText = true
        textAlign = android.graphics.Paint.Align.CENTER
        setShadowLayer(4f, 1f, 1f, android.graphics.Color.BLACK)
    }

    for (b in engine.buildingRoles.buildings) {
        val isSel = engine.selectedBuildingId == b.id
        if (b.isDestroyed) {
            val path = Path().apply {
                moveTo(b.points[0].x * scale, b.points[0].y * scale)
                for (i in 1 until b.points.size) lineTo(b.points[i].x * scale, b.points[i].y * scale)
                close()
            }
            drawPath(path, Color(0xFF14131A))
            drawPath(path, Color(0xFF55505C), style = rubbleDash)
            continue
        }

        val card = b.assignedCard
        val damaged = b.hp < b.maxHp * 0.94f
        if (card == null && !isSel && !damaged && viewMode == ViewMode.CLASSES) continue

        val path = Path().apply {
            moveTo(b.points[0].x * scale, b.points[0].y * scale)
            for (i in 1 until b.points.size) lineTo(b.points[i].x * scale, b.points[i].y * scale)
            close()
        }

        if (card != null && viewMode == ViewMode.CLASSES) {
            val col = Color(card.colorHex)
            // Todo el polígono pintado en el color de la carta asignada (Zombies Aren't Real)
            drawPath(path, col.copy(alpha = 0.72f))
            drawPath(path, if (isSel) Color.White else col, style = Stroke(width = if (isSel) 2.8f else 1.8f))
        } else if (isSel || damaged) {
            val col = if (damaged && b.hp < b.maxHp * 0.45f) OutbreakCrimson else Color.White
            drawPath(path, col.copy(alpha = 0.25f))
            drawPath(path, col, style = Stroke(width = 2.0f))
        }

        val c = Offset(b.centerX * scale, b.centerY * scale)
        if (card != null && (isSel || card == EquipmentCard.RADIO_TOWER || card == EquipmentCard.SUPPLY_DEPOT)) {
            val rangeR = b.effectiveRange(engine.buildingRoles.isInRadioRange(b.centerX, b.centerY)) * scale
            val ringCol = Color(card.colorHex)
            drawCircle(ringCol.copy(alpha = 0.06f), radius = rangeR, center = c)
            drawCircle(ringCol.copy(alpha = if (isSel) 0.70f else 0.35f), radius = rangeR, center = c, style = Stroke(width = 1.4f))
            if (card == EquipmentCard.RADIO_TOWER) {
                drawCircle(ringCol.copy(alpha = (1f - pulse) * 0.35f), radius = rangeR * pulse, center = c, style = Stroke(width = 1.4f))
            }
        }

        // Etiqueta compacta NV1/NV2 + tipo sobre edificio ocupado
        if (card != null && scale > 0.20f) {
            val badgeText = "${card.shortLabel} N${b.upgradeLevel}"
            drawContext.canvas.nativeCanvas.drawText(badgeText, c.x, c.y + 5f, labelPaint)
        } else if (viewMode == ViewMode.HEIGHT && scale > 0.24f && b.heightLevel >= 2) {
            drawContext.canvas.nativeCanvas.drawText("${b.heightLevel}P", c.x, c.y + 5f, labelPaint)
        }

        // Barra de munición (alerta roja si Torreta sin munición)
        if (card != null && b.maxAmmo > 0f && (b.ammo / b.maxAmmo < 0.45f || isSel)) {
            val ar = (b.ammo / b.maxAmmo).coerceIn(0f, 1f)
            val bw = (28f * scale).coerceAtLeast(16f)
            drawRect(Color.Black.copy(alpha = 0.85f), Offset(c.x - bw / 2f - 1f, c.y + 9f), Size(bw + 2f, 4.5f))
            drawRect(if (ar < 0.08f) OutbreakCrimson else Color(0xFFF5C451), Offset(c.x - bw / 2f, c.y + 9.8f), Size(bw * ar.coerceAtLeast(0.08f), 3f))
        }

        // Barra de puerta cuando zombis asedian el edificio
        if (b.doorBreached || b.doorHp < b.doorMaxHp * 0.99f) {
            val dr = (b.doorHp / b.doorMaxHp).coerceIn(0f, 1f)
            val bw = (28f * scale).coerceAtLeast(16f)
            drawRect(Color.Black.copy(alpha = 0.85f), Offset(c.x - bw / 2f - 1f, c.y - 16f), Size(bw + 2f, 4.5f))
            drawRect(if (b.doorBreached) OutbreakCrimson else OrdnanceAmber, Offset(c.x - bw / 2f, c.y - 15.2f), Size(bw * dr.coerceAtLeast(0.08f), 3f))
        }
    }
}

fun DrawScope.drawHazardsAndStreetUnits(
    engine: SimulationEngine,
    scale: Float
) {
    // Charcos de fuego / Napalm
    for (fp in engine.hazards.firePools) {
        val c = Offset(fp.x * scale, fp.y * scale)
        val r = fp.radius * scale
        drawCircle(Color(0xFFFF5722).copy(alpha = 0.28f), radius = r, center = c)
        drawCircle(Color(0xFFFFB020).copy(alpha = 0.45f), radius = r * 0.62f, center = c)
        drawCircle(Color(0xFFFF5722), radius = r, center = c, style = Stroke(width = 1.4f))
    }

    // Nubes tóxicas / Gas / Mina Química
    for (gc in engine.hazards.gasClouds) {
        val c = Offset(gc.x * scale, gc.y * scale)
        val r = gc.radius * scale
        drawCircle(Color(0xFF76FF03).copy(alpha = 0.22f), radius = r, center = c)
        drawCircle(Color(0xFF76FF03).copy(alpha = 0.6f), radius = r, center = c, style = Stroke(width = 1.5f))
    }

    // Minas en calles/puentes
    for (m in engine.hazards.mines) {
        val c = Offset(m.x * scale, m.y * scale)
        val col = Color(m.card.colorHex)
        val r = (5.5f * scale).coerceAtLeast(3.2f)
        drawCircle(col.copy(alpha = 0.25f), radius = r * 1.8f, center = c)
        drawCircle(col, radius = r, center = c)
    }

    // Barricadas y Obuses en calles
    for (u in engine.hazards.streetUnits) {
        val c = Offset(u.x * scale, u.y * scale)
        val col = Color(u.card.colorHex)
        val r = (11f * scale).coerceAtLeast(5f)
        val isSel = engine.selectedStreetUnitId == u.id
        if (isSel) {
            drawCircle(col.copy(alpha = 0.08f), radius = u.card.range * scale, center = c)
            drawCircle(col, radius = u.card.range * scale, center = c, style = Stroke(width = 1.4f))
        }
        if (u.card == EquipmentCard.BARRIER) {
            val bw = r * 2.4f; val bh = r * 0.8f
            drawRect(col.copy(alpha = 0.45f), Offset(c.x - bw / 2f, c.y - bh / 2f), Size(bw, bh))
            drawRect(col, Offset(c.x - bw / 2f, c.y - bh / 2f), Size(bw, bh), style = Stroke(width = 1.8f))
        } else { // HOWITZER
            drawCircle(CommandSurface, radius = r * 1.35f, center = c)
            drawCircle(col, radius = r * 1.35f, center = c, style = Stroke(width = 2.2f))
            drawLine(Color.White, c, Offset(c.x + cos(u.aimAngle) * r * 2.0f, c.y + sin(u.aimAngle) * r * 2.0f), strokeWidth = 3f, cap = StrokeCap.Round)
        }
        val hpR = (u.hp / u.maxHp).coerceIn(0f, 1f)
        if (hpR < 0.99f) {
            val bw = (r * 2.4f).coerceAtLeast(16f)
            drawRect(Color.Black, Offset(c.x - bw / 2f, c.y - r - 6f), Size(bw, 4f))
            drawRect(if (hpR > 0.4f) RadarEmerald else OutbreakCrimson, Offset(c.x - bw / 2f, c.y - r - 5.5f), Size(bw * hpR, 3f))
        }
    }

    // Llamadas aéreas pendientes ("Llega en Xs")
    val countdownPaint = android.graphics.Paint().apply {
        color = android.graphics.Color.YELLOW
        textSize = 24f
        isFakeBoldText = true
        textAlign = android.graphics.Paint.Align.CENTER
        setShadowLayer(4f, 1f, 1f, android.graphics.Color.BLACK)
    }
    for (call in engine.hazards.pendingCalls) {
        val c = Offset(call.x * scale, call.y * scale)
        val col = Color(call.card.colorHex)
        val r = (call.card.radius * scale).coerceAtLeast(24f)
        drawCircle(col.copy(alpha = 0.14f), radius = r, center = c)
        drawCircle(col, radius = r, center = c, style = Stroke(width = 2f))
        drawContext.canvas.nativeCanvas.drawText(
            "${call.card.shortLabel} ${String.format("%.1f", call.remainingSec)}s",
            c.x, c.y - 8f, countdownPaint
        )
    }
}

fun DrawScope.drawEntitiesCulled(
    engine: SimulationEngine,
    scale: Float,
    minWx: Float,
    minWy: Float,
    maxWx: Float,
    maxWy: Float
) {
    val pool = engine.pool
    val civR = (3.0f * scale).coerceAtLeast(1.7f)
    val zR = (3.3f * scale).coerceAtLeast(1.85f)

    for (i in 0 until pool.highWaterMark) {
        val st = pool.state[i]
        if (st == EntityPool.STATE_EMPTY) continue
        val wx = pool.x[i]; val wy = pool.y[i]
        if (wx < minWx || wx > maxWx || wy < minWy || wy > maxWy) continue
        val pos = Offset(wx * scale, wy * scale)

        when (st) {
            EntityPool.STATE_CIVILIAN -> {
                // Sobrevivientes visibles: BLANCOS en calles, VERDES dentro de Zonas Seguras
                val safe = engine.safeZones.isInsideAnySafeZone(wx, wy)
                drawCircle(if (safe) RadarEmerald else Color.White, radius = civR, center = pos)
            }
            EntityPool.STATE_ZOMBIE -> drawCircle(OutbreakCrimson, radius = zR, center = pos)
            EntityPool.STATE_ZOMBIE_RUNNER -> drawCircle(Color(0xFFFF8C32), radius = zR * 1.05f, center = pos)
            EntityPool.STATE_ZOMBIE_AMPHIBIOUS -> {
                if (engine.world.isWater(wx, wy)) {
                    drawCircle(AmphibiousPurple.copy(alpha = 0.30f), radius = zR * 1.9f, center = pos, style = Stroke(width = 1f))
                }
                drawCircle(AmphibiousPurple, radius = zR * 1.1f, center = pos)
            }
            EntityPool.STATE_ZOMBIE_EXPLOSIVE -> {
                drawCircle(ExplosiveFuchsia.copy(alpha = 0.35f), radius = zR * 1.8f, center = pos)
                drawCircle(ExplosiveFuchsia, radius = zR * 1.25f, center = pos)
            }
            EntityPool.STATE_ZOMBIE_BRUTE -> {
                drawCircle(BruteCrimson, radius = zR * 1.6f, center = pos)
                drawCircle(BruteGold, radius = zR * 1.6f, center = pos, style = Stroke(width = 1.3f))
            }
            EntityPool.STATE_SOLDIER, EntityPool.STATE_POLICE -> {
                drawCircle(Color(0xFF40C4FF), radius = civR * 1.25f, center = pos)
            }
            EntityPool.STATE_PARATROOPER -> {
                val alt = pool.parachuteAlt[i]
                if (alt > 0f) {
                    val chuteR = (10f + alt * 0.1f) * scale
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = chuteR.coerceAtLeast(3.5f), center = Offset(pos.x, pos.y - alt * 0.3f * scale))
                }
                drawCircle(RadarEmerald, radius = civR * 1.3f, center = pos)
            }
        }
    }
}

fun DrawScope.drawVehiclesAndAir(
    engine: SimulationEngine,
    scale: Float,
    radarAngle: Float
) {
    for (v in engine.vehicles.vehicles) {
        val c = Offset(v.x * scale, v.y * scale)
        val isSel = engine.selectedVehicleId == v.id
        if (isSel) {
            val r = when (v.kind) {
                VehicleKind.BATTLESHIP -> EquipmentCard.BATTLESHIP.range * scale
                VehicleKind.TANK -> EquipmentCard.TANK.range * scale
                VehicleKind.APC -> 390f * scale
                VehicleKind.SAFETY_BUS -> 140f * scale
            }
            drawCircle(AlliedCyan.copy(alpha = 0.08f), radius = r, center = c)
            drawCircle(AlliedCyan.copy(alpha = 0.55f), radius = r, center = c, style = Stroke(width = 1.3f))
        }
        val deg = v.angle * (180f / PI.toFloat())
        rotate(degrees = deg, pivot = c) {
            when (v.kind) {
                VehicleKind.SAFETY_BUS -> {
                    val w = (24f * scale).coerceAtLeast(9f); val h = (10f * scale).coerceAtLeast(4.5f)
                    drawRect(Color(0xFFF5C451), Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h))
                    drawRect(Color.Black, Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h), style = Stroke(width = 1f))
                }
                VehicleKind.TANK -> {
                    val w = (20f * scale).coerceAtLeast(8f); val h = (12f * scale).coerceAtLeast(5f)
                    drawRect(RadarEmerald, Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h))
                    drawRect(Color(0xFF0E3D27), Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h), style = Stroke(width = 1.2f))
                    drawLine(Color.White, c, Offset(c.x + w * 0.75f, c.y), strokeWidth = 2.2f, cap = StrokeCap.Round)
                }
                VehicleKind.APC -> {
                    val w = (22f * scale).coerceAtLeast(8.5f); val h = (13f * scale).coerceAtLeast(5.2f)
                    drawRect(Color(0xFF69F0AE), Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h))
                    drawRect(AlliedCyan, Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h), style = Stroke(width = 1.3f))
                }
                VehicleKind.BATTLESHIP -> {
                    val w = (56f * scale).coerceAtLeast(18f); val h = (16f * scale).coerceAtLeast(6f)
                    drawRect(Color(0xFF4A7199), Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h))
                    drawRect(AlliedCyan, Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h), style = Stroke(width = 1.4f))
                    drawCircle(CommandSurface, radius = h * 0.34f, center = Offset(c.x + w * 0.16f, c.y))
                    drawCircle(CommandSurface, radius = h * 0.32f, center = Offset(c.x - w * 0.16f, c.y))
                }
            }
        }
        val vbw = (24f * scale).coerceAtLeast(15f)
        if (v.kind == VehicleKind.SAFETY_BUS && v.passengers > 0) {
            val pr = (v.passengers.toFloat() / v.maxPassengers).coerceIn(0f, 1f)
            drawRect(Color.Black, Offset(c.x - vbw / 2f, c.y + 9f), Size(vbw, 4f))
            drawRect(AlliedCyan, Offset(c.x - vbw / 2f, c.y + 9.5f), Size(vbw * pr, 3f))
        }
    }

    for (h in engine.vehicles.helicopters) {
        if (!h.active) continue
        val gp = Offset(h.x * scale, h.y * scale)
        if (engine.qualityProfile.drawHeliShadow) {
            drawCircle(Color.Black.copy(alpha = 0.4f), radius = 14f * scale, center = Offset(gp.x + 10f, gp.y + 12f))
        }
        drawCircle(AlliedCyan, radius = (10f * scale).coerceAtLeast(5f), center = gp)
        val bLen = (24f * scale).coerceAtLeast(9f)
        val ang = radarAngle * 0.55f
        drawLine(Color.White.copy(alpha = 0.85f), Offset(gp.x - cos(ang) * bLen, gp.y - sin(ang) * bLen), Offset(gp.x + cos(ang) * bLen, gp.y + sin(ang) * bLen), strokeWidth = 1.9f)
    }

    for (m in engine.vehicles.airMissions) {
        val pos = Offset(m.x * scale, m.y * scale)
        val tc = Offset(m.targetX * scale, m.targetY * scale)
        val col = when (m.kind) {
            AirMissionKind.B52_CARPET -> OutbreakCrimson
            AirMissionKind.AC130_PASS -> OrdnanceAmber
            AirMissionKind.NAPALM_PASS -> Color(0xFFFF6D1F)
            AirMissionKind.THERMOBARIC_STRIKE -> Color(0xFFFF1744)
            else -> AlliedCyan
        }
        drawCircle(col.copy(alpha = 0.14f), radius = 180f * scale, center = tc)
        drawLine(col, Offset(pos.x - 18f, pos.y), Offset(pos.x + 20f, pos.y), strokeWidth = 4.4f, cap = StrokeCap.Round)
        drawLine(col, Offset(pos.x - 3f, pos.y - 24f), Offset(pos.x - 3f, pos.y + 24f), strokeWidth = 4f, cap = StrokeCap.Round)
    }
}

fun DrawScope.drawEffectsLayer(engine: SimulationEngine, scale: Float) {
    for (b in engine.horde.threatBlips) {
        val c = Offset(b.x * scale, b.y * scale)
        val p = (b.age % 1.4f) / 1.4f
        drawCircle(OutbreakCrimson.copy(alpha = (1f - p) * 0.65f), radius = (40f + p * 160f) * scale, center = c, style = Stroke(width = 2f))
    }

    if (engine.qualityProfile.drawTracers) {
        for (t in engine.tracers) {
            drawLine(
                color = Color(t.colorHex),
                start = Offset(t.x1 * scale, t.y1 * scale),
                end = Offset(t.x2 * scale, t.y2 * scale),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round
            )
        }
    }

    for (rb in engine.hazards.railBeams) {
        val a = (rb.life / rb.maxLife).coerceIn(0f, 1f)
        drawLine(
            color = Color(rb.colorHex).copy(alpha = a),
            start = Offset(rb.x1 * scale, rb.y1 * scale),
            end = Offset(rb.x2 * scale, rb.y2 * scale),
            strokeWidth = 5.5f * a,
            cap = StrokeCap.Round
        )
    }

    for (pr in engine.hazards.projectiles) {
        val tc = Offset(pr.targetX * scale, pr.targetY * scale)
        val col = Color(pr.sourceColor)
        drawCircle(col.copy(alpha = 0.14f + pr.progress * 0.2f), radius = pr.blastRadius * scale, center = tc)
        drawCircle(col, radius = pr.blastRadius * scale, center = tc, style = Stroke(width = 1.4f))
        drawCircle(Color.White, radius = (4.5f * scale).coerceAtLeast(2.2f), center = Offset(pr.x * scale, pr.y * scale))
    }

    for (ex in engine.hazards.explosions) {
        val p = 1f - (ex.life / ex.maxLife).coerceIn(0f, 1f)
        val c = Offset(ex.x * scale, ex.y * scale)
        drawCircle(
            color = Color(ex.colorHex).copy(alpha = (1f - p) * 0.72f),
            radius = ex.radius * p * scale,
            center = c,
            style = Stroke(width = 2.6f * (1f - p).coerceAtLeast(0.25f))
        )
    }

    val pCap = min(engine.hazards.particles.size, engine.qualityProfile.maxParticles)
    for (i in 0 until pCap) {
        val pt = engine.hazards.particles[i]
        val a = (pt.life / pt.maxLife).coerceIn(0f, 1f)
        drawCircle(
            color = Color(pt.colorHex).copy(alpha = a),
            radius = (pt.size * scale * a).coerceAtLeast(1.5f),
            center = Offset(pt.x * scale, pt.y * scale)
        )
    }
}
