package com.tuxunworld.android

/**
 * Water simulation rules (v1.24.0 water专项).
 *
 * Two kinds of water: source blocks ([Blocks.WATER], level 8, lakes,
 * seas, placed water, waterfall pools) and flowing water
 * (levels 1..7 in [Blocks.FLOW_WATER_1]..). A source spreads
 * sideways as level 7, each step loses one level, and any water
 * with air below falls as level 7. Flowing water that loses its
 * supply (dam rebuilt, source dug away, waterfall cut) decays one
 * level per step back to air, so streams retreat instead of
 * hanging in the air forever.
 *
 * The rules are pure: [step] reads through [get] and reports the
 * cells to change; the renderer applies them with a per-event
 * budget and a capped queue so flow never stalls a frame.
 */
object WaterFlow {
    const val SOURCE_LEVEL = 8
    const val MAX_FLOW_LEVEL = 7
    /** New water cells one edit event may create (budget cap). */
    const val EVENT_BUDGET = 768
    /** Cells processed per flow tick. */
    const val TICK_CELLS = 96
    const val TICK_SECONDS = 0.07f

    inline fun isWater(b: Int): Boolean =
        b == Blocks.WATER || b == Blocks.WATERFALL || isFlowing(b)

    inline fun isFlowing(b: Int): Boolean =
        b in Blocks.FLOW_WATER_1..Blocks.FLOW_WATER_7

    /** 0 = not water, 1..7 flowing, 8 source/curtain. */
    inline fun level(b: Int): Int = when {
        b == Blocks.WATER || b == Blocks.WATERFALL -> SOURCE_LEVEL
        isFlowing(b) -> b - Blocks.FLOW_WATER_1 + 1
        else -> 0
    }

    inline fun blockForLevel(level: Int): Int = when {
        level >= SOURCE_LEVEL -> Blocks.WATER
        level <= 0 -> Blocks.AIR
        else -> (Blocks.FLOW_WATER_1 + level - 1)
    }

    /** Rendered surface height of a water cell (0..1 of a block). */
    inline fun surfaceHeight(b: Int): Float =
        level(b).coerceAtLeast(1) / 8f * 0.88f

    /**
     * One simulation step for the water cell at (x, y, z).
     * Returns (x, y, z, newBlock) changes to apply; empty when the
     * cell is stable. [get] reads the current world.
     */
    fun step(
        x: Int, y: Int, z: Int,
        get: (Int, Int, Int) -> Int
    ): List<IntArray> {
        val here = get(x, y, z)
        val lvl = level(here)
        if (lvl == 0) return emptyList()
        val out = ArrayList<IntArray>(5)
        val below = get(x, y - 1, z)

        if (here == Blocks.WATERFALL) {
            // A curtain cut off from its source (top dug away and
            // no source water beside it) collapses to flowing
            // water and then retreats like any stream.
            val above = get(x, y + 1, z)
            var sideSource = false
            for ((dx, dz) in DIRS) {
                if (get(x + dx, y, z + dz) == Blocks.WATER) {
                    sideSource = true
                    break
                }
            }
            if (above != Blocks.WATERFALL && above != Blocks.WATER &&
                !sideSource
            ) {
                out.add(
                    intArrayOf(
                        x, y, z,
                        blockForLevel(MAX_FLOW_LEVEL).toInt()
                    )
                )
                return out
            }
        }
        if (isFlowing(here)) {
            // Support check: fed from above, or by a neighbour with
            // a higher level. Without supply the stream retreats.
            val fedFromAbove = level(get(x, y + 1, z)) > 0
            var fedSide = false
            for ((dx, dz) in DIRS) {
                if (level(get(x + dx, y, z + dz)) > lvl) {
                    fedSide = true
                    break
                }
            }
            if (!fedFromAbove && !fedSide) {
                out.add(
                    intArrayOf(
                        x, y, z,
                        blockForLevel(lvl - 1).toInt()
                    )
                )
                return out
            }
        }

        // Fall first: air below becomes falling water (level 7),
        // and sideways spread waits until the fall is filled.
        if (below == Blocks.AIR && y > 1) {
            out.add(
                intArrayOf(
                    x, y - 1, z,
                    blockForLevel(MAX_FLOW_LEVEL).toInt()
                )
            )
            return out
        }

        // Sideways: only from a cell resting on something (solid,
        // water, or a lower flow), losing one level per step. A
        // level-1 trickle goes no further.
        if (lvl <= 1) return out
        val resting = Blocks.isSolid(below) || level(below) > 0
        if (!resting) return out
        val nextLevel = if (lvl >= SOURCE_LEVEL) {
            MAX_FLOW_LEVEL
        } else {
            lvl - 1
        }
        for ((dx, dz) in DIRS) {
            val nx = x + dx
            val nz = z + dz
            val target = get(nx, y, nz)
            if (target == Blocks.AIR) {
                // Do not creep sideways into open air at depth: the
                // neighbour needs ground, water, or a drop below.
                val under = get(nx, y - 1, nz)
                if (Blocks.isSolid(under) || level(under) > 0 ||
                    under == Blocks.AIR
                ) {
                    out.add(
                        intArrayOf(
                            nx, y, nz,
                            blockForLevel(nextLevel).toInt()
                        )
                    )
                }
            } else if (isFlowing(target) && level(target) < nextLevel) {
                // A stronger stream upgrades a weaker one.
                out.add(
                    intArrayOf(
                        nx, y, nz,
                        blockForLevel(nextLevel).toInt()
                    )
                )
            }
        }
        return out
    }

    private val DIRS = arrayOf(
        intArrayOf(1, 0), intArrayOf(-1, 0),
        intArrayOf(0, 1), intArrayOf(0, -1)
    )
}
