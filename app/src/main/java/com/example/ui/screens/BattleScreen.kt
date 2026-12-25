package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Paragliding
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Polyline
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.model.BattlePhase
import com.example.data.model.BuildingRole
import com.example.data.model.DifficultyLevel
import com.example.data.model.DockTab
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.ForceType
import com.example.data.model.GameMode
import com.example.data.model.GameSettings
import com.example.data.model.MissionOutcome
import com.example.data.model.QualityMode
import com.example.data.model.SectorData
import com.example.data.model.StructureType
import com.example.data.model.TroopType
import com.example.data.model.Vec2
import com.example.data.model.ZoneTool
import com.example.game.audio.TacticalAudioEngine
import com.example.game.engine.SimulationEngine
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurface
import com.example.ui.theme.CommandSurfaceElevated
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.OutbreakCrimson
import com.example.ui.theme.RadarEmerald
import com.example.ui.theme.RadarVoid
import com.example.ui.theme.TacticalOutline
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun BattleScreen(
    sector: SectorData,
    mode: GameMode,
    difficulty: DifficultyLevel,
    initialTier: EffectiveQualityTier,
    settings: GameSettings,
    onSaveOutcome: (MissionOutcome) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val audio = remember(context) { TacticalAudioEngine(context) }
    DisposableEffect(audio) { onDispose { audio.release() } }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1.15f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    fun jumpCameraToWorld(target: Vec2) {
        if (canvasSize.width == 0 || canvasSize.height == 0) return
        val baseSide = min(canvasSize.width, canvasSize.height).toFloat()
        val drawSide = baseSide * zoom
        val relX = (target.x / sector.worldSize) - 0.5f
        val relY = (target.y / sector.worldSize) - 0.5f
        val maxPan = drawSide * 0.52f
        panOffset = Offset((-relX * drawSide).coerceIn(-maxPan, maxPan), (-relY * drawSide).coerceIn(-maxPan, maxPan))
    }

    val engine = remember(sector.id, mode, difficulty) {
        SimulationEngine(sector, mode, difficulty, initialTier).also { sim ->
            sim.onSfx = { ev -> audio.play(ev) }
            sim.onCameraFocus = { target -> jumpCameraToWorld(target) }
        }
    }

    LaunchedEffect(canvasSize) {
        if (canvasSize.width > 0 && canvasSize.height > 0 && panOffset == Offset.Zero) {
            jumpCameraToWorld(sector.suggestedSafeCenter)
        }
    }

    LaunchedEffect(settings.soundEnabled, settings.hapticsEnabled, settings.sfxVolume, settings.ambientVolume) {
        audio.updateSettings(settings.soundEnabled, settings.hapticsEnabled, settings.sfxVolume, settings.ambientVolume)
    }

    var activeTier by remember(sector.id) { mutableStateOf(initialTier) }
    val terrainBitmap = remember(sector.id, activeTier) { engine.world.renderTerrainBitmap(engine.profile) }

    var draftVertices by remember { mutableStateOf<List<Vec2>>(emptyList()) }
    var hud by remember(sector.id, mode, difficulty) { mutableStateOf(engine.snapshot(draftPoints = draftVertices)) }
    var outcomeSaved by remember(sector.id, mode, difficulty) { mutableStateOf(false) }

    LaunchedEffect(hud.phase) {
        audio.setAmbientActive(hud.phase == BattlePhase.PLANNING || hud.phase == BattlePhase.ACTIVE || hud.phase == BattlePhase.INTERMISSION)
    }

    // 4 pestañas v3.0: ZONA, TROPAS, DEFENSA, FLOTA
    var activeTab by remember { mutableStateOf(DockTab.ZONE) }
    var selectedZoneTool by remember { mutableStateOf<ZoneTool?>(ZoneTool.SAFE_ZONE_POLY) }
    var selectedTroopTool by remember { mutableStateOf<TroopType?>(null) }
    var selectedStructTool by remember { mutableStateOf<StructureType?>(null) }
    var selectedForceTool by remember { mutableStateOf<ForceType?>(null) }
    var forceTargetPos by remember { mutableStateOf<Vec2?>(null) }

    var frameTick by remember { mutableIntStateOf(0) }
    var radarAngle by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(engine, settings.qualityMode, settings.autoDegradeOnLowFps) {
        var lastNanos = 0L; var lastRenderNanos = 0L
        var hudTimer = 0f; var fpsFrames = 0; var fpsAccum = 0f
        while (true) {
            withFrameNanos { now ->
                if (lastNanos == 0L) { lastNanos = now; lastRenderNanos = now; return@withFrameNanos }
                val rawDt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.08f)
                lastNanos = now
                val minFrameNs = engine.profile.targetFrameMs
                if (minFrameNs > 0L && (now - lastRenderNanos) < minFrameNs) return@withFrameNanos
                lastRenderNanos = now
                engine.step(rawDt)
                radarAngle = (radarAngle + rawDt * 42f) % 360f
                frameTick++
                fpsFrames++; fpsAccum += rawDt
                if (fpsAccum >= 0.9f) {
                    val fps = (fpsFrames / fpsAccum).roundToInt().coerceIn(1, 144)
                    val downgraded = engine.reportFps(fps, settings.qualityMode == QualityMode.AUTO && settings.autoDegradeOnLowFps)
                    if (downgraded != null) activeTier = downgraded
                    fpsFrames = 0; fpsAccum = 0f
                }
                hudTimer += rawDt
                if (hudTimer >= 0.12f) {
                    hudTimer = 0f
                    val collat = if (selectedForceTool == ForceType.AIRSTRIKE && forceTargetPos != null) {
                        engine.countCiviliansInRadius(forceTargetPos!!.x, forceTargetPos!!.y, ForceType.AIRSTRIKE.radius)
                    } else 0
                    hud = engine.snapshot(collat, draftVertices)
                    val out = hud.outcome
                    if (out != null && !outcomeSaved) { outcomeSaved = true; onSaveOutcome(out) }
                }
            }
        }
    }

    fun screenToWorld(pt: Offset): Vec2? {
        if (canvasSize.width == 0 || canvasSize.height == 0) return null
        val baseSide = min(canvasSize.width, canvasSize.height).toFloat()
        val drawSide = baseSide * zoom
        val originX = (canvasSize.width - drawSide) / 2f + panOffset.x
        val originY = (canvasSize.height - drawSide) / 2f + panOffset.y
        val wx = ((pt.x - originX) / drawSide) * sector.worldSize
        val wy = ((pt.y - originY) / drawSide) * sector.worldSize
        return if (wx in 0f..sector.worldSize && wy in 0f..sector.worldSize) Vec2(wx, wy) else null
    }

    val camCenterWorld = remember(canvasSize, zoom, panOffset, sector.worldSize) {
        if (canvasSize.width == 0 || canvasSize.height == 0) sector.suggestedSafeCenter
        else {
            val baseSide = min(canvasSize.width, canvasSize.height).toFloat()
            val drawSide = baseSide * zoom
            val originX = (canvasSize.width - drawSide) / 2f + panOffset.x
            val originY = (canvasSize.height - drawSide) / 2f + panOffset.y
            Vec2(
                (((canvasSize.width * 0.5f - originX) / drawSide) * sector.worldSize).coerceIn(0f, sector.worldSize),
                (((canvasSize.height * 0.5f - originY) / drawSide) * sector.worldSize).coerceIn(0f, sector.worldSize)
            )
        }
    }
    val camSpanWorld = sector.worldSize / zoom.coerceAtLeast(1f)

    BackHandler {
        when {
            draftVertices.isNotEmpty() -> { draftVertices = emptyList(); hud = engine.snapshot(draftPoints = draftVertices) }
            selectedForceTool != null -> { selectedForceTool = null; forceTargetPos = null }
            hud.phase == BattlePhase.ACTIVE -> { engine.pauseIfActive(); hud = engine.snapshot() }
            hud.phase == BattlePhase.PAUSED -> { engine.togglePause(); hud = engine.snapshot() }
            else -> onExit()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(RadarVoid)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(sector.worldSize) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val newZoom = (zoom * gestureZoom).coerceIn(1f, 7.5f)
                        zoom = newZoom
                        val maxPan = (min(size.width, size.height) * newZoom) * 0.55f
                        panOffset = Offset((panOffset.x + pan.x).coerceIn(-maxPan, maxPan), (panOffset.y + pan.y).coerceIn(-maxPan, maxPan))
                    }
                }
                .pointerInput(selectedZoneTool, selectedTroopTool, selectedStructTool, selectedForceTool, draftVertices) {
                    detectTapGestures { offset ->
                        val world = screenToWorld(offset) ?: return@detectTapGestures
                        when {
                            selectedForceTool != null -> {
                                forceTargetPos = world
                                val collat = if (selectedForceTool == ForceType.AIRSTRIKE) {
                                    engine.countCiviliansInRadius(world.x, world.y, ForceType.AIRSTRIKE.radius)
                                } else 0
                                hud = engine.snapshot(collat, draftVertices)
                            }
                            selectedZoneTool == ZoneTool.SAFE_ZONE_POLY -> {
                                // Si toca cerca del primer vértice con >=3 puntos, cierra automáticamente
                                if (draftVertices.size >= 3 && hypot(world.x - draftVertices[0].x, world.y - draftVertices[0].y) < 105f / zoom.coerceAtLeast(1f) * 2.2f) {
                                    if (engine.closePolygonSafeZone(draftVertices)) draftVertices = emptyList()
                                    hud = engine.snapshot(draftPoints = draftVertices)
                                } else {
                                    draftVertices = draftVertices + world
                                    hud = engine.snapshot(draftPoints = draftVertices)
                                }
                            }
                            selectedZoneTool == ZoneTool.GATE -> {
                                engine.placeGate(world.x, world.y)
                                hud = engine.snapshot()
                            }
                            selectedTroopTool != null -> {
                                engine.deployTroop(selectedTroopTool!!, world.x, world.y)
                                hud = engine.snapshot()
                            }
                            selectedStructTool != null -> {
                                val hit = engine.trySelectOrCommandAt(world.x, world.y)
                                if (!hit) engine.placeStructure(selectedStructTool!!, world.x, world.y)
                                hud = engine.snapshot()
                            }
                            else -> {
                                engine.trySelectOrCommandAt(world.x, world.y)
                                hud = engine.snapshot()
                            }
                        }
                    }
                }
        ) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick

            val baseSide = min(size.width, size.height)
            val drawSide = baseSide * zoom
            val originX = (size.width - drawSide) / 2f + panOffset.x
            val originY = (size.height - drawSide) / 2f + panOffset.y
            val scale = drawSide / sector.worldSize

            val minWx = ((-originX) / scale) - 50f
            val minWy = ((-originY) / scale) - 50f
            val maxWx = ((size.width - originX) / scale) + 50f
            val maxWy = ((size.height - originY) / scale) + 50f

            withTransform({ translate(left = originX, top = originY) }) {
                drawImage(terrainBitmap, dstOffset = IntOffset.Zero, dstSize = IntSize(drawSide.roundToInt(), drawSide.roundToInt()))

                if (engine.profile.drawRadarSweep) {
                    val r = drawSide * 0.48f
                    val center = Offset(drawSide * 0.5f, drawSide * 0.5f)
                    drawArc(RadarEmerald.copy(alpha = 0.045f), radarAngle - 24f, 24f, true, Offset(center.x - r, center.y - r), Size(r * 2f, r * 2f))
                    val a = radarAngle * (PI.toFloat() / 180f)
                    drawLine(RadarEmerald.copy(alpha = 0.2f), center, Offset(center.x + cos(a) * r, center.y + sin(a) * r), strokeWidth = 1.4f)
                }

                drawSafeZonesAndPerimeter(engine, scale)
                drawFunctionalBuildingsAndObjectives(engine, scale, radarAngle)
                drawStructuresAndRooftops(engine, scale)
                drawEntitiesCulled(engine, scale, minWx, minWy, maxWx, maxWy)
                drawVehiclesAndAir(engine, scale, radarAngle)
                drawEffectsLayer(engine, scale)

                if (draftVertices.isNotEmpty()) {
                    drawDraftPolygon(draftVertices, engine, scale, canAfford = hud.draftZoneValid)
                }

                val ft = selectedForceTool; val fp = forceTargetPos
                if (ft != null && fp != null) {
                    val c = Offset(fp.x * scale, fp.y * scale)
                    val col = if (ft == ForceType.AIRSTRIKE) OutbreakCrimson else AlliedCyan
                    drawCircle(col.copy(alpha = 0.16f), radius = ft.radius * scale, center = c)
                    drawCircle(col, radius = ft.radius * scale, center = c, style = Stroke(width = 2.2f))
                }
            }
        }

        // HUD Superior
        Column(
            modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).align(Alignment.TopCenter).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CommandSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, TacticalOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (hud.phase == BattlePhase.PLANNING) onExit() else { engine.togglePause(); hud = engine.snapshot() } }, modifier = Modifier.testTag("battle_pause_button")) {
                        Icon(if (hud.phase == BattlePhase.PAUSED) Icons.Default.PlayArrow else Icons.Default.Pause, contentDescription = "Pausa")
                    }
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HudStat("CIV", "${hud.civiliansAlive + hud.civiliansEvacuated + hud.civiliansSheltered + hud.civiliansInBuses}", AlliedCyan)
                        HudStat("HORDA", compactNum(hud.hordeRemainingTotal), OutbreakCrimson)
                        HudStat("REF", "${hud.civiliansSheltered}", Color(0xFF4CF2B5))
                        HudStat("$", "${hud.budget}", RadarEmerald)
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (hud.speedMultiplier > 1) OrdnanceAmber.copy(alpha = 0.2f) else Color.Transparent,
                        modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(6.dp)).clickable { engine.cycleSpeed(); hud = engine.snapshot() }.padding(horizontal = 10.dp, vertical = 14.dp).testTag("battle_speed_button")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FastForward, contentDescription = "Velocidad", tint = if (hud.speedMultiplier > 1) OrdnanceAmber else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Text("${hud.speedMultiplier}x", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = if (hud.speedMultiplier > 1) OrdnanceAmber else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
                    Surface(shape = RoundedCornerShape(4.dp), color = CommandSurface.copy(alpha = 0.88f), border = BorderStroke(1.dp, TacticalOutline)) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            val topLabel = when (hud.phase) {
                                BattlePhase.PLANNING -> "ZONA ${hud.currentDistrict}/${hud.totalDistricts} · ${hud.currentDistrictName}"
                                BattlePhase.INTERMISSION -> "PREPARA ZONA ${hud.currentDistrict} · SIN RELOJ"
                                else -> "Z${hud.currentDistrict} · ${hud.wavePhaseLabel} (${hud.zombiesActive} activos)"
                            }
                            Text(topLabel, style = MaterialTheme.typography.labelSmall, color = RadarEmerald, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (hud.phase == BattlePhase.ACTIVE) {
                                LinearProgressIndicator(
                                    progress = { hud.waveProgress },
                                    color = OutbreakCrimson,
                                    trackColor = CommandSurfaceElevated,
                                    modifier = Modifier.width(185.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }
                    Surface(shape = RoundedCornerShape(4.dp), color = CommandSurface.copy(alpha = 0.85f), border = BorderStroke(1.dp, TacticalOutline)) {
                        val fpsText = if (settings.showFpsCounter) "${hud.fps} FPS · " else ""
                        val ammoText = if (hud.outOfAmmoCount > 0) " · ⚠${hud.outOfAmmoCount} sin mun." else ""
                        Text("${fpsText}${hud.effectiveTier.label} · 1 dot=${hud.swarmWeight}z · Anf:${hud.amphibiousActive}$ammoText", style = MaterialTheme.typography.labelSmall, color = if (hud.outOfAmmoCount > 0) OrdnanceAmber else AlliedCyan, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }

                BattleMinimap(engine, frameTick, camCenterWorld, camSpanWorld, onJumpToWorld = { jumpCameraToWorld(it) })
            }

            AnimatedVisibility(visible = hud.statusNotice != null, enter = fadeIn(), exit = fadeOut()) {
                hud.statusNotice?.let { msg ->
                    Surface(shape = RoundedCornerShape(6.dp), color = CommandSurfaceElevated.copy(alpha = 0.94f), border = BorderStroke(1.dp, OrdnanceAmber.copy(alpha = 0.7f)), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(msg, style = MaterialTheme.typography.labelMedium, color = OrdnanceAmber, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                    }
                }
            }
        }

        // Dock inferior
        Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Barra de trazado de polígono libre
            if (draftVertices.isNotEmpty() && selectedZoneTool == ZoneTool.SAFE_ZONE_POLY) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CommandSurface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, if (hud.draftZoneValid || draftVertices.size < 3) RadarEmerald else OutbreakCrimson),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${draftVertices.size} pts · ${hud.draftBuildingsCount} edif.", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = AlliedCyan)
                            Text(
                                text = if (draftVertices.size < 3) "Toca más puntos para formar el área" else "Costo estimado: $${hud.draftZoneCost}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (draftVertices.size >= 3 && !hud.draftZoneValid) OutbreakCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { draftVertices = draftVertices.dropLast(1); hud = engine.snapshot(draftPoints = draftVertices) }) {
                            Icon(Icons.Default.Undo, contentDescription = "Deshacer último punto")
                        }
                        IconButton(onClick = { draftVertices = emptyList(); hud = engine.snapshot(draftPoints = draftVertices) }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancelar trazo")
                        }
                        Button(
                            onClick = {
                                if (engine.closePolygonSafeZone(draftVertices)) draftVertices = emptyList()
                                hud = engine.snapshot(draftPoints = draftVertices)
                            },
                            enabled = draftVertices.size >= 3,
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

            // Confirmación de Flota / Apoyo
            val ft = selectedForceTool
            if (ft != null) {
                val isBombard = ft == ForceType.AIRSTRIKE || ft == ForceType.CARPET_BOMB
                val accent = when (ft) {
                    ForceType.AIRSTRIKE -> OutbreakCrimson
                    ForceType.CARPET_BOMB -> OrdnanceAmber
                    else -> AlliedCyan
                }
                Surface(shape = RoundedCornerShape(8.dp), color = CommandSurface.copy(alpha = 0.96f), border = BorderStroke(1.dp, accent), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ft.label.uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = accent)
                            Text(
                                text = when {
                                    forceTargetPos == null -> if (ft.waterOnly) "Toca un área de AGUA" else if (ft == ForceType.CARPET_BOMB) "Toca el centro de la línea de demolición" else "Toca una calle o destino"
                                    isBombard && hud.previewCollateralCount > 0 -> "¡${hud.previewCollateralCount} civiles en impacto!"
                                    else -> "Listo · $${ft.cost}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isBombard && hud.previewCollateralCount > 0) OutbreakCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (forceTargetPos != null) {
                            Button(
                                onClick = {
                                    engine.deployForce(ft, forceTargetPos!!.x, forceTargetPos!!.y)
                                    selectedForceTool = null; forceTargetPos = null; hud = engine.snapshot()
                                },
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = if (ft == ForceType.AIRSTRIKE) Color.White else RadarVoid),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("DESPLEGAR", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        IconButton(onClick = { selectedForceTool = null; forceTargetPos = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancelar")
                        }
                    }
                }
            }

            // Inspector de edificio real (asignar rol táctico) o entidad seleccionada
            hud.selectedInfo?.let { info ->
                if (ft == null && draftVertices.isEmpty()) {
                    if (info.isBuilding && info.buildingCaptured) {
                        Surface(shape = RoundedCornerShape(8.dp), color = CommandSurface.copy(alpha = 0.96f), border = BorderStroke(1.dp, AlliedCyan), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("EDIFICIO CAPTURADO · ${info.title.uppercase()}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = AlliedCyan)
                                    if (info.buildingRole != BuildingRole.NONE) {
                                        OutlinedButton(onClick = { engine.assignBuildingRole(info.id, BuildingRole.NONE); hud = engine.snapshot() }, modifier = Modifier.height(48.dp)) {
                                            Text("LIBERAR", style = MaterialTheme.typography.labelSmall, color = OutbreakCrimson)
                                        }
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(BuildingRole.RADIO_TOWER, BuildingRole.SUPPLY_DEPOT, BuildingRole.SHELTER).forEach { role ->
                                        val active = info.buildingRole == role
                                        val count = engine.buildingRoles.buildings.count { it.role == role }
                                        val cost = role.cost + count * 20
                                        DockCard(
                                            icon = roleIcon(role),
                                            title = role.shortLabel,
                                            subtitle = if (active) "ACTIVO" else "$$cost",
                                            accent = when (role) {
                                                BuildingRole.SUPPLY_DEPOT -> Color(0xFFF5C451)
                                                BuildingRole.SHELTER -> Color(0xFF4CF2B5)
                                                else -> AlliedCyan
                                            },
                                            selected = active,
                                            enabled = active || hud.budget >= cost,
                                            onClick = { engine.assignBuildingRole(info.id, role); hud = engine.snapshot() }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(shape = RoundedCornerShape(8.dp), color = CommandSurface.copy(alpha = 0.94f), border = BorderStroke(1.dp, AlliedCyan.copy(alpha = 0.6f)), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${info.title} · ${(info.hpRatio * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = AlliedCyan)
                                    Text(info.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (info.sellRefund > 0) {
                                    Button(onClick = { engine.sellSelected(); hud = engine.snapshot() }, shape = RoundedCornerShape(6.dp), colors = ButtonDefaults.buttonColors(containerColor = OutbreakCrimson.copy(alpha = 0.2f), contentColor = OutbreakCrimson), modifier = Modifier.height(48.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("+$${info.sellRefund}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (hud.phase == BattlePhase.PLANNING && draftVertices.isEmpty()) {
                Button(
                    onClick = { engine.startOperation(); hud = engine.snapshot() },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = OutbreakCrimson, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("start_outbreak_button")
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("LISTO · INICIAR ZONA 1", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
            } else if (hud.phase == BattlePhase.INTERMISSION && draftVertices.isEmpty()) {
                Button(
                    onClick = { engine.startNextZoneNow(); hud = engine.snapshot() },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RadarEmerald, contentColor = RadarVoid),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("start_next_zone_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("LISTO · INICIAR ZONA ${hud.currentDistrict}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }

            // Dock principal 4 pestañas
            Surface(shape = RoundedCornerShape(10.dp), color = CommandSurface.copy(alpha = 0.95f), border = BorderStroke(1.dp, TacticalOutline), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DockTab.entries.forEach { tab ->
                            val sel = activeTab == tab
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (sel) RadarEmerald.copy(alpha = 0.2f) else CommandSurfaceElevated,
                                border = BorderStroke(1.dp, if (sel) RadarEmerald else TacticalOutline),
                                modifier = Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(6.dp)).clickable {
                                    activeTab = tab
                                    draftVertices = emptyList()
                                    selectedZoneTool = if (tab == DockTab.ZONE) ZoneTool.SAFE_ZONE_POLY else null
                                    selectedTroopTool = null; selectedStructTool = null; selectedForceTool = null; forceTargetPos = null
                                }.testTag("dock_tab_${tab.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(tab.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = if (sel) RadarEmerald else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        when (activeTab) {
                            DockTab.ZONE -> {
                                ZoneTool.entries.forEach { zt ->
                                    DockCard(
                                        icon = if (zt == ZoneTool.SAFE_ZONE_POLY) Icons.Default.Polyline else Icons.Default.MeetingRoom,
                                        title = zt.shortLabel, subtitle = zt.costHint, accent = RadarEmerald,
                                        selected = selectedZoneTool == zt, enabled = true,
                                        onClick = { draftVertices = emptyList(); selectedZoneTool = if (selectedZoneTool == zt) null else zt }
                                    )
                                }
                                Surface(shape = RoundedCornerShape(8.dp), color = CommandSurfaceElevated, border = BorderStroke(1.dp, TacticalOutline), modifier = Modifier.height(60.dp)) {
                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.Center) {
                                        Text("● Verde: Tierra   ● Morado: Agua", style = MaterialTheme.typography.labelSmall, color = Color(0xFFC04BFF))
                                        Text("Puertas pasivas · civiles pasan libres", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            DockTab.TROOPS -> {
                                TroopType.entries.forEach { tr ->
                                    val cd = hud.troopCooldowns[tr] ?: 0f
                                    val ready = cd <= 0f && hud.budget >= tr.cost && (!tr.requiresActive || hud.phase == BattlePhase.ACTIVE)
                                    DockCard(
                                        icon = troopIcon(tr), title = tr.shortLabel,
                                        subtitle = if (cd > 0f) "${cd.roundToInt()}s" else if (tr.rooftopOnly) "Azotea $${tr.cost}" else "$${tr.cost}",
                                        accent = AlliedCyan, selected = selectedTroopTool == tr,
                                        enabled = ready || selectedTroopTool == tr,
                                        onClick = { selectedTroopTool = if (selectedTroopTool == tr) null else tr }
                                    )
                                }
                            }
                            DockTab.DEFENSE -> {
                                StructureType.entries.forEach { st ->
                                    DockCard(
                                        icon = structIcon(st), title = st.shortLabel, subtitle = "$${st.cost}",
                                        accent = when (st) {
                                            StructureType.HOWITZER -> OrdnanceAmber
                                            StructureType.MORTAR -> OutbreakCrimson
                                            else -> RadarEmerald
                                        },
                                        selected = selectedStructTool == st, enabled = hud.budget >= st.cost || selectedStructTool == st,
                                        onClick = { selectedStructTool = if (selectedStructTool == st) null else st }
                                    )
                                }
                            }
                            DockTab.FLEET -> {
                                ForceType.entries.forEach { ftItem ->
                                    val cd = hud.forceCooldowns[ftItem] ?: 0f
                                    val waterOk = !ftItem.waterOnly || sector.hasWater
                                    val ready = waterOk && cd <= 0f && hud.budget >= ftItem.cost && (!ftItem.requiresActive || hud.phase == BattlePhase.ACTIVE)
                                    DockCard(
                                        icon = forceIcon(ftItem), title = ftItem.shortLabel,
                                        subtitle = when { !waterOk -> "Sin agua"; cd > 0f -> "${cd.roundToInt()}s"; else -> "$${ftItem.cost}" },
                                        accent = when (ftItem) {
                                            ForceType.CARPET_BOMB -> OrdnanceAmber
                                            ForceType.AIRSTRIKE -> OutbreakCrimson
                                            ForceType.EVAC_BUS -> Color(0xFFF5C451)
                                            else -> AlliedCyan
                                        },
                                        selected = selectedForceTool == ftItem, enabled = ready || selectedForceTool == ftItem,
                                        onClick = { selectedForceTool = if (selectedForceTool == ftItem) null else ftItem; forceTargetPos = null }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (hud.phase == BattlePhase.PAUSED) {
            BattlePauseOverlay(
                sectorName = "${sector.name} (${mode.label} · ${difficulty.label})",
                effectiveTier = activeTier, settings = settings,
                onSelectTier = { tier -> activeTier = tier; engine.applyQualityTier(tier); hud = engine.snapshot() },
                onResume = { engine.togglePause(); hud = engine.snapshot() },
                onRestart = { outcomeSaved = false; draftVertices = emptyList(); selectedForceTool = null; forceTargetPos = null; engine.reset(); hud = engine.snapshot() },
                onExit = onExit
            )
        }

        val outcome = hud.outcome
        if ((hud.phase == BattlePhase.VICTORY || hud.phase == BattlePhase.DEFEAT) && outcome != null) {
            MissionOutcomeOverlay(
                outcome = outcome,
                onRetry = { outcomeSaved = false; draftVertices = emptyList(); selectedForceTool = null; forceTargetPos = null; engine.reset(); hud = engine.snapshot() },
                onExit = onExit
            )
        }
    }
}

private fun roleIcon(role: BuildingRole): ImageVector = when (role) {
    BuildingRole.RADIO_TOWER -> Icons.Default.Radio
    BuildingRole.SUPPLY_DEPOT -> Icons.Default.Inventory2
    BuildingRole.SHELTER -> Icons.Default.Home
    BuildingRole.NONE -> Icons.Default.Security
}

private fun troopIcon(type: TroopType): ImageVector = when (type) {
    TroopType.SOLDIER -> Icons.Default.Person
    TroopType.POLICE -> Icons.Default.LocalPolice
    TroopType.ROOFTOP_SNIPER -> Icons.Default.GpsFixed
    TroopType.PARATROOPERS -> Icons.Default.Paragliding
}

private fun structIcon(type: StructureType): ImageVector = when (type) {
    StructureType.TURRET -> Icons.Default.TrackChanges
    StructureType.MORTAR -> Icons.Default.AddCircleOutline
    StructureType.HOWITZER -> Icons.Default.LocalFireDepartment
    StructureType.BARRIER -> Icons.Default.Shield
}

private fun forceIcon(type: ForceType): ImageVector = when (type) {
    ForceType.EVAC_BUS -> Icons.Default.DirectionsBus
    ForceType.TANK -> Icons.Default.Security
    ForceType.BATTLESHIP -> Icons.Default.DirectionsBoat
    ForceType.GUNSHIP -> Icons.Default.FlightTakeoff
    ForceType.AIRSTRIKE -> Icons.Default.AirplanemodeActive
    ForceType.CARPET_BOMB -> Icons.Default.LocalFireDepartment
}

private fun compactNum(n: Int): String = when {
    n >= 1_000_000 -> String.format("%.2fM", n / 1_000_000.0)
    n >= 10_000 -> "${n / 1_000}k"
    else -> n.toString()
}

@Composable
private fun HudStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun DockCard(icon: ImageVector, title: String, subtitle: String, accent: Color, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else 0.4f
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) accent.copy(alpha = 0.2f) else CommandSurfaceElevated,
        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) accent else TacticalOutline),
        modifier = Modifier.width(74.dp).height(60.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = title, tint = accent.copy(alpha = alpha), modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = accent.copy(alpha = alpha), maxLines = 1)
        }
    }
}
