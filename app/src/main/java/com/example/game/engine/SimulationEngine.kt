package com.example.game.engine

import com.example.data.model.BattleCard
import com.example.data.model.BattlePhase
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.EquipmentCard
import com.example.data.model.GameMode
import com.example.data.model.HudSnapshot
import com.example.data.model.LoadoutConfig
import com.example.data.model.MatchRank
import com.example.data.model.MissionOutcome
import com.example.data.model.PerkCard
import com.example.data.model.QualityProfile
import com.example.data.model.SectorData
import com.example.data.model.SelectedEntityInfo
import com.example.data.model.UnitKillStat
import com.example.data.model.Vec2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Motor unificado Brote Cero v7.0:
 * Conecta Mazo de Cartas (16 Equipamiento $, 15 Batalla PH, 6 Ventajas), Zonas Seguras <= 29% (4 máx),
 * 700-1400 sobrevivientes visibles sin desaparecer, puentes destructibles, AC-130 (12 ráfagas seguras) y B-52.
 */
class SimulationEngine(
    val sector: SectorData,
    val mode: GameMode,
    val difficulty: DifficultyLevel,
    val loadout: LoadoutConfig = LoadoutConfig(),
    initialTier: EffectiveQualityTier = EffectiveQualityTier.MEDIUM
) : CombatCallbacks {

    val world = WorldMapSystem(sector)
    val safeZones = SafeZoneManager()
    val buildingRoles = BuildingRoleSystem(sector)
    val hazards = HazardAndBridgeSystem()
    val vehicles = VehicleAndAirSystem()
    val horde = HordeDirector(sector, mode, difficulty)
    val districts = DistrictCampaignSystem(sector)

    var qualityTier: EffectiveQualityTier = initialTier
        private set
    var qualityProfile: QualityProfile = QualityProfile.forTier(initialTier)
        private set

    val pool = EntityPool(capacity = 3650, worldSize = sector.worldSize)
    val tracers = ArrayList<TracerSegment>(180)
    val draftVertices = ArrayList<Vec2>(16)
    val draftCorridorPoints = ArrayList<Vec2>(24)

    var phase: BattlePhase = BattlePhase.PLANNING
        private set
    var budget: Int = (sector.startingBudget * difficulty.startingBudgetScale).toInt()
        private set
    var phPoints: Int = 2
        private set
    var phMaxEarned: Int = 2
        private set
    var speedMultiplier: Float = 1f
        private set
    var elapsedSeconds: Float = 0f
        private set

    var civiliansInitialCount: Int = 0
        private set
    var civiliansInfected: Int = 0
        private set
    var civiliansCollateral: Int = 0
        private set
    var zombiesKilledTotal: Int = 0
        private set

    var selectedBuildingId: Int = -1
        private set
    var selectedVehicleId: Int = -1
        private set
    var selectedStreetUnitId: Int = -1
        private set
    var selectedGateId: Int = -1
        private set

    var statusNotice: String? = null
        private set
    private var noticeTimer = 0f
    private var flowRebuildTimer = 0f
    private var rng = Random(sector.id.hashCode().toLong() + 991L)

    private val battleCooldowns = LinkedHashMap<BattleCard, Float>()
    private val battleUsesRemaining = LinkedHashMap<BattleCard, Int>()
    private val unitKillsMap = LinkedHashMap<String, Pair<Long, Int>>()

    private var previewCollateralCount = 0
    private var latestFps = 60
    private var missionOutcome: MissionOutcome? = null

    private val hpBonusScale: Float get() = if (loadout.hasPerk(PerkCard.REINFORCED_CONCRETE)) 1.35f else 1f
    private val fireScale: Float get() = if (loadout.hasPerk(PerkCard.HOTTER_FIRE)) 1.45f else 1f
    private val airDelayScale: Float get() = if (loadout.hasPerk(PerkCard.QUICK_DEPLOY)) 0.60f else 1f
    val maxSafeZonesLimit: Int get() = SafeZoneManager.BASE_MAX_ZONES + if (loadout.hasPerk(PerkCard.EXTRA_ZONES)) 1 else 0
    val maxCoverageRatioLimit: Float get() = SafeZoneManager.BASE_MAX_COVERAGE + if (loadout.hasPerk(PerkCard.EXTRA_ZONES)) 0.08f else 0f

    init {
        resetMatch()
    }

    fun resetMatch() {
        rng = Random(sector.id.hashCode().toLong() + System.nanoTime())
        pool.clear()
        safeZones.clear()
        hazards.clear()
        vehicles.clear()
        tracers.clear()
        draftVertices.clear()
        draftCorridorPoints.clear()
        horde.reset()
        districts.reset()

        val bridgeStartRatio = if (loadout.hasPerk(PerkCard.WEAK_BRIDGES)) 0.28f else 1f
        world.resetBridges(hpScale = if (loadout.hasPerk(PerkCard.WEAK_BRIDGES)) 1f else hpBonusScale, startRatio = bridgeStartRatio)
        buildingRoles.reset(hpScale = hpBonusScale)

        phase = BattlePhase.PLANNING
        budget = (sector.startingBudget * difficulty.startingBudgetScale).toInt()
        phPoints = 2
        phMaxEarned = 2
        speedMultiplier = 1f
        elapsedSeconds = 0f
        civiliansInfected = 0
        civiliansCollateral = 0
        zombiesKilledTotal = 0
        selectedBuildingId = -1
        selectedVehicleId = -1
        selectedStreetUnitId = -1
        selectedGateId = -1
        missionOutcome = null
        unitKillsMap.clear()

        battleCooldowns.clear()
        battleUsesRemaining.clear()
        for (card in BattleCard.entries) {
            battleCooldowns[card] = 0f
            battleUsesRemaining[card] = card.maxUsesPerMatch
        }

        // Zona inicial pequeña alrededor del punto sugerido para arrancar limpio
        val sc = sector.suggestedSafeCenter
        val r = 215f
        val initVerts = listOf(
            Vec2(sc.x - r, sc.y - r),
            Vec2(sc.x + r, sc.y - r),
            Vec2(sc.x + r, sc.y + r),
            Vec2(sc.x - r, sc.y + r)
        )
        safeZones.addPolygonZone(
            vertices = initVerts,
            enclosedBuildings = buildingRoles.countBuildingsInsidePolygon(initVerts),
            paidCost = 0,
            hpScale = hpBonusScale,
            addDefaultGate = true
        )
        buildingRoles.syncZoneCaptures(safeZones)

        // Sembrar 700-1400 sobrevivientes visibles físicos (~14% residentes dentro de la zona inicial, ~86% por la ciudad)
        val civTarget = sector.baseCivilians.coerceIn(700, qualityProfile.maxCivilians)
        val initialInZoneTarget = (civTarget * 0.14f).toInt().coerceAtLeast(80)
        var spawnedCivs = 0
        var zoneAttempts = 0
        while (spawnedCivs < initialInZoneTarget && zoneAttempts < initialInZoneTarget * 10) {
            zoneAttempts++
            val cx = (sc.x + (rng.nextFloat() - 0.5f) * 320f).coerceIn(80f, world.worldSize - 80f)
            val cy = (sc.y + (rng.nextFloat() - 0.5f) * 320f).coerceIn(80f, world.worldSize - 80f)
            if (!world.isWalkable(cx, cy) || !safeZones.isInsideAnySafeZone(cx, cy)) continue
            if (pool.spawn(EntityPool.STATE_CIVILIAN, cx, cy, 45f, maxAllowed = qualityProfile.maxAgents) != -1) {
                spawnedCivs++
            }
        }
        var attempts = 0
        while (spawnedCivs < civTarget && attempts < civTarget * 12) {
            attempts++
            val cx = (140f + rng.nextFloat() * (world.worldSize - 280f))
            val cy = (140f + rng.nextFloat() * (world.worldSize - 280f))
            if (!world.isWalkable(cx, cy)) continue
            if (safeZones.isInsideAnySafeZone(cx, cy)) continue
            if (pool.spawn(EntityPool.STATE_CIVILIAN, cx, cy, 45f, maxAllowed = qualityProfile.maxAgents) != -1) {
                spawnedCivs++
            }
        }
        civiliansInitialCount = spawnedCivs
        rebuildFlowTargets()
        showNotice("Planifica Zonas, Guarniciones y Minas · Pulsa LISTO cuando estés preparado", 5.5f)
    }

    fun startFirstOrNextWave() {
        when (phase) {
            BattlePhase.PLANNING -> {
                if (safeZones.zones.none { !it.fallen }) {
                    showNotice("Construye al menos 1 Zona Segura antes de iniciar", 3f)
                    return
                }
                draftVertices.clear()
                draftCorridorPoints.clear()
                horde.startWave(1)
                phase = BattlePhase.ACTIVE
                rebuildFlowTargets()
                showNotice("¡NIVEL 1/${horde.totalWaves} EN CURSO! Protege a tus sobrevivientes", 3.5f)
            }
            BattlePhase.INTERMISSION -> {
                draftVertices.clear()
                draftCorridorPoints.clear()
                val nextW = horde.currentWave + 1
                horde.startWave(nextW)
                phase = BattlePhase.ACTIVE
                rebuildFlowTargets()
                showNotice("¡NIVEL $nextW/${horde.totalWaves} DESATADO!", 3.5f)
            }
            else -> Unit
        }
    }

    fun setQualityTier(tier: EffectiveQualityTier) {
        qualityTier = tier
        qualityProfile = QualityProfile.forTier(tier)
    }

    fun reportFps(fps: Int) { latestFps = fps }

    fun setSpeedMultiplier(mult: Float) {
        speedMultiplier = when {
            mult <= 0.6f -> 0.5f
            mult <= 1.2f -> 1f
            mult <= 2.5f -> 2f
            else -> 4f
        }
    }

    fun togglePause() {
        phase = when (phase) {
            BattlePhase.ACTIVE -> BattlePhase.PAUSED
            BattlePhase.PAUSED -> BattlePhase.ACTIVE
            else -> phase
        }
    }

    fun addDraftVertex(wx: Float, wy: Float): Boolean {
        if (phase != BattlePhase.PLANNING && phase != BattlePhase.INTERMISSION) {
            showNotice("Solo puedes trazar zonas nuevas antes de iniciar el nivel", 2.4f)
            return false
        }
        val clamped = Vec2(wx.coerceIn(40f, world.worldSize - 40f), wy.coerceIn(40f, world.worldSize - 40f))
        if (draftVertices.size >= 3 && hypot(clamped.x - draftVertices[0].x, clamped.y - draftVertices[0].y) < 75f) {
            return commitDraftZone()
        }
        if (draftVertices.isEmpty() || hypot(clamped.x - draftVertices.last().x, clamped.y - draftVertices.last().y) >= 48f) {
            draftVertices.add(clamped)
            return true
        }
        return false
    }

    fun undoLastDraftVertex() {
        if (draftVertices.isNotEmpty()) draftVertices.removeAt(draftVertices.lastIndex)
    }

    fun clearDraftZone() { draftVertices.clear() }

    fun commitDraftZone(): Boolean {
        if (draftVertices.size < 3) return false
        if (safeZones.zones.count { !it.fallen } >= maxSafeZonesLimit) {
            showNotice("Límite de $maxSafeZonesLimit zonas seguras alcanzado", 2.6f)
            return false
        }
        if (!safeZones.isValidPolygon(draftVertices, world.worldSize)) {
            showNotice("Polígono inválido o muy pequeño", 2.4f)
            return false
        }
        val enclosed = buildingRoles.countBuildingsInsidePolygon(draftVertices)
        val cost = safeZones.calculateZoneCost(draftVertices, enclosed)
        if (!safeZones.canFitNewZone(draftVertices, world.worldSize, maxSafeZonesLimit, maxCoverageRatioLimit)) {
            showNotice("Supera el límite de cobertura (${(maxCoverageRatioLimit * 100).toInt()}%)", 2.8f)
            return false
        }
        if (budget < cost) {
            showNotice("Faltan $${cost - budget} para cerrar esta zona", 2.4f)
            return false
        }
        budget -= cost
        safeZones.addPolygonZone(draftVertices, enclosed, paidCost = cost, hpScale = hpBonusScale, addDefaultGate = true)
        draftVertices.clear()
        buildingRoles.syncZoneCaptures(safeZones)
        rebuildFlowTargets()
        showNotice("Zona segura creada (-$$cost)", 2.2f)
        return true
    }

    fun placeManualWallSegment(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        if (hypot(x2 - x1, y2 - y1) < 35f) return false
        if (budget < SafeZoneManager.MANUAL_WALL_COST) {
            showNotice("Necesitas $${SafeZoneManager.MANUAL_WALL_COST} para muro", 2f)
            return false
        }
        budget -= SafeZoneManager.MANUAL_WALL_COST
        safeZones.addManualWall(x1, y1, x2, y2, hpScale = hpBonusScale)
        showNotice("Muro táctico construido (-$${SafeZoneManager.MANUAL_WALL_COST})", 1.8f)
        return true
    }

    fun placeGateAt(wx: Float, wy: Float): Boolean {
        if (budget < SafeZoneManager.GATE_COST) {
            showNotice("Necesitas $${SafeZoneManager.GATE_COST} para abrir una puerta", 2f)
            return false
        }
        val gate = safeZones.placeGateNear(wx, wy, hpScale = hpBonusScale) ?: run {
            showNotice("Toca sobre un muro existente para abrir puerta", 2.2f)
            return false
        }
        budget -= SafeZoneManager.GATE_COST
        selectedGateId = gate.id
        showNotice("Puerta instalada (-$${SafeZoneManager.GATE_COST})", 2f)
        return true
    }

    fun addCorridorPath(points: List<Vec2>): Boolean {
        if (points.size < 2) return false
        safeZones.addCorridor(points)
        showNotice("Corredor de evacuación trazado", 2f)
        return true
    }

    fun addWaitPoint(wx: Float, wy: Float): Boolean {
        val pos = world.findNearestWalkable(wx, wy)
        safeZones.addWaitPoint(pos.x, pos.y)
        showNotice("Punto de Espera [E] colocado", 2f)
        return true
    }

    fun refundAllInPlanning(): Boolean {
        if (phase != BattlePhase.PLANNING && phase != BattlePhase.INTERMISSION) {
            showNotice("Solo puedes reembolsar todo en Planificación", 2.2f)
            return false
        }
        var total = safeZones.refundAllZonesAndWalls() + buildingRoles.refundAllAssignments()
        total += hazards.mines.sumOf { it.card.cost }
        total += hazards.streetUnits.sumOf { it.investedCost }
        hazards.mines.clear()
        hazards.streetUnits.clear()
        for (v in vehicles.vehicles) {
            total += when (v.kind) {
                VehicleKind.TANK -> EquipmentCard.TANK.cost
                VehicleKind.BATTLESHIP -> EquipmentCard.BATTLESHIP.cost
                else -> 0
            }
        }
        vehicles.vehicles.clear()
        budget += total
        selectedBuildingId = -1; selectedVehicleId = -1; selectedStreetUnitId = -1
        buildingRoles.syncZoneCaptures(safeZones)
        showNotice("Reembolso completo: +$$total disponibles", 2.8f)
        return true
    }

    fun deployEquipment(card: EquipmentCard, wx: Float, wy: Float): Boolean {
        if (phase == BattlePhase.VICTORY || phase == BattlePhase.DEFEAT) return false
        return if (card.isBuildingUnit) {
            val b = buildingRoles.findBuildingAt(wx, wy) ?: run {
                showNotice("Toca un edificio intacto para colocar ${card.title}", 2f)
                return false
            }
            if (b.assignedCard == card) {
                // Si ya tiene esta unidad en click directo, intentar mejorarla
                return upgradeBuilding(b.id)
            }
            if (b.assignedCard != null) {
                showNotice("Edificio ocupado por ${b.assignedCard?.title}", 2f)
                return false
            }
            val cost = b.placementCostFor(card)
            if (budget < cost) {
                showNotice("Faltan $${cost - budget} para ${card.title}", 2f)
                return false
            }
            budget -= cost
            buildingRoles.assignCard(b, card, cost, hpScale = hpBonusScale)
            selectedBuildingId = b.id; selectedVehicleId = -1; selectedStreetUnitId = -1
            showNotice("${card.title} NV1 desplegado (-$$cost)", 2f)
            true
        } else {
            if (budget < card.cost) {
                showNotice("Faltan $${card.cost - budget} para ${card.title}", 2f)
                return false
            }
            when {
                card.waterOnly -> {
                    val waterPt = world.findNearestNavigableWater(wx, wy) ?: run {
                        showNotice("${card.title} solo puede desplegarse en agua navegable", 2.2f)
                        return false
                    }
                    budget -= card.cost
                    val v = vehicles.spawnVehicle(VehicleKind.BATTLESHIP, waterPt.x, waterPt.y, hpScale = hpBonusScale)
                    selectedVehicleId = v.id; selectedBuildingId = -1; selectedStreetUnitId = -1
                    showNotice("${card.title} desplegado en río (-$${card.cost})", 2f)
                    true
                }
                card == EquipmentCard.TANK -> {
                    if (!world.isWalkable(wx, wy)) {
                        showNotice("Coloca el Tanque sobre calle o puente transitable", 2f)
                        return false
                    }
                    budget -= card.cost
                    val v = vehicles.spawnVehicle(VehicleKind.TANK, wx, wy, hpScale = hpBonusScale)
                    selectedVehicleId = v.id; selectedBuildingId = -1; selectedStreetUnitId = -1
                    showNotice("Tanque desplegado (-$${card.cost})", 2f)
                    true
                }
                card == EquipmentCard.MINEFIELD || card == EquipmentCard.CHEM_MINE -> {
                    if (!world.isWalkable(wx, wy)) return false
                    if (hazards.mines.any { hypot(it.x - wx, it.y - wy) < 36f }) return false
                    budget -= card.cost
                    hazards.addMine(card, wx, wy)
                    showNotice("${card.shortLabel} sembrada (-$${card.cost})", 1.4f)
                    true
                }
                else -> { // BARRIER / HOWITZER
                    if (!world.isWalkable(wx, wy)) {
                        showNotice("Coloca ${card.title} sobre una calle libre", 2f)
                        return false
                    }
                    budget -= card.cost
                    val su = hazards.addStreetUnit(card, wx, wy, hpScale = hpBonusScale)
                    selectedStreetUnitId = su.id; selectedBuildingId = -1; selectedVehicleId = -1
                    showNotice("${card.title} colocado (-$${card.cost})", 1.8f)
                    true
                }
            }
        }
    }

    fun upgradeBuilding(buildingId: Int): Boolean {
        val b = buildingRoles.findById(buildingId) ?: return false
        val card = b.assignedCard ?: return false
        if (b.upgradeLevel >= 3) {
            showNotice("${card.title} ya está en Nivel Máximo (NV3)", 2f)
            return false
        }
        val cost = b.nextUpgradeCost()
        if (budget < cost) {
            showNotice("Necesitas $$cost para mejorar a NV${b.upgradeLevel + 1}", 2f)
            return false
        }
        val desc = b.nextUpgradeDescription()
        budget -= cost
        buildingRoles.upgradeBuilding(b, cost, hpScale = hpBonusScale)
        showNotice(desc ?: "${card.title} mejorado a NV${b.upgradeLevel}", 2.6f)
        return true
    }

    fun refundSelectedEntity(): Boolean {
        if (selectedBuildingId != -1) {
            val b = buildingRoles.findById(selectedBuildingId) ?: return false
            val refund = buildingRoles.refundBuilding(b)
            if (refund > 0) {
                budget += refund
                showNotice("Edificio despejado (+$$refund)", 2f)
                return true
            }
        }
        if (selectedStreetUnitId != -1) {
            val u = hazards.streetUnits.firstOrNull { it.id == selectedStreetUnitId } ?: return false
            val refund = (u.investedCost * 0.75f).roundToInt()
            hazards.streetUnits.remove(u)
            budget += refund
            selectedStreetUnitId = -1
            showNotice("Unidad vendida (+$$refund)", 2f)
            return true
        }
        return false
    }

    fun castBattleAbility(card: BattleCard, wx: Float, wy: Float, dirX: Float = 1f, dirY: Float = 0f): Boolean {
        if (phase != BattlePhase.ACTIVE && phase != BattlePhase.PLANNING && phase != BattlePhase.INTERMISSION) return false
        if (phPoints < card.phCost) {
            showNotice("Necesitas ${card.phCost} PH para ${card.title}", 2.2f)
            return false
        }
        val uses = battleUsesRemaining[card] ?: 0
        if (uses <= 0) {
            showNotice("Sin cargas restantes de ${card.title} en esta ciudad", 2.2f)
            return false
        }
        val cd = battleCooldowns[card] ?: 0f
        if (cd > 0f) {
            showNotice("${card.title} recargando (${cd.toInt()}s)", 2f)
            return false
        }

        phPoints -= card.phCost
        battleUsesRemaining[card] = uses - 1
        battleCooldowns[card] = card.cooldownSec * airDelayScale

        val delay = card.arrivalDelaySec * airDelayScale
        if (delay > 0.25f) {
            hazards.addPendingCall(card, wx, wy, dirX, dirY, delay)
            showNotice("${card.title}: llega en ${String.format("%.1f", delay)}s", 2.4f)
            return true
        }
        executeBattleCardImmediate(card, wx, wy, dirX, dirY)
        return true
    }

    private fun executeBattleCardImmediate(card: BattleCard, wx: Float, wy: Float, dirX: Float, dirY: Float) {
        when (card) {
            BattleCard.PARATROOPERS -> {
                var dropped = 0
                for (k in 0 until 6) {
                    val ang = (k / 6f) * 6.2831855f
                    val p = world.findNearestWalkable(wx + cos(ang) * 48f, wy + sin(ang) * 48f)
                    if (pool.spawn(EntityPool.STATE_PARATROOPER, p.x, p.y, 130f, dropAlt = 110f, maxAllowed = qualityProfile.maxAgents) != -1) {
                        dropped++
                    }
                }
                showNotice("$dropped paracaidistas en tierra", 2f)
            }
            BattleCard.AIRSTRIKE_B52 -> {
                vehicles.launchAirMission(AirMissionKind.B52_CARPET, wx, wy, dirX, dirY, world.worldSize)
                showNotice("B-52 en aproximación · bombardeo en alfombra", 2.6f)
            }
            BattleCard.AC130_GUNSHIP -> {
                vehicles.launchAirMission(AirMissionKind.AC130_PASS, wx, wy, dirX, dirY, world.worldSize)
                showNotice("AC-130 abriendo fuego seguro (12 ráfagas)", 2.6f)
            }
            BattleCard.HELI_HUNTER -> {
                vehicles.launchHeliHunter(wx, wy)
                showNotice("Helicóptero cazador patrullando la ciudad", 2.4f)
            }
            BattleCard.GAS_BOMB -> {
                hazards.addGasCloud(wx, wy, card.radius, 18f, 34f)
                hazards.spawnExplosionVisual(wx, wy, card.radius * 0.7f, card.colorHex, qualityProfile.maxParticles)
                showNotice("Nube tóxica de Gas desplegada", 2f)
            }
            BattleCard.NAPALM_STRIKE -> {
                vehicles.launchAirMission(AirMissionKind.NAPALM_PASS, wx, wy, dirX, dirY, world.worldSize)
                showNotice("Franja incendiaria de Napalm", 2f)
            }
            BattleCard.CALL_TO_ARMS -> {
                var armed = 0
                pool.queryCivilians(wx, wy, card.radius) { cIdx ->
                    if (armed < 12 && pool.state[cIdx] == EntityPool.STATE_CIVILIAN) {
                        pool.state[cIdx] = EntityPool.STATE_POLICE
                        pool.hp[cIdx] = 95f
                        pool.ammo[cIdx] = 24f
                        pool.maxAmmo[cIdx] = 24f
                        armed++
                    }
                }
                showNotice("$armed civiles armados en defensa activa", 2.2f)
            }
            BattleCard.APC_ARMORED -> {
                val p = world.findNearestWalkable(wx, wy)
                val v = vehicles.spawnVehicle(VehicleKind.APC, p.x, p.y, hpScale = hpBonusScale)
                selectedVehicleId = v.id
                showNotice("Blindado APC (4 MG) desplegado", 2.2f)
            }
            BattleCard.CONTROLLED_DEMO -> {
                val br = world.findBridgeAt(wx, wy)
                if (br != null && !br.destroyed) {
                    world.destroyBridge(br)
                    rebuildFlowTargets()
                    onDetonateExplosion(br.x, br.y, 130f, 320f, card.title, card.colorHex, canDamageBuildings = false, leavesFire = false)
                    showNotice("Puente demolido · ruta terrestre cortada", 2.4f)
                } else {
                    onDetonateExplosion(wx, wy, card.radius, 520f, card.title, card.colorHex, canDamageBuildings = true, leavesFire = false)
                    showNotice("Demolición controlada detonada", 2f)
                }
            }
            BattleCard.RALLY -> {
                var boosted = 0
                for (b in buildingRoles.buildings) {
                    if (b.isOccupied && hypot(b.centerX - wx, b.centerY - wy) <= card.radius) {
                        b.rallyBuffTimer = 12f; boosted++
                    }
                }
                for (v in vehicles.vehicles) {
                    if (hypot(v.x - wx, v.y - wy) <= card.radius) { v.rallyBuffTimer = 12f; boosted++ }
                }
                for (u in hazards.streetUnits) {
                    if (hypot(u.x - wx, u.y - wy) <= card.radius) { u.rallyBuffTimer = 12f; boosted++ }
                }
                hazards.spawnExplosionVisual(wx, wy, card.radius * 0.45f, card.colorHex, qualityProfile.maxParticles)
                showNotice("¡Arenga! $boosted unidades con cadencia aumentada", 2.2f)
            }
            BattleCard.SEARCH_DESTROY -> {
                val b = buildingRoles.findBuildingAt(wx, wy)
                val sx = b?.centerX ?: wx
                val sy = b?.centerY ?: wy
                if (b != null && b.assignedCard == EquipmentCard.GARRISON) {
                    b.assignedCard = null
                }
                var sent = 0
                for (k in 0 until 5) {
                    val ang = (k / 5f) * 6.2831855f
                    val p = world.findNearestWalkable(sx + cos(ang) * 42f, sy + sin(ang) * 42f)
                    if (pool.spawn(EntityPool.STATE_POLICE, p.x, p.y, 110f, maxAllowed = qualityProfile.maxAgents) != -1) {
                        sent++
                    }
                }
                showNotice("Buscar y Destruir: $sent policías cazando", 2f)
            }
            BattleCard.SAFETY_BUS -> {
                val p = world.findNearestWalkable(wx, wy)
                val v = vehicles.spawnVehicle(VehicleKind.SAFETY_BUS, p.x, p.y, hpScale = hpBonusScale)
                selectedVehicleId = v.id
                showNotice("Autobús Seguro rescatando sobrevivientes", 2.2f)
            }
            BattleCard.CRUISE_MISSILE -> {
                onDetonateExplosion(wx, wy, card.radius, 740f, card.title, card.colorHex, canDamageBuildings = true, leavesFire = true)
                showNotice("¡Impacto de Misil de Crucero!", 2.2f)
            }
            BattleCard.THE_CURE -> {
                var cured = 0
                pool.queryZombies(wx, wy, card.radius) { zIdx ->
                    if (cured < 45 && EntityPool.isZombie(pool.state[zIdx]) &&
                        hypot(pool.x[zIdx] - wx, pool.y[zIdx] - wy) <= card.radius
                    ) {
                        pool.state[zIdx] = EntityPool.STATE_CIVILIAN
                        pool.hp[zIdx] = 50f
                        cured++
                    }
                }
                hazards.spawnExplosionVisual(wx, wy, card.radius * 0.65f, card.colorHex, qualityProfile.maxParticles)
                showNotice("La Cura salvó a $cured infectados (vuelven a ser civiles)", 2.6f)
            }
            BattleCard.THERMOBARIC_NUKE -> {
                onDetonateExplosion(wx, wy, card.radius, 1200f, card.title, card.colorHex, canDamageBuildings = true, leavesFire = true)
                showNotice("¡DETONACIÓN TERMOBÁRICA!", 2.8f)
            }
        }
    }

    fun selectAt(wx: Float, wy: Float) {
        selectedVehicleId = -1; selectedBuildingId = -1; selectedStreetUnitId = -1; selectedGateId = -1
        vehicles.selectVehicleAt(wx, wy)?.let { selectedVehicleId = it.id; return }
        hazards.selectStreetUnitAt(wx, wy)?.let { selectedStreetUnitId = it.id; return }
        buildingRoles.findBuildingAt(wx, wy)?.let { selectedBuildingId = it.id; return }
        safeZones.gates.firstOrNull { it.hp > 0f && hypot(it.x - wx, it.y - wy) < 42f }?.let { selectedGateId = it.id }
    }

    fun step(realDt: Float) {
        if (noticeTimer > 0f) {
            noticeTimer -= realDt
            if (noticeTimer <= 0f) statusNotice = null
        }
        for (card in BattleCard.entries) {
            val c = battleCooldowns[card] ?: 0f
            if (c > 0f) battleCooldowns[card] = max(0f, c - realDt)
        }
        if (phase != BattlePhase.ACTIVE) return

        val simDt = (realDt * speedMultiplier).coerceIn(0.001f, 0.14f)
        elapsedSeconds += simDt
        tracers.clear()

        flowRebuildTimer -= simDt
        if (flowRebuildTimer <= 0f || world.terrainDirty) {
            flowRebuildTimer = 1.6f
            rebuildFlowTargets()
        }

        pool.rebuildGrids()

        val aliveZombies = countAliveZombies()
        horde.stepSpawning(simDt, world, pool, qualityProfile, aliveZombies)

        val revealPts = ArrayList<Pair<Vec2, Float>>()
        for (z in safeZones.zones) if (!z.fallen) revealPts.add(Vec2(z.centerX, z.centerY) to 640f)
        for (b in buildingRoles.buildings) {
            if (b.isOccupied) {
                revealPts.add(Vec2(b.centerX, b.centerY) to b.effectiveRange())
            }
        }
        horde.updateFogDetection(simDt, pool, revealPts) {}

        AgentSteerAndCombat.stepBuildingWeapons(simDt, buildingRoles, safeZones, hazards, pool, hpBonusScale, this)
        AgentSteerAndCombat.stepStreetHowitzers(simDt, hazards, buildingRoles, pool)

        // Step flying projectiles
        val pIt = hazards.projectiles.iterator()
        while (pIt.hasNext()) {
            val pr = pIt.next()
            val d = hypot(pr.targetX - pr.startX, pr.targetY - pr.startY).coerceAtLeast(1f)
            pr.progress += (pr.speed * simDt) / d
            val t = pr.progress.coerceIn(0f, 1f)
            pr.x = pr.startX + (pr.targetX - pr.startX) * t
            pr.y = pr.startY + (pr.targetY - pr.startY) * t
            if (t >= 1f) {
                pIt.remove()
                onDetonateExplosion(
                    cx = pr.targetX, cy = pr.targetY,
                    radius = pr.blastRadius, dmg = pr.damage,
                    sourceLabel = pr.sourceLabel, sourceColor = pr.sourceColor,
                    canDamageBuildings = !pr.safeFriendly, leavesFire = pr.leavesFire,
                    buildingId = pr.sourceBuildingId, streetId = pr.sourceStreetUnitId
                )
            }
        }

        hazards.stepVisualsAndHazards(
            dt = simDt, pool = pool, fireScale = fireScale,
            onMineDetonate = { mine ->
                onDetonateExplosion(
                    cx = mine.x, cy = mine.y,
                    radius = mine.card.blastRadius,
                    dmg = mine.card.damage * (if (mine.card == EquipmentCard.CHEM_MINE) fireScale else 1f),
                    sourceLabel = mine.card.title, sourceColor = mine.card.colorHex,
                    canDamageBuildings = false, leavesFire = false
                )
                if (mine.card == EquipmentCard.CHEM_MINE) {
                    hazards.addGasCloud(mine.x, mine.y, 145f, 14f, 32f)
                }
            },
            onDamageZombie = { zIdx, dmg, label, col -> onDamageZombie(zIdx, dmg, label, col) },
            onPendingReady = { call -> executeBattleCardImmediate(call.card, call.x, call.y, call.dirX, call.dirY) }
        )

        vehicles.stepVehicles(
            dt = simDt, world = world, zones = safeZones, buildings = buildingRoles, pool = pool,
            onFireShell = { v, tx, ty, radius, dmg, safeFriendly ->
                val label = when (v.kind) {
                    VehicleKind.TANK -> EquipmentCard.TANK.title
                    VehicleKind.BATTLESHIP -> EquipmentCard.BATTLESHIP.title
                    else -> "Vehículo"
                }
                val col = if (v.kind == VehicleKind.BATTLESHIP) EquipmentCard.BATTLESHIP.colorHex else EquipmentCard.TANK.colorHex
                hazards.projectiles.add(
                    ProjectileVisual(
                        x = v.x, y = v.y, startX = v.x, startY = v.y,
                        targetX = tx, targetY = ty, speed = 640f,
                        damage = dmg, blastRadius = radius,
                        isExplosive = true, leavesFire = false, safeFriendly = safeFriendly,
                        sourceLabel = label, sourceColor = col, sourceVehicleId = v.id
                    )
                )
            },
            onApcShot = { v, zIdx ->
                onTracer(v.x, v.y, pool.x[zIdx], pool.y[zIdx], BattleCard.APC_ARMORED.colorHex)
                onDamageZombie(zIdx, 42f, BattleCard.APC_ARMORED.title, BattleCard.APC_ARMORED.colorHex)
                v.kills++
            },
            onCrushZombie = { zIdx, v ->
                onDamageZombie(zIdx, 360f, if (v.kind == VehicleKind.TANK) EquipmentCard.TANK.title else "Blindado", 0xFF69F0AE)
                v.kills++
            },
            onDropCiviliansInZone = { zx, zy, count ->
                var spawned = 0
                repeat(count) { k ->
                    val ang = (k / count.coerceAtLeast(1).toFloat()) * 6.2831855f
                    val px = (zx + cos(ang) * 44f).coerceIn(40f, world.worldSize - 40f)
                    val py = (zy + sin(ang) * 44f).coerceIn(40f, world.worldSize - 40f)
                    if (pool.spawn(EntityPool.STATE_CIVILIAN, px, py, 45f, maxAllowed = qualityProfile.maxAgents) != -1) {
                        spawned++
                    }
                }
                showNotice("Autobús dejó $spawned civiles a salvo dentro de la Zona Segura", 2.4f)
            }
        )

        vehicles.stepAir(
            dt = simDt, pool = pool,
            onHeliShot = { hx, hy, zIdx ->
                onTracer(hx, hy, pool.x[zIdx], pool.y[zIdx], BattleCard.HELI_HUNTER.colorHex)
                onDamageZombie(zIdx, 72f, BattleCard.HELI_HUNTER.title, BattleCard.HELI_HUNTER.colorHex)
            },
            onB52Bomb = { bx, by ->
                onDetonateExplosion(bx, by, 165f, 360f, BattleCard.AIRSTRIKE_B52.title, BattleCard.AIRSTRIKE_B52.colorHex, canDamageBuildings = true, leavesFire = true)
            },
            onAc130Shot = { sx, sy, tx, ty ->
                onTracer(sx, sy, tx, ty, BattleCard.AC130_GUNSHIP.colorHex)
                onDetonateExplosion(tx, ty, 130f, 380f, BattleCard.AC130_GUNSHIP.title, BattleCard.AC130_GUNSHIP.colorHex, canDamageBuildings = false, leavesFire = false)
            },
            onNapalmDrop = { nx, ny ->
                hazards.addFirePool(nx, ny, 125f, 16f, 52f)
                hazards.spawnExplosionVisual(nx, ny, 95f, BattleCard.NAPALM_STRIKE.colorHex, qualityProfile.maxParticles)
            },
            onSingleStrike = { m ->
                when (m.kind) {
                    AirMissionKind.GAS_DROP -> hazards.addGasCloud(m.targetX, m.targetY, 240f, 18f, 34f)
                    AirMissionKind.CRUISE_STRIKE -> onDetonateExplosion(m.targetX, m.targetY, 275f, 740f, BattleCard.CRUISE_MISSILE.title, BattleCard.CRUISE_MISSILE.colorHex, canDamageBuildings = true, leavesFire = true)
                    AirMissionKind.THERMOBARIC_STRIKE -> onDetonateExplosion(m.targetX, m.targetY, 540f, 1200f, BattleCard.THERMOBARIC_NUKE.title, BattleCard.THERMOBARIC_NUKE.colorHex, canDamageBuildings = true, leavesFire = true)
                    else -> Unit
                }
            }
        )

        AgentSteerAndCombat.stepAgents(simDt, world, safeZones, buildingRoles, hazards, pool, difficulty, rng, this)

        val fallen = safeZones.stepZoneCollapse(simDt, pool)
        if (fallen.isNotEmpty()) {
            buildingRoles.syncZoneCaptures(safeZones)
            showNotice("¡PERÍMETRO CAÍDO! Reorganiza defensas inmediatamente", 3f)
        }

        checkWaveAndMatchOutcome()
    }

    override fun onDamageZombie(zIdx: Int, dmg: Float, sourceLabel: String, sourceColor: Long, buildingId: Int, streetId: Int) {
        if (!EntityPool.isZombie(pool.state[zIdx])) return
        pool.hp[zIdx] -= dmg
        if (pool.hp[zIdx] <= 0f) {
            pool.despawn(zIdx)
            zombiesKilledTotal++
            horde.totalRealEliminated += horde.swarmWeight
            val cash = (3f * difficulty.killRewardScale).roundToInt().coerceAtLeast(1)
            budget += cash
            if (buildingId != -1) buildingRoles.findById(buildingId)?.let { it.kills++ }
            if (streetId != -1) hazards.streetUnits.firstOrNull { it.id == streetId }?.let { it.kills++ }
            val prev = unitKillsMap[sourceLabel]
            unitKillsMap[sourceLabel] = sourceColor to ((prev?.second ?: 0) + 1)
        }
    }

    override fun onDetonateExplosion(
        cx: Float, cy: Float, radius: Float, dmg: Float,
        sourceLabel: String, sourceColor: Long,
        canDamageBuildings: Boolean, leavesFire: Boolean,
        buildingId: Int, streetId: Int
    ) {
        hazards.spawnExplosionVisual(cx, cy, radius, sourceColor, qualityProfile.maxParticles)
        if (leavesFire) hazards.addFirePool(cx, cy, radius * 0.72f, 12f, 44f)

        pool.queryZombies(cx, cy, radius) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) {
                val d = hypot(pool.x[zIdx] - cx, pool.y[zIdx] - cy)
                if (d <= radius) {
                    val falloff = (1f - d / (radius * 1.15f)).coerceIn(0.35f, 1f)
                    onDamageZombie(zIdx, dmg * falloff, sourceLabel, sourceColor, buildingId, streetId)
                }
            }
        }

        if (canDamageBuildings) {
            val collapsed = buildingRoles.damageBuildingsInRadius(cx, cy, radius * 0.72f, dmg * 0.9f)
            if (collapsed.isNotEmpty()) {
                for (b in collapsed) world.destroyBuildingArea(b.points)
                rebuildFlowTargets()
            }
            val destroyedBridges = world.damageBridgesInRadius(cx, cy, radius * 0.7f, dmg * 0.85f)
            if (destroyedBridges.isNotEmpty()) rebuildFlowTargets()
        }
    }

    override fun onSpawnRailBeam(x1: Float, y1: Float, x2: Float, y2: Float, colorHex: Long) {
        hazards.addRailBeam(x1, y1, x2, y2, colorHex)
    }

    override fun onBuildingOverrun(b: OccupiedBuilding) {
        val oldCard = b.assignedCard
        b.assignedCard = null
        if (oldCard != null && loadout.hasPerk(PerkCard.EXPLODING_OFFICERS)) {
            onDetonateExplosion(b.centerX, b.centerY, 175f, 310f, "Oficiales Explosivos", 0xFFFF5252, canDamageBuildings = false, leavesFire = false)
        }
        showNotice("¡Puerta superada! ${oldCard?.title ?: "Edificio"} cayó ante la horda", 2.4f)
    }

    override fun onBarrierDestroyed(u: StreetUnit) {
        hazards.streetUnits.remove(u)
        showNotice("Barricada derribada", 1.8f)
    }

    override fun onCivilianInfected(x: Float, y: Float) {
        civiliansInfected++
        pool.spawn(EntityPool.STATE_ZOMBIE_RUNNER, x, y, 125f * difficulty.hpScale, maxAllowed = qualityProfile.maxAgents)
    }

    override fun onTracer(x1: Float, y1: Float, x2: Float, y2: Float, colorHex: Long) {
        if (tracers.size < 160 && qualityProfile.drawTracers) {
            tracers.add(TracerSegment(x1, y1, x2, y2, colorHex))
        }
    }

    private fun checkWaveAndMatchOutcome() {
        val aliveCivs = countAliveCivilians()
        val inBuses = vehicles.vehicles.sumOf { it.passengers }
        if (aliveCivs + inBuses == 0 && civiliansInitialCount > 0) {
            finishMatch(victory = false)
            return
        }
        if (safeZones.zones.isNotEmpty() && safeZones.zones.none { !it.fallen }) {
            val occupied = buildingRoles.buildings.count { it.isOccupied }
            if (occupied == 0 && vehicles.vehicles.isEmpty()) {
                finishMatch(victory = false)
                return
            }
        }

        val aliveZombies = countAliveZombies()
        if (horde.pendingCount() == 0 && aliveZombies == 0) {
            val completedAll = horde.beginIntermission()
            if (completedAll) {
                finishMatch(victory = true)
            } else {
                phPoints += 2
                phMaxEarned += 2
                val bonus = 240 + horde.currentWave * 90
                budget += bonus
                districts.markCurrentLiberatedAndUnlockNext()
                phase = BattlePhase.INTERMISSION
                showNotice("¡Nivel ${horde.currentWave} superado! +2 PH y +$$bonus · Prepara tu defensa", 4.5f)
            }
        }
    }

    private fun finishMatch(victory: Boolean) {
        phase = if (victory) BattlePhase.VICTORY else BattlePhase.DEFEAT
        val saved = countAliveCivilians() + vehicles.vehicles.sumOf { it.passengers }
        val ratio = if (civiliansInitialCount > 0) saved.toFloat() / civiliansInitialCount else 0f
        val rank = when {
            !victory -> MatchRank.F
            ratio >= 0.80f -> MatchRank.S
            ratio >= 0.58f -> MatchRank.A
            ratio >= 0.35f -> MatchRank.B
            else -> MatchRank.C
        }
        val score = ((saved * 12) + zombiesKilledTotal * 2 + (if (victory) 2500 else 0)).coerceAtLeast(0)
        missionOutcome = MissionOutcome(
            sectorId = sector.id,
            sectorName = sector.name,
            mode = mode,
            difficulty = difficulty,
            victory = victory,
            rank = rank,
            score = score,
            wavesCleared = horde.wavesCleared,
            zonesFallen = safeZones.zones.count { it.fallen },
            civiliansSaved = saved,
            civiliansTotal = civiliansInitialCount,
            civiliansInfected = civiliansInfected,
            civiliansCollateral = civiliansCollateral,
            zombiesEliminated = horde.totalRealEliminated,
            elapsedSeconds = elapsedSeconds.toInt(),
            usedQualityTier = qualityTier
        )
    }

    private fun rebuildFlowTargets() {
        val targets = ArrayList<Vec2>()
        for (z in safeZones.zones) if (!z.fallen) targets.add(Vec2(z.centerX, z.centerY))
        for (lm in districts.flowTargets()) targets.add(lm)
        if (targets.isEmpty()) targets.add(sector.suggestedSafeCenter)
        world.rebuildFlowFields(targets)
    }

    fun updatePreviewAt(wx: Float, wy: Float, radius: Float) {
        var hits = 0
        pool.queryCivilians(wx, wy, radius) { cIdx ->
            if (pool.state[cIdx] == EntityPool.STATE_CIVILIAN && hypot(pool.x[cIdx] - wx, pool.y[cIdx] - wy) <= radius) {
                hits++
            }
        }
        previewCollateralCount = hits
    }

    fun countAliveCivilians(): Int {
        var c = 0
        for (i in 0 until pool.highWaterMark) if (pool.state[i] == EntityPool.STATE_CIVILIAN) c++
        return c
    }

    fun countCiviliansInsideSafeZone(): Int {
        var c = 0
        for (i in 0 until pool.highWaterMark) {
            if (pool.state[i] == EntityPool.STATE_CIVILIAN && safeZones.isInsideAnySafeZone(pool.x[i], pool.y[i])) c++
        }
        return c
    }

    fun countAliveZombies(): Int {
        var c = 0
        for (i in 0 until pool.highWaterMark) if (EntityPool.isZombie(pool.state[i])) c++
        return c
    }

    fun showNotice(msg: String, duration: Float = 2.8f) {
        statusNotice = msg
        noticeTimer = duration
    }

    fun buildHudSnapshot(): HudSnapshot {
        var explosiveCnt = 0; var amphCnt = 0; var bruteCnt = 0; var zAlive = 0
        for (i in 0 until pool.highWaterMark) {
            when (pool.state[i]) {
                EntityPool.STATE_ZOMBIE_EXPLOSIVE -> { explosiveCnt++; zAlive++ }
                EntityPool.STATE_ZOMBIE_AMPHIBIOUS -> { amphCnt++; zAlive++ }
                EntityPool.STATE_ZOMBIE_BRUTE -> { bruteCnt++; zAlive++ }
                EntityPool.STATE_ZOMBIE, EntityPool.STATE_ZOMBIE_RUNNER -> zAlive++
            }
        }
        val aliveCiv = countAliveCivilians()
        val inSafe = countCiviliansInsideSafeZone()
        val inBus = vehicles.vehicles.sumOf { it.passengers }
        val cov = safeZones.activeCoverageRatio(world.worldSize) * 100f
        val maxCov = maxCoverageRatioLimit * 100f
        val draftArea = if (draftVertices.size >= 3) safeZones.calculatePolygonArea(draftVertices) else 0f
        val draftCov = (draftArea / (world.worldSize * world.worldSize).coerceAtLeast(1f)) * 100f
        val draftEnclosed = if (draftVertices.size >= 3) buildingRoles.countBuildingsInsidePolygon(draftVertices) else 0
        val draftCost = if (draftVertices.size >= 3) safeZones.calculateZoneCost(draftVertices, draftEnclosed) else 0
        val draftValid = draftVertices.size >= 3 &&
            safeZones.canFitNewZone(draftVertices, world.worldSize, maxSafeZonesLimit, maxCoverageRatioLimit) &&
            budget >= draftCost

        val outOfAmmo = buildingRoles.buildings.count {
            it.isOccupied && (it.assignedCard?.maxAmmo ?: 0) > 0 && it.ammo < 1f
        }

        val unitStats = unitKillsMap.entries
            .sortedByDescending { it.value.second }
            .take(8)
            .map { UnitKillStat(it.key, it.value.first, it.value.second) }

        return HudSnapshot(
            phase = phase,
            mode = mode,
            difficulty = difficulty,
            currentDistrict = districts.currentDistrict,
            totalDistricts = districts.totalDistricts,
            currentDistrictName = districts.currentDistrictObjective()?.name ?: sector.name,
            currentWave = horde.currentWave,
            totalWaves = horde.totalWaves,
            waveProgress = horde.waveProgress(),
            wavePhaseLabel = horde.wavePhaseLabel(),
            budget = budget,
            phPoints = phPoints,
            phMaxEarned = phMaxEarned,
            cityPopulation = sector.realPopulation,
            hordeTargetTotal = horde.totalCityHordeTarget,
            hordeRemainingTotal = horde.remainingRealZombies(),
            swarmWeight = horde.swarmWeight,
            civiliansAlive = aliveCiv + inBus,
            civiliansSafeInZone = inSafe,
            civiliansInBuses = inBus,
            civiliansTotal = civiliansInitialCount.coerceAtLeast(1),
            civiliansInfected = civiliansInfected,
            civiliansCollateral = civiliansCollateral,
            zombiesActive = zAlive,
            zombiesExplosiveActive = explosiveCnt,
            zombiesAmphibiousActive = amphCnt,
            zombiesBruteActive = bruteCnt,
            zombiesTotalWave = horde.totalScheduledDots,
            zombiesKilledWave = zombiesKilledTotal,
            zombiesEliminated = horde.totalRealEliminated,
            safeZonesActive = safeZones.zones.count { !it.fallen },
            maxSafeZones = maxSafeZonesLimit,
            safeZonesFallen = safeZones.zones.count { it.fallen },
            coveragePercent = cov,
            maxCoveragePercent = maxCov,
            buildingsDestroyed = buildingRoles.destroyedCount(),
            bridgesIntact = world.bridges.count { !it.destroyed },
            bridgesTotal = world.bridges.size,
            corridorsCount = safeZones.corridors.size,
            waitPointsCount = safeZones.waitPoints.size,
            outOfAmmoCount = outOfAmmo,
            gatesTotalCount = safeZones.gates.count { it.hp > 0f },
            elapsedSeconds = elapsedSeconds.toInt(),
            speedMultiplier = speedMultiplier,
            battleCooldowns = battleCooldowns.toMap(),
            battleUsesRemaining = battleUsesRemaining.toMap(),
            unitKills = unitStats,
            fps = latestFps,
            effectiveTier = qualityTier,
            statusNotice = statusNotice,
            selectedInfo = buildSelectedInfo(),
            outcome = missionOutcome,
            previewCollateralCount = previewCollateralCount,
            draftPointsCount = draftVertices.size,
            draftBuildingsCount = draftEnclosed,
            draftZoneCost = draftCost,
            draftCoveragePercent = draftCov,
            draftZoneValid = draftValid
        )
    }

    private fun buildSelectedInfo(): SelectedEntityInfo? {
        if (selectedBuildingId != -1) {
            val b = buildingRoles.findById(selectedBuildingId) ?: return null
            val card = b.assignedCard
            return SelectedEntityInfo(
                isBuilding = true,
                id = b.id,
                title = card?.title ?: "Edificio (${b.heightLevel} pisos)",
                subtitle = if (card != null) {
                    val ammoTxt = if (b.maxAmmo > 0f) " · Mun ${b.ammo.toInt()}/${b.maxAmmo.toInt()}" else ""
                    val noResup = if (!b.canResupply) " · SIN RECARGA" else ""
                    "NV${b.upgradeLevel} · ${b.kills} bajas$ammoTxt$noResup"
                } else {
                    "Altura ${b.heightLevel} · Toca carta de edificio para asignar ($${b.garrisonCost()} Guarn.)"
                },
                hpRatio = (b.hp / b.maxHp).coerceIn(0f, 1f),
                ammoRatio = if (b.maxAmmo > 0f) (b.ammo / b.maxAmmo).coerceIn(0f, 1f) else 1f,
                kills = b.kills,
                sellRefund = if (card != null) (b.investedCost * 0.75f).roundToInt() else 0,
                buildingCaptured = b.isCaptured,
                buildingDestroyed = b.isDestroyed,
                assignedCard = card,
                upgradeLevel = b.upgradeLevel,
                nextUpgradeCost = b.nextUpgradeCost(),
                nextUpgradeLabel = b.nextUpgradeDescription(),
                heightLevel = b.heightLevel,
                doorBreached = b.doorBreached,
                doorHpRatio = (b.doorHp / b.doorMaxHp).coerceIn(0f, 1f),
                canResupply = b.canResupply
            )
        }
        if (selectedVehicleId != -1) {
            val v = vehicles.vehicles.firstOrNull { it.id == selectedVehicleId } ?: return null
            val title = when (v.kind) {
                VehicleKind.SAFETY_BUS -> "Autobús Seguro"
                VehicleKind.TANK -> "Tanque Móvil"
                VehicleKind.BATTLESHIP -> "Acorazado Naval"
                VehicleKind.APC -> "Blindado APC"
            }
            return SelectedEntityInfo(
                isVehicle = true,
                id = v.id,
                title = title,
                subtitle = if (v.kind == VehicleKind.SAFETY_BUS) "Pasajeros: ${v.passengers}/${v.maxPassengers}" else "${v.kills} bajas · Mun ${v.ammo.toInt()}/${v.maxAmmo.toInt()}",
                hpRatio = (v.hp / v.maxHp).coerceIn(0f, 1f),
                ammoRatio = if (v.maxAmmo > 0f) (v.ammo / v.maxAmmo).coerceIn(0f, 1f) else 1f,
                kills = v.kills
            )
        }
        if (selectedStreetUnitId != -1) {
            val u = hazards.streetUnits.firstOrNull { it.id == selectedStreetUnitId } ?: return null
            return SelectedEntityInfo(
                id = u.id,
                title = u.card.title,
                subtitle = "${u.kills} bajas",
                hpRatio = (u.hp / u.maxHp).coerceIn(0f, 1f),
                ammoRatio = if (u.maxAmmo > 0f) (u.ammo / u.maxAmmo).coerceIn(0f, 1f) else 1f,
                kills = u.kills,
                sellRefund = (u.investedCost * 0.75f).roundToInt()
            )
        }
        return null
    }

    internal fun forceClearWaveForTest() {
        horde.clearPendingForWaveCheck()
        for (i in 0 until pool.highWaterMark) {
            if (EntityPool.isZombie(pool.state[i])) pool.despawn(i)
        }
        checkWaveAndMatchOutcome()
    }
}
