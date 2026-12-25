package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.model.BattleCard
import com.example.data.model.BattlePhase
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.EquipmentCard
import com.example.data.model.GameMode
import com.example.data.model.GameSettings
import com.example.data.model.InputMode
import com.example.data.model.LoadoutConfig
import com.example.data.model.MapRenderStyle
import com.example.data.model.MissionOutcome
import com.example.data.model.QualityMode
import com.example.data.model.SectorData
import com.example.data.model.TacticalAction
import com.example.data.model.Vec2
import com.example.data.model.ViewMode
import com.example.game.audio.SfxEvent
import com.example.game.audio.TacticalAudioEngine
import com.example.game.engine.EntityPool
import com.example.game.engine.SimulationEngine
import com.example.ui.theme.AlliedCyan
import com.example.ui.theme.CommandSurfaceElevated
import com.example.ui.theme.OrdnanceAmber
import com.example.ui.theme.RadarEmerald
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun BattleScreen(
    sector: SectorData,
    mode: GameMode,
    difficulty: DifficultyLevel,
    loadout: LoadoutConfig,
    initialTier: EffectiveQualityTier,
    settings: GameSettings,
    onSaveOutcome: (MissionOutcome) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val audio = remember(context) { TacticalAudioEngine(context) }
    DisposableEffect(audio) { onDispose { audio.release() } }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember { mutableFloatStateOf(1.22f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    fun jumpCameraToWorld(target: Vec2) {
        if (canvasSize.width == 0 || canvasSize.height == 0) return
        val coverSide = max(canvasSize.width, canvasSize.height).toFloat()
        val drawSide = coverSide * zoom
        val relX = (target.x / sector.worldSize) - 0.5f
        val relY = (target.y / sector.worldSize) - 0.5f
        val maxPanX = ((drawSide - canvasSize.width) * 0.5f).coerceAtLeast(0f)
        val maxPanY = ((drawSide - canvasSize.height) * 0.5f).coerceAtLeast(0f)
        panOffset = Offset(
            (-relX * drawSide).coerceIn(-maxPanX, maxPanX),
            (-relY * drawSide).coerceIn(-maxPanY, maxPanY)
        )
    }

    val engine = remember(sector.id, mode, difficulty, loadout) {
        SimulationEngine(sector, mode, difficulty, loadout, initialTier)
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
    var viewMode by remember { mutableStateOf(ViewMode.CLASSES) }
    var inputMode by remember { mutableStateOf(InputMode.CLICK) }

    val terrainBitmap = remember(sector.id, activeTier, viewMode) {
        engine.world.renderTerrainBitmap(engine.qualityProfile, viewMode)
    }

    var hud by remember(sector.id, mode, difficulty, loadout) { mutableStateOf(engine.buildHudSnapshot()) }
    var outcomeSaved by remember(sector.id, mode, difficulty, loadout) { mutableStateOf(false) }

    var dockMode by remember { mutableIntStateOf(0) } // 0=Equip($), 1=Batalla(PH), 2=Zonas
    var activeAction by remember { mutableStateOf(TacticalAction.DEPLOY_EQUIPMENT) }
    var selectedEquipment by remember(loadout) { mutableStateOf<EquipmentCard?>(loadout.equipmentDeck.firstOrNull()) }
    var selectedBattle by remember(loadout) { mutableStateOf<BattleCard?>(null) }
    var wallStartPt by remember { mutableStateOf<Vec2?>(null) }
    var showDatosPanel by remember { mutableStateOf(false) }

    var frameTick by remember { mutableIntStateOf(0) }
    var radarAngle by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(hud.phase) {
        audio.setAmbientActive(
            hud.phase == BattlePhase.PLANNING ||
                hud.phase == BattlePhase.ACTIVE ||
                hud.phase == BattlePhase.INTERMISSION
        )
        when (hud.phase) {
            BattlePhase.VICTORY -> audio.play(SfxEvent.VICTORY)
            BattlePhase.DEFEAT -> audio.play(SfxEvent.DEFEAT)
            else -> Unit
        }
    }

    LaunchedEffect(engine, settings.qualityMode, settings.autoDegradeOnLowFps) {
        var lastNanos = 0L
        var lastRenderNanos = 0L
        var hudTimer = 0f
        var fpsFrames = 0
        var fpsAccum = 0f
        var lowFpsStreak = 0
        while (true) {
            withFrameNanos { now ->
                if (lastNanos == 0L) {
                    lastNanos = now
                    lastRenderNanos = now
                    return@withFrameNanos
                }
                val rawDt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.08f)
                lastNanos = now
                val minFrameNs = engine.qualityProfile.targetFrameMs
                if (minFrameNs > 0L && (now - lastRenderNanos) < minFrameNs) return@withFrameNanos
                lastRenderNanos = now

                engine.step(rawDt)
                radarAngle = (radarAngle + rawDt * 42f) % 360f
                frameTick++

                fpsFrames++
                fpsAccum += rawDt
                if (fpsAccum >= 0.9f) {
                    val fps = (fpsFrames / fpsAccum).roundToInt().coerceIn(1, 144)
                    engine.reportFps(fps)
                    if (settings.qualityMode == QualityMode.AUTO && settings.autoDegradeOnLowFps) {
                        if (fps < 22) {
                            lowFpsStreak++
                            if (lowFpsStreak >= 2 && activeTier != EffectiveQualityTier.LOW) {
                                val nextTier = if (activeTier == EffectiveQualityTier.HIGH) EffectiveQualityTier.MEDIUM else EffectiveQualityTier.LOW
                                activeTier = nextTier
                                engine.setQualityTier(nextTier)
                                lowFpsStreak = 0
                            }
                        } else {
                            lowFpsStreak = 0
                        }
                    }
                    fpsFrames = 0
                    fpsAccum = 0f
                }

                hudTimer += rawDt
                if (hudTimer >= 0.12f) {
                    hudTimer = 0f
                    hud = engine.buildHudSnapshot()
                    val out = hud.outcome
                    if (out != null && !outcomeSaved) {
                        outcomeSaved = true
                        onSaveOutcome(out)
                    }
                }
            }
        }
    }

    fun screenToWorld(pt: Offset): Vec2? {
        if (canvasSize.width == 0 || canvasSize.height == 0) return null
        val coverSide = max(canvasSize.width, canvasSize.height).toFloat()
        val drawSide = coverSide * zoom
        val originX = (canvasSize.width - drawSide) / 2f + panOffset.x
        val originY = (canvasSize.height - drawSide) / 2f + panOffset.y
        val wx = ((pt.x - originX) / drawSide) * sector.worldSize
        val wy = ((pt.y - originY) / drawSide) * sector.worldSize
        return if (wx in 0f..sector.worldSize && wy in 0f..sector.worldSize) Vec2(wx, wy) else null
    }

    fun estimateHordeDirectionFrom(wx: Float, wy: Float): Pair<Float, Float> {
        var bestDx = 1f
        var bestDy = 0f
        var bestD = 900f
        for (i in 0 until engine.pool.highWaterMark) {
            if (!EntityPool.isZombie(engine.pool.state[i])) continue
            val dx = engine.pool.x[i] - wx
            val dy = engine.pool.y[i] - wy
            val d = hypot(dx, dy)
            if (d in 25f..bestD) {
                bestD = d
                bestDx = dx / d
                bestDy = dy / d
            }
        }
        return bestDx to bestDy
    }

    fun handleTapAtWorld(world: Vec2) {
        when (activeAction) {
            TacticalAction.DRAW_SAFE_ZONE -> {
                if (engine.addDraftVertex(world.x, world.y)) audio.play(SfxEvent.BUILD_CONFIRM)
            }
            TacticalAction.PLACE_WALL -> {
                val start = wallStartPt
                if (start == null) {
                    wallStartPt = world
                } else {
                    if (engine.placeManualWallSegment(start.x, start.y, world.x, world.y)) {
                        audio.play(SfxEvent.BUILD_CONFIRM)
                    }
                    wallStartPt = null
                }
            }
            TacticalAction.PLACE_GATE -> {
                if (engine.placeGateAt(world.x, world.y)) audio.play(SfxEvent.GATE_TOGGLE)
            }
            TacticalAction.DRAW_CORRIDOR -> {
                engine.draftCorridorPoints.add(world)
            }
            TacticalAction.PLACE_WAIT_POINT -> {
                if (engine.addWaitPoint(world.x, world.y)) audio.play(SfxEvent.RADIO_PING)
            }
            TacticalAction.UPGRADE_MODE -> {
                val prevId = engine.selectedBuildingId
                engine.selectAt(world.x, world.y)
                if (engine.selectedBuildingId != -1 && engine.selectedBuildingId == prevId) {
                    if (engine.upgradeBuilding(engine.selectedBuildingId)) audio.play(SfxEvent.BUILD_CONFIRM)
                }
            }
            TacticalAction.DEPLOY_EQUIPMENT -> {
                val card = selectedEquipment
                if (card != null) {
                    if (engine.deployEquipment(card, world.x, world.y)) {
                        audio.play(SfxEvent.BUILD_CONFIRM)
                    }
                } else {
                    engine.selectAt(world.x, world.y)
                }
            }
            TacticalAction.CAST_BATTLE -> {
                val card = selectedBattle
                if (card != null) {
                    val (dx, dy) = if (card.needsDirection) estimateHordeDirectionFrom(world.x, world.y) else (1f to 0f)
                    if (engine.castBattleAbility(card, world.x, world.y, dx, dy)) {
                        audio.play(SfxEvent.PARATROOP_DROP)
                    }
                } else {
                    engine.selectAt(world.x, world.y)
                }
            }
            TacticalAction.NONE -> {
                engine.selectAt(world.x, world.y)
            }
        }
        hud = engine.buildHudSnapshot()
    }

    val camCenterWorld = remember(canvasSize, zoom, panOffset, sector.worldSize) {
        if (canvasSize.width == 0 || canvasSize.height == 0) sector.suggestedSafeCenter
        else {
            val coverSide = max(canvasSize.width, canvasSize.height).toFloat()
            val drawSide = coverSide * zoom
            val originX = (canvasSize.width - drawSide) / 2f + panOffset.x
            val originY = (canvasSize.height - drawSide) / 2f + panOffset.y
            Vec2(
                (((canvasSize.width * 0.5f - originX) / drawSide) * sector.worldSize).coerceIn(0f, sector.worldSize),
                (((canvasSize.height * 0.5f - originY) / drawSide) * sector.worldSize).coerceIn(0f, sector.worldSize)
            )
        }
    }
    val coverSidePx = max(canvasSize.width, canvasSize.height).toFloat().coerceAtLeast(1f)
    val drawSidePx = coverSidePx * zoom.coerceAtLeast(0.6f)
    val camSpanWorld = ((canvasSize.width.toFloat() / drawSidePx) * sector.worldSize).coerceIn(300f, sector.worldSize)
    val camSpanHeightWorld = ((canvasSize.height.toFloat() / drawSidePx) * sector.worldSize).coerceIn(300f, sector.worldSize)

    BackHandler {
        when {
            showDatosPanel -> showDatosPanel = false
            engine.draftVertices.isNotEmpty() -> {
                engine.clearDraftZone(); hud = engine.buildHudSnapshot()
            }
            engine.draftCorridorPoints.isNotEmpty() -> {
                engine.draftCorridorPoints.clear(); hud = engine.buildHudSnapshot()
            }
            wallStartPt != null -> wallStartPt = null
            hud.selectedInfo != null -> {
                engine.selectAt(-9999f, -9999f); hud = engine.buildHudSnapshot()
            }
            hud.phase == BattlePhase.ACTIVE -> {
                engine.togglePause(); hud = engine.buildHudSnapshot()
            }
            hud.phase == BattlePhase.PAUSED -> {
                engine.togglePause(); hud = engine.buildHudSnapshot()
            }
            else -> onExit()
        }
    }

    val paintStrokeActive = inputMode == InputMode.PAINT && (
        (activeAction == TacticalAction.DEPLOY_EQUIPMENT && selectedEquipment?.paintable == true) ||
            activeAction == TacticalAction.PLACE_WALL ||
            activeAction == TacticalAction.DRAW_CORRIDOR
        )

    Box(modifier = Modifier.fillMaxSize().background(Color(MapRenderStyle.GROUND_HEX))) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(paintStrokeActive, activeAction, selectedEquipment, sector.worldSize) {
                    if (paintStrokeActive) {
                        awaitEachGesture {
                            val first = awaitFirstDown(requireUnconsumed = false)
                            var lastWorld = screenToWorld(first.position)
                            var lastWallPt = lastWorld
                            if (lastWorld != null) {
                                when (activeAction) {
                                    TacticalAction.DEPLOY_EQUIPMENT -> {
                                        val card = selectedEquipment
                                        if (card != null && engine.deployEquipment(card, lastWorld.x, lastWorld.y)) {
                                            audio.play(SfxEvent.BUILD_CONFIRM)
                                        }
                                    }
                                    TacticalAction.DRAW_CORRIDOR -> engine.draftCorridorPoints.add(lastWorld)
                                    else -> Unit
                                }
                                hud = engine.buildHudSnapshot()
                            }
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 2) {
                                    // Dos dedos siguen permitiendo mover/zoom incluso en Modo Pintura
                                    val c0 = pressed[0]
                                    val c1 = pressed[1]
                                    val prev0 = c0.previousPosition
                                    val prev1 = c1.previousPosition
                                    val prevDist = hypot(prev1.x - prev0.x, prev1.y - prev0.y).coerceAtLeast(1f)
                                    val curDist = hypot(c1.position.x - c0.position.x, c1.position.y - c0.position.y).coerceAtLeast(1f)
                                    val pan = ((c0.position + c1.position) - (prev0 + prev1)) * 0.5f
                                    val newZoom = (zoom * (curDist / prevDist)).coerceIn(0.75f, 5.5f)
                                    zoom = newZoom
                                    val coverSide = max(size.width, size.height).toFloat()
                                    val drawSide = coverSide * newZoom
                                    val maxPanX = ((drawSide - size.width) * 0.5f).coerceAtLeast(0f)
                                    val maxPanY = ((drawSide - size.height) * 0.5f).coerceAtLeast(0f)
                                    panOffset = Offset(
                                        (panOffset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                        (panOffset.y + pan.y).coerceIn(-maxPanY, maxPanY)
                                    )
                                    pressed.forEach { it.consume() }
                                } else {
                                    val ch = pressed.first()
                                    if (ch.positionChanged()) {
                                        val w = screenToWorld(ch.position)
                                        if (w != null) {
                                            when (activeAction) {
                                                TacticalAction.DEPLOY_EQUIPMENT -> {
                                                    val card = selectedEquipment
                                                    if (card != null) {
                                                        val minStep = if (card.isBuildingUnit) 18f else 42f
                                                        if (lastWorld == null || hypot(w.x - lastWorld.x, w.y - lastWorld.y) >= minStep) {
                                                            if (engine.deployEquipment(card, w.x, w.y)) {
                                                                audio.play(SfxEvent.BUILD_CONFIRM)
                                                            }
                                                            lastWorld = w
                                                            hud = engine.buildHudSnapshot()
                                                        }
                                                    }
                                                }
                                                TacticalAction.PLACE_WALL -> {
                                                    val start = lastWallPt
                                                    if (start != null && hypot(w.x - start.x, w.y - start.y) >= 85f) {
                                                        if (engine.placeManualWallSegment(start.x, start.y, w.x, w.y)) {
                                                            audio.play(SfxEvent.BUILD_CONFIRM)
                                                            hud = engine.buildHudSnapshot()
                                                        }
                                                        lastWallPt = w
                                                    }
                                                }
                                                TacticalAction.DRAW_CORRIDOR -> {
                                                    if (lastWorld == null || hypot(w.x - lastWorld.x, w.y - lastWorld.y) >= 65f) {
                                                        engine.draftCorridorPoints.add(w)
                                                        lastWorld = w
                                                        hud = engine.buildHudSnapshot()
                                                    }
                                                }
                                                else -> Unit
                                            }
                                        }
                                        ch.consume()
                                    }
                                }
                            }
                            if (activeAction == TacticalAction.DRAW_CORRIDOR && engine.draftCorridorPoints.size >= 2) {
                                engine.addCorridorPath(engine.draftCorridorPoints.toList())
                                engine.draftCorridorPoints.clear()
                                hud = engine.buildHudSnapshot()
                            }
                        }
                    } else {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val newZoom = (zoom * gestureZoom).coerceIn(0.75f, 5.5f)
                            zoom = newZoom
                            val coverSide = max(size.width, size.height).toFloat()
                            val drawSide = coverSide * newZoom
                            val maxPanX = ((drawSide - size.width) * 0.5f).coerceAtLeast(0f)
                            val maxPanY = ((drawSide - size.height) * 0.5f).coerceAtLeast(0f)
                            panOffset = Offset(
                                (panOffset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                (panOffset.y + pan.y).coerceIn(-maxPanY, maxPanY)
                            )
                        }
                    }
                }
                .pointerInput(paintStrokeActive, activeAction, selectedEquipment, selectedBattle, wallStartPt) {
                    if (!paintStrokeActive) {
                        detectTapGestures { offset ->
                            val world = screenToWorld(offset) ?: return@detectTapGestures
                            handleTapAtWorld(world)
                        }
                    }
                }
        ) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick

            val coverSide = max(size.width, size.height)
            val drawSide = coverSide * zoom
            val originX = (size.width - drawSide) / 2f + panOffset.x
            val originY = (size.height - drawSide) / 2f + panOffset.y
            val scale = drawSide / sector.worldSize

            val minWx = ((-originX) / scale) - 55f
            val minWy = ((-originY) / scale) - 55f
            val maxWx = ((size.width - originX) / scale) + 55f
            val maxWy = ((size.height - originY) / scale) + 55f

            withTransform({ translate(left = originX, top = originY) }) {
                drawImage(terrainBitmap, dstOffset = IntOffset.Zero, dstSize = IntSize(drawSide.roundToInt(), drawSide.roundToInt()))

                if (engine.qualityProfile.drawRadarSweep) {
                    val r = drawSide * 0.48f
                    val center = Offset(drawSide * 0.5f, drawSide * 0.5f)
                    drawArc(RadarEmerald.copy(alpha = 0.04f), radarAngle - 24f, 24f, true, Offset(center.x - r, center.y - r), Size(r * 2f, r * 2f))
                    val a = radarAngle * (PI.toFloat() / 180f)
                    drawLine(RadarEmerald.copy(alpha = 0.16f), center, Offset(center.x + cos(a) * r, center.y + sin(a) * r), strokeWidth = 1.4f)
                }

                drawBridgesAndSafeZones(engine, scale)
                drawOccupiedBuildings(engine, scale, radarAngle, viewMode)
                drawHazardsAndStreetUnits(engine, scale)
                drawEntitiesCulled(engine, scale, minWx, minWy, maxWx, maxWy)
                drawVehiclesAndAir(engine, scale, radarAngle)
                drawEffectsLayer(engine, scale)

                drawDraftPolygon(
                    draftVertices = engine.draftVertices,
                    draftCorridor = engine.draftCorridorPoints,
                    engine = engine,
                    scale = scale,
                    canAfford = hud.draftZoneValid
                )

                val wStart = wallStartPt
                if (wStart != null && activeAction == TacticalAction.PLACE_WALL) {
                    drawCircle(AlliedCyan, radius = 7f, center = Offset(wStart.x * scale, wStart.y * scale))
                    drawCircle(AlliedCyan.copy(alpha = 0.35f), radius = 16f, center = Offset(wStart.x * scale, wStart.y * scale), style = Stroke(width = 1.5f))
                }
            }
        }

        // HUD Superior + Minimapa + Panel Datos
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BattleTopHud(
                hud = hud,
                showDatosPanel = showDatosPanel,
                onToggleDatos = { showDatosPanel = !showDatosPanel },
                onTogglePause = {
                    if (hud.phase == BattlePhase.PLANNING) onExit()
                    else {
                        engine.togglePause()
                        hud = engine.buildHudSnapshot()
                    }
                },
                onSelectSpeed = { spd ->
                    engine.setSpeedMultiplier(spd)
                    hud = engine.buildHudSnapshot()
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Indicador compacto de herramienta activa o Datos
                if (showDatosPanel) {
                    DatosTelemetryCard(hud = hud, onClose = { showDatosPanel = false })
                } else {
                    val hintText = when {
                        inputMode == InputMode.PAINT && paintStrokeActive -> "Modo Pintura activo · arrastra sobre el mapa (2 dedos mueven)"
                        activeAction == TacticalAction.CAST_BATTLE && selectedBattle != null -> "Toca objetivo para ${selectedBattle!!.title} (${selectedBattle!!.phCost} PH)"
                        activeAction == TacticalAction.PLACE_WALL && wallStartPt != null -> "Toca el punto final del Muro"
                        else -> "${hud.wavePhaseLabel} · 1 dot=${hud.swarmWeight}z · Edif. derr: ${hud.buildingsDestroyed}"
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CommandSurfaceElevated.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, AlliedCyan.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (inputMode == InputMode.PAINT) OrdnanceAmber else AlliedCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                BattleMinimap(
                    engine = engine,
                    frameTick = frameTick,
                    camCenterWorld = camCenterWorld,
                    camSpanWorld = camSpanWorld,
                    camSpanHeightWorld = camSpanHeightWorld,
                    onJumpToWorld = { jumpCameraToWorld(it) }
                )
            }

            AnimatedVisibility(visible = hud.statusNotice != null, enter = fadeIn(), exit = fadeOut()) {
                hud.statusNotice?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CommandSurfaceElevated.copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, OrdnanceAmber.copy(alpha = 0.7f)),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = OrdnanceAmber,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Dock inferior + Inspector de Edificio NV1-3
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val sel = hud.selectedInfo
            if (sel != null && hud.draftPointsCount == 0 && engine.draftCorridorPoints.isEmpty()) {
                BuildingUpgradeInspectorCard(
                    info = sel,
                    budget = hud.budget,
                    deckEquipment = loadout.equipmentDeck,
                    onAssignCard = { card ->
                        val b = engine.buildingRoles.findById(sel.id)
                        if (b != null && engine.deployEquipment(card, b.centerX, b.centerY)) {
                            audio.play(SfxEvent.BUILD_CONFIRM)
                        }
                        hud = engine.buildHudSnapshot()
                    },
                    onUpgrade = { bId ->
                        if (engine.upgradeBuilding(bId)) audio.play(SfxEvent.BUILD_CONFIRM)
                        hud = engine.buildHudSnapshot()
                    },
                    onRefund = {
                        engine.refundSelectedEntity()
                        hud = engine.buildHudSnapshot()
                    },
                    onClose = {
                        engine.selectAt(-9999f, -9999f)
                        hud = engine.buildHudSnapshot()
                    }
                )
            }

            BattleBottomBar(
                hud = hud,
                loadout = loadout,
                hasWater = sector.hasWater,
                dockMode = dockMode,
                activeAction = activeAction,
                selectedEquipment = selectedEquipment,
                selectedBattle = selectedBattle,
                viewMode = viewMode,
                inputMode = inputMode,
                draftCorridorCount = engine.draftCorridorPoints.size,
                onSelectDockMode = { modeIdx ->
                    dockMode = modeIdx
                    wallStartPt = null
                    when (modeIdx) {
                        0 -> {
                            activeAction = TacticalAction.DEPLOY_EQUIPMENT
                            if (selectedEquipment == null) selectedEquipment = loadout.equipmentDeck.firstOrNull()
                        }
                        1 -> {
                            activeAction = TacticalAction.CAST_BATTLE
                            if (selectedBattle == null) selectedBattle = loadout.battleDeck.firstOrNull()
                        }
                        else -> {
                            activeAction = TacticalAction.DRAW_SAFE_ZONE
                        }
                    }
                },
                onSelectEquipment = { card ->
                    if (activeAction == TacticalAction.DEPLOY_EQUIPMENT && selectedEquipment == card) {
                        selectedEquipment = null
                        activeAction = TacticalAction.NONE
                    } else {
                        selectedEquipment = card
                        activeAction = TacticalAction.DEPLOY_EQUIPMENT
                    }
                },
                onSelectBattle = { card ->
                    if (activeAction == TacticalAction.CAST_BATTLE && selectedBattle == card) {
                        selectedBattle = null
                        activeAction = TacticalAction.NONE
                    } else {
                        selectedBattle = card
                        activeAction = TacticalAction.CAST_BATTLE
                    }
                },
                onSelectPerimeterTool = { tool ->
                    wallStartPt = null
                    activeAction = if (activeAction == tool) TacticalAction.NONE else tool
                },
                onToggleViewMode = {
                    viewMode = if (viewMode == ViewMode.CLASSES) ViewMode.HEIGHT else ViewMode.CLASSES
                },
                onToggleInputMode = {
                    inputMode = if (inputMode == InputMode.CLICK) InputMode.PAINT else InputMode.CLICK
                },
                onStartWave = {
                    engine.startFirstOrNextWave()
                    audio.play(SfxEvent.ALARM_OUTBREAK)
                    hud = engine.buildHudSnapshot()
                },
                onUndoDraftZone = {
                    engine.undoLastDraftVertex()
                    hud = engine.buildHudSnapshot()
                },
                onClearDraftZone = {
                    engine.clearDraftZone()
                    hud = engine.buildHudSnapshot()
                },
                onCommitDraftZone = {
                    if (engine.commitDraftZone()) audio.play(SfxEvent.BUILD_CONFIRM)
                    hud = engine.buildHudSnapshot()
                },
                onUndoCorridor = {
                    if (engine.draftCorridorPoints.isNotEmpty()) {
                        engine.draftCorridorPoints.removeAt(engine.draftCorridorPoints.lastIndex)
                        hud = engine.buildHudSnapshot()
                    }
                },
                onClearCorridor = {
                    engine.draftCorridorPoints.clear()
                    hud = engine.buildHudSnapshot()
                },
                onCommitCorridor = {
                    if (engine.addCorridorPath(engine.draftCorridorPoints.toList())) {
                        engine.draftCorridorPoints.clear()
                        audio.play(SfxEvent.BUILD_CONFIRM)
                    }
                    hud = engine.buildHudSnapshot()
                },
                onRefundAllPlanning = {
                    engine.refundAllInPlanning()
                    hud = engine.buildHudSnapshot()
                }
            )
        }

        if (hud.phase == BattlePhase.PAUSED) {
            BattlePauseOverlay(
                sectorName = "${sector.name} (${mode.label} · ${difficulty.label})",
                effectiveTier = activeTier,
                settings = settings,
                onSelectTier = { tier ->
                    activeTier = tier
                    engine.setQualityTier(tier)
                    hud = engine.buildHudSnapshot()
                },
                onResume = {
                    engine.togglePause()
                    hud = engine.buildHudSnapshot()
                },
                onRestart = {
                    outcomeSaved = false
                    wallStartPt = null
                    engine.resetMatch()
                    hud = engine.buildHudSnapshot()
                },
                onExit = onExit
            )
        }

        val outcome = hud.outcome
        if ((hud.phase == BattlePhase.VICTORY || hud.phase == BattlePhase.DEFEAT) && outcome != null) {
            MissionOutcomeOverlay(
                outcome = outcome,
                onRetry = {
                    outcomeSaved = false
                    wallStartPt = null
                    engine.resetMatch()
                    hud = engine.buildHudSnapshot()
                },
                onExit = onExit
            )
        }
    }
}
