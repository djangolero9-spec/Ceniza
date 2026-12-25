package com.example.data.local

import com.example.data.model.BuildingPolygon
import com.example.data.model.LandmarkKind
import com.example.data.model.RoadSegment
import com.example.data.model.SectorData
import com.example.data.model.SectorLandmark
import com.example.data.model.SectorSource
import com.example.data.model.Vec2
import com.example.data.model.WaterBody
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class ColombiaCityNode(
    val orderIndex: Int,
    val id: String,
    val cityName: String,
    val department: String,
    val realPopulation: Long,
    val lat: Double,
    val lon: Double,
    val mapX: Float, // 0..1 normalized position on Colombia map silhouette
    val mapY: Float,
    val hasMajorWater: Boolean,
    val difficulty: Int,
    val sectorNames: Triple<String, String, String>,
    val radiusMeters: Int = 1400
) {
    val simulatedHorde: Int get() = (realPopulation / 10L).toInt()
}

/**
 * Única campaña inicial: LIBERAR COLOMBIA.
 * 6 ciudades reales ordenadas por población ascendente según DANE:
 * Bucaramanga (Santander) → Cúcuta → Barranquilla → Cali → Medellín → Bogotá (Capital).
 */
object ColombiaCampaign {
    private const val W = 4800f

    val nodes: List<ColombiaCityNode> = listOf(
        ColombiaCityNode(
            orderIndex = 1,
            id = "col_bucaramanga",
            cityName = "Bucaramanga",
            department = "Santander",
            realPopulation = 618_500L,
            lat = 7.1193,
            lon = -73.1227,
            mapX = 0.50f,
            mapY = 0.34f,
            hasMajorWater = false,
            difficulty = 1,
            sectorNames = Triple("Parque García Rovira", "Cabecera del Llano", "Aeropuerto Palonegro"),
            radiusMeters = 1850
        ),
        ColombiaCityNode(
            orderIndex = 2,
            id = "col_cucuta",
            cityName = "Cúcuta",
            department = "Norte de Santander",
            realPopulation = 818_000L,
            lat = 7.8939,
            lon = -72.5078,
            mapX = 0.56f,
            mapY = 0.25f,
            hasMajorWater = true, // Río Pamplonita
            difficulty = 2,
            sectorNames = Triple("Parque Santander", "Malecón Río Pamplonita", "Aeropuerto Camilo Daza"),
            radiusMeters = 1850
        ),
        ColombiaCityNode(
            orderIndex = 3,
            id = "col_barranquilla",
            cityName = "Barranquilla",
            department = "Atlántico",
            realPopulation = 1_276_000L,
            lat = 10.9685,
            lon = -74.7813,
            mapX = 0.41f,
            mapY = 0.13f,
            hasMajorWater = true, // Río Magdalena
            difficulty = 3,
            sectorNames = Triple("Paseo Bolívar", "Malecón Río Magdalena", "Aeropuerto E. Cortissoz"),
            radiusMeters = 1900
        ),
        ColombiaCityNode(
            orderIndex = 4,
            id = "col_cali",
            cityName = "Cali",
            department = "Valle del Cauca",
            realPopulation = 2_270_000L,
            lat = 3.4516,
            lon = -76.5320,
            mapX = 0.31f,
            mapY = 0.55f,
            hasMajorWater = true, // Río Cali / Cauca
            difficulty = 3,
            sectorNames = Triple("Plaza de Cayzedo", "Bulevar del Río Cali", "Terminal de Cali"),
            radiusMeters = 1950
        ),
        ColombiaCityNode(
            orderIndex = 5,
            id = "col_medellin",
            cityName = "Medellín",
            department = "Antioquia",
            realPopulation = 2_527_000L,
            lat = 6.2442,
            lon = -75.5812,
            mapX = 0.36f,
            mapY = 0.37f,
            hasMajorWater = true, // Río Medellín
            difficulty = 4,
            sectorNames = Triple("La Alpujarra", "Eje Río Medellín", "Aeropuerto Olaya Herrera"),
            radiusMeters = 2000
        ),
        ColombiaCityNode(
            orderIndex = 6,
            id = "col_bogota",
            cityName = "Bogotá, D.C.",
            department = "Capital",
            realPopulation = 7_946_000L,
            lat = 4.5981,
            lon = -74.0758,
            mapX = 0.46f,
            mapY = 0.47f,
            hasMajorWater = true, // Humedales / Canal Fucha-Arzobispo
            difficulty = 5,
            sectorNames = Triple("Capitolio Nacional", "La Esmeralda", "Aeropuerto El Dorado"),
            radiusMeters = 2150
        )
    )

    val cities: List<SectorData> by lazy {
        nodes.map { buildCitySector(it) }
    }

    /**
     * Mapa offline 4800×4800m específico de cada ciudad colombiana con alta densidad de manzanas reales.
     * Al entrar con conexión se actualiza con vías y edificios reales de OpenStreetMap.
     */
    private fun buildCitySector(node: ColombiaCityNode): SectorData {
        val rng = Random(node.id.hashCode().toLong() * 31L + 77L)
        val roads = ArrayList<RoadSegment>()
        val buildings = ArrayList<BuildingPolygon>()
        val waters = ArrayList<WaterBody>()

        val safeCenter: Vec2
        when (node.id) {
            "col_bucaramanga" -> {
                val cxs = listOf(420f, 960f, 1500f, 2060f, 2620f, 3180f, 3740f, 4300f)
                val cys = listOf(440f, 980f, 1540f, 2100f, 2660f, 3220f, 3780f, 4320f)
                cxs.forEachIndexed { i, x -> roads.add(RoadSegment(listOf(Vec2(x - 160f, 0f), Vec2(x + 150f, W)), if (i == 2 || i == 5) 54f else 34f, i == 2 || i == 5)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y + 100f), Vec2(W, y - 110f)), if (i == 2 || i == 4) 50f else 32f, i == 2 || i == 4)) }
                roads.add(RoadSegment(listOf(Vec2(400f, 4420f), Vec2(2280f, 2360f), Vec2(4420f, 520f)), 62f, true))
                safeCenter = Vec2(1820f, 2420f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.78f, style = 0)
            }
            "col_cucuta" -> {
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(3280f, 0f), Vec2(3140f, 1280f), Vec2(3360f, 2600f), Vec2(3180f, 3820f), Vec2(3300f, W)),
                        isPolygon = false, width = 185f
                    )
                )
                val cxs = listOf(400f, 920f, 1440f, 1960f, 2480f, 2960f, 3760f, 4320f)
                val cys = listOf(440f, 1020f, 1600f, 2180f, 2760f, 3340f, 3920f, 4420f)
                cxs.forEachIndexed { i, x -> roads.add(RoadSegment(listOf(Vec2(x, 0f), Vec2(x, W)), if (i == 2 || i == 4) 52f else 34f, i == 2 || i == 4)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y), Vec2(W, y)), if (i % 2 == 1) 52f else 34f, i % 2 == 1)) }
                roads.add(RoadSegment(listOf(Vec2(520f, 680f), Vec2(1840f, 680f)), 80f, true))
                safeCenter = Vec2(1980f, 2240f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.80f, style = 1, waterGuardX = 3060f..3520f)
            }
            "col_barranquilla" -> {
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(3900f, 0f), Vec2(W, 0f), Vec2(W, W), Vec2(3640f, W), Vec2(3740f, 3080f), Vec2(4020f, 1560f)),
                        isPolygon = true
                    )
                )
                safeCenter = Vec2(2160f, 2460f)
                val rads = listOf(0f, 38f, 76f, 118f, 158f, 196f, 235f, 275f, 316f)
                for (deg in rads) {
                    val a = deg * (PI.toFloat() / 180f)
                    roads.add(RoadSegment(listOf(safeCenter, Vec2((safeCenter.x + cos(a) * 2650f).coerceIn(0f, W), (safeCenter.y + sin(a) * 2650f).coerceIn(0f, W))), 44f, deg == 0f || deg == 118f || deg == 235f))
                }
                for (ring in listOf(720f, 1380f, 2040f)) {
                    val pts = (0..20).map { k ->
                        val a = k * (2f * PI.toFloat() / 20f)
                        Vec2((safeCenter.x + cos(a) * ring).coerceIn(0f, 3620f), (safeCenter.y + sin(a) * ring).coerceIn(0f, W))
                    }
                    roads.add(RoadSegment(pts, if (ring == 1380f) 56f else 38f, ring == 1380f))
                }
                val cxs = listOf(380f, 960f, 1540f, 2120f, 2700f, 3260f, 3580f)
                val cys = listOf(420f, 1020f, 1620f, 2220f, 2820f, 3420f, 4020f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.76f, style = 2, maxAllowedX = 3560f)
            }
            "col_cali" -> {
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(0f, 2820f), Vec2(1220f, 2740f), Vec2(2400f, 2560f), Vec2(3580f, 2760f), Vec2(W, 2600f)),
                        isPolygon = false, width = 210f
                    )
                )
                val cxs = listOf(420f, 1040f, 1660f, 2280f, 2900f, 3520f, 4160f)
                val cys = listOf(420f, 960f, 1500f, 2040f, 3080f, 3660f, 4240f)
                cxs.forEachIndexed { i, x -> roads.add(RoadSegment(listOf(Vec2(x, 0f), Vec2(x, W)), if (i == 1 || i == 3 || i == 5) 52f else 34f, i == 1 || i == 3 || i == 5)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y), Vec2(W, y)), if (i == 2 || i == 4) 56f else 34f, i == 2 || i == 4)) }
                roads.add(RoadSegment(listOf(Vec2(180f, 3920f), Vec2(2400f, 2100f), Vec2(4620f, 600f)), 62f, true))
                safeCenter = Vec2(2440f, 1840f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.80f, style = 1, waterGuardY = 2420f..2980f)
            }
            "col_medellin" -> {
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(2320f, 0f), Vec2(2260f, 1200f), Vec2(2380f, 2400f), Vec2(2280f, 3600f), Vec2(2340f, W)),
                        isPolygon = false, width = 220f
                    )
                )
                roads.add(RoadSegment(listOf(Vec2(2040f, 0f), Vec2(2080f, W)), 62f, true))
                roads.add(RoadSegment(listOf(Vec2(2620f, 0f), Vec2(2590f, W)), 62f, true))
                val cxs = listOf(360f, 900f, 1440f, 2040f, 2620f, 3180f, 3740f, 4300f)
                val cys = listOf(440f, 1020f, 1600f, 2180f, 2760f, 3340f, 3920f, 4420f)
                cxs.forEach { x -> if (x != 2040f && x != 2620f) roads.add(RoadSegment(listOf(Vec2(x, 0f), Vec2(x, W)), 34f, false)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y), Vec2(W, y)), if (i == 2 || i == 4) 54f else 34f, i == 2 || i == 4)) }
                roads.add(RoadSegment(listOf(Vec2(0f, 820f), Vec2(2040f, 2480f), Vec2(0f, 4180f)), 48f, true))
                roads.add(RoadSegment(listOf(Vec2(W, 820f), Vec2(2620f, 2480f), Vec2(W, 4180f)), 48f, true))
                safeCenter = Vec2(2900f, 2180f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.84f, style = 0, waterGuardX = 2120f..2540f)
            }
            else -> {
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(0f, 3620f), Vec2(1460f, 3460f), Vec2(2720f, 3680f), Vec2(3840f, 3420f), Vec2(W, 3540f)),
                        isPolygon = false, width = 150f
                    )
                )
                val cxs = listOf(300f, 780f, 1260f, 1740f, 2220f, 2700f, 3180f, 3660f, 4140f)
                val cys = listOf(320f, 800f, 1280f, 1760f, 2240f, 2720f, 3200f, 3960f, 4440f)
                cxs.forEachIndexed { i, x -> roads.add(RoadSegment(listOf(Vec2(x, 0f), Vec2(x, W)), if (i == 1 || i == 4 || i == 7) 56f else 32f, i == 1 || i == 4 || i == 7)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y), Vec2(W, y)), if (i == 3 || i == 5) 58f else 32f, i == 3 || i == 5)) }
                roads.add(RoadSegment(listOf(Vec2(120f, 1840f), Vec2(2140f, 1840f), Vec2(4520f, 2640f)), 72f, true))
                roads.add(RoadSegment(listOf(Vec2(240f, 680f), Vec2(1700f, 680f)), 96f, true))
                roads.add(RoadSegment(listOf(Vec2(3580f, 0f), Vec2(3420f, 2380f), Vec2(3840f, W)), 62f, true))
                safeCenter = Vec2(2560f, 2120f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.90f, style = 3, waterGuardY = 3340f..3780f)
            }
        }

        // Escala v7.0: 700–1250 civiles visibles y presupuesto inicial equilibrado
        val scale = kotlin.math.sqrt((node.realPopulation / 600_000.0)).toFloat().coerceIn(1f, 3.6f)
        val startBudget = (2750f * (1f + (scale - 1f) * 0.22f)).toInt()
        val civs = (760f + (scale - 1f) * 185f).toInt().coerceIn(740, 1280)

        return SectorData(
            id = node.id,
            name = node.cityName,
            regionLabel = "${node.department} · ${formatPopulation(node.realPopulation)} hab",
            source = SectorSource.BUNDLED,
            difficulty = node.difficulty,
            latitude = node.lat,
            longitude = node.lon,
            worldSize = W,
            realPopulation = node.realPopulation,
            baseCivilians = civs,
            initialZombies = (node.realPopulation / 10L / 3L).toInt().coerceAtLeast(18_000),
            startingBudget = startBudget,
            roads = roads,
            buildings = buildings,
            waterBodies = waters,
            hiddenOutbreakZones = listOf(
                Vec2(220f, 220f), Vec2(W - 220f, 220f),
                Vec2(220f, W - 220f), Vec2(W - 220f, W - 220f),
                Vec2(W * 0.5f, 200f), Vec2(W * 0.5f, W - 200f),
                Vec2(200f, W * 0.5f), Vec2(W - 200f, W * 0.5f)
            ),
            landmarks = listOf(
                SectorLandmark(node.sectorNames.first, LandmarkKind.CAPITOL, safeCenter.x, safeCenter.y),
                SectorLandmark(node.sectorNames.second, LandmarkKind.STATION, 3360f, 2240f),
                SectorLandmark(node.sectorNames.third, LandmarkKind.HOSPITAL, 960f, 820f)
            ),
            suggestedSafeCenter = safeCenter,
            orderIndex = node.orderIndex
        )
    }

    private fun fillDistinctBlocks(
        buildings: MutableList<BuildingPolygon>,
        xs: List<Float>,
        ys: List<Float>,
        safeCenter: Vec2,
        rng: Random,
        density: Float,
        style: Int,
        waterGuardX: ClosedFloatingPointRange<Float>? = null,
        waterGuardY: ClosedFloatingPointRange<Float>? = null,
        maxAllowedX: Float = W
    ) {
        val allX = listOf(0f) + xs + listOf(W)
        val allY = listOf(0f) + ys + listOf(W)
        for (xi in 0 until allX.size - 1) {
            for (yi in 0 until allY.size - 1) {
                val mx = (allX[xi] + allX[xi + 1]) * 0.5f
                val my = (allY[yi] + allY[yi + 1]) * 0.5f
                if (mx > maxAllowedX) continue
                if (waterGuardX != null && mx in waterGuardX) continue
                if (waterGuardY != null && my in waterGuardY) continue
                if (kotlin.math.hypot(mx - safeCenter.x, my - safeCenter.y) < 220f) continue
                if (my < 760f && mx < 1640f) continue
                if (rng.nextFloat() > density) continue

                val bx = allX[xi] + 52f
                val by = allY[yi] + 52f
                val bw = (allX[xi + 1] - allX[xi]) - 104f
                val bh = (allY[yi + 1] - allY[yi]) - 104f
                if (bw < 80f || bh < 80f) continue

                val centerProximity = 1f - (kotlin.math.hypot(mx - W * 0.5f, my - W * 0.5f) / (W * 0.72f)).coerceIn(0f, 1f)
                fun hTier(): Int {
                    val roll = rng.nextFloat() + centerProximity * 0.42f
                    return when {
                        roll > 1.05f -> 3
                        roll > 0.62f -> 2
                        else -> 1
                    }
                }

                when (style) {
                    0 -> {
                        buildings.add(rect(bx, by, bw * 0.43f, bh * 0.43f, hTier()))
                        buildings.add(rect(bx + bw * 0.53f, by, bw * 0.43f, bh * 0.43f, hTier()))
                        buildings.add(rect(bx, by + bh * 0.53f, bw * 0.90f, bh * 0.41f, hTier()))
                    }
                    1 -> {
                        buildings.add(rect(bx, by, bw * 0.94f, bh * 0.39f, hTier()))
                        buildings.add(rect(bx + 8f, by + bh * 0.53f, bw * 0.43f, bh * 0.41f, hTier()))
                        buildings.add(rect(bx + bw * 0.53f, by + bh * 0.53f, bw * 0.43f, bh * 0.41f, hTier()))
                    }
                    2 -> {
                        buildings.add(rect(bx + 8f, by + 8f, bw * 0.39f, bh * 0.39f, hTier()))
                        buildings.add(rect(bx + bw * 0.53f, by + 8f, bw * 0.40f, bh * 0.39f, hTier()))
                        buildings.add(rect(bx + 8f, by + bh * 0.52f, bw * 0.40f, bh * 0.40f, hTier()))
                        buildings.add(rect(bx + bw * 0.53f, by + bh * 0.52f, bw * 0.40f, bh * 0.40f, hTier()))
                    }
                    else -> {
                        buildings.add(rect(bx, by, bw * 0.43f, bh * 0.43f, hTier()))
                        buildings.add(rect(bx + bw * 0.53f, by, bw * 0.43f, bh * 0.43f, hTier()))
                        buildings.add(rect(bx, by + bh * 0.53f, bw * 0.43f, bh * 0.43f, hTier()))
                        buildings.add(rect(bx + bw * 0.53f, by + bh * 0.53f, bw * 0.43f, bh * 0.43f, hTier()))
                    }
                }
            }
        }
    }

    private fun rect(x: Float, y: Float, w: Float, h: Float, heightLevel: Int = 1) = BuildingPolygon(
        points = listOf(Vec2(x, y), Vec2(x + w, y), Vec2(x + w, y + h), Vec2(x, y + h)),
        heightLevel = heightLevel
    )

    fun formatPopulation(pop: Long): String = when {
        pop >= 1_000_000L -> String.format("%.2f M", pop / 1_000_000.0)
        pop >= 1_000L -> "${pop / 1_000L} mil"
        else -> pop.toString()
    }
}
