package com.example.data.model

import androidx.annotation.Keep

enum class GameMode(val label: String, val subtitle: String) {
    CAMPAIGN("LIBERAR COLOMBIA", "Resiste la horda real (1:10) y salva civiles"),
    SURVIVAL("SUPERVIVENCIA", "Asedios infinitos escalados por población")
}

enum class DifficultyLevel(
    val label: String,
    val subtitle: String,
    val zombieScale: Float,
    val speedScale: Float,
    val hpScale: Float,
    val damageScale: Float,
    val killRewardScale: Float,
    val startingBudgetScale: Float,
    val waveDurationSec: Float
) {
    NORMAL(
        label = "NORMAL",
        subtitle = "Equilibrado · asedios tácticos intensos",
        zombieScale = 1.0f,
        speedScale = 1.0f,
        hpScale = 1.0f,
        damageScale = 1.0f,
        killRewardScale = 1.0f,
        startingBudgetScale = 1.0f,
        waveDurationSec = 140f
    ),
    HARD(
        label = "DIFÍCIL",
        subtitle = "Mayor presión · hordas más rápidas",
        zombieScale = 1.25f,
        speedScale = 1.15f,
        hpScale = 1.18f,
        damageScale = 1.3f,
        killRewardScale = 0.9f,
        startingBudgetScale = 0.92f,
        waveDurationSec = 165f
    ),
    NIGHTMARE(
        label = "PESADILLA",
        subtitle = "Asedio brutal · requiere artillería y refugios",
        zombieScale = 1.55f,
        speedScale = 1.28f,
        hpScale = 1.38f,
        damageScale = 1.6f,
        killRewardScale = 0.85f,
        startingBudgetScale = 0.85f,
        waveDurationSec = 190f
    )
}

enum class QualityMode(val label: String, val subtitle: String) {
    AUTO("AUTO", "Detecta gama y ajusta en vivo"),
    LOW("BAJO", "Ahorro · 30 FPS · puntos ligeros"),
    MEDIUM("MEDIO", "Equilibrado · 60 FPS · trazadoras"),
    HIGH("ALTO", "Máximo · radar, agua, sombras y partículas")
}

enum class EffectiveQualityTier(val label: String) {
    LOW("BAJO"),
    MEDIUM("MEDIO"),
    HIGH("ALTO")
}

data class QualityProfile(
    val tier: EffectiveQualityTier,
    val maxAgents: Int,
    val maxCivilians: Int,
    val concurrentZombieCap: Int,
    val maxParticles: Int,
    val targetFrameMs: Long,
    val drawRadarSweep: Boolean,
    val drawBuildingShadows: Boolean,
    val drawBuildingDetails: Boolean,
    val drawGlowEffects: Boolean,
    val drawTracers: Boolean,
    val drawWaterRipples: Boolean,
    val drawHeliShadow: Boolean,
    val mapBitmapSize: Int
) {
    companion object {
        fun forTier(tier: EffectiveQualityTier): QualityProfile = when (tier) {
            EffectiveQualityTier.LOW -> QualityProfile(
                tier = EffectiveQualityTier.LOW,
                maxAgents = 900,
                maxCivilians = 280,
                concurrentZombieCap = 540,
                maxParticles = 0,
                targetFrameMs = 33_333_333L,
                drawRadarSweep = false,
                drawBuildingShadows = false,
                drawBuildingDetails = false,
                drawGlowEffects = false,
                drawTracers = false,
                drawWaterRipples = false,
                drawHeliShadow = false,
                mapBitmapSize = 1024
            )
            EffectiveQualityTier.MEDIUM -> QualityProfile(
                tier = EffectiveQualityTier.MEDIUM,
                maxAgents = 1650,
                maxCivilians = 480,
                concurrentZombieCap = 1050,
                maxParticles = 120,
                targetFrameMs = 16_666_666L,
                drawRadarSweep = true,
                drawBuildingShadows = true,
                drawBuildingDetails = false,
                drawGlowEffects = false,
                drawTracers = true,
                drawWaterRipples = true,
                drawHeliShadow = false,
                mapBitmapSize = 1408
            )
            EffectiveQualityTier.HIGH -> QualityProfile(
                tier = EffectiveQualityTier.HIGH,
                maxAgents = 2400,
                maxCivilians = 680,
                concurrentZombieCap = 1600,
                maxParticles = 260,
                targetFrameMs = 0L,
                drawRadarSweep = true,
                drawBuildingShadows = true,
                drawBuildingDetails = true,
                drawGlowEffects = true,
                drawTracers = true,
                drawWaterRipples = true,
                drawHeliShadow = true,
                mapBitmapSize = 1792
            )
        }
    }
}

enum class SectorSource(val label: String) {
    BUNDLED("CAMPAÑA COLOMBIA"),
    OSM("OPENSTREETMAP"),
    PROCEDURAL("SECTOR GLOBAL")
}

data class Vec2(val x: Float, val y: Float)

data class RoadSegment(
    val points: List<Vec2>,
    val width: Float,
    val isMajor: Boolean
)

data class BuildingPolygon(
    val points: List<Vec2>
)

data class WaterBody(
    val points: List<Vec2>,
    val isPolygon: Boolean,
    val width: Float = 135f
)

enum class LandmarkKind(val label: String) {
    CAPITOL("Capitolio / Centro"),
    STATION("Estación / Terminal"),
    HOSPITAL("Aeropuerto / Base"),
    SUPPLY_HUB("Zona de Suministros"),
    PLAZA("Barrio Estratégico")
}

data class SectorLandmark(
    val name: String,
    val kind: LandmarkKind,
    val x: Float,
    val y: Float
)

data class SectorData(
    val id: String,
    val name: String,
    val regionLabel: String,
    val source: SectorSource,
    val difficulty: Int,
    val latitude: Double,
    val longitude: Double,
    val worldSize: Float = 3600f,
    val realPopulation: Long = 618_500L,
    val baseCivilians: Int,
    val initialZombies: Int,
    val startingBudget: Int,
    val roads: List<RoadSegment>,
    val buildings: List<BuildingPolygon>,
    val waterBodies: List<WaterBody> = emptyList(),
    val hiddenOutbreakZones: List<Vec2>,
    val landmarks: List<SectorLandmark> = emptyList(),
    val suggestedSafeCenter: Vec2 = Vec2(1800f, 1800f),
    val orderIndex: Int = 99,
    val savedAtMs: Long = 0L,
    val cacheSizeBytes: Int = 0
) {
    val hasWater: Boolean get() = waterBodies.isNotEmpty()

    /** Regla 1:10: Bucaramanga 618k → 61,850; Bogotá 7.95M → 794,600; Beijing 21M → 2.1M */
    val simulatedHordeTotal: Int get() = (realPopulation / 10L).toInt().coerceIn(5_000, 3_500_000)

    /** Factor logarítmico suave para escalar presupuesto y potencia de fuego de forma justa. */
    val cityScaleFactor: Float
        get() = kotlin.math.sqrt((realPopulation.coerceAtLeast(300_000L) / 600_000.0)).toFloat().coerceIn(1f, 5.5f)
}

enum class DockTab(val label: String) {
    ZONE("ZONA"),
    TROOPS("TROPAS"),
    DEFENSE("DEFENSA"),
    FLEET("FLOTA")
}

enum class ZoneTool(val label: String, val shortLabel: String, val costHint: String) {
    SAFE_ZONE_POLY("Polígono Libre", "POLÍG.", "Puntos"),
    GATE("Puerta Pasiva", "PUERTA", "$60")
}

enum class BuildingRole(
    val label: String,
    val shortLabel: String,
    val cost: Int,
    val range: Float,
    val maxHp: Float,
    val description: String
) {
    NONE("Sin asignar", "VACÍO", 0, 0f, 360f, "Edificio asegurado dentro de tu zona"),
    RADIO_TOWER("Torre de Radio", "RADIO", 150, 1450f, 340f, "Atrae civiles dentro de su anillo y detecta brotes"),
    SUPPLY_DEPOT("Depósito Suministros", "SUMIN.", 180, 720f, 400f, "Recarga munición, genera créditos y repara muros"),
    SHELTER("Refugio Civil", "REFUGIO", 130, 280f, 460f, "Obligatorio · resguarda hasta 140 civiles")
}

enum class TroopType(
    val label: String,
    val shortLabel: String,
    val cost: Int,
    val range: Float,
    val rooftopOnly: Boolean = false,
    val allowRooftop: Boolean = false,
    val requiresActive: Boolean = false,
    val cooldownSec: Float = 0f,
    val maxAmmo: Int = 24,
    val description: String
) {
    SOLDIER(
        label = "Soldado",
        shortLabel = "SOLDADO",
        cost = 45,
        range = 400f,
        allowRooftop = true,
        maxAmmo = 26,
        description = "Calle o azotea · se recarga en Suministros"
    ),
    POLICE(
        label = "Policía",
        shortLabel = "POLICÍA",
        cost = 35,
        range = 340f,
        allowRooftop = true,
        maxAmmo = 18,
        description = "Calle o azotea · escolta ágil"
    ),
    ROOFTOP_SNIPER(
        label = "Francotirador",
        shortLabel = "SNIPER",
        cost = 95,
        range = 760f,
        rooftopOnly = true,
        description = "Solo azotea · elimina brutos y anfibios"
    ),
    PARATROOPERS(
        label = "Paracaidistas",
        shortLabel = "PARAC.",
        cost = 155,
        range = 160f,
        requiresActive = true,
        cooldownSec = 15f,
        description = "Avión con 5 soldados en cualquier calle"
    )
}

enum class StructureType(
    val label: String,
    val shortLabel: String,
    val cost: Int,
    val range: Float,
    val fireRate: Float,
    val damage: Float,
    val maxHp: Float,
    val blastRadius: Float = 0f,
    val description: String
) {
    TURRET(
        label = "Torreta Automática",
        shortLabel = "TORRETA",
        cost = 120,
        range = 430f,
        fireRate = 6.2f,
        damage = 32f,
        maxHp = 220f,
        description = "Fuego rápido en avenidas y puertas"
    ),
    MORTAR(
        label = "Mortero Táctico",
        shortLabel = "MORTERO",
        cost = 220,
        range = 880f,
        fireRate = 0.5f,
        damage = 195f,
        maxHp = 180f,
        blastRadius = 125f,
        description = "Explosiones medias · daña edificios"
    ),
    HOWITZER(
        label = "Obús Pesado",
        shortLabel = "OBÚS",
        cost = 420,
        range = 1480f,
        fireRate = 0.28f,
        damage = 360f,
        maxHp = 240f,
        blastRadius = 210f,
        description = "Artillería pesada · derrumba edificios"
    ),
    BARRIER(
        label = "Barricada",
        shortLabel = "BARRERA",
        cost = 40,
        range = 40f,
        fireRate = 0f,
        damage = 0f,
        maxHp = 520f,
        description = "Cierre rápido de callejón"
    )
}

enum class ForceType(
    val label: String,
    val shortLabel: String,
    val cost: Int,
    val cooldownSec: Float,
    val radius: Float,
    val waterOnly: Boolean = false,
    val requiresActive: Boolean = false,
    val description: String
) {
    EVAC_BUS(
        label = "Autobús de Evacuación",
        shortLabel = "AUTOBÚS",
        cost = 110,
        cooldownSec = 10f,
        radius = 105f,
        description = "Recorre calles · carga hasta 30 civiles rápido"
    ),
    TANK(
        label = "Tanque / Blindado",
        shortLabel = "TANQUE",
        cost = 250,
        cooldownSec = 18f,
        radius = 125f,
        description = "Solo calle · cañón que derrumba edificios"
    ),
    BATTLESHIP(
        label = "Acorazado Naval",
        shortLabel = "ACORAZ.",
        cost = 320,
        cooldownSec = 24f,
        radius = 165f,
        waterOnly = true,
        description = "Solo agua · salvas navales de demolición"
    ),
    GUNSHIP(
        label = "Gunship Artillado",
        shortLabel = "GUNSHIP",
        cost = 150,
        cooldownSec = 18f,
        radius = 190f,
        requiresActive = true,
        description = "Helicóptero Gatling orbital (14 s)"
    ),
    AIRSTRIKE(
        label = "Bombardeo Aéreo",
        shortLabel = "BOMBA",
        cost = 190,
        cooldownSec = 22f,
        radius = 230f,
        requiresActive = true,
        description = "Ataque destructivo · abre atajos en edificios"
    ),
    CARPET_BOMB(
        label = "Saturación Pesada",
        shortLabel = "SATUR.",
        cost = 360,
        cooldownSec = 32f,
        radius = 250f,
        requiresActive = true,
        description = "5 bombas pesadas en línea · demolición total"
    )
}

enum class MatchRank(val code: String, val title: String) {
    S("S", "Ciudad Liberada"),
    A("A", "Operación Exitosa"),
    B("B", "Perímetro Asegurado"),
    C("C", "Victoria con Bajas"),
    F("F", "Ciudad Perdida")
}

@Keep
data class GameSettings(
    val qualityMode: QualityMode = QualityMode.AUTO,
    val autoDegradeOnLowFps: Boolean = true,
    val showFpsCounter: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val sfxVolume: Float = 0.8f,
    val ambientVolume: Float = 0.35f,
    val detectedTier: EffectiveQualityTier = EffectiveQualityTier.MEDIUM
)

data class MissionOutcome(
    val sectorId: String,
    val sectorName: String,
    val mode: GameMode = GameMode.CAMPAIGN,
    val difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
    val victory: Boolean,
    val rank: MatchRank,
    val score: Int,
    val wavesCleared: Int = 1,
    val zonesFallen: Int = 0,
    val civiliansSaved: Int,
    val civiliansTotal: Int,
    val civiliansInfected: Int,
    val civiliansCollateral: Int,
    val zombiesEliminated: Int,
    val elapsedSeconds: Int,
    val usedQualityTier: EffectiveQualityTier,
    val timestampMs: Long = System.currentTimeMillis()
)

data class OsmSearchResult(
    val displayName: String,
    val shortName: String,
    val lat: Double,
    val lon: Double,
    val type: String,
    val population: Long = 0L
)

enum class BattlePhase {
    PLANNING,
    ACTIVE,
    INTERMISSION,
    PAUSED,
    VICTORY,
    DEFEAT
}

data class SelectedEntityInfo(
    val isGate: Boolean = false,
    val isVehicle: Boolean = false,
    val isBuilding: Boolean = false,
    val id: Int,
    val title: String,
    val subtitle: String,
    val hpRatio: Float,
    val ammoRatio: Float = 1f,
    val kills: Int = 0,
    val sellRefund: Int = 0,
    val gateOpen: Boolean = true,
    val buildingCaptured: Boolean = false,
    val buildingDestroyed: Boolean = false,
    val buildingRole: BuildingRole = BuildingRole.NONE,
    val shelteredCivilians: Int = 0,
    val doorBreached: Boolean = false,
    val doorHpRatio: Float = 1f
)

data class HudSnapshot(
    val phase: BattlePhase = BattlePhase.PLANNING,
    val mode: GameMode = GameMode.CAMPAIGN,
    val difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
    val currentDistrict: Int = 1,
    val totalDistricts: Int = 3,
    val currentDistrictName: String = "Centro",
    val currentWave: Int = 1,
    val totalWaves: Int = 3,
    val waveProgress: Float = 0f,
    val wavePhaseLabel: String = "EN ESPERA",
    val budget: Int = 1850,
    val cityPopulation: Long = 618_500L,
    val hordeTargetTotal: Int = 61_850,
    val hordeRemainingTotal: Int = 61_850,
    val swarmWeight: Int = 1,
    val civiliansAlive: Int = 0,
    val civiliansEvacuated: Int = 0,
    val civiliansSheltered: Int = 0,
    val civiliansInBuses: Int = 0,
    val civiliansTotal: Int = 0,
    val zombiesActive: Int = 0,
    val zombiesTotalWave: Int = 0,
    val zombiesKilledWave: Int = 0,
    val zombiesEliminated: Int = 0,
    val amphibiousActive: Int = 0,
    val civiliansInfected: Int = 0,
    val civiliansCollateral: Int = 0,
    val safeZonesActive: Int = 0,
    val safeZonesFallen: Int = 0,
    val buildingsDestroyed: Int = 0,
    val activeRadioCount: Int = 0,
    val activeSupplyCount: Int = 0,
    val activeShelterCount: Int = 0,
    val outOfAmmoCount: Int = 0,
    val gatesTotalCount: Int = 0,
    val elapsedSeconds: Int = 0,
    val speedMultiplier: Int = 1,
    val forceCooldowns: Map<ForceType, Float> = emptyMap(),
    val troopCooldowns: Map<TroopType, Float> = emptyMap(),
    val fps: Int = 60,
    val effectiveTier: EffectiveQualityTier = EffectiveQualityTier.MEDIUM,
    val statusNotice: String? = null,
    val selectedInfo: SelectedEntityInfo? = null,
    val outcome: MissionOutcome? = null,
    val previewCollateralCount: Int = 0,
    val draftPointsCount: Int = 0,
    val draftBuildingsCount: Int = 0,
    val draftZoneCost: Int = 0,
    val draftZoneValid: Boolean = false
)
