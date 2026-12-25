package com.example.data.local

import com.example.data.model.BuildingPolygon
import com.example.data.model.LandmarkKind
import com.example.data.model.RoadSegment
import com.example.data.model.SectorData
import com.example.data.model.SectorLandmark
import com.example.data.model.SectorSource
import com.example.data.model.Vec2
import com.example.data.model.WaterBody
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

object SectorCodec {

    fun encodeGeometry(sector: SectorData): String {
        val root = JSONObject()
        val roadsArr = JSONArray()
        for (road in sector.roads) {
            val obj = JSONObject()
            obj.put("w", (road.width * 10f).roundToInt() / 10.0)
            obj.put("m", if (road.isMajor) 1 else 0)
            obj.put("p", encodePoints(road.points))
            roadsArr.put(obj)
        }
        root.put("r", roadsArr)

        val bldgArr = JSONArray()
        val heightArr = JSONArray()
        for (b in sector.buildings) {
            bldgArr.put(encodePoints(b.points))
            heightArr.put(b.heightLevel.coerceIn(1, 3))
        }
        root.put("b", bldgArr)
        root.put("bh", heightArr)

        val waterArr = JSONArray()
        for (w in sector.waterBodies) {
            val obj = JSONObject()
            obj.put("pg", if (w.isPolygon) 1 else 0)
            obj.put("w", w.width.roundToInt())
            obj.put("p", encodePoints(w.points))
            waterArr.put(obj)
        }
        root.put("wa", waterArr)

        val lmArr = JSONArray()
        for (lm in sector.landmarks) {
            val obj = JSONObject()
            obj.put("n", lm.name)
            obj.put("k", lm.kind.name)
            obj.put("x", lm.x.roundToInt())
            obj.put("y", lm.y.roundToInt())
            lmArr.put(obj)
        }
        root.put("lm", lmArr)

        root.put("o", encodePoints(sector.hiddenOutbreakZones))
        root.put("scx", sector.suggestedSafeCenter.x.roundToInt())
        root.put("scy", sector.suggestedSafeCenter.y.roundToInt())
        root.put("pop", sector.realPopulation)
        return root.toString()
    }

    fun decodeToSector(entity: SectorEntity): SectorData {
        val root = JSONObject(entity.geometryJson)
        val roads = ArrayList<RoadSegment>()
        val roadsArr = root.optJSONArray("r") ?: JSONArray()
        for (i in 0 until roadsArr.length()) {
            val obj = roadsArr.optJSONObject(i) ?: continue
            val pts = decodeFlatPoints(obj.optJSONArray("p"))
            if (pts.size >= 2) {
                roads.add(
                    RoadSegment(
                        points = pts,
                        width = obj.optDouble("w", 24.0).toFloat(),
                        isMajor = obj.optInt("m", 0) == 1
                    )
                )
            }
        }

        val buildings = ArrayList<BuildingPolygon>()
        val bldgArr = root.optJSONArray("b") ?: JSONArray()
        val heightArr = root.optJSONArray("bh")
        for (i in 0 until bldgArr.length()) {
            val pts = decodeFlatPoints(bldgArr.optJSONArray(i))
            if (pts.size >= 3) {
                val h = heightArr?.optInt(i, 0)?.takeIf { it in 1..3 } ?: (((i * 7 + pts.size) % 3) + 1)
                buildings.add(BuildingPolygon(pts, h))
            }
        }

        val waters = ArrayList<WaterBody>()
        val waterArr = root.optJSONArray("wa") ?: JSONArray()
        for (i in 0 until waterArr.length()) {
            val obj = waterArr.optJSONObject(i) ?: continue
            val pts = decodeFlatPoints(obj.optJSONArray("p"))
            if (pts.size >= 2) {
                waters.add(
                    WaterBody(
                        points = pts,
                        isPolygon = obj.optInt("pg", 1) == 1,
                        width = obj.optDouble("w", 130.0).toFloat()
                    )
                )
            }
        }

        val landmarks = ArrayList<SectorLandmark>()
        val lmArr = root.optJSONArray("lm") ?: JSONArray()
        for (i in 0 until lmArr.length()) {
            val obj = lmArr.optJSONObject(i) ?: continue
            val kind = runCatching { LandmarkKind.valueOf(obj.optString("k")) }.getOrDefault(LandmarkKind.PLAZA)
            landmarks.add(
                SectorLandmark(
                    name = obj.optString("n", kind.label),
                    kind = kind,
                    x = obj.optDouble("x", entity.worldSize * 0.5).toFloat(),
                    y = obj.optDouble("y", entity.worldSize * 0.5).toFloat()
                )
            )
        }

        val outbreaks = decodeFlatPoints(root.optJSONArray("o"))
        val scx = root.optDouble("scx", entity.worldSize * 0.5).toFloat()
        val scy = root.optDouble("scy", entity.worldSize * 0.5).toFloat()
        val realPop = root.optLong("pop", 618_500L).coerceAtLeast(100_000L)
        val src = runCatching { SectorSource.valueOf(entity.source) }.getOrDefault(SectorSource.OSM)

        return SectorData(
            id = entity.id,
            name = entity.name,
            regionLabel = entity.regionLabel,
            source = src,
            difficulty = entity.difficulty,
            latitude = entity.latitude,
            longitude = entity.longitude,
            worldSize = entity.worldSize,
            realPopulation = realPop,
            baseCivilians = entity.baseCivilians,
            initialZombies = entity.initialZombies,
            startingBudget = entity.startingBudget,
            roads = roads,
            buildings = buildings,
            waterBodies = waters,
            hiddenOutbreakZones = outbreaks.ifEmpty {
                listOf(
                    Vec2(180f, 180f),
                    Vec2(entity.worldSize - 180f, 180f),
                    Vec2(180f, entity.worldSize - 180f),
                    Vec2(entity.worldSize - 180f, entity.worldSize - 180f)
                )
            },
            landmarks = landmarks,
            suggestedSafeCenter = Vec2(scx, scy),
            orderIndex = entity.orderIndex,
            savedAtMs = entity.savedAtMs,
            cacheSizeBytes = entity.cacheSizeBytes
        )
    }

    fun toEntity(sector: SectorData): SectorEntity {
        val json = encodeGeometry(sector)
        val size = json.toByteArray(Charsets.UTF_8).size
        return SectorEntity(
            id = sector.id,
            name = sector.name,
            regionLabel = sector.regionLabel,
            source = sector.source.name,
            difficulty = sector.difficulty,
            latitude = sector.latitude,
            longitude = sector.longitude,
            worldSize = sector.worldSize,
            baseCivilians = sector.baseCivilians,
            initialZombies = sector.initialZombies,
            startingBudget = sector.startingBudget,
            hasWater = sector.hasWater,
            geometryJson = json,
            orderIndex = sector.orderIndex,
            savedAtMs = if (sector.savedAtMs > 0L) sector.savedAtMs else System.currentTimeMillis(),
            cacheSizeBytes = size
        )
    }

    private fun encodePoints(points: List<Vec2>): JSONArray {
        val pts = JSONArray()
        for (p in points) {
            pts.put(p.x.roundToInt())
            pts.put(p.y.roundToInt())
        }
        return pts
    }

    private fun decodeFlatPoints(arr: JSONArray?): List<Vec2> {
        if (arr == null || arr.length() < 2) return emptyList()
        val list = ArrayList<Vec2>(arr.length() / 2)
        var i = 0
        while (i + 1 < arr.length()) {
            list.add(Vec2(arr.optDouble(i).toFloat(), arr.optDouble(i + 1).toFloat()))
            i += 2
        }
        return list
    }
}
