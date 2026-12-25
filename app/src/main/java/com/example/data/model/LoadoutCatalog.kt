package com.example.data.model

/**
 * Fuente única de verdad para el Mazo de Cartas de Brote Cero v7.0 (estilo Zombies Aren't Real).
 * Todas las cartas están desbloqueadas desde el inicio para armar estrategias de 7+7+3 ranuras.
 */
enum class EquipmentCard(
    val title: String,
    val shortLabel: String,
    val cost: Int,
    val isBuildingUnit: Boolean,
    val waterOnly: Boolean = false,
    val canResupply: Boolean = true,
    val paintable: Boolean = true,
    val maxAmmo: Int = 24,
    val range: Float = 420f,
    val fireRate: Float = 2.0f,
    val damage: Float = 30f,
    val blastRadius: Float = 0f,
    val nv2Cost: Int = 90,
    val nv3Cost: Int = 165,
    val colorHex: Long,
    val summary: String
) {
    GARRISON(
        title = "Guarnición",
        shortLabel = "GUARN.",
        cost = 35,
        isBuildingUnit = true,
        canResupply = true,
        maxAmmo = 28,
        range = 440f,
        fireRate = 3.0f,
        damage = 28f,
        nv2Cost = 70,
        nv3Cost = 135,
        colorHex = 0xFF3D9CF5,
        summary = "Infantería en edificio ($15-$270 según tamaño). NV2=3x cargador, NV3=+cadencia."
    ),
    SNIPER(
        title = "Francotirador",
        shortLabel = "SNIPER",
        cost = 50,
        isBuildingUnit = true,
        canResupply = true,
        maxAmmo = 18,
        range = 760f,
        fireRate = 0.68f,
        damage = 260f,
        nv2Cost = 95,
        nv3Cost = 175,
        colorHex = 0xFFFFD13B,
        summary = "Altísimo daño; edificios altos dan más alcance. Prioriza mutados y brutos."
    ),
    TURRET(
        title = "Torreta Automática",
        shortLabel = "TORRETA",
        cost = 90,
        isBuildingUnit = true,
        canResupply = false,
        maxAmmo = 165,
        range = 460f,
        fireRate = 8.6f,
        damage = 26f,
        nv2Cost = 135,
        nv3Cost = 210,
        colorHex = 0xFF7BE86A,
        summary = "Cadencia altísima en edificio. NO se puede reabastecer ni en zona segura."
    ),
    MORTAR(
        title = "Mortero",
        shortLabel = "MORTERO",
        cost = 80,
        isBuildingUnit = true,
        canResupply = true,
        maxAmmo = 20,
        range = 940f,
        fireRate = 0.50f,
        damage = 195f,
        blastRadius = 135f,
        nv2Cost = 130,
        nv3Cost = 220,
        colorHex = 0xFFFF8C42,
        summary = "Artillería de edificio explosiva para hordas concentradas."
    ),
    FIRE_MORTAR(
        title = "Mortero Incendiario",
        shortLabel = "M.FUEGO",
        cost = 110,
        isBuildingUnit = true,
        canResupply = true,
        maxAmmo = 18,
        range = 890f,
        fireRate = 0.44f,
        damage = 125f,
        blastRadius = 150f,
        nv2Cost = 160,
        nv3Cost = 250,
        colorHex = 0xFFFF5722,
        summary = "Deja charcos de fuego persistente que queman oleadas enteras."
    ),
    FLAMETHROWER(
        title = "Lanzallamas",
        shortLabel = "LLAMAS",
        cost = 95,
        isBuildingUnit = true,
        canResupply = true,
        maxAmmo = 95,
        range = 285f,
        fireRate = 5.6f,
        damage = 36f,
        blastRadius = 80f,
        nv2Cost = 140,
        nv3Cost = 210,
        colorHex = 0xFFFF6D1F,
        summary = "Defensa de corto alcance que incinera manzanas y puertas asediadas."
    ),
    MLRS(
        title = "Batería MLRS",
        shortLabel = "MLRS",
        cost = 260,
        isBuildingUnit = true,
        canResupply = true,
        maxAmmo = 16,
        range = 1240f,
        fireRate = 0.25f,
        damage = 165f,
        blastRadius = 120f,
        nv2Cost = 310,
        nv3Cost = 430,
        colorHex = 0xFFE65100,
        summary = "Lanza salvas de 4 cohetes sobre grupos grandes."
    ),
    RAILGUN(
        title = "Cañón de Riel",
        shortLabel = "RAILGUN",
        cost = 300,
        isBuildingUnit = true,
        canResupply = true,
        maxAmmo = 16,
        range = 1320f,
        fireRate = 0.36f,
        damage = 520f,
        blastRadius = 28f,
        nv2Cost = 350,
        nv3Cost = 480,
        colorHex = 0xFF00E5FF,
        summary = "Haz perforante en línea recta que atraviesa decenas de zombis por avenida."
    ),
    RADIO_TOWER(
        title = "Torre de Radio",
        shortLabel = "RADIO",
        cost = 140,
        isBuildingUnit = true,
        canResupply = false,
        maxAmmo = 0,
        range = 1900f,
        fireRate = 0f,
        damage = 0f,
        nv2Cost = 180,
        nv3Cost = 260,
        colorHex = 0xFF46B7FF,
        summary = "Atrae sobrevivientes y amplía el alcance del Acorazado y Obús."
    ),
    SUPPLY_DEPOT(
        title = "Suministros",
        shortLabel = "SUMIN.",
        cost = 160,
        isBuildingUnit = true,
        canResupply = false,
        maxAmmo = 0,
        range = 980f,
        fireRate = 0f,
        damage = 0f,
        nv2Cost = 200,
        nv3Cost = 300,
        colorHex = 0xFFFFD54F,
        summary = "Acelera recarga (salvo Torreta), repone tanques y repara muros en rango."
    ),
    MINEFIELD(
        title = "Campo de Minas",
        shortLabel = "MINAS",
        cost = 15,
        isBuildingUnit = false,
        canResupply = false,
        paintable = true,
        maxAmmo = 1,
        range = 52f,
        fireRate = 0f,
        damage = 340f,
        blastRadius = 96f,
        colorHex = 0xFFFF5252,
        summary = "Explosivo barato en calle o puente. Arrastra en Modo Pintura para sembrar líneas."
    ),
    CHEM_MINE(
        title = "Mina Química",
        shortLabel = "MINA Q.",
        cost = 20,
        isBuildingUnit = false,
        canResupply = false,
        paintable = true,
        maxAmmo = 1,
        range = 54f,
        fireRate = 0f,
        damage = 145f,
        blastRadius = 120f,
        colorHex = 0xFF76FF03,
        summary = "Detona nube tóxica persistente que frena y derrite a la horda."
    ),
    BARRIER(
        title = "Barricada",
        shortLabel = "BARRERA",
        cost = 40,
        isBuildingUnit = false,
        canResupply = false,
        paintable = false,
        maxAmmo = 0,
        range = 40f,
        fireRate = 0f,
        damage = 0f,
        colorHex = 0xFFFFB020,
        summary = "Cierre reforzado en calle o puente para contener brechas."
    ),
    HOWITZER(
        title = "Obús Pesado",
        shortLabel = "OBÚS",
        cost = 360,
        isBuildingUnit = false,
        canResupply = true,
        paintable = false,
        maxAmmo = 18,
        range = 1560f,
        fireRate = 0.28f,
        damage = 380f,
        blastRadius = 215f,
        colorHex = 0xFFFF9100,
        summary = "Artillería pesada de calle: demuele edificios y puentes."
    ),
    TANK(
        title = "Tanque Móvil",
        shortLabel = "TANQUE",
        cost = 250,
        isBuildingUnit = false,
        canResupply = true,
        paintable = false,
        maxAmmo = 14,
        range = 620f,
        fireRate = 0.72f,
        damage = 240f,
        blastRadius = 130f,
        colorHex = 0xFF69F0AE,
        summary = "Blindado en calle: aplasta zombis al paso y dispara cañón explosivo."
    ),
    BATTLESHIP(
        title = "Acorazado Naval",
        shortLabel = "ACORAZ.",
        cost = 320,
        isBuildingUnit = false,
        waterOnly = true,
        canResupply = true,
        paintable = false,
        maxAmmo = 24,
        range = 1480f,
        fireRate = 0.45f,
        damage = 340f,
        blastRadius = 175f,
        colorHex = 0xFF2979FF,
        summary = "Solo en ríos/agua: salvas dobles de demolición ampliadas por Radio."
    );

    companion object {
        val DEFAULT_DECK: List<EquipmentCard> = listOf(
            GARRISON, SNIPER, TURRET, MORTAR, MINEFIELD, RADIO_TOWER, SUPPLY_DEPOT
        )
    }
}

enum class BattleCard(
    val title: String,
    val shortLabel: String,
    val phCost: Int,
    val cooldownSec: Float,
    val maxUsesPerMatch: Int,
    val radius: Float,
    val arrivalDelaySec: Float,
    val needsDirection: Boolean = false,
    val targetsBuilding: Boolean = false,
    val colorHex: Long,
    val summary: String
) {
    PARATROOPERS(
        title = "Paracaidistas",
        shortLabel = "PARAC.",
        phCost = 1,
        cooldownSec = 14f,
        maxUsesPerMatch = 4,
        radius = 165f,
        arrivalDelaySec = 5f,
        colorHex = 0xFF38E08E,
        summary = "Llega en 5s con 6 paracaidistas cazando zombis en la zona."
    ),
    AIRSTRIKE_B52(
        title = "Bombardeo B-52",
        shortLabel = "B-52",
        phCost = 2,
        cooldownSec = 18f,
        maxUsesPerMatch = 3,
        radius = 250f,
        arrivalDelaySec = 2.6f,
        needsDirection = true,
        colorHex = 0xFFFF5252,
        summary = "Pasada lineal de alfombra (7 bombas pesadas) que destruye edificios y puentes."
    ),
    AC130_GUNSHIP(
        title = "AC-130 Cañonero",
        shortLabel = "AC-130",
        phCost = 2,
        cooldownSec = 18f,
        maxUsesPerMatch = 3,
        radius = 240f,
        arrivalDelaySec = 1.8f,
        needsDirection = true,
        colorHex = 0xFFFFB020,
        summary = "12 ráfagas de cañón en línea SIN dañar muros, civiles ni edificios aliados."
    ),
    HELI_HUNTER(
        title = "Helicóptero Cazador",
        shortLabel = "HELI",
        phCost = 2,
        cooldownSec = 18f,
        maxUsesPerMatch = 3,
        radius = 380f,
        arrivalDelaySec = 1.2f,
        colorHex = 0xFF46B7FF,
        summary = "Recorre toda la ciudad buscando las mayores concentraciones de horda."
    ),
    GAS_BOMB(
        title = "Bomba de Gas",
        shortLabel = "GAS",
        phCost = 1,
        cooldownSec = 12f,
        maxUsesPerMatch = 4,
        radius = 240f,
        arrivalDelaySec = 1.4f,
        colorHex = 0xFF76FF03,
        summary = "Nube tóxica persistente que ralentiza 65% y daña a los zombis."
    ),
    NAPALM_STRIKE(
        title = "Ataque Napalm",
        shortLabel = "NAPALM",
        phCost = 1,
        cooldownSec = 14f,
        maxUsesPerMatch = 4,
        radius = 215f,
        arrivalDelaySec = 1.8f,
        needsDirection = true,
        colorHex = 0xFFFF6D1F,
        summary = "Franja incendiaria de larga duración en avenidas."
    ),
    CALL_TO_ARMS(
        title = "Llamada a Armas",
        shortLabel = "ARMAS",
        phCost = 1,
        cooldownSec = 16f,
        maxUsesPerMatch = 3,
        radius = 300f,
        arrivalDelaySec = 0f,
        colorHex = 0xFF82B1FF,
        summary = "Arma hasta 12 civiles cercanos como policía de defensa activa."
    ),
    APC_ARMORED(
        title = "Blindado APC",
        shortLabel = "APC",
        phCost = 2,
        cooldownSec = 20f,
        maxUsesPerMatch = 2,
        radius = 360f,
        arrivalDelaySec = 1.2f,
        colorHex = 0xFF69F0AE,
        summary = "Vehículo pesado con 4 ametralladoras independientes patrullando calles."
    ),
    CONTROLLED_DEMO(
        title = "Demolición Controlada",
        shortLabel = "DEMOL.",
        phCost = 1,
        cooldownSec = 10f,
        maxUsesPerMatch = 5,
        radius = 200f,
        arrivalDelaySec = 0.5f,
        targetsBuilding = true,
        colorHex = 0xFFFF9100,
        summary = "Derrumba un edificio (o puente) aplastando zombis y abriendo atajos."
    ),
    RALLY(
        title = "Arenga",
        shortLabel = "ARENGA",
        phCost = 1,
        cooldownSec = 14f,
        maxUsesPerMatch = 4,
        radius = 520f,
        arrivalDelaySec = 0f,
        colorHex = 0xFFFFD54F,
        summary = "Duplica cadencia de edificios, tropas y vehículos aliados durante 12s."
    ),
    SEARCH_DESTROY(
        title = "Buscar y Destruir",
        shortLabel = "SALIDA",
        phCost = 1,
        cooldownSec = 12f,
        maxUsesPerMatch = 5,
        radius = 240f,
        arrivalDelaySec = 0f,
        targetsBuilding = true,
        colorHex = 0xFF00E5FF,
        summary = "Saca un escuadrón móvil de una guarnición o zona para cazar zombis."
    ),
    SAFETY_BUS(
        title = "Autobús Seguro",
        shortLabel = "BUS",
        phCost = 1,
        cooldownSec = 12f,
        maxUsesPerMatch = 4,
        radius = 120f,
        arrivalDelaySec = 0.5f,
        colorHex = 0xFF40C4FF,
        summary = "Recoge civiles de la calle y los baja físicamente dentro de tu Zona Segura."
    ),
    CRUISE_MISSILE(
        title = "Misil de Crucero",
        shortLabel = "MISIL",
        phCost = 2,
        cooldownSec = 20f,
        maxUsesPerMatch = 3,
        radius = 275f,
        arrivalDelaySec = 2.0f,
        colorHex = 0xFFFF3D00,
        summary = "Impacto de precisión extremo contra grandes clústeres de brutos."
    ),
    THE_CURE(
        title = "La Cura",
        shortLabel = "CURA",
        phCost = 2,
        cooldownSec = 22f,
        maxUsesPerMatch = 2,
        radius = 270f,
        arrivalDelaySec = 1.0f,
        colorHex = 0xFF1DE9B6,
        summary = "Revierte hasta 45 zombis dentro del anillo convirtiéndolos en civiles sanos."
    ),
    THERMOBARIC_NUKE(
        title = "Bomba Termobárica",
        shortLabel = "TERMO.",
        phCost = 3,
        cooldownSec = 28f,
        maxUsesPerMatch = 1,
        radius = 560f,
        arrivalDelaySec = 3.2f,
        colorHex = 0xFFFF1744,
        summary = "Detonación masiva táctica; arrasa bloques y hordas completas."
    );

    companion object {
        val DEFAULT_DECK: List<BattleCard> = listOf(
            AC130_GUNSHIP, AIRSTRIKE_B52, PARATROOPERS, SAFETY_BUS, GAS_BOMB, CONTROLLED_DEMO, THE_CURE
        )
    }
}

enum class PerkCard(
    val title: String,
    val tag: String,
    val summary: String
) {
    WEAK_BRIDGES(
        title = "Puentes Débiles",
        tag = "28% HP",
        summary = "Los puentes inician al 28% de salud; derrúmbalos rápido para cortar rutas terrestres."
    ),
    EXTRA_ZONES(
        title = "Zonas Extra",
        tag = "+1 ZONA",
        summary = "Aumenta el límite a 5 zonas seguras y la cobertura máxima de 29% a 37%."
    ),
    QUICK_DEPLOY(
        title = "Despliegue Rápido",
        tag = "-40% T",
        summary = "Reduce 40% la demora de llegada aérea y los tiempos de reutilización PH."
    ),
    HOTTER_FIRE(
        title = "Fuego Más Caliente",
        tag = "+45% 🔥",
        summary = "Aumenta 45% el daño de Napalm, Lanzallamas, Mortero Incendiario y Mina Química."
    ),
    EXPLODING_OFFICERS(
        title = "Oficiales Explosivos",
        tag = "BOOM",
        summary = "Cuando cae una guarnición o tropa, explota dañando gravemente a la horda cercana."
    ),
    REINFORCED_CONCRETE(
        title = "Hormigón Reforzado",
        tag = "+35% HP",
        summary = "Muros, puertas pasivas, barricadas y edificios aliados resisten un 35% más."
    );

    companion object {
        val DEFAULT_PERKS: List<PerkCard> = listOf(
            REINFORCED_CONCRETE, QUICK_DEPLOY, EXTRA_ZONES
        )
    }
}

data class LoadoutConfig(
    val equipmentDeck: List<EquipmentCard> = EquipmentCard.DEFAULT_DECK,
    val battleDeck: List<BattleCard> = BattleCard.DEFAULT_DECK,
    val perks: List<PerkCard> = PerkCard.DEFAULT_PERKS
) {
    fun hasPerk(perk: PerkCard): Boolean = perk in perks

    companion object {
        const val MAX_EQUIPMENT = 7
        const val MAX_BATTLE = 7
        const val MAX_PERKS = 3
    }
}
