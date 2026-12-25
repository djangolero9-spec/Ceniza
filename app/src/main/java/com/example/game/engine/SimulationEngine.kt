package com.example.game.engine

import com.example.data.model.BattlePhase
import com.example.data.model.BuildingRole
import com.example.data.model.DifficultyLevel
import com.example.data.model.EffectiveQualityTier
import com.example.data.model.ForceType
import com.example.data.model.GameMode
import com.example.data.model.HudSnapshot
import com.example.data.model.MatchRank
import com.example.data.model.MissionOutcome
import com.example.data.model.QualityProfile
import com.example.data.model.SectorData
import com.example.data.model.SelectedEntityInfo
import com.example.data.model.StructureType
import com.example.data.model.TroopType
import com.example.data.model.Vec2
import com.example.game.audio.SfxEvent
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class PlacedStructure(
    val id: Int,
    val type: StructureType,
    var x: Float,
    var y: Float,
    var hp: Float,
    val maxHp: Float,
    var ammo: Float = when (type) {
        StructureType.TURRET -> 60f
        StructureType.MORTAR -> 12f
        StructureType.HOWITZER -> 8f
        StructureType.BARRIER -> 0f
    },
    val maxAmmo: Float = when (type) {
        StructureType.TURRET -> 60f
        StructureType.MORTAR -> 12f
        StructureType.HOWITZER -> 8f
        StructureType.BARRIER -> 0f
    },
    var cooldown: Float = 0f,
    var aimAngle: Float = 0f,
    var kills: Int = 0
)

class RooftopUnit(
    val id: Int,
    val buildingId: Int,
    val isSniper: Boolean,
    val isSoldier: Boolean = false,
    var x: Float,
    var y: Float,
    var ammo: Float = if (isSniper) 16f else if (isSoldier) 26f else 18f,
    val maxAmmo: Float = if (isSniper) 16f else if (isSoldier) 26f else 18f,
    var cooldown: Float = 0f,
    var aimAngle: Float = 0f,
    var kills: Int = 0
)

class TracerFx(var active: Boolean = false, var x1: Float = 0f, var y1: Float = 0f, var x2: Float = 0f, var y2: Float = 0f, var life: Float = 0f, var maxLife: Float = 0.14f, var heavy: Boolean = false)
class ShellFx(var active: Boolean = false, var sx: Float = 0f, var sy: Float = 0f, var tx: Float = 0f, var ty: Float = 0f, var progress: Float = 0f, var duration: Float = 0.9f, var radius: Float = 125f, var damage: Float = 190f, var isAirstrike: Boolean = false, var structuralDmg: Float = 160f)
class ShockwaveFx(var active: Boolean = false, var x: Float = 0f, var y: Float = 0f, var maxRadius: Float = 150f, var progress: Float = 0f, var colorType: Int = 0)
class ParticleFx(var active: Boolean = false, var x: Float = 0f, var y: Float = 0f, var vx: Float = 0f, var vy: Float = 0f, var life: Float = 0f, var maxLife: Float = 0.4f, var size: Float = 4f, var colorType: Int = 0)

/**
 * Orquestador táctico v4.0:
 * - Escala poblacional real 1:10 (Campaña Colombia y ciudades mundiales OSM).
 * - Doble Flow Field Dijkstra (terrestre + anfibio para zombis morados).
 * - Edificios reales destructibles (escombros + apertura de atajos + pérdida de rol/azoteas).
 * - Cuartel habilita soldados en azotea; Refugio almacena civiles; Radio y Suministros ampliados.
 * - Puertas pasivas de un solo sentido; Autobús rutero rápido; Obús y Bombardeo de Saturación.
 */
class SimulationEngine(
    val sector: SectorData,
    val mode: GameMode,
    val difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
    initialTier: EffectiveQualityTier
) {
    var profile: QualityProfile = QualityProfile.forTier(initialTier)
        private set

    val world = WorldMapSystem(sector)
    val safeZones = SafeZoneManager()
    val buildingRoles = BuildingRoleSystem(sector)
    val districts = DistrictCampaignSystem(sector)
    val pool = EntityPool(capacity = 2400, worldSize = sector.worldSize)
    val vehiclesAir = VehicleAndAirSystem()
    val horde = HordeDirector(sector, mode, difficulty)

    val structures = ArrayList<PlacedStructure>(80)
    val rooftopUnits = ArrayList<RooftopUnit>(72)
    private var nextStructId = 1
    private var nextRoofId = 1

    val tracers = Array(96) { TracerFx() }
    private var tracerCursor = 0
    val shells = Array(40) { ShellFx() }
    val shockwaves = Array(24) { ShockwaveFx() }
    private var shockCursor = 0
    val particles = Array(260) { ParticleFx() }
    private var particleCursor = 0

    var phase: BattlePhase = BattlePhase.PLANNING
        private set
    var budget: Int = computeStartingBudget()
        private set
    var speedMultiplier: Int = 1 // 1, 2, 3
    var simTimeSec: Float = 0f
        private set

    val forceCooldowns = HashMap<ForceType, Float>()
    val troopCooldowns = HashMap<TroopType, Float>()

    private var flowRefreshTimer = 0f
    private var totalCivilians = 0
    private var evacuatedCount = 0
    private var infectedCount = 0
    private var collateralCount = 0
    private var zombiesKilledDots = 0
    private var zombiesKilledWaveDots = 0
    private var aliveCivilians = 0
    private var aliveZombies = 0
    private var aliveAmphibious = 0

    var selectedStructureId: Int? = null
    var selectedGateId: Int? = null
    var selectedVehicleId: Int? = null
    var selectedBuildingId: Int? = null

    var fpsEstimate: Int = 60
        private set
    private var statusNotice: String? = null
    private var noticeTimer = 0f
    private var rng = Random(sector.id.hashCode().toLong() + 4040L)

    var lastOutcome: MissionOutcome? = null
        private set
    var onSfx: ((SfxEvent) -> Unit)? = null
    var onCameraFocus: ((Vec2) -> Unit)? = null

    private val cityScale = sector.cityScaleFactor

    init {
        reset()
    }

    private fun computeStartingBudget(): Int =
        (sector.startingBudget * difficulty.startingBudgetScale).toInt().coerceAtLeast(1400)

    private fun rewardPerDot(): Int =
        ((4f + (cityScale - 1f) * 1.4f) * difficulty.killRewardScale).toInt().coerceIn(3, 12)

    fun applyQualityTier(tier: EffectiveQualityTier) {
        if (profile.tier == tier) return
        profile = QualityProfile.forTier(tier)
    }

    fun reportFps(fps: Int, allowAutoDegrade: Boolean): EffectiveQualityTier? {
        fpsEstimate = fps
        if (!allowAutoDegrade || phase != BattlePhase.ACTIVE) return null
        return when {
            profile.tier == EffectiveQualityTier.HIGH && fps in 5..35 -> {
                profile = QualityProfile.forTier(EffectiveQualityTier.MEDIUM)
                showNotice("Auto-ajuste: modo MEDIO para fluidez")
                EffectiveQualityTier.MEDIUM
            }
            profile.tier == EffectiveQualityTier.MEDIUM && fps in 5..20 -> {
                profile = QualityProfile.forTier(EffectiveQualityTier.LOW)
                showNotice("Auto-ajuste: modo BAJO para estabilidad")
                EffectiveQualityTier.LOW
            }
            else -> null
        }
    }

    fun showNotice(msg: String, duration: Float = 2.6f) {
        statusNotice = msg
        noticeTimer = duration
    }

    fun reset() {
        rng = Random(sector.id.hashCode().toLong() + System.nanoTime())
        pool.clear()
        safeZones.clear()
        buildingRoles.reset()
        districts.reset()
        vehiclesAir.clear()
        horde.reset()
        structures.clear()
        rooftopUnits.clear()
        tracers.forEach { it.active = false }
        shells.forEach { it.active = false }
        shockwaves.forEach { it.active = false }
        particles.forEach { it.active = false }
        forceCooldowns.clear()
        troopCooldowns.clear()
        clearSelection()

        phase = BattlePhase.PLANNING
        budget = computeStartingBudget()
        speedMultiplier = 1
        simTimeSec = 0f
        evacuatedCount = 0
        infectedCount = 0
        collateralCount = 0
        zombiesKilledDots = 0
        zombiesKilledWaveDots = 0
        lastOutcome = null
        statusNotice = null
        noticeTimer = 0f
        flowRefreshTimer = 0f

        rebuildFlow()

        val desiredCivs = min(sector.baseCivilians, profile.maxCivilians)
        var spawned = 0
        var attempts = 0
        while (spawned < desiredCivs && attempts < desiredCivs * 12) {
            attempts++
            val rx = 180f + rng.nextFloat() * (sector.worldSize - 360f)
            val ry = 180f + rng.nextFloat() * (sector.worldSize - 360f)
            if (!world.isWalkable(rx, ry)) continue
            if (pool.spawn(EntityPool.STATE_CIVILIAN, rx, ry, 100f, maxAllowed = profile.maxAgents) != -1) {
                spawned++
            }
        }
        totalCivilians = spawned
        recount()
    }

    fun clearSelection() {
        selectedStructureId = null
        selectedGateId = null
        selectedVehicleId = null
        selectedBuildingId = null
    }

    private fun rebuildFlow() {
        val targets = ArrayList<Vec2>()
        for (z in safeZones.zones) if (!z.fallen) targets.add(Vec2(z.centerX, z.centerY))
        for (b in buildingRoles.buildings) {
            if (b.isFunctional && b.role == BuildingRole.SHELTER) targets.add(Vec2(b.centerX, b.centerY))
        }
        if (targets.isEmpty()) targets.addAll(districts.flowTargets())
        if (targets.isEmpty()) targets.add(sector.suggestedSafeCenter)
        world.rebuildFlowFields(targets)
    }

    fun closePolygonSafeZone(vertices: List<Vec2>): Boolean {
        if (vertices.size < 3) {
            showNotice("Marca al menos 3 puntos para cerrar la zona", 2.2f)
            return false
        }
        if (!safeZones.isValidPolygon(vertices, sector.worldSize)) {
            showNotice("Polígono inválido (muy pequeño o fuera del mapa)", 2.2f)
            return false
        }
        val enclosed = buildingRoles.countBuildingsInsidePolygon(vertices)
        val cost = safeZones.calculateZoneCost(vertices, enclosed)
        if (budget < cost) {
            showNotice("Faltan $${cost - budget} (Perímetro + $enclosed edif. = $$cost)", 2.6f)
            return false
        }
        budget -= cost
        safeZones.addPolygonZone(vertices, enclosedBuildings = enclosed, addDefaultGate = true)
        buildingRoles.syncZoneCaptures(safeZones)
        rebuildFlow()
        showNotice("Zona segura cerrada: $enclosed edif. listos (-$$cost)", 2.4f)
        onSfx?.invoke(SfxEvent.BUILD_CONFIRM)
        return true
    }

    fun assignBuildingRole(buildingId: Int, role: BuildingRole): Boolean {
        val b = buildingRoles.findById(buildingId) ?: return false
        if (b.isDestroyed) {
            showNotice("Edificio destruido: escombros", 2.0f)
            return false
        }
        if (!b.isCaptured) {
            showNotice("Encierra este edificio en una zona segura primero", 2.4f)
            return false
        }
        if (b.role == role) return true
        val existingCount = buildingRoles.buildings.count { it.role == role && role != BuildingRole.NONE }
        val scaledCost = if (role == BuildingRole.NONE) 0 else role.cost + existingCount * 20
        if (role != BuildingRole.NONE && budget < scaledCost) {
            showNotice("Necesitas $$scaledCost para ${role.label}", 2.0f)
            return false
        }
        if (role == BuildingRole.NONE) {
            val refund = (b.role.cost * 0.5f).toInt()
            budget += refund
            for (i in 0 until pool.highWaterMark) {
                if (pool.homeId[i] == -b.id && EntityPool.isFriendly(pool.state[i])) pool.despawn(i)
            }
            b.role = BuildingRole.NONE
            showNotice("Rol liberado (+$$refund)", 1.6f)
            return true
        }
        budget -= scaledCost
        b.role = role
        b.maxHp = role.maxHp
        b.hp = role.maxHp
        b.doorHp = b.doorMaxHp
        b.doorBreached = false
        b.timer = 0f
        when (role) {
            BuildingRole.SHELTER -> showNotice("Refugio Civil activo · capacidad ${b.shelterCapacity} civiles", 2.4f)
            BuildingRole.RADIO_TOWER -> {
                onSfx?.invoke(SfxEvent.RADIO_PING)
                showNotice("Torre de Radio activa · atrae civiles en su anillo", 2.4f)
            }
            BuildingRole.SUPPLY_DEPOT -> {
                onSfx?.invoke(SfxEvent.BUILD_CONFIRM)
                showNotice("Depósito de Suministros activo · recarga munición y genera $", 2.6f)
            }
            else -> Unit
        }
        spawnShockwave(b.centerX, b.centerY, if (role == BuildingRole.RADIO_TOWER) 320f else 150f, 3)
        rebuildFlow()
        return true
    }

    fun placeGate(x: Float, y: Float): Boolean {
        if (budget < SafeZoneManager.GATE_COST) {
            showNotice("Necesitas $${SafeZoneManager.GATE_COST} para una puerta", 2.0f)
            return false
        }
        val gate = safeZones.placeGateNear(x, y)
        if (gate == null) {
            showNotice("Toca un borde de muro de una zona segura activa", 2.0f)
            return false
        }
        budget -= SafeZoneManager.GATE_COST
        showNotice("Puerta pasiva instalada (civiles pasan libres)", 2.0f)
        onSfx?.invoke(SfxEvent.GATE_TOGGLE)
        return true
    }

    fun deployTroop(type: TroopType, x: Float, y: Float): Boolean {
        if (type.requiresActive && phase != BattlePhase.ACTIVE) {
            showNotice("Inicia el asedio para lanzar ${type.label}", 2.0f)
            return false
        }
        val cd = troopCooldowns[type] ?: 0f
        if (cd > 0f) {
            showNotice("En recarga (${cd.toInt()}s)", 1.5f)
            return false
        }
        if (budget < type.cost) {
            showNotice("Necesitas $${type.cost}", 1.8f)
            return false
        }

        val roofBldg = buildingRoles.findBuildingAt(x, y)
        when (type) {
            TroopType.PARATROOPERS -> {
                vehiclesAir.launchAirMission(AirMissionKind.PARATROOPERS, x, y, sector.worldSize)
                showNotice("Avión de paracaidistas en ruta")
                onSfx?.invoke(SfxEvent.PARATROOP_DROP)
            }
            TroopType.ROOFTOP_SNIPER -> {
                if (!world.canPlaceRooftop(x, y) || roofBldg == null) {
                    showNotice("El Francotirador va sobre un edificio sano", 2.2f)
                    return false
                }
                rooftopUnits.add(RooftopUnit(nextRoofId++, buildingId = roofBldg.id, isSniper = true, x = x, y = y))
                onSfx?.invoke(SfxEvent.BUILD_CONFIRM)
                showNotice("Francotirador apostado en azotea")
            }
            TroopType.POLICE -> {
                if (world.canPlaceRooftop(x, y) && roofBldg != null) {
                    rooftopUnits.add(RooftopUnit(nextRoofId++, buildingId = roofBldg.id, isSniper = false, x = x, y = y))
                    showNotice("Policía en azotea desplegado")
                } else if (world.canPlaceGround(x, y)) {
                    pool.spawn(EntityPool.STATE_POLICE, x, y, 130f, maxAllowed = profile.maxAgents)
                    showNotice("Policía desplegado en calle")
                } else {
                    showNotice("No se puede desplegar en agua", 1.8f)
                    return false
                }
                onSfx?.invoke(SfxEvent.BUILD_CONFIRM)
            }
            TroopType.SOLDIER -> {
                if (world.canPlaceRooftop(x, y) && roofBldg != null) {
                    rooftopUnits.add(RooftopUnit(nextRoofId++, buildingId = roofBldg.id, isSniper = false, isSoldier = true, x = x, y = y))
                    showNotice("Soldado desplegado en azotea (defiende puerta)")
                } else if (world.canPlaceGround(x, y)) {
                    pool.spawn(EntityPool.STATE_SOLDIER, x, y, 175f, maxAllowed = profile.maxAgents)
                    showNotice("Soldado desplegado en calle")
                } else {
                    showNotice("No se puede desplegar en agua", 1.8f)
                    return false
                }
                onSfx?.invoke(SfxEvent.BUILD_CONFIRM)
            }
        }
        budget -= type.cost
        if (type.cooldownSec > 0f) troopCooldowns[type] = type.cooldownSec
        return true
    }

    fun placeStructure(type: StructureType, x: Float, y: Float): Boolean {
        if (budget < type.cost) {
            showNotice("Presupuesto insuficiente ($$budget / $${type.cost})", 1.8f)
            return false
        }
        if (!world.canPlaceGround(x, y)) {
            showNotice("Las defensas van en calles/plazas (toca edificios para roles)", 2.2f)
            return false
        }
        if (structures.any { hypot(it.x - x, it.y - y) < 36f }) {
            showNotice("Demasiado cerca de otra defensa", 1.6f)
            return false
        }
        val s = PlacedStructure(nextStructId++, type, x, y, type.maxHp, type.maxHp)
        structures.add(s)
        budget -= type.cost
        clearSelection()
        selectedStructureId = s.id
        spawnShockwave(x, y, 75f, 3)
        onSfx?.invoke(SfxEvent.BUILD_CONFIRM)
        return true
    }

    fun deployForce(force: ForceType, x: Float, y: Float): Boolean {
        if (force.requiresActive && phase != BattlePhase.ACTIVE) {
            showNotice("Inicia el asedio para usar ${force.label}", 2.0f)
            return false
        }
        val cd = forceCooldowns[force] ?: 0f
        if (cd > 0f) {
            showNotice("En recarga (${cd.toInt()}s)", 1.5f)
            return false
        }
        if (budget < force.cost) {
            showNotice("Necesitas $${force.cost}", 1.8f)
            return false
        }
        when (force) {
            ForceType.EVAC_BUS -> {
                if (!world.canPlaceGround(x, y)) {
                    showNotice("El autobús solo puede desplegarse en calles", 2.0f)
                    return false
                }
                val v = vehiclesAir.spawnVehicle(VehicleKind.EVAC_BUS, x, y)
                clearSelection(); selectedVehicleId = v.id
                showNotice("Autobús de evacuación activo (cap. 30)")
                onSfx?.invoke(SfxEvent.BUILD_CONFIRM)
            }
            ForceType.TANK -> {
                if (!world.canPlaceGround(x, y)) {
                    showNotice("El tanque solo puede desplegarse en calle", 2.0f)
                    return false
                }
                val v = vehiclesAir.spawnVehicle(VehicleKind.TANK, x, y)
                clearSelection(); selectedVehicleId = v.id
                showNotice("Tanque listo · dispara y derrumba edificios")
                onSfx?.invoke(SfxEvent.BUILD_CONFIRM)
            }
            ForceType.BATTLESHIP -> {
                val wp = world.findNearestNavigableWater(x, y)
                if (wp == null) {
                    showNotice("El acorazado solo puede desplegarse en agua", 2.2f)
                    return false
                }
                val v = vehiclesAir.spawnVehicle(VehicleKind.BATTLESHIP, wp.x, wp.y)
                clearSelection(); selectedVehicleId = v.id
                showNotice("Acorazado naval en posición")
                onSfx?.invoke(SfxEvent.CANNON_FIRE)
            }
            ForceType.GUNSHIP -> {
                if (!vehiclesAir.launchGunship(x, y)) return false
                showNotice("Gunship orbital desplegado (14s)")
                onSfx?.invoke(SfxEvent.RADIO_PING)
            }
            ForceType.AIRSTRIKE -> {
                vehiclesAir.launchAirMission(AirMissionKind.AIRSTRIKE, x, y, sector.worldSize)
                showNotice("¡Bombardero en curso!")
                onSfx?.invoke(SfxEvent.ALARM_OUTBREAK)
            }
            ForceType.CARPET_BOMB -> {
                vehiclesAir.launchAirMission(AirMissionKind.CARPET_BOMB, x, y, sector.worldSize)
                showNotice("¡SATURACIÓN PESADA EN CAMINO! Demolición de área")
                onSfx?.invoke(SfxEvent.ALARM_OUTBREAK)
            }
        }
        budget -= force.cost
        forceCooldowns[force] = force.cooldownSec
        return true
    }

    fun startOperation() {
        if (phase != BattlePhase.PLANNING) return
        phase = BattlePhase.ACTIVE
        zombiesKilledWaveDots = 0
        rebuildFlow()
        val realWaveCount = horde.startWave(1)
        val secName = districts.currentDistrictObjective()?.name ?: sector.name
        showNotice("¡${secName.uppercase()}! Horda entrante: $realWaveCount infectados", 3.4f)
        onSfx?.invoke(SfxEvent.ALARM_OUTBREAK)
    }

    fun skipIntermissionNow() {
        startNextZoneNow()
    }

    /** Arranca manualmente la siguiente zona/oleada cuando el jugador pulsa LISTO · INICIAR ZONA. */
    fun startNextZoneNow() {
        if (phase != BattlePhase.INTERMISSION) return
        phase = BattlePhase.ACTIVE
        zombiesKilledWaveDots = 0
        rebuildFlow()
        val realWaveCount = horde.startWave(horde.currentWave + 1)
        val secName = districts.currentDistrictObjective()?.name ?: "Sector ${horde.currentWave}"
        showNotice("¡ZONA ${horde.currentWave} · $secName! Horda: $realWaveCount infectados", 3.4f)
        onSfx?.invoke(SfxEvent.ALARM_OUTBREAK)
    }

    fun togglePause() {
        phase = when (phase) {
            BattlePhase.ACTIVE -> BattlePhase.PAUSED
            BattlePhase.PAUSED -> BattlePhase.ACTIVE
            else -> phase
        }
    }

    fun pauseIfActive() {
        if (phase == BattlePhase.ACTIVE) phase = BattlePhase.PAUSED
    }

    fun cycleSpeed() {
        speedMultiplier = when (speedMultiplier) {
            1 -> 2
            2 -> 3
            else -> 1
        }
    }

    fun trySelectOrCommandAt(x: Float, y: Float): Boolean {
        selectedVehicleId?.let { vid ->
            val v = vehiclesAir.vehicles.firstOrNull { it.id == vid }
            val hitOtherVeh = vehiclesAir.selectVehicleAt(x, y)
            if (v != null && hitOtherVeh == null && (v.kind == VehicleKind.TANK || v.kind == VehicleKind.BATTLESHIP)) {
                val ok = if (v.kind == VehicleKind.BATTLESHIP) world.isNavigableWater(x, y) else world.isWalkable(x, y)
                if (ok) {
                    v.targetX = x; v.targetY = y
                    spawnShockwave(x, y, 50f, 3)
                    onSfx?.invoke(SfxEvent.RADIO_PING)
                    return true
                }
            }
        }
        val veh = vehiclesAir.selectVehicleAt(x, y, 48f)
        if (veh != null) {
            clearSelection(); selectedVehicleId = veh.id
            return true
        }
        val st = structures.minByOrNull { hypot(it.x - x, it.y - y) }
        if (st != null && hypot(st.x - x, st.y - y) <= 44f) {
            clearSelection(); selectedStructureId = st.id
            return true
        }
        val bldg = buildingRoles.findBuildingAt(x, y)
        if (bldg != null) {
            clearSelection(); selectedBuildingId = bldg.id
            if (!bldg.isCaptured) {
                showNotice("Encierra este edificio en una zona segura para asignarle rol", 2.4f)
            }
            return true
        }
        clearSelection()
        return false
    }

    fun sellSelected(): Boolean {
        val sid = selectedStructureId ?: return false
        val idx = structures.indexOfFirst { it.id == sid }
        if (idx == -1) return false
        val s = structures.removeAt(idx)
        val refund = if (phase == BattlePhase.PLANNING) s.type.cost else (s.type.cost * 0.6f).toInt()
        budget += refund
        clearSelection()
        showNotice("Retirado (+$$refund)", 1.5f)
        return true
    }

    fun countCiviliansInRadius(x: Float, y: Float, radius: Float): Int {
        var count = 0; val r2 = radius * radius
        for (i in 0 until pool.highWaterMark) {
            if (pool.state[i] == EntityPool.STATE_CIVILIAN) {
                val dx = pool.x[i] - x; val dy = pool.y[i] - y
                if (dx * dx + dy * dy <= r2) count++
            }
        }
        return count
    }

    private fun gatherRevealPoints(): List<Pair<Vec2, Float>> {
        val pts = ArrayList<Pair<Vec2, Float>>()
        for (z in safeZones.zones) if (!z.fallen) pts.add(Vec2(z.centerX, z.centerY) to 580f)
        for (b in buildingRoles.buildings) {
            if (b.isFunctional) pts.add(Vec2(b.centerX, b.centerY) to if (b.role == BuildingRole.RADIO_TOWER) b.role.range else 420f)
        }
        for (v in vehiclesAir.vehicles) pts.add(Vec2(v.x, v.y) to 420f)
        return pts
    }

    fun step(rawDt: Float) {
        if (noticeTimer > 0f) {
            noticeTimer -= rawDt
            if (noticeTimer <= 0f) statusNotice = null
        }
        val dt = rawDt.coerceAtMost(0.05f) * speedMultiplier
        updateFx(dt)

        if (phase != BattlePhase.ACTIVE) {
            // En PLANNING e INTERMISSION NO corre temporizador: el jugador construye y recarga con calma
            recount()
            return
        }

        simTimeSec += dt
        for (k in forceCooldowns.keys.toList()) {
            val v = (forceCooldowns[k] ?: 0f) - dt
            if (v <= 0f) forceCooldowns.remove(k) else forceCooldowns[k] = v
        }
        for (k in troopCooldowns.keys.toList()) {
            val v = (troopCooldowns[k] ?: 0f) - dt
            if (v <= 0f) troopCooldowns.remove(k) else troopCooldowns[k] = v
        }

        flowRefreshTimer += dt
        if (flowRefreshTimer >= 1.2f || world.terrainDirty) {
            flowRefreshTimer = 0f
            rebuildFlow()
        }

        horde.stepSpawning(dt, world, pool, profile, aliveZombies)
        pool.rebuildGrids()

        updateAgents(dt)
        updateFunctionalBuildings(dt)
        updateRooftopUnits(dt)
        updateStructures(dt)

        val fallen = safeZones.stepZoneCollapse(dt, pool)
        if (fallen.isNotEmpty()) {
            buildingRoles.syncZoneCaptures(safeZones)
            rebuildFlow()
            showNotice("¡ALERTA! Una zona segura fue arrasada por la horda", 3.4f)
            onSfx?.invoke(SfxEvent.EXPLOSION)
        }

        vehiclesAir.stepVehicles(
            dt = dt, world = world, zones = safeZones, buildings = buildingRoles, pool = pool,
            onFireShell = { veh, tx, ty, radius, dmg ->
                val structDmg = if (veh.kind == VehicleKind.BATTLESHIP) 260f else 175f
                launchShell(veh.x, veh.y, tx, ty, radius, dmg, false, if (veh.kind == VehicleKind.BATTLESHIP) 1.05f else 0.52f, structDmg)
                onSfx?.invoke(SfxEvent.CANNON_FIRE)
            },
            onCrushZombie = { zIdx, veh ->
                if (EntityPool.isZombie(pool.state[zIdx])) {
                    pool.despawn(zIdx)
                    registerZombieKill(veh.x, veh.y)
                    veh.kills++
                }
            },
            onUnloadCivilians = { count ->
                evacuatedCount += count
                budget += (count * 6f * (1f + (cityScale - 1f) * 0.25f)).toInt()
                showNotice("Autobús evacuó $count civiles", 2.2f)
                onSfx?.invoke(SfxEvent.SUPPLY_INCOME)
            }
        )
        vehiclesAir.stepAir(
            dt = dt, pool = pool,
            onGunshipShot = { gx, gy, zIdx ->
                addTracer(gx, gy, pool.x[zIdx], pool.y[zIdx], false)
                damageZombie(zIdx, 68f, null)
                onSfx?.invoke(SfxEvent.TURRET_SHOT)
            },
            onDropParatroopers = { tx, ty ->
                repeat(5) {
                    val a = rng.nextFloat() * 6.2831855f
                    val p = world.findNearestWalkable(tx + cos(a) * 52f, ty + sin(a) * 52f)
                    pool.spawn(EntityPool.STATE_PARATROOPER, p.x, p.y, 175f, dropAlt = 1.0f, maxAllowed = profile.maxAgents)
                }
                showNotice("Paracaidistas desplegados en tierra", 2.0f)
                onSfx?.invoke(SfxEvent.PARATROOP_DROP)
            },
            onDropAirstrike = { tx, ty ->
                detonate(tx, ty, ForceType.AIRSTRIKE.radius, 440f, isAirstrike = true, structuralDmg = 340f)
            },
            onCarpetBombImpact = { tx, ty ->
                detonate(tx, ty, ForceType.CARPET_BOMB.radius, 520f, isAirstrike = true, structuralDmg = 460f)
            }
        )
        updateShells(dt)

        horde.updateFogDetection(dt, pool, gatherRevealPoints()) { origin ->
            showNotice("¡RADAR! Horda detectada en el perímetro", 2.4f)
            onSfx?.invoke(SfxEvent.RADIO_PING)
            spawnShockwave(origin.x, origin.y, 210f, 1)
        }

        recount()
        checkEndConditions()
    }

    private fun registerZombieKill(px: Float, py: Float, ownerStructId: Int? = null) {
        zombiesKilledDots++
        zombiesKilledWaveDots++
        horde.totalRealEliminated = (horde.totalRealEliminated + horde.swarmWeight).coerceAtMost(horde.totalCityHordeTarget)
        budget += rewardPerDot()
        if (ownerStructId != null) structures.firstOrNull { it.id == ownerStructId }?.let { it.kills++ }
        spawnBurst(px, py, 3, 2)
    }

    private fun updateAgents(dt: Float) {
        val radios = buildingRoles.buildings.filter { it.isFunctional && it.role == BuildingRole.RADIO_TOWER }
        val shelters = buildingRoles.buildings.filter { it.isFunctional && it.role == BuildingRole.SHELTER && it.shelteredCivilians < it.shelterCapacity }

        for (i in 0 until pool.highWaterMark) {
            val st = pool.state[i]
            if (st == EntityPool.STATE_EMPTY) continue
            if (st == EntityPool.STATE_PARATROOPER && pool.parachuteAlt[i] > 0f) {
                pool.parachuteAlt[i] = max(0f, pool.parachuteAlt[i] - dt * 0.65f)
                if (pool.parachuteAlt[i] <= 0f) {
                    pool.state[i] = EntityPool.STATE_SOLDIER
                    spawnBurst(pool.x[i], pool.y[i], 4, 3)
                }
                continue
            }
            when (st) {
                EntityPool.STATE_CIVILIAN -> updateCivilian(i, dt, radios, shelters)
                EntityPool.STATE_ZOMBIE,
                EntityPool.STATE_ZOMBIE_RUNNER,
                EntityPool.STATE_ZOMBIE_BRUTE,
                EntityPool.STATE_ZOMBIE_AMPHIBIOUS -> updateZombie(i, st, dt)
                EntityPool.STATE_SOLDIER, EntityPool.STATE_POLICE -> updateFriendly(i, st == EntityPool.STATE_POLICE, dt)
            }
        }
    }

    private fun updateCivilian(
        i: Int,
        dt: Float,
        radios: List<FunctionalBuilding>,
        shelters: List<FunctionalBuilding>
    ) {
        val cx = pool.x[i]; val cy = pool.y[i]

        // Resguardarse dentro de un Refugio Civil si está muy cerca
        val nearShelter = shelters.firstOrNull { hypot(it.centerX - cx, it.centerY - cy) < 120f }
        if (nearShelter != null) {
            nearShelter.shelteredCivilians++
            pool.despawn(i)
            budget += 10
            return
        }

        // Entrar a zona segura si ya la alcanzó: REQUIERE un Refugio Civil abierto
        if (safeZones.isInsideAnySafeZone(cx, cy)) {
            val openSh = shelters.firstOrNull { hypot(it.centerX - cx, it.centerY - cy) <= it.role.range + 90f }
                ?: shelters.firstOrNull()
            if (openSh != null && openSh.shelteredCivilians < openSh.shelterCapacity) {
                if (hypot(openSh.centerX - cx, openSh.centerY - cy) < 155f) {
                    openSh.shelteredCivilians++
                    pool.despawn(i)
                    if (buildingRoles.totalShelteredCivilians() % 5 == 0) budget += 18
                    return
                }
                moveAgent(i, openSh.centerX - cx, openSh.centerY - cy, 86f, dt, isZombie = false, amphibious = false)
                return
            }
            // Sin refugio activo, el civil queda expuesto dentro de la zona esperando uno o un autobús
            pool.timer[i] -= dt
            if (pool.timer[i] <= 0f) {
                pool.timer[i] = 1.6f + rng.nextFloat() * 1.6f
                val a = rng.nextFloat() * (2f * PI.toFloat())
                pool.vx[i] = cos(a); pool.vy[i] = sin(a)
            }
            moveAgent(i, pool.vx[i], pool.vy[i], 30f, dt, isZombie = false, amphibious = false)
            return
        }

        var fleeX = 0f; var fleeY = 0f; var nearestZ = 290f
        pool.queryZombies(cx, cy, 290f) { zIdx ->
            val dx = cx - pool.x[zIdx]; val dy = cy - pool.y[zIdx]
            val d = hypot(dx, dy)
            if (d in 0.1f..nearestZ) {
                nearestZ = d
                fleeX += (dx / d) * (290f - d)
                fleeY += (dy / d) * (290f - d)
            }
        }

        // Los civiles SOLO corren hacia tu zona si están dentro del anillo visible de una Torre de Radio
        val inRadio = radios.any { hypot(it.centerX - cx, it.centerY - cy) <= it.role.range }
        val gate = safeZones.nearestGate(cx, cy)
        val zone = safeZones.nearestActiveZone(cx, cy)
        val flow = world.sampleLandFlowDir(cx, cy)
        val tx = gate?.x ?: zone?.centerX
        val ty = gate?.y ?: zone?.centerY

        val dirX: Float; val dirY: Float; val spd: Float
        if (nearestZ < 220f) {
            dirX = fleeX + (if (inRadio && flow != null) flow.x * 110f else 0f)
            dirY = fleeY + (if (inRadio && flow != null) flow.y * 110f else 0f)
            spd = 96f
        } else if (inRadio && flow != null) {
            dirX = flow.x * 0.78f + (if (tx != null) (tx - cx) / max(1f, hypot(tx - cx, ty!! - cy)) * 0.22f else 0f)
            dirY = flow.y * 0.78f + (if (ty != null) (ty - cy) / max(1f, hypot(tx!! - cx, ty - cy)) * 0.22f else 0f)
            spd = 84f
        } else {
            // Sin señal de Radio, deambulan localmente esperando Radio o Autobús
            pool.timer[i] -= dt
            if (pool.timer[i] <= 0f) {
                pool.timer[i] = 1.8f + rng.nextFloat() * 2.4f
                val a = rng.nextFloat() * (2f * PI.toFloat())
                pool.vx[i] = cos(a); pool.vy[i] = sin(a)
            }
            dirX = pool.vx[i]; dirY = pool.vy[i]; spd = 34f
        }

        moveAgent(i, dirX, dirY, spd, dt, isZombie = false, amphibious = false)
    }

    private fun updateZombie(i: Int, st: Byte, dt: Float) {
        val zx = pool.x[i]; val zy = pool.y[i]
        val isAmph = st == EntityPool.STATE_ZOMBIE_AMPHIBIOUS
        val baseSpd = when (st) {
            EntityPool.STATE_ZOMBIE_RUNNER -> 132f
            EntityPool.STATE_ZOMBIE_BRUTE -> 68f
            EntityPool.STATE_ZOMBIE_AMPHIBIOUS -> 102f
            else -> 94f
        }
        val spd = baseSpd * difficulty.speedScale
        val dmg = when (st) {
            EntityPool.STATE_ZOMBIE_BRUTE -> 98f
            EntityPool.STATE_ZOMBIE_AMPHIBIOUS -> 48f
            else -> 42f
        } * difficulty.damageScale

        // 1. Si un zombi morado apareció por error dentro de un edificio intacto, sacarlo al borde libre
        if (world.isBuilding(zx, zy)) {
            val esc = world.findNearestWalkable(zx, zy)
            pool.x[i] = esc.x; pool.y[i] = esc.y
            return
        }

        // 2. Priorizar civil cercano
        var foundCiv = -1; var bestCivD = 360f
        pool.queryCivilians(zx, zy, 360f) { cIdx ->
            if (pool.state[cIdx] == EntityPool.STATE_CIVILIAN) {
                val d = hypot(pool.x[cIdx] - zx, pool.y[cIdx] - zy)
                if (d < bestCivD) { bestCivD = d; foundCiv = cIdx }
            }
        }
        if (foundCiv != -1 && bestCivD < 24f) {
            pool.state[foundCiv] = if (rng.nextFloat() < 0.35f) EntityPool.STATE_ZOMBIE_RUNNER else EntityPool.STATE_ZOMBIE
            pool.hp[foundCiv] = 158f * difficulty.hpScale
            infectedCount++
            spawnBurst(pool.x[foundCiv], pool.y[foundCiv], 3, 1)
            return
        }

        // 3. Priorizar soldados/policías en calle
        var foundTroop = -1; var bestTroopD = 260f
        for (ti in 0 until pool.highWaterMark) {
            val tst = pool.state[ti]
            if (tst == EntityPool.STATE_SOLDIER || tst == EntityPool.STATE_POLICE) {
                val d = hypot(pool.x[ti] - zx, pool.y[ti] - zy)
                if (d < bestTroopD) { bestTroopD = d; foundTroop = ti }
            }
        }
        if (foundTroop != -1 && bestTroopD < 26f) {
            pool.hp[foundTroop] -= dmg * dt * 1.4f
            if (pool.hp[foundTroop] <= 0f) {
                spawnBurst(pool.x[foundTroop], pool.y[foundTroop], 5, 1)
                pool.despawn(foundTroop)
            }
            return
        }

        // 4. Atacar barricada/torreta cercana
        val hitStruct = structures.firstOrNull { hypot(it.x - zx, it.y - zy) < 38f }
        if (hitStruct != null) {
            hitStruct.hp -= dmg * dt
            if (hitStruct.hp <= 0f) {
                structures.remove(hitStruct)
                spawnBurst(hitStruct.x, hitStruct.y, 10, 0)
            }
            return
        }

        // 5. Asediar puertas de edificios con tropas en azotea (rompen puerta y entran a eliminarlos)
        val roofBldg = if (rooftopUnits.isNotEmpty()) {
            rooftopUnits.mapNotNull { u -> buildingRoles.findById(u.buildingId) }
                .firstOrNull { !it.isDestroyed && hypot(it.centerX - zx, it.centerY - zy) < 280f }
        } else null
        if (roofBldg != null && hypot(roofBldg.centerX - zx, roofBldg.centerY - zy) < 105f) {
            if (!roofBldg.doorBreached) {
                roofBldg.doorHp = max(0f, roofBldg.doorHp - dmg * dt * 0.72f)
                roofBldg.breachPulseTimer = 0.6f
                if (roofBldg.doorHp <= 0f) {
                    roofBldg.doorBreached = true
                    spawnShockwave(roofBldg.centerX, roofBldg.centerY, 120f, 1)
                    showNotice("¡ZOMBIS ENTRARON A UN EDIFICIO CON TROPAS!", 2.4f)
                }
            } else {
                // Una vez rota la puerta, atacan poco a poco a los defensores de la azotea
                roofBldg.timer += dt
                if (roofBldg.timer >= 1.35f) {
                    roofBldg.timer = 0f
                    val victimIdx = rooftopUnits.indexOfFirst { it.buildingId == roofBldg.id }
                    if (victimIdx != -1) {
                        val v = rooftopUnits.removeAt(victimIdx)
                        spawnBurst(v.x, v.y, 7, 1)
                    }
                }
            }
            return
        }

        // 6. Flow Field Dijkstra real (anfibio cruza agua pero EVITA edificios; terrestres evitan agua y edificios)
        var dirX: Float
        var dirY: Float
        when {
            foundCiv != -1 && bestCivD < 230f -> {
                dirX = pool.x[foundCiv] - zx; dirY = pool.y[foundCiv] - zy
            }
            foundTroop != -1 && bestTroopD < 210f -> {
                dirX = pool.x[foundTroop] - zx; dirY = pool.y[foundTroop] - zy
            }
            roofBldg != null && hypot(roofBldg.centerX - zx, roofBldg.centerY - zy) < 260f -> {
                dirX = roofBldg.centerX - zx; dirY = roofBldg.centerY - zy
            }
            else -> {
                val flow = if (isAmph) world.sampleAmphibiousFlowDir(zx, zy) else world.sampleLandFlowDir(zx, zy)
                if (flow != null) {
                    dirX = flow.x; dirY = flow.y
                } else {
                    val target = safeZones.nearestActiveZone(zx, zy)
                    val tx = target?.centerX ?: sector.suggestedSafeCenter.x
                    val ty = target?.centerY ?: sector.suggestedSafeCenter.y
                    dirX = tx - zx; dirY = ty - zy
                }
            }
        }

        if (pool.detourTimer[i] > 0f) {
            pool.detourTimer[i] -= dt
            dirX = pool.detourX[i]; dirY = pool.detourY[i]
        }

        val len = max(1f, hypot(dirX, dirY))
        val nx = zx + (dirX / len) * 20f
        val ny = zy + (dirY / len) * 20f
        if (safeZones.isBlockedByPerimeter(nx, ny, isZombie = true)) {
            safeZones.damagePerimeterNear(nx, ny, dmg * dt)
            return
        }

        moveAgent(i, dirX, dirY, spd, dt, isZombie = true, amphibious = isAmph)

        pool.stuckTimer[i] += dt
        if (pool.stuckTimer[i] >= 0.7f) {
            pool.stuckTimer[i] = 0f
            val moved = hypot(pool.x[i] - pool.prevX[i], pool.y[i] - pool.prevY[i])
            pool.prevX[i] = pool.x[i]; pool.prevY[i] = pool.y[i]
            if (moved < 18f) {
                val ang = atan2(dirY, dirX) + (if (rng.nextBoolean()) 1.45f else -1.45f)
                pool.detourX[i] = cos(ang); pool.detourY[i] = sin(ang)
                pool.detourTimer[i] = 0.85f
            }
        }
    }

    private fun updateFriendly(i: Int, isPolice: Boolean, dt: Float) {
        val fx = pool.x[i]; val fy = pool.y[i]
        pool.timer[i] -= dt

        // Recarga automática dentro del rango visible de un Depósito de Suministros
        if (pool.maxAmmo[i] > 0f && buildingRoles.isInSupplyRange(fx, fy)) {
            pool.ammo[i] = (pool.ammo[i] + dt * 9f).coerceAtMost(pool.maxAmmo[i])
        }

        // Sin munición -> correr al Depósito de Suministros más cercano para recargar
        if (pool.ammo[i] < 1f) {
            val depot = buildingRoles.nearestSupplyDepot(fx, fy)
            if (depot != null) {
                moveAgent(i, depot.centerX - fx, depot.centerY - fy, if (isPolice) 108f else 98f, dt, isZombie = false, amphibious = false)
            }
            return
        }

        var bestZ = -1; var bestD = if (isPolice) 340f else 400f
        pool.queryZombies(fx, fy, bestD) { zIdx ->
            if (EntityPool.isZombie(pool.state[zIdx])) {
                val d = hypot(pool.x[zIdx] - fx, pool.y[zIdx] - fy)
                if (d < bestD) { bestD = d; bestZ = zIdx }
            }
        }
        if (bestZ != -1) {
            if (pool.timer[i] <= 0f) {
                pool.timer[i] = if (isPolice) 0.45f else 0.34f
                pool.ammo[i] = (pool.ammo[i] - 1f).coerceAtLeast(0f)
                addTracer(fx, fy, pool.x[bestZ], pool.y[bestZ], !isPolice)
                damageZombie(bestZ, if (isPolice) 38f else 54f, null)
                onSfx?.invoke(SfxEvent.TURRET_SHOT)
            }
            if (bestD < 75f) moveAgent(i, fx - pool.x[bestZ], fy - pool.y[bestZ], 68f, dt, false, false)
        }
    }

    private fun moveAgent(
        i: Int,
        dx: Float,
        dy: Float,
        speed: Float,
        dt: Float,
        isZombie: Boolean,
        amphibious: Boolean
    ) {
        val len = hypot(dx, dy)
        if (len < 0.05f) return
        val nx = dx / len; val ny = dy / len
        val sx = pool.x[i] + nx * speed * dt
        val sy = pool.y[i] + ny * speed * dt
        val canStep = { px: Float, py: Float ->
            val terrainOk = if (amphibious) world.isWalkableAmphibious(px, py) else world.isWalkable(px, py)
            terrainOk && !safeZones.isBlockedByPerimeter(px, py, isZombie)
        }
        if (canStep(sx, sy)) {
            pool.x[i] = sx; pool.y[i] = sy
        } else if (canStep(sx, pool.y[i])) {
            pool.x[i] = sx
        } else if (canStep(pool.x[i], sy)) {
            pool.y[i] = sy
        }
    }

    private fun updateFunctionalBuildings(dt: Float) {
        for (b in buildingRoles.buildings) {
            if (b.breachPulseTimer > 0f) b.breachPulseTimer = max(0f, b.breachPulseTimer - dt)
            if (!b.isFunctional) continue
            if (b.role == BuildingRole.SUPPLY_DEPOT) {
                b.timer += dt
                if (b.timer >= 10f) {
                    b.timer = 0f
                    val income = (60f * (1f + (cityScale - 1f) * 0.45f)).toInt()
                    budget += income
                    safeZones.repairWallsNear(b.centerX, b.centerY, b.role.range, 95f)
                    onSfx?.invoke(SfxEvent.SUPPLY_INCOME)
                    spawnShockwave(b.centerX, b.centerY, 150f, 2)
                }
            }
        }
    }

    private fun updateRooftopUnits(dt: Float) {
        for (u in rooftopUnits) {
            // Recarga en azotea si hay un Depósito de Suministros cuyo anillo cubre el edificio
            if (buildingRoles.isInSupplyRange(u.x, u.y)) {
                u.ammo = (u.ammo + dt * (if (u.isSniper) 4.5f else 8.5f)).coerceAtMost(u.maxAmmo)
            }
            u.cooldown = max(0f, u.cooldown - dt)
            if (u.cooldown > 0f || u.ammo < 1f) continue
            val range = when {
                u.isSniper -> TroopType.ROOFTOP_SNIPER.range
                u.isSoldier -> TroopType.SOLDIER.range * 1.15f
                else -> TroopType.POLICE.range
            }
            var bestZ = -1; var bestD = range
            pool.queryZombies(u.x, u.y, range) { zIdx ->
                if (EntityPool.isZombie(pool.state[zIdx])) {
                    val d = hypot(pool.x[zIdx] - u.x, pool.y[zIdx] - u.y)
                    if (d <= bestD) { bestD = d; bestZ = zIdx }
                }
            }
            if (bestZ != -1) {
                u.aimAngle = atan2(pool.y[bestZ] - u.y, pool.x[bestZ] - u.x)
                u.ammo = (u.ammo - 1f).coerceAtLeast(0f)
                u.cooldown = when {
                    u.isSniper -> 0.85f
                    u.isSoldier -> 0.36f
                    else -> 0.46f
                }
                val dmg = when {
                    u.isSniper -> 165f
                    u.isSoldier -> 56f
                    else -> 40f
                }
                addTracer(u.x, u.y, pool.x[bestZ], pool.y[bestZ], heavy = u.isSniper)
                damageZombie(bestZ, dmg, null)
                u.kills++
                onSfx?.invoke(if (u.isSniper) SfxEvent.SNIPER_SHOT else SfxEvent.TURRET_SHOT)
            }
        }
    }

    private fun updateStructures(dt: Float) {
        for (s in structures) {
            if (s.type.fireRate <= 0f) continue
            if (s.maxAmmo > 0f && buildingRoles.isInSupplyRange(s.x, s.y)) {
                val refillRate = when (s.type) {
                    StructureType.TURRET -> 16f
                    StructureType.MORTAR -> 3.0f
                    StructureType.HOWITZER -> 2.2f
                    else -> 0f
                }
                s.ammo = (s.ammo + dt * refillRate).coerceAtMost(s.maxAmmo)
            }
            s.cooldown = max(0f, s.cooldown - dt)
            if (s.cooldown > 0f || (s.maxAmmo > 0f && s.ammo < 1f)) continue
            var bestZ = -1; var bestD = s.type.range
            pool.queryZombies(s.x, s.y, s.type.range) { zIdx ->
                if (EntityPool.isZombie(pool.state[zIdx])) {
                    val d = hypot(pool.x[zIdx] - s.x, pool.y[zIdx] - s.y)
                    if (d <= bestD) { bestD = d; bestZ = zIdx }
                }
            }
            if (bestZ != -1) {
                val tx = pool.x[bestZ]; val ty = pool.y[bestZ]
                s.aimAngle = atan2(ty - s.y, tx - s.x)
                s.ammo = (s.ammo - 1f).coerceAtLeast(0f)
                s.cooldown = 1f / s.type.fireRate
                when (s.type) {
                    StructureType.TURRET -> {
                        addTracer(s.x, s.y, tx, ty, heavy = false)
                        damageZombie(bestZ, s.type.damage, s.id)
                        onSfx?.invoke(SfxEvent.TURRET_SHOT)
                    }
                    StructureType.MORTAR -> {
                        launchShell(s.x, s.y, tx, ty, s.type.blastRadius, s.type.damage, false, 0.85f, structuralDmg = 135f)
                        onSfx?.invoke(SfxEvent.MORTAR_FIRE)
                    }
                    StructureType.HOWITZER -> {
                        launchShell(s.x, s.y, tx, ty, s.type.blastRadius, s.type.damage, false, 1.1f, structuralDmg = 310f)
                        onSfx?.invoke(SfxEvent.CANNON_FIRE)
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun spawnSquad(state: Byte, x: Float, y: Float, count: Int, homeId: Int) {
        repeat(count) {
            val a = rng.nextFloat() * 6.2831855f
            val p = world.findNearestWalkable(x + cos(a) * 115f, y + sin(a) * 115f)
            pool.spawn(state, p.x, p.y, if (state == EntityPool.STATE_POLICE) 130f else 175f, homeId, maxAllowed = profile.maxAgents)
        }
    }

    private fun countHomeAgents(homeId: Int): Int {
        var c = 0
        for (i in 0 until pool.highWaterMark) {
            if (pool.homeId[i] == homeId && EntityPool.isFriendly(pool.state[i])) c++
        }
        return c
    }

    private fun launchShell(
        sx: Float,
        sy: Float,
        tx: Float,
        ty: Float,
        radius: Float,
        dmg: Float,
        air: Boolean,
        dur: Float,
        structuralDmg: Float
    ) {
        val sh = shells.firstOrNull { !it.active } ?: return
        sh.active = true; sh.sx = sx; sh.sy = sy; sh.tx = tx; sh.ty = ty
        sh.progress = 0f; sh.duration = dur; sh.radius = radius; sh.damage = dmg
        sh.isAirstrike = air; sh.structuralDmg = structuralDmg
    }

    private fun updateShells(dt: Float) {
        for (s in shells) {
            if (!s.active) continue
            s.progress += dt / s.duration
            if (s.progress >= 1f) {
                s.active = false
                detonate(s.tx, s.ty, s.radius, s.damage, s.isAirstrike, s.structuralDmg)
            }
        }
    }

    private fun detonate(
        x: Float,
        y: Float,
        radius: Float,
        dmg: Float,
        isAirstrike: Boolean,
        structuralDmg: Float
    ) {
        val r2 = radius * radius
        var civHit = 0
        for (i in 0 until pool.highWaterMark) {
            val st = pool.state[i]
            if (st == EntityPool.STATE_EMPTY || EntityPool.isFriendly(st)) continue
            val dx = pool.x[i] - x; val dy = pool.y[i] - y
            if (dx * dx + dy * dy <= r2) {
                if (EntityPool.isZombie(st)) damageZombie(i, dmg, null)
                else if (st == EntityPool.STATE_CIVILIAN) { pool.despawn(i); collateralCount++; civHit++ }
            }
        }
        // Destrucción real de edificios -> escombros + pérdida de rol/azoteas + nuevos atajos transitables
        if (structuralDmg > 0f) {
            val collapsed = buildingRoles.damageBuildingsInRadius(x, y, radius, structuralDmg)
            if (collapsed.isNotEmpty()) {
                for (b in collapsed) {
                    world.destroyBuildingArea(b.points)
                    rooftopUnits.removeAll { it.buildingId == b.id }
                    spawnBurst(b.centerX, b.centerY, 16, 0)
                }
                showNotice("¡${collapsed.size} edificio(s) derrumbado(s)! Nuevo atajo abierto", 2.4f)
            }
        }
        if (civHit > 0) showNotice("¡ALERTA! $civHit bajas civiles por fuego pesado", 2.4f)
        spawnShockwave(x, y, radius, if (isAirstrike) 1 else 0)
        spawnBurst(x, y, if (isAirstrike) 28 else 14, 0)
        onSfx?.invoke(SfxEvent.EXPLOSION)
    }

    private fun damageZombie(zIdx: Int, dmg: Float, ownerStructId: Int?) {
        if (!EntityPool.isZombie(pool.state[zIdx])) return
        pool.hp[zIdx] -= dmg
        if (pool.hp[zIdx] <= 0f) {
            val px = pool.x[zIdx]; val py = pool.y[zIdx]
            pool.despawn(zIdx)
            registerZombieKill(px, py, ownerStructId)
        }
    }

    private fun addTracer(x1: Float, y1: Float, x2: Float, y2: Float, heavy: Boolean) {
        if (!profile.drawTracers) return
        val t = tracers[tracerCursor]
        tracerCursor = (tracerCursor + 1) % tracers.size
        t.active = true; t.x1 = x1; t.y1 = y1; t.x2 = x2; t.y2 = y2
        t.maxLife = if (heavy) 0.16f else 0.09f; t.life = t.maxLife; t.heavy = heavy
    }

    private fun spawnShockwave(x: Float, y: Float, maxR: Float, colorType: Int) {
        val w = shockwaves[shockCursor]
        shockCursor = (shockCursor + 1) % shockwaves.size
        w.active = true; w.x = x; w.y = y; w.maxRadius = maxR; w.progress = 0f; w.colorType = colorType
    }

    private fun spawnBurst(x: Float, y: Float, count: Int, colorType: Int) {
        if (profile.maxParticles <= 0) return
        repeat(min(count, profile.maxParticles / 8 + 2)) {
            val p = particles[particleCursor]
            particleCursor = (particleCursor + 1) % min(particles.size, profile.maxParticles)
            val a = rng.nextFloat() * 6.2831855f
            val spd = 45f + rng.nextFloat() * 140f
            p.active = true; p.x = x; p.y = y; p.vx = cos(a) * spd; p.vy = sin(a) * spd
            p.maxLife = 0.25f + rng.nextFloat() * 0.35f; p.life = p.maxLife
            p.size = if (colorType == 0) 6.5f else 3.2f; p.colorType = colorType
        }
    }

    private fun updateFx(dt: Float) {
        tracers.forEach { if (it.active) { it.life -= dt; if (it.life <= 0f) it.active = false } }
        shockwaves.forEach { if (it.active) { it.progress += dt * 1.9f; if (it.progress >= 1f) it.active = false } }
        val cap = min(particles.size, profile.maxParticles)
        for (i in 0 until cap) {
            val p = particles[i]
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) p.active = false else { p.x += p.vx * dt; p.y += p.vy * dt; p.vx *= 0.93f; p.vy *= 0.93f }
        }
    }

    private fun recount() {
        var civs = 0; var zombs = 0; var amph = 0
        for (i in 0 until pool.highWaterMark) {
            val st = pool.state[i]
            when (st) {
                EntityPool.STATE_CIVILIAN -> civs++
                EntityPool.STATE_ZOMBIE_AMPHIBIOUS -> { zombs++; amph++ }
                EntityPool.STATE_ZOMBIE, EntityPool.STATE_ZOMBIE_RUNNER, EntityPool.STATE_ZOMBIE_BRUTE -> zombs++
            }
        }
        aliveCivilians = civs
        aliveZombies = zombs
        aliveAmphibious = amph
    }

    private fun checkEndConditions() {
        val busPassengers = vehiclesAir.vehicles.sumOf { it.passengers }
        val sheltered = buildingRoles.totalShelteredCivilians()
        // Derrota CLARA: solo cuando no queda ni un solo civil vivo/evacuado/refugiado/en autobús
        if (aliveCivilians + evacuatedCount + sheltered + busPassengers == 0) {
            phase = BattlePhase.DEFEAT
            lastOutcome = buildOutcome(false)
            onSfx?.invoke(SfxEvent.DEFEAT)
            return
        }
        // Victoria / Avance de sector: eliminar toda la horda de la oleada actual
        if (aliveZombies == 0 && horde.pendingCount() == 0) {
            val done = horde.beginIntermission()
            if (done) {
                horde.totalRealEliminated = horde.totalCityHordeTarget
                phase = BattlePhase.VICTORY
                lastOutcome = buildOutcome(true)
                onSfx?.invoke(SfxEvent.VICTORY)
            } else {
                val bonus = (420f * (1f + (cityScale - 1f) * 0.4f)).toInt()
                val nextSec = districts.markCurrentLiberatedAndUnlockNext()
                budget += bonus
                phase = BattlePhase.INTERMISSION
                rebuildFlow()
                if (nextSec != null) {
                    showNotice("¡SECTOR LIBERADO! Siguiente: ${nextSec.name} (+$$bonus)", 3.8f)
                    onCameraFocus?.invoke(Vec2(nextSec.x, nextSec.y))
                } else {
                    showNotice("¡OLEADA ${horde.currentWave} RESISTIDA! (+$$bonus)", 3.2f)
                }
                onSfx?.invoke(SfxEvent.SUPPLY_INCOME)
            }
        }
    }

    private fun buildOutcome(victory: Boolean): MissionOutcome {
        val sheltered = buildingRoles.totalShelteredCivilians()
        val saved = aliveCivilians + evacuatedCount + sheltered + vehiclesAir.vehicles.sumOf { it.passengers }
        val ratio = if (totalCivilians > 0) saved.toFloat() / totalCivilians else 0f
        val zonesFallen = safeZones.zones.count { it.fallen }
        val rank = when {
            !victory -> MatchRank.F
            ratio >= 0.85f && zonesFallen == 0 && collateralCount <= 4 -> MatchRank.S
            ratio >= 0.65f -> MatchRank.A
            ratio >= 0.45f -> MatchRank.B
            else -> MatchRank.C
        }
        val score = ((saved * 18) + (horde.totalRealEliminated / 10) + (if (victory) 1200 else 0) - (zonesFallen * 300) - (collateralCount * 50)).coerceAtLeast(0)
        return MissionOutcome(
            sectorId = sector.id,
            sectorName = sector.name,
            mode = mode,
            difficulty = difficulty,
            victory = victory,
            rank = rank,
            score = score,
            wavesCleared = horde.wavesCleared,
            zonesFallen = zonesFallen,
            civiliansSaved = saved,
            civiliansTotal = totalCivilians,
            civiliansInfected = infectedCount,
            civiliansCollateral = collateralCount,
            zombiesEliminated = horde.totalRealEliminated,
            elapsedSeconds = simTimeSec.toInt(),
            usedQualityTier = profile.tier
        )
    }

    fun snapshot(
        previewCollateral: Int = 0,
        draftPoints: List<Vec2> = emptyList()
    ): HudSnapshot {
        val sel = buildSelectedInfo()
        val draftBuildings = if (draftPoints.size >= 3) buildingRoles.countBuildingsInsidePolygon(draftPoints) else 0
        val draftCost = if (draftPoints.size >= 3) safeZones.calculateZoneCost(draftPoints, draftBuildings) else 0
        val draftValid = if (draftPoints.size >= 3) safeZones.isValidPolygon(draftPoints, sector.worldSize) else false
        val sec = districts.currentDistrictObjective()
        return HudSnapshot(
            phase = phase,
            mode = mode,
            difficulty = difficulty,
            currentDistrict = districts.currentDistrict,
            totalDistricts = districts.totalDistricts,
            currentDistrictName = sec?.name ?: sector.name,
            currentWave = horde.currentWave,
            totalWaves = horde.totalWaves,
            waveProgress = horde.waveProgress(),
            wavePhaseLabel = horde.wavePhaseLabel(),
            budget = budget,
            cityPopulation = sector.realPopulation,
            hordeTargetTotal = horde.totalCityHordeTarget,
            hordeRemainingTotal = horde.remainingRealZombies(),
            swarmWeight = horde.swarmWeight,
            civiliansAlive = aliveCivilians,
            civiliansEvacuated = evacuatedCount,
            civiliansSheltered = buildingRoles.totalShelteredCivilians(),
            civiliansInBuses = vehiclesAir.vehicles.sumOf { it.passengers },
            civiliansTotal = totalCivilians,
            zombiesActive = aliveZombies,
            zombiesTotalWave = horde.totalScheduledDots,
            zombiesKilledWave = zombiesKilledWaveDots,
            zombiesEliminated = horde.totalRealEliminated,
            amphibiousActive = aliveAmphibious,
            civiliansInfected = infectedCount,
            civiliansCollateral = collateralCount,
            safeZonesActive = safeZones.zones.count { !it.fallen },
            safeZonesFallen = safeZones.zones.count { it.fallen },
            buildingsDestroyed = buildingRoles.destroyedCount(),
            activeRadioCount = buildingRoles.activeRadioCount(),
            activeSupplyCount = buildingRoles.activeSupplyCount(),
            activeShelterCount = buildingRoles.activeShelterCount(),
            outOfAmmoCount = countOutOfAmmoUnits(),
            gatesTotalCount = safeZones.gates.count { g -> safeZones.zones.any { it.id == g.zoneId && !it.fallen } && g.hp > 0f },
            elapsedSeconds = simTimeSec.toInt(),
            speedMultiplier = speedMultiplier,
            forceCooldowns = forceCooldowns.toMap(),
            troopCooldowns = troopCooldowns.toMap(),
            fps = fpsEstimate,
            effectiveTier = profile.tier,
            statusNotice = statusNotice,
            selectedInfo = sel,
            outcome = lastOutcome,
            previewCollateralCount = previewCollateral,
            draftPointsCount = draftPoints.size,
            draftBuildingsCount = draftBuildings,
            draftZoneCost = draftCost,
            draftZoneValid = draftValid
        )
    }

    private fun countOutOfAmmoUnits(): Int {
        var c = structures.count { it.maxAmmo > 0f && it.ammo < 1f }
        c += rooftopUnits.count { it.ammo < 1f }
        c += vehiclesAir.vehicles.count { it.maxAmmo > 0f && it.ammo < 1f }
        for (i in 0 until pool.highWaterMark) {
            val st = pool.state[i]
            if ((st == EntityPool.STATE_SOLDIER || st == EntityPool.STATE_POLICE) && pool.ammo[i] < 1f) c++
        }
        return c
    }

    private fun buildSelectedInfo(): SelectedEntityInfo? {
        selectedBuildingId?.let { bid ->
            val b = buildingRoles.findById(bid) ?: return null
            return SelectedEntityInfo(
                isBuilding = true,
                id = b.id,
                title = when {
                    b.isDestroyed -> "Edificio destruido"
                    b.role == BuildingRole.NONE -> "Edificio real"
                    else -> b.role.label
                },
                subtitle = when {
                    b.isDestroyed -> "Escombros · paso libre abierto"
                    b.doorBreached -> "¡PUERTA VULNERADA! Zombis entrando"
                    b.role == BuildingRole.SHELTER -> "Refugiados: ${b.shelteredCivilians}/${b.shelterCapacity}"
                    b.isCaptured -> b.role.description
                    else -> "Encierra en zona segura para activar"
                },
                hpRatio = (b.hp / b.maxHp).coerceIn(0f, 1f),
                buildingCaptured = b.isCaptured,
                buildingDestroyed = b.isDestroyed,
                buildingRole = b.role,
                shelteredCivilians = b.shelteredCivilians,
                doorBreached = b.doorBreached,
                doorHpRatio = (b.doorHp / b.doorMaxHp).coerceIn(0f, 1f)
            )
        }
        selectedVehicleId?.let { vid ->
            val v = vehiclesAir.vehicles.firstOrNull { it.id == vid } ?: return null
            val title = when (v.kind) {
                VehicleKind.EVAC_BUS -> "Autobús de Evacuación"
                VehicleKind.TANK -> "Tanque / Blindado"
                VehicleKind.BATTLESHIP -> "Acorazado Naval"
            }
            val sub = when {
                v.kind == VehicleKind.EVAC_BUS -> "Pasajeros: ${v.passengers}/${v.maxPassengers}"
                v.resupplying -> "Sin munición · yendo a Suministros"
                else -> "Munición ${v.ammo.toInt()}/${v.maxAmmo.toInt()} · toca mapa para mover"
            }
            return SelectedEntityInfo(
                isVehicle = true, id = v.id, title = title, subtitle = sub,
                hpRatio = (v.hp / v.maxHp).coerceIn(0f, 1f),
                ammoRatio = if (v.maxAmmo > 0f) (v.ammo / v.maxAmmo).coerceIn(0f, 1f) else 1f,
                kills = v.kills
            )
        }
        val sid = selectedStructureId ?: return null
        val s = structures.firstOrNull { it.id == sid } ?: return null
        val refund = if (phase == BattlePhase.PLANNING) s.type.cost else (s.type.cost * 0.6f).toInt()
        val ammoSub = if (s.maxAmmo > 0f) "Munición ${s.ammo.toInt()}/${s.maxAmmo.toInt()} · ${s.type.description}" else s.type.description
        return SelectedEntityInfo(
            id = s.id, title = s.type.label, subtitle = ammoSub,
            hpRatio = (s.hp / s.maxHp).coerceIn(0f, 1f),
            ammoRatio = if (s.maxAmmo > 0f) (s.ammo / s.maxAmmo).coerceIn(0f, 1f) else 1f,
            kills = s.kills, sellRefund = refund
        )
    }
}
