package com.example.data.model

import androidx.annotation.Keep

enum class GameMode(val label: String, val subtitle: String) {
    CAMPAIGN("LIBERAR COLOMBIA", "4 oleadas crecientes · resiste la horda 1:10"),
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
        waveDurationSec = 120f
    ),
    HARD(
        label = "DIFÍCIL",
        subtitle = "Mayor presión · hordas más rápidas y resistentes",
        zombieScale = 1.25f,
        speedScale = 1.14f,
        hpScale = 1.18f,
        damageScale = 1.28f,
        killRewardScale = 0.90f,
        startingBudgetScale = 0.92f,
        waveDurationSec = 140f
    ),
    NIGHTMARE(
        label = "PESADILLA",
        subtitle = "Asedio brutal · exige artillería, puentes y B-52",
        zombieScale = 1.55f,
        speedScale = 1.26f,
        hpScale = 1.38f,
        damageScale = 1.55f,
        killRewardScale = 0.85f,
        startingBudgetScale = 0.85f,
        waveDurationSec = 160f
    )
}

enum class QualityMode(val label: String, val subtitle: String) {
    AUTO("AUTO", "Detecta gama y ajusta en vivo"),
    LOW("BAJO", "Ahorro · 700 civiles · 900 zombis · 30 FPS"),
    MEDIUM("MEDIO", "Equilibrado · 1050 civiles · 1500 zombis · 60 FPS"),
    HIGH("ALTO", "Máximo · 1400 civiles · 2000 zombis · detalles HD")
}

enum class EffectiveQualityTier(val label: String) {
    LOW("BAJO"),
    MEDIUM("MEDIO"),
    HIGH("ALTO")
}

/**
 * Paleta cartográfica unificada de alto contraste (inspirada en Zombies Aren't Real)
 * para usar en BAJO, MEDIO y ALTO sin perder legibilidad de manzanas, ríos ni sobrevivientes.
 */
object MapRenderStyle {
    const val GROUND_HEX = 0xFF211F2D
    const val SHADOW_HEX = 0xFF15141E
    const val ROAD_MINOR_HEX = 0xFF2E3244
    const val ROAD_MAJOR_HEX = 0xFF3C4359
    const val ROAD_CASING_HEX = 0xFF191B26
    const val WATER_FILL_HEX = 0xFF1E4C78
    const val WATER_SHORE_HEX = 0xFF428EC9
    const val BRIDGE_DECK_HEX = 0xFF565E78
    const val BRIDGE_DAMAGED_HEX = 0xFF8C463B
    const val BLOCK_LOW_HEX = 0xFF85785F
    const val BLOCK_MID_HEX = 0xFF9E8F72
    const val BLOCK_TALL_HEX = 0xFFB0A285
    const val BLOCK_STROKE_HEX = 0xFF574E3E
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
                maxAgents = 2100,
                maxCivilians = 700,
                concurrentZombieCap = 900,
                maxParticles = 90,
                targetFrameMs = 33_333_333L,
                drawRadarSweep = false,
                drawBuildingShadows = true,
                drawBuildingDetails = false,
                drawGlowEffects = false,
                drawTracers = false,
                drawWaterRipples = false,
                drawHeliShadow = false,
                mapBitmapSize = 1536
            )
            EffectiveQualityTier.MEDIUM -> QualityProfile(
                tier = EffectiveQualityTier.MEDIUM,
                maxAgents = 2850,
                maxCivilians = 1050,
                concurrentZombieCap = 1500,
                maxParticles = 260,
                targetFrameMs = 16_666_666L,
                drawRadarSweep = true,
                drawBuildingShadows = true,
                drawBuildingDetails = true,
                drawGlowEffects = false,
                drawTracers = true,
                drawWaterRipples = true,
                drawHeliShadow = false,
                mapBitmapSize = 1920
            )
            EffectiveQualityTier.HIGH -> QualityProfile(
                tier = EffectiveQualityTier.HIGH,
                maxAgents = 3650,
                maxCivilians = 1400,
                concurrentZombieCap = 2000,
                maxParticles = 540,
                targetFrameMs = 0L,
                drawRadarSweep = true,
                drawBuildingShadows = true,
                drawBuildingDetails = true,
                drawGlowEffects = true,
                drawTracers = true,
                drawWaterRipples = true,
                drawHeliShadow = true,
                mapBitmapSize = 2304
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
    val points: List<Vec2>,
    val heightLevel: Int = 1 // 1 = bajo, 2 = medio, 3 = alto (bono Francotirador)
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
    val worldSize: Float = 4800f,
    val realPopulation: Long = 618_500L,
    val baseCivilians: Int,
    val initialZombies: Int,
    val startingBudget: Int,
    val roads: List<RoadSegment>,
    val buildings: List<BuildingPolygon>,
    val waterBodies: List<WaterBody> = emptyList(),
    val hiddenOutbreakZones: List<Vec2>,
    val landmarks: List<SectorLandmark> = emptyList(),
    val suggestedSafeCenter: Vec2 = Vec2(2400f, 2400f),
    val orderIndex: Int = 99,
    val savedAtMs: Long = 0L,
    val cacheSizeBytes: Int = 0
) {
    val hasWater: Boolean get() = waterBodies.isNotEmpty()

    /** Regla 1:10: Bucaramanga 618k → 61,850; Bogotá 7.95M → 794,600 */
    val simulatedHordeTotal: Int get() = (realPopulation / 10L).toInt().coerceIn(5_000, 3_500_000)
}

enum class ViewMode(val label: String) {
    CLASSES("Clases"),
    HEIGHT("Altura")
}

enum class InputMode(val label: String) {
    CLICK("Modo Clic"),
    PAINT("Modo Pintura")
}

enum class TacticalAction {
    NONE,
    DRAW_SAFE_ZONE,
    PLACE_WALL,
    PLACE_GATE,
    DRAW_CORRIDOR,
    PLACE_WAIT_POINT,
    UPGRADE_MODE,
    DEPLOY_EQUIPMENT,
    CAST_BATTLE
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

data class UnitKillStat(
    val label: String,
    val colorHex: Long,
    val kills: Int
)

data class SelectedEntityInfo(
    val isGate: Boolean = false,
    val isVehicle: Boolean = false,
    val isBuilding: Boolean = false,
    val isBridge: Boolean = false,
    val id: Int,
    val title: String,
    val subtitle: String,
    val hpRatio: Float,
    val ammoRatio: Float = 1f,
    val kills: Int = 0,
    val sellRefund: Int = 0,
    val buildingCaptured: Boolean = false,
    val buildingDestroyed: Boolean = false,
    val assignedCard: EquipmentCard? = null,
    val upgradeLevel: Int = 1,
    val maxUpgradeLevel: Int = 3,
    val nextUpgradeCost: Int = 0,
    val nextUpgradeLabel: String? = null,
    val heightLevel: Int = 1,
    val doorBreached: Boolean = false,
    val doorHpRatio: Float = 1f,
    val canResupply: Boolean = true
)

data class HudSnapshot(
    val phase: BattlePhase = BattlePhase.PLANNING,
    val mode: GameMode = GameMode.CAMPAIGN,
    val difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
    val currentDistrict: Int = 1,
    val totalDistricts: Int = 4,
    val currentDistrictName: String = "Centro",
    val currentWave: Int = 1,
    val totalWaves: Int = 4,
    val waveProgress: Float = 0f,
    val wavePhaseLabel: String = "PLANIFICACIÓN",
    val budget: Int = 2850,
    val phPoints: Int = 2,
    val phMaxEarned: Int = 2,
    val cityPopulation: Long = 618_500L,
    val hordeTargetTotal: Int = 61_850,
    val hordeRemainingTotal: Int = 61_850,
    val swarmWeight: Int = 1,
    val civiliansAlive: Int = 0,
    val civiliansSafeInZone: Int = 0,
    val civiliansInBuses: Int = 0,
    val civiliansTotal: Int = 0,
    val civiliansInfected: Int = 0,
    val civiliansCollateral: Int = 0,
    val zombiesActive: Int = 0,
    val zombiesExplosiveActive: Int = 0,
    val zombiesAmphibiousActive: Int = 0,
    val zombiesBruteActive: Int = 0,
    val zombiesTotalWave: Int = 0,
    val zombiesKilledWave: Int = 0,
    val zombiesEliminated: Int = 0,
    val safeZonesActive: Int = 0,
    val maxSafeZones: Int = 4,
    val safeZonesFallen: Int = 0,
    val coveragePercent: Float = 0f,
    val maxCoveragePercent: Float = 29f,
    val buildingsDestroyed: Int = 0,
    val bridgesIntact: Int = 0,
    val bridgesTotal: Int = 0,
    val corridorsCount: Int = 0,
    val waitPointsCount: Int = 0,
    val outOfAmmoCount: Int = 0,
    val gatesTotalCount: Int = 0,
    val elapsedSeconds: Int = 0,
    val speedMultiplier: Float = 1f,
    val battleCooldowns: Map<BattleCard, Float> = emptyMap(),
    val battleUsesRemaining: Map<BattleCard, Int> = emptyMap(),
    val unitKills: List<UnitKillStat> = emptyList(),
    val fps: Int = 60,
    val effectiveTier: EffectiveQualityTier = EffectiveQualityTier.MEDIUM,
    val statusNotice: String? = null,
    val selectedInfo: SelectedEntityInfo? = null,
    val outcome: MissionOutcome? = null,
    val previewCollateralCount: Int = 0,
    val draftPointsCount: Int = 0,
    val draftBuildingsCount: Int = 0,
    val draftZoneCost: Int = 0,
    val draftCoveragePercent: Float = 0f,
    val draftZoneValid: Boolean = false
)
