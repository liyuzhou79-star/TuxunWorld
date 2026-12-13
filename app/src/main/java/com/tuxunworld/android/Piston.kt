package com.tuxunworld.android

/**
 * Piston contraptions (v1.26.0), original design: a piston base
 * extends a head one cell when star-glow signal power reaches it,
 * pushing a line of up to [MAX_PUSH] blocks, and retracts when the
 * power goes away. The sticky variant pulls one block back with it.
 *
 * Facing (6 directions), sticky flag, extended state and the head
 * are all encoded in the block id variant, so they ride along in
 * chunk edits, saves and LAN EDIT sync with no new format. Positive
 * byte ids were fully used (0..127), so piston variants live in the
 * unsigned 128..163 range, stored as negative bytes: chunk storage,
 * the save format (one byte per cell), the Kotlin 256-entry rule
 * tables and the native mesher (uint8_t) all carry them unchanged,
 * and old saves simply contain none of these ids.
 *
 * Layout: group = (unsigned - 128) / 6, facing = (unsigned - 128) % 6.
 * Groups: 0 piston retracted, 1 piston extended base, 2 piston
 * head, 3 sticky retracted, 4 sticky extended base, 5 sticky head.
 * Bag items are plain Int ids ([Items.PISTON] / [Items.STICKY_PISTON]).
 *
 * Push planning is a pure function over a block getter: the whole
 * chain is validated before anything moves, so a blocked piston
 * changes nothing and never swallows a block.
 */
object Piston {
    /** Most blocks one extension can shove. */
    const val MAX_PUSH = 8

    // Facing: 0 south(+z) 1 east(+x) 2 north(-z) 3 west(-x)
    //         4 up(+y)    5 down(-y)
    val DIRS = arrayOf(
        intArrayOf(0, 0, 1), intArrayOf(1, 0, 0),
        intArrayOf(0, 0, -1), intArrayOf(-1, 0, 0),
        intArrayOf(0, 1, 0), intArrayOf(0, -1, 0)
    )

    /** Tile-face direction index (Textures.tileFor dir) of the
     *  pushing face for each facing. Dir: 0=+x 1=-x 2=+y 3=-y 4=+z 5=-z. */
    val FACE_DIR = intArrayOf(4, 0, 5, 1, 2, 3)

    /** Tile-face direction index of the back face for each facing. */
    val BACK_DIR = intArrayOf(5, 1, 4, 0, 3, 2)

    private const val BASE_UNSIGNED = 128
    private const val GROUP_COUNT = 6

    fun id(sticky: Boolean, extended: Boolean, head: Boolean, facing: Int): Byte {
        val group = when {
            head -> if (sticky) 5 else 2
            extended -> if (sticky) 4 else 1
            else -> if (sticky) 3 else 0
        }
        return (BASE_UNSIGNED + group * 6 + facing.coerceIn(0, 5)).toByte()
    }

    /** Every piston variant id (for name/variant tables). */
    fun allIds(): List<Byte> =
        (0 until GROUP_COUNT * 6).map { (BASE_UNSIGNED + it).toByte() }

    private fun groupOf(b: Byte): Int {
        val unsigned = b.toInt() and 0xFF
        if (unsigned !in BASE_UNSIGNED until BASE_UNSIGNED + GROUP_COUNT * 6) {
            return -1
        }
        return (unsigned - BASE_UNSIGNED) / 6
    }

    /** Any piston cell: base (either state) or head, either kind. */
    fun isAny(b: Byte): Boolean = groupOf(b) >= 0

    /** Piston base cell (retracted or extended), not the head. */
    fun isPiston(b: Byte): Boolean {
        val g = groupOf(b)
        return g == 0 || g == 1 || g == 3 || g == 4
    }

    fun isHead(b: Byte): Boolean {
        val g = groupOf(b)
        return g == 2 || g == 5
    }

    fun isSticky(b: Byte): Boolean = groupOf(b) >= 3

    fun isExtended(b: Byte): Boolean {
        val g = groupOf(b)
        return g == 1 || g == 4
    }

    /** Facing 0..5 of a piston variant, 0 for anything else. */
    fun facingOf(b: Byte): Int {
        val unsigned = b.toInt() and 0xFF
        if (groupOf(b) < 0) return 0
        return (unsigned - BASE_UNSIGNED) % 6
    }

    fun dirOf(b: Byte): IntArray = DIRS[facingOf(b)]

    /** Bag item a piston variant drops as. */
    fun itemOf(b: Byte): Int =
        if (isSticky(b)) Items.STICKY_PISTON else Items.PISTON

    fun nameOf(b: Byte): String =
        if (isSticky(b)) "黏性活塞" else "活塞"

    fun facingName(facing: Int): String = when (facing) {
        0 -> "南"
        1 -> "东"
        2 -> "北"
        3 -> "西"
        4 -> "上"
        else -> "下"
    }

    /**
     * Placement facing from the player's look: steep look up/down
     * (past ~52 degrees) pushes up/down, otherwise the yaw quadrant.
     * The piston pushes away from the player, the way they face.
     */
    fun facingFromLook(yaw: Float, pitch: Float): Int = when {
        pitch > 0.9f -> 4
        pitch < -0.9f -> 5
        else -> Blocks.facingFromYaw(yaw)
    }

    /** Desired base id for a power state (head/foreign ids unchanged). */
    fun desiredId(b: Byte, powered: Boolean): Byte {
        if (!isPiston(b)) return b
        return id(isSticky(b), powered, false, facingOf(b))
    }

    /** Cells the head/chain may overwrite: air and liquids. */
    fun isReplaceable(b: Byte): Boolean =
        b == Blocks.AIR || b == Blocks.WATER ||
            b == Blocks.WATERFALL || b == Blocks.LAVA ||
            WaterFlow.isFlowing(b)

    /**
     * Blocks a piston can shove. Multi-cell / stateful blocks are
     * refused so a push can never split a door, bed or star gate,
     * pistons (any state, head included) never move, and rails
     * (v1.27.0) stay put so a push cannot break a track.
     */
    fun isPushable(b: Byte): Boolean =
        !isReplaceable(b) && b != Blocks.BEDROCK && !isAny(b) &&
            !Blocks.isStarGate(b) && !Blocks.isDoor(b) &&
            !Blocks.isBed(b) && !Rail.isRail(b)

    /** One block of a push chain, at its current cell. */
    class Move(val x: Int, val y: Int, val z: Int, val block: Byte)

    /**
     * Plan extending the retracted piston at ([x], [y], [z]).
     * Returns the chain to shift one cell along the facing (nearest
     * first, possibly empty when the head extends into air/liquid),
     * or null when blocked: an unpushable block, a chain longer
     * than [MAX_PUSH], or the chain would leave the world height.
     * Nothing is mutated here; a null plan means zero changes.
     */
    fun planPush(
        get: (Int, Int, Int) -> Byte,
        x: Int, y: Int, z: Int
    ): List<Move>? {
        val base = get(x, y, z)
        if (!isPiston(base) || isExtended(base)) return null
        val d = dirOf(base)
        val chain = ArrayList<Move>(MAX_PUSH)
        var i = 1
        while (true) {
            val cx = x + d[0] * i
            val cy = y + d[1] * i
            val cz = z + d[2] * i
            if (cy !in 0 until World.HEIGHT) return null
            val b = get(cx, cy, cz)
            if (isReplaceable(b)) return chain
            if (!isPushable(b)) return null
            if (chain.size >= MAX_PUSH) return null
            chain.add(Move(cx, cy, cz, b))
            i++
        }
    }

    /**
     * Block a sticky piston pulls back on retract: the single
     * pushable block just beyond the head, or null (plain piston,
     * air/liquid, unpushable, or out of world height).
     */
    fun planPull(
        get: (Int, Int, Int) -> Byte,
        x: Int, y: Int, z: Int
    ): Byte? {
        val base = get(x, y, z)
        if (!isPiston(base) || !isExtended(base) || !isSticky(base)) {
            return null
        }
        val d = dirOf(base)
        val cy = y + d[1] * 2
        if (cy !in 0 until World.HEIGHT) return null
        val b = get(x + d[0] * 2, cy, z + d[2] * 2)
        return if (isPushable(b)) b else null
    }
}
