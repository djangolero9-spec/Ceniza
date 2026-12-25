package com.example.game.engine

import kotlin.math.floor

/**
 * Pool reutilizable de hasta 3,650 entidades con Spatial Hash 80×80 para mapas 4800×4800m:
 * - Hasta 1,400 civiles visibles (blancos en calle, verdes en zona segura) sin desaparecer.
 * - Hasta 2,000 zombis simultáneos en 5 mutaciones (Normal, Corredor, Anfibio, Explosivo, Bruto).
 */
class EntityPool(
    val capacity: Int = 3650,
    val worldSize: Float = 4800f
) {
    val state = ByteArray(capacity)
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val hp = FloatArray(capacity)
    val ammo = FloatArray(capacity)
    val maxAmmo = FloatArray(capacity)
    val timer = FloatArray(capacity)
    val slowTimer = FloatArray(capacity)
    val homeId = IntArray(capacity) { -1 }
    val parachuteAlt = FloatArray(capacity)

    val prevX = FloatArray(capacity)
    val prevY = FloatArray(capacity)
    val stuckTimer = FloatArray(capacity)
    val detourTimer = FloatArray(capacity)
    val detourX = FloatArray(capacity)
    val detourY = FloatArray(capacity)

    private val freeList = IntArray(capacity)
    private var freeTop = 0
    var highWaterMark = 0
        private set

    private val gridDim = 80
    private val cellSize = worldSize / gridDim
    private val zHead = IntArray(gridDim * gridDim) { -1 }
    private val zNext = IntArray(capacity) { -1 }
    private val cHead = IntArray(gridDim * gridDim) { -1 }
    private val cNext = IntArray(capacity) { -1 }

    init {
        clear()
    }

    fun clear() {
        state.fill(STATE_EMPTY)
        homeId.fill(-1)
        parachuteAlt.fill(0f)
        slowTimer.fill(0f)
        stuckTimer.fill(0f)
        detourTimer.fill(0f)
        highWaterMark = 0
        freeTop = capacity
        for (i in 0 until capacity) freeList[i] = capacity - 1 - i
    }

    fun spawn(
        newState: Byte,
        sx: Float,
        sy: Float,
        initialHp: Float,
        homeUnitId: Int = -1,
        dropAlt: Float = 0f,
        maxAllowed: Int = capacity
    ): Int {
        if (freeTop <= 0) return -1
        val used = capacity - freeTop
        if (used >= maxAllowed) return -1
        val idx = freeList[--freeTop]
        state[idx] = newState
        x[idx] = sx; y[idx] = sy
        prevX[idx] = sx; prevY[idx] = sy
        vx[idx] = 0f; vy[idx] = 0f
        hp[idx] = initialHp
        val defaultAmmo = when (newState) {
            STATE_SOLDIER, STATE_PARATROOPER -> 30f
            STATE_POLICE -> 22f
            else -> 0f
        }
        ammo[idx] = defaultAmmo
        maxAmmo[idx] = defaultAmmo
        timer[idx] = 0f
        slowTimer[idx] = 0f
        stuckTimer[idx] = 0f
        detourTimer[idx] = 0f
        homeId[idx] = homeUnitId
        parachuteAlt[idx] = dropAlt
        if (idx + 1 > highWaterMark) highWaterMark = idx + 1
        return idx
    }

    fun despawn(idx: Int) {
        if (idx !in 0 until capacity || state[idx] == STATE_EMPTY) return
        state[idx] = STATE_EMPTY
        homeId[idx] = -1
        parachuteAlt[idx] = 0f
        slowTimer[idx] = 0f
        stuckTimer[idx] = 0f
        detourTimer[idx] = 0f
        if (freeTop < capacity) freeList[freeTop++] = idx
    }

    fun rebuildGrids() {
        zHead.fill(-1)
        cHead.fill(-1)
        for (i in 0 until highWaterMark) {
            val st = state[i]
            if (st == STATE_EMPTY) continue
            val cx = floor(x[i] / cellSize).toInt().coerceIn(0, gridDim - 1)
            val cy = floor(y[i] / cellSize).toInt().coerceIn(0, gridDim - 1)
            val b = cy * gridDim + cx
            when (st) {
                STATE_ZOMBIE,
                STATE_ZOMBIE_RUNNER,
                STATE_ZOMBIE_BRUTE,
                STATE_ZOMBIE_AMPHIBIOUS,
                STATE_ZOMBIE_EXPLOSIVE -> {
                    zNext[i] = zHead[b]
                    zHead[b] = i
                }
                STATE_CIVILIAN -> {
                    cNext[i] = cHead[b]
                    cHead[b] = i
                }
            }
        }
    }

    inline fun queryZombies(qx: Float, qy: Float, radius: Float, action: (Int) -> Unit) {
        val inv = 1f / getCellSize()
        val maxD = getGridDim() - 1
        val x0 = floor((qx - radius) * inv).toInt().coerceIn(0, maxD)
        val x1 = floor((qx + radius) * inv).toInt().coerceIn(0, maxD)
        val y0 = floor((qy - radius) * inv).toInt().coerceIn(0, maxD)
        val y1 = floor((qy + radius) * inv).toInt().coerceIn(0, maxD)
        for (gy in y0..y1) {
            val row = gy * getGridDim()
            for (gx in x0..x1) {
                var idx = getZHead()[row + gx]
                while (idx != -1) {
                    action(idx)
                    idx = getZNext()[idx]
                }
            }
        }
    }

    inline fun queryCivilians(qx: Float, qy: Float, radius: Float, action: (Int) -> Unit) {
        val inv = 1f / getCellSize()
        val maxD = getGridDim() - 1
        val x0 = floor((qx - radius) * inv).toInt().coerceIn(0, maxD)
        val x1 = floor((qx + radius) * inv).toInt().coerceIn(0, maxD)
        val y0 = floor((qy - radius) * inv).toInt().coerceIn(0, maxD)
        val y1 = floor((qy + radius) * inv).toInt().coerceIn(0, maxD)
        for (gy in y0..y1) {
            val row = gy * getGridDim()
            for (gx in x0..x1) {
                var idx = getCHead()[row + gx]
                while (idx != -1) {
                    action(idx)
                    idx = getCNext()[idx]
                }
            }
        }
    }

    fun getGridDim() = gridDim
    fun getCellSize() = cellSize
    fun getZHead() = zHead
    fun getZNext() = zNext
    fun getCHead() = cHead
    fun getCNext() = cNext

    companion object {
        const val STATE_EMPTY: Byte = 0
        const val STATE_CIVILIAN: Byte = 1
        const val STATE_ZOMBIE: Byte = 2            // Rojo: estándar
        const val STATE_ZOMBIE_RUNNER: Byte = 3     // Naranja: corredor rápido
        const val STATE_ZOMBIE_BRUTE: Byte = 4      // Carmesí/Dorado: blindado pesado (prioridad Sniper)
        const val STATE_SOLDIER: Byte = 5
        const val STATE_POLICE: Byte = 6            // Llamada a las Armas / Buscar y Destruir
        const val STATE_PARATROOPER: Byte = 7
        const val STATE_ZOMBIE_AMPHIBIOUS: Byte = 8 // Morado: cruza ríos
        const val STATE_ZOMBIE_EXPLOSIVE: Byte = 9  // Fucsia: detona muros, puertas y edificios

        fun isZombie(st: Byte): Boolean =
            st == STATE_ZOMBIE ||
                st == STATE_ZOMBIE_RUNNER ||
                st == STATE_ZOMBIE_BRUTE ||
                st == STATE_ZOMBIE_AMPHIBIOUS ||
                st == STATE_ZOMBIE_EXPLOSIVE

        fun isMutatedPriority(st: Byte): Boolean =
            st == STATE_ZOMBIE_BRUTE || st == STATE_ZOMBIE_EXPLOSIVE || st == STATE_ZOMBIE_AMPHIBIOUS

        fun isFriendly(st: Byte): Boolean =
            st == STATE_SOLDIER || st == STATE_POLICE || st == STATE_PARATROOPER
    }
}
