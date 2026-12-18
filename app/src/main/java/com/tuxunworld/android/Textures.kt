package com.tuxunworld.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.abs
import kotlin.random.Random

/**
 * Texture atlas (v1.11.0): 128px tiles built from CC0 ambientCG
 * materials (see CREDITS.md and tools/build_atlas.py), shipped as
 * assets/textures/atlas.png. The original procedural atlas remains as
 * a fallback if the asset cannot be decoded.
 */
object Textures {
    const val COLS = 8
    const val ROWS = 25
    const val TILE = 128

    /**
     * Alpha-cutout tiles (v4.3.0): crossed plants and
     * friends. The fragment shaders discard alpha < 0.5
     * on these tiles even in the opaque pass, and both
     * shipped atlases paint them on a transparent
     * background with thin pointed silhouettes. Keep in
     * step with the cutout list in Renderer shaders.
     */
    val CUTOUT_TILES: List<Int> = listOf(
        27, 35, 36, 37, 38, 40, 41, 42, 43, 44, 45,
        64, 67, 68, 70, 72, 73, 74, 76, 139, 140, 141
    )

    private const val T_GRASS_TOP = 0
    private const val T_GRASS_SIDE = 1
    private const val T_DIRT = 2
    private const val T_STONE = 3
    private const val T_SAND = 4
    private const val T_LOG_SIDE = 5
    private const val T_LOG_TOP = 6
    private const val T_LEAVES = 7
    private const val T_PLANKS = 8
    private const val T_GLASS = 9
    private const val T_BRICK = 10
    private const val T_WATER = 11
    private const val T_COAL = 12
    private const val T_CRYSTAL = 13
    private const val T_BEDROCK = 14
    private const val T_GRAVEL = 15
    private const val T_SNOW = 16
    private const val T_STONE_BRICK = 17
    private const val T_GOLD = 18
    private const val T_WORKBENCH = 19
    private const val T_CACTUS = 20
    private const val T_SANDSTONE = 21
    private const val T_ICE = 22
    private const val T_BED_TOP = 23
    private const val T_BED_SIDE = 24
    private const val T_JUNGLE_TOP = 25
    private const val T_JUNGLE_SIDE = 26
    private const val T_BERRY_BUSH = 27
    private const val T_WOOL = 28
    private const val T_DOOR = 29
    private const val T_TORCH = 30
    private const val T_CHEST = 31
    private const val T_CAMPFIRE = 32
    // Farming (v1.8.0); atlas has 40 slots, these use 33..38.
    private const val T_FARMLAND_DRY = 33
    private const val T_FARMLAND_WET = 34
    private const val T_SPROUT = 35
    private const val T_BERRY_CROP = 36
    private const val T_WHEAT_YOUNG = 37
    private const val T_WHEAT_MATURE = 38
    private const val T_IRON_ORE = 39
    // Ecology details (v1.15.0); atlas row 6, tiles 40..45. Original
    // procedural drawing in both art styles (see CREDITS.md).
    private const val T_MUSHROOM_RED = 40
    private const val T_MUSHROOM_BROWN = 41
    private const val T_FLOWER_YELLOW = 42
    private const val T_FLOWER_BLUE = 43
    private const val T_DEAD_BUSH = 44
    private const val T_REED = 45
    // Two-block bed tops (v1.17.0), last two atlas slots.
    private const val T_BED_HEAD = 46
    private const val T_BED_FOOT = 47
    // Waterfall curtain (v1.18.0); atlas row 7, original drawing in
    // both art styles (tools/paint_v118_tiles.py, see CREDITS.md).
    private const val T_WATERFALL = 48
    // Enchanting table (v1.19.0), tile 49, both art styles original.
    private const val T_ENCHANT_TABLE = 49
    // Star-sand dimension (v1.20.0), tiles 50..55, both art styles
    // original (tools/paint_v120_tiles.py, see CREDITS.md).
    private const val T_STAR_GATE = 50
    private const val T_STAR_SAND = 51
    private const val T_EMBER_ROCK = 52
    private const val T_EMBER_ORE = 53
    private const val T_LAVA = 54
    private const val T_EMBER_BLOCK = 55
    // Star-glow signal tiles (v1.23.0); atlas row 8, tiles 56..63,
    // original drawing in both art styles (tools/paint_v123_tiles.py).
    private const val T_SIGNAL_WIRE = 56
    private const val T_SIGNAL_WIRE_ON = 57
    private const val T_SIGNAL_LEVER = 58
    private const val T_SIGNAL_LEVER_ON = 59
    private const val T_SIGNAL_PLATE = 60
    private const val T_SIGNAL_PLATE_ON = 61
    private const val T_SIGNAL_LAMP = 62
    private const val T_SIGNAL_LAMP_ON = 63
    // Rainforest tiles (v1.24.0); atlas rows 9-10, tiles 64..68,
    // original drawing in both art styles (tools/paint_v124_tiles.py).
    private const val T_VINE = 64
    private const val T_RAIN_TOP = 65
    private const val T_RAIN_SIDE = 66
    private const val T_BIG_LEAF = 67
    private const val T_RAIN_FLOWER = 68
    // Ecosystem tiles (v1.25.0); tiles 69..79, original drawing
    // in both art styles (tools/paint_v125_tiles.py).
    private const val T_CHERRY = 69
    private const val T_BAMBOO = 70
    private const val T_MAPLE = 71
    private const val T_CORAL_PINK = 72
    private const val T_CORAL_ORANGE = 73
    private const val T_STALACTITE = 74
    private const val T_BASALT = 75
    private const val T_MANGROVE_ROOT = 76
    private const val T_MUSHROOM_CAP = 77
    private const val T_MYCELIUM = 78
    private const val T_SNOW_LAYER = 79
    // Piston tiles (v1.26.0); atlas row 11, tiles 80..85,
    // original drawing in both art styles (tools/paint_v126_tiles.py).
    private const val T_PISTON_SIDE = 80
    private const val T_PISTON_FACE = 81
    private const val T_PISTON_STICKY_FACE = 82
    private const val T_PISTON_BACK = 83
    private const val T_PISTON_FRONT_OPEN = 84
    private const val T_PISTON_HEAD_SIDE = 85
    // Rail tiles (v1.27.0); atlas row 11-12, tiles 86..91,
    // original drawing in both art styles (tools/paint_v127_tiles.py).
    private const val T_RAIL = 86
    private const val T_RAIL_CURVE = 87
    private const val T_RAIL_SLOPE = 88
    private const val T_POWERED_RAIL = 89
    private const val T_POWERED_RAIL_ON = 90
    private const val T_MINECART = 91
    // Building tiles (v1.30.0); atlas row 12-13, tiles 92..102,
    // original drawing in both art styles (tools/paint_v130_tiles.py).
    private const val T_WOOL_RED = 92
    private const val T_WOOL_BLUE = 93
    private const val T_WOOL_YELLOW = 94
    private const val T_WOOL_GREEN = 95
    private const val T_ROOF = 96
    private const val T_WINDOW = 97
    private const val T_PILLAR_SIDE = 98
    private const val T_PILLAR_TOP = 99
    private const val T_BEAM_SIDE = 100
    private const val T_BEAM_END = 101
    private const val T_LANTERN = 102
    // Building tiles II (v1.36.0); atlas row 13-14, tiles
    // 103..108, original drawing in both art styles
    // (tools/paint_v136_tiles.py).
    private const val T_CARPET_RED = 103
    private const val T_CARPET_BLUE = 104
    private const val T_FENCE_GATE = 105
    private const val T_CHIMNEY_BRICK = 106
    private const val T_GLASS_CYAN = 107
    private const val T_GLASS_PINK = 108
    // Building tiles III (v1.38.0); last three atlas slots
    // 109..111, original drawing in both art styles
    // (tools/paint_v138_tiles.py).
    private const val T_BOOKSHELF = 109
    private const val T_FRAME = 110
    private const val T_FLOWER_POT = 111
    // Building tiles IV (v1.40.0); atlas grows to 8x15, tiles
    // 112..114, original drawing in both art styles
    // (tools/paint_v140_tiles.py).
    private const val T_TABLE = 112
    private const val T_CHAIR = 113
    private const val T_BENCH = 114
    // Building tiles V (v1.42.0); last atlas slots 115..118,
    // original drawing in both art styles
    // (tools/paint_v142_tiles.py).
    private const val T_CABINET = 115
    private const val T_MOSSY_WALL = 116
    private const val T_BRICK_WALL = 117
    private const val T_LOG_STAIRS = 118
    // Building tiles VI (v1.44.0); atlas grows to 8x16, tiles
    // 119..122, original drawing in both art styles
    // (tools/paint_v144_tiles.py).
    private const val T_CARPET_YELLOW = 119
    private const val T_CARPET_GREEN = 120
    private const val T_CARPET_PURPLE = 121
    private const val T_CARPET_WHITE = 122
    // Building tile VII (v1.46.0); atlas slot 123 (8x16, no
    // new row), original drawing in both art styles
    // (tools/paint_v146_tiles.py).
    private const val T_MOSSY_STONE_BRICK = 123
    // Building tile VIII (v1.47.0); atlas slot 124 (8x16, no
    // new row), original drawing in both art styles
    // (tools/paint_v147_tiles.py).
    private const val T_BLUE_PATTERN_BRICK = 124
    // Building tile IX (v1.49.0); atlas slot 125 (8x16, no
    // new row), original drawing in both art styles
    // (tools/paint_v149_tiles.py).
    private const val T_MAPLE_STAIRS = 125
    // Building tile X (v1.51.0); atlas slot 126 (8x16, no
    // new row), original drawing in both art styles
    // (tools/paint_v151_tiles.py).
    private const val T_DISPLAY_CABINET = 126
    // Building tile XI (v1.53.0); atlas slot 127 (8x16 last
    // slot, no new row), original drawing in both art styles
    // (tools/paint_v153_tiles.py).
    private const val T_BLUESTONE_STAIRS = 127
    // Building tile XII (v1.55.0); atlas slot 128, atlas grows
    // to 8x17, original drawing in both art styles
    // (tools/paint_v155_tiles.py).
    private const val T_CHERRY_STAIRS = 128
    // Building tile XIII (v1.57.0); atlas slot 129 (8x17, no
    // new row), original drawing in both art styles
    // (tools/paint_v157_tiles.py).
    private const val T_STONE_BRICK_STAIRS = 129
    // Building tile XIV (v1.59.0); atlas slot 130 (8x17, no
    // new row), original drawing in both art styles
    // (tools/paint_v159_tiles.py).
    private const val T_BAMBOO_STAIRS = 130
    // Building tile XV (v1.61.0); atlas slot 131 (8x17, no
    // new row), original drawing in both art styles
    // (tools/paint_v161_tiles.py).
    private const val T_MOSSY_STAIRS = 131
    // Building tile XVI (v1.63.0); atlas slot 132 (8x17, no
    // new row), original drawing in both art styles
    // (tools/paint_v163_tiles.py).
    private const val T_BLUE_PATTERN_STAIRS = 132
    // Building tile XVII (v1.65.0); atlas slot 133 (8x17, no
    // new row), original drawing in both art styles
    // (tools/paint_v165_tiles.py).
    private const val T_SANDSTONE_STAIRS = 133
    // Building tile XVIII (v1.67.0); atlas slot 134 (8x17, no
    // new row), original drawing in both art styles
    // (tools/paint_v167_tiles.py).
    private const val T_BASALT_STAIRS = 134
    // Building tile XIX (v1.69.0); atlas slot 135 (8x17, no
    // new row), original drawing in both art styles
    // (tools/paint_v169_tiles.py).
    private const val T_AWNING = 135
    // Building tile XX (v1.71.0); atlas slot 136, atlas
    // grows to 8x18, original drawing in both art styles
    // (tools/paint_v171_tiles.py).
    private const val T_BALUSTRADE = 136
    // Building tile XXI (v1.78.0); atlas slot 137 (8x18,
    // no new row), original drawing in both art styles
    // (tools/paint_v178_tiles.py).
    private const val T_ARCH_DECK = 137
    // Obsidian tile (v1.86.0); atlas slot 138 (8x18, no
    // new row), original drawing in both art styles
    // (tools/paint_v186_tiles.py).
    private const val T_OBSIDIAN = 138
    // Ecology plants (v5.6.0): last free atlas slots.
    private const val T_GLOW_BLOOM = 139
    private const val T_GLOW_MUSHROOM = 140
    private const val T_TREE_SAPLING = 141
    // Ore + leaf expansion (v6.3.0): atlas row 18
    // (8x19), original drawing in both art styles
    // (tools/paint_v630_tiles.py).
    private const val T_COPPER_ORE = 144
    private const val T_AZURE_ORE = 145
    private const val T_STARLIGHT_ORE = 146
    private const val T_JADE_ORE = 147
    private const val T_YAO_DIAMOND_ORE = 148
    private const val T_LEAVES_DARK = 149
    private const val T_LEAVES_LIGHT = 150
    // Trunk materials (v6.9.0): atlas row 19 (8x20).
    private const val T_PINE_LOG = 151
    private const val T_CHERRY_LOG = 152
    private const val T_MANGROVE_LOG = 153
    private const val T_PALM_LOG = 154
    private const val T_DEAD_LOG = 155
    // Template model blocks (v6.10.0): tiles 156..185.
    private const val T_MODEL_FIRST = 156
    // Surface attachment (v6.145.0): atlas 186..189.
    private const val T_MOSS_STONE = 186
    private const val T_SHELL_SAND = 187
    private const val T_MUSHROOM_DIRT = 188
    private const val T_TWIG_DIRT = 189
    // Signature plants (v6.148.0): atlas grows to
    // 8x25, tiles 190..193, original drawing.
    private const val T_CLOVER_PATCH = 190
    private const val T_DESERT_BLOOM = 191
    private const val T_SNOWDROP = 192
    private const val T_CANYON_AGAVE = 193

    /**
     * Tile table for every id x 6 dirs (v1.41.0, widened
     * v1.47.0): tileFor
     * was a long decision chain re-run per face by the Kotlin
     * mesher, per cell by far terrain and per drop. Built
     * once from the same decision below, value for value.
     */
    @PublishedApi
    internal val TILE_TABLE = IntArray((Blocks.MAX_ID + 1) * 6) {
        computeTileFor((it / 6), it % 6)
    }

    /** dir: 0=+x 1=-x 2=+y 3=-y 4=+z 5=-z */
    inline fun tileFor(block: Int, dir: Int): Int =
        if (dir >= 0 && dir <= 5) {
            TILE_TABLE[block * 6 + dir]
        } else {
            computeTileFor(block, dir)
        }

    @PublishedApi
    internal fun computeTileFor(block: Int, dir: Int): Int {
        if (Building.isAny(block)) {
            return when (Building.kindOf(block)) {
                Building.WOOL_RED -> T_WOOL_RED
                Building.WOOL_BLUE -> T_WOOL_BLUE
                Building.WOOL_YELLOW -> T_WOOL_YELLOW
                Building.WOOL_GREEN -> T_WOOL_GREEN
                Building.ROOF_TILE, Building.ROOF_STAIRS -> T_ROOF
                Building.WINDOW -> T_WINDOW
                Building.PILLAR ->
                    if (dir == 2 || dir == 3) T_PILLAR_TOP
                    else T_PILLAR_SIDE
                Building.BEAM -> {
                    // End grain on the faces the beam points at.
                    val end = if (Building.axisOf(block) == 1) {
                        dir == 0 || dir == 1
                    } else {
                        dir == 4 || dir == 5
                    }
                    if (end) T_BEAM_END else T_BEAM_SIDE
                }
                Building.LANTERN -> T_LANTERN
                Building.CARPET_RED -> T_CARPET_RED
                Building.CARPET_BLUE -> T_CARPET_BLUE
                Building.FENCE_GATE -> T_FENCE_GATE
                Building.CHIMNEY_BRICK -> T_CHIMNEY_BRICK
                Building.GLASS_CYAN -> T_GLASS_CYAN
                Building.GLASS_PINK -> T_GLASS_PINK
                Building.BOOKSHELF -> {
                    // Book spines on the facing side only; plank
                    // sides, top and back.
                    val front = when (Building.bookshelfFacing(block)) {
                        0 -> 4
                        1 -> 0
                        2 -> 5
                        else -> 1
                    }
                    if (dir == front) T_BOOKSHELF else T_PLANKS
                }
                Building.FRAME -> T_FRAME
                Building.FLOWER_POT -> T_FLOWER_POT
                Building.TABLE -> T_TABLE
                Building.CHAIR -> T_CHAIR
                Building.BENCH -> T_BENCH
                Building.CABINET -> {
                    // Double doors on the facing side only;
                    // plank sides, top and back.
                    val front = when (Building.cabinetFacing(block)) {
                        0 -> 4
                        1 -> 0
                        2 -> 5
                        else -> 1
                    }
                    if (dir == front) T_CABINET else T_PLANKS
                }
                Building.MOSSY_WALL -> T_MOSSY_WALL
                Building.BRICK_WALL -> T_BRICK_WALL
                Building.LOG_STAIRS -> T_LOG_STAIRS
                Building.CARPET_YELLOW -> T_CARPET_YELLOW
                Building.CARPET_GREEN -> T_CARPET_GREEN
                Building.CARPET_PURPLE -> T_CARPET_PURPLE
                Building.CARPET_WHITE -> T_CARPET_WHITE
                Building.MOSSY_STONE_BRICK -> T_MOSSY_STONE_BRICK
                Building.BLUE_PATTERN_BRICK -> T_BLUE_PATTERN_BRICK
                Building.MAPLE_STAIRS -> T_MAPLE_STAIRS
                Building.BLUESTONE_STAIRS -> T_BLUESTONE_STAIRS
                Building.CHERRY_STAIRS -> T_CHERRY_STAIRS
                Building.STONE_BRICK_STAIRS -> T_STONE_BRICK_STAIRS
                Building.BAMBOO_STAIRS -> T_BAMBOO_STAIRS
                Building.MOSSY_STAIRS -> T_MOSSY_STAIRS
                Building.BLUE_PATTERN_STAIRS ->
                    T_BLUE_PATTERN_STAIRS
                Building.SANDSTONE_STAIRS ->
                    T_SANDSTONE_STAIRS
                Building.BASALT_STAIRS ->
                    T_BASALT_STAIRS
                Building.AWNING -> T_AWNING
                Building.BALUSTRADE -> T_BALUSTRADE
                Building.ARCH_DECK -> T_ARCH_DECK
                Building.DISPLAY_CABINET -> {
                    // Glass doors on the facing side only;
                    // plank sides, top and back.
                    val front = when (
                        Building.displayCabinetFacing(block)
                    ) {
                        0 -> 4
                        1 -> 0
                        2 -> 5
                        else -> 1
                    }
                    if (dir == front) T_DISPLAY_CABINET else T_PLANKS
                }
                else -> T_CHIMNEY_BRICK
            }
        }
        if (Rail.isRail(block)) {
            return when {
                Rail.isPoweredOn(block) -> T_POWERED_RAIL_ON
                Rail.isPoweredRail(block) -> T_POWERED_RAIL
                Rail.isCurve(Rail.shapeOf(block)) -> T_RAIL_CURVE
                Rail.isSlope(Rail.shapeOf(block)) -> T_RAIL_SLOPE
                else -> T_RAIL
            }
        }
        if (Piston.isAny(block)) {
            // Pushing face toward the facing, back opposite, the
            // extended base shows the rod socket, the head shows
            // rod + plate from the side (v1.26.0).
            val facing = Piston.facingOf(block)
            return when {
                dir == Piston.FACE_DIR[facing] -> when {
                    Piston.isHead(block) && Piston.isSticky(block) ->
                        T_PISTON_STICKY_FACE
                    Piston.isHead(block) -> T_PISTON_FACE
                    Piston.isExtended(block) -> T_PISTON_FRONT_OPEN
                    Piston.isSticky(block) -> T_PISTON_STICKY_FACE
                    else -> T_PISTON_FACE
                }
                dir == Piston.BACK_DIR[facing] ->
                    if (Piston.isHead(block)) {
                        T_PISTON_HEAD_SIDE
                    } else {
                        T_PISTON_BACK
                    }
                Piston.isHead(block) -> T_PISTON_HEAD_SIDE
                else -> T_PISTON_SIDE
            }
        }
        return tileForPlain(block, dir)
    }

    private fun tileForPlain(block: Int, dir: Int): Int = when (block) {
        Blocks.GRASS -> if (dir == 2) T_GRASS_TOP else if (dir == 3) T_DIRT else T_GRASS_SIDE
        Blocks.DIRT -> T_DIRT
        Blocks.STONE -> T_STONE
        Blocks.SAND -> T_SAND
        Blocks.LOG -> if (dir == 2 || dir == 3) T_LOG_TOP else T_LOG_SIDE
        Blocks.LEAVES -> T_LEAVES
        Blocks.LEAVES_DARK -> T_LEAVES_DARK
        Blocks.LEAVES_LIGHT -> T_LEAVES_LIGHT
        Blocks.FLOWER -> T_BERRY_BUSH
        Blocks.GRASS_TUFT -> T_SPROUT
        Blocks.PLANKS -> T_PLANKS
        Blocks.GLASS -> T_GLASS
        Blocks.BRICK -> T_BRICK
        Blocks.WATER -> T_WATER
        Blocks.FLOW_WATER_1, (Blocks.FLOW_WATER_1 + 1),
        (Blocks.FLOW_WATER_1 + 2),
        (Blocks.FLOW_WATER_1 + 3),
        (Blocks.FLOW_WATER_1 + 4),
        (Blocks.FLOW_WATER_1 + 5),
        Blocks.FLOW_WATER_7 -> T_WATER
        Blocks.COAL -> T_COAL
        Blocks.CRYSTAL -> T_CRYSTAL
        Blocks.BEDROCK -> T_BEDROCK
        Blocks.GRAVEL -> T_GRAVEL
        Blocks.SNOW -> T_SNOW
        Blocks.STONE_BRICK -> T_STONE_BRICK
        Blocks.GOLD -> T_GOLD
        Blocks.WORKBENCH -> T_WORKBENCH
        Blocks.CACTUS -> T_CACTUS
        Blocks.SANDSTONE -> T_SANDSTONE
        Blocks.ICE -> T_ICE
        Blocks.BED -> if (dir == 2) T_BED_TOP else if (dir == 3) T_PLANKS else T_BED_SIDE
        Blocks.BED_HEAD, (Blocks.BED_HEAD + 1),
        (Blocks.BED_HEAD + 2), (Blocks.BED_HEAD + 3) ->
            if (dir == 2) T_BED_HEAD else if (dir == 3) T_PLANKS else T_BED_SIDE
        Blocks.BED_FOOT, (Blocks.BED_FOOT + 1),
        (Blocks.BED_FOOT + 2), (Blocks.BED_FOOT + 3) ->
            if (dir == 2) T_BED_FOOT else if (dir == 3) T_PLANKS else T_BED_SIDE
        Blocks.JUNGLE_GRASS -> if (dir == 2) T_JUNGLE_TOP else if (dir == 3) T_DIRT else T_JUNGLE_SIDE
        Blocks.BERRY_BUSH -> T_BERRY_BUSH
        Blocks.WOOL -> T_WOOL
        Blocks.STAIRS, Blocks.STAIRS_E, Blocks.STAIRS_N, Blocks.STAIRS_W,
        Blocks.SLAB, Blocks.FENCE -> T_PLANKS
        Blocks.STONE_STAIRS, Blocks.STONE_STAIRS_E, Blocks.STONE_STAIRS_N,
        Blocks.STONE_STAIRS_W, Blocks.STONE_SLAB, Blocks.STONE_WALL ->
            T_STONE_BRICK
        Blocks.DOOR_CLOSED, Blocks.DOOR_OPEN, Blocks.DOOR_CLOSED_E,
        Blocks.DOOR_CLOSED_N, Blocks.DOOR_CLOSED_W, Blocks.DOOR_OPEN_E,
        Blocks.DOOR_OPEN_N, Blocks.DOOR_OPEN_W, Blocks.DOOR_TOP_CLOSED,
        Blocks.DOOR_TOP_CLOSED_E, Blocks.DOOR_TOP_CLOSED_N,
        Blocks.DOOR_TOP_CLOSED_W, Blocks.DOOR_TOP_OPEN,
        Blocks.DOOR_TOP_OPEN_E, Blocks.DOOR_TOP_OPEN_N,
        Blocks.DOOR_TOP_OPEN_W -> T_DOOR
        Blocks.TORCH -> T_TORCH
        Blocks.CHEST, Blocks.CHEST_EMPTY -> T_CHEST
        Blocks.OBSIDIAN -> T_OBSIDIAN
        Blocks.CAMPFIRE -> T_CAMPFIRE
        Blocks.FARMLAND_DRY -> if (dir == 2) T_FARMLAND_DRY else T_DIRT
        Blocks.FARMLAND_WET -> if (dir == 2) T_FARMLAND_WET else T_DIRT
        Blocks.BERRY_CROP_1 -> T_SPROUT
        Blocks.BERRY_CROP_2, Blocks.BERRY_CROP_3 -> T_BERRY_CROP
        Blocks.WHEAT_CROP_1 -> T_SPROUT
        Blocks.WHEAT_CROP_2 -> T_WHEAT_YOUNG
        Blocks.WHEAT_CROP_3 -> T_WHEAT_MATURE
        Blocks.IRON_ORE -> T_IRON_ORE
        Blocks.COPPER_ORE -> T_COPPER_ORE
        Blocks.AZURE_ORE -> T_AZURE_ORE
        Blocks.STARLIGHT_ORE -> T_STARLIGHT_ORE
        Blocks.JADE_ORE -> T_JADE_ORE
        Blocks.YAO_DIAMOND_ORE -> T_YAO_DIAMOND_ORE
        Blocks.PINE_LOG -> if (dir == 2 || dir == 3) T_LOG_TOP else T_PINE_LOG
        Blocks.CHERRY_LOG -> if (dir == 2 || dir == 3) T_LOG_TOP else T_CHERRY_LOG
        Blocks.MANGROVE_LOG -> if (dir == 2 || dir == 3) T_LOG_TOP else T_MANGROVE_LOG
        Blocks.PALM_LOG -> if (dir == 2 || dir == 3) T_LOG_TOP else T_PALM_LOG
        Blocks.DEAD_LOG -> if (dir == 2 || dir == 3) T_LOG_TOP else T_DEAD_LOG
        in Blocks.MODEL_FIRST..Blocks.MODEL_LAST ->
            T_MODEL_FIRST + (block - Blocks.MODEL_FIRST)
        Blocks.MUSHROOM_RED -> T_MUSHROOM_RED
        Blocks.MUSHROOM_BROWN -> T_MUSHROOM_BROWN
        Blocks.FLOWER_YELLOW -> T_FLOWER_YELLOW
        Blocks.FLOWER_BLUE -> T_FLOWER_BLUE
        Blocks.DEAD_BUSH -> T_DEAD_BUSH
        Blocks.REED -> T_REED
        Blocks.WATERFALL -> T_WATERFALL
        Blocks.ENCHANT_TABLE -> T_ENCHANT_TABLE
        Blocks.STAR_GATE, Blocks.STAR_GATE_TOP -> T_STAR_GATE
        Blocks.STAR_SAND -> T_STAR_SAND
        Blocks.EMBER_ROCK -> T_EMBER_ROCK
        Blocks.EMBER_ORE -> T_EMBER_ORE
        Blocks.LAVA, Blocks.FLOW_LAVA_1,
        (Blocks.FLOW_LAVA_1 + 1), Blocks.FLOW_LAVA_3 -> T_LAVA
        Blocks.COBBLESTONE -> T_GRAVEL
        Blocks.MOSS_STONE -> T_MOSS_STONE
        Blocks.SHELL_SAND -> T_SHELL_SAND
        Blocks.MUSHROOM_DIRT -> T_MUSHROOM_DIRT
        Blocks.TWIG_DIRT -> T_TWIG_DIRT
        Blocks.CLOVER_PATCH -> T_CLOVER_PATCH
        Blocks.DESERT_BLOOM -> T_DESERT_BLOOM
        Blocks.SNOWDROP -> T_SNOWDROP
        Blocks.CANYON_AGAVE -> T_CANYON_AGAVE
        Blocks.GLOW_BLOOM -> T_GLOW_BLOOM
        Blocks.GLOW_MUSHROOM -> T_GLOW_MUSHROOM
        Blocks.TREE_SAPLING -> T_TREE_SAPLING
        Blocks.STUMP -> if (dir == 2 || dir == 3) {
            T_LOG_TOP
        } else {
            T_LOG_SIDE
        }
        Blocks.EMBER_BLOCK -> T_EMBER_BLOCK
        Blocks.SIGNAL_WIRE -> T_SIGNAL_WIRE
        Blocks.SIGNAL_WIRE_ON -> T_SIGNAL_WIRE_ON
        Blocks.SIGNAL_LEVER -> T_SIGNAL_LEVER
        Blocks.SIGNAL_LEVER_ON -> T_SIGNAL_LEVER_ON
        Blocks.SIGNAL_PLATE -> T_SIGNAL_PLATE
        Blocks.SIGNAL_PLATE_ON -> T_SIGNAL_PLATE_ON
        Blocks.SIGNAL_LAMP -> T_SIGNAL_LAMP
        Blocks.SIGNAL_LAMP_ON -> T_SIGNAL_LAMP_ON
        Blocks.VINE -> T_VINE
        Blocks.RAIN_GRASS -> if (dir == 2) T_RAIN_TOP
            else if (dir == 3) T_DIRT else T_RAIN_SIDE
        Blocks.BIG_LEAF -> T_BIG_LEAF
        Blocks.RAIN_FLOWER -> T_RAIN_FLOWER
        Blocks.CHERRY_LEAVES -> T_CHERRY
        Blocks.BAMBOO -> T_BAMBOO
        Blocks.MAPLE_LEAVES -> T_MAPLE
        Blocks.CORAL_PINK -> T_CORAL_PINK
        Blocks.CORAL_ORANGE -> T_CORAL_ORANGE
        Blocks.STALACTITE -> T_STALACTITE
        Blocks.BASALT -> T_BASALT
        Blocks.MANGROVE_ROOT -> T_MANGROVE_ROOT
        Blocks.MUSHROOM_CAP -> T_MUSHROOM_CAP
        Blocks.MYCELIUM -> if (dir == 2) T_MYCELIUM else T_DIRT
        Blocks.SNOW_LAYER -> T_SNOW_LAYER
        else -> T_STONE
    }

    /** UV rect (u0,v0,u1,v1) for a tile, inset half a texel to stop bleeding. */
    fun uv(tile: Int): FloatArray {
        val out = FloatArray(4)
        uvInto(tile, out)
        return out
    }

    /** [uv] into a caller scratch (v1.31.0): far terrain and
     *  drops asked per cell/per drop and threw the array away. */
    inline fun uvInto(tile: Int, out: FloatArray) {
        val col = tile % COLS
        val row = tile / COLS
        val inset = 0.5f / (COLS * TILE)
        out[0] = col.toFloat() / COLS + inset
        out[1] = row.toFloat() / ROWS + inset * 2
        out[2] = (col + 1).toFloat() / COLS - inset
        out[3] = (row + 1).toFloat() / ROWS - inset * 2
    }

    private fun argb(r: Int, g: Int, b: Int, a: Int = 255): Int =
        (a shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** Procedural fallback tiles are painted in a 32px design space. */
    private const val PTILE = 32

    private class TileCanvas(val px: IntArray, val tile: Int) {
        val ox = (tile % COLS) * PTILE
        val oy = (tile / COLS) * PTILE
        fun set(x: Int, y: Int, c: Int) {
            if (x >= 0 && x < PTILE && y >= 0 && y < PTILE) {
                px[(oy + y) * COLS * PTILE + ox + x] = c
            }
        }
        fun fill(c: Int) {
            for (y in 0 until PTILE) for (x in 0 until PTILE) set(x, y, c)
        }
        /** Base colour with per-pixel brightness noise. */
        fun noisy(r: Int, g: Int, b: Int, spread: Int, rnd: Random) {
            for (y in 0 until PTILE) for (x in 0 until PTILE) {
                val d = rnd.nextInt(-spread, spread + 1)
                set(x, y, argb(r + d, g + d, b + d))
            }
        }
        fun speckle(rnd: Random, count: Int, c: Int, size: Int = 2) {
            repeat(count) {
                val x = rnd.nextInt(PTILE)
                val y = rnd.nextInt(PTILE)
                for (dy in 0 until size) for (dx in 0 until size) set(x + dx, y + dy, c)
            }
        }
    }

    private var atlasCache: Bitmap? = null
    private val tileCache = HashMap<Int, Bitmap>()
    private var appContext: Context? = null

    /** Art style: 0 = pixel (default), 1 = realistic (v1.13.0). */
    @Volatile var style: Int = 0
        private set
    /** Bumped on style change; the renderer re-uploads the atlas. */
    @Volatile var styleVersion: Int = 0
        private set

    fun setStyle(newStyle: Int) {
        val clamped = newStyle.coerceIn(0, 1)
        if (clamped == style && atlasCache != null) return
        style = clamped
        // Recycle the old bitmaps instead of only dropping the
        // references (v1.14.0 audit: repeated style switches leaked
        // native bitmap memory). The GL texture holds its own copy
        // and icons are rebuilt by the caller after a switch.
        atlasCache?.recycle()
        atlasCache = null
        synchronized(tileCache) {
            for ((_, bmp) in tileCache) bmp.recycle()
            tileCache.clear()
        }
        styleVersion++
    }

    /** Remember the app context so the shipped atlas can be decoded. */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** Cached atlas bitmap (also used for isometric block icons). */
    fun atlas(): Bitmap = atlasCache ?: loadAtlas().also { atlasCache = it }

    private fun loadAtlas(): Bitmap {
        val ctx = appContext
        if (ctx != null) {
            try {
                val asset = if (style == 1) {
                    "textures/atlas.png"
                } else {
                    "textures/atlas_pixel.png"
                }
                ctx.assets.open(asset).use { input ->
                    val bmp = BitmapFactory.decodeStream(input)
                    if (bmp != null && bmp.width == COLS * TILE &&
                        bmp.height == ROWS * TILE
                    ) {
                        return bmp
                    }
                }
            } catch (e: Exception) {
                // Fall through to the procedural atlas.
            }
        }
        val procedural = buildAtlas()
        return Bitmap.createScaledBitmap(
            procedural, COLS * TILE, ROWS * TILE, false
        )
    }

    /** Single tile as a bitmap, for icon drawing. */
    fun tileBitmap(tile: Int): Bitmap = tileCache.getOrPut(tile) {
        val col = tile % COLS
        val row = tile / COLS
        Bitmap.createBitmap(atlas(), col * TILE, row * TILE, TILE, TILE)
    }

    /**
     * Draw an isometric block icon (top + left + right faces with the real
     * procedural textures, shaded faces, dark outline) inside [rect].
     * Non-block items get a simple bevelled tile with a glyph stripe.
     */
    fun drawBlockIcon(canvas: Canvas, rect: RectF, rawItem: Int, paint: Paint) {
        // Enchanted variants draw their plain tool icon (v1.19.0);
        // the gold mark is drawn by the hotbar/bag around it.
        val item = Enchants.baseItem(rawItem)
        val w = rect.width()
        val h = rect.height()
        val cx = rect.centerX()
        val topY = rect.top + h * 0.04f
        val midY = rect.top + h * 0.30f
        val botY = rect.bottom - h * 0.04f
        val leftX = rect.left + w * 0.06f
        val rightX = rect.right - w * 0.06f
        // Vertices: top diamond, then the two side faces.
        val top = floatArrayOf(cx, topY, rightX, midY, cx, rect.top + h * 0.56f, leftX, midY)
        val left = floatArrayOf(leftX, midY, cx, rect.top + h * 0.56f, cx, botY, leftX, rect.top + h * 0.74f)
        val right = floatArrayOf(cx, rect.top + h * 0.56f, rightX, midY, rightX, rect.top + h * 0.74f, cx, botY)
        if (item == Items.BERRY || item == Items.BERRY_BREAD) {
            paint.style = Paint.Style.FILL
            if (item == Items.BERRY) {
                paint.color = 0xFF3E7A2E.toInt()
                canvas.drawCircle(cx, rect.top + h * 0.30f, w * 0.16f, paint)
                paint.color = 0xFFC83A4A.toInt()
                canvas.drawCircle(cx - w * 0.14f, rect.centerY() + h * 0.08f, w * 0.24f, paint)
                canvas.drawCircle(cx + w * 0.16f, rect.centerY() + h * 0.14f, w * 0.20f, paint)
                paint.color = 0xFFFFB3C0.toInt()
                canvas.drawCircle(cx - w * 0.22f, rect.centerY(), w * 0.07f, paint)
            } else {
                paint.color = 0xFFD89A4A.toInt()
                canvas.drawRoundRect(
                    RectF(rect.left + w * 0.12f, rect.top + h * 0.28f,
                        rect.right - w * 0.12f, rect.bottom - h * 0.24f),
                    w * 0.30f, w * 0.30f, paint
                )
                paint.color = 0xFFB57A34.toInt()
                canvas.drawRect(
                    rect.left + w * 0.12f, rect.centerY() + h * 0.10f,
                    rect.right - w * 0.12f, rect.bottom - h * 0.24f, paint
                )
                paint.color = 0xFFC83A4A.toInt()
                canvas.drawCircle(cx - w * 0.16f, rect.top + h * 0.42f, w * 0.07f, paint)
                canvas.drawCircle(cx + w * 0.14f, rect.top + h * 0.48f, w * 0.07f, paint)
            }
            return
        }
        if (item == Items.EMBER_CRYSTAL) {
            // Glowing orange diamond shard (v1.20.0).
            paint.style = Paint.Style.FILL
            val path = Path()
            path.moveTo(cx, rect.top + h * 0.08f)
            path.lineTo(cx + w * 0.24f, rect.centerY())
            path.lineTo(cx, rect.bottom - h * 0.08f)
            path.lineTo(cx - w * 0.24f, rect.centerY())
            path.close()
            paint.color = 0xFFFF7A2E.toInt()
            canvas.drawPath(path, paint)
            paint.color = 0xFFFFE2B0.toInt()
            canvas.drawCircle(cx - w * 0.05f, rect.top + h * 0.34f, w * 0.07f, paint)
            return
        }
        if (item == Items.BERRY_SEEDS || item == Items.WHEAT_SEEDS ||
            item == Items.WHEAT || item == Items.BREAD
        ) {
            paint.style = Paint.Style.FILL
            when (item) {
                Items.BREAD -> {
                    paint.color = 0xFFC98A4A.toInt()
                    canvas.drawRoundRect(
                        RectF(rect.left + w * 0.10f, rect.top + h * 0.30f,
                            rect.right - w * 0.10f, rect.bottom - h * 0.24f),
                        w * 0.28f, w * 0.28f, paint
                    )
                    paint.color = 0xFF9A642E.toInt()
                    canvas.drawRect(
                        rect.left + w * 0.10f, rect.centerY() + h * 0.12f,
                        rect.right - w * 0.10f, rect.bottom - h * 0.24f, paint
                    )
                    paint.color = 0xFFFFE0B0.toInt()
                    paint.strokeWidth = w * 0.06f
                    paint.style = Paint.Style.STROKE
                    for (i in 0..2) {
                        val x = rect.left + w * (0.32f + i * 0.18f)
                        canvas.drawLine(x, rect.top + h * 0.40f,
                            x + w * 0.08f, rect.top + h * 0.52f, paint)
                    }
                }
                Items.WHEAT -> {
                    paint.color = 0xFFB8862E.toInt()
                    paint.strokeWidth = w * 0.07f
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(cx, rect.bottom - h * 0.14f,
                        cx, rect.top + h * 0.22f, paint)
                    paint.style = Paint.Style.FILL
                    paint.color = 0xFFE3B84A.toInt()
                    for (i in 0..4) {
                        val y = rect.top + h * (0.18f + i * 0.11f)
                        canvas.drawCircle(cx - w * 0.13f, y, w * 0.10f, paint)
                        canvas.drawCircle(cx + w * 0.13f, y + h * 0.04f,
                            w * 0.10f, paint)
                    }
                    canvas.drawCircle(cx, rect.top + h * 0.14f, w * 0.11f, paint)
                }
                else -> {
                    // Seed pouch with a sprout.
                    paint.color = if (item == Items.BERRY_SEEDS) {
                        0xFF8A4A6A.toInt()
                    } else {
                        0xFFB8A84A.toInt()
                    }
                    canvas.drawRoundRect(
                        RectF(rect.left + w * 0.20f, rect.top + h * 0.34f,
                            rect.right - w * 0.20f, rect.bottom - h * 0.14f),
                        w * 0.18f, w * 0.18f, paint
                    )
                    paint.color = 0xFF4E9A3E.toInt()
                    paint.strokeWidth = w * 0.07f
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(cx, rect.top + h * 0.36f,
                        cx, rect.top + h * 0.18f, paint)
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(cx - w * 0.14f, rect.top + h * 0.20f,
                        w * 0.12f, paint)
                    canvas.drawCircle(cx + w * 0.14f, rect.top + h * 0.16f,
                        w * 0.12f, paint)
                    paint.color = 0xFFFFFFFF.toInt()
                    canvas.drawCircle(cx - w * 0.10f, rect.centerY() + h * 0.08f,
                        w * 0.05f, paint)
                    canvas.drawCircle(cx + w * 0.08f, rect.centerY() + h * 0.16f,
                        w * 0.05f, paint)
                }
            }
            paint.style = Paint.Style.FILL
            return
        }
        if (item == Items.RAW_FISH || item == Items.COOKED_FISH ||
            item == Items.FISHING_ROD || item == Items.IRON_INGOT
        ) {
            paint.style = Paint.Style.FILL
            when (item) {
                Items.FISHING_ROD -> {
                    paint.color = 0xFF8A6A3A.toInt()
                    paint.strokeWidth = w * 0.09f
                    paint.style = Paint.Style.STROKE
                    canvas.drawLine(
                        rect.left + w * 0.16f, rect.bottom - h * 0.14f,
                        rect.right - w * 0.14f, rect.top + h * 0.12f, paint
                    )
                    paint.color = 0xFFE8E8EC.toInt()
                    paint.strokeWidth = w * 0.035f
                    canvas.drawLine(
                        rect.right - w * 0.14f, rect.top + h * 0.12f,
                        rect.right - w * 0.14f, rect.top + h * 0.58f, paint
                    )
                    paint.style = Paint.Style.FILL
                    paint.color = 0xFFC83A4A.toInt()
                    canvas.drawCircle(
                        rect.right - w * 0.14f, rect.top + h * 0.64f,
                        w * 0.09f, paint
                    )
                    paint.color = 0xFFFFFFFF.toInt()
                    canvas.drawCircle(
                        rect.right - w * 0.14f, rect.top + h * 0.60f,
                        w * 0.09f, paint
                    )
                }
                Items.IRON_INGOT -> {
                    paint.color = 0xFFD8D8DE.toInt()
                    canvas.drawRoundRect(
                        RectF(
                            rect.left + w * 0.14f, rect.top + h * 0.34f,
                            rect.right - w * 0.14f, rect.bottom - h * 0.30f
                        ), w * 0.10f, w * 0.10f, paint
                    )
                    paint.color = 0xFF9A9EA8.toInt()
                    canvas.drawRect(
                        rect.left + w * 0.14f, rect.centerY() + h * 0.08f,
                        rect.right - w * 0.14f, rect.bottom - h * 0.30f, paint
                    )
                    paint.color = 0xFFFFFFFF.toInt()
                    canvas.drawRect(
                        rect.left + w * 0.22f, rect.top + h * 0.40f,
                        rect.right - w * 0.30f, rect.top + h * 0.48f, paint
                    )
                }
                else -> {
                    val body = if (item == Items.RAW_FISH) {
                        0xFF7AB8D8.toInt()
                    } else {
                        0xFFD89A5A.toInt()
                    }
                    paint.color = body
                    canvas.drawOval(
                        RectF(
                            rect.left + w * 0.08f, rect.top + h * 0.30f,
                            rect.right - w * 0.24f, rect.bottom - h * 0.30f
                        ), paint
                    )
                    val tail = Path()
                    tail.moveTo(rect.right - w * 0.26f, rect.centerY())
                    tail.lineTo(rect.right - w * 0.06f, rect.top + h * 0.24f)
                    tail.lineTo(rect.right - w * 0.06f, rect.bottom - h * 0.24f)
                    tail.close()
                    canvas.drawPath(tail, paint)
                    paint.color = 0xFF18242E.toInt()
                    canvas.drawCircle(
                        rect.left + w * 0.26f, rect.top + h * 0.44f,
                        w * 0.055f, paint
                    )
                }
            }
            paint.style = Paint.Style.FILL
            return
        }
        if (item == Items.RAIL || item == Items.POWERED_RAIL) {
            // Rail: isometric cube with the track tile on top.
            val block = Rail.id(item == Items.POWERED_RAIL, false, 0)
            drawFace(canvas, tileBitmap(tileFor(block, 2)), top, 1f, paint)
            drawFace(canvas, tileBitmap(tileFor(block, 4)), left, 0.72f, paint)
            drawFace(canvas, tileBitmap(tileFor(block, 0)), right, 0.88f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = maxOf(1.5f, w * 0.035f)
            paint.color = 0xAA101820.toInt()
            val path = Path()
            path.moveTo(cx, topY)
            path.lineTo(rightX, midY)
            path.lineTo(rightX, rect.top + h * 0.74f)
            path.lineTo(cx, botY)
            path.lineTo(leftX, rect.top + h * 0.74f)
            path.lineTo(leftX, midY)
            path.close()
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
            return
        }
        if (item == Items.MINECART) {
            // Minecart: steel tub on two wheels over a rail line.
            paint.style = Paint.Style.FILL
            paint.color = 0xFF6E7684.toInt()
            val tub = Path()
            tub.moveTo(rect.left + w * 0.10f, rect.top + h * 0.30f)
            tub.lineTo(rect.right - w * 0.10f, rect.top + h * 0.30f)
            tub.lineTo(rect.right - w * 0.20f, rect.top + h * 0.62f)
            tub.lineTo(rect.left + w * 0.20f, rect.top + h * 0.62f)
            tub.close()
            canvas.drawPath(tub, paint)
            paint.color = 0xFF9AA2B0.toInt()
            canvas.drawRect(
                rect.left + w * 0.10f, rect.top + h * 0.30f,
                rect.right - w * 0.10f, rect.top + h * 0.40f, paint
            )
            paint.color = 0xFF3E4450.toInt()
            canvas.drawCircle(
                rect.left + w * 0.30f, rect.top + h * 0.74f, w * 0.11f, paint
            )
            canvas.drawCircle(
                rect.right - w * 0.30f, rect.top + h * 0.74f, w * 0.11f, paint
            )
            paint.color = 0xFFC8CCD4.toInt()
            canvas.drawCircle(
                rect.left + w * 0.30f, rect.top + h * 0.74f, w * 0.045f, paint
            )
            canvas.drawCircle(
                rect.right - w * 0.30f, rect.top + h * 0.74f, w * 0.045f, paint
            )
            paint.color = 0xFF8A5A33.toInt()
            canvas.drawRect(
                rect.left + w * 0.04f, rect.top + h * 0.86f,
                rect.right - w * 0.04f, rect.top + h * 0.92f, paint
            )
            return
        }
        if (item == Items.PISTON || item == Items.STICKY_PISTON) {
            // Piston: isometric cube with the push face on top.
            val block = Piston.id(
                item == Items.STICKY_PISTON, false, false, 4
            )
            drawFace(canvas, tileBitmap(tileFor(block, 2)), top, 1f, paint)
            drawFace(canvas, tileBitmap(tileFor(block, 4)), left, 0.72f, paint)
            drawFace(canvas, tileBitmap(tileFor(block, 0)), right, 0.88f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = maxOf(1.5f, w * 0.035f)
            paint.color = 0xAA101820.toInt()
            val path = Path()
            path.moveTo(cx, topY)
            path.lineTo(rightX, midY)
            path.lineTo(rightX, rect.top + h * 0.74f)
            path.lineTo(cx, botY)
            path.lineTo(leftX, rect.top + h * 0.74f)
            path.lineTo(leftX, midY)
            path.close()
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
            return
        }
        if (Building.isBuildingItem(item)) {
            // Building block: isometric cube of its placed variant.
            val block = Building.iconBlock(item)
            drawFace(canvas, tileBitmap(tileFor(block, 2)), top, 1f, paint)
            drawFace(canvas, tileBitmap(tileFor(block, 4)), left, 0.72f, paint)
            drawFace(canvas, tileBitmap(tileFor(block, 0)), right, 0.88f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = maxOf(1.5f, w * 0.035f)
            paint.color = 0xAA101820.toInt()
            val path = Path()
            path.moveTo(cx, topY)
            path.lineTo(rightX, midY)
            path.lineTo(rightX, rect.top + h * 0.74f)
            path.lineTo(cx, botY)
            path.lineTo(leftX, rect.top + h * 0.74f)
            path.lineTo(leftX, midY)
            path.close()
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
            return
        }
        if (item > 100) {
            // Tool/stick: bevelled square in the item colour with a handle stripe.
            paint.style = Paint.Style.FILL
            paint.color = Items.color(item)
            canvas.drawRoundRect(rect, w * 0.16f, w * 0.16f, paint)
            paint.color = 0x55000000
            canvas.drawRect(rect.left, rect.centerY(), rect.right, rect.bottom, paint)
            paint.color = 0xFF6B4A26.toInt()
            paint.strokeWidth = w * 0.13f
            paint.style = Paint.Style.STROKE
            canvas.drawLine(
                rect.left + w * 0.28f, rect.bottom - h * 0.22f,
                rect.right - w * 0.28f, rect.top + h * 0.22f, paint
            )
            if (Items.isHoe(item)) {
                paint.color = if (item == Items.WOOD_HOE) {
                    0xFF8A5A33.toInt()
                } else {
                    0xFFE8E8EC.toInt()
                }
                paint.strokeWidth = w * 0.16f
                canvas.drawLine(
                    rect.right - w * 0.30f, rect.top + h * 0.20f,
                    rect.right - w * 0.14f, rect.top + h * 0.42f, paint
                )
            }
            paint.style = Paint.Style.FILL
            return
        }
        val block = item
        drawFace(canvas, tileBitmap(tileFor(block, 2)), top, 1f, paint)
        drawFace(canvas, tileBitmap(tileFor(block, 4)), left, 0.72f, paint)
        drawFace(canvas, tileBitmap(tileFor(block, 0)), right, 0.88f, paint)
        // Outline.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = maxOf(1.5f, w * 0.035f)
        paint.color = 0xAA101820.toInt()
        val path = Path()
        path.moveTo(cx, topY)
        path.lineTo(rightX, midY)
        path.lineTo(rightX, rect.top + h * 0.74f)
        path.lineTo(cx, botY)
        path.lineTo(leftX, rect.top + h * 0.74f)
        path.lineTo(leftX, midY)
        path.close()
        canvas.drawPath(path, paint)
        path.reset()
        path.moveTo(leftX, midY)
        path.lineTo(cx, rect.top + h * 0.56f)
        path.lineTo(rightX, midY)
        path.moveTo(cx, rect.top + h * 0.56f)
        path.lineTo(cx, botY)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawFace(
        canvas: Canvas, bitmap: Bitmap, quad: FloatArray, shade: Float, paint: Paint
    ) {
        val src = floatArrayOf(
            0f, 0f, TILE.toFloat(), 0f,
            TILE.toFloat(), TILE.toFloat(), 0f, TILE.toFloat()
        )
        val matrix = Matrix()
        if (!matrix.setPolyToPoly(src, 0, quad, 0, 4)) return
        paint.style = Paint.Style.FILL
        paint.isFilterBitmap = false
        val v = (shade * 255).toInt().coerceIn(0, 255)
        paint.colorFilter = android.graphics.PorterDuffColorFilter(
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v,
            android.graphics.PorterDuff.Mode.MULTIPLY
        )
        canvas.drawBitmap(bitmap, matrix, paint)
        paint.colorFilter = null
    }

    fun buildAtlas(): Bitmap {
        val w = COLS * PTILE
        val h = ROWS * PTILE
        val px = IntArray(w * h)

        fun tile(id: Int, draw: (TileCanvas, Random) -> Unit) {
            draw(TileCanvas(px, id), Random(1234L + id * 7919L))
        }

        tile(T_GRASS_TOP) { c, r ->
            c.noisy(86, 160, 58, 16, r)
            c.speckle(r, 90, argb(64, 128, 42))
            c.speckle(r, 60, argb(116, 190, 76))
        }
        tile(T_DIRT) { c, r ->
            c.noisy(134, 92, 56, 14, r)
            c.speckle(r, 70, argb(104, 68, 40))
            c.speckle(r, 40, argb(164, 120, 78))
        }
        tile(T_GRASS_SIDE) { c, r ->
            c.noisy(134, 92, 56, 14, r)
            c.speckle(r, 50, argb(104, 68, 40))
            for (x in 0 until PTILE) {
                val depth = 7 + r.nextInt(5)
                for (y in 0 until depth) {
                    val d = r.nextInt(-14, 15)
                    c.set(x, y, argb(86 + d, 160 + d, 58 + d))
                }
            }
        }
        tile(T_STONE) { c, r ->
            c.noisy(122, 122, 128, 9, r)
            c.speckle(r, 46, argb(100, 100, 108), 3)
            c.speckle(r, 30, argb(142, 142, 150), 3)
        }
        tile(T_SAND) { c, r ->
            c.noisy(226, 208, 152, 10, r)
            c.speckle(r, 80, argb(206, 188, 128))
            c.speckle(r, 50, argb(242, 228, 178))
        }
        tile(T_LOG_SIDE) { c, r ->
            c.noisy(104, 76, 42, 10, r)
            for (x in 0 until PTILE step 6) {
                for (y in 0 until PTILE) {
                    c.set(x, y, argb(78, 54, 28))
                    c.set(x + 1, y, argb(88, 62, 34))
                }
            }
            c.speckle(r, 24, argb(70, 48, 24), 3)
        }
        tile(T_LOG_TOP) { c, r ->
            c.noisy(186, 152, 98, 8, r)
            for (y in 0 until PTILE) for (x in 0 until PTILE) {
                val d = maxOf(abs(x - 15), abs(y - 15))
                if (d % 5 == 0) c.set(x, y, argb(140, 108, 62))
                if (d >= 14) c.set(x, y, argb(96, 68, 38))
            }
        }
        tile(T_LEAVES) { c, r ->
            // Leaf clusters (v6.6.0): clumped light and
            // shade masses with bright tips, healthy
            // 128-degree green, no flat noise wall.
            c.noisy(58, 112, 58, 12, r)
            c.speckle(r, 46, argb(40, 88, 44), 5)
            c.speckle(r, 34, argb(84, 140, 78), 4)
            c.speckle(r, 60, argb(116, 168, 102), 2)
        }
        tile(T_PLANKS) { c, r ->
            c.noisy(194, 152, 92, 9, r)
            for (y in 0 until PTILE step 8) {
                for (x in 0 until PTILE) c.set(x, y, argb(150, 112, 62))
            }
            for (row in 0 until 4) {
                val seamX = (row * 13 + 7) % PTILE
                for (y in row * 8 until row * 8 + 8) c.set(seamX, y, argb(150, 112, 62))
            }
            c.speckle(r, 26, argb(168, 128, 74), 3)
        }
        tile(T_GLASS) { c, r ->
            c.fill(argb(190, 230, 242, 46))
            for (i in 0 until PTILE) {
                c.set(i, 0, argb(225, 246, 252, 220)); c.set(i, PTILE - 1, argb(225, 246, 252, 220))
                c.set(0, i, argb(225, 246, 252, 220)); c.set(PTILE - 1, i, argb(225, 246, 252, 220))
                c.set(i, 1, argb(210, 238, 248, 160)); c.set(1, i, argb(210, 238, 248, 160))
            }
            for (i in 4..14) {
                c.set(i, 22 - i, argb(255, 255, 255, 150))
                c.set(i + 8, 30 - i, argb(255, 255, 255, 110))
            }
            r.nextInt() // keep the seeded stream shape stable
        }
        tile(T_BRICK) { c, r ->
            c.fill(argb(196, 188, 178))
            val bh = 8
            for (row in 0 until PTILE / bh) {
                val offset = if (row % 2 == 0) 0 else 8
                for (bx in -1..2) {
                    val x0 = bx * 16 + offset
                    for (y in row * bh + 1 until row * bh + bh - 1) {
                        for (x in x0 + 1 until x0 + 15) {
                            val d = r.nextInt(-10, 11)
                            c.set(x, y, argb(162 + d, 74 + d, 56 + d))
                        }
                    }
                }
            }
        }
        tile(T_WATER) { c, r ->
            c.noisy(46, 110, 214, 10, r)
            for (i in 0 until 26) {
                val x = r.nextInt(PTILE - 6)
                val y = r.nextInt(PTILE)
                for (dx in 0 until 5) c.set(x + dx, y, argb(110, 176, 244, 200))
            }
            // Make the whole tile translucent.
            for (y in 0 until PTILE) for (x in 0 until PTILE) {
                val p = px[(c.oy + y) * COLS * PTILE + c.ox + x]
                px[(c.oy + y) * COLS * PTILE + c.ox + x] = (p and 0x00FFFFFF) or (178 shl 24)
            }
        }
        fun ore(id: Int, sr: Int, sg: Int, sb: Int) {
            tile(id) { c, r ->
                c.noisy(122, 122, 128, 9, r)
                c.speckle(r, 40, argb(100, 100, 108), 3)
                repeat(7) {
                    val x = 2 + r.nextInt(PTILE - 7)
                    val y = 2 + r.nextInt(PTILE - 7)
                    for (dy in 0 until 4) for (dx in 0 until 4) {
                        if (dx == 0 && dy == 0) continue
                        val d = r.nextInt(-16, 17)
                        c.set(x + dx, y + dy, argb(sr + d, sg + d, sb + d))
                    }
                }
            }
        }
        ore(T_COAL, 38, 38, 44)
        ore(T_CRYSTAL, 64, 206, 238)
        ore(T_GOLD, 242, 196, 52)
        ore(T_IRON_ORE, 216, 164, 124)
        tile(T_BEDROCK) { c, r ->
            c.noisy(52, 52, 58, 12, r)
            c.speckle(r, 60, argb(28, 28, 34), 5)
            c.speckle(r, 34, argb(84, 84, 92), 4)
        }
        tile(T_GRAVEL) { c, r ->
            c.noisy(138, 130, 118, 16, r)
            c.speckle(r, 80, argb(104, 98, 90), 3)
            c.speckle(r, 60, argb(172, 164, 150), 3)
            c.speckle(r, 30, argb(122, 96, 80), 2)
        }
        tile(T_SNOW) { c, r ->
            c.noisy(242, 247, 250, 5, r)
            c.speckle(r, 40, argb(220, 232, 240))
        }
        tile(T_STONE_BRICK) { c, r ->
            c.fill(argb(96, 96, 104))
            val bh = 8
            for (row in 0 until PTILE / bh) {
                val offset = if (row % 2 == 0) 0 else 8
                for (bx in -1..2) {
                    val x0 = bx * 16 + offset
                    for (y in row * bh + 1 until row * bh + bh - 1) {
                        for (x in x0 + 1 until x0 + 15) {
                            val d = r.nextInt(-7, 8)
                            c.set(x, y, argb(136 + d, 136 + d, 144 + d))
                        }
                    }
                }
            }
        }

        tile(T_WORKBENCH) { c, r ->
            // Plank top with a darker frame and a 2x2 crafting grid.
            c.noisy(178, 134, 78, 8, r)
            for (i in 0 until PTILE) {
                for (edge in 0..2) {
                    c.set(i, edge, argb(110, 78, 42))
                    c.set(i, PTILE - 1 - edge, argb(110, 78, 42))
                    c.set(edge, i, argb(110, 78, 42))
                    c.set(PTILE - 1 - edge, i, argb(110, 78, 42))
                }
            }
            for (i in 6 until PTILE - 6) {
                c.set(15, i, argb(96, 66, 36))
                c.set(16, i, argb(96, 66, 36))
                c.set(i, 15, argb(96, 66, 36))
                c.set(i, 16, argb(96, 66, 36))
            }
            c.speckle(r, 18, argb(150, 110, 60), 2)
        }

        tile(T_CACTUS) { c, r ->
            // Deep green ribs with pale spines and a lighter crown band.
            c.noisy(52, 128, 66, 9, r)
            for (x in 0 until PTILE step 6) {
                for (y in 0 until PTILE) c.set(x, y, argb(34, 94, 46))
            }
            for (x in 3 until PTILE step 6) {
                for (y in 0 until PTILE step 4) c.set(x, y, argb(214, 240, 200))
            }
            for (x in 0 until PTILE) {
                c.set(x, 0, argb(96, 178, 104))
                c.set(x, 1, argb(96, 178, 104))
            }
            c.speckle(r, 12, argb(240, 210, 120))
        }
        tile(T_SANDSTONE) { c, r ->
            // Layered sandstone strata with a carved band.
            c.noisy(220, 196, 146, 8, r)
            for (x in 0 until PTILE) {
                c.set(x, 7, argb(196, 168, 116))
                c.set(x, 8, argb(232, 212, 164))
                c.set(x, 23, argb(196, 168, 116))
                c.set(x, 24, argb(232, 212, 164))
            }
            for (i in 4 until PTILE - 4 step 8) {
                for (y in 13..18) c.set(i, y, argb(188, 158, 108))
            }
            c.speckle(r, 40, argb(204, 178, 128))
        }
        tile(T_ICE) { c, r ->
            // Blue ice with soft cracks (v1.80.0): the
            // old pale tile averaged towards grey at
            // altitude mip levels and read as dark grey
            // slabs; a deeper blue base with lower-
            // contrast cracks stays recognisably ice
            // (not open water) from high above.
            // Translucent bright blue (v6.143.0):
            // near-white cracks and bubbles over a
            // luminous ice-blue base, never stone-dark
            // on shaded faces or at mip distance.
            c.noisy(168, 220, 248, 5, r)
            for (i in 0 until 22) {
                c.set(4 + i, 6 + i / 2, argb(232, 248, 255))
                c.set(26 - i, 20 + i / 3, argb(224, 244, 252))
            }
            c.speckle(r, 36, argb(238, 250, 255), 2)
            c.speckle(r, 16, argb(190, 230, 250), 2)
        }

        tile(T_BED_TOP) { c, r ->
            // Red blanket with a white pillow band at one end.
            c.noisy(186, 52, 52, 9, r)
            for (x in 0 until PTILE) for (y in 0 until 9) {
                val d = r.nextInt(-8, 9)
                c.set(x, y, argb(242 + d, 240 + d, 232 + d))
            }
            for (x in 0 until PTILE) c.set(x, 9, argb(140, 36, 36))
            for (y in 12 until PTILE step 6) {
                for (x in 0 until PTILE) c.set(x, y, argb(164, 44, 44))
            }
            c.speckle(r, 24, argb(210, 84, 84), 2)
        }
        tile(T_BED_SIDE) { c, r ->
            // Wooden frame under a red blanket edge.
            c.noisy(150, 108, 62, 9, r)
            for (x in 0 until PTILE) for (y in 0 until 10) {
                val d = r.nextInt(-8, 9)
                c.set(x, y, argb(186 + d, 52 + d, 52 + d))
            }
            for (x in 0 until PTILE) {
                c.set(x, 10, argb(110, 78, 42))
                c.set(x, PTILE - 1, argb(96, 66, 36))
            }
            for (x in 4 until PTILE step 12) {
                for (y in 14 until PTILE - 2) c.set(x, y, argb(120, 86, 48))
            }
        }

        tile(T_JUNGLE_TOP) { c, r ->
            c.noisy(38, 122, 44, 15, r)
            c.speckle(r, 100, argb(24, 92, 32), 3)
            c.speckle(r, 60, argb(66, 162, 62))
        }
        tile(T_JUNGLE_SIDE) { c, r ->
            c.noisy(110, 76, 46, 13, r)
            c.speckle(r, 44, argb(86, 58, 34))
            for (x in 0 until PTILE) {
                val depth = 8 + r.nextInt(6)
                for (y in 0 until depth) {
                    val d = r.nextInt(-12, 13)
                    c.set(x, y, argb(38 + d, 122 + d, 44 + d))
                }
            }
        }
        tile(T_BERRY_BUSH) { c, r ->
            // Leaf clusters on transparency (v4.3.0):
            // crossed flowers/bushes must not be boards.
            repeat(42) {
                val x = r.nextInt(PTILE - 6)
                val y = r.nextInt(PTILE - 6)
                val g = 92 + r.nextInt(64)
                for (dy in 0 until 5) for (dx in 0 until 5) {
                    if ((dx == 0 || dx == 4) &&
                        (dy == 0 || dy == 4)
                    ) continue
                    c.set(x + dx, y + dy,
                        argb(34 + r.nextInt(24), g, 32))
                }
            }
            // Red berries dotted through the leaves.
            repeat(16) {
                val x = 2 + r.nextInt(PTILE - 5)
                val y = 2 + r.nextInt(PTILE - 5)
                for (dy in 0 until 3) for (dx in 0 until 3) {
                    c.set(x + dx, y + dy, argb(200, 48, 66))
                }
                c.set(x, y, argb(244, 150, 160))
            }
        }

        tile(T_WOOL) { c, r ->
            // Soft off-white fleece with curly clumps.
            c.noisy(238, 234, 222, 9, r)
            repeat(46) {
                val x = r.nextInt(PTILE - 4)
                val y = r.nextInt(PTILE - 4)
                for (dy in 0 until 4) for (dx in 0 until 4) {
                    if ((dx == 0 || dx == 3) && (dy == 0 || dy == 3)) continue
                    c.set(x + dx, y + dy, argb(248, 245, 236))
                }
                c.set(x + 1, y + 3, argb(214, 208, 192))
            }
        }

        tile(T_DOOR) { c, r ->
            // Unmistakable door (v1.17.0): deep brown panel, pale
            // frame, two recessed panels, bright brass handle and a
            // small window slit — never confused with house walls.
            c.noisy(104, 62, 30, 8, r)
            for (i in 0 until PTILE) {
                c.set(i, 0, argb(196, 150, 92)); c.set(i, 1, argb(196, 150, 92))
                c.set(i, PTILE - 1, argb(70, 42, 20))
                c.set(i, PTILE - 2, argb(196, 150, 92))
                c.set(0, i, argb(196, 150, 92)); c.set(1, i, argb(196, 150, 92))
                c.set(PTILE - 1, i, argb(70, 42, 20))
                c.set(PTILE - 2, i, argb(196, 150, 92))
            }
            // Recessed panels with light top edge.
            for ((py0, py1) in listOf(4 to 13, 18 to 27)) {
                for (x in 5..PTILE - 6) {
                    c.set(x, py0, argb(150, 100, 56))
                    c.set(x, py1, argb(64, 38, 18))
                }
                for (y in py0..py1) {
                    c.set(5, y, argb(150, 100, 56))
                    c.set(PTILE - 6, y, argb(64, 38, 18))
                }
            }
            // Window slit with pale glass.
            for (y in 6..10) for (x in 13..18) {
                c.set(x, y, argb(168, 214, 232))
            }
            // Brass handle: bright knob + plate.
            for (dy in 0 until 6) for (dx in 0 until 3) {
                c.set(25 + dx, 13 + dy, argb(120, 92, 40))
            }
            for (dy in 0 until 4) for (dx in 0 until 4) {
                c.set(24 + dx, 14 + dy, argb(240, 196, 84))
            }
            c.set(25, 15, argb(255, 236, 160))
            c.speckle(r, 26, argb(128, 80, 42))
        }
        tile(T_BED_HEAD) { c, r ->
            // Pillow end: white pillow over red blanket.
            c.noisy(186, 52, 52, 9, r)
            for (x in 3 until PTILE - 3) for (y in 2 until 13) {
                val d = r.nextInt(-6, 7)
                c.set(x, y, argb(246 + d, 244 + d, 236 + d))
            }
            for (x in 0 until PTILE) c.set(x, 13, argb(140, 36, 36))
            for (y in 17 until PTILE step 6) {
                for (x in 0 until PTILE) c.set(x, y, argb(164, 44, 44))
            }
        }
        tile(T_BED_FOOT) { c, r ->
            // Blanket end with a folded pale band.
            c.noisy(186, 52, 52, 9, r)
            for (y in 6 until PTILE step 6) {
                for (x in 0 until PTILE) c.set(x, y, argb(164, 44, 44))
            }
            for (x in 0 until PTILE) for (y in PTILE - 6 until PTILE) {
                val d = r.nextInt(-8, 9)
                c.set(x, y, argb(232 + d, 210 + d, 170 + d))
            }
            c.speckle(r, 24, argb(210, 84, 84), 2)
        }
        tile(T_TORCH) { c, r ->
            // Warm flame head over a dark stick (whole tile, stretched).
            c.noisy(240, 150, 52, 16, r)
            c.speckle(r, 90, argb(255, 196, 84), 3)
            c.speckle(r, 50, argb(214, 96, 30), 2)
            for (y in 20 until PTILE) for (x in 12 until 20) {
                c.set(x, y, argb(96, 62, 32))
            }
        }

        tile(T_CHEST) { c, r ->
            // Wooden chest: plank body, dark iron bands, brass latch.
            c.noisy(154, 106, 52, 11, r)
            for (x in 0 until PTILE) {
                c.set(x, 10, argb(74, 52, 30))
                c.set(x, 11, argb(74, 52, 30))
                c.set(x, 0, argb(96, 64, 32))
                c.set(x, PTILE - 1, argb(96, 64, 32))
            }
            for (y in 0 until PTILE) {
                c.set(0, y, argb(96, 64, 32))
                c.set(PTILE - 1, y, argb(96, 64, 32))
            }
            for (dy in 0 until 7) for (dx in 0 until 6) {
                c.set(13 + dx, 8 + dy, argb(226, 178, 62))
            }
            c.set(15, 11, argb(70, 50, 20))
            c.set(16, 11, argb(70, 50, 20))
            c.speckle(r, 30, argb(178, 128, 70))
        }
        tile(T_CAMPFIRE) { c, r ->
            // Crossed logs under a bright flame.
            c.noisy(104, 70, 38, 12, r)
            for (i in 0 until PTILE) {
                c.set(i, PTILE - 1 - i / 2, argb(70, 44, 22))
                c.set(i, PTILE - 4 - i / 2, argb(70, 44, 22))
            }
            for (y in 2 until 22) {
                val half = (22 - y) / 3 + 2
                for (x in 16 - half until 16 + half) {
                    c.set(x, y, argb(244, 140 + (22 - y) * 4, 44))
                }
            }
            c.speckle(r, 40, argb(255, 210, 110), 2)
        }

        tile(T_FARMLAND_DRY) { c, r ->
            // Dry tilled rows: light ridges, dark furrows.
            c.noisy(122, 80, 46, 12, r)
            for (y in 0 until PTILE) {
                if ((y % 8 >= 5 && y % 8 <= 7)) {
                    for (x in 0 until PTILE) {
                        val d = r.nextInt(-10, 11)
                        c.set(x, y, argb(82 + d, 52 + d, 30 + d))
                    }
                }
            }
            c.speckle(r, 36, argb(150, 104, 62))
        }
        tile(T_FARMLAND_WET) { c, r ->
            // Wet tilled rows: dark soaked soil with a slight sheen.
            c.noisy(76, 48, 28, 9, r)
            for (y in 0 until PTILE) {
                if ((y % 8 >= 5 && y % 8 <= 7)) {
                    for (x in 0 until PTILE) {
                        val d = r.nextInt(-7, 8)
                        c.set(x, y, argb(48 + d, 30 + d, 18 + d))
                    }
                }
            }
            c.speckle(r, 26, argb(112, 78, 48))
        }
        tile(T_SPROUT) { c, r ->
            // Transparent background; two young leaves on a thin stem.
            for (y in 14 until PTILE) {
                c.set(15, y, argb(62, 128, 44))
                c.set(16, y, argb(52, 112, 38))
            }
            for (i in 0..7) {
                c.set(15 - i, 16 - i / 2, argb(84, 168, 58))
                c.set(14 - i, 17 - i / 2, argb(70, 148, 48))
                c.set(16 + i, 14 - i / 2, argb(96, 184, 64))
                c.set(17 + i, 15 - i / 2, argb(78, 160, 52))
            }
            c.speckle(r, 12, argb(116, 200, 80))
        }
        tile(T_BERRY_CROP) { c, r ->
            // Leafy berry plant; fruit dots read at mature size too.
            for (y in 12 until PTILE) {
                c.set(15, y, argb(54, 104, 38))
                c.set(16, y, argb(46, 92, 32))
            }
            repeat(34) {
                val x = 3 + r.nextInt(PTILE - 7)
                val y = 2 + r.nextInt(22)
                for (dy in 0 until 3) for (dx in 0 until 3) {
                    c.set(x + dx, y + dy, argb(58 + r.nextInt(30),
                        128 + r.nextInt(42), 44))
                }
            }
            repeat(12) {
                val x = 3 + r.nextInt(PTILE - 6)
                val y = 4 + r.nextInt(20)
                for (dy in 0 until 3) for (dx in 0 until 3) {
                    c.set(x + dx, y + dy, argb(196, 44, 82))
                }
                c.set(x, y, argb(248, 160, 180))
            }
        }
        tile(T_WHEAT_YOUNG) { c, r ->
            // Green wheat shoots.
            for (x in listOf(7, 12, 17, 22)) {
                for (y in 8 until PTILE) c.set(x, y, argb(92, 156, 58))
                for (i in 0..5) {
                    c.set(x - i / 2, 12 - i, argb(112, 180, 68))
                    c.set(x + i / 2, 10 - i, argb(126, 194, 76))
                }
            }
            c.speckle(r, 18, argb(142, 206, 88))
        }
        tile(T_WHEAT_MATURE) { c, r ->
            // Golden wheat ears on straw stems.
            for (x in listOf(6, 11, 16, 21, 26)) {
                for (y in 12 until PTILE) c.set(x, y, argb(178, 138, 54))
                for (i in 0..5) {
                    val y = 3 + i * 2
                    c.set(x - 2, y, argb(232, 184, 74))
                    c.set(x - 1, y, argb(244, 200, 88))
                    c.set(x + 1, y + 1, argb(232, 184, 74))
                    c.set(x + 2, y + 1, argb(244, 200, 88))
                }
                c.set(x, 2, argb(250, 216, 110))
            }
            c.speckle(r, 16, argb(255, 224, 130))
        }

        fun mushroom(id: Int, capR: Int, capG: Int, capB: Int) {
            tile(id) { c, r ->
                // Pale stem, domed cap with light spots; transparent
                // background so the shape box reads as a mushroom.
                for (y in 17 until PTILE) for (x in 13..18) {
                    c.set(x, y, argb(238, 228, 204))
                }
                for (y in 5..17) {
                    val half = when {
                        y < 8 -> 5
                        y < 12 -> 9
                        else -> 12
                    }
                    for (x in 16 - half..15 + half) {
                        val d = r.nextInt(-12, 13)
                        c.set(x, y, argb(capR + d, capG + d, capB + d))
                    }
                }
                c.speckle(r, 16, argb(250, 244, 224), 2)
                for (x in 5..26) c.set(x, 17, argb(120, 84, 58))
            }
        }
        mushroom(T_MUSHROOM_RED, 198, 52, 48)
        mushroom(T_MUSHROOM_BROWN, 154, 102, 62)
        fun flower(id: Int, pr: Int, pg: Int, pb: Int) {
            tile(id) { c, r ->
                for (y in 13 until PTILE) {
                    c.set(15, y, argb(58, 122, 42))
                    c.set(16, y, argb(48, 104, 36))
                }
                for (i in 0..6) {
                    c.set(15 - i, 22 - i / 2, argb(76, 156, 52))
                    c.set(16 + i, 25 - i / 2, argb(66, 140, 46))
                }
                // Five petals around a warm centre.
                val petals = listOf(
                    16 to 4, 9 to 8, 23 to 8, 11 to 15, 21 to 15
                )
                for ((cx, cy) in petals) {
                    for (dy in -3..3) for (dx in -3..3) {
                        if (dx * dx + dy * dy <= 11) {
                            val d = r.nextInt(-10, 11)
                            c.set(cx + dx, cy + dy,
                                argb(pr + d, pg + d, pb + d))
                        }
                    }
                }
                for (dy in -2..2) for (dx in -2..2) {
                    c.set(16 + dx, 10 + dy, argb(248, 196, 64))
                }
            }
        }
        flower(T_FLOWER_YELLOW, 244, 196, 52)
        flower(T_FLOWER_BLUE, 96, 128, 236)
        tile(T_DEAD_BUSH) { c, r ->
            // Dry twiggy shrub: branching brown strokes, no leaves.
            for (y in 16 until PTILE) c.set(16, y, argb(122, 90, 52))
            val branches = listOf(
                intArrayOf(16, 20, 6, 8), intArrayOf(16, 18, 26, 6),
                intArrayOf(16, 22, 10, 12), intArrayOf(16, 21, 23, 13),
                intArrayOf(16, 16, 16, 4), intArrayOf(11, 14, 5, 16),
                intArrayOf(21, 12, 28, 15)
            )
            for ((x0, y0, x1, y1) in branches) {
                val steps = 14
                for (i in 0..steps) {
                    val x = x0 + (x1 - x0) * i / steps
                    val y = y0 + (y1 - y0) * i / steps
                    c.set(x, y, argb(138, 104, 60))
                    c.set(x, y + 1, argb(108, 78, 44))
                }
            }
            c.speckle(r, 14, argb(168, 134, 82))
        }
        tile(T_REED) { c, r ->
            // Tall green stalks with brown cattail heads.
            for (x in listOf(7, 13, 19, 25)) {
                for (y in 6 until PTILE) {
                    c.set(x, y, argb(74, 140, 58))
                    c.set(x + 1, y, argb(60, 118, 48))
                }
                for (y in 3..10) for (dx in 0..2) {
                    c.set(x - 1 + dx, y, argb(122, 80, 44))
                }
                for (i in 0..7) {
                    c.set(x - i / 2, 18 - i, argb(96, 168, 70))
                    c.set(x + 2 + i / 2, 22 - i, argb(84, 150, 62))
                }
            }
            c.speckle(r, 12, argb(130, 196, 96))
        }

        tile(T_WATERFALL) { c, r ->
            // Falling-water sheet: vertical streaks + foam flecks,
            // denser toward the base (procedural fallback tile).
            for (x in 0 until PTILE) {
                val band = (x / 3) % 3
                val shade = when (band) { 0 -> -24; 1 -> 4; else -> 32 }
                for (y in 0 until PTILE) {
                    c.set(x, y, argb(74 + shade, 164 + shade, 214 + shade))
                }
            }
            for (x in listOf(3, 9, 15, 21, 27)) {
                for (y in 0 until PTILE) c.set(x, y, argb(196, 236, 250))
            }
            repeat(90) {
                val x = r.nextInt(PTILE)
                val y = (PTILE * (r.nextFloat() * r.nextFloat()))
                    .toInt().coerceIn(0, PTILE - 1)
                c.set(x, PTILE - 1 - y / 2, argb(244, 252, 255))
            }
            for (y in PTILE - 5 until PTILE) {
                for (x in 0 until PTILE) {
                    if (r.nextFloat() < 0.55f) {
                        c.set(x, y, argb(246, 252, 255))
                    }
                }
            }
        }

        tile(T_ENCHANT_TABLE) { c, r ->
            // Dark stone slab, purple cloth, crystal diamond, gold
            // studs (procedural fallback tile, v1.19.0).
            c.fill(argb(52, 48, 66))
            c.speckle(r, 90, argb(70, 64, 88))
            for (i in 4 until PTILE - 4) {
                for (j in 4 until PTILE - 4) {
                    c.set(i, j, argb(74, 44, 128))
                }
            }
            for (i in 3 until PTILE - 3) {
                c.set(i, 3, argb(227, 184, 74))
                c.set(i, PTILE - 4, argb(227, 184, 74))
                c.set(3, i, argb(227, 184, 74))
                c.set(PTILE - 4, i, argb(227, 184, 74))
            }
            val cx = PTILE / 2
            val cy = PTILE / 2
            for (dy in -9..9) {
                val half = 9 - kotlin.math.abs(dy)
                for (dx in -half..half) {
                    c.set(
                        cx + dx, cy + dy,
                        if (dx < 0) argb(150, 96, 240)
                        else argb(196, 156, 255)
                    )
                }
            }
            c.set(cx - 2, cy - 5, argb(240, 228, 255))
            for ((px, py) in listOf(
                1 to 1, PTILE - 3 to 1, 1 to PTILE - 3,
                PTILE - 3 to PTILE - 3
            )) {
                c.set(px, py, argb(242, 194, 48))
                c.set(px + 1, py, argb(242, 194, 48))
                c.set(px, py + 1, argb(242, 194, 48))
            }
        }

        tile(T_STAR_GATE) { c, r ->
            // Violet portal sheet with a bright rim and star flecks.
            c.fill(argb(58, 36, 110))
            c.speckle(r, 70, argb(122, 90, 232))
            c.speckle(r, 40, argb(230, 220, 255))
            for (i in 0 until PTILE) {
                c.set(i, 0, argb(196, 156, 255))
                c.set(i, PTILE - 1, argb(196, 156, 255))
                c.set(0, i, argb(196, 156, 255))
                c.set(PTILE - 1, i, argb(196, 156, 255))
            }
        }
        tile(T_STAR_SAND) { c, r ->
            c.fill(argb(196, 178, 226))
            c.speckle(r, 160, argb(170, 148, 206))
            c.speckle(r, 60, argb(240, 232, 255))
            c.speckle(r, 26, argb(150, 120, 196))
        }
        tile(T_EMBER_ROCK) { c, r ->
            c.fill(argb(66, 46, 50))
            c.speckle(r, 140, argb(88, 58, 58))
            c.speckle(r, 50, argb(44, 30, 34))
            c.speckle(r, 22, argb(255, 110, 40))
        }
        tile(T_EMBER_ORE) { c, r ->
            c.fill(argb(66, 46, 50))
            c.speckle(r, 120, argb(88, 58, 58))
            repeat(9) {
                val x = 3 + r.nextInt(PTILE - 8)
                val y = 3 + r.nextInt(PTILE - 8)
                for (dy in 0..2) for (dx in 0..2) {
                    c.set(x + dx, y + dy, argb(255, 122, 46))
                }
                c.set(x + 1, y + 1, argb(255, 214, 140))
            }
        }
        tile(T_LAVA) { c, r ->
            c.fill(argb(232, 84, 24))
            c.speckle(r, 150, argb(255, 140, 40))
            c.speckle(r, 70, argb(255, 196, 80))
            c.speckle(r, 40, argb(180, 52, 20))
        }
        tile(T_EMBER_BLOCK) { c, r ->
            c.fill(argb(150, 62, 30))
            c.speckle(r, 90, argb(196, 88, 36))
            repeat(7) {
                val x = 3 + r.nextInt(PTILE - 8)
                val y = 3 + r.nextInt(PTILE - 8)
                for (dy in 0..3) for (dx in 0..3) {
                    c.set(x + dx, y + dy, argb(255, 150, 52))
                }
                c.set(x + 1, y + 1, argb(255, 226, 160))
                c.set(x + 2, y + 2, argb(255, 226, 160))
            }
        }

        // Star-glow signal tiles (v1.23.0), procedural fallback.
        fun signalWire(id: Int, lit: Boolean) {
            tile(id) { c, r ->
                c.fill(argb(52, 44, 66))
                c.speckle(r, 60, argb(70, 60, 88))
                val trace = if (lit) argb(255, 196, 64) else argb(110, 92, 140)
                for (i in 0 until PTILE) {
                    for (j in 13..18) {
                        c.set(i, j, trace)
                        c.set(j, i, trace)
                    }
                }
                for (y in 11..20) for (x in 11..20) {
                    c.set(x, y, if (lit) argb(255, 236, 170) else argb(140, 122, 168))
                }
            }
        }
        signalWire(T_SIGNAL_WIRE, false)
        signalWire(T_SIGNAL_WIRE_ON, true)
        fun signalLever(id: Int, on: Boolean) {
            tile(id) { c, r ->
                c.fill(argb(86, 80, 92))
                c.speckle(r, 70, argb(104, 98, 110))
                for (y in 24..30) for (x in 4..27) c.set(x, y, argb(64, 60, 72))
                val tipX = if (on) 23 else 8
                for (i in 0..16) {
                    val x = 16 + (tipX - 16) * i / 16
                    val y = 25 - i
                    c.set(x, y, argb(140, 96, 52))
                    c.set(x + 1, y, argb(140, 96, 52))
                }
                for (dy in -3..3) for (dx in -3..3) {
                    if (dx * dx + dy * dy <= 10) {
                        c.set(
                            tipX + dx, 7 + dy,
                            if (on) argb(255, 196, 64) else argb(150, 140, 160)
                        )
                    }
                }
            }
        }
        signalLever(T_SIGNAL_LEVER, false)
        signalLever(T_SIGNAL_LEVER_ON, true)
        fun signalPlate(id: Int, pressed: Boolean) {
            tile(id) { c, r ->
                c.fill(argb(70, 66, 80))
                c.speckle(r, 60, argb(88, 84, 98))
                val face = if (pressed) argb(196, 148, 52) else argb(128, 122, 140)
                val rim = if (pressed) argb(255, 214, 110) else argb(176, 170, 188)
                for (y in 4..27) for (x in 4..27) c.set(x, y, face)
                for (i in 4..27) {
                    c.set(i, 4, rim); c.set(i, 27, rim)
                    c.set(4, i, rim); c.set(27, i, rim)
                }
                for (y in 13..18) for (x in 13..18) c.set(x, y, rim)
            }
        }
        signalPlate(T_SIGNAL_PLATE, false)
        signalPlate(T_SIGNAL_PLATE_ON, true)
        fun signalLamp(id: Int, lit: Boolean) {
            tile(id) { c, r ->
                c.fill(argb(58, 50, 70))
                val core = if (lit) argb(255, 204, 92) else argb(92, 84, 104)
                for (y in 4..27) for (x in 4..27) c.set(x, y, core)
                c.speckle(r, 50, if (lit) argb(255, 230, 150) else argb(110, 102, 124))
                for (i in 0 until PTILE) {
                    c.set(15, i, argb(58, 50, 70))
                    c.set(16, i, argb(58, 50, 70))
                    c.set(i, 15, argb(58, 50, 70))
                    c.set(i, 16, argb(58, 50, 70))
                    c.set(i, 0, argb(150, 138, 168))
                    c.set(i, PTILE - 1, argb(150, 138, 168))
                    c.set(0, i, argb(150, 138, 168))
                    c.set(PTILE - 1, i, argb(150, 138, 168))
                }
            }
        }
        signalLamp(T_SIGNAL_LAMP, false)
        signalLamp(T_SIGNAL_LAMP_ON, true)

        // Rainforest tiles (v1.24.0), procedural fallback. Plant
        // tiles keep a transparent background (no black border).
        tile(T_VINE) { c, r ->
            for (sx in intArrayOf(6, 14, 22, 28)) {
                for (y in 0 until PTILE) {
                    c.set(sx, y, argb(34, 96, 40))
                    c.set(sx + 1, y, argb(34, 96, 40))
                }
                for (i in 0 until 5) {
                    val y = 3 + i * 6
                    for (dy in -2..2) for (dx in -3..3) {
                        c.set(sx + dx, y + dy, argb(46, 138, 56))
                    }
                }
            }
        }
        tile(T_RAIN_TOP) { c, r ->
            c.noisy(26, 104, 48, 14, r)
            c.speckle(r, 90, argb(52, 160, 72))
        }
        tile(T_RAIN_SIDE) { c, r ->
            c.noisy(92, 62, 36, 12, r)
            for (y in 0..7) for (x in 0 until PTILE) {
                c.set(x, y, argb(26, 104, 48))
            }
            c.speckle(r, 40, argb(52, 160, 72))
        }
        tile(T_BIG_LEAF) { c, r ->
            for (y in 14 until PTILE) {
                c.set(15, y, argb(40, 110, 48))
                c.set(16, y, argb(40, 110, 48))
            }
            for (dy in -5..5) for (dx in -13..13) {
                if (dx * dx / 169f + dy * dy / 25f <= 1f) {
                    c.set(16 + dx, 10 + dy, argb(38, 140, 62))
                }
            }
            for (dy in -4..4) for (dx in -10..10) {
                if (dx * dx / 100f + dy * dy / 16f <= 1f) {
                    c.set(16 + dx, 5 + dy, argb(52, 158, 72))
                }
            }
        }
        tile(T_RAIN_FLOWER) { c, r ->
            for (y in 14 until PTILE) {
                c.set(15, y, argb(40, 110, 48))
                c.set(16, y, argb(40, 110, 48))
            }
            for ((cx, cy) in arrayOf(
                intArrayOf(16, 4), intArrayOf(8, 9), intArrayOf(24, 9),
                intArrayOf(11, 15), intArrayOf(21, 15)
            )) {
                for (dy in -3..3) for (dx in -3..3) {
                    if (dx * dx + dy * dy <= 10) {
                        c.set(cx + dx, cy + dy, argb(232, 90, 138))
                    }
                }
            }
            for (dy in -2..2) for (dx in -2..2) {
                c.set(16 + dx, 10 + dy, argb(255, 196, 64))
            }
        }

        // Ecosystem tiles (v1.25.0), procedural fallback.
        tile(T_CHERRY) { c, r ->
            c.noisy(242, 172, 202, 12, r)
            c.speckle(r, 40, argb(228, 138, 182), 5)
            c.speckle(r, 34, argb(255, 206, 226), 4)
            c.speckle(r, 64, argb(255, 240, 246), 2)
        }
        tile(T_BAMBOO) { c, r ->
            for (sx in intArrayOf(8, 16, 24)) {
                for (y in 0 until PTILE) {
                    c.set(sx - 1, y, argb(118, 196, 92))
                    c.set(sx, y, argb(86, 160, 66))
                    c.set(sx + 1, y, argb(86, 160, 66))
                    if (y % 8 == 6) c.set(sx, y, argb(58, 122, 48))
                }
            }
            c.speckle(r, 30, argb(64, 150, 58), 2)
        }
        tile(T_MAPLE) { c, r ->
            c.noisy(214, 104, 42, 12, r)
            c.speckle(r, 40, argb(186, 66, 34), 5)
            c.speckle(r, 32, argb(244, 150, 52), 4)
            c.speckle(r, 54, argb(252, 204, 92), 2)
        }
        tile(T_CORAL_PINK) { c, r ->
            for (i in 0 until 22) {
                c.set(15, PTILE - 1 - i, argb(240, 120, 172))
                c.set(16, PTILE - 1 - i, argb(240, 120, 172))
                if (i > 8) {
                    c.set(15 - (i - 8) / 2, PTILE - 1 - i, argb(255, 178, 208))
                    c.set(16 + (i - 8) / 2, PTILE - 1 - i, argb(255, 178, 208))
                }
            }
        }
        tile(T_CORAL_ORANGE) { c, r ->
            for (i in 0 until 22) {
                c.set(15, PTILE - 1 - i, argb(242, 128, 66))
                c.set(16, PTILE - 1 - i, argb(242, 128, 66))
                if (i > 8) {
                    c.set(15 - (i - 8) / 2, PTILE - 1 - i, argb(255, 180, 104))
                    c.set(16 + (i - 8) / 2, PTILE - 1 - i, argb(255, 180, 104))
                }
            }
        }
        tile(T_STALACTITE) { c, r ->
            c.noisy(168, 154, 132, 12, r)
            for (y in 0 until PTILE step 5) {
                for (x in 0 until PTILE) c.set(x, y, argb(140, 126, 104))
            }
        }
        tile(T_BASALT) { c, r ->
            c.noisy(56, 56, 64, 8, r)
            for (x in 4 until PTILE step 6) {
                for (y in 0 until PTILE) c.set(x, y, argb(36, 36, 44))
            }
        }
        tile(T_MANGROVE_ROOT) { c, r ->
            c.noisy(70, 54, 40, 10, r)
            for (sx in intArrayOf(6, 14, 22, 28)) {
                for (y in 0 until PTILE) {
                    c.set(sx, y, argb(88, 64, 44))
                    c.set(sx + 1, y, argb(118, 90, 60))
                }
            }
        }
        tile(T_MUSHROOM_CAP) { c, r ->
            c.noisy(186, 52, 48, 12, r)
            c.speckle(r, 26, argb(244, 238, 224), 3)
        }
        tile(T_MYCELIUM) { c, r ->
            c.noisy(122, 106, 138, 13, r)
            c.speckle(r, 60, argb(168, 152, 186), 2)
        }
        tile(T_SNOW_LAYER) { c, r ->
            c.noisy(240, 246, 250, 5, r)
        }
        // Ecology plants (v5.6.0) procedural fallback:
        // transparent ground, thin stems, glowing heads.

        // Surface attachment tiles (v6.145.0):
        // template base with the attachment painted
        // on, original drawing.
        tile(T_MOSS_STONE) { c, r ->
            c.noisy(128, 128, 134, 10, r)
            c.speckle(r, 90, argb(74, 128, 62), 4)
            c.speckle(r, 50, argb(96, 156, 76), 3)
            c.speckle(r, 24, argb(52, 96, 48), 2)
        }
        tile(T_SHELL_SAND) { c, r ->
            c.noisy(226, 208, 164, 8, r)
            for ((sx, sy) in listOf(
                7 to 9, 21 to 6, 14 to 19, 25 to 23, 5 to 25
            )) {
                for (dy in -2..2) for (dx in -3..3) {
                    if (dx * dx + dy * dy * 2 <= 10) {
                        c.set(
                            sx + dx, sy + dy,
                            argb(248, 236, 224)
                        )
                    }
                }
                c.set(sx, sy, argb(232, 176, 168))
            }
            c.speckle(r, 20, argb(210, 188, 140), 2)
        }
        tile(T_MUSHROOM_DIRT) { c, r ->
            c.noisy(122, 88, 62, 10, r)
            c.speckle(r, 40, argb(96, 68, 48), 3)
            for ((sx, sy) in listOf(8 to 10, 22 to 20)) {
                for (y in sy until sy + 5) {
                    c.set(sx, y, argb(238, 228, 208))
                    c.set(sx + 1, y, argb(238, 228, 208))
                }
                for (dy in -3..0) for (dx in -4..5) {
                    if (dx * dx + dy * dy * 3 <= 20) {
                        c.set(
                            sx + dx, sy + dy,
                            argb(196, 64, 52)
                        )
                    }
                }
                c.set(sx - 2, sy - 2, argb(250, 244, 232))
                c.set(sx + 3, sy - 1, argb(250, 244, 232))
            }
        }
        tile(T_TWIG_DIRT) { c, r ->
            c.noisy(128, 94, 66, 10, r)
            c.speckle(r, 36, argb(104, 76, 52), 3)
            for (i in 0 until 16) {
                c.set(4 + i, 8 + i / 3, argb(110, 78, 44))
                c.set(4 + i, 9 + i / 3, argb(96, 66, 38))
                c.set(26 - i, 22 - i / 4, argb(110, 78, 44))
            }
            c.speckle(r, 18, argb(150, 150, 154), 2)
        }
        // Signature plants (v6.148.0) procedural
        // fallback: transparent ground, sharp edges.
        tile(T_CLOVER_PATCH) { c, r ->
            c.fill(argb(0, 0, 0, 0))
            for ((sx, sy) in listOf(
                9 to 20, 16 to 14, 23 to 20, 12 to 26, 21 to 27
            )) {
                for (dy in -3..3) for (dx in -3..3) {
                    if (dx * dx + dy * dy <= 10) {
                        c.set(sx + dx, sy + dy, argb(62, 146, 66))
                    }
                }
                c.set(sx, sy, argb(96, 184, 92))
            }
            for ((sx, sy) in listOf(13 to 12, 20 to 9, 17 to 18)) {
                for (dy in -2..2) for (dx in -2..2) {
                    if (dx * dx + dy * dy <= 5) {
                        c.set(sx + dx, sy + dy, argb(250, 248, 240))
                    }
                }
                c.set(sx, sy, argb(242, 200, 90))
            }
        }
        tile(T_DESERT_BLOOM) { c, r ->
            c.fill(argb(0, 0, 0, 0))
            for (y in 18 until PTILE) for (x in 7..25) {
                if ((x - 16) * (x - 16) + (y - 26) * (y - 26) * 2 <= 90) {
                    c.set(x, y, argb(70, 138, 84))
                }
            }
            c.speckle(r, 16, argb(240, 238, 220), 1)
            for (dy in -6..6) for (dx in -6..6) {
                if (dx * dx + dy * dy <= 34) {
                    c.set(16 + dx, 11 + dy, argb(232, 106, 168))
                }
            }
            for (dy in -2..2) for (dx in -2..2) {
                if (dx * dx + dy * dy <= 5) {
                    c.set(16 + dx, 11 + dy, argb(250, 214, 110))
                }
            }
        }
        tile(T_SNOWDROP) { c, r ->
            c.fill(argb(0, 0, 0, 0))
            for (y in 12 until PTILE) {
                c.set(15, y, argb(58, 128, 74))
                c.set(16, y, argb(58, 128, 74))
            }
            for (i in 0 until 12) {
                c.set(8 + i / 2, 20 + i, argb(72, 150, 86))
                c.set(24 - i / 2, 20 + i, argb(72, 150, 86))
            }
            for (dy in 0..7) for (dx in -4..4) {
                if (dx * dx <= 16 - dy) {
                    c.set(16 + dx, 5 + dy, argb(248, 250, 248))
                }
            }
            c.set(16, 13, argb(150, 196, 120))
        }
        tile(T_CANYON_AGAVE) { c, r ->
            c.fill(argb(0, 0, 0, 0))
            for (i in 0 until 14) {
                val w = 3 - i / 6
                for (dx in -w..w) {
                    c.set(16 + dx, 28 - i, argb(94, 154, 138))
                    c.set(6 + i / 2 + dx, 28 - i / 2, argb(82, 140, 126))
                    c.set(26 - i / 2 + dx, 28 - i / 2, argb(82, 140, 126))
                }
            }
            for (y in 14 until PTILE) c.set(16, y, argb(150, 200, 182))
        }
        tile(T_GLOW_BLOOM) { c, r ->
            c.fill(argb(0, 0, 0, 0))
            for (y in 14 until PTILE) {
                c.set(15, y, argb(42, 110, 66))
                c.set(16, y, argb(42, 110, 66))
            }
            for (dy in -6..6) for (dx in -6..6) {
                if (dx * dx + dy * dy <= 36) {
                    c.set(16 + dx, 10 + dy, argb(110, 232, 216))
                }
            }
            c.speckle(r, 10, argb(220, 255, 248), 2)
        }
        tile(T_GLOW_MUSHROOM) { c, r ->
            c.fill(argb(0, 0, 0, 0))
            for (y in 16 until PTILE) for (x in 13..18) {
                c.set(x, y, argb(196, 224, 232))
            }
            for (y in 6..16) for (x in 5..26) {
                if ((x - 16) * (x - 16) + (y - 16) * (y - 16) * 3 <= 130) {
                    c.set(x, y, argb(84, 196, 232))
                }
            }
            c.speckle(r, 12, argb(220, 250, 255), 2)
        }
        tile(T_TREE_SAPLING) { c, r ->
            c.fill(argb(0, 0, 0, 0))
            for (y in 16 until PTILE) {
                c.set(15, y, argb(110, 78, 44))
                c.set(16, y, argb(110, 78, 44))
            }
            for (dy in -8..4) for (dx in -9..9) {
                if (dx * dx + dy * dy * 2 <= 72) {
                    c.set(16 + dx, 12 + dy, argb(84, 168, 66))
                }
            }
            c.speckle(r, 14, argb(140, 216, 110), 2)
        }

        // Ore + leaf tiles (v6.3.0) procedural
        // fallback: stone with coloured specks,
        // deep-teal and spring-green leaves.
        fun oreTile(id: Int, r0: Int, g0: Int, b0: Int) {
            tile(id) { c, r ->
                c.noisy(122, 122, 128, 10, r)
                c.speckle(r, 34, argb(r0, g0, b0), 3)
                c.speckle(r, 18, argb(
                    minOf(r0 + 60, 255), minOf(g0 + 60, 255),
                    minOf(b0 + 60, 255)), 2)
            }
        }
        oreTile(T_COPPER_ORE, 216, 122, 62)
        oreTile(T_AZURE_ORE, 64, 110, 232)
        oreTile(T_STARLIGHT_ORE, 250, 220, 110)
        oreTile(T_JADE_ORE, 52, 196, 120)
        oreTile(T_YAO_DIAMOND_ORE, 150, 230, 255)
        // Trunk tiles (v6.9.0) procedural fallback:
        // vertical bark streaks per family.
        fun trunkTile(id: Int, r0: Int, g0: Int, b0: Int) {
            tile(id) { c, r ->
                c.noisy(r0, g0, b0, 10, r)
                c.speckle(r, 40, argb(
                    (r0 * 0.62).toInt(), (g0 * 0.62).toInt(),
                    (b0 * 0.62).toInt()), 4)
                c.speckle(r, 26, argb(
                    minOf(r0 + 42, 255), minOf(g0 + 42, 255),
                    minOf(b0 + 42, 255)), 3)
            }
        }
        trunkTile(T_PINE_LOG, 74, 52, 33)
        trunkTile(T_CHERRY_LOG, 90, 58, 58)
        trunkTile(T_MANGROVE_LOG, 110, 59, 46)
        trunkTile(T_PALM_LOG, 154, 123, 82)
        trunkTile(T_DEAD_LOG, 154, 149, 140)
        tile(T_LEAVES_DARK) { c, r ->
            c.noisy(24, 98, 66, 12, r)
            c.speckle(r, 42, argb(14, 68, 48), 5)
            c.speckle(r, 30, argb(40, 138, 92), 4)
            c.speckle(r, 44, argb(84, 178, 124), 2)
        }
        tile(T_LEAVES_LIGHT) { c, r ->
            // Desaturated natural light leaves
            // (v6.143.0): no neon spring green.
            c.noisy(92, 148, 76, 12, r)
            c.speckle(r, 40, argb(70, 124, 62), 5)
            c.speckle(r, 32, argb(122, 172, 96), 4)
            c.speckle(r, 54, argb(158, 196, 128), 2)
        }

        // Piston tiles (v1.26.0), procedural fallback: wooden
        // housing, iron bands, push plate; sticky face is green.
        fun pistonBase(c: TileCanvas, r: Random) {
            c.noisy(168, 128, 84, 9, r)
            for (y in listOf(0, 1, 30, 31)) {
                for (x in 0 until PTILE) c.set(x, y, argb(104, 108, 118))
            }
            for (x in listOf(0, 1, 30, 31)) {
                for (y in 0 until PTILE) c.set(x, y, argb(104, 108, 118))
            }
            for ((px, py) in listOf(
                4 to 4, 26 to 4, 4 to 26, 26 to 26
            )) {
                c.set(px, py, argb(210, 214, 222))
                c.set(px + 1, py, argb(150, 154, 164))
                c.set(px, py + 1, argb(150, 154, 164))
            }
        }
        tile(T_PISTON_SIDE) { c, r ->
            pistonBase(c, r)
            for (y in 13..18) for (x in 6..25) {
                c.set(x, y, argb(128, 132, 142))
            }
            for (x in 6..25) c.set(x, 15, argb(190, 194, 204))
        }
        fun pistonFace(id: Int, sticky: Boolean) {
            tile(id) { c, r ->
                pistonBase(c, r)
                val plate = if (sticky) {
                    argb(96, 168, 74)
                } else {
                    argb(196, 152, 96)
                }
                val rim = if (sticky) {
                    argb(58, 122, 48)
                } else {
                    argb(140, 104, 60)
                }
                for (y in 5..26) for (x in 5..26) c.set(x, y, plate)
                for (i in 5..26) {
                    c.set(i, 5, rim); c.set(i, 26, rim)
                    c.set(5, i, rim); c.set(26, i, rim)
                }
                if (sticky) {
                    c.speckle(r, 26, argb(140, 210, 110), 2)
                }
            }
        }
        pistonFace(T_PISTON_FACE, false)
        pistonFace(T_PISTON_STICKY_FACE, true)
        tile(T_PISTON_BACK) { c, r ->
            pistonBase(c, r)
            for (y in 10..21) for (x in 10..21) {
                c.set(x, y, argb(110, 114, 124))
            }
            for (y in 13..18) for (x in 13..18) {
                c.set(x, y, argb(70, 74, 84))
            }
        }
        tile(T_PISTON_FRONT_OPEN) { c, r ->
            pistonBase(c, r)
            for (y in 6..25) for (x in 6..25) {
                c.set(x, y, argb(74, 62, 48))
            }
            for (y in 12..19) for (x in 12..19) {
                c.set(x, y, argb(168, 172, 182))
            }
            for (y in 14..17) for (x in 14..17) {
                c.set(x, y, argb(216, 220, 228))
            }
        }
        tile(T_PISTON_HEAD_SIDE) { c, r ->
            // Rod through the middle, push plate at the top.
            c.noisy(150, 116, 76, 8, r)
            for (y in 0..7) for (x in 0 until PTILE) {
                c.set(x, y, argb(196, 152, 96))
            }
            for (x in 0 until PTILE) c.set(x, 7, argb(140, 104, 60))
            for (y in 8 until PTILE) for (x in 12..19) {
                c.set(x, y, argb(168, 172, 182))
            }
            for (y in 8 until PTILE) {
                c.set(14, y, argb(216, 220, 228))
                c.set(19, y, argb(120, 124, 134))
            }
        }

        // Rail tiles (v1.27.0), procedural fallback: sleepers and
        // steel rails; powered rails get a red/gold centre strip.
        fun railTile(id: Int, curve: Boolean, strip: Int) {
            tile(id) { c, r ->
                c.fill(argb(96, 84, 70))
                c.speckle(r, 60, argb(112, 98, 82))
                if (curve) {
                    // Quarter arc of sleepers from top to right.
                    for (i in 0..10) {
                        val t = i / 10f
                        val ang = t * 1.5708f
                        val px = 31 - (kotlin.math.cos(ang) * 15.5f).toInt()
                        val py = (kotlin.math.sin(ang) * 15.5f).toInt()
                        for (dy in -3..3) for (dx in -3..3) {
                            c.set(px + dx, py + dy, argb(122, 88, 54))
                        }
                    }
                    for (i in 0..14) {
                        val t = i / 14f
                        val ang = t * 1.5708f
                        for (rad in intArrayOf(9, 22)) {
                            val px = 31 - (kotlin.math.cos(ang) * rad).toInt()
                            val py = (kotlin.math.sin(ang) * rad).toInt()
                            for (dy in -1..1) for (dx in -1..1) {
                                c.set(px + dx, py + dy, argb(190, 196, 206))
                            }
                        }
                    }
                } else {
                    for (y in intArrayOf(3, 13, 23)) {
                        for (yy in y..y + 4) for (x in 2..29) {
                            c.set(x, yy, argb(122, 88, 54))
                        }
                    }
                    for (x in intArrayOf(7, 22)) {
                        for (y in 0 until PTILE) {
                            c.set(x, y, argb(150, 156, 166))
                            c.set(x + 1, y, argb(205, 210, 220))
                            c.set(x + 2, y, argb(110, 116, 126))
                        }
                    }
                    if (strip != 0) {
                        for (y in 0 until PTILE) {
                            c.set(14, y, strip)
                            c.set(15, y, strip)
                            c.set(16, y, strip)
                            c.set(17, y, strip)
                        }
                    }
                }
            }
        }
        railTile(T_RAIL, false, 0)
        railTile(T_RAIL_CURVE, true, 0)
        railTile(T_RAIL_SLOPE, false, 0)
        railTile(T_POWERED_RAIL, false, argb(160, 52, 42))
        railTile(T_POWERED_RAIL_ON, false, argb(255, 196, 64))
        tile(T_MINECART) { c, r ->
            c.fill(argb(96, 84, 70))
            c.speckle(r, 50, argb(112, 98, 82))
            for (y in 8..20) for (x in 4..27) {
                c.set(x, y, argb(110, 118, 132))
            }
            for (y in 8..11) for (x in 4..27) {
                c.set(x, y, argb(154, 162, 176))
            }
            for (y in 18..20) for (x in 4..27) {
                c.set(x, y, argb(72, 78, 90))
            }
            for ((wx, wy) in listOf(9 to 25, 22 to 25)) {
                for (dy in -3..3) for (dx in -3..3) {
                    if (dx * dx + dy * dy <= 10) {
                        c.set(wx + dx, wy + dy, argb(52, 56, 66))
                    }
                }
                c.set(wx, wy, argb(200, 204, 214))
            }
            for (x in 1..30) {
                c.set(x, 29, argb(122, 88, 54))
                c.set(x, 30, argb(96, 68, 42))
            }
        }

        // Building tiles (v1.30.0), procedural fallback: dyed
        // fleece clumps, overlapping roof tiles, framed window,
        // fluted pillar, beam grain + end rings, glowing lantern.
        fun woolTile(id: Int, base: IntArray, hi: IntArray, lo: IntArray) {
            tile(id) { c, r ->
                c.noisy(base[0], base[1], base[2], 10, r)
                repeat(46) {
                    val x = r.nextInt(PTILE - 4)
                    val y = r.nextInt(PTILE - 4)
                    for (dy in 0 until 4) for (dx in 0 until 4) {
                        if ((dx == 0 || dx == 3) &&
                            (dy == 0 || dy == 3)) continue
                        c.set(x + dx, y + dy, argb(hi[0], hi[1], hi[2]))
                    }
                    c.set(x + 1, y + 3, argb(lo[0], lo[1], lo[2]))
                }
            }
        }
        woolTile(
            T_WOOL_RED, intArrayOf(186, 52, 52),
            intArrayOf(214, 84, 84), intArrayOf(140, 36, 36)
        )
        woolTile(
            T_WOOL_BLUE, intArrayOf(58, 86, 186),
            intArrayOf(92, 122, 220), intArrayOf(40, 60, 140)
        )
        woolTile(
            T_WOOL_YELLOW, intArrayOf(232, 186, 52),
            intArrayOf(250, 214, 96), intArrayOf(190, 146, 32)
        )
        woolTile(
            T_WOOL_GREEN, intArrayOf(72, 150, 62),
            intArrayOf(106, 184, 92), intArrayOf(48, 112, 42)
        )
        tile(T_ROOF) { c, r ->
            // Rows of overlapping curved tiles with dark seams.
            c.noisy(122, 74, 82, 8, r)
            for (row in 0 until 4) {
                val y0 = row * 8
                val off = if (row % 2 == 0) 0 else 4
                for (x in 0 until PTILE) {
                    c.set(x, y0 + 7, argb(74, 42, 50))
                    c.set(x, y0, argb(158, 104, 112))
                }
                for (x in off until PTILE step 8) {
                    for (y in y0 until y0 + 8) {
                        c.set(x, y, argb(86, 50, 58))
                    }
                }
            }
            c.speckle(r, 40, argb(170, 120, 124), 2)
        }
        tile(T_WINDOW) { c, r ->
            // Pale glass panes in a warm wood frame with mullions.
            c.noisy(176, 220, 238, 6, r)
            for (i in 0 until PTILE) {
                for (t in 0..3) {
                    c.set(i, t, argb(150, 104, 58))
                    c.set(i, PTILE - 1 - t, argb(122, 82, 44))
                    c.set(t, i, argb(150, 104, 58))
                    c.set(PTILE - 1 - t, i, argb(122, 82, 44))
                }
                c.set(15, i, argb(138, 94, 52))
                c.set(16, i, argb(122, 82, 44))
                c.set(i, 15, argb(138, 94, 52))
                c.set(i, 16, argb(122, 82, 44))
            }
            for (i in 0 until 10) {
                c.set(6 + i, 12 - i / 2, argb(240, 250, 252))
                c.set(20 + i / 2, 26 - i, argb(226, 244, 250))
            }
        }
        tile(T_PILLAR_SIDE) { c, r ->
            // Fluted stone shaft with capital and plinth bands.
            c.noisy(154, 154, 162, 7, r)
            for (x in intArrayOf(4, 11, 18, 25)) {
                for (y in 0 until PTILE) {
                    c.set(x, y, argb(118, 118, 128))
                    c.set(x + 1, y, argb(188, 188, 196))
                }
            }
            for (x in 0 until PTILE) {
                for (t in 0..3) {
                    c.set(x, t, argb(176, 176, 184))
                    c.set(x, PTILE - 1 - t, argb(128, 128, 138))
                }
                c.set(x, 4, argb(104, 104, 114))
                c.set(x, PTILE - 5, argb(104, 104, 114))
            }
        }
        tile(T_PILLAR_TOP) { c, r ->
            c.noisy(166, 166, 174, 7, r)
            for (i in 0 until PTILE) {
                c.set(i, 0, argb(196, 196, 204))
                c.set(i, PTILE - 1, argb(116, 116, 126))
                c.set(0, i, argb(196, 196, 204))
                c.set(PTILE - 1, i, argb(116, 116, 126))
                c.set(i, 5, argb(132, 132, 142))
                c.set(i, PTILE - 6, argb(132, 132, 142))
                c.set(5, i, argb(132, 132, 142))
                c.set(PTILE - 6, i, argb(132, 132, 142))
            }
        }
        tile(T_BEAM_SIDE) { c, r ->
            // Long wood grain along the beam.
            c.noisy(128, 86, 48, 8, r)
            for (y in intArrayOf(3, 9, 15, 21, 27)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(96, 62, 34))
                }
            }
            for (y in intArrayOf(6, 18, 30)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(160, 112, 66))
                }
            }
            c.speckle(r, 30, argb(84, 54, 30), 2)
        }
        tile(T_BEAM_END) { c, r ->
            // Concentric end-grain rings.
            c.noisy(196, 154, 96, 7, r)
            for (y in 0 until PTILE) for (x in 0 until PTILE) {
                val dx = x - 15.5f
                val dy = y - 15.5f
                val d = kotlin.math.sqrt(dx * dx + dy * dy).toInt()
                if (d % 4 == 0) c.set(x, y, argb(150, 108, 62))
                if (d <= 2) c.set(x, y, argb(122, 84, 46))
            }
            for (i in 0 until PTILE) {
                c.set(i, 0, argb(110, 74, 42))
                c.set(i, PTILE - 1, argb(110, 74, 42))
                c.set(0, i, argb(110, 74, 42))
                c.set(PTILE - 1, i, argb(110, 74, 42))
            }
        }
        tile(T_LANTERN) { c, r ->
            // Warm glowing paper body, dark cap/base, rib lines.
            c.noisy(250, 196, 92, 10, r)
            c.speckle(r, 70, argb(255, 228, 150), 3)
            for (x in intArrayOf(5, 12, 19, 26)) {
                for (y in 0 until PTILE) {
                    c.set(x, y, argb(214, 140, 52))
                }
            }
            for (x in 0 until PTILE) {
                for (t in 0..3) {
                    c.set(x, t, argb(84, 56, 36))
                    c.set(x, PTILE - 1 - t, argb(84, 56, 36))
                }
            }
            for (dy in -4..4) for (dx in -4..4) {
                if (dx * dx + dy * dy <= 18) {
                    c.set(16 + dx, 16 + dy, argb(255, 240, 190))
                }
            }
        }

        // Building tiles II (v1.36.0), procedural fallback: woven
        // carpet with border pattern, gate rails, sooty chimney
        // brick, tinted glass with sheen.
        fun carpetTile(id: Int, base: IntArray, hi: IntArray) {
            tile(id) { c, r ->
                c.noisy(base[0], base[1], base[2], 8, r)
                for (i in 0 until PTILE) {
                    for (t in intArrayOf(1, 2, PTILE - 3, PTILE - 2)) {
                        c.set(i, t, argb(hi[0], hi[1], hi[2]))
                        c.set(t, i, argb(hi[0], hi[1], hi[2]))
                    }
                }
                for (dy in -5..5) for (dx in -5..5) {
                    if (kotlin.math.abs(dx) + kotlin.math.abs(dy) == 5) {
                        c.set(
                            16 + dx, 16 + dy,
                            argb(hi[0], hi[1], hi[2])
                        )
                    }
                }
                c.speckle(r, 40, argb(hi[0], hi[1], hi[2]), 2)
            }
        }
        carpetTile(
            T_CARPET_RED, intArrayOf(168, 48, 56),
            intArrayOf(232, 196, 120)
        )
        carpetTile(
            T_CARPET_BLUE, intArrayOf(52, 76, 168),
            intArrayOf(196, 220, 240)
        )
        // Carpet colours (v1.44.0), same woven border pattern.
        carpetTile(
            T_CARPET_YELLOW, intArrayOf(214, 168, 52),
            intArrayOf(150, 96, 40)
        )
        carpetTile(
            T_CARPET_GREEN, intArrayOf(72, 140, 64),
            intArrayOf(226, 238, 190)
        )
        carpetTile(
            T_CARPET_PURPLE, intArrayOf(116, 72, 150),
            intArrayOf(232, 206, 248)
        )
        carpetTile(
            T_CARPET_WHITE, intArrayOf(238, 234, 222),
            intArrayOf(178, 164, 140)
        )
        // Mossy stone brick (v1.46.0), procedural fallback:
        // grey brick courses with green moss creeping over the
        // mortar joints and lower corners.
        tile(T_MOSSY_STONE_BRICK) { c, r ->
            c.noisy(128, 130, 124, 9, r)
            for (row in 0 until 4) {
                val y0 = row * 8
                for (x in 0 until PTILE) {
                    c.set(x, y0, argb(92, 96, 90))
                    c.set(x, y0 + 7, argb(104, 108, 100))
                }
                val off = if (row % 2 == 0) 0 else 8
                for (x in off until PTILE step 16) {
                    for (y in y0 until y0 + 8) {
                        c.set(x, y, argb(92, 96, 90))
                    }
                }
            }
            c.speckle(r, 90, argb(86, 122, 64), 2)
            c.speckle(r, 50, argb(64, 98, 52), 2)
            for (y in 24 until PTILE) for (x in 0 until PTILE) {
                if (r.nextInt(14) < y - 22) {
                    c.set(x, y, argb(74, 110, 58))
                }
            }
        }
        // Blue-pattern stone brick (v1.47.0), procedural
        // fallback: pale grey brick courses with a blue
        // diamond motif painted on each brick.
        tile(T_BLUE_PATTERN_BRICK) { c, r ->
            c.noisy(150, 152, 156, 8, r)
            for (row in 0 until 4) {
                val y0 = row * 8
                for (x in 0 until PTILE) {
                    c.set(x, y0, argb(104, 108, 116))
                    c.set(x, y0 + 7, argb(126, 130, 138))
                }
                val off = if (row % 2 == 0) 0 else 8
                for (x in off until PTILE step 16) {
                    for (y in y0 until y0 + 8) {
                        c.set(x, y, argb(104, 108, 116))
                    }
                }
                // Diamond motif centred on each brick.
                var bx = off + 8
                while (bx < PTILE + 8) {
                    val cx = bx % PTILE
                    val cy = y0 + 4
                    for (d in -2..2) {
                        val w = 2 - kotlin.math.abs(d)
                        for (dx in -w..w) {
                            c.set(
                                (cx + dx + PTILE) % PTILE, cy + d,
                                argb(62, 92, 168)
                            )
                        }
                    }
                    c.set(cx, cy, argb(140, 180, 240))
                    bx += 16
                }
            }
            c.speckle(r, 40, argb(96, 128, 196), 1)
        }
        // Maple stairs (v1.49.0), procedural fallback: warm
        // maple planks with red-brown grain and a pale worn
        // tread band across the middle.
        tile(T_MAPLE_STAIRS) { c, r ->
            c.noisy(168, 92, 58, 8, r)
            for (y in intArrayOf(7, 15, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(128, 62, 38))
                }
            }
            for (i in 0 until 26) {
                val gx = r.nextInt(PTILE - 8)
                val gy = r.nextInt(PTILE)
                for (dx in 0 until 6) {
                    c.set(gx + dx, gy, argb(196, 118, 72))
                }
            }
            for (y in 13..14) for (x in 0 until PTILE) {
                c.set(x, y, argb(222, 158, 104))
            }
            c.speckle(r, 36, argb(148, 52, 36), 1)
        }
        // Display cabinet (v1.51.0), procedural fallback: dark
        // wood frame, two glass doors with pale shelves and a
        // few coloured jars behind the glass.
        tile(T_DISPLAY_CABINET) { c, r ->
            c.noisy(122, 88, 52, 8, r)
            for (y in 3 until PTILE - 3) {
                for (x in 3 until PTILE - 3) {
                    c.set(x, y, argb(168, 216, 222))
                }
            }
            for (x in 3 until PTILE - 3) {
                c.set(x, 12, argb(232, 222, 196))
                c.set(x, 21, argb(232, 222, 196))
            }
            val jars = intArrayOf(
                argb(196, 84, 72), argb(84, 140, 196),
                argb(110, 176, 96), argb(232, 176, 72)
            )
            // Jar scan hoist (v6.282.0): count
            // once, no indices range.
            val jarCount = jars.size
            var i = -1
            while (++i < jarCount) {
                val jx = 6 + i * 6
                for (y in 7..11) for (x in jx until jx + 4) {
                    c.set(x, y, jars[i])
                }
                for (y in 16..20) for (x in jx + 2 until jx + 6) {
                    c.set(x, y, jars[(i + 2) % jars.size])
                }
            }
            for (i in 0 until PTILE) {
                c.set(15, i, argb(96, 64, 34))
                c.set(16, i, argb(96, 64, 34))
                c.set(i, 0, argb(104, 70, 38))
                c.set(i, 1, argb(104, 70, 38))
                c.set(i, PTILE - 2, argb(104, 70, 38))
                c.set(i, PTILE - 1, argb(104, 70, 38))
                c.set(0, i, argb(104, 70, 38))
                c.set(1, i, argb(104, 70, 38))
                c.set(PTILE - 2, i, argb(104, 70, 38))
                c.set(PTILE - 1, i, argb(104, 70, 38))
            }
            for (y in 14..17) {
                c.set(13, y, argb(70, 46, 24))
                c.set(18, y, argb(70, 46, 24))
            }
            c.speckle(r, 24, argb(240, 250, 252), 1)
        }
        // Bluestone stairs (v1.53.0), procedural fallback:
        // blue-grey stone courses with pale worn tread bands
        // and darker mortar joints.
        tile(T_BLUESTONE_STAIRS) { c, r ->
            c.noisy(110, 130, 150, 8, r)
            for (y in intArrayOf(7, 15, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(78, 96, 116))
                }
            }
            for (y in 0 until PTILE) {
                val joint = if ((y / 8) % 2 == 0) 15 else 7
                c.set(joint, y, argb(84, 102, 122))
                c.set(joint + 16, y, argb(84, 102, 122))
            }
            for (y in 13..14) for (x in 0 until PTILE) {
                c.set(x, y, argb(168, 188, 204))
            }
            c.speckle(r, 40, argb(92, 112, 134), 1)
            c.speckle(r, 24, argb(146, 168, 186), 1)
        }
        // Cherry-wood stairs (v1.55.0), procedural fallback:
        // pink-brown planks with dark grain lines and pale
        // petal flecks.
        tile(T_CHERRY_STAIRS) { c, r ->
            c.noisy(196, 138, 122, 8, r)
            for (y in intArrayOf(7, 15, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(150, 96, 84))
                }
            }
            for (i in 0 until 26) {
                val y = r.nextInt(PTILE)
                val x0 = r.nextInt(PTILE - 10)
                for (x in x0 until x0 + 8) {
                    c.set(x, y, argb(168, 110, 96))
                }
            }
            c.speckle(r, 36, argb(244, 198, 206), 1)
            c.speckle(r, 20, argb(226, 160, 168), 1)
        }
        // Stone-brick stairs (v1.57.0), procedural fallback:
        // grey brick courses with staggered joints and pale
        // worn tread bands.
        tile(T_STONE_BRICK_STAIRS) { c, r ->
            c.noisy(138, 138, 146, 8, r)
            for (y in intArrayOf(7, 15, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(96, 96, 104))
                }
            }
            for (y in 0 until PTILE) {
                val joint = if ((y / 8) % 2 == 0) 15 else 7
                c.set(joint, y, argb(104, 104, 112))
                c.set(joint + 16, y, argb(104, 104, 112))
            }
            for (y in 13..14) for (x in 0 until PTILE) {
                c.set(x, y, argb(176, 176, 184))
            }
            c.speckle(r, 40, argb(116, 116, 124), 1)
            c.speckle(r, 24, argb(162, 162, 170), 1)
        }
        // Bamboo stairs (v1.59.0), procedural fallback:
        // green bamboo culm bands with pale node rings and
        // light bamboo-skin stripes.
        tile(T_BAMBOO_STAIRS) { c, r ->
            c.noisy(122, 184, 92, 8, r)
            for (x in intArrayOf(7, 15, 23)) {
                for (y in 0 until PTILE) {
                    c.set(x, y, argb(86, 140, 62))
                }
            }
            for (y in intArrayOf(7, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(196, 222, 150))
                    c.set(x, y + 1, argb(96, 152, 70))
                }
            }
            for (i in 0 until 22) {
                val x = r.nextInt(PTILE)
                val y0 = r.nextInt(PTILE - 8)
                for (y in y0 until y0 + 7) {
                    c.set(x, y, argb(150, 204, 112))
                }
            }
            c.speckle(r, 28, argb(104, 164, 76), 1)
            c.speckle(r, 18, argb(178, 224, 140), 1)
        }
        // Mossy stairs (v1.61.0), procedural fallback:
        // grey brick courses with moss-green patches
        // creeping over the joints.
        tile(T_MOSSY_STAIRS) { c, r ->
            c.noisy(128, 134, 122, 8, r)
            for (y in intArrayOf(7, 15, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(92, 98, 88))
                }
            }
            for (y in 0 until PTILE) {
                val joint = if ((y / 8) % 2 == 0) 15 else 7
                c.set(joint, y, argb(98, 104, 94))
                c.set(joint + 16, y, argb(98, 104, 94))
            }
            for (i in 0 until 30) {
                val x0 = r.nextInt(PTILE - 6)
                val y0 = r.nextInt(PTILE - 4)
                for (y in y0 until y0 + 3) {
                    for (x in x0 until x0 + 5) {
                        c.set(x, y, argb(96, 138, 78))
                    }
                }
            }
            c.speckle(r, 36, argb(110, 116, 104), 1)
            c.speckle(r, 26, argb(128, 166, 96), 1)
        }
        // Blue-pattern stairs (v1.63.0), procedural
        // fallback: grey brick courses with blue-grey
        // fret bands and diamond marks.
        tile(T_BLUE_PATTERN_STAIRS) { c, r ->
            c.noisy(132, 138, 150, 8, r)
            for (y in intArrayOf(7, 15, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(96, 104, 118))
                }
            }
            for (y in 0 until PTILE) {
                val joint = if ((y / 8) % 2 == 0) 15 else 7
                c.set(joint, y, argb(102, 110, 124))
                c.set(joint + 16, y, argb(102, 110, 124))
            }
            for (cx in intArrayOf(8, 24)) {
                for (cy in intArrayOf(4, 12, 20, 28)) {
                    c.set(cx, cy - 2, argb(70, 96, 150))
                    c.set(cx - 1, cy - 1, argb(70, 96, 150))
                    c.set(cx + 1, cy - 1, argb(70, 96, 150))
                    c.set(cx - 2, cy, argb(70, 96, 150))
                    c.set(cx + 2, cy, argb(70, 96, 150))
                    c.set(cx - 1, cy + 1, argb(70, 96, 150))
                    c.set(cx + 1, cy + 1, argb(70, 96, 150))
                    c.set(cx, cy + 2, argb(70, 96, 150))
                    c.set(cx, cy, argb(120, 150, 196))
                }
            }
            c.speckle(r, 36, argb(112, 120, 134), 1)
            c.speckle(r, 20, argb(96, 126, 176), 1)
        }
        // Sandstone stairs (v1.65.0), procedural
        // fallback: warm sand courses with bedding
        // wave lines and carved ticks.
        tile(T_SANDSTONE_STAIRS) { c, r ->
            c.noisy(216, 196, 154, 7, r)
            for (y in intArrayOf(7, 15, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(178, 154, 112))
                }
            }
            for (row in 0 until 4) {
                val y0 = row * 8
                for (x in 0 until PTILE) {
                    val wave = if ((x / 4) % 2 == 0) 3 else 4
                    c.set(x, y0 + wave, argb(196, 170, 124))
                }
                for (cx in intArrayOf(6, 14, 22, 30)) {
                    c.set(cx, y0 + 5, argb(164, 138, 96))
                    c.set(cx, y0 + 6, argb(164, 138, 96))
                }
            }
            c.speckle(r, 36, argb(232, 216, 178), 1)
            c.speckle(r, 20, argb(188, 162, 118), 1)
        }
        // Basalt stairs (v1.67.0), procedural
        // fallback: dark grey columnar jointing with
        // worn tread bands.
        tile(T_BASALT_STAIRS) { c, r ->
            c.noisy(62, 62, 70, 7, r)
            for (x in intArrayOf(3, 11, 19, 27)) {
                for (y in 0 until PTILE) {
                    c.set(x, y, argb(40, 40, 48))
                    c.set(x + 1, y, argb(84, 84, 94))
                }
            }
            for (y in intArrayOf(7, 15, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(48, 48, 56))
                }
            }
            for (x in 0 until PTILE) {
                c.set(x, 13, argb(104, 104, 114))
                c.set(x, 29, argb(96, 96, 106))
            }
            c.speckle(r, 36, argb(90, 90, 100), 1)
            c.speckle(r, 20, argb(34, 34, 42), 1)
        }
        // Wooden awning (v1.69.0), procedural fallback:
        // red/cream vertical canvas stripes with a wavy
        // hem band along the bottom.
        tile(T_AWNING) { c, r ->
            for (x in 0 until PTILE) {
                val stripe = (x / 4) % 2 == 0
                for (y in 0 until PTILE) {
                    c.set(
                        x, y,
                        if (stripe) argb(196, 82, 66)
                        else argb(240, 228, 202)
                    )
                }
            }
            for (x in 0 until PTILE) {
                val wave = if ((x / 4) % 2 == 0) 26 else 27
                for (y in wave until PTILE) {
                    c.set(x, y, argb(168, 64, 52))
                }
                c.set(x, 24, argb(150, 104, 62))
                c.set(x, 25, argb(150, 104, 62))
            }
            c.speckle(r, 30, argb(220, 150, 128), 1)
            c.speckle(r, 18, argb(140, 52, 44), 1)
        }
        // Stone balustrade (v1.71.0), procedural fallback:
        // pale stone with baluster silhouettes between two
        // horizontal rails.
        tile(T_BALUSTRADE) { c, r ->
            c.noisy(184, 184, 192, 7, r)
            for (y in intArrayOf(2, 3, 4, 26, 27, 28)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(140, 140, 150))
                }
            }
            for (bx in intArrayOf(6, 14, 22)) {
                for (y in 5 until 26) {
                    val w = if ((y >= 12 && y <= 18)) 2 else 1
                    for (x in bx - w..bx + w) {
                        c.set(x, y, argb(214, 214, 220))
                    }
                    c.set(bx - w, y, argb(120, 120, 130))
                }
            }
            c.speckle(r, 26, argb(226, 226, 232), 1)
            c.speckle(r, 18, argb(110, 110, 120), 1)
        }
        // Wooden arch bridge deck (v1.78.0), procedural
        // fallback: warm deck planks with cross battens
        // and dark edge beams.
        tile(T_ARCH_DECK) { c, r ->
            c.noisy(176, 127, 69, 8, r)
            for (y in intArrayOf(5, 13, 21)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(128, 88, 44))
                    c.set(x, y + 1, argb(206, 158, 96))
                }
            }
            for (x in intArrayOf(0, 1, PTILE - 2, PTILE - 1)) {
                for (y in 0 until PTILE) {
                    c.set(x, y, argb(104, 70, 36))
                }
            }
            for (cx in intArrayOf(8, 24)) {
                for (cy in intArrayOf(8, 16, 24)) {
                    c.set(cx, cy, argb(84, 56, 30))
                }
            }
            c.speckle(r, 26, argb(222, 178, 116), 1)
            c.speckle(r, 18, argb(116, 78, 40), 1)
        }
        tile(T_FENCE_GATE) { c, r ->
            c.noisy(196, 154, 92, 8, r)
            for (y in intArrayOf(6, 7, 22, 23)) {
                for (x in 0 until PTILE) {
                    c.set(x, y, argb(150, 112, 62))
                }
            }
            for (x in intArrayOf(2, 3, PTILE - 4, PTILE - 3)) {
                for (y in 0 until PTILE) {
                    c.set(x, y, argb(132, 96, 54))
                }
            }
            for (i in 0 until 20) {
                c.set(6 + i, 20 - i / 2, argb(160, 118, 66))
                c.set(6 + i, 21 - i / 2, argb(160, 118, 66))
            }
        }
        tile(T_CHIMNEY_BRICK) { c, r ->
            c.noisy(138, 74, 58, 9, r)
            for (row in 0 until 4) {
                val y0 = row * 8
                for (x in 0 until PTILE) {
                    c.set(x, y0, argb(96, 82, 76))
                    c.set(x, y0 + 7, argb(84, 44, 36))
                }
                val off = if (row % 2 == 0) 0 else 8
                for (x in off until PTILE step 16) {
                    for (y in y0 until y0 + 8) {
                        c.set(x, y, argb(96, 82, 76))
                    }
                }
            }
            // Soot darkening toward the top.
            for (y in 0 until 10) for (x in 0 until PTILE) {
                if (r.nextInt(10) > y) {
                    c.set(x, y, argb(58, 50, 48))
                }
            }
        }
        fun glassTile(id: Int, base: IntArray, hi: IntArray) {
            tile(id) { c, r ->
                c.noisy(base[0], base[1], base[2], 6, r)
                for (i in 0 until 12) {
                    c.set(5 + i, 13 - i / 2, argb(hi[0], hi[1], hi[2]))
                    c.set(
                        18 + i / 2, 27 - i,
                        argb(hi[0], hi[1], hi[2])
                    )
                }
                for (i in 0 until PTILE) {
                    c.set(i, 0, argb(hi[0], hi[1], hi[2]))
                    c.set(i, PTILE - 1, argb(hi[0], hi[1], hi[2]))
                    c.set(0, i, argb(hi[0], hi[1], hi[2]))
                    c.set(PTILE - 1, i, argb(hi[0], hi[1], hi[2]))
                }
            }
        }
        glassTile(
            T_GLASS_CYAN, intArrayOf(122, 216, 232),
            intArrayOf(220, 250, 252)
        )
        glassTile(
            T_GLASS_PINK, intArrayOf(242, 168, 200),
            intArrayOf(255, 230, 242)
        )

        // Building tiles III (v1.38.0), procedural fallback:
        // bookshelf spines, framed hill painting, flower pot.
        tile(T_BOOKSHELF) { c, r ->
            c.noisy(122, 82, 48, 8, r)
            val spine = arrayOf(
                intArrayOf(168, 52, 52), intArrayOf(52, 92, 168),
                intArrayOf(62, 140, 74), intArrayOf(196, 150, 52),
                intArrayOf(128, 74, 150), intArrayOf(210, 196, 170)
            )
            for (shelf in 0 until 3) {
                val y0 = 2 + shelf * 10
                var x = 2
                var i = shelf * 3
                while (x < PTILE - 4) {
                    val w = 2 + (i * 7) % 3
                    val col = spine[i % spine.size]
                    for (yy in y0 until y0 + 7) {
                        for (xx in x until minOf(x + w, PTILE - 2)) {
                            c.set(xx, yy, argb(col[0], col[1], col[2]))
                        }
                    }
                    c.set(x, y0 + 1, argb(240, 226, 190))
                    x += w + 1
                    i++
                }
                for (xx in 0 until PTILE) {
                    c.set(xx, y0 + 7, argb(92, 60, 34))
                    c.set(xx, y0 + 8, argb(140, 98, 58))
                }
            }
        }
        tile(T_FRAME) { c, r ->
            c.noisy(196, 168, 106, 7, r)
            for (y in 4 until PTILE - 4) for (x in 4 until PTILE - 4) {
                c.set(x, y, argb(168, 206, 226))
            }
            for (y in 0 until PTILE) for (x in 0 until PTILE) {
                val hill = y > PTILE - 8 - (x * 8) / PTILE
                if (hill && x >= 4 && x < PTILE - 4 &&
                    y >= 4 && y < PTILE - 4
                ) {
                    c.set(x, y, argb(86, 148, 78))
                }
            }
            for (dy in -3..3) for (dx in -3..3) {
                if (dx * dx + dy * dy <= 10) {
                    c.set(22 + dx, 10 + dy, argb(248, 208, 84))
                }
            }
            for (i in 0 until PTILE) {
                for (t in intArrayOf(0, 1, 2, PTILE - 3, PTILE - 2,
                    PTILE - 1)) {
                    c.set(i, t, argb(150, 112, 62))
                    c.set(t, i, argb(150, 112, 62))
                }
            }
        }
        tile(T_FLOWER_POT) { c, r ->
            c.noisy(184, 90, 58, 8, r)
            for (y in 0 until 14) for (x in 0 until PTILE) {
                c.set(x, y, argb(96, 148, 72))
            }
            for (dy in -4..4) for (dx in -4..4) {
                if (kotlin.math.abs(dx) + kotlin.math.abs(dy) <= 5) {
                    c.set(16 + dx, 7 + dy, argb(232, 92, 120))
                }
            }
            c.set(16, 7, argb(250, 220, 110))
            for (x in 0 until PTILE) {
                c.set(x, 14, argb(140, 62, 40))
                c.set(x, 15, argb(204, 112, 74))
                c.set(x, PTILE - 2, argb(140, 62, 40))
            }
            c.speckle(r, 36, argb(150, 70, 46), 2)
        }

        // Building tiles IV (v1.40.0), procedural fallback:
        // table top with cloth edge, chair, bench planks.
        tile(T_TABLE) { c, r ->
            c.noisy(168, 116, 62, 8, r)
            for (y in 0 until PTILE step 8) {
                for (x in 0 until PTILE) c.set(x, y, argb(128, 84, 42))
            }
            for (i in 0 until PTILE) {
                c.set(i, 0, argb(196, 58, 58))
                c.set(i, 1, argb(196, 58, 58))
                c.set(i, PTILE - 1, argb(196, 58, 58))
                c.set(i, PTILE - 2, argb(196, 58, 58))
                c.set(0, i, argb(196, 58, 58))
                c.set(1, i, argb(196, 58, 58))
                c.set(PTILE - 1, i, argb(196, 58, 58))
                c.set(PTILE - 2, i, argb(196, 58, 58))
            }
        }
        tile(T_CHAIR) { c, r ->
            c.noisy(150, 104, 58, 8, r)
            for (x in 0 until PTILE step 8) {
                for (y in 0 until PTILE) c.set(x, y, argb(112, 74, 38))
            }
            for (y in 10..13) for (x in 0 until PTILE) {
                c.set(x, y, argb(196, 150, 92))
            }
            for (y in 22..25) for (x in 0 until PTILE) {
                c.set(x, y, argb(196, 150, 92))
            }
        }
        tile(T_BENCH) { c, r ->
            c.noisy(176, 130, 74, 8, r)
            for (y in 0 until PTILE step 10) {
                for (x in 0 until PTILE) c.set(x, y, argb(132, 92, 48))
            }
            c.speckle(r, 30, argb(120, 82, 44), 2)
        }

        // Building tiles V (v1.42.0), procedural fallback:
        // cabinet doors, mossy wall, brick wall, log rings.
        tile(T_CABINET) { c, r ->
            c.noisy(150, 104, 58, 8, r)
            for (i in 0 until PTILE) {
                c.set(15, i, argb(96, 62, 32))
                c.set(16, i, argb(96, 62, 32))
                c.set(i, 0, argb(112, 74, 38))
                c.set(i, PTILE - 1, argb(112, 74, 38))
                c.set(0, i, argb(112, 74, 38))
                c.set(PTILE - 1, i, argb(112, 74, 38))
            }
            for (y in 13..18) {
                c.set(12, y, argb(70, 46, 24))
                c.set(19, y, argb(70, 46, 24))
            }
        }
        tile(T_MOSSY_WALL) { c, r ->
            c.noisy(128, 130, 124, 9, r)
            for (y in 0 until PTILE step 8) {
                for (x in 0 until PTILE) c.set(x, y, argb(96, 98, 92))
            }
            c.speckle(r, 90, argb(86, 138, 66), 3)
            c.speckle(r, 40, argb(58, 104, 48), 2)
        }
        tile(T_BRICK_WALL) { c, r ->
            c.noisy(158, 76, 56, 9, r)
            for (y in 0 until PTILE step 8) {
                for (x in 0 until PTILE) c.set(x, y, argb(196, 178, 160))
            }
            for (row in 0 until 4) {
                val off = if (row % 2 == 0) 0 else 8
                for (y in row * 8 until row * 8 + 8) {
                    c.set((off + 15) % PTILE, y, argb(196, 178, 160))
                }
            }
        }
        tile(T_LOG_STAIRS) { c, r ->
            c.noisy(176, 140, 92, 8, r)
            for (ring in intArrayOf(14, 10, 6, 3)) {
                for (i in 0 until PTILE) {
                    val d = kotlin.math.max(
                        kotlin.math.abs(i - 16), ring
                    )
                    if (d == ring) {
                        c.set(i, 16 - ring, argb(122, 88, 50))
                        c.set(i, 16 + ring, argb(122, 88, 50))
                        c.set(16 - ring, i, argb(122, 88, 50))
                        c.set(16 + ring, i, argb(122, 88, 50))
                    }
                }
            }
            for (i in 0 until PTILE) {
                c.set(i, 0, argb(107, 74, 38))
                c.set(i, PTILE - 1, argb(107, 74, 38))
                c.set(0, i, argb(107, 74, 38))
                c.set(PTILE - 1, i, argb(107, 74, 38))
            }
        }

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(px, 0, w, 0, 0, w, h)
        return bmp
    }
}
