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
    private const val W = 3600f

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
            sectorNames = Triple("Parque García Rovira", "Cabecera del Llano", "Aeropuerto Palonegro")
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
            sectorNames = Triple("Parque Santander", "Malecón Río Pamplonita", "Aeropuerto Camilo Daza")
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
            sectorNames = Triple("Paseo Bolívar", "Malecón Río Magdalena", "Aeropuerto E. Cortissoz")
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
            sectorNames = Triple("Plaza de Cayzedo", "Bulevar del Río Cali", "Terminal de Cali")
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
            sectorNames = Triple("La Alpujarra", "Eje Río Medellín", "Aeropuerto Olaya Herrera")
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
            radiusMeters = 1500
        )
    )

    val cities: List<SectorData> by lazy {
        nodes.map { buildCitySector(it) }
    }

    /**
     * Genera la base offline estructurada a la geografía real de cada ciudad colombiana
     * (avenidas, río navegable si aplica, plaza central y pista de aeropuerto), mientras
     * que al pulsar "Cargar Mapa Real OSM" se reemplaza/actualiza con calles reales de OpenStreetMap.
     */
    private fun buildCitySector(node: ColombiaCityNode): SectorData {
        val rng = Random(node.id.hashCode().toLong() * 31L + 77L)
        val roads = ArrayList<RoadSegment>()
        val buildings = ArrayList<BuildingPolygon>()
        val waters = ArrayList<WaterBody>()

        val safeCenter: Vec2
        when (node.id) {
            "col_bucaramanga" -> {
                // Meseta de Bucaramanga: avenidas inclinadas, Carrera 27/33 y Parque García Rovira al occidente
                val cxs = listOf(420f, 920f, 1460f, 2020f, 2560f, 3080f)
                val cys = listOf(480f, 1020f, 1580f, 2140f, 2700f, 3200f)
                cxs.forEachIndexed { i, x -> roads.add(RoadSegment(listOf(Vec2(x - 140f, 0f), Vec2(x + 120f, W)), if (i == 2 || i == 4) 50f else 32f, i == 2 || i == 4)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y + 80f), Vec2(W, y - 90f)), if (i == 1 || i == 3) 46f else 30f, i == 1 || i == 3)) }
                roads.add(RoadSegment(listOf(Vec2(320f, 3300f), Vec2(1680f, 1780f), Vec2(3320f, 460f)), 58f, true))
                safeCenter = Vec2(1380f, 1840f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.65f, style = 0)
            }
            "col_cucuta" -> {
                // Cúcuta: retícula fronteriza compacta al oeste + Río Pamplonita al este con 4 puentes
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(2460f, 0f), Vec2(2360f, 960f), Vec2(2520f, 1960f), Vec2(2400f, 2860f), Vec2(2480f, W)),
                        isPolygon = false, width = 160f
                    )
                )
                val cxs = listOf(380f, 840f, 1300f, 1760f, 2180f, 2940f, 3320f)
                val cys = listOf(420f, 940f, 1460f, 1980f, 2500f, 3020f)
                cxs.forEachIndexed { i, x -> roads.add(RoadSegment(listOf(Vec2(x, 0f), Vec2(x, W)), if (i == 2 || i == 4) 48f else 32f, i == 2 || i == 4)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y), Vec2(W, y)), if (i % 2 == 1) 50f else 34f, i % 2 == 1)) }
                roads.add(RoadSegment(listOf(Vec2(420f, 520f), Vec2(1380f, 520f)), 76f, true)) // Camilo Daza
                safeCenter = Vec2(1530f, 1720f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.72f, style = 1, waterGuardX = 2320f..2620f)
            }
            "col_barranquilla" -> {
                // Barranquilla: estuario del Río Magdalena al este + avenidas radiales desde Paseo Bolívar
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(2920f, 0f), Vec2(W, 0f), Vec2(W, W), Vec2(2720f, W), Vec2(2800f, 2320f), Vec2(3020f, 1180f)),
                        isPolygon = true
                    )
                )
                safeCenter = Vec2(1620f, 1860f)
                // Anillos y avenidas radiales características del puerto caribeño
                val rads = listOf(0f, 38f, 76f, 118f, 158f, 196f, 235f, 275f, 316f)
                for (deg in rads) {
                    val a = deg * (PI.toFloat() / 180f)
                    roads.add(RoadSegment(listOf(safeCenter, Vec2((safeCenter.x + cos(a) * 1950f).coerceIn(0f, W), (safeCenter.y + sin(a) * 1950f).coerceIn(0f, W))), 42f, deg == 0f || deg == 118f || deg == 235f))
                }
                for (ring in listOf(580f, 1080f, 1560f)) {
                    val pts = (0..18).map { k ->
                        val a = k * (2f * PI.toFloat() / 18f)
                        Vec2((safeCenter.x + cos(a) * ring).coerceIn(0f, 2740f), (safeCenter.y + sin(a) * ring).coerceIn(0f, W))
                    }
                    roads.add(RoadSegment(pts, if (ring == 1080f) 52f else 36f, ring == 1080f))
                }
                val cxs = listOf(320f, 820f, 1320f, 1820f, 2320f, 2660f)
                val cys = listOf(360f, 860f, 1380f, 1900f, 2420f, 2940f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.62f, style = 2, maxAllowedX = 2660f)
            }
            "col_cali" -> {
                // Cali: Río Cali/Cauca atravesando de oeste a este + manzanas alargadas y Autopista Sur
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(0f, 2120f), Vec2(920f, 2060f), Vec2(1800f, 1920f), Vec2(2680f, 2080f), Vec2(W, 1960f)),
                        isPolygon = false, width = 185f
                    )
                )
                val cxs = listOf(360f, 960f, 1560f, 2160f, 2760f, 3280f)
                val cys = listOf(340f, 760f, 1180f, 1600f, 2360f, 2820f, 3260f)
                cxs.forEachIndexed { i, x -> roads.add(RoadSegment(listOf(Vec2(x, 0f), Vec2(x, W)), if (i == 1 || i == 3) 48f else 34f, i == 1 || i == 3)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y), Vec2(W, y)), if (i == 2 || i == 4) 52f else 32f, i == 2 || i == 4)) }
                roads.add(RoadSegment(listOf(Vec2(120f, 2900f), Vec2(1800f, 1560f), Vec2(3480f, 440f)), 58f, true))
                safeCenter = Vec2(1860f, 1390f)
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.70f, style = 1, waterGuardY = 1820f..2240f)
            }
            "col_medellin" -> {
                // Medellín: Valle de Aburrá con Río Medellín como eje central norte-sur y laderas diagonales
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(1740f, 0f), Vec2(1690f, 900f), Vec2(1780f, 1800f), Vec2(1710f, 2700f), Vec2(1760f, W)),
                        isPolygon = false, width = 195f
                    )
                )
                // Autopista Regional a ambos lados del río
                roads.add(RoadSegment(listOf(Vec2(1520f, 0f), Vec2(1560f, W)), 58f, true))
                roads.add(RoadSegment(listOf(Vec2(1960f, 0f), Vec2(1940f, W)), 58f, true))
                val cxs = listOf(280f, 700f, 1120f, 1540f, 1960f, 2380f, 2820f, 3240f)
                val cys = listOf(380f, 880f, 1380f, 1880f, 2380f, 2880f, 3320f)
                cxs.forEach { x -> if (x != 1540f && x != 1960f) roads.add(RoadSegment(listOf(Vec2(x, 0f), Vec2(x, W)), 32f, false)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y), Vec2(W, y)), if (i == 2 || i == 4) 50f else 34f, i == 2 || i == 4)) }
                roads.add(RoadSegment(listOf(Vec2(0f, 620f), Vec2(1540f, 1880f), Vec2(0f, 3140f)), 46f, true))
                roads.add(RoadSegment(listOf(Vec2(W, 620f), Vec2(1960f, 1880f), Vec2(W, 3140f)), 46f, true))
                safeCenter = Vec2(2170f, 1630f) // La Alpujarra / lado oriental
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.78f, style = 0, waterGuardX = 1580f..1910f)
            }
            else -> {
                // Bogotá, D.C.: gran metrópoli — Carreras 7ª/10ª/14ª/30ª/68ª, Calle 26 El Dorado y Parque Simón Bolívar despejado
                waters.add(
                    WaterBody(
                        points = listOf(Vec2(0f, 2720f), Vec2(1100f, 2600f), Vec2(2040f, 2760f), Vec2(2880f, 2560f), Vec2(W, 2660f)),
                        isPolygon = false, width = 125f
                    )
                )
                val cxs = listOf(220f, 600f, 980f, 1360f, 1740f, 2120f, 2500f, 2880f, 3260f)
                val cys = listOf(260f, 640f, 1020f, 1400f, 1780f, 2160f, 2540f, 3040f, 3400f)
                cxs.forEachIndexed { i, x -> roads.add(RoadSegment(listOf(Vec2(x, 0f), Vec2(x, W)), if (i == 1 || i == 4 || i == 7) 52f else 30f, i == 1 || i == 4 || i == 7)) }
                cys.forEachIndexed { i, y -> roads.add(RoadSegment(listOf(Vec2(0f, y), Vec2(W, y)), if (i == 3 || i == 5) 56f else 30f, i == 3 || i == 5)) }
                // Avenida El Dorado (Calle 26) hacia el Aeropuerto El Dorado
                roads.add(RoadSegment(listOf(Vec2(80f, 1400f), Vec2(1600f, 1400f), Vec2(3380f, 1980f)), 68f, true))
                // Pista El Dorado al noroeste
                roads.add(RoadSegment(listOf(Vec2(180f, 520f), Vec2(1280f, 520f)), 88f, true))
                // Caracas / Carrera Séptima diagonal al sur
                roads.add(RoadSegment(listOf(Vec2(2680f, 0f), Vec2(2560f, 1780f), Vec2(2880f, W)), 58f, true))
                safeCenter = Vec2(1930f, 1590f) // Eje Centro / La Esmeralda
                fillDistinctBlocks(buildings, cxs, cys, safeCenter, rng, density = 0.86f, style = 3, waterGuardY = 2500f..2820f)
            }
        }

        // Presupuesto proporcional + más civiles para mayor escala urbana
        val scale = kotlin.math.sqrt((node.realPopulation / 600_000.0)).toFloat().coerceIn(1f, 4.2f)
        val startBudget = (1850f * (1f + (scale - 1f) * 0.55f)).toInt()
        val civs = (460f * (1f + (scale - 1f) * 0.25f)).toInt().coerceIn(460, 680)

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
                Vec2(180f, 180f), Vec2(W - 180f, 180f),
                Vec2(180f, W - 180f), Vec2(W - 180f, W - 180f),
                Vec2(W * 0.5f, 160f), Vec2(W * 0.5f, W - 160f),
                Vec2(160f, W * 0.5f), Vec2(W - 160f, W * 0.5f)
            ),
            landmarks = listOf(
                SectorLandmark(node.sectorNames.first, LandmarkKind.CAPITOL, safeCenter.x, safeCenter.y),
                SectorLandmark(node.sectorNames.second, LandmarkKind.STATION, 2520f, 1680f),
                SectorLandmark(node.sectorNames.third, LandmarkKind.HOSPITAL, 740f, 620f)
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
                if (kotlin.math.hypot(mx - safeCenter.x, my - safeCenter.y) < 210f) continue
                if (my < 640f && mx < 1260f) continue
                if (rng.nextFloat() > density) continue

                val bx = allX[xi] + 52f
                val by = allY[yi] + 52f
                val bw = (allX[xi + 1] - allX[xi]) - 104f
                val bh = (allY[yi + 1] - allY[yi]) - 104f
                if (bw < 78f || bh < 78f) continue

                when (style) {
                    0 -> { // Laderas / bloques mixtos en L
                        buildings.add(rect(bx, by, bw * 0.42f, bh * 0.90f))
                        buildings.add(rect(bx + bw * 0.52f, by, bw * 0.46f, bh * 0.42f))
                    }
                    1 -> { // Manzanas rectangulares alargadas
                        buildings.add(rect(bx, by, bw * 0.92f, bh * 0.36f))
                        buildings.add(rect(bx + 10f, by + bh * 0.54f, bw * 0.88f, bh * 0.38f))
                    }
                    2 -> { // Patios / torres costeras separadas
                        buildings.add(rect(bx + 10f, by + 10f, bw * 0.36f, bh * 0.36f))
                        buildings.add(rect(bx + bw * 0.56f, by + bh * 0.48f, bw * 0.38f, bh * 0.40f))
                    }
                    else -> { // Metrópoli densa de 4 esquinas (Bogotá)
                        buildings.add(rect(bx, by, bw * 0.42f, bh * 0.42f))
                        buildings.add(rect(bx + bw * 0.54f, by, bw * 0.44f, bh * 0.42f))
                        buildings.add(rect(bx, by + bh * 0.54f, bw * 0.42f, bh * 0.42f))
                        buildings.add(rect(bx + bw * 0.54f, by + bh * 0.54f, bw * 0.44f, bh * 0.42f))
                    }
                }
            }
        }
    }

    private fun rect(x: Float, y: Float, w: Float, h: Float) = BuildingPolygon(
        listOf(Vec2(x, y), Vec2(x + w, y), Vec2(x + w, y + h), Vec2(x, y + h))
    )

    fun formatPopulation(pop: Long): String = when {
        pop >= 1_000_000L -> String.format("%.2f M", pop / 1_000_000.0)
        pop >= 1_000L -> "${pop / 1_000L} mil"
        else -> pop.toString()
    }
}
