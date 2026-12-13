package com.tuxunworld.android

/**
 * Building-block expansion (v1.30.0), original designs: dyed wool,
 * roof tiles and roof stairs, a framed glass window, a stone
 * pillar, a wooden beam and a lantern. Kind and facing/axis are
 * encoded in the block id variant, so they ride along in chunk
 * edits, saves and LAN EDIT sync with no new format. Positive byte
 * ids were fully used (0..127) and pistons/rails took unsigned
 * 128..193, so these live in unsigned 194..208, stored as negative
 * bytes: chunk storage, the one-byte-per-cell save format, the
 * 256-entry rule tables and the native mesher (uint8_t) all carry
 * them unchanged, and old saves simply contain none of these ids.
 *
 * Layout: 194..197 dyed wool (red/blue/yellow/green), 198 roof
 * tile block, 199..202 roof stairs (facing 0..3), 203..204 window
 * (axis 0 thin-z panel, 1 thin-x panel), 205 stone pillar,
 * 206..207 wooden beam (long axis x / z), 208 lantern.
 * Bag items are plain Int ids 133..142 (see Items).
 */
object Building {
    private const val BASE_UNSIGNED = 194
    const val COUNT = 15

    // Kinds, in bag-item order.
    const val WOOL_RED = 0
    const val WOOL_BLUE = 1
    const val WOOL_YELLOW = 2
    const val WOOL_GREEN = 3
    const val ROOF_TILE = 4
    const val ROOF_STAIRS = 5
    const val WINDOW = 6
    const val PILLAR = 7
    const val BEAM = 8
    const val LANTERN = 9

    val KIND_NAMES = listOf(
        "红羊毛", "蓝羊毛", "黄羊毛", "绿羊毛", "砖瓦",
        "瓦顶楼梯", "木窗", "石柱", "木梁", "灯笼"
    )

    private fun id(unsigned: Int): Byte = unsigned.toByte()

    /** Every building variant id (for name/variant tables). */
    fun allIds(): List<Byte> =
        (0 until COUNT).map { id(BASE_UNSIGNED + it) }

    fun isAny(b: Byte): Boolean {
        val unsigned = b.toInt() and 0xFF
        return unsigned in BASE_UNSIGNED until BASE_UNSIGNED + COUNT
    }

    /** Kind 0..9 of a variant, -1 for anything else. */
    fun kindOf(b: Byte): Int {
        val unsigned = b.toInt() and 0xFF
        return when (unsigned) {
            194 -> WOOL_RED
            195 -> WOOL_BLUE
            196 -> WOOL_YELLOW
            197 -> WOOL_GREEN
            198 -> ROOF_TILE
            in 199..202 -> ROOF_STAIRS
            203, 204 -> WINDOW
            205 -> PILLAR
            206, 207 -> BEAM
            208 -> LANTERN
            else -> -1
        }
    }

    fun isWool(b: Byte): Boolean = kindOf(b) in WOOL_RED..WOOL_GREEN
    fun isRoofStairs(b: Byte): Boolean = kindOf(b) == ROOF_STAIRS
    fun isWindow(b: Byte): Boolean = kindOf(b) == WINDOW
    fun isPillar(b: Byte): Boolean = kindOf(b) == PILLAR
    fun isBeam(b: Byte): Boolean = kindOf(b) == BEAM
    fun isLantern(b: Byte): Boolean = kindOf(b) == LANTERN

    /** Shape-box kinds (everything except the full cubes). */
    fun isShape(b: Byte): Boolean = when (kindOf(b)) {
        ROOF_STAIRS, WINDOW, PILLAR, BEAM, LANTERN -> true
        else -> false
    }

    /** Full opaque cubes: these eat the greedy face merge. */
    fun isFullCube(b: Byte): Boolean =
        isWool(b) || kindOf(b) == ROOF_TILE

    /** Facing 0..3 of a roof-stairs variant, 0 otherwise. */
    fun stairsFacing(b: Byte): Int =
        if (isRoofStairs(b)) (b.toInt() and 0xFF) - 199 else 0

    /** Axis of a window/beam variant: 0 = thin-z / long-z, 1 = x. */
    fun axisOf(b: Byte): Int = when (b.toInt() and 0xFF) {
        204, 206 -> 1
        else -> 0
    }

    /**
     * Placed variant for a bag [item] given the player's facing
     * turn (0 south, 1 east, 2 north, 3 west). Stairs keep the
     * full facing; window panels sit across the look direction
     * (thin along it, like a door); beams run along the look
     * direction so a row of them forms a ridge or joist line.
     */
    fun placedId(item: Int, facing: Int): Byte {
        val f = facing.coerceIn(0, 3)
        return when (item) {
            Items.WOOL_RED -> id(194)
            Items.WOOL_BLUE -> id(195)
            Items.WOOL_YELLOW -> id(196)
            Items.WOOL_GREEN -> id(197)
            Items.ROOF_TILE -> id(198)
            Items.ROOF_STAIRS -> id(199 + f)
            Items.WINDOW -> id(if (f == 1 || f == 3) 204 else 203)
            Items.PILLAR -> id(205)
            Items.BEAM -> id(if (f == 1 || f == 3) 206 else 207)
            Items.LANTERN -> id(208)
            else -> Blocks.AIR
        }
    }

    /** Representative variant of a bag item (icons, previews). */
    fun iconBlock(item: Int): Byte = placedId(item, 0)

    fun isBuildingItem(item: Int): Boolean =
        item in Items.WOOL_RED..Items.LANTERN

    /** Bag item a variant drops as. */
    fun itemOf(b: Byte): Int = when (kindOf(b)) {
        WOOL_RED -> Items.WOOL_RED
        WOOL_BLUE -> Items.WOOL_BLUE
        WOOL_YELLOW -> Items.WOOL_YELLOW
        WOOL_GREEN -> Items.WOOL_GREEN
        ROOF_TILE -> Items.ROOF_TILE
        ROOF_STAIRS -> Items.ROOF_STAIRS
        WINDOW -> Items.WINDOW
        PILLAR -> Items.PILLAR
        BEAM -> Items.BEAM
        LANTERN -> Items.LANTERN
        else -> b.toInt()
    }

    fun nameOf(b: Byte): String =
        KIND_NAMES.getOrElse(kindOf(b)) { "方块" }

    /** Bare-hand dig seconds, matching the material families. */
    fun hardness(b: Byte): Float = when (kindOf(b)) {
        WOOL_RED, WOOL_BLUE, WOOL_YELLOW, WOOL_GREEN -> 0.25f
        ROOF_TILE, ROOF_STAIRS, PILLAR -> 2.6f
        WINDOW, BEAM -> 1.6f
        LANTERN -> 0.8f
        else -> 1.2f
    }

    fun isStoneLike(b: Byte): Boolean = when (kindOf(b)) {
        ROOF_TILE, ROOF_STAIRS, PILLAR -> true
        else -> false
    }

    fun isWoodLike(b: Byte): Boolean = when (kindOf(b)) {
        WINDOW, BEAM -> true
        else -> false
    }

    /** Hotbar / particle / minimap colour, ARGB. */
    fun color(b: Byte): Int = when (kindOf(b)) {
        WOOL_RED -> 0xFFC83A3A.toInt()
        WOOL_BLUE -> 0xFF3A5AC8.toInt()
        WOOL_YELLOW -> 0xFFF2C230.toInt()
        WOOL_GREEN -> 0xFF4E9A3E.toInt()
        ROOF_TILE, ROOF_STAIRS -> 0xFF7A4A52.toInt()
        WINDOW -> 0xFFBFE6F2.toInt()
        PILLAR -> 0xFF9A9AA2.toInt()
        BEAM -> 0xFF7A5230.toInt()
        LANTERN -> 0xFFFFC45C.toInt()
        else -> 0xFFFFFFFF.toInt()
    }

    /**
     * Shape boxes in block-local coords, same convention as
     * [Blocks.shapeBoxes]. Roof stairs mirror the wood/stone
     * stairs profile (low full step + high back step toward +z
     * at facing 0); the caller rotates by facing. Window: four
     * frame rails plus a thin glass pane and a cross mullion.
     * Pillar: plinth, shaft, capital. Beam: one chunky bar along
     * its axis. Lantern: cap, glowing body, base, hanging loop.
     */
    fun shapeBoxes(b: Byte): List<FloatArray> = when (kindOf(b)) {
        ROOF_STAIRS -> listOf(
            floatArrayOf(0f, 0f, 0f, 1f, 0.5f, 1f),
            floatArrayOf(0f, 0.5f, 0.5f, 1f, 1f, 1f)
        )
        WINDOW -> {
            val axis = axisOf(b)
            // Frame rails + pane in thin-z form, transposed for x.
            val thin = listOf(
                floatArrayOf(0f, 0f, 0.40f, 1f, 0.12f, 0.60f),
                floatArrayOf(0f, 0.88f, 0.40f, 1f, 1f, 0.60f),
                floatArrayOf(0f, 0.12f, 0.40f, 0.12f, 0.88f, 0.60f),
                floatArrayOf(0.88f, 0.12f, 0.40f, 1f, 0.88f, 0.60f),
                floatArrayOf(0.12f, 0.12f, 0.46f, 0.88f, 0.88f, 0.54f),
                floatArrayOf(0.46f, 0.12f, 0.42f, 0.54f, 0.88f, 0.58f),
                floatArrayOf(0.12f, 0.46f, 0.42f, 0.88f, 0.54f, 0.58f)
            )
            if (axis == 0) thin else thin.map {
                floatArrayOf(it[2], it[1], it[0], it[5], it[4], it[3])
            }
        }
        PILLAR -> listOf(
            floatArrayOf(0.14f, 0f, 0.14f, 0.86f, 0.14f, 0.86f),
            floatArrayOf(0.26f, 0.14f, 0.26f, 0.74f, 0.86f, 0.74f),
            floatArrayOf(0.14f, 0.86f, 0.14f, 0.86f, 1f, 0.86f)
        )
        BEAM -> if (axisOf(b) == 1) {
            listOf(floatArrayOf(0f, 0.24f, 0.24f, 1f, 0.76f, 0.76f))
        } else {
            listOf(floatArrayOf(0.24f, 0.24f, 0f, 0.76f, 0.76f, 1f))
        }
        LANTERN -> listOf(
            floatArrayOf(0.30f, 0f, 0.30f, 0.70f, 0.10f, 0.70f),
            floatArrayOf(0.26f, 0.10f, 0.26f, 0.74f, 0.62f, 0.74f),
            floatArrayOf(0.22f, 0.62f, 0.22f, 0.78f, 0.74f, 0.78f),
            floatArrayOf(0.44f, 0.74f, 0.44f, 0.56f, 0.92f, 0.56f)
        )
        else -> listOf(floatArrayOf(0f, 0f, 0f, 1f, 1f, 1f))
    }
}
