package com.example.data.network

import com.example.data.model.BuildingPolygon
import com.example.data.model.LandmarkKind
import com.example.data.model.OsmSearchResult
import com.example.data.model.RoadSegment
import com.example.data.model.SectorData
import com.example.data.model.SectorLandmark
import com.example.data.model.SectorSource
import com.example.data.model.Vec2
import com.example.data.model.WaterBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Cliente OpenStreetMap v3.0:
 * Corrige el recorte a la mitad de ciudades densas (como Bogotá) separando
 * la descarga de vías/agua/hitos y muestreando edificios por 4 cuadrantes.
 */
class OsmClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(14, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

    private val nominatimMutex = Mutex()
    private var lastNominatimCallMs = 0L

    companion object {
        const val WORLD_SIZE = 4800f
        private const val USER_AGENT = "BroteCeroAndroid/6.0 (https://brotecero.app; contact@brotecero.app)"
        private const val NOMINATIM_URL = "https://nominatim.openstreetmap.org/search"
        private val OVERPASS_MIRRORS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter"
        )
    }

    suspend fun searchCities(query: String): Result<List<OsmSearchResult>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Escribe al menos 2 caracteres para buscar."))
        }
        nominatimMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastNominatimCallMs
            if (elapsed < 1050L) delay(1050L - elapsed)
            lastNominatimCallMs = System.currentTimeMillis()

            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "$NOMINATIM_URL?format=json&limit=8&addressdetails=0&extratags=1&accept-language=es&q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IOException("Servicio de mapas no disponible (HTTP ${response.code}).")
                        )
                    }
                    val arr = JSONArray(response.body?.string().orEmpty())
                    val results = ArrayList<OsmSearchResult>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val display = obj.optString("display_name")
                        val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                        val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                        val short = display.split(",").take(2).joinToString(", ").trim().ifEmpty { clean }
                        val type = obj.optString("type", "lugar")
                        val extra = obj.optJSONObject("extratags")
                        val rawPop = extra?.optString("population", "")
                            ?.replace(Regex("[^0-9]"), "")
                            ?.toLongOrNull() ?: 0L
                        val inferredPop = if (rawPop > 10_000L) rawPop else estimatePopulation(short, type)
                        results.add(OsmSearchResult(display, short, lat, lon, type, inferredPop))
                    }
                    // Priorizar centros urbanos/administrativos sobre polígonos aislados
                    val sorted = results.sortedByDescending { item ->
                        when (item.type) {
                            "city", "administrative", "town" -> 3
                            "suburb", "quarter", "neighbourhood" -> 2
                            else -> 1
                        }
                    }
                    Result.success(sorted)
                }
            } catch (e: IOException) {
                Result.failure(IOException("Sin conexión con OpenStreetMap. Usa los sectores offline.", e))
            } catch (e: Exception) {
                Result.failure(IOException("Error interpretando resultados de OpenStreetMap.", e))
            }
        }
    }

    suspend fun fetchSector(
        lat: Double,
        lon: Double,
        name: String,
        radiusMeters: Int = 1400,
        populationHint: Long = 0L
    ): Result<SectorData> = withContext(Dispatchers.IO) {
        val latDelta = radiusMeters / 111_320.0
        val lonScale = max(0.2, cos(lat * PI / 180.0))
        val lonDelta = radiusMeters / (111_320.0 * lonScale)

        val south = lat - latDelta
        val north = lat + latDelta
        val west = lon - lonDelta
        val east = lon + lonDelta
        val midLat = (south + north) * 0.5
        val midLon = (west + east) * 0.5

        val bbox = fmtBox(south, west, north, east)
        val qNW = fmtBox(midLat, west, north, midLon)
        val qNE = fmtBox(midLat, midLon, north, east)
        val qSW = fmtBox(south, west, midLat, midLon)
        val qSE = fmtBox(south, midLon, midLat, east)

        // Capa 1: vías principales y secundarias + agua + hitos reales
        val roadsWaterQuery = """
            [out:json][timeout:25];
            (
              way["highway"~"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential)$"]($bbox);
              way["natural"="water"]($bbox);
              way["waterway"~"^(river|riverbank|canal)$"]($bbox);
              node["amenity"~"^(hospital|townhall|police|fire_station)$"]($bbox);
              node["railway"="station"]($bbox);
              way["building"~"^(hospital|public|civic|cathedral|government|train_station)$"]($bbox);
            );
            out geom;
        """.trimIndent()

        // Capa 2: 4 consultas ligeras independientes por cuadrante (evita timeouts en ciudades enormes como Bogotá)
        val quadBoxes = listOf(qNW, qNE, qSW, qSE)

        var lastError: Throwable? = null
        var roadsRaw: String? = null
        val buildingsRawParts = ArrayList<String>(4)

        for (mirror in OVERPASS_MIRRORS) {
            try {
                roadsRaw = executeOverpass(mirror, roadsWaterQuery)
                if (roadsRaw != null) {
                    for (qb in quadBoxes) {
                        val q = """[out:json][timeout:14];way["building"]($qb);out geom qt 190;"""
                        val part = runCatching { executeOverpass(mirror, q) }.getOrNull()
                        if (!part.isNullOrBlank()) buildingsRawParts.add(part)
                    }
                    break
                }
            } catch (e: Exception) {
                lastError = e
            }
        }

        if (roadsRaw == null) {
            return@withContext Result.failure(lastError ?: IOException("No se pudo descargar el mapa OSM."))
        }

        try {
            val sector = parseOverpassLayers(roadsRaw, buildingsRawParts, name, lat, lon, south, north, west, east, populationHint)
            if (sector.roads.isEmpty()) {
                return@withContext Result.failure(IOException("Esta zona no tiene suficientes calles registradas."))
            }
            Result.success(sector)
        } catch (e: Exception) {
            Result.failure(IOException("No se pudo procesar el sector descargado.", e))
        }
    }

    private fun executeOverpass(mirror: String, query: String): String? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("$mirror?data=$encoded")
            .header("User-Agent", USER_AGENT)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Servidor Overpass ocupado (HTTP ${response.code}).")
            }
            return response.body?.string()
        }
    }

    private fun fmtBox(s: Double, w: Double, n: Double, e: Double): String =
        String.format(Locale.US, "%.6f,%.6f,%.6f,%.6f", s, w, n, e)

    private fun parseOverpassLayers(
        roadsRaw: String,
        buildingsRawParts: List<String>,
        name: String,
        centerLat: Double,
        centerLon: Double,
        south: Double,
        north: Double,
        west: Double,
        east: Double,
        populationHint: Long = 0L
    ): SectorData {
        val latSpan = max(1e-6, north - south)
        val lonSpan = max(1e-6, east - west)

        val majorRoads = ArrayList<RoadSegment>()
        val minorRoads = ArrayList<RoadSegment>()
        val waters = ArrayList<WaterBody>()
        val landmarks = ArrayList<SectorLandmark>()
        val buildings = ArrayList<BuildingPolygon>()
        val seenBuildingIds = HashSet<Long>()

        fun mapCoord(lat: Double, lon: Double): Vec2 {
            val x = (((lon - west) / lonSpan) * WORLD_SIZE).toFloat().coerceIn(-80f, WORLD_SIZE + 80f)
            val y = (((north - lat) / latSpan) * WORLD_SIZE).toFloat().coerceIn(-80f, WORLD_SIZE + 80f)
            return Vec2(x, y)
        }

        // Procesar capa 1: vías, agua e hitos
        val el1 = JSONObject(roadsRaw).optJSONArray("elements") ?: JSONArray()
        for (i in 0 until el1.length()) {
            val el = el1.optJSONObject(i) ?: continue
            val type = el.optString("type")
            val tags = el.optJSONObject("tags") ?: continue

            if (type == "node") {
                val p = mapCoord(el.optDouble("lat"), el.optDouble("lon"))
                if (p.x in 200f..(WORLD_SIZE - 200f) && p.y in 200f..(WORLD_SIZE - 200f)) {
                    val kind = when {
                        tags.optString("amenity") == "hospital" -> LandmarkKind.HOSPITAL
                        tags.optString("railway") == "station" -> LandmarkKind.STATION
                        tags.optString("amenity") == "townhall" -> LandmarkKind.CAPITOL
                        else -> LandmarkKind.SUPPLY_HUB
                    }
                    val lmName = tags.optString("name").ifBlank { kind.label }
                    if (landmarks.none { hypot(it.x - p.x, it.y - p.y) < 380f }) {
                        landmarks.add(SectorLandmark(lmName.take(28), kind, p.x, p.y))
                    }
                }
                continue
            }
            if (type != "way") continue

            val geom = el.optJSONArray("geometry") ?: continue
            if (geom.length() < 2) continue
            val mapped = ArrayList<Vec2>(min(geom.length(), 18))
            val step = max(1, geom.length() / 16)
            var j = 0
            while (j < geom.length()) {
                val pt = geom.optJSONObject(j)
                if (pt != null) mapped.add(mapCoord(pt.optDouble("lat"), pt.optDouble("lon")))
                j += step
            }
            if (mapped.size < 2) continue

            val highway = tags.optString("highway", "")
            val building = tags.optString("building", "")
            val natural = tags.optString("natural", "")
            val waterway = tags.optString("waterway", "")

            when {
                (natural == "water" || waterway == "riverbank") && mapped.size >= 3 && waters.size < 28 -> {
                    waters.add(WaterBody(simplifyPolygon(mapped, 14), isPolygon = true))
                }
                (waterway == "river" || waterway == "canal") && waters.size < 28 -> {
                    waters.add(WaterBody(mapped, isPolygon = false, width = if (waterway == "river") 175f else 100f))
                }
                highway.isNotEmpty() -> {
                    val isMajor = highway in setOf("motorway", "trunk", "primary", "secondary", "tertiary")
                    val width = when (highway) {
                        "motorway", "trunk", "primary" -> 42f
                        "secondary" -> 34f
                        "tertiary" -> 28f
                        else -> 20f
                    }
                    if (isMajor) majorRoads.add(RoadSegment(mapped, width, true))
                    else minorRoads.add(RoadSegment(mapped, width, false))
                }
                building.isNotEmpty() && mapped.size >= 3 -> {
                    val hLvl = parseHeightLevel(tags)
                    val poly = sanitizeBuilding(mapped, hLvl)
                    if (poly != null) {
                        val id = el.optLong("id", -1L)
                        if (id != -1L) seenBuildingIds.add(id)
                        buildings.add(poly)
                        val cx = poly.points.map { it.x }.average().toFloat()
                        val cy = poly.points.map { it.y }.average().toFloat()
                        if (landmarks.none { hypot(it.x - cx, it.y - cy) < 380f }) {
                            val kind = when (building) {
                                "hospital" -> LandmarkKind.HOSPITAL
                                "train_station" -> LandmarkKind.STATION
                                "government", "civic", "cathedral", "public" -> LandmarkKind.CAPITOL
                                else -> LandmarkKind.PLAZA
                            }
                            landmarks.add(SectorLandmark(tags.optString("name").ifBlank { kind.label }.take(28), kind, cx, cy))
                        }
                    }
                }
            }
        }

        // Mantener TODAS las vías principales y muestrear uniformemente las secundarias (cobertura completa del mapa)
        val roads = ArrayList<RoadSegment>(520)
        roads.addAll(majorRoads.take(260))
        val remaining = (500 - roads.size).coerceAtLeast(80)
        if (minorRoads.size <= remaining) {
            roads.addAll(minorRoads)
        } else {
            val stride = minorRoads.size.toFloat() / remaining
            for (k in 0 until remaining) {
                roads.add(minorRoads[(k * stride).toInt().coerceIn(0, minorRoads.lastIndex)])
            }
        }

        // Procesar capa 2: edificios balanceados por 4 cuadrantes independientes
        for (rawPart in buildingsRawParts) {
            val el2 = JSONObject(rawPart).optJSONArray("elements") ?: continue
            for (i in 0 until el2.length()) {
                if (buildings.size >= 620) break
                val el = el2.optJSONObject(i) ?: continue
                if (el.optString("type") != "way") continue
                val id = el.optLong("id", -1L)
                if (id != -1L && !seenBuildingIds.add(id)) continue
                val tags = el.optJSONObject("tags")
                val geom = el.optJSONArray("geometry") ?: continue
                if (geom.length() < 3) continue
                val mapped = ArrayList<Vec2>(min(geom.length(), 10))
                val step = max(1, geom.length() / 8)
                var j = 0
                while (j < geom.length()) {
                    val pt = geom.optJSONObject(j)
                    if (pt != null) mapped.add(mapCoord(pt.optDouble("lat"), pt.optDouble("lon")))
                    j += step
                }
                sanitizeBuilding(mapped, parseHeightLevel(tags))?.let { buildings.add(it) }
            }
        }

        // Híbrido v7.0: si OSM devolvió calles con pocas manzanas (< 150), rellenar manzanas densas evitando vías y ríos.
        if (buildings.size < 150) {
            synthesizeMissingBlocks(buildings, roads, waters)
        }

        val finalLandmarks = ensureThreeLandmarks(landmarks, WORLD_SIZE)
        val density = (buildings.size + roads.size) / 4
        val resolvedPop = when {
            populationHint >= 50_000L -> populationHint
            density > 165 -> 3_500_000L
            density > 110 -> 1_400_000L
            density > 65 -> 650_000L
            else -> 320_000L
        }
        val cityScale = kotlin.math.sqrt((resolvedPop.coerceAtLeast(300_000L) / 600_000.0)).toFloat().coerceIn(1f, 3.6f)
        val slug = "${String.format(Locale.US, "%.3f", centerLat)}_${String.format(Locale.US, "%.3f", centerLon)}"
            .replace(".", "_").replace("-", "m")

        return SectorData(
            id = "osm_v7_$slug",
            name = name.take(36),
            regionLabel = buildString {
                append(com.example.data.local.ColombiaCampaign.formatPopulation(resolvedPop))
                append(" hab · OSM")
                if (waters.isNotEmpty()) append(" · Agua")
            },
            source = SectorSource.OSM,
            difficulty = when {
                resolvedPop >= 6_000_000L -> 5
                resolvedPop >= 2_500_000L -> 4
                resolvedPop >= 1_000_000L -> 3
                resolvedPop >= 500_000L -> 2
                else -> 1
            },
            latitude = centerLat,
            longitude = centerLon,
            worldSize = WORLD_SIZE,
            realPopulation = resolvedPop,
            baseCivilians = (760f + (cityScale - 1f) * 185f).toInt().coerceIn(740, 1280),
            initialZombies = (resolvedPop / 10L / 3L).toInt().coerceAtLeast(18_000),
            startingBudget = (2750f * (1f + (cityScale - 1f) * 0.22f)).toInt(),
            roads = roads,
            buildings = buildings,
            waterBodies = waters,
            hiddenOutbreakZones = listOf(
                Vec2(220f, 220f),
                Vec2(WORLD_SIZE - 220f, 220f),
                Vec2(220f, WORLD_SIZE - 220f),
                Vec2(WORLD_SIZE - 220f, WORLD_SIZE - 220f),
                Vec2(WORLD_SIZE * 0.5f, 200f),
                Vec2(WORLD_SIZE * 0.5f, WORLD_SIZE - 200f),
                Vec2(200f, WORLD_SIZE * 0.5f),
                Vec2(WORLD_SIZE - 200f, WORLD_SIZE * 0.5f)
            ),
            landmarks = finalLandmarks,
            suggestedSafeCenter = Vec2(finalLandmarks[0].x, finalLandmarks[0].y),
            orderIndex = 10,
            savedAtMs = System.currentTimeMillis()
        )
    }

    private fun parseHeightLevel(tags: JSONObject?): Int {
        if (tags == null) return 1
        val levels = tags.optString("building:levels", "").toIntOrNull()
        if (levels != null) {
            return when {
                levels >= 6 -> 3
                levels >= 3 -> 2
                else -> 1
            }
        }
        val bType = tags.optString("building", "")
        return when (bType) {
            "apartments", "commercial", "office", "hotel", "hospital", "tower" -> 3
            "public", "civic", "school", "retail", "industrial" -> 2
            else -> 1
        }
    }

    private fun synthesizeMissingBlocks(
        buildings: MutableList<BuildingPolygon>,
        roads: List<RoadSegment>,
        waters: List<WaterBody>
    ) {
        val step = 280f
        var x = 220f
        while (x < WORLD_SIZE - 220f && buildings.size < 280) {
            var y = 220f
            while (y < WORLD_SIZE - 220f && buildings.size < 280) {
                val nearRoad = roads.any { r -> r.points.any { p -> hypot(p.x - x, p.y - y) < r.width + 64f } }
                val nearWater = waters.any { w -> w.points.any { p -> hypot(p.x - x, p.y - y) < 150f } }
                val nearBldg = buildings.any { b -> hypot(b.points[0].x - x, b.points[0].y - y) < 145f }
                if (!nearRoad && !nearWater && !nearBldg) {
                    val bw = 108f + ((x.toInt() xor y.toInt()) % 46)
                    val bh = 98f + ((x.toInt() + y.toInt()) % 44)
                    val distFromCenter = hypot(x - WORLD_SIZE * 0.5f, y - WORLD_SIZE * 0.5f)
                    val hLvl = when {
                        distFromCenter < 950f -> 3
                        distFromCenter < 1650f -> 2
                        else -> 1
                    }
                    buildings.add(
                        BuildingPolygon(
                            points = listOf(
                                Vec2(x - bw * 0.5f, y - bh * 0.5f),
                                Vec2(x + bw * 0.5f, y - bh * 0.5f),
                                Vec2(x + bw * 0.5f, y + bh * 0.5f),
                                Vec2(x - bw * 0.5f, y + bh * 0.5f)
                            ),
                            heightLevel = hLvl
                        )
                    )
                }
                y += step
            }
            x += step
        }
    }

    private fun sanitizeBuilding(mapped: List<Vec2>, heightLevel: Int = 1): BuildingPolygon? {
        if (mapped.size < 3) return null
        var minX = Float.MAX_VALUE; var maxX = Float.MIN_VALUE
        var minY = Float.MAX_VALUE; var maxY = Float.MIN_VALUE
        for (pt in mapped) {
            minX = min(minX, pt.x); maxX = max(maxX, pt.x)
            minY = min(minY, pt.y); maxY = max(maxY, pt.y)
        }
        val bw = maxX - minX
        val bh = maxY - minY
        return if (bw in 22f..760f && bh in 22f..760f) BuildingPolygon(simplifyPolygon(mapped, 8), heightLevel) else null
    }

    private fun ensureThreeLandmarks(raw: List<SectorLandmark>, w: Float): List<SectorLandmark> {
        val out = ArrayList<SectorLandmark>(3)
        // Preferir centro cercano a la mitad del mapa
        val centerSorted = raw.sortedBy { hypot(it.x - w * 0.5f, it.y - w * 0.5f) }
        for (lm in centerSorted) {
            if (out.size >= 3) break
            if (out.none { hypot(it.x - lm.x, it.y - lm.y) < 620f }) out.add(lm)
        }
        val defaults = listOf(
            SectorLandmark("Capitolio / Centro", LandmarkKind.CAPITOL, w * 0.5f, w * 0.5f),
            SectorLandmark("Estación Central", LandmarkKind.STATION, w * 0.30f, w * 0.32f),
            SectorLandmark("Hospital Metropolitano", LandmarkKind.HOSPITAL, w * 0.72f, w * 0.36f)
        )
        for (def in defaults) {
            if (out.size >= 3) break
            if (out.none { hypot(it.x - def.x, it.y - def.y) < 520f }) out.add(def)
        }
        return out
    }

    private fun simplifyPolygon(points: List<Vec2>, maxPts: Int): List<Vec2> {
        if (points.size <= maxPts) return points
        val out = ArrayList<Vec2>(maxPts)
        val step = points.size.toFloat() / maxPts.toFloat()
        for (i in 0 until maxPts) {
            val idx = (i * step).toInt().coerceIn(0, points.lastIndex)
            val candidate = points[idx]
            if (out.isEmpty() || abs(out.last().x - candidate.x) + abs(out.last().y - candidate.y) > 8f) {
                out.add(candidate)
            }
        }
        return if (out.size >= 3) out else points.take(3)
    }

    private fun estimatePopulation(name: String, type: String): Long {
        val low = name.lowercase(Locale.ROOT)
        return when {
            "beijing" in low || "pekín" in low || "pekin" in low -> 21_890_000L
            "mumbai" in low || "bombay" in low -> 12_440_000L
            "tokyo" in low || "tokio" in low -> 14_000_000L
            "méxico" in low || "mexico" in low -> 9_200_000L
            "bogotá" in low || "bogota" in low -> 7_946_000L
            "medellín" in low || "medellin" in low -> 2_527_000L
            "cali" in low -> 2_270_000L
            "barranquilla" in low -> 1_276_000L
            "cúcuta" in low || "cucuta" in low -> 818_000L
            "bucaramanga" in low -> 618_500L
            type == "city" || type == "administrative" -> 1_200_000L
            type == "town" -> 420_000L
            else -> 600_000L
        }
    }
}
