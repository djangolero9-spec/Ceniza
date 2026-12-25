package com.example.game.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.model.BuildingPolygon
import com.example.data.model.QualityProfile
import com.example.data.model.SectorData
import com.example.data.model.Vec2
import com.example.data.model.WaterBody
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Mapa táctico 3600×3600 v4.0 con:
 * - Doble Flow Field Dijkstra real (72×72):
 *   1) Terrestre: evita agua (salvo puentes) y prioriza calles anchas; civiles, autobús, tanques y zombis verdes/naranjas/brutos.
 *   2) Anfibio: cruza ríos/lagos directamente; zombis morados.
 * - Destrucción real de edificios: al colapsar un edificio, limpia su máscara de colisión y abre atajos al instante.
 */
class WorldMapSystem(val sector: SectorData) {
    val worldSize: Float = sector.worldSize
    private val gridDim = 180
    private val cellSize = worldSize / gridDim // 20 m por celda

    private val buildingMask = BooleanArray(gridDim * gridDim)
    private val waterMask = BooleanArray(gridDim * gridDim)
    private val roadMask = BooleanArray(gridDim * gridDim)

    // Doble Flow Field 72×72 con Dijkstra usando min-heap propio (cero garbage en hot-path)
    val flowDim = 72
    private val flowCell = worldSize / flowDim
    private val totalFlow = flowDim * flowDim

    private val landBlocked = BooleanArray(totalFlow)
    private val amphBlocked = BooleanArray(totalFlow)
    private val flowRoad = BooleanArray(totalFlow)

    private val landDist = IntArray(totalFlow)
    private val landDirX = FloatArray(totalFlow)
    private val landDirY = FloatArray(totalFlow)

    private val amphDist = IntArray(totalFlow)
    private val amphDirX = FloatArray(totalFlow)
    private val amphDirY = FloatArray(totalFlow)

    private val heapNode = IntArray(totalFlow * 2)
    private val heapDist = IntArray(totalFlow * 2)
    private var heapSize = 0

    var terrainDirty: Boolean = false

    init {
        for (w in sector.waterBodies) rasterizeWater(w)
        for (r in sector.roads) rasterizeRoad(r.points, r.width * 0.72f)
        for (b in sector.buildings) rasterizeBuilding(b, value = true)
        buildFlowTerrainFlags()
    }

    private fun idx(gx: Int, gy: Int): Int = gy * gridDim + gx

    private fun buildFlowTerrainFlags() {
        for (fy in 0 until flowDim) {
            for (fx in 0 until flowDim) {
                val wx = (fx + 0.5f) * flowCell
                val wy = (fy + 0.5f) * flowCell
                var landOk = 0
                var amphOk = 0
                var roadHits = 0
                val offsets = floatArrayOf(-14f, 0f, 14f)
                for (oy in offsets) {
                    for (ox in offsets) {
                        val sx = (wx + ox).coerceIn(10f, worldSize - 10f)
                        val sy = (wy + oy).coerceIn(10f, worldSize - 10f)
                        if (isWalkable(sx, sy)) landOk++
                        if (isWalkableAmphibious(sx, sy)) amphOk++
                        if (isRoad(sx, sy)) roadHits++
                    }
                }
                val fi = fy * flowDim + fx
                // Umbral tolerante para que callejones urbanos densos nunca se sellen
                landBlocked[fi] = landOk == 0
                amphBlocked[fi] = amphOk == 0
                flowRoad[fi] = roadHits > 0
            }
        }
        terrainDirty = false
    }

    fun destroyBuildingArea(points: List<Vec2>) {
        if (points.size < 3) return
        rasterizeBuilding(BuildingPolygon(points), value = false)
        terrainDirty = true
    }

    fun rebuildFlowFields(targets: List<Vec2>) {
        if (terrainDirty) buildFlowTerrainFlags()
        computeField(targets, landBlocked, landDist, landDirX, landDirY, preferRoads = true)
        computeField(targets, amphBlocked, amphDist, amphDirX, amphDirY, preferRoads = false)
    }

    private fun heapPush(node: Int, dist: Int) {
        if (heapSize >= heapNode.size) return
        var i = heapSize++
        heapNode[i] = node
        heapDist[i] = dist
        while (i > 0) {
            val p = (i - 1) ushr 1
            if (heapDist[p] <= heapDist[i]) break
            val tn = heapNode[p]; val td = heapDist[p]
            heapNode[p] = heapNode[i]; heapDist[p] = heapDist[i]
            heapNode[i] = tn; heapDist[i] = td
            i = p
        }
    }

    private fun heapPop(): Int {
        val top = heapNode[0]
        val lastIdx = --heapSize
        if (lastIdx > 0) {
            heapNode[0] = heapNode[lastIdx]
            heapDist[0] = heapDist[lastIdx]
            var i = 0
            while (true) {
                val l = (i shl 1) + 1
                val r = l + 1
                var s = i
                if (l < heapSize && heapDist[l] < heapDist[s]) s = l
                if (r < heapSize && heapDist[r] < heapDist[s]) s = r
                if (s == i) break
                val tn = heapNode[s]; val td = heapDist[s]
                heapNode[s] = heapNode[i]; heapDist[s] = heapDist[i]
                heapNode[i] = tn; heapDist[i] = td
                i = s
            }
        }
        return top
    }

    private fun computeField(
        targets: List<Vec2>,
        blocked: BooleanArray,
        distOut: IntArray,
        dirXOut: FloatArray,
        dirYOut: FloatArray,
        preferRoads: Boolean
    ) {
        distOut.fill(Int.MAX_VALUE)
        dirXOut.fill(0f)
        dirYOut.fill(0f)
        if (targets.isEmpty()) return

        heapSize = 0
        for (t in targets) {
            var tx = floor(t.x / flowCell).toInt().coerceIn(0, flowDim - 1)
            var ty = floor(t.y / flowCell).toInt().coerceIn(0, flowDim - 1)
            // Si la meta cae justo dentro de un edificio, sembrar la celda libre adyacente
            if (blocked[ty * flowDim + tx]) {
                val adj = findNearestOpenFlowCell(tx, ty, blocked)
                tx = adj.first; ty = adj.second
            }
            val ti = ty * flowDim + tx
            if (distOut[ti] != 0) {
                distOut[ti] = 0
                heapPush(ti, 0)
            }
        }

        val dxs = intArrayOf(-1, 1, 0, 0, -1, 1, -1, 1)
        val dys = intArrayOf(0, 0, -1, 1, -1, -1, 1, 1)

        while (heapSize > 0) {
            val dCur = heapDist[0]
            val cur = heapPop()
            if (dCur != distOut[cur]) continue
            val cx = cur % flowDim
            val cy = cur / flowDim
            for (dir in 0 until 8) {
                val nx = cx + dxs[dir]
                val ny = cy + dys[dir]
                if (nx !in 0 until flowDim || ny !in 0 until flowDim) continue
                val ni = ny * flowDim + nx
                if (blocked[ni]) continue
                val baseStep = if (dir < 4) 10 else 14
                val cost = if (preferRoads && flowRoad[ni]) baseStep - 3 else baseStep + (if (preferRoads) 3 else 0)
                val nd = dCur + cost
                if (nd < distOut[ni]) {
                    distOut[ni] = nd
                    heapPush(ni, nd)
                }
            }
        }

        // Vector suavizado apuntando hacia el vecino de menor distancia
        for (fy in 0 until flowDim) {
            for (fx in 0 until flowDim) {
                val fi = fy * flowDim + fx
                val myD = distOut[fi]
                var bestD = myD
                var vx = 0f
                var vy = 0f
                for (dir in 0 until 8) {
                    val nx = fx + dxs[dir]
                    val ny = fy + dys[dir]
                    if (nx !in 0 until flowDim || ny !in 0 until flowDim) continue
                    val nd = distOut[ny * flowDim + nx]
                    if (nd < bestD) {
                        bestD = nd
                        vx = dxs[dir].toFloat()
                        vy = dys[dir].toFloat()
                    }
                }
                if (vx == 0f && vy == 0f && myD == Int.MAX_VALUE) {
                    // Respaldo de dirección directa hacia la primera meta si una celda quedó aislada
                    val t = targets.first()
                    vx = t.x - (fx + 0.5f) * flowCell
                    vy = t.y - (fy + 0.5f) * flowCell
                }
                val len = hypot(vx, vy)
                if (len > 0.01f) {
                    dirXOut[fi] = vx / len
                    dirYOut[fi] = vy / len
                }
            }
        }
    }

    private fun findNearestOpenFlowCell(sx: Int, sy: Int, blocked: BooleanArray): Pair<Int, Int> {
        for (r in 1..6) {
            for (dy in -r..r) {
                for (dx in -r..r) {
                    val nx = (sx + dx).coerceIn(0, flowDim - 1)
                    val ny = (sy + dy).coerceIn(0, flowDim - 1)
                    if (!blocked[ny * flowDim + nx]) return nx to ny
                }
            }
        }
        return sx to sy
    }

    fun sampleLandFlowDir(x: Float, y: Float): Vec2? {
        val fx = floor(x / flowCell).toInt().coerceIn(0, flowDim - 1)
        val fy = floor(y / flowCell).toInt().coerceIn(0, flowDim - 1)
        val fi = fy * flowDim + fx
        val dx = landDirX[fi]
        val dy = landDirY[fi]
        return if (dx == 0f && dy == 0f) null else Vec2(dx, dy)
    }

    fun sampleAmphibiousFlowDir(x: Float, y: Float): Vec2? {
        val fx = floor(x / flowCell).toInt().coerceIn(0, flowDim - 1)
        val fy = floor(y / flowCell).toInt().coerceIn(0, flowDim - 1)
        val fi = fy * flowDim + fx
        val dx = amphDirX[fi]
        val dy = amphDirY[fi]
        return if (dx == 0f && dy == 0f) null else Vec2(dx, dy)
    }

    // Alias de compatibilidad
    fun sampleFlowDir(x: Float, y: Float): Vec2? = sampleLandFlowDir(x, y)

    fun isRoad(x: Float, y: Float): Boolean {
        val gx = floor(x / cellSize).toInt()
        val gy = floor(y / cellSize).toInt()
        if (gx !in 0 until gridDim || gy !in 0 until gridDim) return false
        return roadMask[idx(gx, gy)]
    }

    fun isBuilding(x: Float, y: Float): Boolean {
        val gx = floor(x / cellSize).toInt()
        val gy = floor(y / cellSize).toInt()
        if (gx !in 0 until gridDim || gy !in 0 until gridDim) return false
        return buildingMask[idx(gx, gy)]
    }

    fun isWater(x: Float, y: Float): Boolean {
        val gx = floor(x / cellSize).toInt()
        val gy = floor(y / cellSize).toInt()
        if (gx !in 0 until gridDim || gy !in 0 until gridDim) return false
        return waterMask[idx(gx, gy)]
    }

    fun isBridge(x: Float, y: Float): Boolean {
        val gx = floor(x / cellSize).toInt()
        val gy = floor(y / cellSize).toInt()
        if (gx !in 0 until gridDim || gy !in 0 until gridDim) return false
        val k = idx(gx, gy)
        return waterMask[k] && roadMask[k]
    }

    fun isNavigableWater(x: Float, y: Float): Boolean {
        if (x < 60f || y < 60f || x > worldSize - 60f || y > worldSize - 60f) return false
        return isWater(x, y) && !isBridge(x, y)
    }

    fun isWalkable(x: Float, y: Float): Boolean {
        if (x < 24f || y < 24f || x > worldSize - 24f || y > worldSize - 24f) return false
        val gx = floor(x / cellSize).toInt()
        val gy = floor(y / cellSize).toInt()
        if (gx !in 0 until gridDim || gy !in 0 until gridDim) return false
        val k = idx(gx, gy)
        if (buildingMask[k]) return false
        if (waterMask[k] && !roadMask[k]) return false
        return true
    }

    /** Los zombis morados anfibios pueden nadar ríos/agua, solo evitan edificios intactos. */
    fun isWalkableAmphibious(x: Float, y: Float): Boolean {
        if (x < 24f || y < 24f || x > worldSize - 24f || y > worldSize - 24f) return false
        val gx = floor(x / cellSize).toInt()
        val gy = floor(y / cellSize).toInt()
        if (gx !in 0 until gridDim || gy !in 0 until gridDim) return false
        return !buildingMask[idx(gx, gy)]
    }

    fun canPlaceRooftop(x: Float, y: Float): Boolean =
        x in 40f..(worldSize - 40f) && y in 40f..(worldSize - 40f) && isBuilding(x, y)

    fun canPlaceGround(x: Float, y: Float): Boolean = isWalkable(x, y)

    fun findNearestWalkable(startX: Float, startY: Float): Vec2 {
        val sx = startX.coerceIn(40f, worldSize - 40f)
        val sy = startY.coerceIn(40f, worldSize - 40f)
        if (isWalkable(sx, sy)) return Vec2(sx, sy)
        var r = 24f
        while (r <= 520f) {
            for (i in 0 until 16) {
                val a = (i / 16f) * 6.2831855f
                val tx = (sx + cos(a) * r).coerceIn(40f, worldSize - 40f)
                val ty = (sy + sin(a) * r).coerceIn(40f, worldSize - 40f)
                if (isWalkable(tx, ty)) return Vec2(tx, ty)
            }
            r += 24f
        }
        return Vec2(worldSize * 0.5f, worldSize * 0.5f)
    }

    fun findNearestNavigableWater(startX: Float, startY: Float): Vec2? {
        if (isNavigableWater(startX, startY)) return Vec2(startX, startY)
        var r = 28f
        while (r <= 560f) {
            for (i in 0 until 16) {
                val a = (i / 16f) * 6.2831855f
                val tx = (startX + cos(a) * r).coerceIn(60f, worldSize - 60f)
                val ty = (startY + sin(a) * r).coerceIn(60f, worldSize - 60f)
                if (isNavigableWater(tx, ty)) return Vec2(tx, ty)
            }
            r += 28f
        }
        return null
    }

    private fun rasterizeBuilding(poly: BuildingPolygon, value: Boolean) {
        val pts = poly.points
        if (pts.size < 3) return
        var minX = Float.MAX_VALUE; var maxX = Float.MIN_VALUE
        var minY = Float.MAX_VALUE; var maxY = Float.MIN_VALUE
        for (p in pts) {
            minX = min(minX, p.x); maxX = max(maxX, p.x)
            minY = min(minY, p.y); maxY = max(maxY, p.y)
        }
        val x0 = floor(minX / cellSize).toInt().coerceIn(0, gridDim - 1)
        val x1 = floor(maxX / cellSize).toInt().coerceIn(0, gridDim - 1)
        val y0 = floor(minY / cellSize).toInt().coerceIn(0, gridDim - 1)
        val y1 = floor(maxY / cellSize).toInt().coerceIn(0, gridDim - 1)
        for (gy in y0..y1) {
            val py = (gy + 0.5f) * cellSize
            for (gx in x0..x1) {
                val px = (gx + 0.5f) * cellSize
                if (pointInPoly(px, py, pts)) buildingMask[idx(gx, gy)] = value
            }
        }
    }

    private fun rasterizeWater(water: WaterBody) {
        if (water.isPolygon && water.points.size >= 3) {
            val pts = water.points
            var minX = Float.MAX_VALUE; var maxX = Float.MIN_VALUE
            var minY = Float.MAX_VALUE; var maxY = Float.MIN_VALUE
            for (p in pts) {
                minX = min(minX, p.x); maxX = max(maxX, p.x)
                minY = min(minY, p.y); maxY = max(maxY, p.y)
            }
            val x0 = floor(minX / cellSize).toInt().coerceIn(0, gridDim - 1)
            val x1 = floor(maxX / cellSize).toInt().coerceIn(0, gridDim - 1)
            val y0 = floor(minY / cellSize).toInt().coerceIn(0, gridDim - 1)
            val y1 = floor(maxY / cellSize).toInt().coerceIn(0, gridDim - 1)
            for (gy in y0..y1) {
                val py = (gy + 0.5f) * cellSize
                for (gx in x0..x1) {
                    val px = (gx + 0.5f) * cellSize
                    if (pointInPoly(px, py, pts)) waterMask[idx(gx, gy)] = true
                }
            }
        } else {
            val halfW = water.width * 0.5f
            for (i in 0 until water.points.lastIndex) {
                stampLine(water.points[i], water.points[i + 1], halfW, waterMask)
            }
        }
    }

    private fun rasterizeRoad(points: List<Vec2>, halfWidth: Float) {
        for (i in 0 until points.lastIndex) {
            stampLine(points[i], points[i + 1], max(halfWidth, 18f), roadMask)
        }
    }

    private fun stampLine(a: Vec2, b: Vec2, radius: Float, mask: BooleanArray) {
        val len = hypot(b.x - a.x, b.y - a.y)
        val steps = max(1, (len / (cellSize * 0.7f)).toInt())
        val rCells = (radius / cellSize).toInt().coerceAtLeast(1)
        val r2 = radius * radius
        for (s in 0..steps) {
            val t = s.toFloat() / steps
            val cx = a.x + (b.x - a.x) * t
            val cy = a.y + (b.y - a.y) * t
            val gx0 = (floor(cx / cellSize).toInt() - rCells).coerceIn(0, gridDim - 1)
            val gx1 = (floor(cx / cellSize).toInt() + rCells).coerceIn(0, gridDim - 1)
            val gy0 = (floor(cy / cellSize).toInt() - rCells).coerceIn(0, gridDim - 1)
            val gy1 = (floor(cy / cellSize).toInt() + rCells).coerceIn(0, gridDim - 1)
            for (gy in gy0..gy1) {
                val py = (gy + 0.5f) * cellSize
                for (gx in gx0..gx1) {
                    val px = (gx + 0.5f) * cellSize
                    val dx = px - cx; val dy = py - cy
                    if (dx * dx + dy * dy <= r2) mask[idx(gx, gy)] = true
                }
            }
        }
    }

    fun renderTerrainBitmap(profile: QualityProfile): ImageBitmap {
        val size = profile.mapBitmapSize
        val scale = size / worldSize
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF070B0E.toInt())

        val waterFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B293F.toInt(); style = Paint.Style.FILL }
        val waterStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0B293F.toInt(); style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val shorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x6646B7FF; style = Paint.Style.STROKE
            strokeWidth = (2.8f * scale).coerceAtLeast(1.2f)
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val path = Path()
        for (w in sector.waterBodies) {
            if (w.points.size < 2) continue
            path.reset()
            path.moveTo(w.points[0].x * scale, w.points[0].y * scale)
            for (i in 1 until w.points.size) path.lineTo(w.points[i].x * scale, w.points[i].y * scale)
            if (w.isPolygon) {
                path.close()
                canvas.drawPath(path, waterFill)
                canvas.drawPath(path, shorePaint)
            } else {
                waterStroke.strokeWidth = w.width * scale
                shorePaint.strokeWidth = (w.width + 8f) * scale
                canvas.drawPath(path, shorePaint)
                canvas.drawPath(path, waterStroke)
            }
        }

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1538E08E; strokeWidth = 1f; style = Paint.Style.STROKE }
        var g = 300f * scale
        while (g < size) {
            canvas.drawLine(g, 0f, g, size.toFloat(), gridPaint)
            canvas.drawLine(0f, g, size.toFloat(), g, gridPaint)
            g += 300f * scale
        }

        val casingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0D151C.toInt(); style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val minorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1D2C3A.toInt(); style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val majorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2F475C.toInt(); style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val centerDash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x4446B7FF; style = Paint.Style.STROKE
            strokeWidth = (1.3f * scale).coerceAtLeast(1f)
            pathEffect = DashPathEffect(floatArrayOf(22f * scale, 18f * scale), 0f)
        }
        for (r in sector.roads) {
            if (r.points.size < 2) continue
            path.reset()
            path.moveTo(r.points[0].x * scale, r.points[0].y * scale)
            for (i in 1 until r.points.size) path.lineTo(r.points[i].x * scale, r.points[i].y * scale)
            if (profile.drawBuildingShadows) {
                casingPaint.strokeWidth = (r.width + 8f) * scale
                canvas.drawPath(path, casingPaint)
            }
            val p = if (r.isMajor) majorPaint else minorPaint
            p.strokeWidth = r.width * scale
            canvas.drawPath(path, p)
            if (r.isMajor && profile.drawBuildingDetails) canvas.drawPath(path, centerDash)
        }

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000; style = Paint.Style.FILL }
        val roofFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (if (profile.drawBuildingDetails) 0xFF1B2C3B else 0xFF14202C).toInt()
            style = Paint.Style.FILL
        }
        val roofStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF345068.toInt(); style = Paint.Style.STROKE
            strokeWidth = (1.3f * scale).coerceAtLeast(0.9f)
        }
        val sOff = 9f * scale
        for (b in sector.buildings) {
            if (b.points.size < 3) continue
            if (profile.drawBuildingShadows) {
                path.reset()
                path.moveTo(b.points[0].x * scale + sOff, b.points[0].y * scale + sOff)
                for (i in 1 until b.points.size) path.lineTo(b.points[i].x * scale + sOff, b.points[i].y * scale + sOff)
                path.close()
                canvas.drawPath(path, shadowPaint)
            }
            path.reset()
            path.moveTo(b.points[0].x * scale, b.points[0].y * scale)
            for (i in 1 until b.points.size) path.lineTo(b.points[i].x * scale, b.points[i].y * scale)
            path.close()
            canvas.drawPath(path, roofFill)
            canvas.drawPath(path, roofStroke)
        }

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x6638E08E; style = Paint.Style.STROKE; strokeWidth = 4f * scale }
        canvas.drawRect(2f, 2f, size - 2f, size - 2f, border)
        return bmp.asImageBitmap()
    }

    companion object {
        fun pointInPoly(px: Float, py: Float, poly: List<Vec2>): Boolean {
            var inside = false
            var j = poly.lastIndex
            for (i in poly.indices) {
                val xi = poly[i].x; val yi = poly[i].y
                val xj = poly[j].x; val yj = poly[j].y
                val denom = if (abs(yj - yi) < 0.0001f) 0.0001f else (yj - yi)
                val hit = ((yi > py) != (yj > py)) && (px < (xj - xi) * (py - yi) / denom + xi)
                if (hit) inside = !inside
                j = i
            }
            return inside
        }
    }
}
