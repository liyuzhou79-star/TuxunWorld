package com.tuxunworld.android

/**
 * Building-block expansion (v1.30.0), original designs: dyed wool,
 * roof tiles and roof stairs, a framed glass window, a stone
 * pillar, a wooden beam and a lantern. Kind and facing/axis are
 * encoded in the block id variant, so they ride along in chunk
 * edits, saves and LAN EDIT sync with no new format. Positive byte
 * ids were fully used (0..127) and pistons/rails took
 * 128..193, so these live in 194..208: chunk storage, the
 * one-byte-per-cell save format, the
 * 256-entry rule tables and the native mesher (uint8_t) all carry
 * them unchanged, and old saves simply contain none of these ids.
 *
 * Layout: 194..197 dyed wool (red/blue/yellow/green), 198 roof
 * tile block, 199..202 roof stairs (facing 0..3), 203..204 window
 * (axis 0 thin-z panel, 1 thin-x panel), 205 stone pillar,
 * 206..207 wooden beam (long axis x / z), 208 lantern.
 * Bag items are plain Int ids 133..142 (see Items).
 *
 * v1.36.0 adds 209..217: red/blue carpet (thin shape), fence gate
 * (211/212 closed axis 0/1, 213/214 open axis 0/1), chimney brick
 * (215, opaque full cube), cyan/pink glass (216/217, transparent
 * full cubes). Bag items 143..148.
 *
 * v1.38.0 adds 218..228: bookshelf (218..221 facing, opaque full
 * cube), picture frame (222/223 axis, thin shape), flower pot
 * (224, shape, needs support), brick stairs (225..228 facing,
 * shape). Bag items 149..152.
 *
 * v1.40.0 adds 229..235: wooden table (229, shape, needs
 * support), wooden chair (230..233 facing, shape, needs
 * support), bench (234/235 axis, shape, needs support).
 * Bag items 153..155.
 *
 * v1.42.0 adds 236..245: cabinet (236..239 facing, opaque
 * full cube), mossy stone wall (240, wall shape), brick
 * wall (241, wall shape), log stairs (242..245 facing,
 * shape). Bag items 156..159.
 *
 * v1.44.0 adds 246..249: yellow/green/purple/white carpet
 * (thin shape, same profile as red/blue). Bag items
 * 160..163.
 *
 * v1.46.0 adds 250: mossy stone brick (single-variant opaque
 * full cube, the first block placed through the Int-id path).
 * Bag item 164.
 *
 * v1.47.0 adds 256: blue-pattern stone brick (single-variant
 * opaque full cube), the first block past the old one-byte
 * ceiling after storage widened to Short. Ids 251..255 stay
 * unused so the wide range starts clean at 256; the variant
 * list is therefore 194..250 plus 256, not one run. Bag
 * item 165.
 *
 * v1.49.0 adds 257..260: maple stairs (facing 0..3, shape,
 * wood-like). Bag item 166.
 *
 * v1.51.0 adds 261..264: display cabinet (facing 0..3, opaque
 * full cube, glass doors on the facing side). Bag item 167.
 *
 * v1.53.0 adds 265..268: bluestone stairs (facing 0..3, shape,
 * stone-like). Bag item 168.
 *
 * v1.55.0 adds 269..272: cherry-wood stairs (facing 0..3,
 * shape, wood-like). Bag item 169.
 *
 * v1.57.0 adds 273..276: stone-brick stairs (facing 0..3,
 * shape, stone-like). Bag item 170.
 *
 * v1.59.0 adds 277..280: bamboo stairs (facing 0..3,
 * shape, wood-like). Bag item 171.
 *
 * v1.61.0 adds 281..284: mossy stairs (facing 0..3,
 * shape, stone-like). Bag item 172.
 *
 * v1.63.0 adds 285..288: blue-pattern stairs (facing 0..3,
 * shape, stone-like). Bag item 173.
 *
 * v1.65.0 adds 289..292: sandstone stairs (facing 0..3,
 * shape, stone-like). Bag item 174.
 *
 * v1.67.0 adds 293..296: basalt stairs (facing 0..3,
 * shape, stone-like). Bag item 175.
 *
 * v1.69.0 adds 297..300: wooden awning (facing 0..3,
 * stepped sloped canopy shape, wood-like). Bag item 176.
 *
 * v1.71.0 adds 301..304: stone balustrade (facing 0..3,
 * railing shape with end posts and balusters, stone-like).
 * Bag item 177.
 *
 * v1.78.0 adds 305..308: wooden arch bridge deck (facing
 * 0..3, five stepped deck bands rising then falling along
 * the facing with corner posts, wood-like). Bag item 178.
 */
object Building {
    @PublishedApi internal const val BASE_UNSIGNED = 194
    const val COUNT = 110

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
    // v1.36.0 kinds.
    const val CARPET_RED = 10
    const val CARPET_BLUE = 11
    const val FENCE_GATE = 12
    const val CHIMNEY_BRICK = 13
    const val GLASS_CYAN = 14
    const val GLASS_PINK = 15
    // v1.38.0 kinds.
    const val BOOKSHELF = 16
    const val FRAME = 17
    const val FLOWER_POT = 18
    const val BRICK_STAIRS = 19
    // v1.40.0 kinds.
    const val TABLE = 20
    const val CHAIR = 21
    const val BENCH = 22
    // v1.42.0 kinds.
    const val CABINET = 23
    const val MOSSY_WALL = 24
    const val BRICK_WALL = 25
    const val LOG_STAIRS = 26
    // v1.44.0 kinds.
    const val CARPET_YELLOW = 27
    const val CARPET_GREEN = 28
    const val CARPET_PURPLE = 29
    const val CARPET_WHITE = 30
    // v1.46.0 kind.
    const val MOSSY_STONE_BRICK = 31
    // v1.47.0 kind (block id 256, past the old byte ceiling).
    const val BLUE_PATTERN_BRICK = 32
    // v1.49.0 kind (block ids 257..260).
    const val MAPLE_STAIRS = 33
    // v1.51.0 kind (block ids 261..264).
    const val DISPLAY_CABINET = 34
    // v1.53.0 kind (block ids 265..268).
    const val BLUESTONE_STAIRS = 35
    // v1.55.0 kind (block ids 269..272).
    const val CHERRY_STAIRS = 36
    // v1.57.0 kind (block ids 273..276).
    const val STONE_BRICK_STAIRS = 37
    // v1.59.0 kind (block ids 277..280).
    const val BAMBOO_STAIRS = 38
    // v1.61.0 kind (block ids 281..284).
    const val MOSSY_STAIRS = 39
    // v1.63.0 kind (block ids 285..288).
    const val BLUE_PATTERN_STAIRS = 40
    // v1.65.0 kind (block ids 289..292).
    const val SANDSTONE_STAIRS = 41
    // v1.67.0 kind (block ids 293..296).
    const val BASALT_STAIRS = 42
    // v1.69.0 kind (block ids 297..300).
    const val AWNING = 43
    // v1.71.0 kind (block ids 301..304).
    const val BALUSTRADE = 44
    // v1.78.0 kind (block ids 305..308).
    const val ARCH_DECK = 45

    val KIND_NAMES = listOf(
        "红羊毛", "蓝羊毛", "黄羊毛", "绿羊毛", "砖瓦",
        "瓦顶楼梯", "木窗", "石柱", "木梁", "灯笼",
        "红地毯", "蓝地毯", "篱笆门", "烟囱砖", "青玻璃", "粉玻璃",
        "书架", "画框", "花盆", "砖楼梯",
        "木桌", "木椅", "长凳",
        "柜子", "苔石墙", "砖墙", "原木台阶",
        "黄地毯", "绿地毯", "紫地毯", "白地毯",
        "苔纹石砖",
        "蓝纹石砖",
        "枫木台阶",
        "展示柜",
        "青石台阶",
        "樱木台阶",
        "石砖台阶",
        "竹木台阶",
        "苔纹台阶",
        "蓝纹台阶",
        "沙岩台阶",
        "玄武岩台阶",
        "木遮阳篷",
        "石栏杆",
        "木拱桥面"
    )

    @PublishedApi internal inline fun id(unsigned: Int): Int = unsigned

    /** Every building variant id (for name/variant tables). */
    fun allIds(): List<Int> =
        (BASE_UNSIGNED..250).map { id(it) } + (256..308).map { id(it) }

    inline fun isAny(b: Int): Boolean =
        // Bounds hoist V (v6.320.0): direct comparisons,
        // no range contains on collision/meshing paths.
        (b >= BASE_UNSIGNED && b <= 250) ||
            (b >= 256 && b <= 308)

    /**
     * Kind table for every id (v1.41.0, widened v1.47.0): kindOf was a
     * 23-branch when, and every isX helper (isTable, isChair,
     * needsSupport, isShape, hardness, colour) re-ran it —
     * needsSupport alone ran it seven times per call, on the
     * collision and meshing paths. The table is built once
     * from the same decision below, value for value.
     */
    @PublishedApi internal val KIND_TABLE =
        IntArray(Blocks.MAX_ID + 1) { computeKind(it) }

    /** Kind 0..30 of a variant, -1 for anything else. */
    inline fun kindOf(b: Int): Int = KIND_TABLE[b]

    private fun computeKind(b: Int): Int {
        val unsigned = b
        return when (unsigned) {
            194 -> WOOL_RED
            195 -> WOOL_BLUE
            196 -> WOOL_YELLOW
            197 -> WOOL_GREEN
            198 -> ROOF_TILE
            199, 200, 201, 202 -> ROOF_STAIRS
            203, 204 -> WINDOW
            205 -> PILLAR
            206, 207 -> BEAM
            208 -> LANTERN
            209 -> CARPET_RED
            210 -> CARPET_BLUE
            211, 212, 213, 214 -> FENCE_GATE
            215 -> CHIMNEY_BRICK
            216 -> GLASS_CYAN
            217 -> GLASS_PINK
            218, 219, 220, 221 -> BOOKSHELF
            222, 223 -> FRAME
            224 -> FLOWER_POT
            225, 226, 227, 228 -> BRICK_STAIRS
            229 -> TABLE
            230, 231, 232, 233 -> CHAIR
            234, 235 -> BENCH
            236, 237, 238, 239 -> CABINET
            240 -> MOSSY_WALL
            241 -> BRICK_WALL
            242, 243, 244, 245 -> LOG_STAIRS
            246 -> CARPET_YELLOW
            247 -> CARPET_GREEN
            248 -> CARPET_PURPLE
            249 -> CARPET_WHITE
            250 -> MOSSY_STONE_BRICK
            256 -> BLUE_PATTERN_BRICK
            257, 258, 259, 260 -> MAPLE_STAIRS
            261, 262, 263, 264 -> DISPLAY_CABINET
            265, 266, 267, 268 -> BLUESTONE_STAIRS
            269, 270, 271, 272 -> CHERRY_STAIRS
            273, 274, 275, 276 -> STONE_BRICK_STAIRS
            277, 278, 279, 280 -> BAMBOO_STAIRS
            281, 282, 283, 284 -> MOSSY_STAIRS
            285, 286, 287, 288 -> BLUE_PATTERN_STAIRS
            289, 290, 291, 292 -> SANDSTONE_STAIRS
            293, 294, 295, 296 -> BASALT_STAIRS
            297, 298, 299, 300 -> AWNING
            301, 302, 303, 304 -> BALUSTRADE
            305, 306, 307, 308 -> ARCH_DECK
            else -> -1
        }
    }

    inline fun isWool(b: Int): Boolean =
        kindOf(b).let { it >= WOOL_RED && it <= WOOL_GREEN }
    inline fun isRoofStairs(b: Int): Boolean = kindOf(b) == ROOF_STAIRS
    inline fun isWindow(b: Int): Boolean = kindOf(b) == WINDOW
    inline fun isPillar(b: Int): Boolean = kindOf(b) == PILLAR
    inline fun isBeam(b: Int): Boolean = kindOf(b) == BEAM
    inline fun isLantern(b: Int): Boolean = kindOf(b) == LANTERN
    inline fun isCarpet(b: Int): Boolean =
        when (kindOf(b)) {
            CARPET_RED, CARPET_BLUE,
            CARPET_YELLOW, CARPET_GREEN,
            CARPET_PURPLE, CARPET_WHITE -> true
            else -> false
        }
    inline fun isFenceGate(b: Int): Boolean = kindOf(b) == FENCE_GATE
    inline fun isGateOpen(b: Int): Boolean =
        b >= 213 && b <= 214
    inline fun isChimneyBrick(b: Int): Boolean = kindOf(b) == CHIMNEY_BRICK
    inline fun isColoredGlass(b: Int): Boolean =
        kindOf(b).let { it >= GLASS_CYAN && it <= GLASS_PINK }
    inline fun isBookshelf(b: Int): Boolean = kindOf(b) == BOOKSHELF
    inline fun isFrame(b: Int): Boolean = kindOf(b) == FRAME
    inline fun isFlowerPot(b: Int): Boolean = kindOf(b) == FLOWER_POT
    inline fun isBrickStairs(b: Int): Boolean = kindOf(b) == BRICK_STAIRS
    inline fun isTable(b: Int): Boolean = kindOf(b) == TABLE
    inline fun isChair(b: Int): Boolean = kindOf(b) == CHAIR
    inline fun isBench(b: Int): Boolean = kindOf(b) == BENCH
    inline fun isCabinet(b: Int): Boolean = kindOf(b) == CABINET
    /** Wall variants (v1.42.0): fence-like profile, 1.5 tall. */
    inline fun isWall(b: Int): Boolean =
        kindOf(b).let { it >= MOSSY_WALL && it <= BRICK_WALL }
    inline fun isLogStairs(b: Int): Boolean = kindOf(b) == LOG_STAIRS
    inline fun isMossyStoneBrick(b: Int): Boolean =
        kindOf(b) == MOSSY_STONE_BRICK
    inline fun isBluePatternBrick(b: Int): Boolean =
        kindOf(b) == BLUE_PATTERN_BRICK
    inline fun isMapleStairs(b: Int): Boolean = kindOf(b) == MAPLE_STAIRS
    inline fun isDisplayCabinet(b: Int): Boolean =
        kindOf(b) == DISPLAY_CABINET
    inline fun isBluestoneStairs(b: Int): Boolean =
        kindOf(b) == BLUESTONE_STAIRS
    inline fun isCherryStairs(b: Int): Boolean =
        kindOf(b) == CHERRY_STAIRS
    inline fun isStoneBrickStairs(b: Int): Boolean =
        kindOf(b) == STONE_BRICK_STAIRS
    inline fun isBambooStairs(b: Int): Boolean =
        kindOf(b) == BAMBOO_STAIRS
    inline fun isMossyStairs(b: Int): Boolean =
        kindOf(b) == MOSSY_STAIRS
    inline fun isBluePatternStairs(b: Int): Boolean =
        kindOf(b) == BLUE_PATTERN_STAIRS
    inline fun isSandstoneStairs(b: Int): Boolean =
        kindOf(b) == SANDSTONE_STAIRS
    inline fun isBasaltStairs(b: Int): Boolean =
        kindOf(b) == BASALT_STAIRS
    inline fun isAwning(b: Int): Boolean =
        kindOf(b) == AWNING
    inline fun isBalustrade(b: Int): Boolean =
        kindOf(b) == BALUSTRADE
    inline fun isArchDeck(b: Int): Boolean =
        kindOf(b) == ARCH_DECK
    /** Stairs-profile building variants (roof + brick + log). */
    inline fun isBuildingStairs(b: Int): Boolean =
        when (kindOf(b)) {
            ROOF_STAIRS, BRICK_STAIRS, LOG_STAIRS,
            MAPLE_STAIRS, BLUESTONE_STAIRS,
            CHERRY_STAIRS, STONE_BRICK_STAIRS,
            BAMBOO_STAIRS, MOSSY_STAIRS,
            BLUE_PATTERN_STAIRS, SANDSTONE_STAIRS,
            BASALT_STAIRS -> true
            else -> false
        }

    /** Same gate with open state flipped (axis kept). */
    inline fun toggledGate(b: Int): Int {
        val unsigned = b
        return if (unsigned >= 211 && unsigned <= 214) {
            if (unsigned < 213) unsigned + 2 else unsigned - 2
        } else {
            b
        }
    }

    /**
     * Carpet/gate need a solid block underneath (v1.36.0); the
     * picture frame stands on the floor and the flower pot sits
     * on a surface too (v1.38.0).
     */
    inline fun needsSupport(b: Int): Boolean =
        when (kindOf(b)) {
            CARPET_RED, CARPET_BLUE, FENCE_GATE, FRAME,
            FLOWER_POT, TABLE, CHAIR, BENCH,
            CARPET_YELLOW, CARPET_GREEN,
            CARPET_PURPLE, CARPET_WHITE -> true
            else -> false
        }

    /** Shape-box kinds (everything except the full cubes). */
    inline fun isShape(b: Int): Boolean = when (kindOf(b)) {
        ROOF_STAIRS, WINDOW, PILLAR, BEAM, LANTERN,
        CARPET_RED, CARPET_BLUE, FENCE_GATE,
        FRAME, FLOWER_POT, BRICK_STAIRS, TABLE, CHAIR, BENCH,
        MOSSY_WALL, BRICK_WALL, LOG_STAIRS, MAPLE_STAIRS,
        BLUESTONE_STAIRS, CHERRY_STAIRS, STONE_BRICK_STAIRS,
        BAMBOO_STAIRS, MOSSY_STAIRS, BLUE_PATTERN_STAIRS,
        SANDSTONE_STAIRS, BASALT_STAIRS, AWNING, BALUSTRADE,
        ARCH_DECK,
        CARPET_YELLOW, CARPET_GREEN, CARPET_PURPLE,
        CARPET_WHITE -> true
        else -> false
    }

    /** Full opaque cubes: these eat the greedy face merge. */
    inline fun isFullCube(b: Int): Boolean =
        when (kindOf(b)) {
            WOOL_RED, WOOL_BLUE, WOOL_YELLOW,
            WOOL_GREEN, ROOF_TILE,
            CHIMNEY_BRICK, BOOKSHELF, CABINET,
            MOSSY_STONE_BRICK, BLUE_PATTERN_BRICK,
            DISPLAY_CABINET -> true
            else -> false
        }

    /** Facing 0..3 of a building-stairs variant, 0 otherwise. */
    inline fun stairsFacing(b: Int): Int =
        when (kindOf(b)) {
            ROOF_STAIRS -> b - 199
            BRICK_STAIRS -> b - 225
            LOG_STAIRS -> b - 242
            MAPLE_STAIRS -> b - 257
            BLUESTONE_STAIRS -> b - 265
            CHERRY_STAIRS -> b - 269
            STONE_BRICK_STAIRS -> b - 273
            BAMBOO_STAIRS -> b - 277
            MOSSY_STAIRS -> b - 281
            BLUE_PATTERN_STAIRS -> b - 285
            SANDSTONE_STAIRS -> b - 289
            BASALT_STAIRS -> b - 293
            else -> 0
        }

    /** Facing 0..3 of an awning variant, 0 otherwise. */
    inline fun awningFacing(b: Int): Int =
        if (isAwning(b)) b - 297 else 0

    /** Facing 0..3 of a balustrade variant, 0 otherwise. */
    inline fun balustradeFacing(b: Int): Int =
        if (isBalustrade(b)) b - 301 else 0

    /** Facing 0..3 of an arch-deck variant, 0 otherwise. */
    inline fun archDeckFacing(b: Int): Int =
        if (isArchDeck(b)) b - 305 else 0

    /** Facing 0..3 of a bookshelf variant, 0 otherwise. */
    inline fun bookshelfFacing(b: Int): Int =
        if (isBookshelf(b)) b - 218 else 0

    /** Facing 0..3 of a cabinet variant, 0 otherwise. */
    inline fun cabinetFacing(b: Int): Int =
        if (isCabinet(b)) b - 236 else 0

    /** Facing 0..3 of a display-cabinet variant, 0 otherwise. */
    inline fun displayCabinetFacing(b: Int): Int =
        if (isDisplayCabinet(b)) b - 261 else 0

    /** Facing 0..3 of a chair variant, 0 otherwise. */
    inline fun chairFacing(b: Int): Int =
        if (isChair(b)) b - 230 else 0

    /** Axis of a window/beam/bench variant: 0 = z, 1 = x. */
    inline fun axisOf(b: Int): Int = when (b) {
        204, 206, 212, 214, 223, 235 -> 1
        else -> 0
    }

    /**
     * Placed variant for a bag [item] given the player's facing
     * turn (0 south, 1 east, 2 north, 3 west). Stairs keep the
     * full facing; window panels sit across the look direction
     * (thin along it, like a door); beams run along the look
     * direction so a row of them forms a ridge or joist line.
     */
    inline fun placedId(item: Int, facing: Int): Int {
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
            Items.CARPET_RED -> id(209)
            Items.CARPET_BLUE -> id(210)
            // Gate panel sits across the look direction, closed.
            Items.FENCE_GATE ->
                id(if (f == 1 || f == 3) 212 else 211)
            Items.CHIMNEY_BRICK -> id(215)
            Items.GLASS_CYAN -> id(216)
            Items.GLASS_PINK -> id(217)
            // Bookshelf front and brick stairs keep full facing;
            // the frame panel sits across the look direction.
            Items.BOOKSHELF -> id(218 + f)
            Items.FRAME -> id(if (f == 1 || f == 3) 223 else 222)
            Items.FLOWER_POT -> id(224)
            Items.BRICK_STAIRS -> id(225 + f)
            Items.TABLE -> id(229)
            // Chair seat faces the look direction (backrest
            // behind); bench seat runs along the look direction.
            Items.CHAIR -> id(230 + f)
            Items.BENCH -> id(if (f == 1 || f == 3) 235 else 234)
            // Cabinet doors and log stairs keep the full facing;
            // walls are symmetric like the stone wall.
            Items.CABINET -> id(236 + f)
            Items.MOSSY_WALL -> id(240)
            Items.BRICK_WALL -> id(241)
            Items.LOG_STAIRS -> id(242 + f)
            // Carpet colours are symmetric like red/blue.
            Items.CARPET_YELLOW -> id(246)
            Items.CARPET_GREEN -> id(247)
            Items.CARPET_PURPLE -> id(248)
            Items.CARPET_WHITE -> id(249)
            Items.MOSSY_STONE_BRICK -> id(250)
            Items.BLUE_PATTERN_BRICK -> id(256)
            Items.MAPLE_STAIRS -> id(257 + f)
            Items.DISPLAY_CABINET -> id(261 + f)
            Items.BLUESTONE_STAIRS -> id(265 + f)
            Items.CHERRY_STAIRS -> id(269 + f)
            Items.STONE_BRICK_STAIRS -> id(273 + f)
            Items.BAMBOO_STAIRS -> id(277 + f)
            Items.MOSSY_STAIRS -> id(281 + f)
            Items.BLUE_PATTERN_STAIRS -> id(285 + f)
            Items.SANDSTONE_STAIRS -> id(289 + f)
            Items.BASALT_STAIRS -> id(293 + f)
            Items.AWNING -> id(297 + f)
            Items.BALUSTRADE -> id(301 + f)
            Items.ARCH_DECK -> id(305 + f)
            else -> Blocks.AIR
        }
    }

    /** Representative variant of a bag item (icons, previews). */
    inline fun iconBlock(item: Int): Int = placedId(item, 0)

    inline fun isBuildingItem(item: Int): Boolean =
        // Bounds hoist (v6.338.0): direct comparisons.
        item >= Items.WOOL_RED && item <= Items.ARCH_DECK

    /** Bag item a variant drops as. */
    inline fun itemOf(b: Int): Int = when (kindOf(b)) {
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
        CARPET_RED -> Items.CARPET_RED
        CARPET_BLUE -> Items.CARPET_BLUE
        FENCE_GATE -> Items.FENCE_GATE
        CHIMNEY_BRICK -> Items.CHIMNEY_BRICK
        GLASS_CYAN -> Items.GLASS_CYAN
        GLASS_PINK -> Items.GLASS_PINK
        BOOKSHELF -> Items.BOOKSHELF
        FRAME -> Items.FRAME
        FLOWER_POT -> Items.FLOWER_POT
        BRICK_STAIRS -> Items.BRICK_STAIRS
        TABLE -> Items.TABLE
        CHAIR -> Items.CHAIR
        BENCH -> Items.BENCH
        CABINET -> Items.CABINET
        MOSSY_WALL -> Items.MOSSY_WALL
        BRICK_WALL -> Items.BRICK_WALL
        LOG_STAIRS -> Items.LOG_STAIRS
        CARPET_YELLOW -> Items.CARPET_YELLOW
        CARPET_GREEN -> Items.CARPET_GREEN
        CARPET_PURPLE -> Items.CARPET_PURPLE
        CARPET_WHITE -> Items.CARPET_WHITE
        MOSSY_STONE_BRICK -> Items.MOSSY_STONE_BRICK
        BLUE_PATTERN_BRICK -> Items.BLUE_PATTERN_BRICK
        MAPLE_STAIRS -> Items.MAPLE_STAIRS
        DISPLAY_CABINET -> Items.DISPLAY_CABINET
        BLUESTONE_STAIRS -> Items.BLUESTONE_STAIRS
        CHERRY_STAIRS -> Items.CHERRY_STAIRS
        STONE_BRICK_STAIRS -> Items.STONE_BRICK_STAIRS
        BAMBOO_STAIRS -> Items.BAMBOO_STAIRS
        MOSSY_STAIRS -> Items.MOSSY_STAIRS
        BLUE_PATTERN_STAIRS -> Items.BLUE_PATTERN_STAIRS
        SANDSTONE_STAIRS -> Items.SANDSTONE_STAIRS
        BASALT_STAIRS -> Items.BASALT_STAIRS
        AWNING -> Items.AWNING
        BALUSTRADE -> Items.BALUSTRADE
        ARCH_DECK -> Items.ARCH_DECK
        else -> b
    }

    inline fun nameOf(b: Int): String =
        KIND_NAMES.getOrElse(kindOf(b)) { "方块" }

    /** Bare-hand dig seconds, matching the material families. */
    inline fun hardness(b: Int): Float = when (kindOf(b)) {
        WOOL_RED, WOOL_BLUE, WOOL_YELLOW, WOOL_GREEN -> 0.25f
        ROOF_TILE, ROOF_STAIRS, PILLAR -> 2.6f
        WINDOW, BEAM, FENCE_GATE -> 1.6f
        LANTERN -> 0.8f
        CARPET_RED, CARPET_BLUE, CARPET_YELLOW,
        CARPET_GREEN, CARPET_PURPLE, CARPET_WHITE -> 0.12f
        CHIMNEY_BRICK, BRICK_STAIRS, MOSSY_STONE_BRICK,
        BLUE_PATTERN_BRICK, BLUESTONE_STAIRS,
        STONE_BRICK_STAIRS, MOSSY_STAIRS,
        BLUE_PATTERN_STAIRS, SANDSTONE_STAIRS,
        BASALT_STAIRS, BALUSTRADE -> 2.6f
        GLASS_CYAN, GLASS_PINK -> 0.25f
        BOOKSHELF, FRAME, TABLE, CHAIR, BENCH, CABINET,
        LOG_STAIRS, MAPLE_STAIRS, DISPLAY_CABINET,
        CHERRY_STAIRS, BAMBOO_STAIRS, AWNING, ARCH_DECK -> 1.6f
        MOSSY_WALL, BRICK_WALL -> 2.6f
        FLOWER_POT -> 0.5f
        else -> 1.2f
    }

    inline fun isStoneLike(b: Int): Boolean = when (kindOf(b)) {
        ROOF_TILE, ROOF_STAIRS, PILLAR, CHIMNEY_BRICK,
        BRICK_STAIRS, MOSSY_WALL, BRICK_WALL,
        MOSSY_STONE_BRICK, BLUE_PATTERN_BRICK,
        BLUESTONE_STAIRS, STONE_BRICK_STAIRS,
        MOSSY_STAIRS, BLUE_PATTERN_STAIRS,
        SANDSTONE_STAIRS, BASALT_STAIRS, BALUSTRADE -> true
        else -> false
    }

    inline fun isWoodLike(b: Int): Boolean = when (kindOf(b)) {
        WINDOW, BEAM, FENCE_GATE, BOOKSHELF, FRAME,
        TABLE, CHAIR, BENCH, CABINET, LOG_STAIRS,
        MAPLE_STAIRS, DISPLAY_CABINET, CHERRY_STAIRS,
        BAMBOO_STAIRS, AWNING, ARCH_DECK -> true
        else -> false
    }

    /** Hotbar / particle / minimap colour, ARGB. */
    inline fun color(b: Int): Int = when (kindOf(b)) {
        WOOL_RED -> 0xFFC83A3A.toInt()
        WOOL_BLUE -> 0xFF3A5AC8.toInt()
        WOOL_YELLOW -> 0xFFF2C230.toInt()
        WOOL_GREEN -> 0xFF4E9A3E.toInt()
        ROOF_TILE, ROOF_STAIRS -> 0xFF7A4A52.toInt()
        WINDOW -> 0xFFBFE6F2.toInt()
        PILLAR -> 0xFF9A9AA2.toInt()
        BEAM -> 0xFF7A5230.toInt()
        LANTERN -> 0xFFFFC45C.toInt()
        CARPET_RED -> 0xFFB83A44.toInt()
        CARPET_BLUE -> 0xFF3A5AC8.toInt()
        FENCE_GATE -> 0xFFC49A5C.toInt()
        CHIMNEY_BRICK -> 0xFF8A4A3A.toInt()
        GLASS_CYAN -> 0xFF7AD8E8.toInt()
        GLASS_PINK -> 0xFFF2A8C8.toInt()
        BOOKSHELF -> 0xFF9A6A42.toInt()
        FRAME -> 0xFFC8A86A.toInt()
        FLOWER_POT -> 0xFFB85A3A.toInt()
        BRICK_STAIRS -> 0xFF8A4A3A.toInt()
        TABLE -> 0xFFA8743E.toInt()
        CHAIR -> 0xFF96683A.toInt()
        BENCH -> 0xFFB0824A.toInt()
        CABINET -> 0xFF8A5E34.toInt()
        MOSSY_WALL -> 0xFF6E7A62.toInt()
        BRICK_WALL -> 0xFF9A4A3A.toInt()
        LOG_STAIRS -> 0xFF7A5230.toInt()
        CARPET_YELLOW -> 0xFFE3B84A.toInt()
        CARPET_GREEN -> 0xFF4E9A3E.toInt()
        CARPET_PURPLE -> 0xFF7A4A9A.toInt()
        CARPET_WHITE -> 0xFFF2EEE4.toInt()
        MOSSY_STONE_BRICK -> 0xFF75806A.toInt()
        BLUE_PATTERN_BRICK -> 0xFF6A7A96.toInt()
        MAPLE_STAIRS -> 0xFFA85A3A.toInt()
        DISPLAY_CABINET -> 0xFF6E5A3E.toInt()
        BLUESTONE_STAIRS -> 0xFF6E8296.toInt()
        CHERRY_STAIRS -> 0xFFC88A7A.toInt()
        STONE_BRICK_STAIRS -> 0xFF8A8A92.toInt()
        BAMBOO_STAIRS -> 0xFF7AB85C.toInt()
        MOSSY_STAIRS -> 0xFF6E7D62.toInt()
        BLUE_PATTERN_STAIRS -> 0xFF5E7396.toInt()
        SANDSTONE_STAIRS -> 0xFFD8C49A.toInt()
        BASALT_STAIRS -> 0xFF3E3E46.toInt()
        AWNING -> 0xFFC85A4A.toInt()
        BALUSTRADE -> 0xFFB8B8C0.toInt()
        ARCH_DECK -> 0xFFB07F45.toInt()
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
    fun shapeBoxes(b: Int): List<FloatArray> = when (kindOf(b)) {
        ROOF_STAIRS, BRICK_STAIRS, LOG_STAIRS,
        MAPLE_STAIRS, BLUESTONE_STAIRS, CHERRY_STAIRS,
        STONE_BRICK_STAIRS, BAMBOO_STAIRS,
        MOSSY_STAIRS, BLUE_PATTERN_STAIRS,
        SANDSTONE_STAIRS, BASALT_STAIRS -> listOf(
            floatArrayOf(0f, 0f, 0f, 1f, 0.5f, 1f),
            floatArrayOf(0f, 0.5f, 0.5f, 1f, 1f, 1f)
        )
        BALUSTRADE -> listOf(
            // Stone balustrade (v1.71.0): end posts with
            // caps, top and bottom rails and three turned
            // balusters, panel running along x at facing 0
            // (the caller rotates by facing). A jump-proof
            // railing for balconies, bridges and stairwells.
            floatArrayOf(0.02f, 0f, 0.38f, 0.18f, 0.92f, 0.62f),
            floatArrayOf(0.82f, 0f, 0.38f, 0.98f, 0.92f, 0.62f),
            floatArrayOf(0f, 0.92f, 0.34f, 0.20f, 1f, 0.66f),
            floatArrayOf(0.80f, 0.92f, 0.34f, 1f, 1f, 0.66f),
            floatArrayOf(0.10f, 0.78f, 0.42f, 0.90f, 0.90f, 0.58f),
            floatArrayOf(0.10f, 0.10f, 0.42f, 0.90f, 0.20f, 0.58f),
            floatArrayOf(0.27f, 0.20f, 0.44f, 0.37f, 0.78f, 0.56f),
            floatArrayOf(0.45f, 0.20f, 0.44f, 0.55f, 0.78f, 0.56f),
            floatArrayOf(0.63f, 0.20f, 0.44f, 0.73f, 0.78f, 0.56f)
        )
        ARCH_DECK -> listOf(
            // Wooden arch bridge deck (v1.78.0): five deck
            // bands stepping up then down along +z at
            // facing 0 (the caller rotates by facing), plus
            // four corner posts with caps. Rows of them
            // span a river or gully as an arched bridge;
            // the crown tops at 0.58 so the half-step
            // assist walks the arch smoothly.
            floatArrayOf(0f, 0.06f, 0f, 1f, 0.22f, 0.20f),
            floatArrayOf(0f, 0.24f, 0.20f, 1f, 0.42f, 0.40f),
            floatArrayOf(0f, 0.40f, 0.40f, 1f, 0.58f, 0.60f),
            floatArrayOf(0f, 0.24f, 0.60f, 1f, 0.42f, 0.80f),
            floatArrayOf(0f, 0.06f, 0.80f, 1f, 0.22f, 1f),
            floatArrayOf(0.02f, 0f, 0.02f, 0.12f, 0.66f, 0.12f),
            floatArrayOf(0.88f, 0f, 0.02f, 0.98f, 0.66f, 0.12f),
            floatArrayOf(0.02f, 0f, 0.88f, 0.12f, 0.66f, 0.98f),
            floatArrayOf(0.88f, 0f, 0.88f, 0.98f, 0.66f, 0.98f)
        )
        AWNING -> listOf(
            // Stepped sloped canopy (v1.69.0): three canvas
            // bands stepping down toward +z at facing 0 (the
            // caller rotates by facing), plus two side
            // brackets under the front band. Mounted over a
            // door or window; no support needed below.
            floatArrayOf(0f, 0.78f, 0f, 1f, 0.92f, 0.34f),
            floatArrayOf(0f, 0.58f, 0.34f, 1f, 0.72f, 0.67f),
            floatArrayOf(0f, 0.38f, 0.67f, 1f, 0.52f, 1f),
            floatArrayOf(0f, 0.10f, 0.78f, 0.12f, 0.38f, 0.92f),
            floatArrayOf(0.88f, 0.10f, 0.78f, 1f, 0.38f, 0.92f)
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
        CARPET_RED, CARPET_BLUE, CARPET_YELLOW,
        CARPET_GREEN, CARPET_PURPLE, CARPET_WHITE -> listOf(
            // Thin woven sheet, stepped over like a rug.
            floatArrayOf(0f, 0f, 0f, 1f, 0.08f, 1f)
        )
        FENCE_GATE -> {
            // Closed: two end posts + two rails + diagonal brace
            // across the cell. Open: the leaf swung to one side.
            val thin = if (isGateOpen(b)) {
                listOf(
                    floatArrayOf(0f, 0f, 0.38f, 0.14f, 1f, 0.62f),
                    floatArrayOf(0.86f, 0f, 0.38f, 1f, 1f, 0.62f),
                    floatArrayOf(0f, 0.62f, 0f, 0.12f, 0.78f, 1f),
                    floatArrayOf(0f, 0.24f, 0f, 0.12f, 0.40f, 1f),
                    floatArrayOf(0f, 0.40f, 0.44f, 0.12f, 0.62f, 0.56f)
                )
            } else {
                listOf(
                    floatArrayOf(0f, 0f, 0.38f, 0.14f, 1f, 0.62f),
                    floatArrayOf(0.86f, 0f, 0.38f, 1f, 1f, 0.62f),
                    floatArrayOf(0f, 0.62f, 0.44f, 1f, 0.78f, 0.56f),
                    floatArrayOf(0f, 0.24f, 0.44f, 1f, 0.40f, 0.56f),
                    floatArrayOf(0.14f, 0.40f, 0.44f, 0.86f, 0.62f, 0.56f)
                )
            }
            if (axisOf(b) == 0) thin else thin.map {
                floatArrayOf(it[2], it[1], it[0], it[5], it[4], it[3])
            }
        }
        FRAME -> {
            // Standing picture frame: four rails, canvas panel
            // and a raised hill-and-sun relief on the front.
            val thin = listOf(
                floatArrayOf(0.06f, 0.06f, 0.42f, 0.94f, 0.18f, 0.58f),
                floatArrayOf(0.06f, 0.82f, 0.42f, 0.94f, 0.94f, 0.58f),
                floatArrayOf(0.06f, 0.18f, 0.42f, 0.18f, 0.82f, 0.58f),
                floatArrayOf(0.82f, 0.18f, 0.42f, 0.94f, 0.82f, 0.58f),
                floatArrayOf(0.18f, 0.18f, 0.46f, 0.82f, 0.82f, 0.54f),
                floatArrayOf(0.24f, 0.24f, 0.54f, 0.58f, 0.48f, 0.60f),
                floatArrayOf(0.62f, 0.58f, 0.54f, 0.76f, 0.72f, 0.60f)
            )
            if (axisOf(b) == 0) thin else thin.map {
                floatArrayOf(it[2], it[1], it[0], it[5], it[4], it[3])
            }
        }
        FLOWER_POT -> listOf(
            // Terracotta pot, soil, stem, leaves and a bloom.
            floatArrayOf(0.30f, 0f, 0.30f, 0.70f, 0.10f, 0.70f),
            floatArrayOf(0.26f, 0.10f, 0.26f, 0.74f, 0.38f, 0.74f),
            floatArrayOf(0.22f, 0.38f, 0.22f, 0.78f, 0.48f, 0.78f),
            floatArrayOf(0.30f, 0.44f, 0.30f, 0.70f, 0.50f, 0.70f),
            floatArrayOf(0.46f, 0.50f, 0.46f, 0.54f, 0.74f, 0.54f),
            floatArrayOf(0.32f, 0.58f, 0.44f, 0.48f, 0.66f, 0.56f),
            floatArrayOf(0.52f, 0.64f, 0.44f, 0.68f, 0.72f, 0.56f),
            floatArrayOf(0.38f, 0.74f, 0.38f, 0.62f, 0.90f, 0.62f),
            floatArrayOf(0.46f, 0.82f, 0.46f, 0.54f, 0.96f, 0.54f)
        )
        TABLE -> listOf(
            // Top slab, apron rails and four legs.
            floatArrayOf(0.02f, 0.66f, 0.02f, 0.98f, 0.75f, 0.98f),
            floatArrayOf(0.10f, 0.54f, 0.10f, 0.90f, 0.66f, 0.20f),
            floatArrayOf(0.10f, 0.54f, 0.80f, 0.90f, 0.66f, 0.90f),
            floatArrayOf(0.10f, 0f, 0.10f, 0.22f, 0.66f, 0.22f),
            floatArrayOf(0.78f, 0f, 0.10f, 0.90f, 0.66f, 0.22f),
            floatArrayOf(0.10f, 0f, 0.78f, 0.22f, 0.66f, 0.90f),
            floatArrayOf(0.78f, 0f, 0.78f, 0.90f, 0.66f, 0.90f)
        )
        CHAIR -> listOf(
            // Seat, backrest at -z (sitter faces +z at facing
            // 0; caller rotates by chairFacing), four legs.
            floatArrayOf(0.16f, 0.42f, 0.16f, 0.84f, 0.52f, 0.84f),
            floatArrayOf(0.16f, 0.52f, 0.14f, 0.84f, 1f, 0.24f),
            floatArrayOf(0.20f, 0.72f, 0.24f, 0.80f, 0.84f, 0.28f),
            floatArrayOf(0.18f, 0f, 0.18f, 0.28f, 0.42f, 0.28f),
            floatArrayOf(0.72f, 0f, 0.18f, 0.82f, 0.42f, 0.28f),
            floatArrayOf(0.18f, 0f, 0.72f, 0.28f, 0.42f, 0.82f),
            floatArrayOf(0.72f, 0f, 0.72f, 0.82f, 0.42f, 0.82f)
        )
        MOSSY_WALL, BRICK_WALL -> listOf(
            // Same wall profile as the stone wall: centre post
            // plus rails both ways, so runs read as one wall.
            floatArrayOf(0.38f, 0f, 0.38f, 0.62f, 1f, 0.62f),
            floatArrayOf(0f, 0.62f, 0.44f, 1f, 0.78f, 0.56f),
            floatArrayOf(0f, 0.24f, 0.44f, 1f, 0.40f, 0.56f),
            floatArrayOf(0.44f, 0.62f, 0f, 0.56f, 0.78f, 1f),
            floatArrayOf(0.44f, 0.24f, 0f, 0.56f, 0.40f, 1f)
        )
        BENCH -> {
            // Long seat along z at axis 0, end leg panels and a
            // stretcher; transposed for axis 1.
            val alongZ = listOf(
                floatArrayOf(0.22f, 0.40f, 0.02f, 0.78f, 0.50f, 0.98f),
                floatArrayOf(0.26f, 0f, 0.08f, 0.74f, 0.40f, 0.20f),
                floatArrayOf(0.26f, 0f, 0.80f, 0.74f, 0.40f, 0.92f),
                floatArrayOf(0.44f, 0.14f, 0.20f, 0.56f, 0.24f, 0.80f)
            )
            if (axisOf(b) == 0) alongZ else alongZ.map {
                floatArrayOf(it[2], it[1], it[0], it[5], it[4], it[3])
            }
        }
        else -> listOf(floatArrayOf(0f, 0f, 0f, 1f, 1f, 1f))
    }
}
