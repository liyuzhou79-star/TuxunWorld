package com.tuxunworld.android

/**
 * Unified fluid engine (v3.7.0, roadmap stage 3).
 *
 * One rule set drives both fluids; only the parameters
 * differ. Water is fast and far: source level 8, flowing
 * 1..7, a tick every 0.07s. Lava is slow, short and
 * viscous: source level 4, flowing 1..3, a tick every
 * 0.28s, so a lava tongue creeps three blocks and stops
 * where a stream runs seven. Old ids never move (water
 * source/flowing, waterfall curtain, lava source), so old
 * saves load unchanged; flowing lava (310..312) and
 * cobblestone (313) are new wide ids.
 *
 * Rules, in order, for one cell ([step] is pure: it reads
 * through [get] and reports the cells to change):
 *  1. Encounter: a lava cell touching water solidifies —
 *     lava source becomes obsidian, flowing lava becomes
 *     cobblestone ([encounter]).
 *  2. Fall first: air below becomes full-strength flowing
 *     fluid and sideways spread waits, so columns and
 *     waterfalls stay continuous.
 *  3. Level out: a flowing cell's ideal level is full
 *     strength when fed from above, else one below its
 *     strongest side neighbour, else zero. It moves one
 *     level per tick toward the ideal, so surfaces flatten
 *     and a cut stream retreats level by level to air
 *     instead of hanging. Two source neighbours (water
 *     only) regenerate a source, the classic two-bucket
 *     pool; lava never regenerates.
 *  4. Spread sideways only while resting, losing one
 *     level per step, and only toward the nearest drop
 *     found by a bounded BFS at the same height (water
 *     looks 4 cells, lava 2): breach a dam and the water
 *     runs for the gap instead of creeping uphill. With
 *     no drop in range it spreads every way and levels.
 *
 * The renderer owns the active set: changed cells and
 * their six neighbours are queued (chunk borders are just
 * coordinates, so flow crosses chunks), each fluid ticks
 * on its own clock with its own per-tick cell budget and
 * per-event creation budget. Still lakes cost nothing.
 */
object Fluid {
    enum class Kind { WATER, LAVA }

    // Corner-height 3x3 grid scratch (v6.209.0):
    // cornerHeights runs per fluid cell while meshing;
    // one reused grid per thread instead of a fresh
    // FloatArray(9) per call. Not reentrant.
    private val cornerGridScratch =
        ThreadLocal.withInitial { FloatArray(9) }

    /** New fluid cells one edit event may create. */
    fun eventBudget(kind: Kind): Int = when (kind) {
        Kind.WATER -> 768
        Kind.LAVA -> 256
    }

    /** Cells processed per tick of this fluid. */
    fun tickCells(kind: Kind): Int = when (kind) {
        Kind.WATER -> 96
        Kind.LAVA -> 32
    }

    /** Seconds between ticks of this fluid. */
    fun tickSeconds(kind: Kind): Float = when (kind) {
        Kind.WATER -> 0.07f
        Kind.LAVA -> 0.28f
    }

    /** How far the drop search looks sideways. */
    fun slopeRange(kind: Kind): Int = when (kind) {
        Kind.WATER -> 4
        Kind.LAVA -> 2
    }

    fun sourceLevel(kind: Kind): Int = when (kind) {
        Kind.WATER -> 8
        Kind.LAVA -> 4
    }

    fun maxFlowLevel(kind: Kind): Int = sourceLevel(kind) - 1

    inline fun isWater(b: Int): Boolean =
        b == Blocks.WATER || b == Blocks.WATERFALL ||
            (b >= Blocks.FLOW_WATER_1 && b <= Blocks.FLOW_WATER_7)

    inline fun isLava(b: Int): Boolean =
        b == Blocks.LAVA ||
            (b >= Blocks.FLOW_LAVA_1 && b <= Blocks.FLOW_LAVA_3)

    inline fun isFluid(b: Int): Boolean = isWater(b) || isLava(b)

    fun kindOf(b: Int): Kind? = when {
        isWater(b) -> Kind.WATER
        isLava(b) -> Kind.LAVA
        else -> null
    }

    inline fun isFlowing(b: Int): Boolean =
        (b >= Blocks.FLOW_WATER_1 && b <= Blocks.FLOW_WATER_7) ||
            (b >= Blocks.FLOW_LAVA_1 && b <= Blocks.FLOW_LAVA_3)

    inline fun isSource(b: Int): Boolean =
        b == Blocks.WATER || b == Blocks.LAVA

    /** 0 = not fluid; water 1..7 flowing, 8 source/curtain;
     *  lava 1..3 flowing, 4 source. */
    inline fun level(b: Int): Int = when {
        b == Blocks.WATER || b == Blocks.WATERFALL -> 8
        (b >= Blocks.FLOW_WATER_1 && b <= Blocks.FLOW_WATER_7) ->
            b - Blocks.FLOW_WATER_1 + 1
        b == Blocks.LAVA -> 4
        (b >= Blocks.FLOW_LAVA_1 && b <= Blocks.FLOW_LAVA_3) ->
            b - Blocks.FLOW_LAVA_1 + 1
        else -> 0
    }

    fun blockForLevel(kind: Kind, level: Int): Int = when {
        level <= 0 -> Blocks.AIR
        kind == Kind.WATER && level >= 8 -> Blocks.WATER
        kind == Kind.WATER -> Blocks.FLOW_WATER_1 + level - 1
        level >= 4 -> Blocks.LAVA
        else -> Blocks.FLOW_LAVA_1 + level - 1
    }

    /** Rendered surface height of a fluid cell (0..1). */
    inline fun surfaceHeight(b: Int): Float = when {
        isLava(b) -> level(b).coerceAtLeast(1) / 4f * 0.92f
        else -> level(b).coerceAtLeast(1) / 8f * 0.88f
    }

    /**
     * What a water/lava meeting leaves behind, or -1 when
     * [a] and [b] are not opposite fluids: lava source
     * meeting water becomes obsidian, flowing lava meeting
     * water becomes cobblestone.
     */
    fun encounter(a: Int, b: Int): Int {
        val lava = when {
            isLava(a) && isWater(b) -> a
            isLava(b) && isWater(a) -> b
            else -> return -1
        }
        return if (lava == Blocks.LAVA) {
            Blocks.OBSIDIAN
        } else {
            Blocks.COBBLESTONE
        }
    }

    private val DIRS = arrayOf(
        intArrayOf(1, 0), intArrayOf(-1, 0),
        intArrayOf(0, 1), intArrayOf(0, -1)
    )

    /**
     * Supported from below (v4.3.0): walk down through
     * same-kind fluid until solid ground or the opposite
     * fluid. Air anywhere below the column means the
     * fluid is falling and must not spread sideways —
     * the old "fluid below counts as resting" rule let
     * every layer of a waterfall spread horizontally
     * seven or eight blocks in mid-air.
     */
    fun supported(
        kind: Kind, x: Int, y: Int, z: Int,
        get: (Int, Int, Int) -> Int
    ): Boolean {
        var cy = y - 1
        var guard = 0
        while (cy > 0 && guard < 96) {
            val b = get(x, cy, z)
            when {
                kindOf(b) == kind -> cy--
                b == Blocks.AIR -> return false
                else -> return true
            }
            guard++
        }
        return false
    }

    /**
     * Distance (1..[slopeRange]) from the cell at
     * ([x], [z]) heading ([dx], [dz]) to the nearest cell
     * with a drop below it (air or the opposite fluid),
     * searching sideways through air at height [y]; -1
     * when no drop is in range. Bounded BFS: at most
     * (2*range+1)^2 cells are ever visited.
     */
    fun dropDistance(
        kind: Kind, x: Int, y: Int, z: Int, dx: Int, dz: Int,
        get: (Int, Int, Int) -> Int
    ): Int {
        val range = slopeRange(kind)
        // Packed BFS queue (v6.206.0): one IntArray of
        // (ox+4) | (oz+4)<<4 | d<<8 entries and the
        // 81-cell seen set as two Long bitmasks,
        // instead of four arrays per call. First step
        // is forced along (dx, dz) so each direction
        // reports its own nearest drop.
        val queue = IntArray(81)
        var head = 0
        var tail = 0
        var seenLo = 0L
        var seenHi = 0L
        fun markSeen(at: Int) {
            if (at < 64) {
                seenLo = seenLo or (1L shl at)
            } else {
                seenHi = seenHi or (1L shl (at - 64))
            }
        }
        fun wasSeen(at: Int): Boolean =
            if (at < 64) {
                seenLo and (1L shl at) != 0L
            } else {
                seenHi and (1L shl (at - 64)) != 0L
            }
        queue[tail++] =
            (dx + 4) or ((dz + 4) shl 4) or (1 shl 8)
        markSeen((dx + 4) * 9 + (dz + 4))
        while (head < tail) {
            val entry = queue[head]
            val ox = (entry and 0xF) - 4
            val oz = ((entry shr 4) and 0xF) - 4
            val d = entry shr 8
            head++
            val cell = get(x + ox, y, z + oz)
            if (cell != Blocks.AIR) continue
            val under = get(x + ox, y - 1, z + oz)
            if (under == Blocks.AIR ||
                (isFluid(under) && kindOf(under) != kind)
            ) {
                return d
            }
            if (d >= range) continue
            for ((nx, nz) in DIRS) {
                val px = ox + nx
                val pz = oz + nz
                if (px * px + pz * pz > range * range) continue
                val seenAt = (px + 4) * 9 + (pz + 4)
                if (wasSeen(seenAt)) continue
                markSeen(seenAt)
                if (tail >= queue.size) continue
                queue[tail++] = (px + 4) or
                    ((pz + 4) shl 4) or ((d + 1) shl 8)
            }
        }
        return -1
    }

    /**
     * One simulation step for the fluid cell at
     * ([x], [y], [z]). Returns (x, y, z, newBlock) changes
     * to apply; empty when the cell is stable.
     */
    fun step(
        x: Int, y: Int, z: Int,
        get: (Int, Int, Int) -> Int
    ): List<IntArray> {
        val out = ArrayList<IntArray>(5)
        stepCore(x, y, z, get) { cx, cy, cz, block ->
            out.add(intArrayOf(cx, cy, cz, block))
        }
        return out
    }

    /**
     * Allocation-free step (v6.203.0): fills [out]
     * with (x, y, z, newBlock) quads, returns the
     * change count. At most 5 changes per step.
     */
    fun stepInto(
        x: Int, y: Int, z: Int,
        get: (Int, Int, Int) -> Int,
        out: IntArray
    ): Int {
        var n = 0
        stepCore(x, y, z, get) { cx, cy, cz, block ->
            val o = n * 4
            out[o] = cx; out[o + 1] = cy
            out[o + 2] = cz; out[o + 3] = block
            n++
        }
        return n
    }

    private inline fun stepCore(
        x: Int, y: Int, z: Int,
        noinline get: (Int, Int, Int) -> Int,
        emit: (Int, Int, Int, Int) -> Unit
    ) {
        val here = get(x, y, z)
        val kind = kindOf(here) ?: return
        val lvl = level(here)
        val below = get(x, y - 1, z)

        // 1. Encounter: lava touching water solidifies in
        // place, whichever side was stepped first.
        if (kind == Kind.LAVA) {
            var touchesWater =
                isWater(below) || isWater(get(x, y + 1, z))
            if (!touchesWater) {
                for ((dx, dz) in DIRS) {
                    if (isWater(get(x + dx, y, z + dz))) {
                        touchesWater = true
                        break
                    }
                }
            }
            if (touchesWater) {
                emit(x, y, z, encounter(here, Blocks.WATER))
                return
            }
        }

        // Waterfall curtain cut off from its source
        // collapses to flowing water, then retreats.
        if (here == Blocks.WATERFALL) {
            val above = get(x, y + 1, z)
            var sideSource = false
            for ((dx, dz) in DIRS) {
                if (get(x + dx, y, z + dz) == Blocks.WATER) {
                    sideSource = true
                    break
                }
            }
            if (above != Blocks.WATERFALL &&
                above != Blocks.WATER && !sideSource
            ) {
                emit(
                    x, y, z,
                    blockForLevel(Kind.WATER, maxFlowLevel(Kind.WATER))
                )
                return
            }
        }

        if (isFlowing(here)) {
            val above = get(x, y + 1, z)
            var sideMax = 0
            var sourceNeighbours = 0
            for ((dx, dz) in DIRS) {
                val n = get(x + dx, y, z + dz)
                if (kindOf(n) == kind) {
                    if (level(n) > sideMax) sideMax = level(n)
                    if (isSource(n)) sourceNeighbours++
                }
            }
            // Two-bucket pool: water only, resting, open
            // above. Lava never regenerates.
            if (kind == Kind.WATER && sourceNeighbours >= 2 &&
                supported(kind, x, y, z, get) && !isWater(above)
            ) {
                emit(x, y, z, Blocks.WATER)
                return
            }
            // Level out / retreat toward the ideal level.
            val ideal = when {
                kindOf(above) == kind -> maxFlowLevel(kind)
                sideMax > 0 -> sideMax - 1
                else -> 0
            }
            if (lvl != ideal) {
                val next = if (lvl < ideal) lvl + 1 else lvl - 1
                emit(x, y, z, blockForLevel(kind, next))
                return
            }
            if (ideal == 0) return
        }

        // 2. Fall first. Onto the opposite fluid the meeting
        // solidifies the lava cell instead.
        if (y > 1 && below == Blocks.AIR) {
            emit(
                x, y - 1, z,
                blockForLevel(kind, maxFlowLevel(kind))
            )
            return
        }
        if (isFluid(below) && kindOf(below) != kind) {
            val solid = encounter(here, below)
            if (kind == Kind.LAVA) {
                emit(x, y, z, solid)
            } else {
                emit(x, y - 1, z, solid)
            }
            return
        }

        // 4. Sideways, resting only, toward the nearest
        // drop when one is in range.
        if (lvl <= 1 || !supported(kind, x, y, z, get)) return
        val nextLevel = if (isSource(here) ||
            here == Blocks.WATERFALL
        ) {
            maxFlowLevel(kind)
        } else {
            lvl - 1
        }
        // Candidate directions with a cell this fluid may
        // enter or upgrade, and their drop distances.
        // Packed candidates (v6.206.0): 8 bits each,
        // dir in low 2 bits, drop+1 above.
        var candPacked = 0L
        var candCount = 0
        var bestDrop = Int.MAX_VALUE
        // Water dir scan hoist (v6.274.0):
        // count once, no indices range.
        val dirCount = DIRS.size
        var i = -1
        while (++i < dirCount) {
            val dir = DIRS[i]
            val nx = x + dir[0]
            val nz = z + dir[1]
            val target = get(nx, y, nz)
            val enterable = when {
                target == Blocks.AIR -> {
                    val under = get(nx, y - 1, nz)
                    Blocks.isSolid(under) || under == Blocks.AIR ||
                        isFluid(under)
                }
                kindOf(target) == kind && isFlowing(target) ->
                    level(target) < nextLevel
                isFluid(target) -> true // encounter at target
                else -> false
            }
            if (!enterable) continue
            val drop = if (target == Blocks.AIR) {
                dropDistance(kind, x, y, z, dir[0], dir[1], get)
            } else {
                -1
            }
            candPacked = candPacked or
                ((i or ((drop + 1) shl 2)).toLong()
                    shl (candCount * 8))
            if (drop >= 1 && drop < bestDrop) bestDrop = drop
            candCount++
        }
        for (c in 0 until candCount) {
            // A drop in range pulls the flow: only the
            // nearest-drop directions spread this tick.
            val cand = ((candPacked shr (c * 8)) and 0xFFL).toInt()
            if (bestDrop != Int.MAX_VALUE &&
                (cand shr 2) - 1 != bestDrop
            ) {
                continue
            }
            val dir = DIRS[cand and 3]
            val nx = x + dir[0]
            val nz = z + dir[1]
            val target = get(nx, y, nz)
            when {
                target == Blocks.AIR ||
                    (kindOf(target) == kind &&
                        level(target) < nextLevel) ->
                    emit(
                        nx, y, nz,
                        blockForLevel(kind, nextLevel)
                    )
                isFluid(target) && kindOf(target) != kind -> {
                    // Meeting sideways: the lava cell of the
                    // pair solidifies.
                    if (kind == Kind.LAVA) {
                        emit(
                            x, y, z, encounter(here, target)
                        )
                    } else {
                        emit(
                            nx, y, nz, encounter(here, target)
                        )
                    }
                }
            }
        }
    }

    /**
     * Flow push at a cell, written into [out] as
     * (vx, vy, vz) in blocks/second: from high level to
     * low, strongest in a thin fast stream, capped so a
     * player can always swim back against it. Lava pushes
     * harder and drags more (see [dragFactor]).
     */
    fun flowVector(
        x: Int, y: Int, z: Int,
        get: (Int, Int, Int) -> Int,
        out: FloatArray
    ) {
        out[0] = 0f; out[1] = 0f; out[2] = 0f
        val here = get(x, y, z)
        val kind = kindOf(here) ?: return
        val src = sourceLevel(kind).toFloat()
        val mine = level(here) / src
        var vx = 0f
        var vz = 0f
        for ((dx, dz) in DIRS) {
            val n = get(x + dx, y, z + dz)
            val nLevel = when {
                kindOf(n) == kind -> level(n) / src
                n == Blocks.AIR && isFlowing(here) -> 0f
                else -> mine
            }
            val grad = mine - nLevel
            if (grad > 0f) {
                vx += dx * grad
                vz += dz * grad
            }
        }
        val strength = if (kind == Kind.WATER) 3.2f else 2.4f
        vx *= strength
        vz *= strength
        val cap = if (kind == Kind.WATER) 2.6f else 1.8f
        val mag = kotlin.math.sqrt(vx * vx + vz * vz)
        if (mag > cap) {
            vx = vx / mag * cap
            vz = vz / mag * cap
        }
        out[0] = vx
        out[2] = vz
        // A falling column drags down gently; standing in
        // the plunge pool should not pin the player.
        val above = get(x, y + 1, z)
        val below = get(x, y - 1, z)
        if (kindOf(above) == kind && below == Blocks.AIR) {
            out[1] = -1.2f
        }
    }

    /** Horizontal drag multiplier while immersed. */
    fun dragFactor(kind: Kind): Float = when (kind) {
        Kind.WATER -> 1f
        Kind.LAVA -> 0.55f
    }

    /**
     * Vertical swim target: water follows [Swim]; lava is
     * viscous — rising is slow, drifting up barely works,
     * so climbing out of a lava pool takes effort.
     */
    fun buoyancyVy(
        kind: Kind, downHeld: Boolean, jumpHeld: Boolean,
        headInFluid: Boolean
    ): Float {
        val base = Swim.targetVy(downHeld, jumpHeld, headInFluid)
        return when (kind) {
            Kind.WATER -> base
            Kind.LAVA -> if (base > 0f) base * 0.45f else base * 0.7f
        }
    }

    /**
     * Smoothed surface heights at the four top corners of
     * the fluid cell at ([x], [y], [z]), written into
     * [out] in corner order (0,0) (1,0) (1,1) (0,1) in
     * (x, z). Each corner averages this cell with the
     * same-fluid neighbours touching that corner (a
     * neighbour with fluid above counts full height), so
     * a stream surface slopes continuously instead of
     * stepping cell by cell. Non-fluid cells report 1.
     * Both meshers mirror this exactly.
     */
    private fun heightAt(
        kind: Kind, cx: Int, y: Int, cz: Int,
        get: (Int, Int, Int) -> Int
    ): Float {
        val b = get(cx, y, cz)
        if (kindOf(b) != kind) return -1f
        return if (kindOf(get(cx, y + 1, cz)) == kind) {
            1f
        } else {
            surfaceHeight(b)
        }
    }

    fun cornerHeights(
        x: Int, y: Int, z: Int,
        get: (Int, Int, Int) -> Int,
        out: FloatArray
    ) {
        val here = get(x, y, z)
        val kind = kindOf(here)
        if (kind == null) {
            out.fill(1f)
            return
        }
        // 3x3 surface-height grid read once; each corner
        // averages the four cells touching it.
        val grid = cornerGridScratch.get()
        for (dz in -1..1) {
            for (dx in -1..1) {
                grid[(dz + 1) * 3 + (dx + 1)] =
                    heightAt(kind, x + dx, y, z + dz, get)
            }
        }
        // Corner signs in out order: (-,-) (+,-) (+,+) (-,+).
        // Equal weights, summed in absolute (oz, ox)
        // order (v4.3.0): every cell touching a shared
        // corner computes the identical height, so the
        // surface has no gaps or overlapping sheets and
        // level drops become continuous slopes. The old
        // own-cell double weight made neighbours disagree
        // on their shared corner.
        for (i in 0..3) {
            val sx = if (i == 1 || i == 2) 1 else -1
            val sz = if (i >= 2) 1 else -1
            var sum = 0f
            var weight = 0f
            for (oz in minOf(0, sz)..maxOf(0, sz)) {
                for (ox in minOf(0, sx)..maxOf(0, sx)) {
                    val h = grid[(oz + 1) * 3 + (ox + 1)]
                    if (h >= 0f) { sum += h; weight += 1f }
                }
            }
            out[i] = if (weight > 0f) sum / weight else 1f
        }
    }
}

/**
 * Water-only facade kept for the many call sites written
 * against the v1.24.0 water rules; every answer now comes
 * from the unified [Fluid] engine.
 */
object WaterFlow {
    const val SOURCE_LEVEL = 8
    const val MAX_FLOW_LEVEL = 7
    /** New water cells one edit event may create (budget cap). */
    const val EVENT_BUDGET = 768
    /** Cells processed per flow tick. */
    const val TICK_CELLS = 96
    const val TICK_SECONDS = 0.07f

    inline fun isWater(b: Int): Boolean = Fluid.isWater(b)

    inline fun isFlowing(b: Int): Boolean =
        (b >= Blocks.FLOW_WATER_1 && b <= Blocks.FLOW_WATER_7)

    /** 0 = not water, 1..7 flowing, 8 source/curtain. */
    inline fun level(b: Int): Int =
        if (Fluid.isWater(b)) Fluid.level(b) else 0

    inline fun blockForLevel(level: Int): Int =
        Fluid.blockForLevel(Fluid.Kind.WATER, level)

    /** Rendered surface height of a fluid cell (0..1). */
    inline fun surfaceHeight(b: Int): Float =
        Fluid.surfaceHeight(b)

    fun step(
        x: Int, y: Int, z: Int,
        get: (Int, Int, Int) -> Int
    ): List<IntArray> = Fluid.step(x, y, z, get)
}
