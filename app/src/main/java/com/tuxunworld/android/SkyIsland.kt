package com.tuxunworld.android

/**
 * Sky islands (v6.140.0, generator v40 new saves
 * only): a floating disc with its own glowing
 * plants. The island top is set by clearance over
 * the highest ground under it, never by absolute
 * height, so it floats the same distance over a
 * plain or over an exaggerated snow peak and can
 * never collide with the mountain below. When
 * clearance would push the top past the world
 * ceiling the island simply does not generate.
 */
object SkyIsland {
    const val REGION = 512
    const val PASS_RATE = 0.55f
    const val MIN_RADIUS = 18
    const val MAX_RADIUS = 30
    const val MIN_CLEARANCE = 45
    const val MAX_CLEARANCE = 70
    /** Headroom kept below the world ceiling. */
    const val CEILING_MARGIN = 32

    fun radius(hash: Float): Int =
        MIN_RADIUS + (hash.coerceIn(0f, 0.999f) *
            (MAX_RADIUS - MIN_RADIUS + 1)).toInt()

    fun clearance(hash: Float): Int =
        MIN_CLEARANCE + (hash.coerceIn(0f, 0.999f) *
            (MAX_CLEARANCE - MIN_CLEARANCE + 1)).toInt()

    /**
     * Island top y for [maxGround] under the disc,
     * or -1 when clearance would breach the ceiling
     * ([ceiling] is the highest allowed top).
     */
    fun topFor(
        maxGround: Int, clearance: Int, ceiling: Int
    ): Int {
        val top = maxGround + clearance
        return if (top > ceiling) -1 else top
    }

    /** Island body thickness at [dist] from centre. */
    fun thickness(dist: Float, radius: Int): Int {
        if (dist > radius) return 0
        val t = 1f - dist / radius
        return 3 + (t * t * 11f).toInt()
    }
}
