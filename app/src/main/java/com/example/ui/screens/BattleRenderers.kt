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
import com.example.data.model.BuildingRole
import com.example.data.model.StructureType
import com.example.data.model.Vec2
import com.example.game.engine.AirMissionKind
import com.example.game.engine.EntityPool
import com.example.game.engine.SimulationEngine
import com.example.game.engine.VehicleKind
import com.example.game.engine.WorldMapSystem
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.MapCivilianColor
import com.example.ui.theme.MapSafeZoneFill
import com.example.ui.theme.MapSoldierColor
import com.example.ui.theme.MapTracerColor
import com.example.ui.theme.MapZombieColor
import com.example.ui.theme.MapZombieRunnerColor
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val AmphibiousPurple = Color(0xFFC04BFF)
private val ShelterMint = Color(0xFF4CF2B5)

fun DrawScope.drawSafeZonesAndPerimeter(
    engine: SimulationEngine,
    scale: Float
) {
    for (z in engine.safeZones.zones) {
        if (z.vertices.size < 3) continue
        val path = Path().apply {
            moveTo(z.vertices[0].x * scale, z.vertices[0].y * scale)
            for (i in 1 until z.vertices.size) lineTo(z.vertices[i].x * scale, z.vertices[i].y * scale)
            close()
        }
        if (z.fallen) {
            drawPath(path, OutbreakCrimson.copy(alpha = 0.08f))
            drawPath(path, OutbreakCrimson.copy(alpha = 0.45f), style = Stroke(width = 2f))
        } else {
            val fill = if (z.integrity < 60f) OrdnanceAmber.copy(alpha = 0.14f) else MapSafeZoneFill
            drawPath(path, fill)
        }
    }

    for (w in engine.safeZones.walls) {
        if (w.isDestroyed) continue
        val hpRatio = (w.hp / w.maxHp).coerceIn(0f, 1f)
        val wallColor = when {
            hpRatio > 0.6f -> Color(0xFF90AAB8)
            hpRatio > 0.3f -> OrdnanceAmber
            else -> OutbreakCrimson
        }
        drawLine(
            color = wallColor,
            start = Offset(w.x1 * scale, w.y1 * scale),
            end = Offset(w.x2 * scale, w.y2 * scale),
            strokeWidth = (6.5f * scale).coerceAtLeast(2.4f),
            cap = StrokeCap.Square
        )
    }

    // Puertas pasivas de un solo sentido (verde brillante = paso libre a civiles, bloquea zombis)
    for (g in engine.safeZones.gates) {
        if (g.hp <= 0f) continue
        val hpR = (g.hp / g.maxHp).coerceIn(0f, 1f)
        val color = if (hpR > 0.35f) RadarEmerald else OrdnanceAmber
        val c = Offset(g.x * scale, g.y * scale)
        val halfLen = (19f * scale).coerceAtLeast(6f)
        drawLine(
            color = color,
            start = Offset(c.x - g.dirX * halfLen, c.y - g.dirY * halfLen),
            end = Offset(c.x + g.dirX * halfLen, c.y + g.dirY * halfLen),
            strokeWidth = 3.0f,
            cap = StrokeCap.Round
        )
        drawCircle(CommandSurface, radius = (4.2f * scale).coerceAtLeast(2.4f), center = c)
        drawCircle(color, radius = (4.2f * scale).coerceAtLeast(2.4f), center = c, style = Stroke(width = 1.5f))
    }
}

fun DrawScope.drawDraftPolygon(
    draftVertices: List<Vec2>,
    engine: SimulationEngine,
    scale: Float,
    canAfford: Boolean
) {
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
                drawPath(bp, AlliedCyan.copy(alpha = 0.28f))
                drawPath(bp, AlliedCyan.copy(alpha = 0.85f), style = Stroke(width = 1.5f))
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
        drawLine(
            lineColor,
            Offset(draftVertices[0].x * scale, draftVertices[0].y * scale),
            Offset(draftVertices[1].x * scale, draftVertices[1].y * scale),
            strokeWidth = 2.4f
        )
    }

    draftVertices.forEachIndexed { idx, v ->
        val p = Offset(v.x * scale, v.y * scale)
        val isFirst = idx == 0
        drawCircle(if (isFirst) OrdnanceAmber else lineColor, radius = if (isFirst) 8.5f else 5.5f, center = p)
        drawCircle(CommandSurface, radius = if (isFirst) 4f else 2.2f, center = p)
    }
}

fun DrawScope.drawFunctionalBuildingsAndObjectives(
    engine: SimulationEngine,
    scale: Float,
    radarAngle: Float
) {
    val pulse = (radarAngle % 120f) / 120f
    val rubbleDash = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))

    for (b in engine.buildingRoles.buildings) {
        val isSel = engine.selectedBuildingId == b.id

        // Edificio derrumbado -> escombros visibles que abren paso libre
        if (b.isDestroyed) {
            val path = Path().apply {
                moveTo(b.points[0].x * scale, b.points[0].y * scale)
                for (i in 1 until b.points.size) lineTo(b.points[i].x * scale, b.points[i].y * scale)
                close()
            }
            drawPath(path, Color(0xFF0A0D10))
            drawPath(path, Color(0xFF454E56), style = rubbleDash)
            drawCircle(Color(0xFF3A3530), radius = (6f * scale).coerceAtLeast(2.2f), center = Offset(b.centerX * scale, b.centerY * scale))
            continue
        }

        val damaged = b.hp < b.maxHp * 0.92f
        if (!b.isCaptured && !isSel && b.role == BuildingRole.NONE && !damaged) continue

        val path = Path().apply {
            moveTo(b.points[0].x * scale, b.points[0].y * scale)
            for (i in 1 until b.points.size) lineTo(b.points[i].x * scale, b.points[i].y * scale)
            close()
        }
        val col = when {
            damaged && b.hp < b.maxHp * 0.4f -> OutbreakCrimson
            b.doorBreached -> OutbreakCrimson
            b.role == BuildingRole.RADIO_TOWER -> AlliedCyan
            b.role == BuildingRole.SUPPLY_DEPOT -> Color(0xFFF5C451)
            b.role == BuildingRole.SHELTER -> ShelterMint
            isSel -> Color.White
            else -> RadarEmerald.copy(alpha = 0.55f)
        }
        drawPath(path, col.copy(alpha = if (b.role == BuildingRole.NONE && !damaged && !b.doorBreached) 0.12f else 0.30f))
        drawPath(path, col, style = Stroke(width = if (isSel) 2.6f else 1.7f))

        val c = Offset(b.centerX * scale, b.centerY * scale)
        when (b.role) {
            BuildingRole.RADIO_TOWER -> {
                val maxR = b.role.range * scale
                drawCircle(AlliedCyan.copy(alpha = 0.05f), radius = maxR, center = c)
                drawCircle(AlliedCyan.copy(alpha = 0.40f), radius = maxR, center = c, style = Stroke(width = 1.4f))
                drawCircle(AlliedCyan.copy(alpha = (1f - pulse) * 0.34f), radius = maxR * pulse, center = c, style = Stroke(width = 1.5f))
            }
            BuildingRole.SUPPLY_DEPOT -> {
                val maxR = b.role.range * scale
                val ammoDash = Stroke(width = 1.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                drawCircle(Color(0xFFF5C451).copy(alpha = 0.06f), radius = maxR, center = c)
                drawCircle(Color(0xFFF5C451).copy(alpha = 0.58f), radius = maxR, center = c, style = ammoDash)
            }
            BuildingRole.SHELTER -> {
                val maxR = b.role.range * scale
                drawCircle(ShelterMint.copy(alpha = 0.07f), radius = maxR, center = c)
                drawCircle(ShelterMint.copy(alpha = 0.50f), radius = maxR, center = c, style = Stroke(width = 1.4f))
                val fillR = (b.shelteredCivilians.toFloat() / b.shelterCapacity).coerceIn(0f, 1f)
                val bw = (28f * scale).coerceAtLeast(12f)
                drawRect(Color.Black.copy(alpha = 0.72f), Offset(c.x - bw / 2f, c.y - 4f), Size(bw, 4.5f))
                drawRect(ShelterMint, Offset(c.x - bw / 2f, c.y - 4f), Size(bw * fillR, 4.5f))
            }
            else -> Unit
        }
        // Barra de puerta cuando zombis intentan entrar a atacar defensores en azotea
        if (b.breachPulseTimer > 0f || b.doorBreached || b.doorHp < b.doorMaxHp * 0.99f) {
            val dr = (b.doorHp / b.doorMaxHp).coerceIn(0f, 1f)
            val bw = (24f * scale).coerceAtLeast(10f)
            drawRect(Color.Black.copy(alpha = 0.8f), Offset(c.x - bw / 2f, c.y - 10f), Size(bw, 3.5f))
            drawRect(if (b.doorBreached) OutbreakCrimson else OrdnanceAmber, Offset(c.x - bw / 2f, c.y - 10f), Size(bw * dr.coerceAtLeast(0.08f), 3.5f))
        }
        if (damaged) {
            val hpR = (b.hp / b.maxHp).coerceIn(0f, 1f)
            val bw = (24f * scale).coerceAtLeast(9f)
            drawRect(Color.Black.copy(alpha = 0.75f), Offset(c.x - bw / 2f, c.y + 4f), Size(bw, 3f))
            drawRect(if (hpR > 0.45f) OrdnanceAmber else OutbreakCrimson, Offset(c.x - bw / 2f, c.y + 4f), Size(bw * hpR, 3f))
        }
    }

    // Sectores estratégicos con nombre (solo referencia visual/bono, no causan derrota repentina)
    for (o in engine.districts.objectives) {
        val c = Offset(o.x * scale, o.y * scale)
        val col = when {
            o.liberated -> RadarEmerald
            o.unlocked -> OrdnanceAmber
            else -> Color(0xFF607D8B)
        }
        val baseR = (26f * scale).coerceAtLeast(8f)
        if (o.unlocked && !o.liberated) {
            drawCircle(col.copy(alpha = (1f - pulse) * 0.30f), radius = baseR + pulse * baseR * 1.4f, center = c, style = Stroke(width = 1.6f))
        }
        drawCircle(col.copy(alpha = 0.14f), radius = baseR, center = c)
        drawCircle(col, radius = baseR, center = c, style = Stroke(width = 1.8f))
        drawCircle(col, radius = baseR * 0.24f, center = c)
    }
}

fun DrawScope.drawStructuresAndRooftops(
    engine: SimulationEngine,
    scale: Float
) {
    for (s in engine.structures) {
        val c = Offset(s.x * scale, s.y * scale)
        val isSel = engine.selectedStructureId == s.id
        if (isSel) {
            drawCircle(AlliedCyan.copy(alpha = 0.08f), radius = s.type.range * scale, center = c)
            drawCircle(AlliedCyan.copy(alpha = 0.55f), radius = s.type.range * scale, center = c, style = Stroke(width = 1.3f))
        }
        val r = (10f * scale).coerceAtLeast(4.5f)
        when (s.type) {
            StructureType.TURRET -> {
                drawCircle(CommandSurface, radius = r, center = c)
                drawCircle(RadarEmerald, radius = r, center = c, style = Stroke(width = 1.8f))
                drawLine(RadarEmerald, c, Offset(c.x + cos(s.aimAngle) * r * 1.45f, c.y + sin(s.aimAngle) * r * 1.45f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            }
            StructureType.MORTAR -> {
                drawCircle(CommandSurface, radius = r * 1.15f, center = c)
                drawCircle(OutbreakCrimson, radius = r * 1.15f, center = c, style = Stroke(width = 1.8f))
                drawCircle(OrdnanceAmber, radius = r * 0.45f, center = c)
            }
            StructureType.HOWITZER -> {
                drawCircle(CommandSurface, radius = r * 1.4f, center = c)
                drawCircle(OrdnanceAmber, radius = r * 1.4f, center = c, style = Stroke(width = 2.2f))
                drawCircle(OutbreakCrimson, radius = r * 0.85f, center = c, style = Stroke(width = 1.6f))
                drawLine(Color.White, c, Offset(c.x + cos(s.aimAngle) * r * 2.1f, c.y + sin(s.aimAngle) * r * 2.1f), strokeWidth = 3.0f, cap = StrokeCap.Round)
            }
            StructureType.BARRIER -> {
                val bw = r * 2.4f; val bh = r * 0.72f
                drawRect(OrdnanceAmber.copy(alpha = 0.35f), Offset(c.x - bw / 2f, c.y - bh / 2f), Size(bw, bh))
                drawRect(OrdnanceAmber, Offset(c.x - bw / 2f, c.y - bh / 2f), Size(bw, bh), style = Stroke(width = 1.6f))
            }
        }
        val hpR = (s.hp / s.maxHp).coerceIn(0f, 1f)
        if (hpR < 0.99f) {
            val bw = r * 2f
            drawRect(Color.Black.copy(alpha = 0.7f), Offset(c.x - bw / 2f, c.y - r - 5f), Size(bw, 2.5f))
            drawRect(if (hpR > 0.4f) RadarEmerald else OutbreakCrimson, Offset(c.x - bw / 2f, c.y - r - 5f), Size(bw * hpR, 2.5f))
        }
        if (s.maxAmmo > 0f && s.ammo / s.maxAmmo < 0.45f) {
            val ar = (s.ammo / s.maxAmmo).coerceIn(0f, 1f)
            val bw = r * 2f
            drawRect(Color.Black.copy(alpha = 0.75f), Offset(c.x - bw / 2f, c.y + r + 3f), Size(bw, 2.5f))
            drawRect(if (ar < 0.08f) OutbreakCrimson else Color(0xFFF5C451), Offset(c.x - bw / 2f, c.y + r + 3f), Size(bw * ar.coerceAtLeast(0.1f), 2.5f))
        }
    }

    // Unidades apostadas en azoteas: Francotiradores, Soldados y Policías (sin Cuartel obligatorio)
    for (u in engine.rooftopUnits) {
        val c = Offset(u.x * scale, u.y * scale)
        val col = when {
            u.isSniper -> AlliedCyan
            u.isSoldier -> MapSoldierColor
            else -> Color(0xFF4F8BFF)
        }
        val r = (6.5f * scale).coerceAtLeast(3.2f)
        drawCircle(CommandSurface, radius = r, center = c)
        drawCircle(col, radius = r, center = c, style = Stroke(width = 1.6f))
        drawLine(col, c, Offset(c.x + cos(u.aimAngle) * r * (if (u.isSniper) 1.75f else 1.25f), c.y + sin(u.aimAngle) * r * (if (u.isSniper) 1.75f else 1.25f)), strokeWidth = 1.8f, cap = StrokeCap.Round)
        if (u.ammo / u.maxAmmo < 0.40f) {
            drawCircle(if (u.ammo < 1f) OutbreakCrimson else Color(0xFFF5C451), radius = 2.6f, center = Offset(c.x + r, c.y - r))
        }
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
    val civR = (2.9f * scale).coerceAtLeast(1.5f)
    val zR = (3.2f * scale).coerceAtLeast(1.75f)

    for (i in 0 until pool.highWaterMark) {
        val st = pool.state[i]
        if (st == EntityPool.STATE_EMPTY) continue
        val wx = pool.x[i]; val wy = pool.y[i]
        if (wx < minWx || wx > maxWx || wy < minWy || wy > maxWy) continue
        val pos = Offset(wx * scale, wy * scale)

        when (st) {
            EntityPool.STATE_CIVILIAN -> drawCircle(MapCivilianColor, radius = civR, center = pos)
            EntityPool.STATE_ZOMBIE -> {
                if (engine.profile.drawGlowEffects && scale > 0.35f) {
                    drawCircle(MapZombieColor.copy(alpha = 0.16f), radius = zR * 1.6f, center = pos)
                }
                drawCircle(MapZombieColor, radius = zR, center = pos)
            }
            EntityPool.STATE_ZOMBIE_RUNNER -> drawCircle(MapZombieRunnerColor, radius = zR * 1.05f, center = pos)
            EntityPool.STATE_ZOMBIE_AMPHIBIOUS -> {
                if (engine.world.isWater(wx, wy)) {
                    drawCircle(AmphibiousPurple.copy(alpha = 0.28f), radius = zR * 1.9f, center = pos, style = Stroke(width = 1f))
                }
                drawCircle(AmphibiousPurple, radius = zR * 1.1f, center = pos)
            }
            EntityPool.STATE_ZOMBIE_BRUTE -> {
                drawCircle(Color(0xFFB71C1C), radius = zR * 1.55f, center = pos)
                drawCircle(OutbreakCrimson, radius = zR * 1.55f, center = pos, style = Stroke(width = 1.2f))
            }
            EntityPool.STATE_SOLDIER -> {
                drawCircle(MapSoldierColor, radius = civR * 1.22f, center = pos)
                if (pool.ammo[i] < 1f) drawCircle(Color(0xFFF5C451), radius = civR * 0.7f, center = Offset(pos.x + civR, pos.y - civR))
            }
            EntityPool.STATE_POLICE -> {
                drawCircle(Color(0xFF4F8BFF), radius = civR * 1.22f, center = pos)
                if (pool.ammo[i] < 1f) drawCircle(Color(0xFFF5C451), radius = civR * 0.7f, center = Offset(pos.x + civR, pos.y - civR))
            }
            EntityPool.STATE_PARATROOPER -> {
                val alt = pool.parachuteAlt[i]
                val chuteR = (10f + alt * 9f) * scale
                drawCircle(Color.Black.copy(alpha = 0.3f), radius = civR, center = pos)
                drawCircle(Color.White.copy(alpha = 0.85f), radius = chuteR.coerceAtLeast(3.5f), center = Offset(pos.x, pos.y - alt * 26f * scale))
                drawCircle(RadarEmerald, radius = civR * 1.2f, center = Offset(pos.x, pos.y - alt * 16f * scale))
            }
        }
    }
}

fun DrawScope.drawVehiclesAndAir(
    engine: SimulationEngine,
    scale: Float,
    radarAngle: Float
) {
    for (v in engine.vehiclesAir.vehicles) {
        val c = Offset(v.x * scale, v.y * scale)
        val isSel = engine.selectedVehicleId == v.id
        if (isSel) {
            val r = when (v.kind) {
                VehicleKind.BATTLESHIP -> 1350f * scale
                VehicleKind.TANK -> 580f * scale
                VehicleKind.EVAC_BUS -> 140f * scale
            }
            drawCircle(AlliedCyan.copy(alpha = 0.06f), radius = r, center = c)
            drawCircle(AlliedCyan.copy(alpha = 0.5f), radius = r, center = c, style = Stroke(width = 1.2f))
            if (v.kind == VehicleKind.EVAC_BUS || v.kind == VehicleKind.TANK) {
                drawLine(AlliedCyan.copy(alpha = 0.45f), c, Offset(v.targetX * scale, v.targetY * scale), strokeWidth = 1.4f)
            }
        }
        val deg = v.angle * (180f / PI.toFloat())
        rotate(degrees = deg, pivot = c) {
            when (v.kind) {
                VehicleKind.EVAC_BUS -> {
                    val w = (22f * scale).coerceAtLeast(8f); val h = (9.5f * scale).coerceAtLeast(4f)
                    drawRect(Color(0xFFF5C451), Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h))
                    drawRect(Color.Black, Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h), style = Stroke(width = 1f))
                }
                VehicleKind.TANK -> {
                    val w = (18f * scale).coerceAtLeast(7f); val h = (11.5f * scale).coerceAtLeast(4.8f)
                    drawRect(RadarEmerald, Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h))
                    drawRect(Color(0xFF0E3D27), Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h), style = Stroke(width = 1.1f))
                    drawLine(Color.White, c, Offset(c.x + w * 0.72f, c.y), strokeWidth = 2f, cap = StrokeCap.Round)
                }
                VehicleKind.BATTLESHIP -> {
                    val w = (54f * scale).coerceAtLeast(18f); val h = (16f * scale).coerceAtLeast(6f)
                    drawRect(Color(0xFF5D7A91), Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h))
                    drawRect(AlliedCyan, Offset(c.x - w / 2f, c.y - h / 2f), Size(w, h), style = Stroke(width = 1.4f))
                    drawCircle(CommandSurface, radius = h * 0.34f, center = Offset(c.x + w * 0.16f, c.y))
                    drawCircle(CommandSurface, radius = h * 0.32f, center = Offset(c.x - w * 0.16f, c.y))
                }
            }
        }
    }

    for (g in engine.vehiclesAir.gunships) {
        if (!g.active) continue
        val gp = Offset(g.x * scale, g.y * scale)
        if (engine.profile.drawHeliShadow) {
            drawCircle(Color.Black.copy(alpha = 0.4f), radius = 14f * scale, center = Offset(gp.x + 10f, gp.y + 12f))
        }
        drawCircle(AlliedCyan, radius = (10f * scale).coerceAtLeast(4.5f), center = gp)
        val bLen = (24f * scale).coerceAtLeast(9f)
        val ang = radarAngle * 0.45f
        drawLine(Color.White.copy(alpha = 0.8f), Offset(gp.x - cos(ang) * bLen, gp.y - sin(ang) * bLen), Offset(gp.x + cos(ang) * bLen, gp.y + sin(ang) * bLen), strokeWidth = 1.8f)
    }

    for (m in engine.vehiclesAir.airMissions) {
        val pos = Offset(m.x * scale, m.y * scale)
        val tc = Offset(m.targetX * scale, m.targetY * scale)
        val col = when (m.kind) {
            AirMissionKind.CARPET_BOMB -> OrdnanceAmber
            AirMissionKind.AIRSTRIKE -> OutbreakCrimson
            AirMissionKind.PARATROOPERS -> RadarEmerald
        }
        val rad = when (m.kind) {
            AirMissionKind.CARPET_BOMB -> 280f * scale
            AirMissionKind.AIRSTRIKE -> 220f * scale
            AirMissionKind.PARATROOPERS -> 130f * scale
        }
        drawCircle(col.copy(alpha = 0.14f), radius = rad, center = tc)
        drawCircle(col, radius = rad, center = tc, style = Stroke(width = 1.6f))
        drawLine(col, Offset(pos.x - 16f, pos.y), Offset(pos.x + 18f, pos.y), strokeWidth = 4.2f, cap = StrokeCap.Round)
        drawLine(col, Offset(pos.x - 3f, pos.y - 22f), Offset(pos.x - 3f, pos.y + 22f), strokeWidth = 3.8f, cap = StrokeCap.Round)
    }
}

fun DrawScope.drawEffectsLayer(engine: SimulationEngine, scale: Float) {
    for (b in engine.horde.threatBlips) {
        val c = Offset(b.x * scale, b.y * scale)
        val p = (b.age % 1.4f) / 1.4f
        drawCircle(OutbreakCrimson.copy(alpha = (1f - p) * 0.65f), radius = (40f + p * 160f) * scale, center = c, style = Stroke(width = 2f))
    }

    if (engine.profile.drawTracers) {
        for (t in engine.tracers) {
            if (!t.active) continue
            val a = (t.life / t.maxLife).coerceIn(0f, 1f)
            drawLine(
                color = (if (t.heavy) AlliedCyan else MapTracerColor).copy(alpha = a),
                start = Offset(t.x1 * scale, t.y1 * scale),
                end = Offset(t.x2 * scale, t.y2 * scale),
                strokeWidth = if (t.heavy) 2.2f else 1.2f,
                cap = StrokeCap.Round
            )
        }
    }

    for (s in engine.shells) {
        if (!s.active) continue
        val tc = Offset(s.tx * scale, s.ty * scale)
        drawCircle(OrdnanceAmber.copy(alpha = 0.14f + s.progress * 0.2f), radius = s.radius * scale, center = tc)
        drawCircle(OrdnanceAmber, radius = s.radius * scale, center = tc, style = Stroke(width = 1.4f))
        val px = (s.sx + (s.tx - s.sx) * s.progress) * scale
        val py = (s.sy + (s.ty - s.sy) * s.progress) * scale
        drawCircle(Color.White, radius = (4.5f * scale).coerceAtLeast(2.2f), center = Offset(px, py))
    }

    for (w in engine.shockwaves) {
        if (!w.active) continue
        val col = when (w.colorType) {
            1 -> OutbreakCrimson; 2 -> Color(0xFFF5C451); 3 -> AlliedCyan; else -> OrdnanceAmber
        }
        drawCircle(
            color = col.copy(alpha = (1f - w.progress) * 0.7f),
            radius = w.maxRadius * w.progress * scale,
            center = Offset(w.x * scale, w.y * scale),
            style = Stroke(width = 2.2f * (1f - w.progress).coerceAtLeast(0.2f))
        )
    }

    val pCap = min(engine.particles.size, engine.profile.maxParticles)
    for (i in 0 until pCap) {
        val p = engine.particles[i]
        if (!p.active) continue
        val a = (p.life / p.maxLife).coerceIn(0f, 1f)
        val col = when (p.colorType) {
            0 -> OrdnanceAmber; 1 -> OutbreakCrimson; 2 -> MapZombieRunnerColor; else -> RadarEmerald
        }
        drawCircle(col.copy(alpha = a), radius = (p.size * scale * a).coerceAtLeast(1.2f), center = Offset(p.x * scale, p.y * scale))
    }
}
