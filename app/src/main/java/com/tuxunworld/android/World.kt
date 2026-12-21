package com.tuxunworld.android

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReferenceArray
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Block ids (v1.47.0): plain Int values end to end — constants,
 * get/set, rule tables and every subsystem predicate. Step one
 * (v1.46.0) retired the signed-byte face; step two widens the
 * storage itself to Short per cell (chunk sections, flat
 * snapshots, the native mesher's uint16_t), so new ids run
 * from 256 up to [MAX_ID]. Ids 251..255 stay unused so the new
 * range starts clean at 256. Writes outside 0..[MAX_ID] are
 * dropped instead of truncating. Saves stay TW2 (one byte per
 * edit, readable by old versions) unless an edit exceeds 255,
 * in which case they widen to TW3 (two bytes per edit).
 * All artwork is generated procedurally in [Textures].
 */
object Blocks {
    /** Highest storable block id (Short storage, v1.47.0). */
    const val MAX_ID = 1023
    const val AIR = 0
    const val GRASS = 1
    const val DIRT = 2
    const val STONE = 3
    const val SAND = 4
    const val LOG = 5
    const val LEAVES = 6
    const val PLANKS = 7
    const val GLASS = 8
    const val BRICK = 9
    const val WATER = 10
    const val COAL = 11
    const val CRYSTAL = 12
    const val BEDROCK = 13
    const val GRAVEL = 14
    const val SNOW = 15
    const val STONE_BRICK = 16
    const val GOLD = 17
    const val WORKBENCH = 18
    const val CACTUS = 19
    const val SANDSTONE = 20
    const val ICE = 21
    const val BED = 22
    const val JUNGLE_GRASS = 23
    const val BERRY_BUSH = 24
    const val WOOL = 25
    const val STAIRS = 26
    const val SLAB = 27
    const val FENCE = 28
    const val DOOR_CLOSED = 29
    const val DOOR_OPEN = 30
    const val TORCH = 31
    // Orientation variants (v1.6.0): facing is encoded in the block id so
    // it rides along in chunk edits; old saves keep the base id = south.
    // Facing turns: 0=south(+z) 1=east(+x) 2=north(-z) 3=west(-x).
    const val STAIRS_E = 32
    const val STAIRS_N = 33
    const val STAIRS_W = 34
    const val STONE_STAIRS = 35
    const val STONE_STAIRS_E = 36
    const val STONE_STAIRS_N = 37
    const val STONE_STAIRS_W = 38
    const val STONE_SLAB = 39
    const val STONE_WALL = 40
    const val DOOR_CLOSED_E = 41
    const val DOOR_CLOSED_N = 42
    const val DOOR_CLOSED_W = 43
    const val DOOR_OPEN_E = 44
    const val DOOR_OPEN_N = 45
    const val DOOR_OPEN_W = 46
    const val DOOR_TOP_CLOSED = 47
    const val DOOR_TOP_CLOSED_E = 48
    const val DOOR_TOP_CLOSED_N = 49
    const val DOOR_TOP_CLOSED_W = 50
    const val DOOR_TOP_OPEN = 51
    const val DOOR_TOP_OPEN_E = 52
    const val DOOR_TOP_OPEN_N = 53
    const val DOOR_TOP_OPEN_W = 54
    // Village structures (v1.7.0).
    const val CHEST = 55
    const val CHEST_EMPTY = 56
    const val CAMPFIRE = 57
    // Farming (v1.8.0): growth stage is encoded in the block id so crops
    // ride along in chunk edits and old saves need no migration.
    const val FARMLAND_DRY = 58
    const val FARMLAND_WET = 59
    const val BERRY_CROP_1 = 60
    const val BERRY_CROP_2 = 61
    const val BERRY_CROP_3 = 62
    const val WHEAT_CROP_1 = 63
    const val WHEAT_CROP_2 = 64
    const val WHEAT_CROP_3 = 65
    // Fishing + iron (v1.12.0).
    const val IRON_ORE = 66
    // Tree variety + ground cover (v1.13.0, generator v4).
    const val LEAVES_DARK = 67
    const val LEAVES_LIGHT = 68
    const val FLOWER = 69
    const val GRASS_TUFT = 70
    // Ecology details (v1.15.0, generator v5).
    const val MUSHROOM_RED = 71
    const val MUSHROOM_BROWN = 72
    const val FLOWER_YELLOW = 73
    const val FLOWER_BLUE = 74
    const val DEAD_BUSH = 75
    const val REED = 76
    // Two-block bed (v1.17.0): foot 77..80, head 81..84, index is
    // facing (0 south, 1 east, 2 north, 3 west). The old one-block
    // BED id stays valid in old saves.
    const val BED_FOOT = 77
    const val BED_HEAD = 81
    // Waterfall curtain (v1.18.0, generator v7): translucent falling
    // water sheet on a cliff face. Not solid, not a bag item.
    const val WATERFALL = 85
    // Enchanting table (v1.19.0): placeable, opens the enchant panel.
    const val ENCHANT_TABLE = 86
    // Star-sand dimension (v1.20.0): two-block portal gate plus the
    // dimension's own terrain blocks. The gate top is a variant.
    const val STAR_GATE = 87
    const val STAR_GATE_TOP = 88
    const val STAR_SAND = 89
    const val EMBER_ROCK = 90
    const val EMBER_ORE = 91
    const val LAVA = 92
    const val EMBER_BLOCK = 93
    // Star-glow signal contraptions (v1.23.0): off/on state pairs.
    const val SIGNAL_WIRE = 94
    const val SIGNAL_WIRE_ON = 95
    const val SIGNAL_LEVER = 96
    const val SIGNAL_LEVER_ON = 97
    const val SIGNAL_PLATE = 98
    const val SIGNAL_PLATE_ON = 99
    const val SIGNAL_LAMP = 100
    const val SIGNAL_LAMP_ON = 101
    // Rainforest (v1.24.0, generator v8). Ids 122+ because item
    // ids occupy 101..121; block ids must not collide in the bag.
    const val VINE = 122
    const val RAIN_GRASS = 123
    const val BIG_LEAF = 124
    const val RAIN_FLOWER = 125
    // Flowing water levels 1..7 (v1.24.0). Terrain-only ids in the
    // item range: never bag items (see VARIANTS), dig/place treat
    // them as water, drops yield a source water item.
    const val FLOW_WATER_1 = 106
    const val FLOW_WATER_7 = 112
    // Fifteen-ecosystem batch (v1.25.0, generator v9). The last
    // two bag-safe ids go to the most iconic placeable blocks;
    // the rest are terrain-only ids in the item range (VARIANTS,
    // drops mapped to existing items in baseItem).
    const val CHERRY_LEAVES = 126
    const val BAMBOO = 127
    const val CORAL_PINK = 113
    const val CORAL_ORANGE = 114
    const val STALACTITE = 115
    const val MAPLE_LEAVES = 116
    const val MANGROVE_ROOT = 117
    const val BASALT = 118
    const val SNOW_LAYER = 119
    const val MUSHROOM_CAP = 120
    const val MYCELIUM = 121
    // Giant ground pattern (v1.86.0): carved obsidian band.
    const val OBSIDIAN = 309
    // Flowing lava levels 1..3 + cobblestone (v3.7.0 fluid
    // engine): terrain-only flow ids like flowing water;
    // cobblestone is what flowing lava becomes in water.
    const val FLOW_LAVA_1 = 310
    const val FLOW_LAVA_3 = 312
    const val COBBLESTONE = 313
    // Ecology big version (v5.6.0, generator v28):
    // glowing understory plants, tree sapling and
    // stump. Terrain variants (not bag items); drops
    // map to existing items in baseItem.
    const val GLOW_BLOOM = 314
    const val GLOW_MUSHROOM = 315
    const val TREE_SAPLING = 316
    const val STUMP = 317
    // Ore expansion (v6.3.0, generator v35): five
    // depth-layered ores, original names. Bag items
    // (not VARIANTS) so the creative catalog lists
    // them; drops yield the ore block itself.
    const val COPPER_ORE = 318
    const val AZURE_ORE = 319
    const val STARLIGHT_ORE = 320
    const val JADE_ORE = 321
    const val YAO_DIAMOND_ORE = 322
    // Trunk materials (v6.9.0, generator v37):
    // five family trunks, bag items, drops self.
    const val PINE_LOG = 323
    const val CHERRY_LOG = 324
    const val MANGROVE_LOG = 325
    const val PALM_LOG = 326
    const val DEAD_LOG = 327
    // Template model blocks (v6.10.0): never in the
    // bag / crafting / creative catalog (VARIANTS).
    // Kept after the town-template delist (v6.11.0) so
    // old saves' edits still render; nothing
    // generates them any more.
    const val MODEL_FIRST = 328
    const val HOME_FACADE = 328
    const val SHOP_FACADE = 329
    const val SCHOOL_FACADE = 330
    const val HOSPITAL_FACADE = 331
    const val GOV_FACADE = 332
    const val ROOF_FLAT = 333
    const val ROOF_SLOPE = 334
    const val SIGN_BLOCK = 335
    const val BALCONY = 336
    const val EAVE = 337
    const val AC_UNIT = 338
    const val ROLLER_DOOR = 339
    const val GLASS_WALL = 340
    const val ASPHALT = 341
    const val CENTER_YELLOW = 342
    const val LANE_WHITE = 343
    const val ZEBRA = 344
    const val CURB = 345
    const val SIDEWALK = 346
    const val GUARDRAIL = 347
    const val MEDIAN = 348
    const val BRIDGE_DECK = 349
    const val INTERSECTION = 350
    const val PARAPET = 351
    const val LAMP_POST = 352
    const val STREET_TREE = 353
    const val EMBANKMENT = 354
    const val FIELD_CROP = 355
    const val PLAZA_TILE = 356
    const val PARKING = 357
    const val MODEL_LAST = 357
    // Surface attachment blocks (v6.145.0, gen v42):
    // stone/dirt/sand templates with moss, shell,
    // mushroom or twigs painted on. Drops: mossy
    // stone -> stone, shell sand -> itself,
    // mushroom dirt -> dirt, twig dirt -> stick.
    const val MOSS_STONE = 358
    const val SHELL_SAND = 359
    const val MUSHROOM_DIRT = 360
    const val TWIG_DIRT = 361
    // Biome signature plants (v6.148.0, gen v44):
    // plains clover, desert bloom, snowdrop and
    // canyon agave. Ground cover, drops self.
    const val CLOVER_PATCH = 362
    const val DESERT_BLOOM = 363
    const val SNOWDROP = 364
    const val CANYON_AGAVE = 365

    inline fun isStarGate(b: Int): Boolean = b == STAR_GATE || b == STAR_GATE_TOP

    /** Non-solid ground-cover decorations (flowers, mushrooms, reeds). */
    inline fun isGroundCover(b: Int): Boolean =
        // Bounds hoist (v6.336.0): direct comparisons.
        b == FLOWER || b == GRASS_TUFT ||
            (b >= MUSHROOM_RED && b <= REED) ||
            b == VINE || b == BIG_LEAF || b == RAIN_FLOWER ||
            b == BAMBOO || b == CORAL_PINK || b == CORAL_ORANGE ||
            b == STALACTITE || b == SNOW_LAYER ||
            b == GLOW_BLOOM || b == GLOW_MUSHROOM ||
            b == TREE_SAPLING ||
            (b >= CLOVER_PATCH && b <= CANYON_AGAVE)

    val NAMES = mapOf<Int, String>(
        GRASS to "草方块", DIRT to "泥土", STONE to "石头", SAND to "沙子",
        LOG to "原木", LEAVES to "树叶", PLANKS to "木板", GLASS to "玻璃",
        BRICK to "砖块", WATER to "水", COAL to "煤矿石", CRYSTAL to "水晶矿石",
        BEDROCK to "基岩", GRAVEL to "沙砾", SNOW to "雪块",
        STONE_BRICK to "石砖", GOLD to "金矿石", WORKBENCH to "工作台",
        CACTUS to "仙人掌", SANDSTONE to "砂岩", ICE to "冰块", BED to "床",
        JUNGLE_GRASS to "丛林草", BERRY_BUSH to "浆果丛", WOOL to "羊毛",
        STAIRS to "木楼梯", SLAB to "木半砖", FENCE to "木栅栏",
        DOOR_CLOSED to "木门", DOOR_OPEN to "木门", TORCH to "火把",
        STAIRS_E to "木楼梯", STAIRS_N to "木楼梯", STAIRS_W to "木楼梯",
        STONE_STAIRS to "石楼梯", STONE_STAIRS_E to "石楼梯",
        STONE_STAIRS_N to "石楼梯", STONE_STAIRS_W to "石楼梯",
        STONE_SLAB to "石半砖", STONE_WALL to "石墙",
        DOOR_CLOSED_E to "木门", DOOR_CLOSED_N to "木门",
        DOOR_CLOSED_W to "木门", DOOR_OPEN_E to "木门",
        DOOR_OPEN_N to "木门", DOOR_OPEN_W to "木门",
        DOOR_TOP_CLOSED to "木门", DOOR_TOP_CLOSED_E to "木门",
        DOOR_TOP_CLOSED_N to "木门", DOOR_TOP_CLOSED_W to "木门",
        DOOR_TOP_OPEN to "木门", DOOR_TOP_OPEN_E to "木门",
        DOOR_TOP_OPEN_N to "木门", DOOR_TOP_OPEN_W to "木门",
        CHEST to "宝箱", CHEST_EMPTY to "宝箱", CAMPFIRE to "篝火",
        FARMLAND_DRY to "耕地", FARMLAND_WET to "湿润耕地",
        BERRY_CROP_1 to "浆果幼苗", BERRY_CROP_2 to "浆果苗",
        BERRY_CROP_3 to "成熟浆果",
        WHEAT_CROP_1 to "小麦幼苗", WHEAT_CROP_2 to "小麦苗",
        WHEAT_CROP_3 to "成熟小麦",
        IRON_ORE to "铁矿石",
        LEAVES_DARK to "深绿树叶", LEAVES_LIGHT to "浅绿树叶",
        FLOWER to "小花", GRASS_TUFT to "草丛",
        MUSHROOM_RED to "红蘑菇", MUSHROOM_BROWN to "棕蘑菇",
        FLOWER_YELLOW to "黄花", FLOWER_BLUE to "蓝花",
        DEAD_BUSH to "枯灌木", REED to "芦苇",
        BED_FOOT to "床", (BED_FOOT + 1) to "床",
        (BED_FOOT + 2) to "床", (BED_FOOT + 3) to "床",
        BED_HEAD to "床", (BED_HEAD + 1) to "床",
        (BED_HEAD + 2) to "床", (BED_HEAD + 3) to "床",
        WATERFALL to "瀑布水帘", ENCHANT_TABLE to "附魔台",
        STAR_GATE to "星门", STAR_GATE_TOP to "星门",
        STAR_SAND to "星砂", EMBER_ROCK to "熔纹岩",
        EMBER_ORE to "熔晶矿石", LAVA to "熔岩", EMBER_BLOCK to "熔晶块",
        SIGNAL_WIRE to "星辉线", SIGNAL_WIRE_ON to "星辉线",
        SIGNAL_LEVER to "星辉开关", SIGNAL_LEVER_ON to "星辉开关",
        SIGNAL_PLATE to "星辉压力板", SIGNAL_PLATE_ON to "星辉压力板",
        SIGNAL_LAMP to "星辉灯", SIGNAL_LAMP_ON to "星辉灯",
        VINE to "藤蔓", RAIN_GRASS to "雨林草", BIG_LEAF to "大叶植物",
        RAIN_FLOWER to "雨林花",
        FLOW_WATER_1 to "流动水", (FLOW_WATER_1 + 1) to "流动水",
        (FLOW_WATER_1 + 2) to "流动水",
        (FLOW_WATER_1 + 3) to "流动水",
        (FLOW_WATER_1 + 4) to "流动水",
        (FLOW_WATER_1 + 5) to "流动水",
        FLOW_WATER_7 to "流动水",
        CHERRY_LEAVES to "樱花叶", BAMBOO to "竹子",
        CORAL_PINK to "粉珊瑚", CORAL_ORANGE to "橙珊瑚",
        STALACTITE to "钟乳石", MAPLE_LEAVES to "枫叶",
        MANGROVE_ROOT to "红树根", BASALT to "玄武岩",
        SNOW_LAYER to "积雪", MUSHROOM_CAP to "菌盖",
        MYCELIUM to "菌丝土", OBSIDIAN to "黑曜石",
        FLOW_LAVA_1 to "流动熔岩", (FLOW_LAVA_1 + 1) to "流动熔岩",
        FLOW_LAVA_3 to "流动熔岩", COBBLESTONE to "圆石",
        GLOW_BLOOM to "荧光花", GLOW_MUSHROOM to "荧光菇",
        TREE_SAPLING to "树苗", STUMP to "树桩",
        COPPER_ORE to "铜矿石", AZURE_ORE to "蓝晶矿石",
        STARLIGHT_ORE to "星辉矿石", JADE_ORE to "翠玉矿石",
        YAO_DIAMOND_ORE to "曜钻矿石",
        PINE_LOG to "松木原木", CHERRY_LOG to "樱花原木",
        MANGROVE_LOG to "红树原木", PALM_LOG to "棕榈原木",
        DEAD_LOG to "枯木原木",
        HOME_FACADE to "民居立面", SHOP_FACADE to "商铺立面",
        SCHOOL_FACADE to "学校立面", HOSPITAL_FACADE to "医院立面",
        GOV_FACADE to "政务立面", ROOF_FLAT to "平屋顶",
        ROOF_SLOPE to "坡屋顶", SIGN_BLOCK to "招牌",
        BALCONY to "阳台", EAVE to "屋檐", AC_UNIT to "空调外机",
        ROLLER_DOOR to "卷帘门", GLASS_WALL to "玻璃幕墙",
        ASPHALT to "柏油路", CENTER_YELLOW to "中心黄线",
        LANE_WHITE to "车道白线", ZEBRA to "斑马线",
        CURB to "路缘石", SIDEWALK to "人行道砖",
        GUARDRAIL to "高速护栏", MEDIAN to "隔离带",
        BRIDGE_DECK to "桥面", INTERSECTION to "路口标线",
        PARAPET to "女儿墙", LAMP_POST to "路灯",
        STREET_TREE to "行道树", EMBANKMENT to "河岸堤坝",
        FIELD_CROP to "田地", PLAZA_TILE to "广场砖",
        PARKING to "停车位",
        MOSS_STONE to "苔藓石", SHELL_SAND to "贝壳沙",
        MUSHROOM_DIRT to "蘑菇土", TWIG_DIRT to "树枝土",
        CLOVER_PATCH to "三叶草丛", DESERT_BLOOM to "沙漠花",
        SNOWDROP to "雪滴花", CANYON_AGAVE to "峡谷龙舌兰"
    ) + Piston.allIds().associateWith { Piston.nameOf(it) } +
        Rail.allIds().associateWith { Rail.nameOf(it) } +
        Building.allIds().associateWith { Building.nameOf(it) }

    /** Orientation/state variants that are not separate bag items. */
    private val VARIANTS = setOf(
        STAIRS_E, STAIRS_N, STAIRS_W,
        STONE_STAIRS_E, STONE_STAIRS_N, STONE_STAIRS_W,
        DOOR_OPEN, DOOR_CLOSED_E, DOOR_CLOSED_N, DOOR_CLOSED_W,
        DOOR_OPEN_E, DOOR_OPEN_N, DOOR_OPEN_W,
        DOOR_TOP_CLOSED, DOOR_TOP_CLOSED_E, DOOR_TOP_CLOSED_N,
        DOOR_TOP_CLOSED_W, DOOR_TOP_OPEN, DOOR_TOP_OPEN_E,
        DOOR_TOP_OPEN_N, DOOR_TOP_OPEN_W,
        CHEST_EMPTY, CAMPFIRE,
        FARMLAND_DRY, FARMLAND_WET,
        BERRY_CROP_1, BERRY_CROP_2, BERRY_CROP_3,
        WHEAT_CROP_1, WHEAT_CROP_2, WHEAT_CROP_3,
        BED_FOOT, (BED_FOOT + 1), (BED_FOOT + 2),
        (BED_FOOT + 3), BED_HEAD, (BED_HEAD + 1),
        (BED_HEAD + 2), (BED_HEAD + 3),
        WATERFALL, STAR_GATE_TOP, LAVA,
        FLOW_WATER_1, (FLOW_WATER_1 + 1),
        (FLOW_WATER_1 + 2), (FLOW_WATER_1 + 3),
        (FLOW_WATER_1 + 4), (FLOW_WATER_1 + 5),
        FLOW_WATER_7,
        SIGNAL_WIRE_ON, SIGNAL_LEVER_ON, SIGNAL_PLATE_ON, SIGNAL_LAMP_ON,
        CORAL_PINK, CORAL_ORANGE, STALACTITE, MAPLE_LEAVES,
        MANGROVE_ROOT, BASALT, SNOW_LAYER, MUSHROOM_CAP, MYCELIUM,
        FLOW_LAVA_1, (FLOW_LAVA_1 + 1), FLOW_LAVA_3,
        GLOW_BLOOM, GLOW_MUSHROOM, TREE_SAPLING, STUMP,
        HOME_FACADE, SHOP_FACADE, SCHOOL_FACADE,
        HOSPITAL_FACADE, GOV_FACADE, ROOF_FLAT, ROOF_SLOPE,
        SIGN_BLOCK, BALCONY, EAVE, AC_UNIT, ROLLER_DOOR,
        GLASS_WALL, ASPHALT, CENTER_YELLOW, LANE_WHITE,
        ZEBRA, CURB, SIDEWALK, GUARDRAIL, MEDIAN,
        BRIDGE_DECK, INTERSECTION, PARAPET, LAMP_POST,
        STREET_TREE, EMBANKMENT, FIELD_CROP, PLAZA_TILE,
        PARKING
    ) + Piston.allIds().toSet() + Rail.allIds().toSet() +
        Building.allIds().toSet()

    /** Blocks shown in the bag (open door is a state, not an item). */
    val PLACEABLE: List<Int> =
        NAMES.keys.filter { it !in VARIANTS }.map { it.toInt() }.sorted()

    // Placeable lookup (v6.360.0): BooleanArray table
    // instead of linear List scan + boxing per check.
    private val PLACEABLE_TABLE: BooleanArray =
        BooleanArray((PLACEABLE.maxOrNull() ?: 0) + 1).also { tab ->
            for (id in PLACEABLE) tab[id] = true
        }

    fun isPlaceable(item: Int): Boolean =
        item >= 0 && item < PLACEABLE_TABLE.size &&
            PLACEABLE_TABLE[item]

    // Bounds hoist (v6.342.0): direct comparisons.
    inline fun isStairs(b: Int): Boolean = b == STAIRS || (b >= STAIRS_E && b <= STAIRS_W) ||
        (b >= STONE_STAIRS && b <= STONE_STAIRS_W) || Building.isBuildingStairs(b)

    inline fun isDoor(b: Int): Boolean = (b >= DOOR_CLOSED && b <= DOOR_OPEN) ||
        (b >= DOOR_CLOSED_E && b <= DOOR_TOP_OPEN_W)

    inline fun isDoorOpen(b: Int): Boolean = b == DOOR_OPEN ||
        (b >= DOOR_OPEN_E && b <= DOOR_OPEN_W) || (b >= DOOR_TOP_OPEN && b <= DOOR_TOP_OPEN_W)

    inline fun isDoorTop(b: Int): Boolean = b >= DOOR_TOP_CLOSED && b <= DOOR_TOP_OPEN_W

    /** Any bed block: old one-block bed or two-block halves. */
    inline fun isBed(b: Int): Boolean =
        b == BED || (b >= BED_FOOT && b <= BED_HEAD + 3)

    inline fun isBedHead(b: Int): Boolean = b >= BED_HEAD && b <= BED_HEAD + 3

    inline fun isBedFoot(b: Int): Boolean = b >= BED_FOOT && b <= BED_FOOT + 3

    /** Facing 0..3 of a two-block bed half (0 for the old bed). */
    inline fun bedFacing(b: Int): Int = when {
        isBedFoot(b) -> b - BED_FOOT
        isBedHead(b) -> b - BED_HEAD
        else -> 0
    }

    inline fun bedFootId(facing: Int): Int =
        (BED_FOOT + facing.coerceIn(0, 3))

    inline fun bedHeadId(facing: Int): Int =
        (BED_HEAD + facing.coerceIn(0, 3))

    /** Offset (dx, dz) from one bed half to its partner. */
    inline fun bedPartnerOffset(b: Int): IntArray {
        val dir = when (bedFacing(b)) {
            0 -> intArrayOf(0, 1)
            1 -> intArrayOf(1, 0)
            2 -> intArrayOf(0, -1)
            else -> intArrayOf(-1, 0)
        }
        return if (isBedHead(b)) {
            intArrayOf(-dir[0], -dir[1])
        } else {
            dir
        }
    }

    inline fun isFarmland(b: Int): Boolean = b == FARMLAND_DRY || b == FARMLAND_WET

    inline fun isCrop(b: Int): Boolean =
        (b >= BERRY_CROP_1 && b <= BERRY_CROP_3) || (b >= WHEAT_CROP_1 && b <= WHEAT_CROP_3)

    /** Facing turn 0..3 encoded in a stairs/door variant id. */
    inline fun facingOf(b: Int): Int = when (b) {
        STAIRS_E, STONE_STAIRS_E, DOOR_CLOSED_E, DOOR_OPEN_E,
        DOOR_TOP_CLOSED_E, DOOR_TOP_OPEN_E -> 1
        STAIRS_N, STONE_STAIRS_N, DOOR_CLOSED_N, DOOR_OPEN_N,
        DOOR_TOP_CLOSED_N, DOOR_TOP_OPEN_N -> 2
        STAIRS_W, STONE_STAIRS_W, DOOR_CLOSED_W, DOOR_OPEN_W,
        DOOR_TOP_CLOSED_W, DOOR_TOP_OPEN_W -> 3
        else -> 0
    }

    /** Facing turn from a look yaw (forward = sin(yaw), -cos(yaw)). */
    inline fun facingFromYaw(yaw: Float): Int {
        val fx = kotlin.math.sin(yaw)
        val fz = -kotlin.math.cos(yaw)
        return if (abs(fz) >= abs(fx)) {
            if (fz >= 0f) 0 else 2
        } else {
            if (fx >= 0f) 1 else 3
        }
    }

    fun stairsId(stone: Boolean, facing: Int): Int {
        // Wood stair variants are not contiguous with the
        // base id (26, then 32..34; 27..29 are slab/fence/
        // door), so map explicitly (v1.86.0: placing wood
        // stairs facing east/north/west used to produce a
        // slab, fence or door).
        val f = facing.coerceIn(0, 3)
        return if (stone) {
            STONE_STAIRS + f
        } else {
            when (f) {
                0 -> STAIRS
                1 -> STAIRS_E
                2 -> STAIRS_N
                else -> STAIRS_W
            }
        }
    }

    fun doorId(open: Boolean, top: Boolean, facing: Int): Int {
        val f = facing.coerceIn(0, 3)
        return when {
            top && open -> (DOOR_TOP_OPEN + f)
            top -> (DOOR_TOP_CLOSED + f)
            open && f == 0 -> DOOR_OPEN
            open -> (DOOR_OPEN_E + f - 1)
            f == 0 -> DOOR_CLOSED
            else -> (DOOR_CLOSED_E + f - 1)
        }
    }

    /** Same door half with open state flipped. */
    fun toggledDoor(b: Int): Int =
        doorId(!isDoorOpen(b), isDoorTop(b), facingOf(b))

    /** Bag item a variant block drops as. */
    fun baseItem(b: Int): Int = when {
        b == STAIRS || (b >= STAIRS_E && b <= STAIRS_W) -> STAIRS.toInt()
        b >= STONE_STAIRS && b <= STONE_STAIRS_W -> STONE_STAIRS.toInt()
        isDoor(b) -> DOOR_CLOSED.toInt()
        isBed(b) -> BED.toInt()
        b == CHEST_EMPTY -> CHEST.toInt()
        Piston.isAny(b) -> Piston.itemOf(b)
        Rail.isRail(b) -> Rail.itemOf(b)
        Building.isAny(b) -> Building.itemOf(b)
        Signal.isSignalBlock(b) -> Signal.baseItem(b)
        WaterFlow.isFlowing(b) -> WATER.toInt()
        Fluid.isLava(b) && Fluid.isFlowing(b) -> LAVA.toInt()
        b == CORAL_PINK -> FLOWER.toInt()
        b == CORAL_ORANGE -> FLOWER_YELLOW.toInt()
        b == STALACTITE || b == BASALT -> STONE.toInt()
        b == MAPLE_LEAVES -> LEAVES.toInt()
        b == MANGROVE_ROOT -> LOG.toInt()
        b == SNOW_LAYER -> SNOW.toInt()
        b == MUSHROOM_CAP -> MUSHROOM_RED.toInt()
        b == MYCELIUM -> DIRT.toInt()
        b == GLOW_BLOOM -> FLOWER.toInt()
        b == GLOW_MUSHROOM -> MUSHROOM_RED.toInt()
        b == MOSS_STONE -> STONE.toInt()
        b == MUSHROOM_DIRT -> DIRT.toInt()
        b == TWIG_DIRT -> Items.STICK
        b == TREE_SAPLING -> GRASS_TUFT.toInt()
        b == STUMP -> LOG.toInt()
        isStarGate(b) -> STAR_GATE.toInt()
        // Bounds hoist (v6.348.0): direct comparisons.
        b == CAMPFIRE -> LOG.toInt()
        isFarmland(b) -> DIRT.toInt()
        (b >= BERRY_CROP_1 && b <= BERRY_CROP_2) -> Items.BERRY_SEEDS
        b == BERRY_CROP_3 -> Items.BERRY
        (b >= WHEAT_CROP_1 && b <= WHEAT_CROP_2) -> Items.WHEAT_SEEDS
        b == WHEAT_CROP_3 -> Items.WHEAT
        else -> b.toInt()
    }

    /** Seconds of holding the dig button needed to break the block. */
    fun hardness(b: Int): Float = when {
        isBed(b) -> 1.2f
        Piston.isAny(b) -> 2.2f
        Rail.isRail(b) -> 0.5f
        Building.isAny(b) -> Building.hardness(b)
        else -> hardnessOf(b)
    }

    private fun hardnessOf(b: Int): Float = when (b) {
        LEAVES, LEAVES_DARK, LEAVES_LIGHT, GLASS, BERRY_BUSH,
        WOOL, FLOWER, GRASS_TUFT,
        MUSHROOM_RED, MUSHROOM_BROWN, FLOWER_YELLOW, FLOWER_BLUE,
        DEAD_BUSH, REED, VINE, BIG_LEAF, RAIN_FLOWER,
        CHERRY_LEAVES, MAPLE_LEAVES, BAMBOO,
        CORAL_PINK, CORAL_ORANGE, SNOW_LAYER,
        GLOW_BLOOM, GLOW_MUSHROOM, TREE_SAPLING,
        CLOVER_PATCH, DESERT_BLOOM, SNOWDROP,
        CANYON_AGAVE -> 0.25f
        BERRY_CROP_1, BERRY_CROP_2, BERRY_CROP_3,
        WHEAT_CROP_1, WHEAT_CROP_2, WHEAT_CROP_3 -> 0.08f
        // v1.24.0: per-block hardness roughly doubled so survival
        // digging has weight; soil fast, wood medium, stone slow,
        // ores slower, crystal slowest (bare-hand seconds).
        GRASS, DIRT, SAND, GRAVEL, SNOW, JUNGLE_GRASS, RAIN_GRASS,
        MYCELIUM, SHELL_SAND, MUSHROOM_DIRT, TWIG_DIRT,
        FARMLAND_DRY, FARMLAND_WET -> 0.8f
        PLANKS, LOG, WORKBENCH, CACTUS, SLAB, FENCE,
        PINE_LOG, CHERRY_LOG, MANGROVE_LOG,
        PALM_LOG, DEAD_LOG -> 1.6f
        in MODEL_FIRST..MODEL_LAST -> 2.0f
        STAIRS, STAIRS_E, STAIRS_N, STAIRS_W,
        DOOR_CLOSED, DOOR_OPEN, DOOR_CLOSED_E, DOOR_CLOSED_N, DOOR_CLOSED_W,
        DOOR_OPEN_E, DOOR_OPEN_N, DOOR_OPEN_W,
        DOOR_TOP_CLOSED, DOOR_TOP_CLOSED_E, DOOR_TOP_CLOSED_N,
        DOOR_TOP_CLOSED_W, DOOR_TOP_OPEN, DOOR_TOP_OPEN_E,
        DOOR_TOP_OPEN_N, DOOR_TOP_OPEN_W -> 1.6f
        STONE_STAIRS, STONE_STAIRS_E, STONE_STAIRS_N, STONE_STAIRS_W,
        STONE_SLAB, STONE_WALL -> 2.6f
        TORCH -> 0.08f
        CHEST, CHEST_EMPTY, CAMPFIRE, ENCHANT_TABLE, STAR_GATE,
        STAR_GATE_TOP -> 1.6f
        STAR_SAND -> 0.8f
        SIGNAL_WIRE, SIGNAL_WIRE_ON, SIGNAL_PLATE, SIGNAL_PLATE_ON -> 0.12f
        SIGNAL_LEVER, SIGNAL_LEVER_ON -> 0.8f
        SIGNAL_LAMP, SIGNAL_LAMP_ON -> 1.6f
        EMBER_ROCK, EMBER_BLOCK -> 2.6f
        EMBER_ORE -> 3.6f
        LAVA, FLOW_LAVA_1, (FLOW_LAVA_1 + 1), FLOW_LAVA_3 -> 0.3f
        WATERFALL -> 0.3f
        STONE, BRICK, STONE_BRICK, SANDSTONE, ICE,
        STALACTITE, BASALT, MOSS_STONE -> 2.6f
        MANGROVE_ROOT, MUSHROOM_CAP, STUMP -> 1.6f
        COAL, GOLD, IRON_ORE, COPPER_ORE -> 3.6f
        AZURE_ORE, STARLIGHT_ORE -> 4.2f
        JADE_ORE -> 4.6f
        YAO_DIAMOND_ORE -> 6.0f
        CRYSTAL -> 5.0f
        OBSIDIAN -> 5.0f
        COBBLESTONE -> 2.6f
        BEDROCK -> Float.MAX_VALUE
        else -> 1.2f
    }

    /**
     * Rule tables for every id 0..[MAX_ID] (v1.41.0, widened
     * v1.47.0): isSolid,
     * isTransparent, isShape and collisionHeight were long
     * decision chains re-run per cell by player/entity
     * collision and the Kotlin mesher (and per shape box by
     * collides()). Each table is built once from the same
     * decision logic below (compute*), value for value, so
     * gameplay, meshing and the native rule tables are
     * unchanged.
     */
    @PublishedApi
    internal val SOLID_TABLE =
        BooleanArray(MAX_ID + 1) { computeIsSolid(it) }
    @PublishedApi
    internal val TRANSPARENT_TABLE =
        BooleanArray(MAX_ID + 1) { computeIsTransparent(it) }
    @PublishedApi
    internal val SHAPE_TABLE =
        BooleanArray(MAX_ID + 1) { computeIsShape(it) }
    @PublishedApi
    internal val COLLISION_HEIGHT_TABLE =
        FloatArray(MAX_ID + 1) { computeCollisionHeight(it) }

    inline fun isSolid(b: Int): Boolean = SOLID_TABLE[b]

    private fun computeIsSolid(b: Int): Boolean =
        b != AIR && b != WATER && b != WATERFALL &&
            !Fluid.isFlowing(b) && b != TORCH &&
            b != LAVA && !isStarGate(b) &&
            !isDoorOpen(b) && !Building.isGateOpen(b) &&
            !isCrop(b) && !isGroundCover(b) &&
            // Berry bush is walk-through (v6.91.0).
            b != BERRY_BUSH &&
            // Wire/lever/plate are stepped over, not collided with.
            !Signal.isWire(b) && !Signal.isLever(b) && !Signal.isPlate(b) &&
            // Rails are stepped over too (v1.27.0).
            !Rail.isRail(b)

    inline fun isTransparent(b: Int): Boolean =
        TRANSPARENT_TABLE[b]

    private fun computeIsTransparent(b: Int): Boolean =
        b == AIR || b == WATER || b == WATERFALL ||
            Fluid.isFlowing(b) || b == LAVA ||
            isStarGate(b) || b == GLASS ||
            Building.isColoredGlass(b) ||
            b == ICE ||
            isStairs(b) || b == SLAB || b == STONE_SLAB || b == FENCE ||
            b == STONE_WALL || isDoor(b) || b == TORCH || b == CAMPFIRE ||
            isFarmland(b) || isCrop(b) || isGroundCover(b) || isBed(b) ||
            Signal.isWire(b) || Signal.isLever(b) || Signal.isPlate(b) ||
            Rail.isRail(b) || Building.isShape(b) || b == STUMP ||
            // Cutout-texture plants (v6.86.0 audit):
            // transparent pixels must not cull neighbours.
            b == BERRY_BUSH || b == MANGROVE_ROOT

    /** True for non-cube building blocks rendered from shape boxes. */
    inline fun isShape(b: Int): Boolean = SHAPE_TABLE[b]

    private fun computeIsShape(b: Int): Boolean =
        isStairs(b) || b == SLAB || b == STONE_SLAB || b == FENCE ||
            b == STONE_WALL || isDoor(b) || b == TORCH || b == CAMPFIRE ||
            isFarmland(b) || isCrop(b) || isGroundCover(b) || isBed(b) ||
            isStarGate(b) || Signal.isWire(b) || Signal.isLever(b) ||
            Signal.isPlate(b) || Rail.isRail(b) || Building.isShape(b) || b == STUMP ||
            b == BERRY_BUSH || b == MANGROVE_ROOT

    /**
     * Shape boxes in block-local coords (minX,minY,minZ,maxX,maxY,maxZ).
     * Stairs: low full step + high back step. Slab: half height.
     * Fence: centre post + two rails, 1.5 tall collision via box height.
     * Door closed: thin panel; open: panel swung to the side.
     * Torch: thin stick + flame head, no collision.
     */
    /** Rotate a shape box by [turns] quarter turns around block centre. */
    private fun rotateBox(box: FloatArray, turns: Int): FloatArray {
        var x0 = box[0]; var z0 = box[2]; var x1 = box[3]; var z1 = box[5]
        repeat(turns and 3) {
            val nx0 = z0; val nz0 = 1f - x1
            val nx1 = z1; val nz1 = 1f - x0
            x0 = nx0; z0 = nz0; x1 = nx1; z1 = nz1
        }
        return floatArrayOf(x0, box[1], z0, x1, box[4], z1)
    }

    /**
     * Shape boxes for every id, built once (v1.39.0): this used
     * to allocate a fresh list plus one FloatArray per box on
     * every call — player collision calls it several times per
     * movement step near shape blocks and the Kotlin mesher once
     * per shape block. Callers only read the boxes, so the
     * cached lists are shared read-only; values are unchanged.
     */
    private val shapeBoxCache: Array<List<FloatArray>> by lazy {
        Array(MAX_ID + 1) { computeShapeBoxes(it) }
    }

    fun shapeBoxes(b: Int): List<FloatArray> =
        shapeBoxCache[b]

    private fun computeShapeBoxes(b: Int): List<FloatArray> {
        val base: List<FloatArray> = when {
            isStairs(b) -> listOf(
                floatArrayOf(0f, 0f, 0f, 1f, 0.5f, 1f),
                floatArrayOf(0f, 0.5f, 0.5f, 1f, 1f, 1f)
            )
            b == SLAB || b == STONE_SLAB ->
                listOf(floatArrayOf(0f, 0f, 0f, 1f, 0.5f, 1f))
            b == FENCE || b == STONE_WALL -> listOf(
                floatArrayOf(0.38f, 0f, 0.38f, 0.62f, 1f, 0.62f),
                floatArrayOf(0f, 0.62f, 0.44f, 1f, 0.78f, 0.56f),
                floatArrayOf(0f, 0.24f, 0.44f, 1f, 0.40f, 0.56f),
                floatArrayOf(0.44f, 0.62f, 0f, 0.56f, 0.78f, 1f),
                floatArrayOf(0.44f, 0.24f, 0f, 0.56f, 0.40f, 1f)
            )
            isDoor(b) && isDoorOpen(b) ->
                listOf(floatArrayOf(0f, 0f, 0f, 0.16f, 1f, 1f))
            isDoor(b) ->
                listOf(floatArrayOf(0f, 0f, 0.42f, 1f, 1f, 0.58f))
            b == TORCH -> listOf(
                floatArrayOf(0.44f, 0f, 0.44f, 0.56f, 0.42f, 0.56f),
                floatArrayOf(0.40f, 0.42f, 0.40f, 0.60f, 0.62f, 0.60f)
            )
            b == CAMPFIRE -> listOf(
                floatArrayOf(0.08f, 0f, 0.38f, 0.92f, 0.22f, 0.62f),
                floatArrayOf(0.38f, 0f, 0.08f, 0.62f, 0.22f, 0.92f),
                floatArrayOf(0.30f, 0.22f, 0.30f, 0.70f, 0.78f, 0.70f)
            )
            isFarmland(b) ->
                listOf(floatArrayOf(0f, 0f, 0f, 1f, 0.94f, 1f))
            isBed(b) ->
                listOf(floatArrayOf(0.02f, 0f, 0.02f, 0.98f, 0.55f, 0.98f))
            isStarGate(b) ->
                listOf(floatArrayOf(0.06f, 0f, 0.36f, 0.94f, 1f, 0.64f))
            Signal.isWire(b) -> listOf(
                // Flat cross traces on the ground.
                floatArrayOf(0f, 0f, 0.40f, 1f, 0.07f, 0.60f),
                floatArrayOf(0.40f, 0f, 0f, 0.60f, 0.07f, 1f),
                floatArrayOf(0.36f, 0f, 0.36f, 0.64f, 0.12f, 0.64f)
            )
            Signal.isPlate(b) -> listOf(
                floatArrayOf(
                    0.06f, 0f, 0.06f, 0.94f,
                    if (b == SIGNAL_PLATE_ON) 0.04f else 0.09f, 0.94f
                )
            )
            Signal.isLever(b) -> {
                // Base + arm leaning by state + knob.
                val lean = if (b == SIGNAL_LEVER_ON) 0.16f else -0.16f
                listOf(
                    floatArrayOf(0.28f, 0f, 0.28f, 0.72f, 0.18f, 0.72f),
                    floatArrayOf(
                        0.44f + lean * 0.4f, 0.18f, 0.44f,
                        0.56f + lean * 0.4f, 0.62f, 0.56f
                    ),
                    floatArrayOf(
                        0.38f + lean, 0.62f, 0.38f,
                        0.62f + lean, 0.86f, 0.62f
                    )
                )
            }
            // 3D plants (v1.25.0): crossed thin blades + stem +
            // petal/cap boxes, transparent tiles, no black-edged
            // cube look. Same boxes feed Kotlin and C++ meshers.
            b == FLOWER || b == FLOWER_YELLOW || b == FLOWER_BLUE ->
                listOf(
                    floatArrayOf(0.46f, 0f, 0.46f, 0.54f, 0.42f, 0.54f),
                    floatArrayOf(0.14f, 0.02f, 0.47f, 0.86f, 0.34f, 0.53f),
                    floatArrayOf(0.47f, 0.02f, 0.14f, 0.53f, 0.34f, 0.86f),
                    floatArrayOf(0.30f, 0.42f, 0.44f, 0.70f, 0.58f, 0.56f),
                    floatArrayOf(0.44f, 0.42f, 0.30f, 0.56f, 0.58f, 0.70f),
                    floatArrayOf(0.40f, 0.54f, 0.40f, 0.60f, 0.70f, 0.60f)
                )
            b == GRASS_TUFT -> listOf(
                floatArrayOf(0.16f, 0f, 0.47f, 0.84f, 0.46f, 0.53f),
                floatArrayOf(0.47f, 0f, 0.16f, 0.53f, 0.46f, 0.84f),
                floatArrayOf(0.28f, 0f, 0.28f, 0.72f, 0.30f, 0.72f)
            )
            b == MUSHROOM_RED || b == MUSHROOM_BROWN -> listOf(
                floatArrayOf(0.42f, 0f, 0.42f, 0.58f, 0.32f, 0.58f),
                floatArrayOf(0.24f, 0.32f, 0.24f, 0.76f, 0.48f, 0.76f),
                floatArrayOf(0.32f, 0.48f, 0.32f, 0.68f, 0.62f, 0.68f),
                floatArrayOf(0.42f, 0.62f, 0.42f, 0.58f, 0.72f, 0.58f)
            )
            b == DEAD_BUSH -> listOf(
                floatArrayOf(0.14f, 0f, 0.46f, 0.86f, 0.52f, 0.54f),
                floatArrayOf(0.46f, 0f, 0.14f, 0.54f, 0.52f, 0.86f),
                floatArrayOf(0.30f, 0.40f, 0.30f, 0.70f, 0.68f, 0.70f)
            )
            b == BAMBOO -> listOf(
                floatArrayOf(0.40f, 0f, 0.40f, 0.52f, 1f, 0.52f),
                floatArrayOf(0.56f, 0f, 0.54f, 0.66f, 0.82f, 0.64f),
                floatArrayOf(0.24f, 0.62f, 0.44f, 0.78f, 0.74f, 0.50f),
                floatArrayOf(0.44f, 0.80f, 0.24f, 0.50f, 0.92f, 0.78f)
            )
            b == CORAL_PINK || b == CORAL_ORANGE -> listOf(
                floatArrayOf(0.42f, 0f, 0.42f, 0.58f, 0.34f, 0.58f),
                floatArrayOf(0.20f, 0.30f, 0.44f, 0.80f, 0.46f, 0.56f),
                floatArrayOf(0.44f, 0.30f, 0.20f, 0.56f, 0.46f, 0.80f),
                floatArrayOf(0.30f, 0.46f, 0.30f, 0.70f, 0.66f, 0.70f)
            )
            b == STALACTITE -> listOf(
                floatArrayOf(0.30f, 0.72f, 0.30f, 0.70f, 1f, 0.70f),
                floatArrayOf(0.38f, 0.40f, 0.38f, 0.62f, 0.72f, 0.62f),
                floatArrayOf(0.45f, 0.08f, 0.45f, 0.55f, 0.40f, 0.55f)
            )
            b == SNOW_LAYER -> listOf(
                floatArrayOf(0f, 0f, 0f, 1f, 0.28f, 1f)
            )
            b == VINE -> listOf(
                // Hanging strands, walk-through, no collision.
                floatArrayOf(0.18f, 0f, 0.42f, 0.30f, 1f, 0.58f),
                floatArrayOf(0.55f, 0.08f, 0.20f, 0.67f, 1f, 0.36f),
                floatArrayOf(0.42f, 0.18f, 0.62f, 0.54f, 1f, 0.78f),
                floatArrayOf(0.10f, 0.55f, 0.10f, 0.90f, 0.72f, 0.90f)
            )
            b == BIG_LEAF -> listOf(
                floatArrayOf(0.44f, 0f, 0.44f, 0.56f, 0.45f, 0.56f),
                floatArrayOf(0.08f, 0.45f, 0.20f, 0.92f, 0.58f, 0.80f),
                floatArrayOf(0.20f, 0.58f, 0.08f, 0.80f, 0.70f, 0.92f)
            )
            b == RAIN_FLOWER -> listOf(
                floatArrayOf(0.46f, 0f, 0.46f, 0.54f, 0.42f, 0.54f),
                floatArrayOf(0.28f, 0.42f, 0.28f, 0.72f, 0.68f, 0.72f),
                floatArrayOf(0.38f, 0.68f, 0.38f, 0.62f, 0.82f, 0.62f)
            )
            b == REED -> listOf(
                floatArrayOf(0.30f, 0f, 0.44f, 0.38f, 0.92f, 0.52f),
                floatArrayOf(0.48f, 0f, 0.36f, 0.56f, 1.05f, 0.44f),
                floatArrayOf(0.62f, 0f, 0.52f, 0.70f, 0.80f, 0.60f),
                floatArrayOf(0.44f, 0.78f, 0.32f, 0.60f, 1.12f, 0.48f)
            )
            b == STUMP -> listOf(
                floatArrayOf(0.14f, 0f, 0.14f, 0.86f, 0.55f, 0.86f),
                floatArrayOf(0.30f, 0.55f, 0.30f, 0.70f, 0.66f, 0.70f)
            )
            // Berry bush (v6.86.0): leafy blob boxes,
            // gaps show real neighbour faces.
            b == BERRY_BUSH -> listOf(
                floatArrayOf(0.10f, 0f, 0.10f, 0.90f, 0.55f, 0.90f),
                floatArrayOf(0.22f, 0.55f, 0.22f, 0.78f, 0.85f, 0.78f),
                floatArrayOf(0.38f, 0.85f, 0.38f, 0.62f, 1f, 0.62f)
            )
            // Mangrove root (v6.86.0): four corner root
            // pillars + centre pillar, open between.
            b == MANGROVE_ROOT -> listOf(
                floatArrayOf(0.04f, 0f, 0.04f, 0.26f, 1f, 0.26f),
                floatArrayOf(0.74f, 0f, 0.04f, 0.96f, 1f, 0.26f),
                floatArrayOf(0.04f, 0f, 0.74f, 0.26f, 1f, 0.96f),
                floatArrayOf(0.74f, 0f, 0.74f, 0.96f, 1f, 0.96f),
                floatArrayOf(0.38f, 0f, 0.38f, 0.62f, 1f, 0.62f)
            )
            b == GLOW_BLOOM || b == TREE_SAPLING -> listOf(
                floatArrayOf(0.46f, 0f, 0.46f, 0.54f, 0.40f, 0.54f),
                floatArrayOf(0.16f, 0.04f, 0.47f, 0.84f, 0.36f, 0.53f),
                floatArrayOf(0.47f, 0.04f, 0.16f, 0.53f, 0.36f, 0.84f),
                floatArrayOf(0.32f, 0.40f, 0.32f, 0.68f, 0.62f, 0.68f)
            )
            b == GLOW_MUSHROOM -> listOf(
                floatArrayOf(0.42f, 0f, 0.42f, 0.58f, 0.30f, 0.58f),
                floatArrayOf(0.22f, 0.30f, 0.22f, 0.78f, 0.48f, 0.78f),
                floatArrayOf(0.34f, 0.48f, 0.34f, 0.66f, 0.62f, 0.66f)
            )
            // Signature plants (v6.148.0): crossed
            // blades plus a head/rosette box each.
            b == CLOVER_PATCH -> listOf(
                floatArrayOf(0.14f, 0f, 0.46f, 0.86f, 0.30f, 0.54f),
                floatArrayOf(0.46f, 0f, 0.14f, 0.54f, 0.30f, 0.86f),
                floatArrayOf(0.28f, 0.24f, 0.28f, 0.72f, 0.44f, 0.72f),
                floatArrayOf(0.42f, 0.40f, 0.42f, 0.58f, 0.56f, 0.58f)
            )
            b == DESERT_BLOOM -> listOf(
                floatArrayOf(0.22f, 0f, 0.22f, 0.78f, 0.30f, 0.78f),
                floatArrayOf(0.32f, 0.26f, 0.32f, 0.68f, 0.44f, 0.68f),
                floatArrayOf(0.38f, 0.42f, 0.38f, 0.62f, 0.62f, 0.62f)
            )
            b == SNOWDROP -> listOf(
                floatArrayOf(0.46f, 0f, 0.46f, 0.54f, 0.44f, 0.54f),
                floatArrayOf(0.18f, 0.02f, 0.47f, 0.82f, 0.30f, 0.53f),
                floatArrayOf(0.47f, 0.02f, 0.18f, 0.53f, 0.30f, 0.82f),
                floatArrayOf(0.40f, 0.34f, 0.40f, 0.60f, 0.56f, 0.60f)
            )
            b == CANYON_AGAVE -> listOf(
                floatArrayOf(0.10f, 0f, 0.44f, 0.90f, 0.34f, 0.56f),
                floatArrayOf(0.44f, 0f, 0.10f, 0.56f, 0.34f, 0.90f),
                floatArrayOf(0.24f, 0.10f, 0.24f, 0.76f, 0.52f, 0.76f),
                floatArrayOf(0.44f, 0.30f, 0.44f, 0.56f, 0.72f, 0.56f)
            )
            isCrop(b) -> {
                val stage = Farming.stageOf(b)
                val top = when (stage) {
                    1 -> 0.38f
                    2 -> 0.66f
                    else -> 0.88f
                }
                val half = when (stage) {
                    1 -> 0.16f
                    2 -> 0.26f
                    else -> 0.34f
                }
                listOf(
                    floatArrayOf(0.46f, 0f, 0.46f, 0.54f, top, 0.54f),
                    floatArrayOf(
                        0.5f - half, top * 0.45f, 0.5f - half,
                        0.5f + half, top, 0.5f + half
                    )
                )
            }
            Rail.isRail(b) -> Rail.shapeBoxes(b)
            Building.isShape(b) -> Building.shapeBoxes(b)
            else -> listOf(floatArrayOf(0f, 0f, 0f, 1f, 1f, 1f))
        }
        // Building stairs carry their facing in the variant id;
        // check them before the plain-stairs branch, which would
        // read facing 0 for every variant (fixed v1.38.0: roof
        // stairs now render/collide in their placed direction).
        val turns = when {
            Building.isBuildingStairs(b) -> Building.stairsFacing(b)
            Building.isAwning(b) -> Building.awningFacing(b)
            Building.isBalustrade(b) ->
                Building.balustradeFacing(b)
            Building.isArchDeck(b) ->
                Building.archDeckFacing(b)
            Building.isChair(b) -> Building.chairFacing(b)
            isStairs(b) || isDoor(b) -> facingOf(b)
            else -> 0
        }
        return if (turns == 0) base else base.map { rotateBox(it, turns) }
    }

    /** Collision top height of a block (fence blocks jumps at 1.5). */
    inline fun collisionHeight(b: Int): Float =
        COLLISION_HEIGHT_TABLE[b]

    /**
     * Barriers whose collision top sits at 1.5, above their
     * 1.0-tall shape boxes, so a jump (apex ~1.25) cannot clear
     * them (v1.43.0): fence, stone wall, the mossy/brick walls
     * and a closed fence gate. Player collision used to list
     * these inline and missed the v1.42 walls, so they could be
     * jumped while the stone wall could not; one predicate now
     * feeds collision and the unit tests.
     */
    inline fun isTallBarrier(b: Int): Boolean =
        b == FENCE || b == STONE_WALL || Building.isWall(b) ||
            Building.isBalustrade(b) ||
            (Building.isFenceGate(b) && !Building.isGateOpen(b))

    private fun computeCollisionHeight(b: Int): Float = when {
        b == SLAB || b == STONE_SLAB -> 0.5f
        b == FENCE || b == STONE_WALL -> 1.5f
        // Carpet is stepped over; a closed gate blocks like a
        // fence, an open one lets you through (v1.36.0).
        Building.isCarpet(b) -> 0.08f
        Building.isFenceGate(b) ->
            if (Building.isGateOpen(b)) 0f else 1.5f
        // Flower pot is stepped over; frame blocks like a panel.
        Building.isFlowerPot(b) -> 0.45f
        // Furniture (v1.40.0): hop onto the table, step over
        // the bench, chair back blocks like a panel.
        // Walls block jumps like the stone wall (v1.42.0).
        Building.isWall(b) -> 1.5f
        // Balustrade (v1.71.0): jump-proof like the walls.
        Building.isBalustrade(b) -> 1.5f
        // Arch deck (v1.78.0): crown height for shadows.
        Building.isArchDeck(b) -> 0.58f
        Building.isTable(b) -> 0.75f
        Building.isBench(b) -> 0.5f
        Building.isChair(b) -> 1f
        b == CAMPFIRE -> 0.5f
        b == STUMP -> 0.66f
        b == TORCH || b == AIR || b == WATER || b == WATERFALL ||
            Fluid.isLava(b) || isStarGate(b) ||
            isDoorOpen(b) || isCrop(b) || isGroundCover(b) ||
            Signal.isWire(b) || Signal.isLever(b) ||
            Signal.isPlate(b) || Rail.isRail(b) -> 0f
        isFarmland(b) -> 0.94f
        else -> 1f
    }

    /** Torch light boost for a face [dist] blocks away (simplified). */
    inline fun torchBoost(dist: Float): Float =
        if (dist >= 7f) 0f else (1f - dist / 7f) * 1.05f

    /** Hotbar / particle colour, ARGB. */
    fun color(b: Int): Int = when {
        Piston.isSticky(b) -> 0xFF6FA84A.toInt()
        Piston.isAny(b) -> 0xFFB08A5C.toInt()
        Rail.isPoweredOn(b) -> 0xFFFFC440.toInt()
        Rail.isPoweredRail(b) -> 0xFFC84A3A.toInt()
        Rail.isRail(b) -> 0xFF8A8F9A.toInt()
        Building.isAny(b) -> Building.color(b)
        else -> colorOf(b)
    }

    private fun colorOf(b: Int): Int = when (b) {
        GRASS -> 0xFF5FA83C.toInt()
        DIRT -> 0xFF8A5A33.toInt()
        STONE -> 0xFF7D7D84.toInt()
        SAND -> 0xFFE3D29A.toInt()
        LOG -> 0xFF6B4A26.toInt()
        LEAVES -> 0xFF3E7A2E.toInt()
        PLANKS -> 0xFFC49A5C.toInt()
        GLASS -> 0xFFBFE6F2.toInt()
        BRICK -> 0xFFA34A38.toInt()
        WATER -> 0xFF2E6FD8.toInt()
        FLOW_WATER_1, (FLOW_WATER_1 + 1),
        (FLOW_WATER_1 + 2), (FLOW_WATER_1 + 3),
        (FLOW_WATER_1 + 4), (FLOW_WATER_1 + 5),
        FLOW_WATER_7 -> 0xFF3E8AE8.toInt()
        COAL -> 0xFF3A3A40.toInt()
        CRYSTAL -> 0xFF37C8E8.toInt()
        BEDROCK -> 0xFF2B2B30.toInt()
        GRAVEL -> 0xFF8D8578.toInt()
        SNOW -> 0xFFF4F8FA.toInt()
        STONE_BRICK -> 0xFF8B8B92.toInt()
        GOLD -> 0xFFF2C230.toInt()
        WORKBENCH -> 0xFFA97C46.toInt()
        CACTUS -> 0xFF3E8A4A.toInt()
        SANDSTONE -> 0xFFDCC794.toInt()
        ICE -> 0xFFB8E2FA.toInt()
        BED -> 0xFFC83A3A.toInt()
        JUNGLE_GRASS -> 0xFF2E7A34.toInt()
        BERRY_BUSH -> 0xFF3E7A2E.toInt()
        WOOL -> 0xFFF2EFE6.toInt()
        STAIRS, STAIRS_E, STAIRS_N, STAIRS_W, SLAB -> 0xFFC49A5C.toInt()
        STONE_STAIRS, STONE_STAIRS_E, STONE_STAIRS_N, STONE_STAIRS_W,
        STONE_SLAB, STONE_WALL -> 0xFF8B8B92.toInt()
        FENCE -> 0xFFA97C46.toInt()
        DOOR_CLOSED, DOOR_OPEN, DOOR_CLOSED_E, DOOR_CLOSED_N, DOOR_CLOSED_W,
        DOOR_OPEN_E, DOOR_OPEN_N, DOOR_OPEN_W,
        DOOR_TOP_CLOSED, DOOR_TOP_CLOSED_E, DOOR_TOP_CLOSED_N,
        DOOR_TOP_CLOSED_W, DOOR_TOP_OPEN, DOOR_TOP_OPEN_E,
        DOOR_TOP_OPEN_N, DOOR_TOP_OPEN_W -> 0xFF8A5A33.toInt()
        TORCH -> 0xFFFFB84A.toInt()
        CHEST, CHEST_EMPTY -> 0xFF9A6A34.toInt()
        CAMPFIRE -> 0xFFFF8A3A.toInt()
        FARMLAND_DRY -> 0xFF7A4A28.toInt()
        FARMLAND_WET -> 0xFF4E2E1A.toInt()
        BERRY_CROP_1, BERRY_CROP_2 -> 0xFF4E9A3E.toInt()
        BERRY_CROP_3 -> 0xFF7A4A8A.toInt()
        WHEAT_CROP_1, WHEAT_CROP_2 -> 0xFF7AB84A.toInt()
        WHEAT_CROP_3 -> 0xFFE3B84A.toInt()
        IRON_ORE -> 0xFFC8A488.toInt()
        LEAVES_DARK -> 0xFF2E5E26.toInt()
        LEAVES_LIGHT -> 0xFF6E9A58.toInt()
        FLOWER -> 0xFFD86A9A.toInt()
        GRASS_TUFT -> 0xFF5FA83C.toInt()
        MUSHROOM_RED -> 0xFFC83A3A.toInt()
        MUSHROOM_BROWN -> 0xFF9A6A42.toInt()
        FLOWER_YELLOW -> 0xFFF2C230.toInt()
        FLOWER_BLUE -> 0xFF5A7AE8.toInt()
        DEAD_BUSH -> 0xFF9A7A4A.toInt()
        REED -> 0xFF6A9A4A.toInt()
        WATERFALL -> 0xFF7FD4F2.toInt()
        ENCHANT_TABLE -> 0xFF6A4AC8.toInt()
        STAR_GATE, STAR_GATE_TOP -> 0xFF7A5AE8.toInt()
        STAR_SAND -> 0xFFC9B8E8.toInt()
        EMBER_ROCK -> 0xFF4A3438.toInt()
        EMBER_ORE -> 0xFFFF7A2E.toInt()
        LAVA, FLOW_LAVA_1, (FLOW_LAVA_1 + 1),
        FLOW_LAVA_3 -> 0xFFFF5A1E.toInt()
        COBBLESTONE -> 0xFF8A8A90.toInt()
        EMBER_BLOCK -> 0xFFFF8A3A.toInt()
        SIGNAL_WIRE -> 0xFF6E5C8C.toInt()
        SIGNAL_WIRE_ON -> 0xFFFFC440.toInt()
        SIGNAL_LEVER -> 0xFF8A7A9A.toInt()
        SIGNAL_LEVER_ON -> 0xFFFFC440.toInt()
        SIGNAL_PLATE -> 0xFF807A8C.toInt()
        SIGNAL_PLATE_ON -> 0xFFC49434.toInt()
        SIGNAL_LAMP -> 0xFF5C5468.toInt()
        SIGNAL_LAMP_ON -> 0xFFFFCC5C.toInt()
        VINE -> 0xFF2E6E2E.toInt()
        RAIN_GRASS -> 0xFF1E6E34.toInt()
        BIG_LEAF -> 0xFF2E8A3E.toInt()
        RAIN_FLOWER -> 0xFFE85A8A.toInt()
        CHERRY_LEAVES -> 0xFFF2A8C8.toInt()
        BAMBOO -> 0xFF5FA84A.toInt()
        CORAL_PINK -> 0xFFF28AB8.toInt()
        CORAL_ORANGE -> 0xFFF28A4A.toInt()
        STALACTITE -> 0xFFB8AC98.toInt()
        MAPLE_LEAVES -> 0xFFD86A2E.toInt()
        MANGROVE_ROOT -> 0xFF5E4630.toInt()
        BASALT -> 0xFF3E3E46.toInt()
        SNOW_LAYER -> 0xFFF4F8FA.toInt()
        MUSHROOM_CAP -> 0xFFC83A3A.toInt()
        MYCELIUM -> 0xFF8A7A9A.toInt()
        OBSIDIAN -> 0xFF1E1430.toInt()
        CLOVER_PATCH -> 0xFF4E9A4A.toInt()
        DESERT_BLOOM -> 0xFFE86AA8.toInt()
        SNOWDROP -> 0xFFF2F6F2.toInt()
        CANYON_AGAVE -> 0xFF5E9A8A.toInt()
        MOSS_STONE -> 0xFF6E7A62.toInt()
        SHELL_SAND -> 0xFFE8D8B0.toInt()
        MUSHROOM_DIRT -> 0xFF7A5A48.toInt()
        TWIG_DIRT -> 0xFF8A6A4E.toInt()
        GLOW_BLOOM -> 0xFF7AE8D8.toInt()
        GLOW_MUSHROOM -> 0xFF8AE8FF.toInt()
        TREE_SAPLING -> 0xFF6FC85A.toInt()
        STUMP -> 0xFF8A6A42.toInt()
        COBBLESTONE -> 0xFF8D8D94.toInt()
        COPPER_ORE -> 0xFFD87A3E.toInt()
        AZURE_ORE -> 0xFF4070E8.toInt()
        STARLIGHT_ORE -> 0xFFF2D86E.toInt()
        JADE_ORE -> 0xFF34C478.toInt()
        YAO_DIAMOND_ORE -> 0xFF9AE6FF.toInt()
        PINE_LOG -> 0xFF4A3421.toInt()
        CHERRY_LOG -> 0xFF5A3A3A.toInt()
        MANGROVE_LOG -> 0xFF6E3B2E.toInt()
        PALM_LOG -> 0xFF9A7B52.toInt()
        DEAD_LOG -> 0xFF9A958C.toInt()
        in MODEL_FIRST..MODEL_LAST -> 0xFFB8A88F.toInt()
        LEAVES_DARK -> 0xFF1E5E46.toInt()
        LEAVES_LIGHT -> 0xFF74985E.toInt()
        else -> 0xFFFFFFFF.toInt()
    }

    /** 10 usable slots; display adds a backpack key
     *  as the 11th cell (v6.82.0). */
    val HOTBAR = intArrayOf(
        GRASS, DIRT, STONE, PLANKS, LOG, SAND,
        GLASS, BRICK, LEAVES, STONE_BRICK
    )
    const val HOTBAR_DISPLAY_SLOTS = 11
    const val BACKPACK_SLOT = 10
}

class Hit(
    val x: Int, val y: Int, val z: Int,
    val nx: Int, val ny: Int, val nz: Int,
    val block: Int, val dist: Float
)

/**
 * Palette-packed section (v1.89.0): the distinct block ids
 * of one 16x16x16 section (median 7-8 in generated terrain,
 * 1-16 for 99.7% of sections) plus 1-6 bits per cell.
 * Immutable once packed: a write unpacks the section back
 * to a ShortArray first, so copies may share the packed
 * form. Resident size is data + palette instead of the
 * flat 8KB ShortArray (about -80% of voxel residency).
 */
class PackedSection(
    val palette: ShortArray,
    val bits: Int,
    val data: LongArray
) {
    /** Index mask, computed once (v1.90.0): the
     *  per-cell decode used to rebuild it on every
     *  get, tens of thousands of times per chunk
     *  snapshot. */
    private val mask: Long = (1L shl bits) - 1L

    fun get(local: Int): Int {
        val bitPos = local * bits
        val word = bitPos ushr 6
        val shift = bitPos and 63
        var v = data[word] ushr shift
        if (shift + bits > 64) {
            v = v or (data[word + 1] shl (64 - shift))
        }
        return palette[(v and mask).toInt()].toInt()
    }

    /**
     * Decode the whole section into [out] at [dst]
     * (v1.90.0): an incremental bit cursor instead
     * of 4096 addressed gets — no per-cell multiply
     * to locate the cell and no mask rebuild. The
     * pad word keeps the straddle read in bounds.
     * Cell-for-cell identical to repeated [get].
     */
    fun decodeInto(out: ShortArray, dst: Int) {
        var word = 0
        var shift = 0
        var at = dst
        val end = dst + World.SECTION * 16 * 16
        while (at < end) {
            var v = data[word] ushr shift
            if (shift + bits > 64) {
                v = v or (data[word + 1] shl (64 - shift))
            }
            out[at++] = palette[(v and mask).toInt()]
            shift += bits
            if (shift >= 64) {
                shift -= 64
                word++
            }
        }
    }

    /**
     * Decode 16 cells starting at [src] into [out]
     * at [dst] (v1.90.0 snapshot rows): same cursor
     * as [decodeInto], seeded at [src] once instead
     * of locating every cell by multiply.
     */
    fun decodeRow(src: Int, out: ShortArray, dst: Int) {
        val bitPos = src * bits
        var word = bitPos ushr 6
        var shift = bitPos and 63
        var at = dst
        val end = dst + 16
        while (at < end) {
            var v = data[word] ushr shift
            if (shift + bits > 64) {
                v = v or (data[word + 1] shl (64 - shift))
            }
            out[at++] = palette[(v and mask).toInt()]
            shift += bits
            if (shift >= 64) {
                shift -= 64
                word++
            }
        }
    }

    /**
     * Decode the first [rows] layers of this section
     * into a meshing snapshot at [dstBase] (v1.91.0):
     * snapshot rows are (ly outer, lz inner, 16 cells)
     * with a 2-cell border gap after each row and a
     * 36-cell step between layers, which is exactly
     * this section's cell order, so one bit cursor
     * runs the whole section instead of reseeding per
     * row (1456 row calls per chunk at topY ~90 became
     * one call per section). Cell-for-cell identical
     * to per-row [decodeRow].
     */
    fun decodeSectionRows(
        out: ShortArray, dstBase: Int, rows: Int
    ) {
        var word = 0
        var shift = 0
        var dst = dstBase
        var ly = 0
        while (ly < rows) {
            var lz = 0
            while (lz < 16) {
                var lx = 0
                while (lx < 16) {
                    var v = data[word] ushr shift
                    if (shift + bits > 64) {
                        v = v or
                            (data[word + 1] shl (64 - shift))
                    }
                    out[dst++] = palette[(v and mask).toInt()]
                    shift += bits
                    if (shift >= 64) {
                        shift -= 64
                        word++
                    }
                    lx++
                }
                dst += 2
                lz++
            }
            dst += 36
            ly++
        }
    }

    /** Resident bytes estimate (data + palette + header). */
    fun residentBytes(): Long =
        data.size * 8L + palette.size * 2L + 32L

    companion object {
        /** Bits per cell for a palette of [size], or 0 when
         *  the section stays unpacked (over 64 kinds). */
        inline fun bitsFor(size: Int): Int = when {
            size <= 2 -> 1
            size <= 4 -> 2
            size <= 8 -> 3
            size <= 16 -> 4
            size <= 32 -> 5
            size <= 64 -> 6
            else -> 0
        }
    }
}

/**
 * One chunk column stored as vertical 16x16x16 sections (v1.2.0).
 * Only sections containing blocks are allocated, so a 1024-tall world
 * costs no more memory than the old 48-tall one for normal terrain.
 * Index formula (y*16+lz)*16+lx matches the pre-v1.2 save format.
 */
class ChunkColumn {
    /**
     * Edit generation (v1.84.0): bumped on every
     * actual cell change so a worker-thread
     * snapshot copy can detect a concurrent edit
     * landing mid-copy and retry, instead of
     * meshing a torn column. Volatile: writers are
     * the GL/main thread, readers are mesh workers.
     */
    @Volatile var editStamp: Int = 0
        private set

    /**
     * Fixed section table (v1.31.0): HEIGHT/SECTION slots, null
     * when empty. The old HashMap cost two hash lookups per
     * voxel write, and generation writes every voxel of the
     * column (tens of thousands per peak chunk). Save format
     * is untouched: only player edits are persisted.
     */
    val sections = arrayOfNulls<ShortArray>(World.HEIGHT / World.SECTION)

    /**
     * Palette-packed sections (v1.89.0): exactly one of
     * [sections]/[packed] is non-null for a non-empty
     * section. Generation writes unpacked, [compact]
     * packs before the column becomes resident, and the
     * first write to a packed section unpacks it.
     */
    private val packed =
        arrayOfNulls<PackedSection>(World.HEIGHT / World.SECTION)

    /** Non-air cells per section, so empty sections can be freed. */
    private val sectionCounts = IntArray(World.HEIGHT / World.SECTION)

    /**
     * Highest non-air y per (lz, lx) column, -1 when empty
     * (v1.37.0). The minimap samples 65x65 columns in row slices
     * every frame and topBlockAt/topYAt used to scan down from
     * the chunk's highest section per column — hundreds of cell
     * reads when a neighbouring peak or a tall build raised the
     * chunk top far above this column. Maintained on write:
     * raising is one compare, only digging the top cell itself
     * rescans that one column. Save format untouched.
     */
    @PublishedApi internal val columnTops =
        IntArray(16 * 16) { -1 }

    /** Highest allocated section index, -1 when empty (v1.37.0). */
    private var highestSection = -1

    // actualTopY cache (v1.91.0), keyed by editStamp:
    // every cell change bumps the stamp, so an unchanged
    // stamp proves columnTops is unchanged. Volatile for
    // worker/GL readers; a torn read stores the pre-edit
    // stamp and the next call recomputes.
    @Volatile private var actualTopCache = -1
    @Volatile private var actualTopCacheStamp = -1

    /** Highest non-air y in local column ([lx], [lz]), or -1. */
    inline fun columnTopY(lx: Int, lz: Int): Int = columnTops[lz * 16 + lx]

    /** Rescan one column after its top cell was dug away. */
    private fun rescanColumnTop(lx: Int, lz: Int, belowY: Int) {
        var y = belowY
        while (y >= 0) {
            val local = ((y and 15) shl 8) or (lz shl 4) or lx
            if (cellInSection(y shr 4, local) != Blocks.AIR) {
                break
            }
            y--
        }
        columnTops[lz * 16 + lx] = y
    }

    /** Allocated section count (memory checks/tests). */
    fun sectionCount(): Int {
        var n = 0
        // Section scan hoist (v6.256.0): while steps.
        val secCount = sections.size
        var i = -1
        while (++i < secCount) {
            if (sections[i] != null || packed[i] != null) n++
        }
        return n
    }

    /** Packed section count (v1.89.0 diagnostics). */
    fun packedSectionCount(): Int {
        var n = 0
        for (p in packed) if (p != null) n++
        return n
    }

    /** Unpacked section count (v1.89.0 diagnostics). */
    fun unpackedSectionCount(): Int {
        var n = 0
        for (section in sections) if (section != null) n++
        return n
    }

    /** Resident voxel bytes of this column (v1.89.0):
     *  unpacked sections at the flat 8KB, packed at
     *  their data + palette size. */
    fun residentBytes(): Long {
        var bytes = 0L
        val secCount = sections.size
        var i = -1
        while (++i < secCount) {
            if (sections[i] != null) {
                bytes += World.SECTION * 16L * 16L * 2L
            } else {
                bytes += packed[i]?.residentBytes() ?: 0L
            }
        }
        return bytes
    }

    /** Cell [local] of section [sectionIndex], packed or
     *  not; air for an empty section (v1.89.0). */
    fun cellInSection(sectionIndex: Int, local: Int): Int {
        val section = sections[sectionIndex]
        if (section != null) return section[local].toInt()
        return packed[sectionIndex]?.get(local) ?: Blocks.AIR
    }

    /**
     * Copy 16 cells starting at [src] of one section into
     * [out] at [dst] (v1.89.0 snapshot rows). False when
     * the section is empty (caller zeroes the row).
     */
    fun copySectionRow(
        sectionIndex: Int, src: Int, out: ShortArray, dst: Int
    ): Boolean {
        val section = sections[sectionIndex]
        if (section != null) {
            section.copyInto(out, dst, src, src + 16)
            return true
        }
        val p = packed[sectionIndex] ?: return false
        // Cursor row decode (v1.90.0), values identical.
        p.decodeRow(src, out, dst)
        return true
    }

    /**
     * Copy one vertical column (lx, lz), y in
     * 0..[maxY], into [out] starting at [dst0] with
     * row [stride] (v1.90.0 snapshot side columns).
     * The section reference is cached per 16-row
     * band instead of two array lookups plus an
     * addressed packed get per cell; empty sections
     * read as air. Cell-for-cell identical to the
     * old per-cell cellInSection loop.
     */
    fun copyColumnTo(
        lx: Int, lz: Int, maxY: Int,
        out: ShortArray, dst0: Int, stride: Int
    ) {
        val col = (lz shl 4) or lx
        var dst = dst0
        var y = 0
        while (y <= maxY) {
            val sectionIndex = y shr 4
            val bandEnd = minOf(
                maxY, ((sectionIndex + 1) shl 4) - 1
            )
            val section = sections[sectionIndex]
            val p = if (section == null) {
                packed[sectionIndex]
            } else {
                null
            }
            var local = ((y and 15) shl 8) or col
            while (y <= bandEnd) {
                out[dst] = when {
                    section != null -> section[local]
                    p != null -> p.get(local).toShort()
                    else -> 0
                }
                dst += stride
                local += 256
                y++
            }
        }
    }

    /**
     * Copy the first [rows] layers of one section into
     * a meshing snapshot at [dstBase] (v1.91.0 centre
     * copy): the section reference is looked up once
     * for the whole section instead of twice per row
     * (1456 rows per chunk at topY ~90), and a packed
     * section decodes with one continuous cursor.
     * Empty sections write air rows explicitly (the
     * snapshot pool does not pre-zero). Cell-for-cell
     * identical to per-row [copySectionRow] plus the
     * caller's zero fill.
     */
    fun copySectionToSnapshot(
        sectionIndex: Int, rows: Int,
        out: ShortArray, dstBase: Int
    ) {
        val section = sections[sectionIndex]
        if (section != null) {
            var src = 0
            var dst = dstBase
            var ly = 0
            while (ly < rows) {
                var lz = 0
                while (lz < 16) {
                    section.copyInto(out, dst, src, src + 16)
                    src += 16
                    dst += 18
                    lz++
                }
                dst += 36
                ly++
            }
            return
        }
        val p = packed[sectionIndex]
        if (p != null) {
            p.decodeSectionRows(out, dstBase, rows)
            return
        }
        var dst = dstBase
        var ly = 0
        while (ly < rows) {
            var lz = 0
            while (lz < 16) {
                out.fill(0, dst, dst + 16)
                dst += 18
                lz++
            }
            dst += 36
            ly++
        }
    }

    /**
     * Copy one border row ([srcLz], y in 0..[maxY])
     * into a meshing snapshot at [dstBase], one row
     * per 324-cell layer (v1.91.0 north/south borders):
     * the section reference is cached per 16-layer band
     * instead of two lookups per layer. Empty sections
     * write air explicitly. Cell-for-cell identical to
     * the per-layer [copySectionRow] loop.
     */
    fun copyBorderRowTo(
        srcLz: Int, maxY: Int, out: ShortArray, dstBase: Int
    ) {
        var dst = dstBase
        var y = 0
        while (y <= maxY) {
            val sectionIndex = y shr 4
            val bandEnd = minOf(
                maxY, ((sectionIndex + 1) shl 4) - 1
            )
            val section = sections[sectionIndex]
            val p = if (section == null) {
                packed[sectionIndex]
            } else {
                null
            }
            while (y <= bandEnd) {
                val src = ((y and 15) shl 8) or (srcLz shl 4)
                when {
                    section != null -> section.copyInto(
                        out, dst, src, src + 16
                    )
                    p != null -> p.decodeRow(src, out, dst)
                    else -> out.fill(0, dst, dst + 16)
                }
                dst += 324
                y++
            }
        }
    }

    /**
     * Accumulate [packedSections, unpackedSections,
     * residentBytes] into [acc] in one pass over the
     * section table (v1.91.0): the diagnostic walk used
     * to run three separate 64-slot passes per resident
     * column, all on one GL frame. Values identical to
     * [packedSectionCount] + [unpackedSectionCount] +
     * [residentBytes].
     */
    fun packStatsInto(acc: LongArray) {
        val secCount = sections.size
        var i = -1
        while (++i < secCount) {
            if (sections[i] != null) {
                acc[1]++
                acc[2] += World.SECTION * 16L * 16L * 2L
            } else {
                val p = packed[i]
                if (p != null) {
                    acc[0]++
                    acc[2] += p.residentBytes()
                }
            }
        }
    }

    /** Materialise a packed section for writing. The
     *  unpacked array is hung before the packed reference
     *  clears, so a concurrent snapshot reader sees one
     *  form or the other (a torn read is caught by the
     *  editStamp retry), never a crash. */
    private fun unpackSection(sectionIndex: Int): ShortArray {
        sections[sectionIndex]?.let { return it }
        val p = packed[sectionIndex]
            ?: return ShortArray(World.SECTION * 16 * 16)
                .also { sections[sectionIndex] = it }
        val out = ShortArray(World.SECTION * 16 * 16)
        // Cursor decode (v1.90.0), values identical.
        p.decodeInto(out, 0)
        sections[sectionIndex] = out
        packed[sectionIndex] = null
        return out
    }

    /**
     * Pack every unpacked section whose palette fits
     * (v1.89.0). Representation only: cell values,
     * counts, column tops and editStamp are untouched.
     * Called on the generation worker before the column
     * is resident, and at install for the few sections
     * edit replay unpacked. Idempotent.
     */
    fun compact() {
        val secCount = sections.size
        var i = -1
        while (++i < secCount) {
            val section = sections[i] ?: continue
            if (sectionCounts[i] <= 0) {
                sections[i] = null
                continue
            }
            val packedSection = packSection(section)
                ?: continue
            packed[i] = packedSection
            sections[i] = null
        }
    }

    /** Palette-pack one section, or null over 64 kinds. */
    private fun packSection(
        section: ShortArray
    ): PackedSection? {
        val scratch = packScratch.get()!!
        val stamp = ++scratch.stamp
        if (stamp == Int.MAX_VALUE) {
            scratch.seenStamp.fill(0)
            scratch.stamp = 1
        }
        val useStamp = scratch.stamp
        var paletteSize = 0
        for (v in section) {
            val id = v.toInt()
            if (scratch.seenStamp[id] != useStamp) {
                if (paletteSize >= 64) return null
                scratch.seenStamp[id] = useStamp
                scratch.seenIndex[id] = paletteSize
                scratch.palette[paletteSize++] = v
            }
        }
        val bits = PackedSection.bitsFor(paletteSize)
        if (bits == 0) return null
        // One pad word so the last cell's straddle read
        // never needs a bounds branch.
        val data = LongArray((4096 * bits + 63) / 64 + 1)
        // Incremental bit cursor (v1.90.0): no
        // per-cell multiply to locate the cell;
        // the packed bytes are identical.
        var word = 0
        var shift = 0
        // Section pack scan hoist (v6.286.0):
        // count once, no indices range.
        val sectionCellCount = section.size
        var local = -1
        while (++local < sectionCellCount) {
            val index = scratch.seenIndex[section[local].toInt()]
            data[word] = data[word] or
                (index.toLong() shl shift)
            if (shift + bits > 64) {
                data[word + 1] = data[word + 1] or
                    (index.toLong() ushr (64 - shift))
            }
            shift += bits
            if (shift >= 64) {
                shift -= 64
                word++
            }
        }
        return PackedSection(
            scratch.palette.copyOf(paletteSize), bits, data
        )
    }

    // Index math is shifts/masks (v1.41.0): SECTION and CHUNK
    // are both 16, so y = index shr 8, section = y shr 4 and
    // the in-section offset is ((y and 15) shl 8) or
    // (index and 255). The old form ran three divisions and
    // three remainders per cell read/write on the collision,
    // entity, raycast and generation paths. Values identical
    // for every in-range index.
    operator fun get(index: Int): Int {
        val y = index shr 8
        return cellInSection(
            y shr 4, ((y and 15) shl 8) or (index and 255)
        )
    }

    operator fun set(index: Int, block: Int) {
        val y = index shr 8
        setCell(
            y shr 4, ((y and 15) shl 8) or (index and 255),
            y, index and 255, block
        )
    }

    /** Shared cell write behind [set] and [setLocal]. */
    private fun setCell(
        sectionIndex: Int, local: Int, y: Int, col: Int, block: Int
    ) {
        // Short storage (v1.47.0): never truncate an id.
        if (block < 0 || block > Blocks.MAX_ID) return
        var existing = sections[sectionIndex]
        if (existing == null && packed[sectionIndex] != null) {
            // Packed section (v1.89.0): a same-value write
            // stays packed; a real change unpacks first.
            if (packed[sectionIndex]!!.get(local) == block) {
                return
            }
            existing = unpackSection(sectionIndex)
        }
        if (existing == null) {
            // Writing air into empty space must not allocate a 4KB
            // section (v1.14.0 audit: cave carving / edits did).
            if (block == Blocks.AIR) return
            val section = ShortArray(World.SECTION * 16 * 16)
            section[local] = block.toShort()
            sections[sectionIndex] = section
            sectionCounts[sectionIndex] = 1
            if (sectionIndex > highestSection) {
                highestSection = sectionIndex
            }
            if (y > columnTops[col]) columnTops[col] = y
            editStamp++
            return
        }
        val old = existing[local].toInt()
        if (old == block) return
        existing[local] = block.toShort()
        editStamp++
        val count = sectionCounts[sectionIndex] +
            (if (block != Blocks.AIR) 1 else 0) -
            (if (old != Blocks.AIR) 1 else 0)
        if (count <= 0) {
            // Dug/carved completely empty: free the section so
            // topY() drops and meshing stops scanning empty sky.
            sections[sectionIndex] = null
            sectionCounts[sectionIndex] = 0
            if (sectionIndex == highestSection) {
                var i = sectionIndex - 1
                while (i >= 0 && sections[i] == null &&
                    packed[i] == null) i--
                highestSection = i
            }
        } else {
            sectionCounts[sectionIndex] = count
        }
        if (block != Blocks.AIR) {
            if (y > columnTops[col]) columnTops[col] = y
        } else if (y == columnTops[col]) {
            rescanColumnTop(col and 15, col shr 4, y - 1)
        }
    }

    /** Local-coordinate read (v1.39.0): same cell as the index
     *  operator without the index division/modulo per call. */
    inline fun getLocal(lx: Int, y: Int, lz: Int): Int =
        cellInSection(
            y shr 4, ((y and 15) shl 8) or (lz shl 4) or lx
        )

    /**
     * Local-coordinate write; semantics identical to [set]
     * (v1.41.0: straight into setCell — the old form rebuilt
     * the flat index and let set() divide it back apart).
     */
    fun setLocal(lx: Int, y: Int, lz: Int, block: Int) {
        setCell(
            y shr 4, ((y and 15) shl 8) or (lz shl 4) or lx,
            y, (lz shl 4) or lx, block
        )
    }

    /**
     * Fill one column range with a single block (v1.39.0):
     * generation wrote the deep stone layer and the water layer
     * cell by cell through the generic [set] — tens of thousands
     * of section lookups, count updates and column-top compares
     * per peak chunk. This writes section arrays directly and
     * settles counts/tops once per section, with exactly the
     * end state repeated [set] calls would leave (including
     * freeing a section filled with air). Range is clamped to
     * the world height; empty ranges do nothing.
     */
    fun fillColumn(lx: Int, lz: Int, fromY: Int, toY: Int, block: Int) {
        if (block < 0 || block > Blocks.MAX_ID) return
        val lo = maxOf(0, fromY)
        val hi = minOf(World.HEIGHT - 1, toY)
        if (lo > hi) return
        val col = (lz shl 4) or lx
        var changed = false
        var y = lo
        while (y <= hi) {
            // SECTION is 16 (v1.64.0): shifts, and the
            // in-section index advances by one layer (256)
            // per row instead of a modulo and two
            // multiplies per cell — the deep-stone fill
            // runs this over ~100k cells on a peak chunk.
            val sectionIndex = y shr 4
            val sectionEnd = minOf(
                hi, ((sectionIndex + 1) shl 4) - 1
            )
            var section = sections[sectionIndex]
            if (section == null && packed[sectionIndex] != null) {
                section = unpackSection(sectionIndex)
            }
            if (section == null) {
                if (block == Blocks.AIR) {
                    y = sectionEnd + 1
                    continue
                }
                section = ShortArray(World.SECTION * 16 * 16)
                sections[sectionIndex] = section
                if (sectionIndex > highestSection) {
                    highestSection = sectionIndex
                }
            }
            var count = sectionCounts[sectionIndex]
            var local = ((y and 15) shl 8) or col
            var yy = y
            while (yy <= sectionEnd) {
                val old = section[local].toInt()
                if (old != block) {
                    changed = true
                    section[local] = block.toShort()
                    count += (if (block != Blocks.AIR) 1 else 0) -
                        (if (old != Blocks.AIR) 1 else 0)
                }
                local += 256
                yy++
            }
            if (count <= 0) {
                sections[sectionIndex] = null
                sectionCounts[sectionIndex] = 0
                if (sectionIndex == highestSection) {
                    var i = sectionIndex - 1
                    while (i >= 0 && sections[i] == null &&
                    packed[i] == null) i--
                    highestSection = i
                }
            } else {
                sectionCounts[sectionIndex] = count
            }
            y = sectionEnd + 1
        }
        if (block != Blocks.AIR) {
            if (hi > columnTops[col]) columnTops[col] = hi
        } else if ((columnTops[col] >= lo && columnTops[col] <= hi)) {
            rescanColumnTop(lx, lz, lo - 1)
        }
        if (changed) editStamp++
    }

    /** All allocated sections concatenated (tests/diagnostics). */
    fun snapshot(): ShortArray {
        val out = ShortArray(sectionCount() * World.SECTION * 16 * 16)
        var at = 0
        val secCount = sections.size
        var i = -1
        while (++i < secCount) {
            val section = sections[i]
            val p = packed[i]
            if (section != null) {
                section.copyInto(out, at)
                at += section.size
            } else if (p != null) {
                // Cursor decode (v1.90.0).
                p.decodeInto(out, at)
                at += World.SECTION * 16 * 16
            }
        }
        return out
    }

    /** Highest allocated section top y, or -1 when empty. */
    fun topY(): Int =
        if (highestSection < 0) {
            -1
        } else {
            highestSection * World.SECTION + World.SECTION - 1
        }

    /**
     * Highest non-air y in the whole column, or -1 when empty
     * (v1.48.0). Meshing snapshots used [topY], so up to 15
     * layers of pure air rode along in every snapshot: zeroing,
     * JNI length, native validation scan and the mesher y loop
     * all paid for the section rounding (probe: snapshots
     * averaged 4-6KB of air, 8-23%). The 256-entry column-top
     * scan here is far cheaper than one air layer (324 cells).
     */
    fun actualTopY(): Int {
        // Stamp-keyed cache (v1.91.0): neighbour remeshes
        // snapshot the same centre repeatedly, and the
        // 256-entry scan was pure repetition between
        // edits. The stamp is read before the scan, so a
        // concurrent edit leaves a stale-stamp entry the
        // next call discards.
        val stamp = editStamp
        if (stamp == actualTopCacheStamp) {
            return actualTopCache
        }
        var top = -1
        for (t in columnTops) if (t > top) top = t
        actualTopCache = top
        actualTopCacheStamp = stamp
        return top
    }

    /** Deep copy for background meshing (v1.9.0): edits after the copy
     *  never leak into a mesh that is already being built. */
    fun copy(): ChunkColumn {
        val out = ChunkColumn()
        val secCount = sections.size
        var i = -1
        while (++i < secCount) {
            out.sections[i] = sections[i]?.copyOf()
            // Packed sections are immutable (v1.89.0):
            // sharing is safe, a write on either column
            // unpacks into its own array.
            out.packed[i] = packed[i]
        }
        sectionCounts.copyInto(out.sectionCounts)
        columnTops.copyInto(out.columnTops)
        out.highestSection = highestSection
        return out
    }

    /**
     * Shift every cell up by [offset] rows in place (v1.75.0
     * deep-underground worlds): whole sections move by
     * reference when the offset is section-aligned, otherwise
     * rows copy with arraycopy — never cell by cell. Cells
     * pushed past the world top drop. Counts and column tops
     * end exactly as repeated writes would leave them.
     */
    fun shiftUp(offset: Int) {
        if (offset <= 0) return
        // Generation-time only (pre-compact in practice);
        // unpack defensively so the moves below see the
        // flat form they were written against (v1.89.0).
        // Shift scan hoist (v6.276.0): counts
        // once, no indices ranges.
        val packedCount = packed.size
        var pi = -1
        while (++pi < packedCount) {
            if (packed[pi] != null) unpackSection(pi)
        }
        val secShift = offset shr 4
        val rowShift = offset and 15
        val old = sections.copyOf()
        sections.fill(null)
        sectionCounts.fill(0)
        highestSection = -1
        val oldCount = old.size
        var oi = -1
        while (++oi < oldCount) {
            val src = old[oi] ?: continue
            val dstIndex = oi + secShift
            if (dstIndex >= sections.size) continue
            if (rowShift == 0) {
                sections[dstIndex] = src
            } else {
                val dst = sections[dstIndex]
                    ?: ShortArray(World.SECTION * 16 * 16).also {
                        sections[dstIndex] = it
                    }
                // Rows rowShift..15 of dst = rows
                // 0..15-rowShift of src.
                src.copyInto(
                    dst, rowShift * 256, 0,
                    (16 - rowShift) * 256
                )
                val nextIndex = dstIndex + 1
                if (nextIndex < sections.size) {
                    val next = sections[nextIndex]
                        ?: ShortArray(
                            World.SECTION * 16 * 16
                        ).also { sections[nextIndex] = it }
                    src.copyInto(
                        next, 0, (16 - rowShift) * 256,
                        16 * 256
                    )
                }
            }
            if (dstIndex > highestSection) {
                highestSection = dstIndex
            }
            if (rowShift != 0 && dstIndex + 1 <
                sections.size && dstIndex + 1 > highestSection
            ) {
                highestSection = dstIndex + 1
            }
        }
        // Settle counts / highest section exactly.
        var hi = -1
        val secCount = sections.size
        var i = -1
        while (++i < secCount) {
            val sec = sections[i] ?: continue
            var n = 0
            for (v in sec) if (v.toInt() != Blocks.AIR) n++
            if (n == 0) {
                sections[i] = null
            } else {
                sectionCounts[i] = n
                hi = i
            }
        }
        highestSection = hi
        val topCount = columnTops.size
        var ti = -1
        while (++ti < topCount) {
            val t = columnTops[ti]
            columnTops[ti] = if (t < 0) {
                -1
            } else {
                minOf(World.HEIGHT - 1, t + offset)
            }
        }
        // Tops moved without an editStamp bump: drop the
        // actualTopY cache (v1.91.0).
        actualTopCacheStamp = -1
    }

    /** Per-thread palette scratch for [packSection]:
     *  stamp/index tables over the id space, so packing
     *  allocates only the palette and data it keeps. */
    private class PackScratch {
        val seenStamp = IntArray(Blocks.MAX_ID + 1)
        val seenIndex = IntArray(Blocks.MAX_ID + 1)
        val palette = ShortArray(64)
        var stamp = 0
    }

    companion object {
        private val packScratch =
            ThreadLocal.withInitial { PackScratch() }
    }
}

/**
 * Immutable voxel snapshot for background meshing (v1.9.0): the centre
 * chunk plus its four neighbours (missing neighbours read as opaque
 * stone since v4.8.0, so interior faces are culled instead of
 * x-raying the mountain cross-section).
 */
class ChunkSnapshot(
    val cx: Int,
    val cz: Int,
    private val centre: ChunkColumn,
    private val neighbours: Map<Long, ChunkColumn>
) {
    // Actual highest block, not the section-rounded top
    // (v1.48.0): same value the flat snapshot uses, so both
    // snapshot paths export identical arrays.
    val topY: Int get() = centre.actualTopY()

    fun get(x: Int, y: Int, z: Int): Int {
        if (y < 0) return Blocks.STONE
        if (y >= World.HEIGHT) return Blocks.AIR
        // CHUNK is 16: shifts/masks are floorDiv/floorMod
        // exactly, negatives included (v1.41.0).
        val chunkX = x shr 4
        val chunkZ = z shr 4
        val data = if (chunkX == cx && chunkZ == cz) {
            centre
        } else {
            neighbours[
                (chunkX.toLong() shl 32) or (chunkZ.toLong() and 0xFFFFFFFFL)
            ] ?: return Blocks.STONE
        }
        return data.getLocal(x and 15, y, z and 15)
    }

    /**
     * Flatten for the C++ mesher (v1.16.0): 18x18 columns (centre plus
     * one-block border), y from -1 to topY+1, index
     * ((y+1)*18 + (z+1))*18 + (x+1) in chunk-local coordinates.
     * Runs on the meshing worker thread, never the GL thread.
     */
    fun exportFlat(): ShortArray {
        val top = topY
        val out = ShortArray(18 * (top + 3) * 18)
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        var at = 0
        for (y in -1..top + 1) {
            for (lz in -1..World.CHUNK) {
                for (lx in -1..World.CHUNK) {
                    out[at++] = get(x0 + lx, y, z0 + lz).toShort()
                }
            }
        }
        return out
    }
}

/**
 * Flattened meshing snapshot (v1.16.0): centre chunk plus the
 * one-block border the mesher can query, read straight out of the
 * live columns on the GL thread. The old snapshot deep-copied the
 * centre and all four neighbours (tens of KB per submission) even
 * though only border columns of the neighbours are ever read; this
 * copies ~13KB with row copies and no neighbour copies at all.
 * Layout matches the C++ core: 18x(topY+3)x18, index
 * ((y+1)*18 + (lz+1))*18 + (lx+1), lx/lz in -1..16.
 */
class FlatChunkSnapshot(
    val cx: Int,
    val cz: Int,
    val topY: Int,
    val blocks: ShortArray
) {
    private val released = AtomicBoolean(false)

    /** Block at chunk-local [lx]/[lz] (-1..16) and world [y]. */
    inline fun getLocal(lx: Int, y: Int, lz: Int): Int {
        if (y < -1 || y > topY + 1) return Blocks.AIR
        return blocks[((y + 1) * 18 + (lz + 1)) * 18 + (lx + 1)]
            .toInt()
    }

    /**
     * Border-plane hashes (v3.9.0): one per side
     * (W, E, N, S), over the neighbour touching
     * plane exactly as captured (missing neighbour =
     * air plane), y 0..topY+1, along-axis inner.
     * [World.borderPlaneHash] walks the live
     * neighbour column in the same order, so equal
     * planes hash equal. Worker thread, before
     * [release].
     */
    fun borderHashes(): LongArray {
        val out = LongArray(4)
        for (side in 0..3) {
            var h = ChunkPipeline.BORDER_HASH_SEED
            for (y in 0..topY + 1) {
                for (along in 0 until World.CHUNK) {
                    val id = when (side) {
                        ChunkPipeline.SIDE_WEST ->
                            getLocal(-1, y, along)
                        ChunkPipeline.SIDE_EAST ->
                            getLocal(World.CHUNK, y, along)
                        ChunkPipeline.SIDE_NORTH ->
                            getLocal(along, y, -1)
                        else ->
                            getLocal(along, y, World.CHUNK)
                    }
                    h = ChunkPipeline.borderHashMix(h, id)
                }
            }
            out[side] = h
        }
        return out
    }

    /**
     * Return the backing array to [SnapshotPool] (v1.50.0).
     * Idempotent: a double release must never hand the same
     * array to two borrowers at once. After release the
     * snapshot must not be read again.
     */
    fun release() {
        if (released.compareAndSet(false, true)) {
            SnapshotPool.giveBack(blocks)
        }
    }
}

/**
 * Exact-size bucket pool for flat snapshot arrays (v1.50.0).
 * Every mesh submission used to allocate a fresh
 * 18x(topY+3)x18 ShortArray on the GL thread and drop it
 * after the worker meshed it — tens of KB per submission,
 * dozens of submissions a second while streaming, all of it
 * GC churn on the frame path. Buckets are keyed by layer
 * count (topY + 3) and only same-size arrays are reused, so
 * the native mesher's length checks see exactly the array
 * shape they always did. Borrowed arrays are NOT
 * zero-filled (v1.84.0): the whole-array fill wrote
 * 45545 cells at depth 128 (102073 at depth 312) on
 * the GL thread per submission, and the snapshot copy
 * then overwrote nearly all of them. The one borrower,
 * chunkFlatSnapshot, now explicitly zeroes only the
 * cells it does not write (bottom layer, corners,
 * centre top layer, missing sections/borders, about
 * 1142 cells at depth 128); a poisoned-pool unit test
 * pins cell-for-cell equality. Caps keep the pool from
 * pinning memory: at most [MAX_PER_BUCKET] per size and
 * [MAX_TOTAL] arrays overall; surplus releases are dropped
 * for the GC. Borrow runs on the GL thread, release on
 * meshing workers, hence the concurrent queues; the caps
 * are approximate under races, which only affects how much
 * is retained, never correctness.
 */
object SnapshotPool {
    // Caps (v1.88.0): at most 4 mesh workers borrow
    // at once, so 48 retained arrays (about 4.7MB at
    // 160 layers) only padded the heap the guard
    // judges. 24 total / 4 per bucket halves the
    // worst retention (about 2.4MB) with the same
    // reuse for every worker.
    // Caps lowered again (v3.4.0 heap): 12 total /
    // 2 per bucket still covers every mesh worker's
    // next borrow; worst retention halves again.
    const val MAX_PER_BUCKET = 2
    const val MAX_TOTAL = 12

    private val buckets =
        ConcurrentHashMap<Int, ConcurrentLinkedQueue<ShortArray>>()
    private val pooled = AtomicInteger(0)
    private val borrows = AtomicInteger(0)
    private val reuses = AtomicInteger(0)

    /**
     * Array of exactly 18 x [layers] x 18, contents
     * unspecified on reuse (v1.84.0): the borrower
     * writes or explicitly zeroes every cell.
     */
    fun borrow(layers: Int): ShortArray {
        borrows.incrementAndGet()
        val queue = buckets[layers]
        val reused = queue?.poll()
        if (reused != null) {
            pooled.decrementAndGet()
            reuses.incrementAndGet()
            return reused
        }
        return ShortArray(18 * layers * 18)
    }

    /** Offer an array back; dropped when the caps are full. */
    fun giveBack(blocks: ShortArray) {
        if (blocks.size % (18 * 18) != 0) return
        val layers = blocks.size / (18 * 18)
        val queue = buckets.computeIfAbsent(layers) {
            ConcurrentLinkedQueue()
        }
        if (queue.size >= MAX_PER_BUCKET) return
        if (pooled.incrementAndGet() > MAX_TOTAL) {
            pooled.decrementAndGet()
            return
        }
        queue.offer(blocks)
    }

    /** "borrows/reuses/pooled" counters (tests/diagnostics). */
    fun stats(): String =
        borrows.get().toString() + "/" + reuses.get() +
            "/" + pooled.get()

    /** Bytes retained in pooled arrays (v1.88.0
     *  heap composition): layers x 18x18 shorts. */
    fun pooledBytes(): Long {
        var bytes = 0L
        for ((layers, queue) in buckets) {
            bytes += queue.size.toLong() *
                layers * 18L * 18L * 2L
        }
        return bytes
    }

    /**
     * Drop every pooled array (v3.4.0 heap critical
     * tier): retained snapshots are pure cache, the
     * next borrow reallocates. Returns bytes freed
     * (estimate) for the heapParts line.
     */
    fun drain(): Long {
        val bytes = pooledBytes()
        for (queue in buckets.values) queue.clear()
        pooled.set(0)
        return bytes
    }

    fun borrowCount(): Int = borrows.get()
    fun reuseCount(): Int = reuses.get()
    fun pooledCount(): Int = pooled.get()
}

/**
 * Infinite voxel world: 16x16 chunk columns, [HEIGHT] blocks tall
 * (vertical sections, see [ChunkColumn]), generated deterministically
 * from the seed wherever the player goes. Only chunks near the player
 * are kept in memory; player edits are stored per chunk separately, so
 * an unloaded chunk regenerates identically and reapplies its edits.
 *
 * Coordinates are global block coordinates (Int range); chunk coordinates
 * are floorDiv(block, 16), so negative coordinates work everywhere.
 */
/** Exaggerated-terrain level scale (v1.24.0): slider 0.1..10,
 *  default 0.3 = the previous exaggerated terrain exactly. */
object TerrainScale {
    const val MIN_LEVEL = 0.1f
    const val MAX_LEVEL = 10f
    const val DEFAULT_LEVEL = 0.3f

    fun clampLevel(level: Float): Float =
        if (level.isNaN() || level.isInfinite()) DEFAULT_LEVEL
        else level.coerceIn(MIN_LEVEL, MAX_LEVEL)

    /**
     * Height/feature factor: 0.1 -> 0.35 (still exaggerated),
     * 0.3 -> 1.0 (previous terrain), 10 -> 3.2 (clamped so the
     * 512-block world and frame rate survive).
     */
    fun factor(level: Float): Float {
        val l = clampLevel(level)
        return if (l <= DEFAULT_LEVEL) {
            val t = kotlin.math.ln(l / MIN_LEVEL) /
                kotlin.math.ln(DEFAULT_LEVEL / MIN_LEVEL)
            0.35f + 0.65f * t
        } else {
            val t = kotlin.math.ln(l / DEFAULT_LEVEL) /
                kotlin.math.ln(MAX_LEVEL / DEFAULT_LEVEL)
            1f + 2.2f * t
        }
    }

    /**
     * Generator v9 factor (v1.25.0 boost): same gentle low end and
     * 0.3 -> 1.0, but the top end truly lets go: 10 -> 5.2 with a
     * t^1.15 curve so mid levels stay tame. v8 saves keep the
     * frozen [factor] formula above.
     */
    fun factorV9(level: Float): Float {
        val l = clampLevel(level)
        return if (l <= DEFAULT_LEVEL) {
            factor(l)
        } else {
            val t = kotlin.math.ln(l / DEFAULT_LEVEL) /
                kotlin.math.ln(MAX_LEVEL / DEFAULT_LEVEL)
            1f + 4.2f * kotlin.math.exp(1.15 * kotlin.math.ln(t)).toFloat()
        }
    }

    /** Slider position 0..1 (log scale) <-> level. */
    fun levelToSlider(level: Float): Float =
        (kotlin.math.ln(clampLevel(level) / MIN_LEVEL) /
            kotlin.math.ln(MAX_LEVEL / MIN_LEVEL)).toFloat()

    fun sliderToLevel(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return clampLevel(
            (MIN_LEVEL * kotlin.math.exp(
                c * kotlin.math.ln(MAX_LEVEL / MIN_LEVEL)
            )).toFloat()
        )
    }

    fun label(level: Float): String {
        val l = clampLevel(level)
        return if (l < 1f) String.format(java.util.Locale.US, "%.1f", l)
        else String.format(java.util.Locale.US, "%.1f", l)
    }

    /** Underground depths by slider band (v1.75.0). */
    val DEPTHS = intArrayOf(128, 160, 208, 256, 312)

    /** Legacy worlds: sea level 15 over bedrock at y=0. */
    const val LEGACY_DEPTH = 15

    /**
     * Underground depth for a new save (v1.75.0): depth is
     * sea level to bedrock in blocks. Exaggeration off or
     * level <= 0.3 (the default) -> 128, then 160 / 208 /
     * 256, and past 6 -> 312.
     */
    fun depthFor(exaggerated: Boolean, level: Float): Int {
        if (!exaggerated) return DEPTHS[0]
        val l = clampLevel(level)
        return when {
            l <= 0.3f -> DEPTHS[0]
            l <= 1f -> DEPTHS[1]
            l <= 3f -> DEPTHS[2]
            l <= 6f -> DEPTHS[3]
            else -> DEPTHS[4]
        }
    }

    /** Slider band index 0..4 for [depthFor]'s table.
     *  Direct when (v6.380.0): no table scan. */
    fun depthBand(exaggerated: Boolean, level: Float): Int {
        if (!exaggerated) return 0
        val l = clampLevel(level)
        return when {
            l <= 0.3f -> 0
            l <= 1f -> 1
            l <= 3f -> 2
            l <= 6f -> 3
            else -> 4
        }
    }

    /** Clamp a stored depth to a legal value (v1.75.0).
     *  Direct when (v6.380.0): midpoint bands, ties keep
     *  the smaller depth like the old minByOrNull. */
    fun clampDepth(depth: Int): Int = when {
        depth <= LEGACY_DEPTH -> LEGACY_DEPTH
        depth <= 144 -> 128
        depth <= 184 -> 160
        depth <= 232 -> 208
        depth <= 284 -> 256
        else -> 312
    }
}

/**
 * Deep underground strata (v1.75.0, generator v12): four
 * layers scaled by the save's underground depth. Layer
 * bounds, ore rates and cave thresholds live here once;
 * generation and the slider help window both read this
 * table, so displayed numbers are the real parameters.
 * y runs 1 (above bedrock) to depth (sea level).
 */
object Underground {
    /** One stratum: [fromY]..[toY] inclusive at a depth. */
    class Layer(
        val name: String,
        val fromY: Int,
        val toY: Int,
        /** Ore chances per solid cell, 0..1. */
        val coal: Float,
        val iron: Float,
        val gold: Float,
        val crystal: Float,
        val ember: Float,
        // Ore expansion (v6.3.0, generator v35);
        // zero in every pre-v35 table.
        val copper: Float = 0f,
        val azure: Float = 0f,
        val starlight: Float = 0f,
        val jade: Float = 0f,
        val yaoDiamond: Float = 0f,
        /** Cave noise threshold; lower = more cave. */
        val caveThreshold: Float,
        val stalactite: Boolean,
        val lava: Boolean
    )

    /** Lava layer top (bottom sixteenth of the depth). */
    fun lavaTop(depth: Int): Int = maxOf(2, depth / 16)
    /** Deep-ore layer top (three eighths). */
    fun deepTop(depth: Int): Int = depth * 3 / 8
    /** Cavern layer top (three quarters). */
    fun cavernTop(depth: Int): Int = depth * 3 / 4

    /**
     * The four layers at [depth], bottom first.
     * Generator v35+ (v6.3.0) uses the depth-layered
     * ore table: shallow coal/copper, mid iron/gold/
     * azure, deep starlight/jade, lava-layer-only
     * rare yao diamond, and crystal cut hard (it was
     * everywhere). Older generators keep the exact
     * old table, so old saves never change.
     */
    fun layers(
        depth: Int, generatorVersion: Int = 0
    ): List<Layer> = if (generatorVersion >= 35) {
        listOf(
            Layer(
                "熔岩层", 1, lavaTop(depth),
                coal = 0f, iron = 0.003f, gold = 0.004f,
                crystal = 0.004f, ember = 0.008f,
                starlight = 0.004f, jade = 0.003f,
                yaoDiamond = 0.0012f,
                caveThreshold = 0.84f,
                stalactite = false, lava = true
            ),
            Layer(
                "深层矿层", lavaTop(depth) + 1, deepTop(depth),
                coal = 0.004f, iron = 0.008f, gold = 0.006f,
                crystal = 0.003f, ember = 0f,
                azure = 0.005f, starlight = 0.003f,
                jade = 0.002f,
                caveThreshold = 0.82f,
                stalactite = true, lava = false
            ),
            Layer(
                "溶洞层", deepTop(depth) + 1, cavernTop(depth),
                coal = 0.010f, iron = 0.010f, gold = 0.003f,
                crystal = 0.001f, ember = 0f,
                copper = 0.008f, azure = 0.004f,
                caveThreshold = 0.80f,
                stalactite = true, lava = false
            ),
            Layer(
                "浅层", cavernTop(depth) + 1, depth,
                coal = 0.016f, iron = 0.006f, gold = 0.0005f,
                crystal = 0f, ember = 0f,
                copper = 0.012f,
                caveThreshold = 0.845f,
                stalactite = false, lava = false
            )
        )
    } else listOf(
        Layer(
            "熔岩层", 1, lavaTop(depth),
            coal = 0f, iron = 0.004f, gold = 0.004f,
            crystal = 0.008f, ember = 0.010f,
            caveThreshold = 0.84f,
            stalactite = false, lava = true
        ),
        Layer(
            "深层矿层", lavaTop(depth) + 1, deepTop(depth),
            coal = 0.006f, iron = 0.010f, gold = 0.008f,
            crystal = 0.007f, ember = 0f,
            caveThreshold = 0.82f,
            stalactite = true, lava = false
        ),
        Layer(
            "溶洞层", deepTop(depth) + 1, cavernTop(depth),
            coal = 0.012f, iron = 0.012f, gold = 0.004f,
            crystal = 0.002f, ember = 0f,
            caveThreshold = 0.80f,
            stalactite = true, lava = false
        ),
        Layer(
            "浅层", cavernTop(depth) + 1, depth,
            coal = 0.020f, iron = 0.010f, gold = 0.001f,
            crystal = 0f, ember = 0f,
            caveThreshold = 0.845f,
            stalactite = false, lava = false
        )
    )

    /** Layer index 0..3 for a y at [depth]. */
    fun layerIndex(depth: Int, y: Int): Int = when {
        y <= lavaTop(depth) -> 0
        y <= deepTop(depth) -> 1
        y <= cavernTop(depth) -> 2
        else -> 3
    }
}

/**
 * Stone-forest layout (v1.77.0, generator v13): the old
 * per-cell dice put a 1x1 pillar on 3.4-7.7% of stone-
 * forest ground with no minimum spacing, so pillars
 * stood in bamboo-like rows. V13 places at most one
 * pillar per 11x11 layout cell with the centre jittered
 * to 3..7, so centres are always at least 7 apart;
 * 3x3-cell cluster blocks are ~41% left empty as open
 * ground, and pillars are chunky tapered spires in
 * three height bands instead of equal thin rods.
 * Pure functions of hash values so tests can sample the
 * distribution; the world supplies seeded hashes.
 */
object StoneForest {
    const val CELL = 11
    const val CLUSTER_CELLS = 3

    /** Cluster block (33x33) carries pillars at all. */
    fun clusterActive(h: Float): Boolean = h > 0.42f

    /** Per-cell pillar chance inside an active cluster. */
    fun existProb(ex: Float): Float =
        (0.55f + 0.10f * ex).coerceAtMost(0.90f)

    /** Centre offset inside the layout cell, 3..7. */
    fun jitter(h: Float): Int =
        3 + (h * 5f).toInt().coerceIn(0, 4)

    /** Open-ground boulder chance per layout cell. */
    fun boulderAt(h: Float): Boolean = h > 0.93f

    /**
     * Height bands: ~30% low 4-7, ~45% mid from 8,
     * ~25% tall from 16; exaggeration stretches the
     * mid/tall bands, capped near 38.
     */
    fun height(q: Float, t: Float, ex: Float): Int =
        when {
            q < 0.30f -> 4 + (t * 4f).toInt().coerceIn(0, 3)
            q < 0.75f -> 8 + (t * (7f + 2f * ex)).toInt()
            else -> (16f + 2f * ex + t * (10f + 3f * ex))
                .toInt()
        }

    /** Base shape: 0 diamond r1, 1 square 2x2,
     *  2 diamond r2, 3 square 3x3. */
    fun shape(s: Float): Int = when {
        s < 0.40f -> 0
        s < 0.65f -> 1
        s < 0.85f -> 2
        else -> 3
    }

    private fun diamond(r: Int): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        for (dx in -r..r) for (dz in -r..r) {
            if (kotlin.math.abs(dx) + kotlin.math.abs(dz) <= r) {
                out.add(dx to dz)
            }
        }
        return out
    }

    private fun square(n: Int): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        val lo = -(n / 2)
        for (dx in lo until lo + n) {
            for (dz in lo until lo + n) out.add(dx to dz)
        }
        return out
    }

    /** Full base footprint offsets for [shape]. */
    fun baseCells(shape: Int): List<Pair<Int, Int>> =
        when (shape) {
            0 -> diamond(1)
            1 -> square(2)
            2 -> diamond(2)
            else -> square(3)
        }

    /**
     * Footprint at height [dy] of a pillar [tall] high:
     * full base for the lower 60%, inner footprint to
     * 85%, single centre above, so spires taper instead
     * of running as equal rods.
     */
    fun cellsAt(
        shape: Int, dy: Int, tall: Int
    ): List<Pair<Int, Int>> {
        val frac = if (tall <= 0) 1f else dy.toFloat() / tall
        return when {
            frac >= 0.85f -> listOf(0 to 0)
            frac >= 0.60f -> when (shape) {
                2 -> diamond(1)
                3 -> diamond(1)
                else -> listOf(0 to 0)
            }
            else -> baseCells(shape)
        }
    }
}

class World(
    val seed: Long,
    /** 1 = legacy formula (old saves, never changes);
     *  2 = warped/ridged terrain (v1.3.0, preserved for its saves);
     *  3 = volumetric mountains/valleys/snow plateaus (v1.10.0);
     *  4 = transition bands + decorations (v1.13.0);
     *  5 = rivers + ecology details (v1.15.0);
     *  6 = village house types (v1.17.0);
     *  7 = waterfalls (v1.18.0);
     *  8 = rainforest + exaggeration slider (v1.24.0);
     *  9 = fifteen ecosystems (v1.25.0);
     *  10 = wider ecosystem patches (v1.27.0);
     *  11 = village square: plaza, market stall, well and lamp
     *  posts (v1.36.0; terrain formula identical to v10);
     *  12 = deep underground (v1.75.0; surface formula
     *  identical to v11, shifted up by the depth);
     *  13 = spaced stone-forest spires (v1.77.0; surface
     *  and depth identical to v12);
     *  14 = forest mansions + giant ground pattern
     *  (v1.86.0; surface formula identical to v13, the
     *  pattern carves its band and mansions stamp like
     *  villages, old saves never change);
     *  15 = 32 ecosystems (v3.4.0; climate-centre
     *  scoring, twelve new biomes, round volcano cone,
     *  crystal cave; new saves only);
     *  16 = watchtowers (v4.2.0; terrain formula
     *  identical to v15, towers stamp like mansions,
     *  old saves never change);
     *  17 = expedition sites (v4.3.0; terrain formula
     *  identical to v16, seven discoverable places
     *  stamp after the deep fill, old saves frozen);
     *  18 = natural deepening (v4.5.0; biome field
     *  identical to v17, climate snow line, riverbank
     *  green belts, shore/arid transitions, moisture
     *  vegetation and ecotone tree mixing grade the
     *  surface and planting, old saves frozen);
     *  19 = aspect and understory (v4.6.0; biome field
     *  identical to v18, slope aspect grades snow,
     *  moisture and planting, ground cover follows
     *  moisture and riverbanks, reed fringe on low
     *  banks, old saves frozen);
     *  20 = landform microclimate (v4.7.0; biome field
     *  identical to v19, scree aprons, frost hollows,
     *  floodplain silt and alpine bloom, old saves
     *  frozen).
     *  Each version is only for saves created with it; older
     *  formulas never change. */
    val generatorVersion: Int = 1,
    /** Exaggerated terrain (only meaningful with generator v2). */
    val exaggerated: Boolean = false,
    /** Exaggerated level 0.1..10 (generator v8+, default 0.3). */
    val exaggeratedLevel: Float = TerrainScale.DEFAULT_LEVEL,
    /** 0 = main world, 1 = star-sand dimension (v1.20.0). The
     *  dimension is a separate World instance with its own seed and
     *  edits, so chunk pipeline and save data never mix. */
    val dimension: Int = 0,
    /** Underground depth, sea to bedrock (v1.75.0, generator
     *  v12 new saves: 128/160/208/256/312 by slider band).
     *  Older generators and the dimension ignore it and keep
     *  sea level 15 exactly. */
    val undergroundDepth: Int = TerrainScale.LEGACY_DEPTH,
    /** Abstract stacking (v3.4.0, generator v15 +
     *  exaggerated only): share of land stacked with a
     *  contrasting biome layer, 0 = off. Area scales
     *  district size, layers/layerHeight set the
     *  height-band stacking. New saves only. */
    val abstractProb: Float = 0f,
    val abstractArea: Float = 1f,
    val abstractLayers: Int = 3,
    val abstractLayerHeight: Int = 18,
    /** Real-Earth template id (v6.8.0): 0 = procedural,
     *  1 = Iceland natural skeleton. New saves only. */
    val earthTemplate: Int = EarthTemplate.NONE,
    /** Template generation scale (v6.10.0). */
    val earthScale: Float = 1f
) {
    val isEarth: Boolean
        get() = (earthTemplate == EarthTemplate.ICELAND ||
            earthTemplate == EarthTemplate.BEIJING ||
            earthTemplate == EarthTemplate.BEIJING5 ||
            earthTemplate == EarthTemplate.SHANGHAI) &&
            dimension == 0

    /**
     * City template (Beijing ring2/ring5, Shanghai
     * inner ring v6.22.0): one vector city engine,
     * superflat, template data only. The legacy
     * name stays for the many call sites.
     */
    val isEarth1to1: Boolean
        get() = earthTemplate == Earth1to1.TEMPLATE_ID &&
            dimension == 0

    val isBeijing: Boolean
        get() = (earthTemplate == EarthTemplate.BEIJING ||
            earthTemplate == EarthTemplate.BEIJING5 ||
            earthTemplate == EarthTemplate.SHANGHAI) &&
            dimension == 0
    val isDimension: Boolean get() = dimension == 1

    /** Sea level y of this world (v1.75.0). */
    val seaLevel: Int = if (
        generatorVersion >= 12 && dimension == 0
    ) {
        TerrainScale.clampDepth(undergroundDepth)
            .coerceAtLeast(TerrainScale.DEPTHS[0])
    } else {
        SEA
    }

    /** Surface shift over the legacy formula (v1.75.0). */
    val yOffset: Int = seaLevel - SEA

    /**
     * Exaggeration factor k: 0 = normal terrain, 1 = the classic
     * exaggerated terrain, generator v8 scales it by the slider.
     * Older generators keep k = 0/1 so their formulas are exact.
     */
    /**
     * Cached at construction (v1.31.0): the factor runs ln/exp
     * and exK() is called several times per generated column
     * (temperature, humidity, snow line, biome, height), so a
     * chunk paid thousands of transcendental calls for one
     * constant. Inputs are immutable; the cached float is the
     * exact value the formula returns, terrain unchanged.
     */
    @PublishedApi internal val exKCached: Float = when {
        !exaggerated -> 0f
        // v15 (v3.4.0): exaggerated generator one notch
        // stronger again, new saves only.
        generatorVersion >= 15 ->
            TerrainScale.factorV9(exaggeratedLevel) * 1.18f
        generatorVersion >= 9 ->
            TerrainScale.factorV9(exaggeratedLevel)
        generatorVersion >= 8 -> TerrainScale.factor(exaggeratedLevel)
        else -> 1f
    }

    inline fun exK(): Float = exKCached

    // Climate stretch factors (v1.70.0): temperatureAt /
    // humidityAt run per sampling-grid cell and recomputed
    // (1 + c * k) every call for a per-world constant.
    // Same expressions, same float values, computed once.
    @PublishedApi internal val tempStretch: Float = 1f + 0.55f * exKCached
    @PublishedApi internal val humidityStretch: Float = 1f + 0.45f * exKCached

    // Height-formula world constants (v1.97.0):
    // terrainHeightV3 / ecoHeightAdjust /
    // plateauMask recomputed these per sampling
    // cell (576 a chunk, plus every far-terrain
    // corner and cell) though they depend only on
    // constructor inputs. Same expressions, same
    // float values, computed once.
    private val plateauEdge: Float =
        0.64f - 0.06f * exKCached.coerceAtMost(1.5f)
    // Plateau mask bounds once (v2.1.0):
    // plateauMask divided (edge - 0.282f) / 0.72f
    // and added edge + 0.18f for every sampled
    // cell (576 a chunk, plus far terrain and
    // isPlateau) though the edge depends only on
    // constructor inputs. Same expressions, same
    // float values, computed once.
    private val plateauSkipBound: Float =
        (plateauEdge - 0.282f) / 0.72f
    private val plateauEdgeHi: Float = plateauEdge + 0.18f
    private val v3WarpAmp: Float = 34f + 22f *
        exKCached.coerceAtMost(
            if (generatorVersion >= 9) 3f else 2f
        )
    private val v3RidgeFreq: Float =
        0.0052f - 0.001f * exKCached.coerceAtMost(1.5f)
    private val v3Uplift: Float = 24f + 34f * exKCached
    private val v3CrestHeight: Float = 34f + 58f * exKCached
    private val v3WarmLevel: Float = if (
        generatorVersion >= 4
    ) {
        34f + 44f * exKCached
    } else {
        37f + 41f * exKCached
    }
    private val v3ColdLevel: Float = if (
        generatorVersion >= 4
    ) {
        44f + 60f * exKCached
    } else {
        50f + 54f * exKCached
    }
    private val v3CanyonCap: Float =
        exKCached.coerceAtMost(
            if (generatorVersion >= 9) 2.6f else 1.8f
        )
    private val v3RiverReachLo: Float =
        SEA + 38f + 72f * exKCached.coerceAtMost(2f)
    private val v3RiverReachHi: Float =
        SEA + 72f + 93f * exKCached.coerceAtMost(2f)
    private val ecoEx: Float = exKCached.coerceIn(0f, 3.5f)
    private val ecoConeEdge: Float = 0.885f - 0.018f * ecoEx
    private val ecoConeHeight: Float = 30f + 34f * ecoEx
    private val ecoCutDepth: Float = 13f + 15f * ecoEx

    // Height/river world constants, second batch
    // (v1.98.0): terrainHeightV3 recomputed the
    // continent/hills amplitudes, riverMask the
    // warp amplitude, half width and its two
    // derived bounds, and spawnFade its outer
    // edge, for every sampled cell (576 a chunk,
    // plus every far-terrain cell) though they
    // depend only on constructor inputs. Same
    // expressions, same float values, once.
    private val v3ContinentAmp: Float =
        24f + 6f * exKCached
    private val v3HillsAmp: Float =
        5f + 3f * exKCached
    private val riverWarpAmp: Float =
        if (exaggerated) 64f else 44f
    private val riverHalfWidth: Float =
        3.2f + 2.3f * exKCached.coerceAtMost(2f)
    private val riverHalfWidthLo: Float =
        riverHalfWidth * 0.35f
    private val riverEarlyBound: Float =
        riverHalfWidth * 0.0098f
    private val spawnFadeHi: Float =
        116f - 20f * exKCached.coerceAtMost(1.5f)

    // Ecosystem noise frequencies once (v2.0.0):
    // ecoNoise/ecoNoise2/ecoRare re-judged the
    // generator version on every call to pick a
    // frequency -- 1728 calls a chunk in the
    // sampling grid alone, plus far-surface and
    // eco-height fallbacks. Same literals, fields.
    // v15 (v3.6.0): climate/patch frequencies tuned by
    // sampling audit with district-anchor coherence so
    // biome regions are bigger round blobs, not strips
    // (sampling medDiam 252 -> 315, shares on target).
    @PublishedApi
    internal val ecoFreq: Float = when {
        generatorVersion >= 36 -> 0.00030f
        generatorVersion >= 17 -> 0.00012f
        generatorVersion >= 15 -> 0.00032f
        generatorVersion >= 10 -> 0.0026f
        else -> 0.0045f
    }
    @PublishedApi
    internal val eco2Freq: Float = when {
        generatorVersion >= 36 -> 0.00030f
        generatorVersion >= 17 -> 0.00012f
        generatorVersion >= 15 -> 0.00032f
        generatorVersion >= 10 -> 0.006f
        else -> 0.011f
    }
    @PublishedApi
    internal val ecoRareFreq: Float = when {
        generatorVersion >= 36 -> 0.00048f
        generatorVersion >= 17 -> 0.00020f
        generatorVersion >= 15 -> 0.00054f
        generatorVersion >= 10 -> 0.0016f
        else -> 0.0024f
    }
    @PublishedApi
    internal val tempFreq: Float = when {
        generatorVersion >= 36 -> 0.00036f
        generatorVersion >= 17 -> 0.00015f
        generatorVersion >= 15 -> 0.000405f
        else -> 0.0028f
    }
    @PublishedApi
    internal val humidityFreq: Float = when {
        generatorVersion >= 36 -> 0.00038f
        generatorVersion >= 17 -> 0.00016f
        generatorVersion >= 15 -> 0.00045f
        else -> 0.0031f
    }

    // Height-formula constants, third batch
    // (v2.2.0): the plateau branch recomputed
    // coldLevel - warmLevel per sampled cell
    // though it depends only on constructor
    // inputs. Same expression on the same field
    // values, computed once; the biome/height
    // formulas also read snowLineCached/exKCached
    // directly instead of through snowLine()/exK()
    // on every decision and cell.
    private val v3LevelSpan: Float =
        v3ColdLevel - v3WarmLevel

    // Ecosystem decision thresholds once (v2.3.0):
    // biomeForV9/V10 recomputed the ex clamp and
    // the volcano/canyon/stone-forest edges on
    // every decision (about 512 a chunk) though
    // they depend only on constructor inputs.
    // Same expressions on ecoEx (the clamped ex
    // the decision used), computed once; the
    // version picks the v9 or v10 literals.
    internal val biomeVolcanoEdge: Float = if (
        generatorVersion >= 10
    ) {
        0.898f - 0.018f * ecoEx
    } else {
        0.905f - 0.018f * ecoEx
    }
    internal val biomeCanyonBand: Float = if (
        generatorVersion >= 10
    ) {
        0.042f + 0.018f * ecoEx
    } else {
        0.030f + 0.016f * ecoEx
    }
    internal val biomeStoneEdge: Float = if (
        generatorVersion >= 10
    ) {
        0.815f - 0.028f * ecoEx
    } else {
        0.865f - 0.028f * ecoEx
    }
    // Plateau/tree height gates once (v2.3.0):
    // isPlateau and the tree loop recomputed
    // these per call/chunk from exKCached.
    internal val plateauMinHeight: Int =
        (29f + 23f * exKCached).toInt()
    private val treeTopHeight: Int = if (
        generatorVersion >= 2
    ) {
        (40f + 38f * exKCached).toInt()
    } else {
        30
    }

    /**
     * Ecosystem patch noises: district / medium / rare.
     * v10 (v1.27.0) uses lower frequencies so patches are
     * roughly twice as wide (cherry forests, not slivers);
     * v9 worlds keep the exact old scales.
     */
    internal inline fun ecoNoise(x: Int, z: Int): Float =
        valueNoise(x * ecoFreq + 21000f, z * ecoFreq + 21000f)

    internal inline fun ecoNoise2(x: Int, z: Int): Float =
        valueNoise(x * eco2Freq + 23000f, z * eco2Freq + 23000f)

    internal inline fun ecoRare(x: Int, z: Int): Float =
        valueNoise(
            x * ecoRareFreq + 25000f, z * ecoRareFreq + 25000f
        )

    private fun biomeForGen(
        x: Int, z: Int,
        temperature: Float, humidity: Float, height: Int
    ): Survival.Biome =
        if (generatorVersion >= 9) {
            biomeForGenSampled(
                temperature, humidity, height,
                ecoNoise(x, z), ecoNoise2(x, z), ecoRare(x, z),
                x, z
            )
        } else {
            // Ecosystem noises only feed v9+ decisions (v1.37.0):
            // older generators computed all three and the branch
            // below discarded them. Same decision, value for value.
            biomeForGenSampled(
                temperature, humidity, height, 0f, 0f, 0f,
                x, z
            )
        }

    /**
     * Same biome decision with pre-sampled ecosystem noises
     * (v1.28.0): chunk generation samples each noise field once
     * per grid cell instead of re-running it for the raw biome,
     * the jittered biome, trees and decorations. Values are the
     * exact floats the noise functions return, so every
     * generator version's terrain is unchanged.
     */
    private fun biomeForGenSampled(
        temperature: Float, humidity: Float, height: Int,
        eco: Float, eco2: Float, ecoRare: Float,
        x: Int = 0, z: Int = 0
    ): Survival.Biome = when {
        // Field-direct constants (v2.2.0): this
        // decision runs about 512 times a chunk
        // (main column plus jitter) and paid two
        // getter calls per run for values that
        // never change after construction.
        generatorVersion >= 15 -> plateauBiome(
            x, z, height, temperature,
            abstractStack(
            x, z, height,
            Survival.biomeForV15(
                temperature, humidity, height, SEA,
                snowLineCached, eco, eco2, ecoRare, ecoEx,
                anchorEntryFor(x, z, eco, eco2),
                v17ShareAdjust = generatorVersion >= 17,
                v28SnowAdjust = generatorVersion >= 28,
                v36ScaleAdjust = generatorVersion >= 36,
                v38BlackSand = generatorVersion >= 38
            )
            )
        )
        generatorVersion >= 10 -> Survival.biomeForV10(
            temperature, humidity, height, SEA,
            snowLineCached, eco, eco2, ecoRare,
            biomeVolcanoEdge, biomeCanyonBand,
            biomeStoneEdge
        )
        generatorVersion >= 9 -> Survival.biomeForV9(
            temperature, humidity, height, SEA,
            snowLineCached, eco, eco2, ecoRare,
            biomeVolcanoEdge, biomeCanyonBand,
            biomeStoneEdge
        )
        generatorVersion >= 8 ->
            Survival.biomeForV8(
                temperature, humidity, height, SEA,
                snowLineCached
            )
        else ->
            Survival.biomeFor(
                temperature, humidity, height, SEA,
                snowLineCached
            )
    }


    // District-anchor cache (v3.6.0): direct-mapped
    // 64 slots keyed by anchor cell, thread-local so
    // chunk workers never contend. Values are pure
    // functions of seed + cell, so a stale slot from
    // another world only costs a recompute (key
    // includes seed and generator version).
    private class AnchorCache {
        val keys = LongArray(64) { Long.MIN_VALUE }
        val vals = IntArray(64)
    }

    private val anchorCache =
        ThreadLocal.withInitial { AnchorCache() }

    /**
     * District anchor entry (v3.6.0): coordinates are
     * domain-warped by the patch fields, snapped to a
     * 384-block district cell, and the winning entry
     * at the cell centre earns a coherence bonus in
     * biomeForV15. Sampling: medDiam 286 -> 315,
     * incompatible adjacency stays zero.
     */
    internal fun anchorEntryFor(
        x: Int, z: Int, eco: Float, eco2: Float
    ): Int {
        val cell = when {
            generatorVersion >= 36 -> 512
            generatorVersion >= 17 -> 1024
            else -> 384
        }
        val warp = cell / 2f
        val wx = x + ((eco - 0.5f) * warp).toInt()
        val wz = z + ((eco2 - 0.5f) * warp).toInt()
        val cx = Math.floorDiv(wx, cell) * cell + cell / 2
        val cz = Math.floorDiv(wz, cell) * cell + cell / 2
        val key = (cx.toLong() shl 32) or
            (cz.toLong() and 0xFFFFFFFFL) xor
            (seed * 31L + generatorVersion)
        val cache = anchorCache.get()
        val slot = (key and 63L).toInt()
        if (cache.keys[slot] == key) {
            return cache.vals[slot]
        }
        val entry = Ecology32.bestEntryIndex(
            temperatureAt(cx, cz), humidityAt(cx, cz),
            terrainHeightRaw(cx, cz), SEA,
            snowLineCached, ecoNoise(cx, cz),
            ecoNoise2(cx, cz), ecoRare(cx, cz), ecoEx,
            v17ShareAdjust = generatorVersion >= 17,
            v28SnowAdjust = generatorVersion >= 28,
                v36ScaleAdjust = generatorVersion >= 36
        )
        cache.keys[slot] = key
        cache.vals[slot] = entry
        return entry
    }

    /**
     * Abstract stacking mask (v3.4.0): smooth district
     * field; stacked where the field passes the
     * probability edge. Value-noise distribution is
     * bell-shaped, so the edge is calibrated to make
     * the stacked land share track [abstractProb]
     * (75% by default in the menu).
     */
    internal fun abstractMask(x: Int, z: Int): Float {
        val area = abstractArea.coerceIn(0.4f, 3f)
        return valueNoise(
            x * 0.0011f / area + 41000f,
            z * 0.0011f / area + 41000f
        )
    }

    internal fun abstractStacked(x: Int, z: Int): Boolean {
        if (abstractProb <= 0f || !exaggerated) return false
        val p = abstractProb.coerceIn(0f, 1f)
        // Calibrated edge for bell-shaped value noise.
        val edge = 0.5f - (p - 0.5f) * 0.62f
        return abstractMask(x, z) > edge
    }

    /**
     * Abstract stacking transform (v3.4.0): inside a
     * stacked district the surface biome is replaced by
     * a contrasting biome chosen by district hash and
     * height layer — desert on a snow plateau, bamboo
     * over cherry forest — with a smaller nested
     * district stacking a second biome inside (layer
     * in layer). Layout only: models, colours and
     * patterns are the stacked biome's own.
     */
    private fun abstractStack(
        x: Int, z: Int, height: Int,
        base: Survival.Biome
    ): Survival.Biome {
        if (height <= SEA + 1 || !abstractStacked(x, z)) {
            return base
        }
        val area = abstractArea.coerceIn(0.4f, 3f)
        val cell = (384f * area).toInt().coerceAtLeast(96)
        val dx = Math.floorDiv(x, cell)
        val dz = Math.floorDiv(z, cell)
        val layers = abstractLayers.coerceIn(1, 6)
        val layerH = abstractLayerHeight.coerceIn(6, 48)
        val layer = ((height - SEA) / layerH)
            .coerceIn(0, layers - 1)
        val pool = abstractPool
        var idx = ((hash2(dx * 131 + 17, dz * 131 + 29) *
            pool.size).toInt() + layer * 5) % pool.size
        // Nested district: inner cell stacks again.
        val inner = (cell / 3).coerceAtLeast(48)
        val ix = Math.floorDiv(x, inner)
        val iz = Math.floorDiv(z, inner)
        if (hash2(ix * 137 + 7, iz * 137 + 11) > 0.62f) {
            idx = (idx + 3 +
                (hash2(ix * 139 + 3, iz * 139 + 5) * 4f)
                    .toInt()) % pool.size
        }
        val stacked = pool[idx]
        return if (stacked == base) {
            pool[(idx + 1) % pool.size]
        } else {
            stacked
        }
    }

    /** Contrasting biomes for abstract stacking. */
    private val abstractPool = listOf(
            Survival.Biome.DESERT, Survival.Biome.SNOW,
            Survival.Biome.CHERRY, Survival.Biome.BAMBOO,
            Survival.Biome.BADLANDS,
            Survival.Biome.FLOWER_PLAINS,
            Survival.Biome.CONIFER_FOREST,
            Survival.Biome.SAVANNA, Survival.Biome.SALT_FLAT,
            Survival.Biome.MUSHROOM_ISLE,
            Survival.Biome.GLACIER, Survival.Biome.JUNGLE,
        Survival.Biome.MAPLE, Survival.Biome.GOBI
    )

    /**
     * Pre-sampled noise fields for one column (v1.28.0): chunk
     * generation fills these once per grid cell and the height
     * formula reads them instead of recomputing river/climate/
     * mask fields that the grid already holds. Null sample =
     * compute inline, exactly as before.
     */
    private class ColumnSample(
        var temperature: Float,
        var humidity: Float,
        var river: Float,
        var eco2: Float,
        var ecoRare: Float,
        var plateau: Float,
        var valley: Float,
        var mountain: Float,
        // v10 spawn-centre distance, sampled once per grid cell
        // (v1.35.0); -1 = not sampled, compute inline as before.
        var spawnDist: Float = -1f
    )
    @PublishedApi internal val chunks =
        HashMap<Long, ChunkColumn>()

    /**
     * Direct-mapped chunk-column cache (v1.43.0 one entry,
     * v1.56.0 64 slots): get() ran a HashMap<Long, ChunkColumn>
     * lookup per cell — Long key boxing plus hashing — and
     * player collision, entity collision (28 animals / 10
     * monsters / 4 villagers, three axes each), the look
     * raycast and the minimap all read runs of cells from one
     * chunk. One entry thrashed whenever reads alternated
     * chunks: minimap rows revisit the same twelve chunks
     * every row, and 42 entities sit in 42 different chunks,
     * so nearly every read missed, paid the map lookup and
     * allocated a fresh holder. 64 slots keyed by a mix of
     * the chunk key keep the whole working set resident.
     * Holders are immutable and swapped through an
     * AtomicReferenceArray, so a key and its column can never
     * be paired up wrong across threads; install refreshes
     * the slot and unload invalidates it, so an unloaded
     * chunk still reads as air. A miss allocates one small
     * holder, only when a slot changes hands.
     */
    @PublishedApi internal class CachedColumn(
        val key: Long,
        val column: ChunkColumn?
    )

    @PublishedApi internal val columnCache =
        AtomicReferenceArray<CachedColumn>(COLUMN_CACHE_SLOTS)

    /** Slot for a chunk key (v1.56.0): splitmix-style mix so
     *  neighbouring chunks land in different slots. */
    @PublishedApi internal inline fun columnCacheSlot(
        key: Long
    ): Int {
        var h = key xor (key ushr 33)
        h *= -7046029254386353131L
        h = h xor (h ushr 29)
        return (h and (COLUMN_CACHE_SLOTS - 1).toLong()).toInt()
    }

    /** Loaded column at chunk coords, or null (see cache above). */
    @PublishedApi internal inline fun columnAt(
        cx: Int, cz: Int
    ): ChunkColumn? {
        val key = chunkKey(cx, cz)
        val slot = columnCacheSlot(key)
        val hit = columnCache.get(slot)
        if (hit != null && hit.key == key) return hit.column
        val column = chunks[key]
        columnCache.set(slot, CachedColumn(key, column))
        return column
    }

    /** Refresh one cache slot after install/unload (v1.56.0). */
    private fun noteColumnCached(key: Long, column: ChunkColumn?) {
        columnCache.set(
            columnCacheSlot(key), CachedColumn(key, column)
        )
    }

    /** chunkKey -> (local index -> block). Survives chunk unloading.
     *  Guarded by [editsLock]: the GL thread edits while the main
     *  thread encodes the save; iterating unsynchronized crashed. */
    val editsByChunk = HashMap<Long, HashMap<Int, Int>>()
    val editsLock = Any()

    /**
     * Incremental save-snapshot cache (v1.58.0): the debounced
     * save captured a full deep copy of every edit on the main
     * thread even when one cell had changed since the last
     * save. Chunks edited since the last snapshot are marked
     * dirty at the two edit-table entry points ([set] and save
     * loading); a snapshot recopies only those and reuses the
     * previous copy for the rest. Cached copies are never
     * mutated after capture (a later edit replaces the cache
     * entry), so a snapshot already handed to the save worker
     * stays detached exactly as the full copy did. Guarded by
     * [editsLock]; never persisted.
     */
    private val snapshotCache = HashMap<Long, Map<Int, Int>>()
    private val snapshotDirty = HashSet<Long>()
    /** Outer snapshot map reused while clean (v1.88.0). */
    private var snapshotOuterCache: Map<Long, Map<Int, Int>>? =
        null

    /** Entries recopied by the latest [editsSnapshot] (tests). */
    internal var lastSnapshotCopiedEntries = 0
        private set

    /**
     * Derived index of player-placed light edits per chunk
     * (v1.52.0): chunkKey -> local indices whose edit block
     * emits baked torch light. Mesh submission used to scan
     * every edit in the nine surrounding chunks to find the
     * few lights, so a big build taxed every remesh around
     * it. Maintained at the two edit-table entry points
     * ([set] and save loading) under [editsLock]; never
     * persisted, rebuilt from the save like the edit table
     * itself. The block set is exactly the old scan's.
     */
    val lightEditsByChunk = HashMap<Long, HashSet<Int>>()

    /** True for edit blocks that bake light into meshes. */
    fun isLightEdit(block: Int): Boolean =
        block == Blocks.TORCH || Building.isLantern(block) ||
            block == Blocks.EMBER_BLOCK ||
            block == Blocks.SIGNAL_LAMP_ON

    /** Record one edit in the light index. Caller holds
     *  [editsLock]. */
    private fun noteLightEdit(key: Long, index: Int, block: Int) {
        if (isLightEdit(block)) {
            lightEditsByChunk.getOrPut(key) { HashSet() }
                .add(index)
        } else {
            val lights = lightEditsByChunk[key] ?: return
            lights.remove(index)
            if (lights.isEmpty()) lightEditsByChunk.remove(key)
        }
    }

    /**
     * Snapshot of the light-edit local indices in one chunk
     * (v1.52.0), empty when the chunk has no placed lights.
     * Equivalent to scanning the chunk's whole edit table
     * for [isLightEdit] blocks.
     */
    fun lightEditIndices(cx: Int, cz: Int): IntArray =
        synchronized(editsLock) {
            val lights = lightEditsByChunk[chunkKey(cx, cz)]
            if (lights.isNullOrEmpty()) {
                EMPTY_INDICES
            } else {
                lights.toIntArray()
            }
        }

    /** How many placed lights one chunk holds (v1.60.0). */
    fun lightEditCount(cx: Int, cz: Int): Int =
        synchronized(editsLock) {
            lightEditsByChunk[chunkKey(cx, cz)]?.size ?: 0
        }

    /**
     * Write this chunk's placed lights as flat (x, y, z,
     * scale) quadruples into [out] at [offset], returning
     * the next free offset (v1.60.0). Mesh submission used
     * to snapshot nine IntArrays and grow/trim a FloatArray
     * through a capturing local fun; now the caller counts
     * first, allocates once exactly, and fills directly.
     * Same lights, same set-iteration order, same values
     * as [lightEditIndices] decoded. Writes stop at the
     * array end, so a racing edit can only drop a light
     * until the next remesh, never overflow.
     */
    fun writeLightEdits(
        cx: Int, cz: Int, scale: Float,
        out: FloatArray, offset: Int
    ): Int = synchronized(editsLock) {
        var at = offset
        val lights = lightEditsByChunk[chunkKey(cx, cz)]
        if (!lights.isNullOrEmpty()) {
            val baseX = cx * CHUNK
            val baseZ = cz * CHUNK
            for (index in lights) {
                if (at + 4 > out.size) break
                val rem = index and 255
                out[at++] = baseX + (rem and 15) + 0.5f
                out[at++] = (index shr 8) + 0.5f
                out[at++] = baseZ + (rem shr 4) + 0.5f
                out[at++] = scale
            }
        }
        at
    }

    /**
     * Derived index of farmland/crop edits per chunk
     * (v1.54.0), same shape as the light index above: the
     * once-a-second farm scan used to walk every player
     * edit in every chunk to find the few planted cells,
     * so a big build taxed every second even with no farm.
     * Maintained at the same two entry points under
     * [editsLock]; never persisted. The block set is
     * exactly the old scan's (farmland or crop).
     */
    val farmEditsByChunk = HashMap<Long, HashSet<Int>>()

    /** True for edit blocks the farm scan processes. */
    fun isFarmEdit(block: Int): Boolean =
        Blocks.isFarmland(block) || Blocks.isCrop(block)

    /** Record one edit in the farm index. Caller holds
     *  [editsLock]. */
    private fun noteFarmEdit(key: Long, index: Int, block: Int) {
        if (isFarmEdit(block)) {
            farmEditsByChunk.getOrPut(key) { HashSet() }
                .add(index)
        } else {
            val farm = farmEditsByChunk[key] ?: return
            farm.remove(index)
            if (farm.isEmpty()) farmEditsByChunk.remove(key)
        }
    }

    /**
     * Snapshot of the farm-edit local indices in one chunk
     * (v1.54.0), empty when the chunk has no planted cells.
     * Equivalent to scanning the chunk's whole edit table
     * for [isFarmEdit] blocks.
     */
    fun farmEditIndices(cx: Int, cz: Int): IntArray =
        synchronized(editsLock) {
            val farm = farmEditsByChunk[chunkKey(cx, cz)]
            if (farm.isNullOrEmpty()) {
                EMPTY_INDICES
            } else {
                farm.toIntArray()
            }
        }

    inline fun chunkKey(cx: Int, cz: Int): Long =
        (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)

    // CHUNK is 16, so chunk/local splits are shifts and
    // masks — exactly floorDiv/floorMod, negatives included
    // (v1.41.0: get() ran four of them per cell).
    inline fun chunkXOf(x: Int): Int = x shr 4
    inline fun chunkZOf(z: Int): Int = z shr 4

    private inline fun localIndex(x: Int, y: Int, z: Int): Int =
        (y shl 8) or ((z and 15) shl 4) or (x and 15)

    inline fun isChunkLoaded(cx: Int, cz: Int): Boolean =
        columnAt(cx, cz) != null
    fun loadedChunkCount(): Int = chunks.size

    /**
     * Live border-plane hash (v3.9.0): hash of the
     * plane of chunk ([cx], [cz]) that touches the
     * neighbour on [side] of that neighbour -- i.e.
     * called with the installed neighbour's coords
     * and the side facing the meshed chunk, it
     * reproduces the plane the meshed chunk's
     * snapshot captured, in the same cell order as
     * [FlatChunkSnapshot.borderHashes], over
     * y 0..[topY]+1 (the meshed chunk's snapshot
     * top). Returns null when the chunk is not
     * loaded; callers then take the old remesh path.
     */
    fun borderPlaneHash(
        cx: Int, cz: Int, side: Int, topY: Int
    ): Long? {
        val column = columnAt(cx, cz) ?: return null
        var h = ChunkPipeline.BORDER_HASH_SEED
        for (y in 0..topY + 1) {
            for (along in 0 until World.CHUNK) {
                // Above the world cap the snapshot
                // plane is air; match it exactly.
                val id = if (y >= HEIGHT) {
                    Blocks.AIR
                } else when (side) {
                    // Plane touching the west neighbour
                    // is this chunk's lx=0 column, etc.
                    ChunkPipeline.SIDE_WEST ->
                        column.getLocal(0, y, along)
                    ChunkPipeline.SIDE_EAST ->
                        column.getLocal(CHUNK - 1, y, along)
                    ChunkPipeline.SIDE_NORTH ->
                        column.getLocal(along, y, 0)
                    else ->
                        column.getLocal(along, y, CHUNK - 1)
                }
                h = ChunkPipeline.borderHashMix(h, id)
            }
        }
        return h
    }

    /**
     * Resident voxel bytes estimate (v1.86.0 heap
     * composition diagnostics): allocated sections
     * across resident columns. Once-a-second
     * diagnostic walk, never per frame.
     */
    fun residentVoxelBytes(): Long {
        var bytes = 0L
        for (column in chunks.values) {
            bytes += column.residentBytes()
        }
        return bytes
    }

    /**
     * Voxel packing stats (v1.89.0 heap composition):
     * [packedSections, unpackedSections, residentBytes]
     * across resident columns. Once-a-second diagnostic
     * walk, never per frame.
     */
    fun voxelPackStats(): LongArray {
        // One pass per column (v1.91.0): the three
        // separate counters each walked the whole
        // 64-slot section table, so a radius-26 heapParts
        // line visited ~430k slots on one GL frame;
        // packStatsInto visits ~143k for the same values.
        val acc = LongArray(3)
        for (column in chunks.values) {
            column.packStatsInto(acc)
        }
        return acc
    }

    /** Player-edit entries retained (diagnostics). */
    fun editEntryCount(): Int {
        var n = 0
        synchronized(editsLock) {
            for (perChunk in editsByChunk.values) {
                n += perChunk.size
            }
        }
        return n
    }
    fun loadedChunkKeys(): Set<Long> = HashSet(chunks.keys)

    /** Generate (or return) the chunk at chunk coordinates [cx], [cz]. */
    fun ensureChunk(cx: Int, cz: Int): ChunkColumn {
        val key = chunkKey(cx, cz)
        chunks[key]?.let { return it }
        return installChunk(cx, cz, generateChunkData(cx, cz))
    }

    /**
     * Pure terrain generation for one chunk: no shared mutable state is
     * touched (spawn search is synchronized), so this is safe to run on a
     * background thread. The result is not installed; see [installChunk].
     */
    fun generateChunkData(cx: Int, cz: Int): ChunkColumn {
        val data = generateChunk(cx, cz)
        // Palette-pack before residency (v1.89.0): the
        // packing scan runs here, on the generation
        // worker, in parallel with other chunks; the
        // resident column then holds about a fifth of
        // the flat voxel bytes. Values are untouched.
        data.compact()
        return data
    }

    /** Install generated data, reapplying player edits. GL/main thread. */
    fun installChunk(cx: Int, cz: Int, data: ChunkColumn): ChunkColumn {
        val key = chunkKey(cx, cz)
        chunks[key]?.let {
            noteColumnCached(key, it)
            return it
        }
        synchronized(editsLock) {
            editsByChunk[key]?.forEach { (index, block) ->
                if (index >= 0 && index < CHUNK * HEIGHT * CHUNK) {
                    data[index] = block
                }
            }
        }
        // Re-pack the sections edit replay unpacked
        // (v1.89.0); untouched sections are already
        // packed, so this is a table scan plus the few
        // edited sections, before the column is visible.
        data.compact()
        chunks[key] = data
        noteColumnCached(key, data)
        return data
    }

    /**
     * Sweep loaded voxel chunks outside the unload circle
     * (v1.76.0): voxel data used to unload only alongside
     * its mesh record, so a chunk installed but never
     * meshed (pending-upload cap drop, upload failure, or
     * the player leaving first) stayed resident for the
     * whole session — long exploration only ever grew the
     * table. Edits stay in [editsByChunk] and reapply on
     * regeneration, exactly as [unloadChunk]. Returns how
     * many chunks were dropped.
     */
    fun unloadChunksOutside(
        centerX: Int, centerZ: Int, radius: Int
    ): Int {
        var dropped = 0
        val it = chunks.keys.iterator()
        while (it.hasNext()) {
            val key = it.next()
            val cx = (key shr 32).toInt()
            val cz = key.toInt()
            if (ChunkPipeline.shouldUnloadCircle(
                    cx - centerX, cz - centerZ, radius
                )
            ) {
                it.remove()
                dropped++
                val slot = columnCacheSlot(key)
                if (columnCache.get(slot)?.key == key) {
                    columnCache.set(
                        slot, CachedColumn(key, null)
                    )
                }
            }
        }
        return dropped
    }

    /** Drop a chunk from memory. Its edits stay in [editsByChunk]. */
    fun unloadChunk(cx: Int, cz: Int) {
        val key = chunkKey(cx, cz)
        chunks.remove(key)
        // The column cache must not keep serving an unloaded
        // chunk: get() reads air there from now on (v1.43.0).
        // Only the chunk's own slot can hold it (v1.56.0).
        val slot = columnCacheSlot(key)
        if (columnCache.get(slot)?.key == key) {
            columnCache.set(slot, CachedColumn(key, null))
        }
    }

    /**
     * Snapshot a loaded chunk and its neighbours for background meshing,
     * or null when the centre chunk is not loaded. Main thread only:
     * the copies are what make the background read race-free.
     */
    fun chunkSnapshot(cx: Int, cz: Int): ChunkSnapshot? {
        val centre = chunks[chunkKey(cx, cz)] ?: return null
        val neighbours = HashMap<Long, ChunkColumn>()
        for ((dx, dz) in arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0),
            intArrayOf(0, 1), intArrayOf(0, -1)
        )) {
            val data = chunks[chunkKey(cx + dx, cz + dz)] ?: continue
            neighbours[chunkKey(cx + dx, cz + dz)] = data.copy()
        }
        return ChunkSnapshot(cx, cz, centre.copy(), neighbours)
    }

    /**
     * Flattened snapshot for background meshing (v1.16.0), or null
     * when the centre chunk is not loaded. GL/main thread only: the
     * copy is what makes the background read race-free.
     */
    /**
     * Column references for one mesh snapshot
     * (v1.84.0): captured on the GL thread (five
     * map lookups), copied on the mesh worker.
     * The copy used to run whole on the GL thread
     * inside submitMesh: 18x(topY+3)x18 shorts per
     * submission, up to budget.submits times a
     * frame, a direct stream-spike source. Holding
     * references keeps the columns alive across
     * unload; [stampSum] before/after the copy
     * detects a concurrent edit (editStamp only
     * grows, so any change moves the sum) and the
     * worker retries. A neighbour installed after
     * capture is missing from the border exactly
     * as a same-frame capture would miss it, and
     * its install marks this chunk for remesh.
     */
    class SnapshotSource(
        val cx: Int, val cz: Int,
        val centre: ChunkColumn,
        val west: ChunkColumn?,
        val east: ChunkColumn?,
        val north: ChunkColumn?,
        val south: ChunkColumn?
    ) {
        fun stampSum(): Long =
            centre.editStamp.toLong() +
                (west?.editStamp ?: 0) +
                (east?.editStamp ?: 0) +
                (north?.editStamp ?: 0) +
                (south?.editStamp ?: 0)
    }

    /** Capture snapshot column refs; GL/main thread. */
    fun snapshotSource(cx: Int, cz: Int): SnapshotSource? {
        val centre = chunks[chunkKey(cx, cz)] ?: return null
        return SnapshotSource(
            cx, cz, centre,
            chunks[chunkKey(cx - 1, cz)],
            chunks[chunkKey(cx + 1, cz)],
            chunks[chunkKey(cx, cz - 1)],
            chunks[chunkKey(cx, cz + 1)]
        )
    }

    fun chunkFlatSnapshot(cx: Int, cz: Int): FlatChunkSnapshot? {
        val source = snapshotSource(cx, cz) ?: return null
        return chunkFlatSnapshot(source)
    }

    /** Copy a captured snapshot; any thread. */
    fun chunkFlatSnapshot(
        source: SnapshotSource
    ): FlatChunkSnapshot {
        val cx = source.cx
        val cz = source.cz
        val centre = source.centre
        // Actual top, not section-rounded (v1.48.0): see
        // ChunkColumn.actualTopY. Border columns below copy
        // one layer past it, which AO occlusion and top-face
        // neighbours read; the centre itself is air there.
        val topY = centre.actualTopY()
        // Pooled backing array (v1.50.0): the caller
        // releases the snapshot when meshing is done.
        val out = SnapshotPool.borrow(topY + 3)
        // Border copies (v1.52.0): north/south rows are
        // contiguous in both arrays, so they copy whole;
        // east/west columns stride, so their indices advance
        // incrementally (source +256 per layer, target +324)
        // instead of recomputing the flat index per cell.
        // The array produced is cell-for-cell the old one,
        // including the border layer at topY + 1 (AO
        // occlusion reads it) and air corners.
        fun copySide(
            column: ChunkColumn, srcLx: Int, dstLx: Int
        ) {
            for (lz in 0 until CHUNK) {
                // Band-cached column copy (v1.90.0):
                // same cells as the per-cell loop,
                // including the border layer at
                // topY + 1.
                column.copyColumnTo(
                    srcLx, lz, topY + 1, out,
                    ((18 + lz + 1) * 18) + dstLx + 1, 324
                )
            }
        }
        fun copyRow(
            column: ChunkColumn, srcLz: Int, dstLz: Int
        ) {
            // Band-cached border row (v1.91.0): same
            // cells as the per-layer row loop, including
            // the border layer at topY + 1 and explicit
            // air for empty sections.
            column.copyBorderRowTo(
                srcLz, topY + 1, out,
                (18 + (dstLz + 1)) * 18 + 1
            )
        }
        // Centre: whole sections at once (v1.91.0).
        // Snapshot row (y, lz) starts at
        // ((y + 1) * 18 + (lz + 1)) * 18 + 1, so a
        // section's first row is ((baseY + 1) * 18 + 1)
        // * 18 + 1 and copySectionToSnapshot strides
        // from there; missing sections read as air,
        // explicit zero (v1.84.0, the pool no longer
        // pre-zeroes).
        val secCount = centre.sections.size
        var sectionIndex = -1
        while (++sectionIndex < secCount) {
            val baseY = sectionIndex * SECTION
            if (baseY > topY) continue
            val rows = minOf(SECTION, topY - baseY + 1)
            centre.copySectionToSnapshot(
                sectionIndex, rows, out,
                ((baseY + 1) * 18 + 1) * 18 + 1
            )
        }
        // Borders: only the touching column/row of each
        // neighbour. A missing neighbour's border is
        // opaque stone, never air (v4.8.0 x-ray fix):
        // air borders drew every interior face of the
        // mountain cross-section while the neighbour
        // was still loading. Stone culls those faces
        // and blocks light leaks; when the neighbour
        // installs, the border hash differs and the
        // neighbour remesh restores the true faces.
        fun zeroSide(dstLx: Int) {
            for (lz in 0 until CHUNK) {
                var dst = ((18 + lz + 1) * 18) + dstLx + 1
                for (y in 0..topY + 1) {
                    out[dst] = Blocks.STONE.toShort()
                    dst += 324
                }
            }
        }
        fun zeroRow(dstLz: Int) {
            for (y in 0..topY + 1) {
                val dst = ((y + 1) * 18 + (dstLz + 1)) * 18 + 1
                out.fill(
                    Blocks.STONE.toShort(), dst, dst + CHUNK
                )
            }
        }
        val west = source.west
        if (west != null) copySide(west, CHUNK - 1, -1)
        else zeroSide(-1)
        val east = source.east
        if (east != null) copySide(east, 0, CHUNK)
        else zeroSide(CHUNK)
        val north = source.north
        if (north != null) copyRow(north, CHUNK - 1, -1)
        else zeroRow(-1)
        val south = source.south
        if (south != null) copyRow(south, 0, CHUNK)
        else zeroRow(CHUNK)
        // Remaining unwritten cells (v1.84.0): the
        // y=-1 layer, the four corner columns, and
        // the centre layer above the top. Everything
        // else was copied or zeroed above, so the
        // snapshot is cell-for-cell the old
        // pre-zeroed one (poisoned-pool test).
        out.fill(Blocks.STONE.toShort(), 0, 324)
        for (layer in 1..topY + 2) {
            val base = layer * 324
            out[base] = Blocks.STONE.toShort()
            out[base + 17] = Blocks.STONE.toShort()
            out[base + 17 * 18] = Blocks.STONE.toShort()
            out[base + 17 * 18 + 17] =
                Blocks.STONE.toShort()
        }
        val topBase = (topY + 2) * 324
        for (lz in 0 until CHUNK) {
            val dst = topBase + (lz + 1) * 18 + 1
            out.fill(0, dst, dst + CHUNK)
        }
        return FlatChunkSnapshot(cx, cz, topY, out)
    }

    inline fun get(x: Int, y: Int, z: Int): Int {
        if (y < 0 || y >= HEIGHT) return Blocks.AIR
        val data = columnAt(x shr 4, z shr 4)
            ?: return Blocks.AIR
        return data.getLocal(x and 15, y, z and 15)
    }

    /** Highest allocated y in a loaded chunk column, or -1. */
    inline fun chunkTopY(cx: Int, cz: Int): Int =
        columnAt(cx, cz)?.topY() ?: -1

    /** Allocated vertical sections in a loaded chunk (memory check). */
    inline fun chunkSectionCount(cx: Int, cz: Int): Int =
        columnAt(cx, cz)?.sectionCount() ?: 0

    /**
     * Topmost non-air block at a column (loaded chunks only). Reads
     * section arrays directly (v1.16.0): the minimap samples 65x65
     * columns and the old per-cell get() did a hash lookup per y,
     * which spiked frame time every resample.
     */
    inline fun topBlockAt(x: Int, z: Int): Int {
        val column = columnAt(chunkXOf(x), chunkZOf(z))
            ?: return Blocks.AIR
        val lx = x and 15
        val lz = z and 15
        // Maintained column top (v1.37.0): direct read instead
        // of scanning down from the chunk's highest section.
        val y = column.columnTopY(lx, lz)
        if (y < 0) return Blocks.AIR
        return column.getLocal(lx, y, lz)
    }

    /** Y of the highest non-air block in a loaded column, -1 if none. */
    inline fun topYAt(x: Int, z: Int): Int {
        val column = columnAt(chunkXOf(x), chunkZOf(z))
            ?: return -1
        return column.columnTopY(x and 15, z and 15)
    }

    /**
     * Unsigned top block of a loaded column, or -1 when the
     * chunk is not loaded (v1.43.0): the minimap asked
     * isChunkLoaded then topBlockAt, two map lookups per cell
     * over ~715 cells a refresh frame. One lookup answers
     * both; a loaded column whose top is air returns 0.
     */
    inline fun loadedTopBlock(x: Int, z: Int): Int {
        val column = columnAt(chunkXOf(x), chunkZOf(z))
            ?: return -1
        val y = column.columnTopY(x and 15, z and 15)
        if (y < 0) return Blocks.AIR
        return column.getLocal(x and 15, y, z and 15)
    }

    /**
     * Estimated surface for far terrain (v1.16.0): (height, block)
     * from the terrain formula alone, no chunk generation. Material
     * follows the same geography rules as generation: water below
     * sea level, sand only at the shore and in deserts, snow on cold
     * or high ground, stone on steep high mountains, grass elsewhere.
     */
    fun surfaceEstimate(x: Int, z: Int): IntArray {
        val h = terrainHeight(x, z)
        return intArrayOf(h, surfaceBlockAt(x, z, h))
    }

    /**
     * Surface block for a column of known height [h] (v1.31.0):
     * far terrain only needs the block, and the IntArray the
     * estimate returned was allocated per far cell and thrown
     * away. Same decision as [surfaceEstimate], value for value.
     */
    fun surfaceBlockAt(x: Int, z: Int, height: Int): Int {
        if (generatorVersion >= 14 && !isDimension &&
            inPatternBand(x, z)
        ) {
            return Blocks.OBSIDIAN
        }
        return surfaceBlockCore(x, z, height)
    }

    /**
     * Far-terrain surface block (v1.93.0): the old
     * two-step asked terrainHeight (pattern-band
     * verdict inside) and then surfaceBlockAt, which
     * judged the same band a second time -- 64
     * duplicate verdicts per far chunk. Here the
     * band is judged once; outside it the height and
     * the material decision are the exact old ones.
     */
    fun farSurfaceBlock(x: Int, z: Int): Int {
        if (generatorVersion >= 14 && !isDimension) {
            val c = patternCenterRaw(
                GiantPattern.regionOf(x),
                GiantPattern.regionOf(z)
            )
            if (GiantPattern.inBand(x - c[0], z - c[2])) {
                return Blocks.OBSIDIAN
            }
            return surfaceBlockCore(
                x, z, terrainHeightRaw(x, z) + yOffset
            )
        }
        return surfaceBlockAt(x, z, terrainHeight(x, z))
    }

    /**
     * Far-terrain height with the chunk's pattern
     * centre already resolved (v2.2.0): a far chunk
     * asked [terrainHeight] for 81 corners and
     * [farSurfaceBlock] for 64 cells, and every call
     * re-resolved the same region's pattern centre
     * through the memo (key build, ThreadLocal,
     * compare, count). The chunk edge (16) divides
     * the region edge (16384), so cell centres sit
     * in the chunk's region; only right/bottom
     * edge corners can cross into the next region,
     * and those fall back to the exact old path.
     * A null centre (pre-v14 or the dimension)
     * is the old path for every column.
     */
    internal fun terrainHeightFar(
        x: Int, z: Int, center: IntArray?,
        regionX: Int, regionZ: Int
    ): Int {
        if (center != null &&
            GiantPattern.regionOf(x) == regionX &&
            GiantPattern.regionOf(z) == regionZ
        ) {
            if (GiantPattern.inBand(
                    x - center[0], z - center[2]
                )
            ) {
                return center[1] + yOffset
            }
            return terrainHeightRaw(x, z) + yOffset
        }
        return terrainHeight(x, z)
    }

    /** [farSurfaceBlock] with the centre resolved
     *  once per far chunk (v2.2.0, see
     *  [terrainHeightFar]). */
    /** Far cell block, centre trusted (v2.3.0):
     *  cell centres sit in the chunk's region
     *  (chunk edge 16 divides region edge 16384),
     *  so the per-cell regionOf pair the corner
     *  overload runs cannot fail here. Null centre
     *  is the old path. */
    internal fun farSurfaceBlockCell(
        x: Int, z: Int, center: IntArray?
    ): Int {
        if (center != null) {
            if (GiantPattern.inBand(
                    x - center[0], z - center[2]
                )
            ) {
                return Blocks.OBSIDIAN
            }
            return surfaceBlockCore(
                x, z, terrainHeightRaw(x, z) + yOffset
            )
        }
        return farSurfaceBlock(x, z)
    }

    internal fun farSurfaceBlock(
        x: Int, z: Int, center: IntArray?,
        regionX: Int, regionZ: Int
    ): Int {
        if (center != null &&
            GiantPattern.regionOf(x) == regionX &&
            GiantPattern.regionOf(z) == regionZ
        ) {
            if (GiantPattern.inBand(
                    x - center[0], z - center[2]
                )
            ) {
                return Blocks.OBSIDIAN
            }
            return surfaceBlockCore(
                x, z, terrainHeightRaw(x, z) + yOffset
            )
        }
        return farSurfaceBlock(x, z)
    }

    private fun surfaceBlockCore(
        x: Int, z: Int, height: Int
    ): Int {
        // Callers pass world height (v1.75.0); the material
        // decision is the legacy one on the raw height.
        val h = height - yOffset
        if (isDimension) {
            return when {
                h < SEA -> Blocks.LAVA
                h >= SEA + 12 -> Blocks.EMBER_ROCK
                else -> Blocks.STAR_SAND
            }
        }
        if (h < SEA) return Blocks.WATER
        // Exact early returns (v1.35.0): shore columns always
        // resolve to SAND and snow-line columns to SNOW in the
        // decision below for every generator version (no version
        // calls either DESERT), yet the biome decision ran
        // temperature/humidity/ecosystem noise first. Far
        // terrain asks this per cell at large view radii.
        // Snow line once per far cell (v5.8.0
        // audit): the early return, snow-cover
        // grading and final decision each took it.
        // Same value, one take.
        val snowLineLocal = snowLine()
        if (generatorVersion < 15) {
            if (h <= SEA + 1) return Blocks.SAND
            if (h >= snowLineLocal) return Blocks.SNOW
        }
        // Climate once per cell (v4.6.0 audit): the
        // biome decision and the v18 surface grading
        // each ran temperatureAt/humidityAt, so every
        // far cell paid four fbm evaluations for two
        // values. Same values, computed once.
        val colTemp = temperatureAt(x, z)
        val colHumidity = humidityAt(x, z)
        val biome = biomeForGen(x, z, colTemp, colHumidity, h)
        // Natural deepening (v4.5.0, generator v18):
        // far terrain follows the same climate snow
        // cover, shore gradient, riverbank belt and
        // arid exposure as chunk generation, so the
        // distant surface does not change character
        // when the real chunk arrives.
        if (generatorVersion >= 18) {
            val temp = colTemp
            val river = if ((h >= SEA + 2 && h <= SEA + 5)) {
                riverMask(x, z)
            } else {
                0f
            }
            // Grassy dispatch once per far cell
            // (v5.9.0 audit): nine biome compares
            // became one when dispatch. Same set,
            // same value (all versions).
            val grassy = when (biome) {
                Survival.Biome.PLAINS,
                Survival.Biome.OAK_FOREST,
                Survival.Biome.GRASSLAND,
                Survival.Biome.CONIFER_FOREST,
                Survival.Biome.MEADOW,
                Survival.Biome.CHERRY,
                Survival.Biome.MAPLE,
                Survival.Biome.FLOWER_PLAINS,
                Survival.Biome.TUNDRA -> true
                else -> false
            }
            // Aspect (v4.6.0, generator v19): one
            // south-neighbour height, only on grassy
            // high ground where snow/arid grading can
            // read it; flat 0.5 elsewhere (and for
            // every v18 cell, keeping v18 exact).
            val farDropSouth = if (
                generatorVersion >= 19 && grassy && h > SEA + 3 ||
                generatorVersion >= 20 && (h >= SEA + 2 && h <= SEA + 5)
            ) {
                h - (terrainHeight(x, z + 1) - yOffset)
            } else {
                0
            }
            // Far slope once per cell (v5.7.0
            // audit): thirty-odd branches each took
            // south-drop abs; same value, one abs.
            val farSlope = kotlin.math.abs(farDropSouth)
            val sunlit = if (generatorVersion >= 19 &&
                grassy && h > SEA + 3
            ) {
                Nature19.sunlit(0, farDropSouth)
            } else {
                0.5f
            }
            val moist = Nature19.adjustedMoisture(
                Nature18.moisture(
                    colHumidity, river, h, SEA
                ),
                sunlit
            )
            // Riparian belt value once per far cell
            // (v4.9.0 audit): the belt test and the
            // silt roll each recomputed it. Same
            // value, computed once (all versions).
            // Height gate before the belt value
            // (v5.4.0 audit): outside SEA+2..SEA+5
            // riparian() is exactly 0, so far cells
            // there skip the smoothsteps entirely.
            val riparianV = if ((h >= SEA + 2 && h <= SEA + 5)) {
                Nature18.riparian(river, h, SEA)
            } else {
                0f
            }
            // Plains / grassland / meadow dry
            // soil, far form (v6.2.0,
            // v34): same hashes, gates first.
            if (generatorVersion >= 34 &&
                moist < 0.55f &&
                biome == Survival.Biome.PLAINS &&
                hash2(x * 283 + 3, z * 283 + 11) <
                Nature34.plainsDrySoilChance(farSlope, moist, sunlit)
            ) { return Blocks.DIRT }
            if (generatorVersion >= 34 &&
                moist < 0.60f &&
                biome == Survival.Biome.GRASSLAND &&
                hash2(x * 293 + 5, z * 293 + 13) <
                Nature34.grasslandDrySoilChance(farSlope, moist, sunlit)
            ) { return Blocks.DIRT }
            if (generatorVersion >= 34 &&
                moist < 0.50f &&
                biome == Survival.Biome.MEADOW &&
                hash2(x * 307 + 7, z * 307 + 17) <
                Nature34.meadowDrySoilChance(farSlope, moist, sunlit)
            ) { return Blocks.DIRT }
            // Scree apron, far form (v4.7.0, v20): the
            // south drop already sampled for aspect is
            // the slope proxy, no extra sampling.
            if (generatorVersion >= 20 && grassy &&
                farSlope >= 1 &&
                h > SEA + 6 &&
                hash2(x * 83 + 7, z * 83 + 13) <
                Nature20.screeChance(
                    farSlope, h, SEA,
                    moist
                )
            ) {
                return Blocks.GRAVEL
            }
            // Snow hash gate (v5.3.0 audit): cover
            // is 0 on warm ground below the
            // effective snow line band, so those
            // far cells skip the hash entirely.
            if (grassy && h > SEA + 6 &&
                (temp < 0.40f ||
                    h > snowLineLocal - 13 +
                    (temp - 0.42f) * 36f) &&
                hash2(x * 61 + 7, z * 61 + 13) <
                Nature18.snowCover(
                    temp, h, SEA, snowLineLocal, moist
                ) * Nature19.snowFactor(sunlit)
            ) {
                return Blocks.SNOW
            }
            // Exclusion dispatch once per far
            // cell (v6.0.0 audit): five biome
            // compares became one when dispatch.
            // Same set, same value (all versions).
            if (riparianV > 0.25f &&
                !when (biome) {
                    Survival.Biome.BLACK_SAND,
                    Survival.Biome.SALT_FLAT,
                    Survival.Biome.VOLCANO,
                    Survival.Biome.GLACIER,
                    Survival.Biome.SNOW -> true
                    else -> false
                }
            ) {
                return if (
                    hash2(x * 67 + 3, z * 67 + 11) <
                    if (generatorVersion >= 20) {
                        Nature20.siltChance(
                            farSlope,
                            riparianV
                        )
                    } else {
                        0.45f
                    }
                ) {
                    Blocks.DIRT
                } else {
                    Blocks.GRASS
                }
            }
            // Forest floor / heath / pebble strand,
            // far form (v4.9.0, v21): same hashes as
            // chunk generation, slope proxy is the
            // south drop already sampled (0 on flat
            // low ground, where litter lives).
            if (generatorVersion >= 21 &&
                farSlope <= 1 &&
                when (biome) {
                    Survival.Biome.OAK_FOREST,
                    Survival.Biome.MAPLE,
                    Survival.Biome.CHERRY -> true
                    else -> false
                } &&
                hash2(x * 97 + 3, z * 97 + 11) <
                Nature21.litterChance(
                    farSlope,
                    moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 21 && h > SEA + 10 &&
                temp < 0.55f &&
                when (biome) {
                    Survival.Biome.MEADOW,
                    Survival.Biome.PLAINS,
                    Survival.Biome.GRASSLAND -> true
                    else -> false
                } &&
                hash2(x * 101 + 5, z * 101 + 13) <
                Nature21.heathChance(h, SEA, temp, moist)
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 21 &&
                (h >= SEA + 1 && h <= SEA + 2) &&
                !when (biome) {
                    Survival.Biome.JUNGLE,
                    Survival.Biome.RAINFOREST,
                    Survival.Biome.MANGROVE,
                    Survival.Biome.WETLAND,
                    Survival.Biome.SWAMP,
                    Survival.Biome.BLACK_SAND,
                    Survival.Biome.SALT_FLAT,
                    Survival.Biome.DESERT -> true
                    else -> false
                } &&
                hash2(x * 103 + 7, z * 103 + 17) <
                Nature21.pebbleChance(h, SEA, moist)
            ) {
                return Blocks.GRAVEL
            }
            // Conifer moss / savanna soil / tundra
            // stone polygons, far form (v5.0.0, v22):
            // same hashes as chunk generation, cheap
            // gates before the hash (v5.0.0 audit).
            if (generatorVersion >= 22 &&
                farSlope <= 1 &&
                biome == Survival.Biome.CONIFER_FOREST &&
                hash2(x * 107 + 3, z * 107 + 11) <
                Nature22.mossChance(
                    farSlope,
                    moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 22 && temp >= 0.55f &&
                biome == Survival.Biome.SAVANNA &&
                hash2(x * 109 + 5, z * 109 + 13) <
                Nature22.steppeSoilChance(0, temp, moist)
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 22 && h > SEA + 4 &&
                temp < 0.45f &&
                biome == Survival.Biome.TUNDRA &&
                hash2(x * 113 + 7, z * 113 + 17) <
                Nature22.tundraPolygonChance(
                    h, SEA, temp, moist
                )
            ) {
                return Blocks.GRAVEL
            }
            // Bamboo humus / flower loam / stone
            // crevice soil, far form (v5.1.0, v23):
            // same hashes as chunk generation, cheap
            // gates before the hash.
            if (generatorVersion >= 23 &&
                farSlope <= 1 &&
                biome == Survival.Biome.BAMBOO &&
                hash2(x * 127 + 3, z * 127 + 11) <
                Nature23.bambooHumusChance(
                    farSlope,
                    moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 23 &&
                (temp >= 0.35f && temp <= 0.75f) &&
                biome == Survival.Biome.FLOWER_PLAINS &&
                hash2(x * 131 + 5, z * 131 + 13) <
                Nature23.flowerLoamChance(0, temp, moist)
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 23 &&
                farSlope <= 2 &&
                biome == Survival.Biome.STONE_FOREST &&
                hash2(x * 137 + 7, z * 137 + 17) <
                Nature23.stoneCreviceChance(
                    farSlope, moist
                )
            ) {
                return Blocks.DIRT
            }
            // Rainforest humus / oasis damp soil /
            // wetland mud, far form (v5.2.0, v24):
            // same hashes as chunk generation, cheap
            // gates before the hash.
            if (generatorVersion >= 24 &&
                farSlope <= 1 &&
                when (biome) {
                    Survival.Biome.RAINFOREST,
                    Survival.Biome.JUNGLE -> true
                    else -> false
                } &&
                hash2(x * 139 + 3, z * 139 + 11) <
                Nature24.rainHumusChance(
                    farSlope,
                    moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 24 &&
                farSlope <= 1 &&
                biome == Survival.Biome.OASIS &&
                hash2(x * 149 + 5, z * 149 + 13) <
                Nature24.oasisDampChance(
                    farSlope, moist
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 24 &&
                (h >= SEA && h <= SEA + 3) &&
                farSlope <= 1 &&
                biome == Survival.Biome.WETLAND &&
                hash2(x * 151 + 7, z * 151 + 17) <
                Nature24.wetlandMudChance(
                    h, SEA,
                    farSlope, moist
                )
            ) {
                return Blocks.DIRT
            }
            // Mangrove mud / glacier moraine /
            // badlands talus, far form (v5.3.0,
            // v25): same hashes as chunk
            // generation, cheap gates first.
            if (generatorVersion >= 25 &&
                farSlope <= 1 &&
                biome == Survival.Biome.MANGROVE &&
                hash2(x * 157 + 3, z * 157 + 11) <
                Nature25.mangroveMudChance(
                    farSlope, moist
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 25 &&
                h >= SEA + 2 && temp < 0.40f &&
                farSlope <= 2 &&
                biome == Survival.Biome.GLACIER &&
                hash2(x * 163 + 5, z * 163 + 13) <
                Nature25.glacierMoraineChance(
                    h, SEA,
                    farSlope, temp
                )
            ) {
                return Blocks.GRAVEL
            }
            if (generatorVersion >= 25 &&
                farSlope <= 3 &&
                biome == Survival.Biome.BADLANDS &&
                hash2(x * 167 + 7, z * 167 + 17) <
                Nature25.badlandsTalusChance(
                    farSlope, moist
                )
            ) {
                return Blocks.GRAVEL
            }
            // Swamp moss / canyon sand / desert
            // crust, far form (v5.4.0, v26):
            // same hashes as chunk generation,
            // cheap gates first.
            if (generatorVersion >= 26 &&
                farSlope <= 1 &&
                biome == Survival.Biome.SWAMP &&
                hash2(x * 173 + 3, z * 173 + 11) <
                Nature26.swampMossChance(
                    farSlope, moist
                )
            ) {
                return Blocks.GRASS
            }
            if (generatorVersion >= 26 &&
                farSlope <= 3 &&
                biome == Survival.Biome.CANYON &&
                hash2(x * 179 + 5, z * 179 + 13) <
                Nature26.canyonSandChance(
                    farSlope, moist
                )
            ) {
                return Blocks.SAND
            }
            if (generatorVersion >= 26 &&
                farSlope <= 1 &&
                temp >= 0.60f && moist < 0.45f &&
                biome == Survival.Biome.DESERT &&
                hash2(x * 181 + 7, z * 181 + 17) <
                Nature26.desertCrustChance(
                    farSlope,
                    temp, moist
                )
            ) {
                return Blocks.SANDSTONE
            }
            // Gobi stone / salt mud / mushroom
            // humus, far form (v5.5.0, v27):
            // same hashes as chunk generation,
            // cheap gates first.
            if (generatorVersion >= 27 &&
                farSlope <= 1 &&
                moist < 0.50f &&
                biome == Survival.Biome.GOBI &&
                hash2(x * 191 + 3, z * 191 + 11) <
                Nature27.gobiStoneChance(
                    farSlope, moist
                )
            ) {
                return Blocks.STONE
            }
            if (generatorVersion >= 27 &&
                (h >= SEA && h <= SEA + 3) &&
                farSlope <= 1 &&
                biome == Survival.Biome.SALT_FLAT &&
                hash2(x * 193 + 5, z * 193 + 13) <
                Nature27.saltMudChance(
                    h, SEA,
                    farSlope, moist
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 27 &&
                farSlope <= 1 &&
                biome == Survival.Biome.MUSHROOM_ISLE &&
                hash2(x * 197 + 7, z * 197 + 17) <
                Nature27.mushroomHumusChance(
                    farSlope,
                    moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            // Volcano ash / black-sand pebbles /
            // plains loam, far form (v5.7.0, v29):
            // same hashes as chunk generation, cheap
            // gates first.
            if (generatorVersion >= 29 &&
                moist < 0.55f &&
                biome == Survival.Biome.VOLCANO &&
                hash2(x * 199 + 3, z * 199 + 11) <
                Nature29.volcanoAshChance(farSlope, moist)
            ) {
                return Blocks.GRAVEL
            }
            if (generatorVersion >= 29 &&
                (h >= SEA && h <= SEA + 3) && farSlope <= 2 &&
                biome == Survival.Biome.BLACK_SAND &&
                hash2(x * 211 + 5, z * 211 + 13) <
                Nature29.blackSandPebbleChance(
                    h, SEA, farSlope
                )
            ) {
                return Blocks.STONE
            }
            if (generatorVersion >= 29 &&
                farSlope <= 1 &&
                biome == Survival.Biome.PLAINS &&
                hash2(x * 223 + 7, z * 223 + 17) <
                Nature29.plainsLoamChance(
                    farSlope, moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            // Snow wind-scour / meadow stone /
            // grassland soil, far form (v5.8.0,
            // v30): same hashes as chunk
            // generation, cheap gates first.
            if (generatorVersion >= 30 &&
                temp < 0.35f && moist < 0.65f &&
                biome == Survival.Biome.SNOW &&
                hash2(x * 227 + 3, z * 227 + 11) <
                Nature30.snowWindScourChance(temp, moist)
            ) {
                return Blocks.GRAVEL
            }
            if (generatorVersion >= 30 &&
                h > SEA + 14 && temp < 0.55f &&
                biome == Survival.Biome.MEADOW &&
                hash2(x * 229 + 5, z * 229 + 13) <
                Nature30.meadowStoneChance(h, SEA, temp)
            ) {
                return Blocks.GRAVEL
            }
            if (generatorVersion >= 30 &&
                farSlope <= 1 &&
                biome == Survival.Biome.GRASSLAND &&
                hash2(x * 233 + 7, z * 233 + 17) <
                Nature30.grasslandSoilChance(
                    farSlope, moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            // Cherry petal / maple leaf / oak
            // root soil, far form (v5.9.0, v31):
            // same hashes as chunk generation,
            // cheap gates first.
            if (generatorVersion >= 31 &&
                farSlope <= 1 && moist > 0.30f &&
                biome == Survival.Biome.CHERRY &&
                hash2(x * 239 + 3, z * 239 + 11) <
                Nature31.cherryPetalChance(
                    farSlope, moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 31 &&
                farSlope <= 3 && moist < 0.75f &&
                biome == Survival.Biome.MAPLE &&
                hash2(x * 241 + 5, z * 241 + 13) <
                Nature31.mapleLeafChance(
                    farSlope, moist
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 31 &&
                farSlope <= 2 && moist > 0.35f &&
                biome == Survival.Biome.OAK_FOREST &&
                hash2(x * 251 + 7, z * 251 + 17) <
                Nature31.oakRootSoilChance(
                    farSlope, moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            // Conifer needle / bamboo dry leaf /
            // savanna termite soil, far form
            // (v6.0.0, v32): same hashes as chunk
            // generation, cheap gates first.
            if (generatorVersion >= 32 &&
                farSlope <= 2 && moist < 0.65f &&
                biome == Survival.Biome.CONIFER_FOREST &&
                hash2(x * 257 + 3, z * 257 + 11) <
                Nature32.coniferNeedleChance(
                    farSlope, moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 32 &&
                farSlope <= 3 && moist < 0.70f &&
                biome == Survival.Biome.BAMBOO &&
                hash2(x * 263 + 5, z * 263 + 13) <
                Nature32.bambooDryLeafChance(
                    farSlope, moist
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 32 &&
                farSlope <= 1 && temp >= 0.60f &&
                moist < 0.45f &&
                biome == Survival.Biome.SAVANNA &&
                hash2(x * 269 + 7, z * 269 + 17) <
                Nature32.savannaTermiteChance(
                    farSlope, temp, moist
                )
            ) {
                return Blocks.DIRT
            }
            // Meadow flower soil / tundra moss
            // soil / flower petal drift, far form
            // (v6.1.0, v33): same hashes as chunk
            // generation, cheap gates first.
            if (generatorVersion >= 33 &&
                farSlope <= 1 && moist > 0.35f &&
                biome == Survival.Biome.MEADOW &&
                hash2(x * 271 + 3, z * 271 + 11) <
                Nature33.meadowFlowerSoilChance(
                    farSlope, moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 33 &&
                farSlope <= 1 && moist > 0.40f &&
                biome == Survival.Biome.TUNDRA &&
                hash2(x * 277 + 5, z * 277 + 13) <
                Nature33.tundraMossSoilChance(
                    farSlope, moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            if (generatorVersion >= 33 &&
                moist < 0.60f &&
                biome == Survival.Biome.FLOWER_PLAINS &&
                hash2(x * 281 + 7, z * 281 + 17) <
                Nature33.flowerPetalDriftChance(
                    farSlope, moist, sunlit
                )
            ) {
                return Blocks.DIRT
            }
            if ((h >= SEA + 1 && h <= SEA + 3) &&
                !when (biome) {
                    Survival.Biome.JUNGLE,
                    Survival.Biome.RAINFOREST,
                    Survival.Biome.MANGROVE,
                    Survival.Biome.WETLAND,
                    Survival.Biome.SWAMP,
                    Survival.Biome.BLACK_SAND,
                    Survival.Biome.SALT_FLAT,
                    Survival.Biome.DESERT -> true
                    else -> false
                }
            ) {
                return if (
                    hash2(x * 71 + 5, z * 71 + 17) <
                    Nature18.shoreSandChance(h, SEA, moist)
                ) {
                    Blocks.SAND
                } else {
                    Blocks.GRASS
                }
            }
            if (temp > 0.58f && moist < 0.50f &&
                when (biome) {
                    Survival.Biome.PLAINS,
                    Survival.Biome.GRASSLAND,
                    Survival.Biome.FLOWER_PLAINS -> true
                    else -> false
                } &&
                hash2(x * 73 + 9, z * 73 + 21) <
                Nature18.aridExposure(temp, moist)
            ) {
                return Blocks.SANDSTONE
            }
        }
        return when {
            biome == Survival.Biome.DESERT -> Blocks.SAND
            biome == Survival.Biome.BLACK_SAND -> Blocks.BASALT
            biome == Survival.Biome.SALT_FLAT -> Blocks.SNOW
            biome == Survival.Biome.GOBI -> Blocks.GRAVEL
            biome == Survival.Biome.BADLANDS -> Blocks.BRICK
            biome == Survival.Biome.SWAMP -> Blocks.DIRT
            biome == Survival.Biome.TUNDRA -> Blocks.GRAVEL
            biome == Survival.Biome.SAVANNA -> Blocks.SANDSTONE
            h <= SEA + 1 -> Blocks.SAND
            biome == Survival.Biome.SNOW -> Blocks.SNOW
            generatorVersion < 15 && h >= snowLineLocal ->
                Blocks.SNOW
            h >= SEA + 26 &&
                (generatorVersion < 15 ||
                    biome != Survival.Biome.MEADOW) ->
                Blocks.STONE
            biome == Survival.Biome.RAINFOREST -> Blocks.RAIN_GRASS
            biome == Survival.Biome.JUNGLE -> Blocks.JUNGLE_GRASS
            biome == Survival.Biome.MUSHROOM_ISLE -> Blocks.MYCELIUM
            biome == Survival.Biome.VOLCANO -> Blocks.BASALT
            biome == Survival.Biome.GLACIER -> Blocks.ICE
            biome == Survival.Biome.CANYON -> Blocks.SANDSTONE
            else -> Blocks.GRASS
        }
    }

    /** Player edit: recorded per chunk for the save file. */
    fun set(x: Int, y: Int, z: Int, b: Int) {
        if (y < 0 || y >= HEIGHT) return
        // Short storage (v1.47.0): out-of-range ids are
        // dropped, never truncated into another block.
        if (b < 0 || b > Blocks.MAX_ID) return
        val cx = chunkXOf(x)
        val cz = chunkZOf(z)
        val data = ensureChunk(cx, cz)
        val index = localIndex(x, y, z)
        data[index] = b
        synchronized(editsLock) {
            val key = chunkKey(cx, cz)
            editsByChunk.getOrPut(key) { HashMap() }[index] = b
            snapshotDirty.add(key)
            noteLightEdit(key, index, b)
            noteFarmEdit(key, index, b)
        }
    }

    inline fun solidAt(x: Int, y: Int, z: Int): Boolean {
        if (y < 0) return true
        if (y >= HEIGHT) return false
        return Blocks.isSolid(get(x, y, z))
    }

    /**
     * Highest solid block y at a column, or the terrain estimate when
     * the chunk is not loaded. Never installs a chunk: this is called
     * from the main thread (spawn) while the GL thread streams chunks,
     * and mutating the chunk map from both sides corrupted it.
     */
    fun heightAt(x: Int, z: Int): Int {
        val column = columnAt(chunkXOf(x), chunkZOf(z))
            ?: return terrainHeight(x, z)
        val lx = x and 15
        val lz = z and 15
        // Direct section reads from the maintained column top
        // (v1.37.0): was a hash lookup per y through get(),
        // starting at the whole chunk's top section.
        var y = column.columnTopY(lx, lz)
        while (y >= 0) {
            // Packed-aware read (v1.89.0): a packed
            // section has no flat array to index.
            val b = column.cellInSection(
                y shr 4,
                ((y and 15) shl 8) or (lz shl 4) or lx
            )
            if (Blocks.isSolid(b)) return y
            y--
        }
        return terrainHeight(x, z)
    }

    // Spawn: deterministic search for gentle dry land. Older
    // generators search around the origin (frozen); v10
    // (v1.27.0) centres the search on a seed-derived point up
    // to +-6000 blocks out, so every seed truly starts in a
    // different place instead of the same few origin spots.
    @Volatile
    private var spawnCache: IntArray? = null

    // Eager (v1.35.0): was synchronized lazy, and spawnDist /
    // hash2 / valueNoise read these per generated column, so
    // every noise call paid a delegate check. Pure functions of
    // the seed; values are identical.
    @PublishedApi
    internal val spawnCenterCache: IntArray =
        if (earthTemplate == Earth1to1.TEMPLATE_ID &&
            dimension == 0
        ) {
            intArrayOf(0, 0)
        } else if (earthTemplate == EarthTemplate.SHANGHAI &&
            dimension == 0
        ) {
            intArrayOf(
                (BeijingTemplate.SPAWN_SH_X * earthScale)
                    .toInt(),
                (BeijingTemplate.SPAWN_SH_Z * earthScale)
                    .toInt()
            )
        } else if (earthTemplate == EarthTemplate.BEIJING5 &&
            dimension == 0
        ) {
            intArrayOf(
                (BeijingTemplate.SPAWN5_X * earthScale).toInt(),
                (BeijingTemplate.SPAWN5_Z * earthScale).toInt()
            )
        } else if (earthTemplate == EarthTemplate.BEIJING &&
            dimension == 0
        ) {
            intArrayOf(
                (BeijingTemplate.SPAWN_X * earthScale).toInt(),
                (BeijingTemplate.SPAWN_Z * earthScale).toInt()
            )
        } else if (earthTemplate == EarthTemplate.ICELAND &&
            dimension == 0
        ) {
            intArrayOf(
                (EarthTemplate.SPAWN_X * earthScale).toInt(),
                (EarthTemplate.SPAWN_Z * earthScale).toInt()
            )
        } else if (generatorVersion < 10) {
            intArrayOf(0, 0)
        } else {
            val hx = strongMix(seed xor 0x535041574E58L)
            val hz = strongMix(seed xor 0x535041574E5AL)
            intArrayOf(
                ((hx ushr 16) % 12001L).toInt() - 6000,
                ((hz ushr 16) % 12001L).toInt() - 6000
            )
        }

    private fun spawnCenter(): IntArray = spawnCenterCache

    /**
     * Distance from the world origin (v1.81.0 far-
     * coordinate audit): the old sqrt((x*x+z*z)
     * .toFloat()) overflowed Int past |x| ~46341,
     * wrapping negative and returning NaN, which
     * poisoned the spawn-flattening comparisons of
     * pre-v10 generators at far coordinates. Long
     * arithmetic is exact and bit-identical near the
     * origin (same integer, same Float conversion);
     * far away it returns the large distance the
     * flattening checks expect. Internal for tests.
     */
    internal fun originDist(x: Int, z: Int): Float =
        sqrt(
            (x.toLong() * x + z.toLong() * z).toFloat()
        )

    /**
     * Distance from the spawn centre (origin pre-v10),
     * capped at 280 (v1.94.0): every caller feeds a
     * smoothstep that saturates at or below 280
     * (60..280 mask fade, 80..280 ecosystem fade,
     * 24..180 spawn flattening), so past the cap the
     * exact distance cannot change any result and
     * the sqrt -- 576 per generated chunk, nearly
     * all far from spawn -- is skipped. Inside the
     * cap the old sqrt value is returned bit for
     * bit; extreme coordinates overflow the square
     * to Inf and land on the cap, same saturated
     * verdicts as before. Internal for tests.
     */
    internal inline fun spawnDist(x: Int, z: Int): Float {
        val c = spawnCenterCache
        val dx = (x - c[0]).toFloat()
        val dz = (z - c[1]).toFloat()
        val d2 = dx * dx + dz * dz
        return if (d2 >= 78400f) 280f else sqrt(d2)
    }

    fun spawnBlock(): IntArray {
        // Volatile fast path (v1.39.0): the HUD asks twice a
        // frame and generation/stamping ask per chunk; only the
        // first computation needs the lock.
        spawnCache?.let { return it }
        return synchronized(this) { computeSpawnBlock() }
    }

    private fun computeSpawnBlock(): IntArray {
        spawnCache?.let { return it }
        val center = spawnCenter()
        var best: IntArray? = null
        var bestScore = Int.MAX_VALUE
        var radius = 0
        val maxRadius = if (generatorVersion >= 10) 512 else 96
        while (radius <= maxRadius &&
            (best == null ||
                (generatorVersion >= 10 && bestScore >= 40))
        ) {
            for (dz in -radius..radius step 4) {
                for (dx in -radius..radius step 4) {
                    if (max(abs(dx), abs(dz)) != radius && radius > 0) continue
                    val x = center[0] + dx
                    val z = center[1] + dz
                    val h = terrainHeightRaw(x, z)
                    if (h <= SEA + 1) continue
                    // Never spawn in a river channel (v1.15.0).
                    if (riverMask(x, z) > 0.30f) continue
                    val slope = abs(terrainHeightRaw(x + 3, z) - h) +
                        abs(terrainHeightRaw(x, z + 3) - h)
                    // v10 also prefers lowland spawns so a
                    // seed centre in high mountains still walks
                    // down to gentle ground nearby.
                    var score = slope * 10 + radius +
                        if (generatorVersion >= 10 &&
                            h > SEA + 25
                        ) {
                            (h - SEA - 25) * 2
                        } else {
                            0
                        }
                    if (generatorVersion >= 10) {
                        // Biome diversity (v1.27.0): each seed
                        // prefers a different gentle biome, and
                        // harsh spawns (rainforest depths,
                        // volcano, canyon, glacier) are avoided.
                        val biome = biomeAt(x, z)
                        val preferred = SPAWN_BIOMES[
                            ((strongMix(seed xor 0x42494F4D45L)
                                ushr 16) % SPAWN_BIOMES.size).toInt()
                        ]
                        score += when {
                            biome == preferred -> -60
                            biome == Survival.Biome.PLAINS ||
                                biome == Survival.Biome.CHERRY ||
                                biome == Survival.Biome.MAPLE ||
                                biome == Survival.Biome.MEADOW ||
                                biome == Survival.Biome.BAMBOO -> -20
                            biome == Survival.Biome.RAINFOREST ||
                                biome == Survival.Biome.VOLCANO ||
                                biome == Survival.Biome.CANYON ||
                                biome == Survival.Biome.GLACIER ||
                                biome == Survival.Biome.DESERT ||
                                biome == Survival.Biome.MANGROVE ||
                                biome == Survival.Biome.SNOW -> 120
                            else -> 0
                        }
                    }
                    if (score < bestScore) {
                        bestScore = score
                        best = intArrayOf(x, h + yOffset, z)
                    }
                }
            }
            if (best != null && bestScore < 40) break
            radius += 8
        }
        val result = best ?: intArrayOf(
            center[0],
            max(
                seaLevel + 2,
                terrainHeight(center[0], center[1])
            ),
            center[1]
        )
        spawnCache = result
        return result
    }

    fun spawnX(): Float = spawnBlock()[0] + 0.5f
    fun spawnZ(): Float = spawnBlock()[2] + 0.5f
    fun spawnY(): Float {
        val s = spawnBlock()
        return heightAt(s[0], s[2]) + 1.01f
    }

    // ---- deterministic hash noise (global coordinates) -------------------

    /** splitmix64 finalizer: full avalanche (v10 seed mixing). */
    private fun strongMix(v: Long): Long {
        var h = v + -7046029254386353131L
        h = (h xor (h ushr 30)) * -4658895280553007687L
        h = (h xor (h ushr 27)) * -7723592293110705685L
        return h xor (h ushr 31)
    }

    @PublishedApi
    internal val seedMix: Long = strongMix(seed)

    // Noise/hash version shape once (v1.99.0):
    // valueNoise/valueNoiseAbove ask about five
    // ten-thousand times a chunk whether this
    // generator shifts noise by the seed offset,
    // and the hash terms re-judged the version to
    // pick multipliers on every call. The answers
    // depend only on constructor inputs, so they
    // are fields now: the shift is the exact seed
    // offset for v10+ and 0f below (adding 0f is
    // the identity for finite inputs, -0.0 + 0.0
    // floors and fractions the same, NaN stays
    // NaN), and the multipliers are the exact
    // constants each branch used.
    @PublishedApi
    internal val strongNoise: Boolean =
        generatorVersion >= 10
    @PublishedApi
    internal val hashXMult: Long = if (strongNoise) {
        -7046029254386353131L
    } else {
        374761393L
    }
    @PublishedApi
    internal val hashZMult: Long = if (strongNoise) {
        -4658895280553007687L
    } else {
        668265263L
    }
    @PublishedApi
    internal val hash3YMult: Long = if (strongNoise) {
        -7723592293110705685L
    } else {
        2246822519L
    }
    private val noiseOwnerKey: Long =
        if (strongNoise) seedMix else seed

    /** Seed-derived domain offset for v10 noise fields. */
    private val noiseOffsetX: Float =
        ((strongMix(seed xor 0x4E4F49534558L) ushr 20) % 20000L)
            .toFloat() - 10000f
    private val noiseOffsetZ: Float =
        ((strongMix(seed xor 0x4E4F4953455AL) ushr 20) % 20000L)
            .toFloat() - 10000f
    private val noiseShiftX: Float =
        if (strongNoise) noiseOffsetX else 0f
    private val noiseShiftZ: Float =
        if (strongNoise) noiseOffsetZ else 0f

    // Coordinate terms of [hash2] (v1.66.0): valueNoise
    // hashes the four corners of one lattice cell, and
    // the x/z terms repeat across corners (xi and xi+1,
    // zi and zi+1). Computing each term once halves the
    // coordinate multiplies per noise call (eight to
    // four); xor (v10+) and addition (older) are both
    // associative under Long overflow, so every corner
    // hash is bit-identical.
    // Hot small functions inlined (v2.4.0): the
    // hash terms/raw conversions, noise-cache
    // fetch, smoothstep and spawnDist run tens
    // of thousands of times a chunk; inline
    // expands the same expressions at the call
    // site (fields are @PublishedApi for the
    // expansion), so every value is unchanged.
    internal inline fun hash2XTerm(x: Int): Long =
        x.toLong() * hashXMult

    internal inline fun hash2ZTerm(z: Int): Long =
        z.toLong() * hashZMult

    /** [hash2] from precomputed coordinate terms. */
    internal inline fun hash2FromTerms(xTerm: Long, zTerm: Long): Float =
        hashRawToFloat(hash2RawFromTerms(xTerm, zTerm))

    /** Raw 24-bit [hash2] value before the float
     *  division (v1.97.0): the stamp early-rejects
     *  below ask ~2900 candidates a chunk and only
     *  compare against fixed high thresholds, so
     *  they compare this integer against
     *  [hashRawCutoffBelow]/[hashRawCutoffAbove]
     *  instead of paying a float conversion and
     *  division per rejected candidate. Survivors
     *  convert back with [hashRawToFloat], the
     *  exact quotient [hash2] returned. */
    @PublishedApi
    internal inline fun hash2RawFromTerms(
        xTerm: Long, zTerm: Long
    ): Int {
        if (strongNoise) {
            // Strong per-seed mixing (v1.27.0): the seed is
            // avalanched first, coordinates multiply large
            // odd constants and xor in, then two more
            // multiply-xorshift rounds. Changing the seed
            // re-rolls every lattice point, not just details.
            var h = seedMix xor xTerm xor zTerm
            h = (h xor (h ushr 29)) * -7723592293110705685L
            h = h xor (h ushr 32)
            return (h and 0xFFFFFFL).toInt()
        }
        var h = seed + xTerm + zTerm
        h = (h xor (h shr 13)) * 1274126177L
        h = h xor (h shr 16)
        return (h and 0xFFFFFFL).toInt()
    }

    /** Exact float quotient of a raw 24-bit hash
     *  (v1.97.0), the value [hash2]/[hash3] return. */
    internal inline fun hashRawToFloat(raw: Int): Float =
        raw.toFloat() / 0xFFFFFFL.toFloat()

    private inline fun hash2(x: Int, z: Int): Float =
        hash2FromTerms(hash2XTerm(x), hash2ZTerm(z))

    /** Raw [hash2] for integer early-rejects. */
    internal inline fun hash2Raw(x: Int, z: Int): Int =
        hash2RawFromTerms(hash2XTerm(x), hash2ZTerm(z))

    private inline fun hash3(x: Int, y: Int, z: Int): Float =
        hash3FromBase(hash3ColumnBase(x, z), y)

    /**
     * Column-constant half of [hash3] (v1.56.0): the ore/cave
     * loop hashes every underground row of a column, and the
     * x/z terms never change down the column. Xor (v10+) and
     * addition (older) are both associative under Long
     * overflow, so splitting the base out is bit-exact.
     */
    internal inline fun hash3ColumnBase(x: Int, z: Int): Long =
        if (strongNoise) {
            seedMix xor
                (x.toLong() * hashXMult) xor
                (z.toLong() * hashZMult)
        } else {
            seed * 31L + x.toLong() * hashXMult +
                z.toLong() * hashZMult
        }

    /**
     * Raw 24-bit [hash3] value before the float division
     * (v1.66.0): the underground ore loop hashes every
     * row of a column and only compares against four
     * fixed thresholds, so it compares this integer
     * against [ORE_CUTOFFS] instead of paying a float
     * conversion and division per row. The cutoffs are
     * exact: cutoff t is the largest raw value whose
     * float quotient raw / 0xFFFFFF is still below the
     * threshold, so raw <= cutoff decides the same as
     * the old float compare for every raw value.
     */
    internal inline fun hash3RawFromBase(base: Long, y: Int): Int {
        if (strongNoise) {
            var h = base xor
                (y.toLong() * hash3YMult)
            h = (h xor (h ushr 29)) * -4265267296055464877L
            h = h xor (h ushr 32)
            return (h and 0xFFFFFFL).toInt()
        }
        var h = base + y.toLong() * hash3YMult
        h = (h xor (h shr 13)) * 1274126177L
        h = h xor (h shr 16)
        return (h and 0xFFFFFFL).toInt()
    }

    /** [hash3] with the column base precomputed (v1.56.0). */
    internal inline fun hash3FromBase(base: Long, y: Int): Float =
        hash3RawFromBase(base, y).toFloat() / 0xFFFFFFL.toFloat()

    // Inline prologue helpers (v2.3.0): valueNoise /
    // valueNoiseAbove run about fifty thousand times
    // a chunk and each paid five small calls
    // (floorToInt x2, smooth x2, noiseSlot) for a
    // few arithmetic ops. Inlined, the same
    // expressions expand at the call site; every
    // float/int operation and its order is unchanged.
    private inline fun smooth(t: Float): Float =
        t * t * (3f - 2f * t)

    /**
     * Exact `floor(v).toInt()` without the double library
     * call (v1.70.0): valueNoise/valueNoiseAbove take the
     * lattice cell twice per call and generation pays it
     * tens of thousands of times per chunk. Truncation
     * toward zero plus a negative correction is floor for
     * every finite in-range value; out-of-range, NaN and
     * infinities keep the old saturating path, so the
     * result (and the fractional part derived from it) is
     * identical for every input.
     */
    internal inline fun floorToInt(v: Float): Int {
        if (v > -2147483648f && v < 2147483648f) {
            val t = v.toInt()
            return if (v < 0f && t.toFloat() != v) t - 1 else t
        }
        return floor(v).toInt()
    }

    /**
     * Per-thread lattice-corner cache for
     * [valueNoise] (v1.94.0): the generation fields
     * are low-frequency (temperature base lattice
     * ~357 blocks, its top octave ~38, ecosystem
     * and mask lattices hundreds), so a 24x24
     * sampling grid asks for the same lattice cell
     * hundreds of times -- about 20.7k valueNoise
     * calls and 83k corner hashes per chunk,
     * nearly all repeats. 128 direct-mapped slots
     * keyed by the exact lattice cell (xi, zi) hold
     * the four corner floats; a hit runs the same
     * interpolation on the same values, bit for
     * bit. The owner key is the only input the
     * corners depend on (seedMix for v10+, seed
     * below), so switching worlds or seeds on one
     * thread invalidates the table instead of
     * serving another world's corners, and two
     * worlds with the same key legitimately share.
     * Thread-confined, no locking. 512 slots since
     * v1.96.0 (was 128): conflict evictions were a
     * visible share of the remaining misses, and
     * valueNoiseAbove now shares the table (below).
     */
    private class NoiseCache {
        var ownerKey = 0L
        var ownerStrong = false
        var primed = false
        val keys = LongArray(512)
        val valid = BooleanArray(512)
        // Delta form (v2.1.0): each slot holds
        // (a, b - a, c - a, a - b - c + d), the
        // exact float results the interpolation
        // recomputed on every hit -- five
        // subtractions per call, about fifty
        // thousand calls a chunk at a nine-tenths
        // hit rate. The hit and miss paths run
        // the same expression in the same order
        // on the same values, bit for bit.
        val deltas = FloatArray(512 * 4)
        var hits = 0L
        var misses = 0L
        // Generation early-out counters (v1.95.0):
        // river gradient-probe skips and plateau
        // second-noise skips, for tests/counting.
        var riverEarly = 0L
        var riverTotal = 0L
        var plateauSkip = 0L
        var plateauTotal = 0L
        // valueNoiseAbove cache counters (v1.96.0),
        // kept apart from hits/misses so the
        // valueNoise hit-rate measure stays comparable.
        var aboveHits = 0L
        var aboveTotal = 0L
    }

    /** This thread's noise cache, invalidated when
     *  the world/seed owner changed (v1.96.0: the
     *  owner check valueNoise ran inline, shared
     *  with valueNoiseAbove). */
    private inline fun noiseCacheFor(): NoiseCache {
        val cache = noiseCache.get()
        val strong = strongNoise
        val owner = noiseOwnerKey
        if (!cache.primed || cache.ownerKey != owner ||
            cache.ownerStrong != strong
        ) {
            cache.primed = true
            cache.ownerKey = owner
            cache.ownerStrong = strong
            cache.valid.fill(false)
        }
        return cache
    }

    /** Slot for a lattice cell (v1.96.0, mask for
     *  the 512-slot table). */
    private inline fun noiseSlot(xi: Int, zi: Int): Int {
        var slotHash = xi * -1640531527
        slotHash = slotHash xor (zi * -2048144789)
        slotHash = slotHash xor (slotHash ushr 13)
        return slotHash and 511
    }

    /** valueNoiseAbove cache counts of this thread
     *  (v1.96.0): hits, total. */
    internal fun valueNoiseAboveStats(): LongArray {
        val cache = noiseCache.get()
        return longArrayOf(cache.aboveHits, cache.aboveTotal)
    }

    /** Hit/miss counts of this thread's noise
     *  cache (v1.94.0), for tests and counting. */
    internal fun noiseCacheStats(): LongArray {
        val cache = noiseCache.get()
        return longArrayOf(cache.hits, cache.misses)
    }

    /** Early-out counts of this thread (v1.95.0):
     *  riverEarly, riverTotal, plateauSkip,
     *  plateauTotal. For tests and counting. */
    internal fun genEarlyOutStats(): LongArray {
        val cache = noiseCache.get()
        return longArrayOf(
            cache.riverEarly, cache.riverTotal,
            cache.plateauSkip, cache.plateauTotal
        )
    }

    /**
     * Largest raw 24-bit hash value whose float
     * quotient raw / 0xFFFFFF is below [t]
     * (v1.95.0), or -1 when none is: comparing
     * raw <= hashRawCutoffBelow(t) decides the
     * same as hash3FromBase(...) < t for every
     * raw value, without the per-cell float
     * conversion and division. The estimate is
     * corrected against the exact float quotient,
     * so the boundary is exact, not approximate.
     */
    internal fun hashRawCutoffBelow(t: Float): Int {
        if (t <= 0f) return -1
        if (t > 1f) return 0xFFFFFF
        var c = (t * 16777215f).toInt()
            .coerceIn(0, 0xFFFFFF)
        while (c < 0xFFFFFF &&
            (c + 1).toFloat() / 16777215f < t
        ) c++
        while (c >= 0 &&
            c.toFloat() / 16777215f >= t
        ) c--
        return c
    }

    /** Largest raw value whose quotient is at
     *  most [t] (v1.95.0): raw > this decides
     *  the same as the float quotient > t. */
    internal fun hashRawCutoffAbove(t: Float): Int {
        if (t < 0f) return -1
        if (t >= 1f) return 0xFFFFFF
        var c = (t * 16777215f).toInt()
            .coerceIn(0, 0xFFFFFF)
        while (c < 0xFFFFFF &&
            (c + 1).toFloat() / 16777215f <= t
        ) c++
        while (c >= 0 &&
            c.toFloat() / 16777215f > t
        ) c--
        return c
    }

    @PublishedApi internal fun valueNoise(
        xIn: Float, zIn: Float
    ): Float {
        // v10: every noise field is domain-shifted by a
        // seed-derived offset, so continents, temperature,
        // humidity and ecosystem districts all move with the
        // seed instead of keeping one skeleton.
        val x = xIn + noiseShiftX
        val z = zIn + noiseShiftZ
        val xi = floorToInt(x)
        val zi = floorToInt(z)
        val xf = smooth(x - xi)
        val zf = smooth(z - zi)
        val cache = noiseCacheFor()
        val key = (xi.toLong() shl 32) or
            (zi.toLong() and 0xFFFFFFFFL)
        val slot = noiseSlot(xi, zi)
        val at = slot * 4
        if (cache.valid[slot] && cache.keys[slot] == key) {
            cache.hits++
            val deltas = cache.deltas
            return deltas[at] + deltas[at + 1] * xf +
                deltas[at + 2] * zf +
                deltas[at + 3] * xf * zf
        }
        cache.misses++
        // Shared corner terms (v1.66.0): four coordinate
        // multiplies instead of eight, same corner hashes.
        val xTerm0 = hash2XTerm(xi)
        val xTerm1 = hash2XTerm(xi + 1)
        val zTerm0 = hash2ZTerm(zi)
        val zTerm1 = hash2ZTerm(zi + 1)
        val a = hash2FromTerms(xTerm0, zTerm0)
        val b = hash2FromTerms(xTerm1, zTerm0)
        val c = hash2FromTerms(xTerm0, zTerm1)
        val d = hash2FromTerms(xTerm1, zTerm1)
        val ba = b - a
        val ca = c - a
        val cross = a - b - c + d
        cache.keys[slot] = key
        cache.valid[slot] = true
        cache.deltas[at] = a
        cache.deltas[at + 1] = ba
        cache.deltas[at + 2] = ca
        cache.deltas[at + 3] = cross
        return a + ba * xf + ca * zf + cross * xf * zf
    }

    /**
     * Exact `valueNoise(x, z) > threshold` (v1.48.0
     * early rejection, v1.96.0 lattice cache): cave
     * and cavern carving ask this for every
     * underground row -- tens of thousands of calls
     * per chunk -- but the inputs move xi and zi
     * together with y, so a whole chunk touches
     * only about 128 distinct lattice cells for the
     * shallow cave noise (about 34 cavern, 55/37
     * deep): each cell is asked well over a hundred
     * times. The call therefore reads the shared
     * lattice-corner cache first; a hit runs the
     * same interpolation on the same corner floats
     * and compares directly, and a miss computes
     * the four corners, fills the cache and compares
     * the same value. Either way the verdict is
     * exactly valueNoise(x, z) > threshold, bit for
     * bit (goldens guard this); the old per-corner
     * early rejection is gone because a filled cell
     * serves the next hundred calls hash-free.
     */
    internal fun valueNoiseAbove(
        xIn: Float, zIn: Float, threshold: Float
    ): Boolean {
        val x = xIn + noiseShiftX
        val z = zIn + noiseShiftZ
        val xi = floorToInt(x)
        val zi = floorToInt(z)
        val xf = smooth(x - xi)
        val zf = smooth(z - zi)
        val cache = noiseCacheFor()
        cache.aboveTotal++
        val key = (xi.toLong() shl 32) or
            (zi.toLong() and 0xFFFFFFFFL)
        val slot = noiseSlot(xi, zi)
        val at = slot * 4
        val a: Float
        val ba: Float
        val ca: Float
        val cross: Float
        if (cache.valid[slot] && cache.keys[slot] == key) {
            cache.aboveHits++
            val deltas = cache.deltas
            a = deltas[at]
            ba = deltas[at + 1]
            ca = deltas[at + 2]
            cross = deltas[at + 3]
        } else {
            val xTerm0 = hash2XTerm(xi)
            val xTerm1 = hash2XTerm(xi + 1)
            val zTerm0 = hash2ZTerm(zi)
            val zTerm1 = hash2ZTerm(zi + 1)
            a = hash2FromTerms(xTerm0, zTerm0)
            val b = hash2FromTerms(xTerm1, zTerm0)
            val c = hash2FromTerms(xTerm0, zTerm1)
            val d = hash2FromTerms(xTerm1, zTerm1)
            ba = b - a
            ca = c - a
            cross = a - b - c + d
            cache.keys[slot] = key
            cache.valid[slot] = true
            cache.deltas[at] = a
            cache.deltas[at + 1] = ba
            cache.deltas[at + 2] = ca
            cache.deltas[at + 3] = cross
        }
        val value = a + ba * xf + ca * zf + cross * xf * zf
        return value > threshold
    }

    // Four octaves unrolled (v1.70.0): the repeat loop
    // re-derived amp/freq by recurrence on every call.
    // amp halves exactly (0.55, 0.275, 0.1375, 0.06875);
    // freq stays written as the recurrence products
    // because the decimal literals 4.41f/9.261f differ
    // from 2.1f*2.1f / *2.1f by one ulp (checked), and
    // the sum accumulates in the same order from 0f, so
    // the result is bit-identical (V170Test pins it).
    @PublishedApi internal inline fun fbm(
        x: Float, z: Float
    ): Float {
        var sum = 0f
        // First octave unit multiply dropped
        // (v1.98.0): x * 1f is x for every finite
        // input and NaN stays NaN, bit for bit.
        sum += 0.55f * valueNoise(x, z)
        sum += 0.275f * valueNoise(x * 2.1f, z * 2.1f)
        sum += 0.1375f * valueNoise(x * (2.1f * 2.1f), z * (2.1f * 2.1f))
        sum += 0.06875f * valueNoise(x * (2.1f * 2.1f * 2.1f), z * (2.1f * 2.1f * 2.1f))
        return sum
    }

    /**
     * Terrain surface height at a global column. Continents and oceans come
     * from low-frequency noise, hills from higher frequencies; no island
     * falloff and no border — the same formula works at any coordinate.
     */
    /** Low-frequency temperature 0..1 driving biome bands.
     *  Exaggerated worlds stretch it: deserts hotter, snow colder. */
    inline fun temperatureAt(x: Int, z: Int): Float {
        val t = fbm(x * tempFreq + 700f, z * tempFreq + 700f)
        val stretched = 0.5f + (t - 0.5f) * tempStretch
        return stretched.coerceIn(0f, 1f)
    }

    /** Low-frequency humidity 0..1 (independent noise field). */
    inline fun humidityAt(x: Int, z: Int): Float {
        val h = fbm(
            x * humidityFreq + 1400f, z * humidityFreq + 1400f
        )
        val stretched = 0.5f + (h - 0.5f) * humidityStretch
        return stretched.coerceIn(0f, 1f)
    }

    /** Cached snow line (v1.31.0), same value as the formula. */
    @PublishedApi internal val snowLineCached: Int = when {
        generatorVersion < 2 -> 30
        else -> (42f + 46f * exKCached).toInt().coerceAtMost(190)
    }

    /** Height where snow takes over (snow peaks). */
    inline fun snowLine(): Int = snowLineCached

    fun biomeAt(x: Int, z: Int): Survival.Biome =
        if (isEarth1to1) {
            val lat = kotlin.math.abs(
                Earth1to1.latAtLocal(z)
            )
            val elev = Earth1to1.elevAtLocal(x, z)
            when {
                elev > 3500f || lat > 66.0 ->
                    Survival.Biome.SNOW
                lat in 15.0..35.0 && elev < 800f ->
                    Survival.Biome.DESERT
                lat < 12.0 -> Survival.Biome.JUNGLE
                else -> Survival.Biome.PLAINS
            }
        } else if (isBeijing) {
            Survival.Biome.PLAINS
        } else if (isEarth) {
            EarthTemplate.biomeAt(x, z, earthScale)
        } else if (isDimension) {
            Survival.Biome.DESERT
        } else {
            biomeForGen(
                x, z, temperatureAt(x, z), humidityAt(x, z),
                terrainHeightRaw(x, z)
            )
        }

    /**
     * [biomeAt] with the column height already known (v1.35.0):
     * minimap sampling had just computed terrainHeight and
     * biomeAt recomputed the whole height formula per cell.
     * Same decision, value for value.
     */
    fun biomeAtHeight(
        x: Int, z: Int, height: Int
    ): Survival.Biome =
        if (isBeijing) {
            Survival.Biome.PLAINS
        } else if (isEarth) {
            EarthTemplate.biomeAt(x, z, earthScale)
        } else if (isDimension) {
            Survival.Biome.DESERT
        } else biomeForGen(
            x, z, temperatureAt(x, z), humidityAt(x, z),
            // World height in, legacy height decides
            // (v1.75.0).
            height - yOffset
        )

    /**
     * Plateau-aware biome (v4.3.0): wet lowland biomes
     * do not claim plateau country. The old decision
     * said rainforest on a plateau while generation
     * surfaced grass/snow there, so the map and the
     * region label disagreed with the ground. Generator
     * v17 applies this in the decision itself; older
     * worlds apply it only for display (see
     * [displayBiomeAt]), generation untouched.
     */
    internal fun plateauBiome(
        x: Int, z: Int, heightRaw: Int, temperature: Float,
        biome: Survival.Biome
    ): Survival.Biome {
        if (generatorVersion < 17) return biome
        return plateauOverride(x, z, heightRaw, temperature, biome)
    }

    private fun plateauOverride(
        x: Int, z: Int, heightRaw: Int, temperature: Float,
        biome: Survival.Biome
    ): Survival.Biome {
        // Wet dispatch once (v6.2.0 audit):
        // five compares became one when.
        val wet = when (biome) {
            Survival.Biome.RAINFOREST,
            Survival.Biome.JUNGLE,
            Survival.Biome.MANGROVE,
            Survival.Biome.SWAMP,
            Survival.Biome.WETLAND -> true
            else -> false
        }
        if (!wet || heightRaw < plateauMinHeight) return biome
        if (plateauMask(x, z) <= 0.55f) return biome
        return if (temperature < 0.34f ||
            heightRaw >= snowLineCached - 2
        ) {
            Survival.Biome.SNOW
        } else {
            Survival.Biome.MEADOW
        }
    }

    /**
     * Single display decision (v4.3.0) for the map,
     * minimap, region label, legend and tap/teleport
     * naming: ecology + altitude + plateau + abstract
     * stacking, exactly what generation used. Loaded
     * and unloaded cells answer identically.
     */
    fun displayBiomeAt(x: Int, z: Int): Survival.Biome {
        val biome = biomeAt(x, z)
        if (isDimension || generatorVersion >= 17) return biome
        return plateauOverride(
            x, z, terrainHeightRaw(x, z), temperatureAt(x, z),
            biome
        )
    }

    fun displayBiomeAtHeight(
        x: Int, z: Int, heightWorld: Int
    ): Survival.Biome {
        val biome = biomeAtHeight(x, z, heightWorld)
        if (isDimension || generatorVersion >= 17) return biome
        return plateauOverride(
            x, z, heightWorld - yOffset, temperatureAt(x, z),
            biome
        )
    }

    /**
     * Parent biome for map highlight (v4.4.0): derived
     * biomes inside a plateau (canyon, cherry, mountain
     * meadow...) belong to the plateau parent; abstract
     * stacked biomes belong to the base biome they were
     * fused onto. Independent canyon keeps its own
     * identity. Sampling and rendering share this.
     */
    fun parentBiomeAt(x: Int, z: Int): Survival.Biome =
        parentBiomeOf(displayBiomeAt(x, z), x, z)

    /**
     * Parent biome from an already-known display biome
     * (v6.4.0 map engine): the unified sampler has the
     * display identity in hand and must not pay for a
     * second biome decision per cell.
     */
    fun parentBiomeOf(
        display: Survival.Biome, x: Int, z: Int
    ): Survival.Biome {
        if (isDimension) return display
        if (generatorVersion >= 15 && abstractStacked(x, z)) {
            val base = plateauOverride(
                x, z, terrainHeightRaw(x, z),
                temperatureAt(x, z),
                Survival.biomeForV15(
                    temperatureAt(x, z), humidityAt(x, z),
                    terrainHeightRaw(x, z), SEA,
                    snowLineCached, ecoNoise(x, z),
                    ecoNoise2(x, z), ecoRare(x, z), ecoEx,
                    anchorEntryFor(
                        x, z, ecoNoise(x, z), ecoNoise2(x, z)
                    ),
                    v17ShareAdjust = generatorVersion >= 17,
                    v28SnowAdjust = generatorVersion >= 28,
                v36ScaleAdjust = generatorVersion >= 36,
                    v38BlackSand = generatorVersion >= 38
                )
            )
            if (display != base) return base
        }
        if (isPlateau(x, z) &&
            display != Survival.Biome.MEADOW &&
            display != Survival.Biome.SNOW &&
            display != Survival.Biome.DESERT
        ) {
            return Survival.Biome.MEADOW
        }
        return display
    }

    /**
     * Map/minimap surface colour (v5.6.0): the
     * actual surface, not only the biome enum.
     * Snow cover by height/temperature (the same
     * Nature18 cover chunk generation hashes per
     * column) blends toward snow colour, so a
     * snow-covered plateau no longer paints solid
     * flower-pink on the minimap while the ground
     * is white. One source for big map, minimap
     * and fallback minimap.
     */
    fun mapSurfaceColor(
        x: Int, z: Int, heightWorld: Int,
        biome: Survival.Biome
    ): Int {
        val base = Ecology32.mapColor(biome)
        if (isDimension || generatorVersion < 18) return base
        if (biome == Survival.Biome.SNOW ||
            biome == Survival.Biome.GLACIER
        ) {
            return base
        }
        val h = heightWorld - yOffset
        if (h <= SEA + 6) return base
        val cover = Nature18.snowCover(
            temperatureAt(x, z), h, SEA, snowLine(),
            humidityAt(x, z)
        )
        if (cover <= 0.20f) return base
        val t = ((cover - 0.20f) / 0.60f)
            .coerceIn(0f, 1f)
        val snow = Ecology32.mapColor(Survival.Biome.SNOW)
        fun mix(a: Int, b: Int, shift: Int): Int {
            val av = (a shr shift) and 0xFF
            val bv = (b shr shift) and 0xFF
            return (av + (bv - av) * t).toInt()
                .coerceIn(0, 255) shl shift
        }
        return (0xFF shl 24) or mix(base, snow, 16) or
            mix(base, snow, 8) or mix(base, snow, 0)
    }

    fun parentBiomeAtHeight(
        x: Int, z: Int, heightWorld: Int
    ): Survival.Biome = parentBiomeAt(x, z)

    /** Plateau mask 0..1: flat-topped highland regions. Generator v3
     *  uses a lower frequency so plateaus are whole districts, and the
     *  mask edge is wide so the rim is a continuous slope, not steps. */
    /** Spawn-country suppression (v4): plateau/mountain/valley masks
     *  fade in away from the origin so a new world never spawns on a
     *  snow-plateau disc with a circular rim. */
    private inline fun spawnFade(x: Int, z: Int): Float {
        if (generatorVersion < 4) return 1f
        if (generatorVersion >= 10) {
            // Wide, slow feather around the seed spawn centre
            // (v1.27.0): mountain/plateau/valley masks return
            // over 60..280 blocks, so no ring wall forms at
            // the edge of the suppressed disc.
            return smoothstep(60f, 280f, spawnDist(x, z))
        }
        val d = originDist(x, z)
        return smoothstep(36f, spawnFadeHi, d)
    }

    fun plateauMask(x: Int, z: Int): Float =
        plateauMask(x, z, spawnFade(x, z))

    private fun plateauMask(x: Int, z: Int, fade: Float): Float {
        if (generatorVersion < 2) return 0f
        if (generatorVersion >= 4) {
            // Fade-zero skip (v1.95.0): the result is
            // multiplied by fade, and near spawn the
            // fade is exactly zero for whole districts
            // -- the four noises below were computed
            // only to be multiplied away. Noise values
            // are finite, so the product is exactly 0.
            if (fade == 0f) return 0f
            // Warped two-octave mask: irregular plateau shapes with
            // natural edges instead of round blobs (v1.13.0).
            val wx = x + (valueNoise(x * 0.003f + 3100f, z * 0.003f + 3100f) - 0.5f) * 90f
            val wz = z + (valueNoise(x * 0.003f + 3700f, z * 0.003f + 3700f) - 0.5f) * 90f
            val edge = plateauEdge
            val a = valueNoise(
                wx * 0.0016f + 2000f, wz * 0.0016f + 2000f
            )
            // Second-noise bound (v1.95.0): p is
            // 0.72a + 0.28b with b in [0, 1], so a
            // below (edge - 0.28 - margin) / 0.72
            // keeps p below edge whatever b is and
            // the smoothstep is exactly 0. The margin
            // covers float rounding in p.
            val stats = noiseCache.get()
            stats.plateauTotal++
            if (a < plateauSkipBound) {
                stats.plateauSkip++
                return 0f
            }
            val p = a * 0.72f +
                valueNoise(wx * 0.0042f + 2400f, wz * 0.0042f + 2400f) * 0.28f
            return smoothstep(edge, plateauEdgeHi, p) * fade
        }
        return if (generatorVersion >= 3) {
            // Single-octave noise: fbm masks transition too sharply
            // and cliff the plateau rim (measured max slope 35 -> 3).
            val p = valueNoise(x * 0.0016f + 2000f, z * 0.0016f + 2000f)
            smoothstep(0.60f, 0.78f, p)
        } else {
            val p = fbm(x * 0.0035f + 2000f, z * 0.0035f + 2000f)
            ((p - 0.64f) / 0.14f).coerceIn(0f, 1f)
        }
    }

    fun isPlateau(x: Int, z: Int): Boolean =
        plateauMask(x, z) > 0.55f &&
            terrainHeightRaw(x, z) >= plateauMinHeight

    /**
     * Smoothstep with saturated early-out (v1.68.0): the
     * generator asks this roughly ten times per sampled
     * cell (masks, spawn fade, ecosystem, river, snow
     * cover) and away from the transition band the answer
     * is saturated. For edge1 > edge0, v <= edge0 makes
     * the old t <= 0, coerced to 0, and the polynomial is
     * exactly 0f; v >= edge1 makes t >= 1, coerced to 1,
     * and the polynomial is exactly 1f. NaN inputs and
     * edge1 <= edge0 fall through to the old formula, so
     * every result is bit-identical; saturated calls skip
     * the division, the clamp and the polynomial.
     */
    internal inline fun smoothstep(edge0: Float, edge1: Float, v: Float): Float {
        if (edge1 > edge0) {
            if (v <= edge0) return 0f
            if (v >= edge1) return 1f
        }
        val t = ((v - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Mountain district mask 0..1 (generator v3). */
    fun mountainMask(x: Int, z: Int): Float =
        mountainMask(x, z, spawnFade(x, z))

    private fun mountainMask(x: Int, z: Int, fade: Float): Float {
        if (generatorVersion < 3) return 0f
        // Fade-zero skip (v1.95.0, see plateauMask).
        if (fade == 0f) return 0f
        val m = valueNoise(x * 0.002f + 4200f, z * 0.002f + 4200f)
        return smoothstep(0.55f, 0.75f, m) * fade
    }

    /** Valley mask 0..1 (generator v3): a winding low band. */
    fun valleyMask(x: Int, z: Int): Float =
        valleyMask(x, z, spawnFade(x, z))

    private fun valleyMask(x: Int, z: Int, fade: Float): Float {
        if (generatorVersion < 3) return 0f
        // Fade-zero skip (v1.95.0, see plateauMask).
        if (fade == 0f) return 0f
        val v = valueNoise(x * 0.0022f + 6100f, z * 0.0022f + 6100f)
        val band = 1f - abs(v - 0.5f) * 2f
        return smoothstep(0.75f, 0.97f, band) * fade
    }

    /**
     * River channel mask 0..1 (generator v5, v1.15.0): a warped
     * low-frequency noise level band. The band is one continuous
     * winding contour, so carved channels run long distances and
     * merge into lakes and the sea at the same water level instead
     * of ending as isolated ponds. Exaggerated worlds get a wider
     * band. Zero for older generators (their terrain never changes).
     */
    fun riverMask(x: Int, z: Int): Float {
        if (generatorVersion < 5) return 0f
        val warpAmp = riverWarpAmp
        val wx = x + (valueNoise(
            x * 0.004f + 9100f, z * 0.004f + 9100f
        ) - 0.5f) * warpAmp
        val wz = z + (valueNoise(
            x * 0.004f + 9700f, z * 0.004f + 9700f
        ) - 0.5f) * warpAmp
        // Distance to the noise contour v=0.5, estimated from the
        // local gradient: a plain value band would be tens of blocks
        // wide where the noise is flat and hair-thin where it is
        // steep. Normalising by the gradient keeps the channel a
        // steady few blocks wide along its whole course.
        val freq = 0.0045f
        val v = valueNoise(wx * freq + 10300f, wz * freq + 10300f)
        val halfWidth = riverHalfWidth
        // Gradient-probe early-out (v1.95.0):
        // valueNoise is a convex combination of its
        // corners with smooth interpolation, so its
        // partial derivatives are at most 1.5 in
        // magnitude (interpolation slope 6u(1-u)
        // <= 1.5, corner differences <= 1). The
        // probes step 4 * freq = 0.018 in noise
        // space, so |gx| and |gz| are at most
        // 1.5 * 0.018 / 4 = 0.00675 and grad at
        // most 0.00955. When |v - 0.5| reaches
        // halfWidth * 0.0098 (bound plus float
        // margin), dist = |v - 0.5| / grad is at
        // least halfWidth -- or grad is under the
        // 1e-6 floor below -- and either way the
        // mask is exactly 0, so the two probe
        // noises and the square root are skipped.
        // Most sampled cells are far from the
        // contour and take this exit.
        val stats = noiseCache.get()
        stats.riverTotal++
        if (abs(v - 0.5f) >= riverEarlyBound) {
            stats.riverEarly++
            return 0f
        }
        val gx = (valueNoise(
            (wx + 4f) * freq + 10300f, wz * freq + 10300f
        ) - v) / 4f
        val gz = (valueNoise(
            wx * freq + 10300f, (wz + 4f) * freq + 10300f
        ) - v) / 4f
        val grad = sqrt(gx * gx + gz * gz)
        if (grad < 1e-6f) return 0f
        val dist = abs(v - 0.5f) / grad
        return 1f - smoothstep(
            riverHalfWidthLo, halfWidth, dist
        )
    }

    /** True on a carved river channel column (generator v5). */
    fun isRiver(x: Int, z: Int): Boolean = riverMask(x, z) > 0.55f

    /** Snow-covered high plateau (generator v3): plateau country that
     *  is cold or high enough to hold snow all year. */
    fun isSnowPlateau(x: Int, z: Int): Boolean {
        if (generatorVersion < 3) return false
        if (plateauMask(x, z) <= 0.55f) return false
        return if (generatorVersion >= 4) {
            // Stricter in v4: ordinary plateaus stay green; only truly
            // cold or high plateau country holds snow.
            temperatureAt(x, z) < 0.34f ||
                terrainHeightRaw(x, z) >= snowLine() - 2
        } else {
            temperatureAt(x, z) < 0.42f ||
                terrainHeightRaw(x, z) >= snowLine() - 6
        }
    }

    fun isValley(x: Int, z: Int): Boolean =
        generatorVersion >= 3 && valleyMask(x, z) > 0.55f &&
            plateauMask(x, z) <= 0.55f

    /** Terrain districts for material/tree rules (generator v3). */
    enum class TerrainZone {
        PLAINS, HILLS, VALLEY, MOUNTAIN, PLATEAU, SNOW_PLATEAU,
        DESERT, SNOW, JUNGLE, RAINFOREST
    }

    fun terrainZone(x: Int, z: Int): TerrainZone {
        val biome = biomeAt(x, z)
        if (generatorVersion < 3) {
            return when (biome) {
                Survival.Biome.DESERT -> TerrainZone.DESERT
                Survival.Biome.SNOW -> TerrainZone.SNOW
                Survival.Biome.JUNGLE -> TerrainZone.JUNGLE
                Survival.Biome.RAINFOREST -> TerrainZone.RAINFOREST
                else -> TerrainZone.PLAINS
            }
        }
        if (isSnowPlateau(x, z)) return TerrainZone.SNOW_PLATEAU
        if (isPlateau(x, z)) return TerrainZone.PLATEAU
        if (isValley(x, z)) return TerrainZone.VALLEY
        if (mountainMask(x, z) > 0.55f &&
            terrainHeightRaw(x, z) > SEA + 10
        ) {
            return TerrainZone.MOUNTAIN
        }
        return when (biome) {
            Survival.Biome.DESERT -> TerrainZone.DESERT
            Survival.Biome.SNOW -> TerrainZone.SNOW
            Survival.Biome.JUNGLE -> TerrainZone.JUNGLE
            Survival.Biome.RAINFOREST -> TerrainZone.RAINFOREST
            else ->
                if (terrainHeightRaw(x, z) > SEA + 7) {
                    TerrainZone.HILLS
                } else {
                    TerrainZone.PLAINS
                }
        }
    }

    /**
     * Surface height in world coordinates (v1.75.0): the
     * legacy formula value plus this world's surface shift.
     * Generation internals use [terrainHeightRaw] so every
     * older formula stays bit-identical.
     */
    fun terrainHeight(x: Int, z: Int): Int {
        if (generatorVersion >= 14 && !isDimension &&
            !isEarth && !isEarth1to1
        ) {
            patternBaseAt(x, z)?.let { return it + yOffset }
        }
        return terrainHeightRaw(x, z) + yOffset
    }

    private fun terrainHeightRaw(x: Int, z: Int): Int =
        terrainHeightSampled(x, z, null)

    private fun terrainHeightSampled(
        x: Int, z: Int, sample: ColumnSample?
    ): Int {
        if (isBeijing) return BeijingTemplate.GROUND
        if (isEarth1to1) return Earth1to1.coarseHeightAt(
            x, z, SEA
        )
        if (isEarth) return EarthTemplate.heightAt(x, z, earthScale)
        if (isDimension) return starHeight(x, z)
        if (generatorVersion < 2) {
            // Legacy formula: old saves keep their exact terrain forever.
            val continent = fbm(x * 0.0045f + 300f, z * 0.0045f + 300f)
            val hills = fbm(x * 0.035f, z * 0.035f)
            val mountains = fbm(x * 0.008f + 100f, z * 0.008f + 100f)
            var h = 1f + continent * 24f + hills * 6f +
                max(0f, mountains - 0.58f) * 40f
            val d = originDist(x, z)
            if (d < 40f) {
                val t = d / 40f
                h = h * (0.35f + 0.65f * t) + (SEA + 4f) * (0.65f - 0.65f * t)
            }
            return h.toInt().coerceIn(2, HEIGHT - 16)
        }
        if (generatorVersion >= 3) {
            val base = terrainHeightV3(x, z, sample)
            return if (generatorVersion >= 9) {
                ecoHeightAdjust(x, z, base, sample)
            } else {
                base
            }
        }
        // Generator v2: domain warp bends ranges and coasts, ridged noise
        // sharpens peaks, plateau mask flattens highlands, exaggerated
        // mode scales everything up and carves canyons. No height cap
        // beyond the world height itself.
        val warpAmp = if (exaggerated) 72f else 38f
        val wx = x + (fbm(x * 0.006f + 900f, z * 0.006f + 900f) - 0.5f) * warpAmp
        val wz = z + (fbm(x * 0.006f + 1300f, z * 0.006f + 1300f) - 0.5f) * warpAmp
        val continent = fbm(wx * 0.0045f + 300f, wz * 0.0045f + 300f)
        val hills = fbm(wx * 0.035f, wz * 0.035f)
        val ridgeRaw = fbm(wx * 0.009f + 100f, wz * 0.009f + 100f)
        val ridge = 1f - abs(2f * ridgeRaw - 1f)
        val ridgeSharp = ridge * ridge * ridge
        var h = if (exaggerated) {
            1f + continent * 32f + hills * 10f +
                max(0f, ridgeSharp - 0.5f) * 210f
        } else {
            1f + continent * 25f + hills * 6f +
                max(0f, ridgeSharp - 0.5f) * 72f
        }
        // Plateau: blend toward a flat highland level (terraced edge).
        val plateau = plateauMask(x, z)
        if (plateau > 0f && h > SEA + 6f) {
            val level = if (exaggerated) 72f else 35f
            val terraced = level + ((h - level) / 7f).toInt() * 2f
            h = h * (1f - plateau * 0.82f) + terraced * (plateau * 0.82f)
        }
        // Canyons (exaggerated): a winding noise band cuts deep gorges.
        if (exaggerated && h > SEA + 5f) {
            val c = fbm(wx * 0.011f + 3000f, wz * 0.011f + 3000f)
            val band = 1f - abs(c - 0.5f) * 2f
            if (band > 0.9f) {
                val depth = (band - 0.9f) / 0.1f
                h -= depth * depth * 44f
            }
        }
        // Gentle flattening near the origin so spawn country is friendly
        // (also keeps canyons/peaks away from the spawn point).
        val d = originDist(x, z)
        val flatRadius = if (exaggerated) 52f else 40f
        if (d < flatRadius) {
            val t = d / flatRadius
            h = h * (0.3f + 0.7f * t) + (SEA + 4f) * (0.7f - 0.7f * t)
        }
        return h.toInt().coerceIn(2, HEIGHT - 16)
    }

    /**
     * Ecosystem height shaping (v9): volcano cones rise from rare
     * warm districts, canyon bands cut deeper, mushroom isles lift
     * out of shallow sea, glacier fields flatten toward an ice
     * shelf. All scale with the exaggeration factor; spawn country
     * is faded out so new worlds start friendly.
     */
    private fun ecoHeightAdjust(
        x: Int, z: Int, base: Int, sample: ColumnSample? = null
    ): Int {
        val fade = if (generatorVersion >= 10) {
            smoothstep(
                80f, 280f,
                if (sample != null && sample.spawnDist >= 0f) {
                    sample.spawnDist
                } else {
                    spawnDist(x, z)
                }
            )
        } else {
            val d = originDist(x, z)
            smoothstep(48f, 120f, d)
        }
        if (fade <= 0f) return base
        var h = base.toFloat()
        val rare = sample?.ecoRare ?: ecoRare(x, z)
        val temp = sample?.temperature ?: temperatureAt(x, z)
        val hum = sample?.humidity ?: humidityAt(x, z)
        // Volcano cone. v15: round cone — the rare-noise
        // peak is a blob, squaring the smoothstep makes
        // contours near-circular, high inside and
        // falling evenly to the rim on every side.
        if (temp > 0.44f && hum < 0.72f) {
            val cone = smoothstep(ecoConeEdge, 0.985f, rare)
            val coneH = if (generatorVersion >= 15) {
                ecoConeHeight * 1.25f
            } else {
                ecoConeHeight
            }
            h += cone * cone * coneH * fade
        }
        // Canyon rift deepening along the eco band.
        if (temp > 0.40f && base > SEA + 5) {
            val band = 1f - abs(
                (sample?.eco2 ?: ecoNoise2(x, z)) - 0.5f
            ) * 2f
            val cut = smoothstep(0.90f, 1f, band)
            h -= cut * cut * ecoCutDepth * fade
        }
        // Mushroom isle lift from shallow water.
        if (rare > 0.935f && hum > 0.52f && temp > 0.42f &&
            base <= SEA + 3
        ) {
            val lift = smoothstep(0.935f, 0.985f, rare)
            h = max(h, SEA + 1f + lift * 3f)
        }
        // Abstract stacking terraces (v3.4.0): stacked
        // districts step into flat layers, layer height
        // from the menu, so the stack reads as strata.
        if (generatorVersion >= 15 && abstractProb > 0f &&
            exaggerated && h > SEA + 2 &&
            abstractStacked(x, z)
        ) {
            val layerH = abstractLayerHeight
                .coerceIn(6, 48).toFloat()
            val rel = h - SEA
            h = SEA + (rel / layerH).toInt() * layerH +
                minOf(rel % layerH, layerH * 0.35f)
        }
        return h.toInt().coerceIn(2, HEIGHT - 16)
    }

    /**
     * Underground cave / stalactite presence (v9): big caverns
     * favour mountain and canyon country (between ranges and
     * rifts), where stalactite cones hang from cavern roofs.
     */
    fun caveDistrict(x: Int, z: Int): Float {
        if (generatorVersion < 9) return 0f
        return caveDistrictFrom(
            mountainMask(x, z), ecoNoise2(x, z)
        )
    }

    /**
     * [caveDistrict] from pre-sampled fields
     * (v1.94.0): deep-underground fill already holds
     * the mountain mask and ecosystem noise for
     * every column in the generation sampling grids
     * (same floats, v12+ is always the v10+ fade
     * formula), so it composes the district from
     * those instead of re-running two noises and a
     * spawn-distance sqrt for each of 64 column
     * pairs per chunk. Internal for tests.
     */
    internal fun caveDistrictFrom(
        mountain: Float, eco2: Float
    ): Float {
        val canyon = 1f - abs(eco2 - 0.5f) * 2f
        return max(mountain, smoothstep(0.82f, 0.98f, canyon))
    }

    /**
     * Generator v3 (v1.10.0): mountains with volume. The old formula let
     * a cubed ridge term decide height on its own, which produced
     * three-block-thick sheet mountains with terraced sides. Here a
     * broad mountain-district uplift carries most of the height, the
     * ridge term only shapes crests at a lower frequency, plateau and
     * valley masks blend smoothly, and nothing is quantised into steps.
     */
    private fun terrainHeightV3(
        x: Int, z: Int, sample: ColumnSample? = null
    ): Int {
        // k scales every exaggerated parameter (v8 slider); k=0 is
        // normal terrain and k=1 the classic exaggerated terrain,
        // so older generators reproduce exactly.
        val k = exKCached
        val warpAmp = v3WarpAmp
        val wx = x + (valueNoise(x * 0.004f + 900f, z * 0.004f + 900f) - 0.5f) * warpAmp
        val wz = z + (valueNoise(x * 0.004f + 1300f, z * 0.004f + 1300f) - 0.5f) * warpAmp
        val continent = fbm(wx * 0.0042f + 300f, wz * 0.0042f + 300f)
        val hills = fbm(wx * 0.018f, wz * 0.018f)
        var h = 1f + continent * v3ContinentAmp +
            hills * v3HillsAmp
        // Mountain districts: broad uplift (the volume) + crest shaping.
        val mountain = sample?.mountain ?: mountainMask(x, z)
        if (mountain > 0f) {
            val ridgeFreq = v3RidgeFreq
            // Ridge products once (v2.2.0): wx *
            // ridgeFreq fed both octaves (the second
            // as (wx * ridgeFreq) * 2.3f), so the
            // same two products in locals keep every
            // float operation and its order.
            val wxRidge = wx * ridgeFreq
            val wzRidge = wz * ridgeFreq
            val ridgeRaw = valueNoise(
                wxRidge + 100f, wzRidge + 100f
            ) * 0.7f + valueNoise(
                wxRidge * 2.3f + 300f,
                wzRidge * 2.3f + 300f
            ) * 0.3f
            val ridge = 1f - abs(2f * ridgeRaw - 1f)
            val crest = ridge * sqrt(ridge)
            val uplift = v3Uplift
            val crestHeight = v3CrestHeight
            h += mountain * (uplift + crest * crestHeight)
        }
        // Valleys: blend down toward a low, gentle floor between ranges.
        val valley = sample?.valley ?: valleyMask(x, z)
        if (valley > 0f && h > SEA + 2f) {
            // v4: valley floors dip below sea level so lakes fill the
            // whole basin to SEA instead of a dry sand bowl with a
            // puddle (true-device screenshot, v1.13.0).
            val floor = if (generatorVersion >= 4) {
                SEA - 3.5f + hills * 2f
            } else {
                SEA + 1.5f + hills * 2.5f
            }
            // Blend amount once (v2.2.0): the same
            // product fed both terms.
            val valleyBlend = valley * 0.85f
            h = h * (1f - valleyBlend) + floor * valleyBlend
        }
        // Plateaus: whole districts blended to a slowly varying level.
        // Snow plateaus sit higher; the rim follows the wide mask edge.
        val plateau = sample?.plateau ?: plateauMask(x, z)
        if (plateau > 0f && h > SEA + 6f) {
            // Level rises continuously as it gets colder: a hard cold
            // threshold would cliff the plateau rim by 26 blocks.
            val coldFactor = 1f - smoothstep(
                0.34f, 0.52f,
                sample?.temperature ?: temperatureAt(x, z)
            )
            val baseLevel = v3WarmLevel +
                v3LevelSpan * coldFactor
            val level = baseLevel +
                (valueNoise(x * 0.003f + 8000f, z * 0.003f + 8000f) - 0.5f) * 7f
            val blend = plateau * 0.9f
            h = h * (1f - blend) + max(h, level) * blend
            // Flat top: pull peaks above the level back down, with a
            // continuous strength so the rim never cliffs.
            val pull = smoothstep(0.45f, 0.85f, plateau) * 0.55f
            h = h * (1f - pull) + level * pull
        }
        // Canyons (exaggerated): wider band, smoother walls than v2.
        // Depth follows the level but is capped so extreme levels
        // carve gorges, not bottomless cuts.
        if (k > 0.05f && h > SEA + 5f) {
            val c = valueNoise(wx * 0.004f + 3000f, wz * 0.004f + 3000f)
            val band = 1f - abs(c - 0.5f) * 2f
            val depth = smoothstep(0.86f, 1f, band)
            // Fade out on plateaus smoothly; a hard mask threshold
            // here cliffed the rim by the full canyon depth.
            h -= depth * depth * 38f * v3CanyonCap *
                (1f - plateau)
        }
        // Origin distance only feeds pre-v10 flattening; v10
        // measures from the seed spawn centre (v1.33.0).
        val d = if (generatorVersion >= 10) {
            0f
        } else {
            originDist(x, z)
        }
        if (generatorVersion >= 10) {
            // Spawn-country flattening around the seed centre
            // with a very wide feather (24..180 blocks): open
            // gentle country at spawn, mountains return so
            // gradually that no circular ring wall forms
            // (v1.27.0 screenshot fix).
            val t = smoothstep(
                24f, 180f,
                if (sample != null && sample.spawnDist >= 0f) {
                    sample.spawnDist
                } else {
                    spawnDist(x, z)
                }
            )
            val gentle = SEA + 3.5f + hills * 2f
            h = gentle * (1f - t) + h * t
        } else if (generatorVersion >= 4) {
            // Feathered spawn flattening: smoothstep over a wide ring
            // so no circular cut edge is visible (v1.13.0).
            val t = smoothstep(16f, 68f, d)
            val gentle = SEA + 3.5f + hills * 2f
            h = gentle * (1f - t) + h * t
        } else {
            val flatRadius = if (exaggerated) 52f else 40f
            if (d < flatRadius) {
                val t = d / flatRadius
                h = h * (0.3f + 0.7f * t) + (SEA + 4f) * (0.7f - 0.7f * t)
            }
        }
        // Rivers (generator v5): carve the channel down to just below
        // sea level so water fills it and connects to lakes/sea.
        // Normal worlds only carve lowland and foothills (the river
        // rises before the high peaks instead of slicing a snow
        // summit); exaggerated worlds carve through mountains as a
        // wider canyon river. Applied after spawn flattening so the
        // channel is never dammed near the origin; the spawn search
        // itself avoids the channel centre.
        if (generatorVersion >= 5) {
            val river = sample?.river ?: riverMask(x, z)
            if (river > 0f) {
                // Reach high enough that most of the channel is a
                // real watercourse through hills, not a dry gully;
                // only the highest peaks stay uncarved (the source).
                val reach = 1f - smoothstep(
                    v3RiverReachLo, v3RiverReachHi, h
                )
                // Centre of the channel carves fully (mask 0.8+),
                // edges blend into the banks.
                val strength = smoothstep(0.30f, 0.80f, river) * reach
                if (strength > 0f) {
                    val bed = SEA - 2f + hills * 1.2f
                    h = h * (1f - strength) + min(h, bed) * strength
                }
            }
        }
        return h.toInt().coerceIn(2, HEIGHT - 16)
    }

    // ---- star-sand dimension (v1.20.0) -----------------------------------
    // Ground terrain (no floating islands): star-sand plains, ember-rock
    // hills and lava pools in the dips. Own formula, own seed; the main
    // world's generator versions never see this code path.

    /** Dimension seed derived from the main world seed. */
    object StarDimension {
        const val SEED_SALT: Long = 0x51A7BEEF1234567L
        fun seedFor(mainSeed: Long): Long = mainSeed xor SEED_SALT
    }

    private fun starHeight(x: Int, z: Int): Int {
        val continent = fbm(x * 0.006f + 900f, z * 0.006f + 900f)
        val hills = fbm(x * 0.032f + 40f, z * 0.032f + 40f)
        val ridge = fbm(x * 0.009f + 500f, z * 0.009f + 500f)
        var h = 10.8f + continent * 10f + hills * 2.5f +
            max(0f, ridge - 0.62f) * 52f
        // Gentle flat around the arrival platform near the origin.
        val d = originDist(x, z)
        if (d < 36f) {
            val t = d / 36f
            h = h * (0.25f + 0.75f * t) + 19f * (0.75f - 0.75f * t)
        }
        return h.toInt().coerceIn(3, HEIGHT - 16)
    }

    private fun generateStarChunk(
        cx: Int, cz: Int, scratch: GenScratch
    ): ChunkColumn {
        val data = ChunkColumn()
        fun idx(lx: Int, y: Int, lz: Int) = (y * CHUNK + lz) * CHUNK + lx
        val baseX = cx * CHUNK
        val baseZ = cz * CHUNK
        val spawn = spawnBlock()
        // Height grid (v1.52.0): slope reads the east/south
        // neighbour heights, which are the next columns' own
        // heights; sampling a 17x17 grid once replaces 768
        // starHeight calls (three fbm groups each) with 289,
        // value for value.
        val grid = scratch.starHeights
        for (gz in 0..CHUNK) {
            for (gx in 0..CHUNK) {
                grid[gz * (CHUNK + 1) + gx] =
                    starHeight(baseX + gx, baseZ + gz)
            }
        }
        for (lz in 0 until CHUNK) {
            for (lx in 0 until CHUNK) {
                val x = baseX + lx
                val z = baseZ + lz
                val hi = grid[lz * (CHUNK + 1) + lx]
                val slope = maxOf(
                    abs(grid[lz * (CHUNK + 1) + lx + 1] - hi),
                    abs(grid[(lz + 1) * (CHUNK + 1) + lx] - hi)
                )
                // Column hash base once (v1.56.0): the x/z
                // terms are constant down the column.
                val hashBase = hash3ColumnBase(x, z)
                for (y in 0..hi) {
                    val b: Int = when {
                        y == 0 -> Blocks.BEDROCK
                        y == hi -> when {
                            hi <= SEA -> Blocks.EMBER_ROCK
                            slope >= 2 || hi >= SEA + 12 ->
                                Blocks.EMBER_ROCK
                            hash2(x * 41 + 3, z * 41 + 7) < 0.12f ->
                                Blocks.EMBER_ROCK
                            else -> Blocks.STAR_SAND
                        }
                        y >= hi - 2 -> if (
                            hash3FromBase(hashBase, y) < 0.4f
                        ) {
                            Blocks.STAR_SAND
                        } else {
                            Blocks.EMBER_ROCK
                        }
                        else -> {
                            val r = hash3FromBase(hashBase, y)
                            when {
                                y < 30 && r < 0.022f -> Blocks.EMBER_ORE
                                y < 12 && r < 0.030f -> Blocks.CRYSTAL
                                else -> Blocks.EMBER_ROCK
                            }
                        }
                    }
                    data[idx(lx, y, lz)] = b
                }
                // Lava pools fill the dips to one surface level.
                if (hi < SEA) {
                    data.fillColumn(lx, lz, hi + 1, SEA, Blocks.LAVA)
                }
                // Sparse decoration on dry star sand, away from spawn.
                if (hi > SEA + 1 && data[idx(lx, hi, lz)] ==
                    Blocks.STAR_SAND &&
                    (abs(x - spawn[0]) >= 5 || abs(z - spawn[2]) >= 5)
                ) {
                    val r = hash2(x * 53 + 9, z * 53 + 1)
                    when {
                        r > 0.996f ->
                            data[idx(lx, hi + 1, lz)] = Blocks.EMBER_BLOCK
                        r > 0.988f ->
                            data[idx(lx, hi + 1, lz)] = Blocks.DEAD_BUSH
                        r > 0.976f ->
                            data[idx(lx, hi + 1, lz)] = Blocks.GRASS_TUFT
                    }
                    // Ember ore also crops out on hill faces.
                    if (slope >= 3 && hash2(x * 59 + 4, z * 59 + 8) > 0.93f) {
                        data[idx(lx, hi, lz)] = Blocks.EMBER_ORE
                    }
                }
            }
        }
        stampStarPlatform(data, baseX, baseZ, spawn)
        return data
    }

    /**
     * Arrival platform (v1.20.0): ember-rock slab with ember-block
     * corner lamps and a ready-made star gate, stamped identically
     * from whichever chunk generates it. Player edits overlay on top.
     */
    private fun stampStarPlatform(
        data: ChunkColumn, baseX: Int, baseZ: Int, spawn: IntArray
    ) {
        val sx = spawn[0]
        val sz = spawn[2]
        val platY = spawn[1]
        fun put(x: Int, y: Int, z: Int, b: Int) {
            val lx = x - baseX
            val lz = z - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (y < 0 || y >= HEIGHT) return
            data[(y * CHUNK + lz) * CHUNK + lx] = b
        }
        for (dz in -3..3) for (dx in -3..3) {
            val x = sx + dx
            val z = sz + dz
            put(x, platY - 1, z, Blocks.EMBER_ROCK)
            put(x, platY, z, Blocks.EMBER_ROCK)
            for (dy in 1..3) put(x, platY + dy, z, Blocks.AIR)
        }
        for ((dx, dz) in arrayOf(
            intArrayOf(-3, -3), intArrayOf(3, -3),
            intArrayOf(-3, 3), intArrayOf(3, 3)
        )) {
            put(sx + dx, platY + 1, sz + dz, Blocks.EMBER_BLOCK)
        }
        put(sx, platY + 1, sz - 2, Blocks.STAR_GATE)
        put(sx, platY + 2, sz - 2, Blocks.STAR_GATE_TOP)
    }

    // ---- chunk generation --------------------------------------------------

    /**
     * Per-thread generation scratch (v1.43.0): one chunk used
     * to allocate eleven 576-cell sampling grids plus the
     * cave-district / height arrays and a ColumnSample
     * (~25KB), and exploration generates on several background
     * threads at once, so the grids were pure GC pressure.
     * Every field is fully rewritten for the generator
     * versions that read it; older versions gate on the
     * hasEco/hasMasks/hasSpawnDist booleans instead of the
     * old empty-array checks, so stale values from a newer
     * world on the same thread are never read and every
     * version's terrain is unchanged (goldens guard this).
     * Re-entrant generation on one thread (never happens
     * today) falls back to a fresh scratch via [inUse].
     */
    private class GenScratch {
        var inUse = false
        val heightGrid = IntArray(GEN_GRID_CELLS)
        val tempGrid = FloatArray(GEN_GRID_CELLS)
        val humidityGrid = FloatArray(GEN_GRID_CELLS)
        val riverGrid = FloatArray(GEN_GRID_CELLS)
        val ecoGrid = FloatArray(GEN_GRID_CELLS)
        val eco2Grid = FloatArray(GEN_GRID_CELLS)
        val ecoRareGrid = FloatArray(GEN_GRID_CELLS)
        val plateauGrid = FloatArray(GEN_GRID_CELLS)
        val valleyGrid = FloatArray(GEN_GRID_CELLS)
        val mountainGrid = FloatArray(GEN_GRID_CELLS)
        val spawnDistGrid = FloatArray(GEN_GRID_CELLS)
        val heights = IntArray(CHUNK * CHUNK)
        // Centre-column raw biome ordinals (v1.97.0):
        // the main column loop already decides the
        // unjittered biome for every centre column;
        // stamp/tree/reed survivors used to re-run
        // the whole decision chain for the same
        // column. -1 = not filled (margin columns
        // keep the direct computation).
        val biomeGrid = IntArray(CHUNK * CHUNK) { -1 }
        // Cave-air cells carved this chunk that the
        // stalactite pass may hang cones in (v1.54.0),
        // packed (y shl 8) or (lz shl 4) or lx, in the
        // old scan's column-then-y order. Grows on demand,
        // count reset per chunk.
        var caveCells = IntArray(4096)
        var caveCellCount = 0
        /** Star-dimension 17x17 height grid (v1.52.0). */
        val starHeights = IntArray((CHUNK + 1) * (CHUNK + 1))
        // Deep-underground tables (v1.94.0): district
        // per 2x2 column pair and the per-y layer /
        // cumulative ore thresholds, rewritten in
        // full for every deep chunk that reads them.
        // top is at most 296 (depth 312), so 320
        // slots cover every y the fill can ask.
        val deepDistricts = FloatArray(64)
        val deepLayerByY = IntArray(320)
        val deepCum = FloatArray(320 * 9)
        // Integer ore cutoffs per y (v1.95.0):
        // five below-thresholds (cumulative four
        // plus coal) and two above-thresholds
        // (0.82 / 0.86 flecks), stride 7.
        val deepRawCut = IntArray(320 * 12)
        // Per-y deep layer flags + cave threshold
        // (v1.96.0): bit0 lava, bit1 deep-ore layer,
        // bit2 stalactite; rewritten with the tables
        // above so the per-cell loops read no list
        // entry and compare no layer name.
        val deepFlagsByY = IntArray(320)
        val deepCaveBaseByY = FloatArray(320)
        // Shallow cave/cavern y terms (v1.96.0):
        // y*0.37 / y*0.23 / y*0.16 / y*0.11 per y,
        // filled to the chunk's highest column; the
        // 256 columns used to recompute the same
        // four products for every row.
        val caveTerms = FloatArray(HEIGHT * 4)
        val sample =
            ColumnSample(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    }

    /**
     * Direct sampling-grid reader for the stamp passes
     * (v1.45.0): decorations/reeds/eco used to receive the
     * gridHeight/gridBiome/gridRiver local functions as
     * Function2 values, so every one of their ~1500 grid
     * reads per chunk went through an interface invoke with
     * boxed Int/Float results. This holder reads the same
     * scratch grids with plain method calls; values are the
     * exact sampled floats/ints the local functions returned
     * (goldens guard this).
     */
    private inner class GridSampler(
        private val baseX: Int,
        private val baseZ: Int,
        private val scratch: GenScratch,
        private val hasEco: Boolean
    ) {
        // Cell origin folded once (v2.1.0):
        // cellOf ran four adds/subtracts around
        // the multiply on every stamp lookup;
        // (z - baseZ + 4) * 24 + (x - baseX + 4)
        // is z * 24 + x plus this constant, the
        // same integer at every world coordinate.
        private val cellOrigin: Int =
            (GEN_MARGIN - baseZ) *
                (CHUNK + GEN_MARGIN * 2) +
                (GEN_MARGIN - baseX)

        private fun cellOf(x: Int, z: Int): Int =
            z * (CHUNK + GEN_MARGIN * 2) + x + cellOrigin

        fun height(x: Int, z: Int): Int =
            scratch.heightGrid[cellOf(x, z)]

        fun river(x: Int, z: Int): Float =
            scratch.riverGrid[cellOf(x, z)]

        fun temperature(x: Int, z: Int): Float =
            scratch.tempGrid[cellOf(x, z)]

        fun humidity(x: Int, z: Int): Float =
            scratch.humidityGrid[cellOf(x, z)]

        fun biome(x: Int, z: Int): Survival.Biome {
            // Centre cache (v1.97.0): the exact
            // biomeRaw the main loop decided for
            // this column from the same sampled
            // fields; margin columns fall through.
            val lx = x - baseX
            val lz = z - baseZ
            if ((lx >= 0 && lx < CHUNK) &&
                (lz >= 0 && lz < CHUNK)
            ) {
                val cached =
                    scratch.biomeGrid[lz * CHUNK + lx]
                if (cached >= 0) {
                    return Survival.Biome.entries[cached]
                }
            }
            return if (hasEco) {
                val cell = cellOf(x, z)
                biomeForGenSampled(
                    scratch.tempGrid[cell],
                    scratch.humidityGrid[cell],
                    scratch.heightGrid[cell],
                    scratch.ecoGrid[cell],
                    scratch.eco2Grid[cell],
                    scratch.ecoRareGrid[cell], x, z
                )
            } else {
                val cell = cellOf(x, z)
                biomeForGen(
                    x, z, scratch.tempGrid[cell],
                    scratch.humidityGrid[cell],
                    scratch.heightGrid[cell]
                )
            }
        }
    }

    private fun generateChunk(cx: Int, cz: Int): ChunkColumn {
        val scratch = genScratch.get()
        if (scratch.inUse) {
            val fresh = GenScratch()
            return if (isDimension) {
                generateStarChunk(cx, cz, fresh)
            } else {
                generateChunkWith(cx, cz, fresh)
            }
        }
        scratch.inUse = true
        try {
            return if (isDimension) {
                generateStarChunk(cx, cz, scratch)
            } else {
                generateChunkWith(cx, cz, scratch)
            }
        } finally {
            scratch.inUse = false
        }
    }

    /**
     * Beijing chunk (v6.12.0): superflat grass plain,
     * real building outlines extruded to their height,
     * real roads/water/green on top. Template data
     * only -- no main-world trees, vegetation, ores,
     * caves, structures or entities (isolation A).
     * Default 1 block = 0.5 m; height scales with the
     * template scale slider.
     */
    private fun generateBeijingChunk(
        cx: Int, cz: Int
    ): ChunkColumn {
        val data = ChunkColumn()
        val baseX = cx * CHUNK
        val baseZ = cz * CHUNK
        val ground = BeijingTemplate.GROUND + yOffset
        // CCTV cantilever overhang (v6.18.0): the top
        // segment hangs over columns outside the baked
        // footprint, air underneath.
        fun cantilever(lx: Int, lz: Int, x: Int, z: Int) {
            val hm = BeijingTemplate.cantileverHeightM(
                x, z, earthScale
            )
            if (hm <= 0) return
            val hFull = (hm * 2 * earthScale).toInt()
                .coerceIn(4, HEIGHT - ground - 8)
            val base = (hFull * 0.72f).toInt()
            for (y in ground + base..ground + hFull) {
                val rel = y - ground
                data.setLocal(
                    lx, y, lz,
                    if ((x + rel) % 8 == 0) {
                        Blocks.PARAPET
                    } else {
                        Blocks.GLASS_WALL
                    }
                )
            }
        }
        for (lz in 0 until CHUNK) {
            for (lx in 0 until CHUNK) {
                val x = baseX + lx
                val z = baseZ + lz
                val col = BeijingTemplate.columnAt(
                    x, z, earthScale
                )
                data.setLocal(lx, 0, lz, Blocks.BEDROCK)
                if (ground > 5) {
                    data.fillColumn(
                        lx, lz, 1, ground - 4, Blocks.STONE
                    )
                }
                for (y in maxOf(1, ground - 3) until ground) {
                    data.setLocal(lx, y, lz, Blocks.DIRT)
                }
                when (col.kind) {
                    BeijingTemplate.BUILDING -> {
                        val hFull = (col.heightM * 2 *
                            earthScale).toInt()
                            .coerceIn(4, HEIGHT - ground - 8)
                        // Handmade landmark recipe
                        // (v6.18.0): bowl / cantilever /
                        // eaved tiers reshape the column.
                        val recipe =
                            BeijingTemplate.landmarkRecipe(
                                col.landmark, col.u, col.v
                            )
                        val hBlocks = if (recipe == null) {
                            hFull
                        } else {
                            (hFull * recipe.heightFrac)
                                .toInt().coerceAtLeast(3)
                        }
                        val baseRel = if (recipe == null) {
                            0
                        } else {
                            (hFull * recipe.baseFrac).toInt()
                        }
                        val facade = when (col.style) {
                            1 -> Blocks.HOME_FACADE
                            2 -> Blocks.SHOP_FACADE
                            3 -> Blocks.SCHOOL_FACADE
                            4 -> Blocks.HOSPITAL_FACADE
                            5 -> Blocks.GOV_FACADE
                            6 -> Blocks.GLASS_WALL
                            7 -> Blocks.GOV_FACADE
                            8 -> Blocks.HOME_FACADE
                            else -> Blocks.HOME_FACADE
                        }
                        data.setLocal(
                            lx, ground, lz, Blocks.PLAZA_TILE
                        )
                        // Outline-aware detail (v6.13.0):
                        // parapet on the footprint edge,
                        // shopfront where the building
                        // meets a road, window bands,
                        // slope roof on low-rise homes.
                        val nbrs = BeijingTemplate
                            .neighborKinds(x, z, earthScale)
                        val edge = BeijingTemplate.edgeOf(
                            nbrs, BeijingTemplate.BUILDING
                        )
                        val shopfront = edge &&
                            BeijingTemplate
                                .touchesRoadOf(nbrs)
                        val lowRise = col.heightM <= 7 &&
                            (col.style == 0 || col.style == 1)
                        if (!edge && hBlocks > 2 &&
                            recipe == null
                        ) {
                            // Interior column fast path
                            // (v6.15.0): one fill + roof.
                            data.fillColumn(
                                lx, lz, ground + 1,
                                ground + hBlocks - 1, facade
                            )
                            data.setLocal(
                                lx, ground + hBlocks, lz,
                                if (col.style == 7) {
                                    Blocks.EAVE
                                } else if (lowRise) {
                                    Blocks.ROOF_SLOPE
                                } else {
                                    Blocks.ROOF_FLAT
                                }
                            )
                        }
                        for (y in ground + 1 + baseRel..
                            ground + hBlocks) {
                            if (!edge && hBlocks > 2 &&
                                recipe == null
                            ) {
                                break
                            }
                            val rel = y - ground
                            // Air slot inside the column
                            // (v6.23.0): SWFC trapezoid
                            // hole, Pearl sphere gap.
                            if (recipe != null &&
                                recipe.gapBaseFrac >= 0f &&
                                rel >= (hFull *
                                    recipe.gapBaseFrac)
                                    .toInt() &&
                                rel <= (hFull *
                                    recipe.gapTopFrac)
                                    .toInt()
                            ) {
                                continue
                            }
                            val relFrac =
                                rel.toFloat() / hFull
                            val b = when {
                                // Landmark shells first.
                                recipe != null &&
                                    col.landmark ==
                                    BeijingTemplate.LM_QINIAN &&
                                    rel >= hBlocks - 1 ->
                                    Blocks.GLASS_WALL
                                recipe != null &&
                                    col.landmark ==
                                    BeijingTemplate.LM_QINIAN &&
                                    rel == hBlocks - 2 ->
                                    Blocks.EAVE
                                recipe != null &&
                                    col.landmark ==
                                    BeijingTemplate.LM_BIRDNEST &&
                                    rel == hBlocks &&
                                    BeijingTemplate.radial(
                                        col.u, col.v
                                    ) < 0.45f -> Blocks.GRASS
                                recipe != null &&
                                    recipe.shell == 1 ->
                                    if ((x + z + rel) % 6 < 2) {
                                        Blocks.PARAPET
                                    } else {
                                        Blocks.GLASS_WALL
                                    }
                                recipe != null &&
                                    recipe.shell == 2 ->
                                    if ((x + rel) % 8 == 0) {
                                        Blocks.PARAPET
                                    } else {
                                        Blocks.GLASS_WALL
                                    }
                                // Shanghai four (v6.23.0).
                                recipe != null &&
                                    recipe.shell == 4 ->
                                    when {
                                        // Night equator
                                        // lights (v6.26.0).
                                        edge &&
                                            (relFrac in
                                                0.22f..0.25f ||
                                                relFrac in
                                                0.51f..0.54f) &&
                                            (x + z) % 6 == 0 ->
                                            Blocks.SIGN_BLOCK
                                        // Sphere bands: pink
                                        // brick, glass equator.
                                        relFrac in
                                            0.14f..0.33f ||
                                            relFrac in
                                            0.43f..0.62f ->
                                            if (rel % 24 < 3) {
                                                Blocks.GLASS_WALL
                                            } else {
                                                Blocks.BRICK
                                            }
                                        rel <= 3 &&
                                                hBlocks <= 24 ->
                                                facade
                                        else -> Blocks.PARAPET
                                    }
                                recipe != null &&
                                    recipe.shell == 5 ->
                                    when {
                                        // Lit partition
                                        // rings (v6.26.0).
                                        edge &&
                                            rel % 72 < 2 &&
                                            (x + z) % 4 == 0 ->
                                            Blocks.SIGN_BLOCK
                                        rel % 72 < 3 ||
                                            Math.floorMod(
                                                x + z +
                                                    rel / 4, 24
                                            ) < 3 ->
                                            Blocks.PARAPET
                                        else ->
                                            Blocks.GLASS_WALL
                                    }
                                recipe != null &&
                                    recipe.shell == 6 ->
                                    when {
                                        edge &&
                                            rel == hBlocks &&
                                            (x + z) % 4 == 0 ->
                                            Blocks.SIGN_BLOCK
                                        x % 10 == 0 ||
                                            rel == hBlocks ->
                                            Blocks.PARAPET
                                        else ->
                                            Blocks.GLASS_WALL
                                    }
                                recipe != null &&
                                    recipe.shell == 7 ->
                                    when {
                                        edge &&
                                            rel == hBlocks &&
                                            (x + z) % 4 == 0 ->
                                            Blocks.SIGN_BLOCK
                                        rel == hBlocks ->
                                            Blocks.EAVE
                                        (x + z) % 8 == 0 ->
                                            Blocks.PARAPET
                                        else ->
                                            Blocks.GLASS_WALL
                                    }
                                // Bund row (v6.24.0):
                                // stone classical facade
                                // with cornice, string
                                // courses, column stripes
                                // and a ground arcade; the
                                // Customs clock face is a
                                // glass band near the top.
                                recipe != null &&
                                    recipe.shell == 8 ->
                                    when {
                                        // Floodlit cornice
                                        // (v6.26.0).
                                        edge &&
                                            rel == hBlocks - 1 &&
                                            (x + z) % 4 == 0 ->
                                            Blocks.SIGN_BLOCK
                                        col.landmark ==
                                            BeijingTemplate
                                                .LM_BUND_CLOCK &&
                                            edge &&
                                            relFrac in
                                            0.78f..0.92f ->
                                            Blocks.GLASS_WALL
                                        rel >= hBlocks - 1 ->
                                            Blocks.PARAPET
                                        rel <= 3 && edge ->
                                            Blocks.SHOP_FACADE
                                        rel % 12 < 2 ->
                                            Blocks.PARAPET
                                        (x + z) % 8 == 0 ->
                                            Blocks.GOV_FACADE
                                        else ->
                                            Blocks.HOME_FACADE
                                    }
                                // Peace Hotel (v6.24.0):
                                // green pyramid roof over
                                // banded brick walls.
                                recipe != null &&
                                    recipe.shell == 9 ->
                                    when {
                                        relFrac > 0.80f ->
                                            Blocks.GLASS_WALL
                                        rel % 14 < 2 ->
                                            Blocks.PARAPET
                                        rel <= 3 && edge ->
                                            Blocks.SHOP_FACADE
                                        else -> Blocks.BRICK
                                    }
                                // Yuyuan flying eaves
                                // (v6.25.0): dark tile
                                // roof over red walls,
                                // eave lip at the top.
                                // Qinian (shell 3 too)
                                // is matched above by
                                // landmark first.
                                // Old Shanghai / Expo
                                // shells (v6.28.0).
                                recipe != null &&
                                    recipe.shell == 10 ->
                                    when {
                                        rel == hBlocks ->
                                            Blocks.PARAPET
                                        (x + z) % 6 == 0 ->
                                            Blocks.GOV_FACADE
                                        rel % 16 < 2 ->
                                            Blocks.PARAPET
                                        else -> Blocks.BRICK
                                    }
                                recipe != null &&
                                    recipe.shell == 11 ->
                                    when {
                                        relFrac > 0.80f ->
                                            Blocks.GLASS_WALL
                                        rel == hBlocks ->
                                            Blocks.EAVE
                                        rel <= 3 && edge ->
                                            Blocks.SHOP_FACADE
                                        else ->
                                            Blocks.HOME_FACADE
                                    }
                                recipe != null &&
                                    recipe.shell == 12 ->
                                    when {
                                        rel == hBlocks ->
                                            Blocks.PARAPET
                                        rel % 10 < 2 ->
                                            Blocks.PARAPET
                                        else -> Blocks.BRICK
                                    }
                                recipe != null &&
                                    recipe.shell == 13 ->
                                    when {
                                        relFrac > 0.72f ->
                                            Blocks.GLASS_WALL
                                        rel % 12 < 2 ->
                                            Blocks.PARAPET
                                        else ->
                                            Blocks.GOV_FACADE
                                    }
                                recipe != null &&
                                    recipe.shell == 14 ->
                                    when {
                                        rel >= hBlocks - 2 ->
                                            Blocks.GLASS_WALL
                                        rel <= 3 && edge ->
                                            Blocks.SHOP_FACADE
                                        else ->
                                            Blocks.GOV_FACADE
                                    }
                                // Beijing landmarks II
                                // shells (v6.30.0).
                                recipe != null &&
                                    recipe.shell == 15 ->
                                    when {
                                        edge &&
                                            rel == hBlocks &&
                                            (x + z) % 4 == 0 ->
                                            Blocks.SIGN_BLOCK
                                        (x + z) % 8 == 0 ->
                                            Blocks.PARAPET
                                        else ->
                                            Blocks.GLASS_WALL
                                    }
                                recipe != null &&
                                    recipe.shell == 16 ->
                                    // Bubble facade:
                                    // blue-white checker.
                                    if ((x / 4 + z / 4 +
                                            rel / 4) % 2 == 0
                                    ) {
                                        Blocks.GLASS_WALL
                                    } else {
                                        Blocks.PARAPET
                                    }
                                recipe != null &&
                                    recipe.shell == 17 ->
                                    when {
                                        rel % 14 < 3 ->
                                            Blocks.GLASS_WALL
                                        else ->
                                            Blocks.PARAPET
                                    }
                                recipe != null &&
                                    recipe.shell == 18 ->
                                    when {
                                        rel == hBlocks ->
                                            Blocks.EAVE
                                        rel % 18 < 2 ->
                                            Blocks.GOV_FACADE
                                        else ->
                                            Blocks.PARAPET
                                    }
                                // Shikumen roofs
                                // (v6.35.0): grey brick
                                // walls, dark tile slope.
                                recipe != null &&
                                    recipe.shell == 19 ->
                                    when {
                                        rel == hBlocks ->
                                            Blocks.EAVE
                                        rel >= hBlocks - 2 ->
                                            Blocks.ROOF_SLOPE
                                        rel <= 2 && edge ->
                                            Blocks.SHOP_FACADE
                                        else ->
                                            Blocks.STONE_BRICK
                                    }
                                // Hutong grey tile
                                // (v6.37.0).
                                recipe != null &&
                                    recipe.shell == 20 ->
                                    when {
                                        rel == hBlocks ->
                                            Blocks.EAVE
                                        rel >= hBlocks - 2 ->
                                            Blocks.ROOF_SLOPE
                                        else ->
                                            Blocks.STONE_BRICK
                                    }
                                // Station vault
                                // (v6.38.0).
                                recipe != null &&
                                    recipe.shell == 21 ->
                                    when {
                                        rel >= hBlocks - 2 ->
                                            if (rel % 12 < 3) {
                                                Blocks.PARAPET
                                            } else {
                                                Blocks.GLASS_WALL
                                            }
                                        rel <= 3 && edge ->
                                            Blocks.SHOP_FACADE
                                        else ->
                                            Blocks.GOV_FACADE
                                    }
                                // Arena dome (v6.40.0).
                                recipe != null &&
                                    recipe.shell == 22 ->
                                    when {
                                        rel >= hBlocks - 2 ->
                                            if (rel % 10 < 3) {
                                                Blocks.PARAPET
                                            } else {
                                                Blocks.GLASS_WALL
                                            }
                                        rel <= 3 && edge ->
                                            Blocks.SHOP_FACADE
                                        else ->
                                            Blocks.HOME_FACADE
                                    }
                                // Old theatres
                                // (v6.41.0): lit marquee
                                // band on street edge.
                                recipe != null &&
                                    recipe.shell == 23 ->
                                    when {
                                        rel == hBlocks ->
                                            Blocks.ROOF_SLOPE
                                        edge &&
                                            relFrac in
                                            0.45f..0.70f ->
                                            Blocks.SIGN_BLOCK
                                        rel <= 3 && edge ->
                                            Blocks.SHOP_FACADE
                                        else -> Blocks.BRICK
                                    }
                                // Wukang ship prow
                                // (v6.42.0).
                                recipe != null &&
                                    recipe.shell == 24 ->
                                    when {
                                        rel == hBlocks ->
                                            Blocks.PARAPET
                                        rel % 12 < 2 ->
                                            Blocks.PARAPET
                                        rel <= 3 && edge ->
                                            Blocks.SHOP_FACADE
                                        else -> Blocks.BRICK
                                    }
                                // Pagoda eave bands
                                // (v6.52.0).
                                recipe != null &&
                                    recipe.shell == 25 ->
                                    when {
                                        rel == hBlocks ->
                                            Blocks.EAVE
                                        rel % 16 < 3 ->
                                            Blocks.EAVE
                                        else ->
                                            Blocks.PARAPET
                                    }
                                // Church spire
                                // (v6.53.0).
                                recipe != null &&
                                    recipe.shell == 26 ->
                                    when {
                                        relFrac > 0.78f ->
                                            Blocks.GLASS_WALL
                                        rel == hBlocks ->
                                            Blocks.ROOF_SLOPE
                                        else -> Blocks.BRICK
                                    }
                                recipe != null &&
                                    recipe.shell == 3 ->
                                    when {
                                        rel == hBlocks ->
                                            Blocks.EAVE
                                        rel >= hBlocks - 2 ->
                                            Blocks.ROOF_SLOPE
                                        rel <= 2 && edge &&
                                            col.landmark ==
                                            BeijingTemplate
                                                .LM_EAVES ->
                                            Blocks.SHOP_FACADE
                                        else -> Blocks.BRICK
                                    }
                                rel == hBlocks && edge &&
                                    col.style != 7 &&
                                    !lowRise ->
                                    Blocks.PARAPET
                                rel == hBlocks ->
                                    if (col.style == 7) {
                                        Blocks.EAVE
                                    } else if (lowRise) {
                                        Blocks.ROOF_SLOPE
                                    } else {
                                        Blocks.ROOF_FLAT
                                    }
                                rel == hBlocks - 1 &&
                                    (col.style == 7 ||
                                        lowRise) ->
                                    Blocks.ROOF_SLOPE
                                rel <= 2 &&
                                    (col.style == 2 ||
                                        col.style == 6 ||
                                        shopfront) ->
                                    if (rel == 1 && shopfront &&
                                        col.style != 6) {
                                        Blocks.ROLLER_DOOR
                                    } else {
                                        Blocks.SHOP_FACADE
                                    }
                                edge && rel % 6 == 0 &&
                                    col.style == 6 &&
                                    // Lit windows
                                    // (v6.26.0): about one
                                    // in seven, hashed.
                                    Math.floorMod(
                                        x * 31 + z * 17 +
                                            rel * 13, 7
                                    ) == 0 ->
                                    Blocks.SIGN_BLOCK
                                edge && rel % 6 == 0 &&
                                    col.style == 1 &&
                                    // Residential lit
                                    // windows (v6.47.0):
                                    // about one in nine.
                                    Math.floorMod(
                                        x * 17 + z * 29 +
                                            rel * 11, 9
                                    ) == 0 ->
                                    Blocks.SIGN_BLOCK
                                edge && rel % 6 == 0 &&
                                    (col.style == 1 ||
                                        col.style == 6 ||
                                        col.style == 0) ->
                                    Blocks.GLASS_WALL
                                edge && rel % 6 == 3 &&
                                    col.style == 1 ->
                                    Blocks.BALCONY
                                edge && rel == 4 &&
                                    shopfront &&
                                    (col.style == 2 ||
                                        col.style == 0) &&
                                    (x + z) % 4 == 0 ->
                                    Blocks.SIGN_BLOCK
                                edge && rel % 6 == 2 &&
                                    col.style == 1 &&
                                    ((x * 31 + z * 17) and 7) == 0 ->
                                    Blocks.AC_UNIT
                                else -> facade
                            }
                            data.setLocal(lx, y, lz, b)
                        }
                        // Rooftop clutter (v6.34.0) on
                        // ordinary flat roofs only.
                        if (recipe == null && !edge &&
                            !lowRise && col.style != 7 &&
                            hBlocks >= 12
                        ) {
                            when (BeijingTemplate
                                .rooftopAt(x, z)) {
                                1 -> data.setLocal(
                                    lx, ground + hBlocks + 1,
                                    lz, Blocks.AC_UNIT
                                )
                                2 -> {
                                    data.setLocal(
                                        lx,
                                        ground + hBlocks + 1,
                                        lz, Blocks.PARAPET
                                    )
                                    data.setLocal(
                                        lx,
                                        ground + hBlocks + 2,
                                        lz, Blocks.PARAPET
                                    )
                                }
                            }
                        }
                    }
                    BeijingTemplate.ROAD -> {
                        val edge = col.roadHalfU -
                            col.roadDistU
                        val b = when {
                            BeijingTemplate.zebraAt(
                                x, z, col.roadClass,
                                col.roadDistU, col.roadHalfU
                            ) -> Blocks.ZEBRA
                            // Widest majors get a
                            // median strip (v6.33.0).
                            col.roadDistU < 1.6f &&
                                col.roadClass < 3 &&
                                col.roadHalfU >= 14f ->
                                Blocks.MEDIAN
                            col.roadDistU < 1f &&
                                col.roadClass < 5 ->
                                Blocks.CENTER_YELLOW
                            BeijingTemplate.laneDashAt(
                                x, z, col.roadClass,
                                col.roadDistU, col.roadHalfU
                            ) -> Blocks.LANE_WHITE
                            edge < 3f &&
                                col.roadClass < 8 ->
                                Blocks.SIDEWALK
                            else -> Blocks.ASPHALT
                        }
                        data.setLocal(lx, ground, lz, b)
                        // Yuyuan zigzag bridge lamps
                        // (v6.49.0).
                        if (col.name == "九曲桥" &&
                            edge < 3f &&
                            Math.floorMod(
                                x * 31 + z * 17, 13
                            ) == 0
                        ) {
                            for (y in ground + 1..
                                ground + 4) {
                                data.setLocal(
                                    lx, y, lz,
                                    Blocks.LAMP_POST
                                )
                            }
                        }
                        // Street lamps on major-road
                        // sidewalks (v6.13.0).
                        if (b == Blocks.SIDEWALK &&
                            BeijingTemplate.lampAt(
                                x, z, col.roadClass
                            )
                        ) {
                            for (y in ground + 1..
                                ground + 6) {
                                data.setLocal(
                                    lx, y, lz,
                                    Blocks.LAMP_POST
                                )
                            }
                        }
                    }
                    BeijingTemplate.BRIDGE -> {
                        // Ground under the deck follows
                        // the area layer (v6.32.0):
                        // water under river bridges,
                        // not a grass strip.
                        when (BeijingTemplate.areaKindAt(
                            x, z, earthScale
                        )) {
                            BeijingTemplate.WATER -> {
                                data.setLocal(
                                    lx, ground - 1, lz,
                                    Blocks.GRAVEL
                                )
                                data.setLocal(
                                    lx, ground, lz,
                                    Blocks.WATER
                                )
                            }
                            BeijingTemplate.PLAZA ->
                                data.setLocal(
                                    lx, ground, lz,
                                    Blocks.PLAZA_TILE
                                )
                            BeijingTemplate.FIELD ->
                                data.setLocal(
                                    lx, ground, lz,
                                    Blocks.FIELD_CROP
                                )
                            else -> data.setLocal(
                                lx, ground, lz,
                                Blocks.GRASS
                            )
                        }
                        val deck = ground +
                            (12 * earthScale).toInt()
                                .coerceAtLeast(6)
                        val nanpu =
                            col.name == "南浦大桥"
                        data.setLocal(
                            lx, deck, lz,
                            when {
                                col.roadDistU < 1f ->
                                    Blocks.CENTER_YELLOW
                                // Nanpu deck edge
                                // lights (v6.29.0).
                                nanpu &&
                                    col.roadHalfU -
                                    col.roadDistU < 3f &&
                                    (x + z) % 16 == 0 ->
                                    Blocks.SIGN_BLOCK
                                else -> Blocks.BRIDGE_DECK
                            }
                        )
                        if (BeijingTemplate.pierAt(x, z)) {
                            for (y in ground + 1 until deck) {
                                data.setLocal(
                                    lx, y, lz, Blocks.CURB
                                )
                            }
                        }
                        // Deck guardrail (v6.33.0) on
                        // the carriageway edge columns,
                        // sparse lamp posts (v6.45.0)
                        // rising from the rail line.
                        if (col.roadHalfU -
                            col.roadDistU < 2f
                        ) {
                            if (BeijingTemplate
                                    .deckLampAt(x, z)
                            ) {
                                for (y in deck + 1..
                                    deck + 5) {
                                    data.setLocal(
                                        lx, y, lz,
                                        Blocks.LAMP_POST
                                    )
                                }
                            } else {
                                data.setLocal(
                                    lx, deck + 1, lz,
                                    Blocks.GUARDRAIL
                                )
                            }
                        }
                        // Nanpu twin pylons (v6.29.0):
                        // tower columns through the
                        // deck, lit cap on top.
                        if (nanpu &&
                            BeijingTemplate.nanpuPylonAt(
                                x, z, earthScale
                            )
                        ) {
                            val top = deck + 120
                            for (y in ground + 1..top) {
                                data.setLocal(
                                    lx, y, lz,
                                    if (y == top) {
                                        Blocks.SIGN_BLOCK
                                    } else {
                                        Blocks.PARAPET
                                    }
                                )
                            }
                        }
                    }
                    BeijingTemplate.WATER -> {
                        data.setLocal(
                            lx, ground - 1, lz, Blocks.GRAVEL
                        )
                        // Stone embankment at the
                        // shoreline (v6.13.0).
                        val embank = BeijingTemplate
                            .edgeOf(
                                BeijingTemplate
                                    .neighborKinds(
                                        x, z, earthScale
                                    ),
                                BeijingTemplate.WATER
                            )
                        data.setLocal(
                            lx, ground, lz,
                            if (embank) {
                                Blocks.EMBANKMENT
                            } else {
                                Blocks.WATER
                            }
                        )
                        // Riverfront lamps (v6.39.0).
                        if (embank &&
                            BeijingTemplate
                                .embankLampAt(x, z)
                        ) {
                            for (y in ground + 1..
                                ground + 5) {
                                data.setLocal(
                                    lx, y, lz,
                                    Blocks.LAMP_POST
                                )
                            }
                        }
                    }
                    BeijingTemplate.PLAZA -> {
                        data.setLocal(
                            lx, ground, lz, Blocks.PLAZA_TILE
                        )
                        // Plaza fountain (v6.55.0),
                        // very sparse.
                        if (Math.floorMod(
                                x * 31 + z * 17, 401
                            ) == 0
                        ) {
                            for (y in ground + 1..
                                ground + 3) {
                                data.setLocal(
                                    lx, y, lz,
                                    Blocks.WATER
                                )
                            }
                            data.setLocal(
                                lx, ground + 4, lz,
                                Blocks.SIGN_BLOCK
                            )
                        }
                        cantilever(lx, lz, x, z)
                    }
                    BeijingTemplate.FIELD -> data.setLocal(
                        lx, ground, lz, Blocks.FIELD_CROP
                    )
                    else -> {
                        // Park paths (v6.39.0) on
                        // green areas; plain grass
                        // elsewhere. No trees: the
                        // superflat spec stands.
                        data.setLocal(
                            lx, ground, lz,
                            if (col.kind ==
                                BeijingTemplate.GREEN &&
                                BeijingTemplate
                                    .parkPathAt(x, z)
                            ) {
                                Blocks.PLAZA_TILE
                            } else {
                                Blocks.GRASS
                            }
                        )
                        cantilever(lx, lz, x, z)
                    }
                }
            }
        }
        return data
    }

    /**
     * Template chunk (v6.11.0 isolation): ONLY the
     * baked template data -- real height + surface
     * mapping + water. No trees, vegetation, scatter,
     * ores, caves, decorations, structures or pattern
     * from the main world, ever.
     */
    private fun generateTemplateChunk(
        cx: Int, cz: Int
    ): ChunkColumn {
        if (isBeijing) return generateBeijingChunk(cx, cz)
        val data = ChunkColumn()
        val baseX = cx * CHUNK
        val baseZ = cz * CHUNK
        for (lz in 0 until CHUNK) {
            for (lx in 0 until CHUNK) {
                val x = baseX + lx
                val z = baseZ + lz
                val code = EarthTemplate.codeAt(x, z, earthScale)
                val hi = (EarthTemplate.heightAtCode(
                    x, z, earthScale, code
                ) + yOffset).coerceIn(2, HEIGHT - 8)
                // Slope only where it changes the
                // surface (grass codes, v6.31.0).
                val slope = if (code == 2 || code == 3 ||
                    code == 11
                ) {
                    maxOf(
                        abs(
                            EarthTemplate.heightAt(
                                x + 1, z, earthScale
                            ) + yOffset - hi
                        ),
                        abs(
                            EarthTemplate.heightAt(
                                x - 1, z, earthScale
                            ) + yOffset - hi
                        ),
                        abs(
                            EarthTemplate.heightAt(
                                x, z + 1, earthScale
                            ) + yOffset - hi
                        ),
                        abs(
                            EarthTemplate.heightAt(
                                x, z - 1, earthScale
                            ) + yOffset - hi
                        )
                    )
                } else {
                    0
                }
                val surface = EarthTemplate.surfaceFor(
                    code, slope, x, z
                )
                val sub = when (code) {
                    1, 7, 8 -> Blocks.BASALT
                    4, 5, 6 -> Blocks.STONE
                    0, 9, 10 -> Blocks.SAND
                    else -> Blocks.DIRT
                }
                data.setLocal(lx, 0, lz, Blocks.BEDROCK)
                if (hi > 4) {
                    data.fillColumn(lx, lz, 1, hi - 4, Blocks.STONE)
                }
                for (y in maxOf(1, hi - 3) until hi) {
                    data.setLocal(lx, y, lz, sub)
                }
                data.setLocal(lx, hi, lz, surface)
                if (hi < seaLevel) {
                    for (y in hi + 1..seaLevel) {
                        data.setLocal(lx, y, lz, Blocks.WATER)
                    }
                }
                // Coastal sea stacks (v6.48.0) in
                // shallow ocean only.
                if (code == 0 &&
                    (hi >= seaLevel - 6 && hi <= seaLevel - 2)
                ) {
                    val stack =
                        EarthTemplate.seaStackAt(x, z)
                    for (y in hi + 1..
                        seaLevel + stack) {
                        if (stack > 0) {
                            data.setLocal(
                                lx, y, lz, Blocks.BASALT
                            )
                        }
                    }
                }
                // Highland rivers/lakes carry their own
                // water surface (v6.19.0), and a steep
                // upstream drop sheets a waterfall
                // curtain down the cliff.
                if ((code == 9 || code == 10) &&
                    hi >= seaLevel
                ) {
                    data.setLocal(
                        lx, hi + 1, lz, Blocks.WATER
                    )
                    if (code == 10) {
                        val beds = IntArray(4)
                        val dxs = intArrayOf(1, -1, 0, 0)
                        val dzs = intArrayOf(0, 0, 1, -1)
                        for (i in 0 until 4) {
                            val nx = x + dxs[i]
                            val nz = z + dzs[i]
                            beds[i] = if (
                                EarthTemplate.codeAt(
                                    nx, nz, earthScale
                                ) == 10
                            ) {
                                EarthTemplate.heightAt(
                                    nx, nz, earthScale
                                ) + yOffset
                            } else {
                                hi
                            }
                        }
                        val top = EarthTemplate
                            .waterfallTop(hi, beds)
                        for (y in hi + 2..top) {
                            data.setLocal(
                                lx, y, lz, Blocks.WATER
                            )
                        }
                    }
                }
            }
        }
        return data
    }


    /** Coarse whole-earth chunk (v6.504.0): real L0
     * elevation + climate surface, sea fills below sea
     * level, conservative sparse trees. No main-world
     * structures/villages (isolation A).
     *
     * City overlay (v6.506.0): when the Meizhou
     * roads+buildings pack is downloaded, real OSM
     * roads (pure black, width by class) and buildings
     * (whole-building single-colour blocks on the real
     * footprint) stamp over the terrain; trees avoid
     * road/building columns. No pack = coarse Earth
     * unchanged. Candidates come from the pack spatial
     * index, clipped to this chunk. */
    /**
     * True-1:1 band column for this Earth chunk
     * (v6.507.0 vertical phase 1): sparse band
     * storage at real metre heights (Everest 8849 /
     * trench -10935 reachable), generated section
     * by section with uniform stone/water. Not yet
     * the playable terrain -- snapshot/mesh/streaming
     * switch over next phase; until then the sqrt
     * coarse chunk below remains what players walk
     * on and old Earth saves are untouched.
     */
    fun earthBandColumn(cx: Int, cz: Int): BandedChunkColumn {
        val baseX = cx * CHUNK
        val baseZ = cz * CHUNK
        return generateEarthBandColumn(
            heightAt = { lx, lz ->
                Earth1to1.trueHeightAt(
                    baseX + lx, baseZ + lz
                )
            },
            surfaceAt = { lx, lz, hi ->
                val x = baseX + lx
                val z = baseZ + lz
                when (
                    Earth1to1.surfaceKind(
                        Earth1to1.lonAtLocal(x),
                        Earth1to1.latAtLocal(z),
                        Earth1to1.elevAtLocal(x, z)
                    )
                ) {
                    Earth1to1.SURF_SNOW -> Blocks.SNOW
                    Earth1to1.SURF_STONE -> Blocks.STONE
                    Earth1to1.SURF_DESERT,
                    Earth1to1.SURF_SAND,
                    Earth1to1.SURF_SEA -> Blocks.SAND
                    else -> Blocks.GRASS
                }
            }
        )
    }

    private fun generateEarth1to1Chunk(
        cx: Int, cz: Int
    ): ChunkColumn {
        val data = ChunkColumn()
        val baseX = cx * CHUNK
        val baseZ = cz * CHUNK
        // City overlay stamps, per local column.
        // All registered real packs (v6.513.0).
        val cityPacks = EarthCity.packsNear(
            baseX, baseZ, baseX + CHUNK - 1,
            baseZ + CHUNK - 1
        )
        val roadDeck = IntArray(CHUNK * CHUNK) { Int.MIN_VALUE }
        val bridgeDeck = BooleanArray(CHUNK * CHUNK)
        val buildTop = IntArray(CHUNK * CHUNK) { Int.MIN_VALUE }
        val buildBlock = IntArray(CHUNK * CHUNK)
        for (city in cityPacks) {
            for (b in city.buildingsNear(
                baseX, baseZ, baseX + CHUNK - 1,
                baseZ + CHUNK - 1
            )) {
                if (b.baseY < 0) {
                    b.baseY = (Earth1to1.baseHeightAt(
                        b.centreX, b.centreZ, SEA
                    ) + yOffset).coerceIn(2, HEIGHT - 8)
                }
                val top = (b.baseY + b.heightM)
                    .coerceAtMost(HEIGHT - 2)
                val block = EarthCity.buildingBlock(b.osmId)
                val x0 = maxOf(baseX, b.minX)
                val x1 = minOf(baseX + CHUNK - 1, b.maxX)
                val z0 = maxOf(baseZ, b.minZ)
                val z1 = minOf(baseZ + CHUNK - 1, b.maxZ)
                for (z in z0..z1) {
                    for (x in x0..x1) {
                        if (EarthCity.insideBuilding(b, x, z)) {
                            val i = (z - baseZ) * CHUNK +
                                (x - baseX)
                            if (top > buildTop[i]) {
                                buildTop[i] = top
                                buildBlock[i] = block
                            }
                        }
                    }
                }
            }
            for (r in city.roadsNear(
                baseX, baseZ, baseX + CHUNK - 1,
                baseZ + CHUNK - 1
            )) {
                val half = r.widthM / 2f
                val m = r.widthM / 2 + 1
                val x0 = maxOf(baseX, r.minX - m)
                val x1 = minOf(baseX + CHUNK - 1, r.maxX + m)
                val z0 = maxOf(baseZ, r.minZ - m)
                val z1 = minOf(baseZ + CHUNK - 1, r.maxZ + m)
                for (z in z0..z1) {
                    for (x in x0..x1) {
                        if (EarthCity.roadDist(r, x, z) <= half) {
                            val i = (z - baseZ) * CHUNK +
                                (x - baseX)
                            // Deck sits on the smooth base
                            // height; a bridge over water
                            // lifts clear of the sea.
                            var deck = (Earth1to1.baseHeightAt(
                                x, z, SEA
                            ) + yOffset)
                                .coerceIn(2, HEIGHT - 8)
                            if (r.bridge &&
                                Earth1to1.elevAtLocal(x, z) <= 0f
                            ) {
                                deck = maxOf(
                                    deck, seaLevel + 7
                                )
                            }
                            if (deck >= roadDeck[i]) {
                                roadDeck[i] = deck
                                bridgeDeck[i] = r.bridge
                            }
                        }
                    }
                }
            }
        }
        // Generated pure-black city/road fabric
        // (v6.512.0) anchored on real named places.
        // Inside the Meizhou OSM pack bbox the real
        // data wins and the fabric is skipped there;
        // everywhere else Paris/London/every village
        // gets black buildings + black roads instead
        // of empty grassland. Earth mode only.
        val urbanKind = IntArray(CHUNK * CHUNK)
        val urbanHeight = IntArray(CHUNK * CHUNK)
        val inCityPack = cityPacks.isNotEmpty()
        if (!inCityPack) {
            EarthUrban.stampChunk(
                baseX, baseZ, CHUNK,
                { x, z -> Earth1to1.elevAtLocal(x, z) },
                urbanKind, urbanHeight
            )
        }
        // Global trunk/rail skeleton corridors
        // (v6.513.0, Natural Earth): pure-black deck
        // wherever a skeleton line passes and no
        // real pack building/road covers the column.
        val skeleton = IntArray(CHUNK * CHUNK)
        EarthRoads.stampChunk(
            baseX, baseZ, CHUNK, skeleton
        )
        for (lz in 0 until CHUNK) {
            for (lx in 0 until CHUNK) {
                val x = baseX + lx
                val z = baseZ + lz
                val elev = Earth1to1.elevAtLocal(x, z)
                val hi = (Earth1to1.coarseHeightAt(
                    x, z, SEA
                ) + yOffset).coerceIn(2, HEIGHT - 8)
                val surface = when (
                    Earth1to1.surfaceKind(
                        Earth1to1.lonAtLocal(x),
                        Earth1to1.latAtLocal(z), elev
                    )
                ) {
                    Earth1to1.SURF_SNOW -> Blocks.SNOW
                    Earth1to1.SURF_STONE -> Blocks.STONE
                    Earth1to1.SURF_DESERT,
                    Earth1to1.SURF_SAND,
                    Earth1to1.SURF_SEA -> Blocks.SAND
                    else -> Blocks.GRASS
                }
                data.setLocal(lx, 0, lz, Blocks.BEDROCK)
                if (hi > 4) {
                    data.fillColumn(
                        lx, lz, 1, hi - 4, Blocks.STONE
                    )
                }
                for (y in maxOf(1, hi - 3) until hi) {
                    data.setLocal(lx, y, lz, Blocks.DIRT)
                }
                data.setLocal(lx, hi, lz, surface)
                if (hi < seaLevel) {
                    for (y in hi + 1..seaLevel) {
                        data.setLocal(
                            lx, y, lz, Blocks.WATER
                        )
                    }
                }
                val ci = lz * CHUNK + lx
                val deck = roadDeck[ci]
                val bTop = buildTop[ci]
                if (bTop != Int.MIN_VALUE) {
                    // Whole-building single-colour block:
                    // real footprint, solid from the
                    // foundation to the roof.
                    val bBase = minOf(hi, bTop - 1)
                    for (y in bBase + 1..bTop) {
                        data.setLocal(
                            lx, y, lz, buildBlock[ci]
                        )
                    }
                } else if (deck != Int.MIN_VALUE) {
                    // Pure black road deck, level with
                    // the smooth base height; fill or
                    // cut the relief to meet it.
                    if (deck > hi) {
                        for (y in hi + 1 until deck) {
                            data.setLocal(
                                lx, y, lz,
                                if (bridgeDeck[ci] &&
                                    (x + z) % 28 in 0..2
                                ) {
                                    Blocks.STONE // pier
                                } else if (bridgeDeck[ci]) {
                                    Blocks.AIR
                                } else {
                                    Blocks.DIRT
                                }
                            )
                        }
                    }
                    data.setLocal(
                        lx, deck, lz, Blocks.ASPHALT
                    )
                    // Cut relief above the deck so the
                    // road is never buried.
                    for (y in deck + 1..
                        minOf(hi + 2, HEIGHT - 1)) {
                        data.setLocal(lx, y, lz, Blocks.AIR)
                    }
                }
                // Generated fabric stamp: black building
                // solid to its roof, black road deck on
                // the smooth base (bridge over water).
                val uKind = urbanKind[ci]
                if (bTop == Int.MIN_VALUE &&
                    deck == Int.MIN_VALUE &&
                    uKind == EarthUrban.BUILDING
                ) {
                    val top = (hi + urbanHeight[ci])
                        .coerceAtMost(HEIGHT - 2)
                    for (y in hi + 1..top) {
                        data.setLocal(
                            lx, y, lz, Blocks.ASPHALT
                        )
                    }
                } else if (bTop == Int.MIN_VALUE &&
                    deck == Int.MIN_VALUE &&
                    uKind == EarthUrban.ROAD
                ) {
                    var uDeck = (Earth1to1.baseHeightAt(
                        x, z, SEA
                    ) + yOffset).coerceIn(2, HEIGHT - 8)
                    val bridge = elev <= 0f
                    if (bridge) {
                        uDeck = maxOf(uDeck, seaLevel + 7)
                    }
                    if (uDeck > hi) {
                        for (y in hi + 1 until uDeck) {
                            data.setLocal(
                                lx, y, lz,
                                if (bridge &&
                                    (x + z) % 28 in 0..2
                                ) {
                                    Blocks.ASPHALT // pier
                                } else if (bridge) {
                                    Blocks.AIR
                                } else {
                                    Blocks.DIRT
                                }
                            )
                        }
                    }
                    data.setLocal(
                        lx, uDeck, lz, Blocks.ASPHALT
                    )
                    for (y in uDeck + 1..
                        minOf(hi + 2, HEIGHT - 1)) {
                        data.setLocal(lx, y, lz, Blocks.AIR)
                    }
                }
                if (bTop == Int.MIN_VALUE &&
                    deck == Int.MIN_VALUE &&
                    uKind == EarthUrban.NONE &&
                    skeleton[ci] != 0
                ) {
                    var sDeck = (Earth1to1.baseHeightAt(
                        x, z, SEA
                    ) + yOffset).coerceIn(2, HEIGHT - 8)
                    val bridge = elev <= 0f
                    if (bridge) {
                        sDeck = maxOf(sDeck, seaLevel + 7)
                    }
                    if (sDeck > hi) {
                        for (y in hi + 1 until sDeck) {
                            data.setLocal(
                                lx, y, lz,
                                if (bridge &&
                                    (x + z) % 28 in 0..2
                                ) {
                                    Blocks.ASPHALT
                                } else if (bridge) {
                                    Blocks.AIR
                                } else {
                                    Blocks.DIRT
                                }
                            )
                        }
                    }
                    data.setLocal(
                        lx, sDeck, lz, Blocks.ASPHALT
                    )
                    for (y in sDeck + 1..
                        minOf(hi + 2, HEIGHT - 1)) {
                        data.setLocal(lx, y, lz, Blocks.AIR)
                    }
                }
                // Conservative trees: hash-sparse, grass
                // only, never dense (user order), and
                // never on a road or building column.
                if (surface == Blocks.GRASS &&
                    hi >= seaLevel &&
                    deck == Int.MIN_VALUE &&
                    bTop == Int.MIN_VALUE &&
                    urbanKind[ci] == EarthUrban.NONE &&
                    skeleton[ci] == 0 &&
                    (strongMix(
                        x.toLong() * 7349L xor
                            z.toLong() * 911L
                    ) and 0x3FFL) < 6L
                ) {
                    for (y in hi + 1..hi + 4) {
                        data.setLocal(
                            lx, y, lz, Blocks.LOG
                        )
                    }
                    for (dy in 3..5) {
                        for (dx in -1..1) {
                            for (dz in -1..1) {
                                val px = lx + dx
                                val pz = lz + dz
                                if (px in 0 until CHUNK &&
                                    pz in 0 until CHUNK &&
                                    !(dx == 0 && dz == 0 &&
                                        dy < 5)
                                ) {
                                    data.setLocal(
                                        px, hi + dy, pz,
                                        Blocks.LEAVES
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return data
    }

    private fun generateChunkWith(
        cx: Int, cz: Int, scratch: GenScratch
    ): ChunkColumn {
        if (isEarth1to1) {
            return generateEarth1to1Chunk(cx, cz)
        }
        if (isEarth) {
            return generateTemplateChunk(cx, cz)
        }
        val data = ChunkColumn()
        fun idx(lx: Int, y: Int, lz: Int) = (y * CHUNK + lz) * CHUNK + lx
        val baseX = cx * CHUNK
        val baseZ = cz * CHUNK
        // Sampling cache (v1.9.0, widened v1.28.0): every noise
        // field for the chunk plus a 6-block margin is computed
        // once and shared by heights, columns, slopes, trees and
        // decorations. The height formula used to recompute
        // river/climate/mask fields the grid already held, the
        // biome decision recomputed the ecosystem noises twice
        // per column, and caveDistrict ran per voxel row. All
        // sampled values are the exact floats the formulas
        // return, so terrain is unchanged for every version.
        // Margin 4 (v1.33.0, was 6): decorations/ecology stamp
        // from origins 3 blocks out and read one neighbour
        // column; trees need 2. Only giant-tree candidates look
        // 6 out, and their hash rejects 99.7%+ before any field
        // is read, so survivors outside the grid compute height
        // and biome directly (exact same values). Sampling
        // 784 -> 576 cells per chunk (-26.5%).
        val margin = GEN_MARGIN
        val gridSize = CHUNK + margin * 2
        // Sampling grids from the per-thread scratch
        // (v1.43.0); ecosystem noises only feed generator v9+
        // decisions, masks only v3+, spawn distance only v10.
        // Older saves skip the sampling entirely and keep
        // their exact old code paths (boolean gates replace
        // the old empty-array checks).
        val heightGrid = scratch.heightGrid
        val tempGrid = scratch.tempGrid
        val humidityGrid = scratch.humidityGrid
        val riverGrid = scratch.riverGrid
        val ecoGrid = scratch.ecoGrid
        val eco2Grid = scratch.eco2Grid
        val ecoRareGrid = scratch.ecoRareGrid
        val plateauGrid = scratch.plateauGrid
        val valleyGrid = scratch.valleyGrid
        val mountainGrid = scratch.mountainGrid
        val spawnDistGrid = scratch.spawnDistGrid
        val hasEco = generatorVersion >= 9
        val hasMasks = generatorVersion >= 3
        val hasSpawnDist = generatorVersion >= 10
        // Ore cutoffs hoisted (v1.70.0): the underground
        // row loop indexed ORE_CUTOFFS (bounds check plus
        // load) up to four times per row. Same values.
        val oreCut0 = ORE_CUTOFFS[0]
        val oreCut1 = ORE_CUTOFFS[1]
        val oreCut2 = ORE_CUTOFFS[2]
        val oreCut3 = ORE_CUTOFFS[3]
        // Sampling cursors (v2.0.0): both 24x24
        // passes recomputed cell = gz * gridSize + gx
        // and the x/z coordinates for every cell, and
        // the fade read spawnDist back out of the
        // grid it had just been written to. Row base
        // plus walking cell/x cursors visit the exact
        // same slots at the exact same coordinates.
        for (gz in 0 until gridSize) {
            var cell = gz * gridSize
            var x = baseX - margin
            val z = baseZ - margin + gz
            for (gx in 0 until gridSize) {
                tempGrid[cell] = temperatureAt(x, z)
                humidityGrid[cell] = humidityAt(x, z)
                riverGrid[cell] = riverMask(x, z)
                if (hasEco) {
                    ecoGrid[cell] = ecoNoise(x, z)
                    eco2Grid[cell] = ecoNoise2(x, z)
                    ecoRareGrid[cell] = ecoRare(x, z)
                }
                var dist = 0f
                if (hasSpawnDist) {
                    dist = spawnDist(x, z)
                    spawnDistGrid[cell] = dist
                }
                if (hasMasks) {
                    // One spawn fade per cell for all three
                    // masks (v1.33.0): each mask used to run
                    // the same square root again. v10 fade is
                    // smoothstep over the sampled distance
                    // (v1.35.0), the exact spawnFade formula.
                    val fade = if (hasSpawnDist) {
                        smoothstep(60f, 280f, dist)
                    } else {
                        spawnFade(x, z)
                    }
                    plateauGrid[cell] = plateauMask(x, z, fade)
                    valleyGrid[cell] = valleyMask(x, z, fade)
                    mountainGrid[cell] = mountainMask(x, z, fade)
                }
                cell++
                x++
            }
        }
        // One reused sample holder (v1.33.0): was one
        // ColumnSample allocation per grid cell. The height
        // formula only reads it during the call.
        val sample = scratch.sample
        for (gz in 0 until gridSize) {
            var cell = gz * gridSize
            var x = baseX - margin
            val z = baseZ - margin + gz
            for (gx in 0 until gridSize) {
                heightGrid[cell] = if (generatorVersion >= 3) {
                    sample.temperature = tempGrid[cell]
                    sample.humidity = humidityGrid[cell]
                    sample.river = riverGrid[cell]
                    sample.eco2 = if (hasEco) {
                        eco2Grid[cell]
                    } else {
                        0f
                    }
                    sample.ecoRare = if (hasEco) {
                        ecoRareGrid[cell]
                    } else {
                        0f
                    }
                    sample.plateau = plateauGrid[cell]
                    sample.valley = valleyGrid[cell]
                    sample.mountain = mountainGrid[cell]
                    sample.spawnDist =
                        if (hasSpawnDist) {
                            spawnDistGrid[cell]
                        } else {
                            -1f
                        }
                    terrainHeightSampled(x, z, sample)
                } else {
                    terrainHeightRaw(x, z)
                }
                cell++
                x++
            }
        }
        // Cell origin folded once (v2.1.0, see
        // GridSampler): same integer, fewer adds.
        val cellOrigin =
            (margin - baseZ) * gridSize + (margin - baseX)
        fun cellOf(x: Int, z: Int): Int =
            z * gridSize + x + cellOrigin
        fun gridHeight(x: Int, z: Int): Int = heightGrid[cellOf(x, z)]
        fun gridTemp(x: Int, z: Int): Float = tempGrid[cellOf(x, z)]
        fun gridHumidity(x: Int, z: Int): Float =
            humidityGrid[cellOf(x, z)]
        fun gridBiome(x: Int, z: Int): Survival.Biome {
            val lx = x - baseX
            val lz = z - baseZ
            if ((lx >= 0 && lx < CHUNK) &&
                (lz >= 0 && lz < CHUNK)
            ) {
                val cached =
                    scratch.biomeGrid[lz * CHUNK + lx]
                if (cached >= 0) {
                    return Survival.Biome.entries[cached]
                }
            }
            return if (hasEco) {
                val cell = cellOf(x, z)
                biomeForGenSampled(
                    tempGrid[cell], humidityGrid[cell],
                    heightGrid[cell], ecoGrid[cell],
                    eco2Grid[cell], ecoRareGrid[cell], x, z
                )
            } else {
                biomeForGen(
                    x, z, gridTemp(x, z), gridHumidity(x, z),
                    gridHeight(x, z)
                )
            }
        }
        // Cave district per chunk column (v1.28.0): was
        // recomputed for every voxel row of the ore/cave loop.
        // Per-chunk constants (v1.41.0): snowLineLocal/exK() were
        // re-read several times per column below.
        val snowLineLocal = snowLine()
        // Snow-cover edges once per chunk (v2.0.0):
        // every column converted the same four
        // snow-line/sea offsets to float again.
        val snowCoverLo = (snowLineLocal - 9).toFloat()
        val snowCoverHi = (snowLineLocal + 3).toFloat()
        val snowCoverSea = (SEA + 4).toFloat()
        val snowCoverMid = (snowLineLocal - 4).toFloat()
        val plateauMinY = plateauMinHeight
        val spawn = spawnBlock()
        // Cave y terms once per chunk (v1.96.0): the
        // same four products the cave/cavern calls
        // computed per column per row, stored exact.
        val caveTerms = scratch.caveTerms
        var maxHi = 0
        for (lz in 0 until CHUNK) {
            var cell = (lz + margin) * gridSize + margin
            for (lx in 0 until CHUNK) {
                if (heightGrid[cell] > maxHi) {
                    maxHi = heightGrid[cell]
                }
                cell++
            }
        }
        for (y in 0..maxHi) {
            val at = y * 4
            caveTerms[at] = y * 0.37f
            caveTerms[at + 1] = y * 0.23f
            caveTerms[at + 2] = y * 0.16f
            caveTerms[at + 3] = y * 0.11f
        }
        val heights = scratch.heights
        scratch.biomeGrid.fill(-1)
        scratch.caveCellCount = 0
        for (lz in 0 until CHUNK) {
            // Direct sampling-grid index (v1.64.0):
            // columns walk the grid in row order, so the
            // cell just advances; height/river/slope used
            // to recompute cellOf's multiply five times
            // per column. Same cells, same sampled values.
            var cell = (lz + margin) * gridSize + margin
            for (lx in 0 until CHUNK) {
                val x = baseX + lx
                val z = baseZ + lz
                val hi = heightGrid[cell]
                heights[lz * CHUNK + lx] = hi
                // Column climate once (v1.41.0): gridTemp/
                // gridHumidity recomputed cellOf on every one
                // of their ~ten calls per column.
                val colTemp = tempGrid[cell]
                val colHumidity = humidityGrid[cell]
                val biomeRaw = if (hasEco) {
                    biomeForGenSampled(
                        colTemp, colHumidity, hi,
                        ecoGrid[cell], eco2Grid[cell],
                        ecoRareGrid[cell], x, z
                    )
                } else {
                    biomeForGen(
                        x, z, colTemp, colHumidity, hi
                    )
                }
                scratch.biomeGrid[lz * CHUNK + lx] =
                    biomeRaw.ordinal
                // Hard rule: desert columns never get grass, so the
                // border blend may not jitter a desert column away.
                // Exact short-circuits (v1.60.0): a raw-desert
                // column is desert whatever the jittered biome
                // says, and pre-v2 jitter is exactly zero so the
                // jittered decision repeats the raw one — both
                // used to pay the jitter hash plus a second
                // biome decision per column for nothing.
                val biome = if (
                    biomeRaw == Survival.Biome.DESERT ||
                    generatorVersion < 2 ||
                    generatorVersion >= 15
                ) {
                    biomeRaw
                } else {
                    // Biome borders blend via a small
                    // per-column jitter (v2); wider dither
                    // band in v4 so borders mix grass/sand/
                    // snow over several blocks, no hard cut.
                    val jitter = if (generatorVersion >= 4) {
                        (hash2(x * 31 + 7, z * 31 + 3) - 0.5f) *
                            0.16f
                    } else {
                        (hash2(x * 31 + 7, z * 31 + 3) - 0.5f) *
                            0.07f
                    }
                    val biomeJittered = if (hasEco) {
                        biomeForGenSampled(
                            colTemp + jitter,
                            colHumidity - jitter, hi,
                            ecoGrid[cell], eco2Grid[cell],
                            ecoRareGrid[cell], x, z
                        )
                    } else {
                        biomeForGen(
                            x, z,
                            colTemp + jitter,
                            colHumidity - jitter, hi
                        )
                    }
                    if (biomeJittered == Survival.Biome.DESERT) {
                        Survival.Biome.DESERT
                    } else {
                        biomeJittered
                    }
                }
                val plateau = (if (hasMasks) {
                    plateauGrid[cell]
                } else {
                    plateauMask(x, z)
                }) > 0.55f && hi >= plateauMinY
                val snowPlateau = generatorVersion >= 3 && plateau &&
                    if (generatorVersion >= 4) {
                        colTemp < 0.34f || hi >= snowLineLocal - 2
                    } else {
                        colTemp < 0.42f || hi >= snowLineLocal - 6
                    }
                // Snow cover fraction for the v4 transition band:
                // patchy snow near the snow line / cold edge instead
                // of a hard white boundary.
                // Snow-cover gate (v5.5.0 audit):
                // only the snow-plateau, snow-peak
                // and snow-biome branches read
                // snowHere, so other columns skip
                // the smoothsteps and hash entirely.
                // Values unchanged (all versions).
                val snowCover = if (generatorVersion >= 4 &&
                    (snowPlateau || hi >= snowLineLocal ||
                        biome == Survival.Biome.SNOW)
                ) {
                    val hiF = hi.toFloat()
                    val byHeight = smoothstep(
                        snowCoverLo, snowCoverHi, hiF
                    )
                    val byTemp = 1f - smoothstep(0.26f, 0.44f, colTemp)
                    max(byHeight, byTemp * smoothstep(
                        snowCoverSea, snowCoverMid, hiF
                    ))
                } else if (generatorVersion < 4) {
                    1f
                } else {
                    0f
                }
                // Zero cover can never pass hash < 0 (v1.60.0
                // exact short-circuit, warm columns skip it).
                val snowHere = snowCover >= 1f ||
                    (snowCover > 0f &&
                        hash2(x * 19 + 11, z * 19 + 5) < snowCover)
                val valley = generatorVersion >= 3 && !plateau &&
                    valleyGrid[cell] > 0.55f
                val snowPeak = hi >= snowLineLocal
                // Steep columns (cliff/canyon walls) expose rock.
                // Neighbour cells are cell+1 / cell+gridSize
                // in the sampling grid (v1.64.0).
                val slope = maxOf(
                    abs(heightGrid[cell + 1] - hi),
                    abs(heightGrid[cell + gridSize] - hi)
                )
                val steep = generatorVersion >= 2 &&
                    slope >= if (generatorVersion >= 3) 5 else 7
                val river = riverGrid[cell]
                val desertClimate = colTemp > 0.68f &&
                    colHumidity <= 0.56f
                val coldClimate = colTemp < 0.34f
                val riverBed = river > 0.55f && hi < SEA
                val riverBank = (river >= 0.18f && river <= 0.55f) &&
                    (hi >= SEA && hi <= SEA + 3) && !plateau
                // Natural deepening (v4.5.0, generator
                // v18): moisture and climate snow cover
                // once per column; older generators skip
                // both and keep their exact surface.
                // Aspect (v4.6.0, generator v19): east
                // and south neighbour drops from the
                // sampling grid; flat 0.5 before v19 so
                // every v18 value below is unchanged.
                val sunlit = if (generatorVersion >= 19) {
                    Nature19.sunlit(
                        hi - heightGrid[cell + 1],
                        hi - heightGrid[cell + gridSize]
                    )
                } else {
                    0.5f
                }
                val natureMoist = if (
                    generatorVersion >= 18
                ) {
                    Nature19.adjustedMoisture(
                        Nature18.moisture(
                            colHumidity, river, hi, SEA
                        ),
                        sunlit
                    )
                } else {
                    colHumidity
                }
                // Riparian belt value once per column
                // (v4.9.0 audit): belt test and silt
                // roll each recomputed it. Same value.
                // Height gate before the belt value
                // (v5.4.0 audit): outside SEA+2..SEA+5
                // riparian() is exactly 0.
                val riparianV = if (generatorVersion >= 18 &&
                    (hi >= SEA + 2 && hi <= SEA + 5)
                ) {
                    Nature18.riparian(river, hi, SEA)
                } else {
                    0f
                }
                // Snow-cover chain only where its branch
                // can read it (v4.7.0 audit): SEA+6 and
                // the nine grassy biomes; every other
                // column held a value no branch could
                // reach. Same values, exact 0 elsewhere.
                val natureSnow = if (
                    generatorVersion >= 18 &&
                    hi > SEA + 6 &&
                    (biome == Survival.Biome.PLAINS ||
                        biome == Survival.Biome.OAK_FOREST ||
                        biome == Survival.Biome.GRASSLAND ||
                        biome == Survival.Biome.CONIFER_FOREST ||
                        biome == Survival.Biome.MEADOW ||
                        biome == Survival.Biome.CHERRY ||
                        biome == Survival.Biome.MAPLE ||
                        biome == Survival.Biome.FLOWER_PLAINS ||
                        biome == Survival.Biome.TUNDRA)
                ) {
                    Nature18.snowCover(
                        colTemp, hi, SEA, snowLineLocal,
                        natureMoist
                    ) * Nature19.snowFactor(sunlit)
                } else {
                    0f
                }
                // Deep stone in one fill (v1.39.0): rows
                // 1..hi-4 are unconditionally stone; the loop
                // below only decides subsurface/surface.
                data.setLocal(lx, 0, lz, Blocks.BEDROCK)
                if (hi >= 5) {
                    data.fillColumn(lx, lz, 1, hi - 4, Blocks.STONE)
                }
                // Slope-gravel hash once per column (v1.58.0):
                // the two sequential surface conditions below
                // hashed the same (x, z) twice whenever the
                // first missed. Computed only where a branch
                // can read it; same value, same branches.
                val slopeHash = if (
                    biome != Survival.Biome.DESERT &&
                    ((generatorVersion >= 9 && slope >= 2) ||
                        (generatorVersion >= 4 && slope >= 3))
                ) {
                    hash2(x * 29 + 13, z * 29 + 7)
                } else {
                    0f
                }
                for (y in maxOf(1, hi - 3)..hi) {
                    val b: Int = when {
                        y == hi -> when {
                            // River bed and banks (v5): sand/gravel
                            // bed, dry sandstone bed in desert climate,
                            // gravel under snow-country ice; banks are
                            // the transition strip beside the channel.
                            riverBed -> when {
                                desertClimate ->
                                    if (hash2(x * 37 + 3, z * 37 + 9) < 0.5f) {
                                        Blocks.SAND
                                    } else {
                                        Blocks.SANDSTONE
                                    }
                                coldClimate -> Blocks.GRAVEL
                                hash2(x * 37 + 3, z * 37 + 9) < 0.62f ->
                                    Blocks.SAND
                                else -> Blocks.GRAVEL
                            }
                            riverBank -> when {
                                desertClimate -> Blocks.SAND
                                coldClimate ->
                                    if (hash2(x * 41 + 5, z * 41 + 1) < 0.5f) {
                                        Blocks.SNOW
                                    } else {
                                        Blocks.GRAVEL
                                    }
                                biome == Survival.Biome.JUNGLE ||
                                    biome == Survival.Biome.RAINFOREST -> Blocks.DIRT
                                hash2(x * 41 + 5, z * 41 + 1) < 0.68f ->
                                    Blocks.SAND
                                else -> Blocks.GRAVEL
                            }
                            // Hard rules first: snow plateau always snow,
                            // plateau never sand, desert never grass.
                            // v4 mixes patchy snow in the transition band.
                            snowPlateau && snowHere &&
                                !(generatorVersion >= 4 && slope >= 5) ->
                                Blocks.SNOW
                            snowPeak && snowHere &&
                                !(generatorVersion >= 15 &&
                                    colTemp >= 0.46f) &&
                                !(generatorVersion >= 4 && slope >= 4) ->
                                Blocks.SNOW
                            // Frost hollow (v4.7.0, v20):
                            // cold air pools in valley
                            // bottoms, patchy snow below
                            // the snow line.
                            generatorVersion >= 20 && valley &&
                                colTemp < 0.42f &&
                                (hi >= SEA + 2 && hi <= SEA + 9) &&
                                biome != Survival.Biome.DESERT &&
                                biome != Survival.Biome.SAVANNA &&
                                hash2(x * 89 + 5, z * 89 + 11) <
                                Nature20.frostHollow(
                                    colTemp, hi, SEA
                                ) -> Blocks.SNOW
                            // Forest floor / heath
                            // (v4.9.0, v21): litter dirt
                            // on flat moist shaded forest
                            // ground, heath patches on
                            // high cool wet meadow.
                            generatorVersion >= 21 &&
                                slope <= 1 &&
                                (biome ==
                                    Survival.Biome.OAK_FOREST ||
                                    biome ==
                                    Survival.Biome.MAPLE ||
                                    biome ==
                                    Survival.Biome.CHERRY) &&
                                hash2(x * 97 + 3, z * 97 + 11) <
                                Nature21.litterChance(
                                    slope, natureMoist, sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 21 &&
                                hi > SEA + 10 &&
                                colTemp < 0.55f &&
                                (biome ==
                                    Survival.Biome.MEADOW ||
                                    biome ==
                                    Survival.Biome.PLAINS ||
                                    biome ==
                                    Survival.Biome.GRASSLAND) &&
                                hash2(
                                    x * 101 + 5, z * 101 + 13
                                ) < Nature21.heathChance(
                                    hi, SEA, colTemp,
                                    natureMoist
                                ) -> Blocks.DIRT
                            // Conifer moss / savanna
                            // soil / tundra polygons
                            // (v5.0.0, v22), gates
                            // before hash.
                            generatorVersion >= 22 &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.CONIFER_FOREST &&
                                hash2(
                                    x * 107 + 3, z * 107 + 11
                                ) < Nature22.mossChance(
                                    slope, natureMoist, sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 22 &&
                                slope <= 1 &&
                                colTemp >= 0.55f &&
                                biome ==
                                Survival.Biome.SAVANNA &&
                                hash2(
                                    x * 109 + 5, z * 109 + 13
                                ) < Nature22.steppeSoilChance(
                                    slope, colTemp,
                                    natureMoist
                                ) -> Blocks.DIRT
                            generatorVersion >= 22 &&
                                hi > SEA + 4 &&
                                colTemp < 0.45f &&
                                biome ==
                                Survival.Biome.TUNDRA &&
                                hash2(
                                    x * 113 + 7, z * 113 + 17
                                ) <
                                Nature22.tundraPolygonChance(
                                    hi, SEA, colTemp,
                                    natureMoist
                                ) -> Blocks.GRAVEL
                            // Bamboo humus / flower
                            // loam / stone crevice
                            // (v5.1.0, v23), gates
                            // before hash.
                            generatorVersion >= 23 &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.BAMBOO &&
                                hash2(
                                    x * 127 + 3, z * 127 + 11
                                ) <
                                Nature23.bambooHumusChance(
                                    slope, natureMoist, sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 23 &&
                                slope <= 1 &&
                                (colTemp >= 0.35f && colTemp <= 0.75f) &&
                                biome ==
                                Survival.Biome.FLOWER_PLAINS &&
                                hash2(
                                    x * 131 + 5, z * 131 + 13
                                ) <
                                Nature23.flowerLoamChance(
                                    slope, colTemp,
                                    natureMoist
                                ) -> Blocks.DIRT
                            generatorVersion >= 23 &&
                                slope <= 2 &&
                                biome ==
                                Survival.Biome.STONE_FOREST &&
                                hash2(
                                    x * 137 + 7, z * 137 + 17
                                ) <
                                Nature23.stoneCreviceChance(
                                    slope, natureMoist
                                ) -> Blocks.DIRT
                            // Rainforest humus /
                            // oasis damp / wetland
                            // mud (v5.2.0, v24),
                            // gates before hash.
                            generatorVersion >= 24 &&
                                slope <= 1 &&
                                when (biome) {
                                    Survival.Biome.RAINFOREST,
                                    Survival.Biome.JUNGLE -> true
                                    else -> false
                                } &&
                                hash2(
                                    x * 139 + 3, z * 139 + 11
                                ) <
                                Nature24.rainHumusChance(
                                    slope, natureMoist, sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 24 &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.OASIS &&
                                hash2(
                                    x * 149 + 5, z * 149 + 13
                                ) <
                                Nature24.oasisDampChance(
                                    slope, natureMoist
                                ) -> Blocks.DIRT
                            generatorVersion >= 24 &&
                                (hi >= SEA && hi <= SEA + 3) &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.WETLAND &&
                                hash2(
                                    x * 151 + 7, z * 151 + 17
                                ) <
                                Nature24.wetlandMudChance(
                                    hi, SEA, slope,
                                    natureMoist
                                ) -> Blocks.DIRT
                            // Mangrove mud / glacier
                            // moraine / badlands talus
                            // (v5.3.0, v25), gates
                            // before hash.
                            generatorVersion >= 25 &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.MANGROVE &&
                                hash2(
                                    x * 157 + 3, z * 157 + 11
                                ) <
                                Nature25.mangroveMudChance(
                                    slope, natureMoist
                                ) -> Blocks.DIRT
                            generatorVersion >= 25 &&
                                hi >= SEA + 2 &&
                                colTemp < 0.40f &&
                                slope <= 2 &&
                                biome ==
                                Survival.Biome.GLACIER &&
                                hash2(
                                    x * 163 + 5, z * 163 + 13
                                ) <
                                Nature25.glacierMoraineChance(
                                    hi, SEA, slope, colTemp
                                ) -> Blocks.GRAVEL
                            generatorVersion >= 25 &&
                                slope <= 3 &&
                                biome ==
                                Survival.Biome.BADLANDS &&
                                hash2(
                                    x * 167 + 7, z * 167 + 17
                                ) <
                                Nature25.badlandsTalusChance(
                                    slope, natureMoist
                                ) -> Blocks.GRAVEL
                            // Swamp moss / canyon sand /
                            // desert crust (v5.4.0, v26),
                            // gates before hash.
                            generatorVersion >= 26 &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.SWAMP &&
                                hash2(
                                    x * 173 + 3, z * 173 + 11
                                ) <
                                Nature26.swampMossChance(
                                    slope, natureMoist
                                ) -> Blocks.GRASS
                            generatorVersion >= 26 &&
                                slope <= 3 &&
                                biome ==
                                Survival.Biome.CANYON &&
                                hash2(
                                    x * 179 + 5, z * 179 + 13
                                ) <
                                Nature26.canyonSandChance(
                                    slope, natureMoist
                                ) -> Blocks.SAND
                            generatorVersion >= 26 &&
                                slope <= 1 &&
                                colTemp >= 0.60f &&
                                natureMoist < 0.45f &&
                                biome ==
                                Survival.Biome.DESERT &&
                                hash2(
                                    x * 181 + 7, z * 181 + 17
                                ) <
                                Nature26.desertCrustChance(
                                    slope, colTemp,
                                    natureMoist
                                ) -> Blocks.SANDSTONE
                            // Gobi stone / salt mud /
                            // mushroom humus (v5.5.0,
                            // v27), gates before hash.
                            generatorVersion >= 27 &&
                                slope <= 1 &&
                                natureMoist < 0.50f &&
                                biome ==
                                Survival.Biome.GOBI &&
                                hash2(
                                    x * 191 + 3, z * 191 + 11
                                ) <
                                Nature27.gobiStoneChance(
                                    slope, natureMoist
                                ) -> Blocks.STONE
                            generatorVersion >= 27 &&
                                (hi >= SEA && hi <= SEA + 3) &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.SALT_FLAT &&
                                hash2(
                                    x * 193 + 5, z * 193 + 13
                                ) <
                                Nature27.saltMudChance(
                                    hi, SEA, slope,
                                    natureMoist
                                ) -> Blocks.DIRT
                            generatorVersion >= 27 &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.MUSHROOM_ISLE &&
                                hash2(
                                    x * 197 + 7, z * 197 + 17
                                ) <
                                Nature27.mushroomHumusChance(
                                    slope, natureMoist,
                                    sunlit
                                ) -> Blocks.DIRT
                            // Volcano ash / black-sand
                            // pebbles / plains loam
                            // (v5.7.0, v29), gates
                            // before hash.
                            generatorVersion >= 29 &&
                                slope <= 2 &&
                                natureMoist < 0.55f &&
                                biome ==
                                Survival.Biome.VOLCANO &&
                                hash2(
                                    x * 199 + 3, z * 199 + 11
                                ) <
                                Nature29.volcanoAshChance(
                                    slope, natureMoist
                                ) -> Blocks.GRAVEL
                            generatorVersion >= 29 &&
                                (hi >= SEA && hi <= SEA + 3) &&
                                slope <= 2 &&
                                biome ==
                                Survival.Biome.BLACK_SAND &&
                                hash2(
                                    x * 211 + 5, z * 211 + 13
                                ) <
                                Nature29.blackSandPebbleChance(
                                    hi, SEA, slope
                                ) -> Blocks.STONE
                            generatorVersion >= 29 &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.PLAINS &&
                                hash2(
                                    x * 223 + 7, z * 223 + 17
                                ) <
                                Nature29.plainsLoamChance(
                                    slope, natureMoist,
                                    sunlit
                                ) -> Blocks.DIRT
                            // Snow wind-scour / meadow
                            // stone / grassland soil
                            // (v5.8.0, v30), gates
                            // before hash.
                            generatorVersion >= 30 &&
                                colTemp < 0.35f &&
                                natureMoist < 0.65f &&
                                biome ==
                                Survival.Biome.SNOW &&
                                hash2(
                                    x * 227 + 3, z * 227 + 11
                                ) <
                                Nature30.snowWindScourChance(
                                    colTemp, natureMoist
                                ) -> Blocks.GRAVEL
                            generatorVersion >= 30 &&
                                hi > SEA + 14 &&
                                colTemp < 0.55f &&
                                biome ==
                                Survival.Biome.MEADOW &&
                                hash2(
                                    x * 229 + 5, z * 229 + 13
                                ) <
                                Nature30.meadowStoneChance(
                                    hi, SEA, colTemp
                                ) -> Blocks.GRAVEL
                            generatorVersion >= 30 &&
                                slope <= 1 &&
                                biome ==
                                Survival.Biome.GRASSLAND &&
                                hash2(
                                    x * 233 + 7, z * 233 + 17
                                ) <
                                Nature30.grasslandSoilChance(
                                    slope, natureMoist,
                                    sunlit
                                ) -> Blocks.DIRT
                            // Cherry petal / maple
                            // leaf / oak root soil
                            // (v5.9.0, v31), gates
                            // before hash.
                            generatorVersion >= 31 &&
                                slope <= 1 &&
                                natureMoist > 0.30f &&
                                biome ==
                                Survival.Biome.CHERRY &&
                                hash2(
                                    x * 239 + 3, z * 239 + 11
                                ) <
                                Nature31.cherryPetalChance(
                                    slope, natureMoist,
                                    sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 31 &&
                                slope <= 3 &&
                                natureMoist < 0.75f &&
                                biome ==
                                Survival.Biome.MAPLE &&
                                hash2(
                                    x * 241 + 5, z * 241 + 13
                                ) <
                                Nature31.mapleLeafChance(
                                    slope, natureMoist
                                ) -> Blocks.DIRT
                            generatorVersion >= 31 &&
                                slope <= 2 &&
                                natureMoist > 0.35f &&
                                biome ==
                                Survival.Biome.OAK_FOREST &&
                                hash2(
                                    x * 251 + 7, z * 251 + 17
                                ) <
                                Nature31.oakRootSoilChance(
                                    slope, natureMoist,
                                    sunlit
                                ) -> Blocks.DIRT
                            // Conifer needle /
                            // bamboo dry leaf /
                            // savanna termite soil
                            // (v6.0.0, v32), gates
                            // before hash.
                            generatorVersion >= 32 &&
                                slope <= 2 &&
                                natureMoist < 0.65f &&
                                biome ==
                                Survival.Biome.CONIFER_FOREST &&
                                hash2(
                                    x * 257 + 3, z * 257 + 11
                                ) <
                                Nature32.coniferNeedleChance(
                                    slope, natureMoist,
                                    sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 32 &&
                                slope <= 3 &&
                                natureMoist < 0.70f &&
                                biome ==
                                Survival.Biome.BAMBOO &&
                                hash2(
                                    x * 263 + 5, z * 263 + 13
                                ) <
                                Nature32.bambooDryLeafChance(
                                    slope, natureMoist
                                ) -> Blocks.DIRT
                            generatorVersion >= 32 &&
                                slope <= 1 &&
                                colTemp >= 0.60f &&
                                natureMoist < 0.45f &&
                                biome ==
                                Survival.Biome.SAVANNA &&
                                hash2(
                                    x * 269 + 7, z * 269 + 17
                                ) <
                                Nature32.savannaTermiteChance(
                                    slope, colTemp,
                                    natureMoist
                                ) -> Blocks.DIRT
                            // Meadow flower soil /
                            // tundra moss soil /
                            // flower petal drift
                            // (v6.1.0, v33), gates
                            // before hash.
                            generatorVersion >= 33 &&
                                slope <= 1 &&
                                natureMoist > 0.35f &&
                                biome ==
                                Survival.Biome.MEADOW &&
                                hash2(
                                    x * 271 + 3, z * 271 + 11
                                ) <
                                Nature33.meadowFlowerSoilChance(
                                    slope, natureMoist,
                                    sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 33 &&
                                slope <= 1 &&
                                natureMoist > 0.40f &&
                                biome ==
                                Survival.Biome.TUNDRA &&
                                hash2(
                                    x * 277 + 5, z * 277 + 13
                                ) <
                                Nature33.tundraMossSoilChance(
                                    slope, natureMoist,
                                    sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 33 &&
                                slope <= 3 &&
                                natureMoist < 0.60f &&
                                biome ==
                                Survival.Biome.FLOWER_PLAINS &&
                                hash2(
                                    x * 281 + 7, z * 281 + 17
                                ) <
                                Nature33.flowerPetalDriftChance(
                                    slope, natureMoist,
                                    sunlit
                                ) -> Blocks.DIRT
                            // Plains / grassland /
                            // meadow dry soil
                            // (v6.2.0, v34).
                            generatorVersion >= 34 &&
                                natureMoist < 0.55f &&
                                biome ==
                                Survival.Biome.PLAINS &&
                                hash2(x * 283 + 3, z * 283 + 11) <
                                Nature34.plainsDrySoilChance(
                                    slope, natureMoist, sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 34 &&
                                natureMoist < 0.60f &&
                                biome ==
                                Survival.Biome.GRASSLAND &&
                                hash2(x * 293 + 5, z * 293 + 13) <
                                Nature34.grasslandDrySoilChance(
                                    slope, natureMoist, sunlit
                                ) -> Blocks.DIRT
                            generatorVersion >= 34 &&
                                natureMoist < 0.50f &&
                                biome ==
                                Survival.Biome.MEADOW &&
                                hash2(x * 307 + 7, z * 307 + 17) <
                                Nature34.meadowDrySoilChance(
                                    slope, natureMoist, sunlit
                                ) -> Blocks.DIRT
                            valley && hi > SEA + 1 -> when (biome) {
                                Survival.Biome.RAINFOREST -> Blocks.RAIN_GRASS
                                Survival.Biome.JUNGLE -> Blocks.JUNGLE_GRASS
                                Survival.Biome.SNOW -> Blocks.SNOW
                                else -> Blocks.GRASS
                            }
                            plateau -> when (biome) {
                                Survival.Biome.RAINFOREST -> Blocks.RAIN_GRASS
                                Survival.Biome.JUNGLE -> Blocks.JUNGLE_GRASS
                                // Desert plateau: rocky, never grass/sand.
                                Survival.Biome.DESERT -> Blocks.SANDSTONE
                                else -> Blocks.GRASS
                            }
                            // Ecosystem surfaces (v9): material
                            // strictly follows the biome.
                            generatorVersion >= 9 &&
                                biome == Survival.Biome.VOLCANO -> when {
                                slope >= 4 -> Blocks.BASALT
                                hash2(x * 43 + 7, z * 43 + 3) < 0.30f ->
                                    Blocks.EMBER_ROCK
                                else -> Blocks.BASALT
                            }
                            generatorVersion >= 9 &&
                                biome == Survival.Biome.GLACIER ->
                                if (hash2(x * 43 + 1, z * 43 + 9) < 0.55f) {
                                    Blocks.ICE
                                } else {
                                    Blocks.SNOW
                                }
                            generatorVersion >= 9 &&
                                biome == Survival.Biome.CANYON -> when {
                                (hi / 4) % 3 == 0 -> Blocks.SANDSTONE
                                (hi / 4) % 3 == 1 -> Blocks.GRAVEL
                                else -> Blocks.STONE
                            }
                            generatorVersion >= 9 &&
                                biome == Survival.Biome.MUSHROOM_ISLE ->
                                Blocks.MYCELIUM
                            generatorVersion >= 9 &&
                                biome == Survival.Biome.MANGROVE ->
                                if (hash2(x * 47 + 5, z * 47 + 11) < 0.35f) {
                                    Blocks.MANGROVE_ROOT
                                } else {
                                    Blocks.DIRT
                                }
                            generatorVersion >= 9 &&
                                biome == Survival.Biome.WETLAND ->
                                if (hash2(x * 47 + 3, z * 47 + 7) < 0.45f) {
                                    Blocks.DIRT
                                } else {
                                    Blocks.GRASS
                                }
                            generatorVersion >= 9 &&
                                biome == Survival.Biome.STONE_FOREST ->
                                if (hash2(x * 47 + 9, z * 47 + 1) < 0.6f) {
                                    Blocks.STONE
                                } else {
                                    Blocks.GRAVEL
                                }
                            // 32-ecosystem surfaces (v15):
                            // material strictly follows biome.
                            generatorVersion >= 15 &&
                                biome == Survival.Biome.BADLANDS ->
                                when ((hi / 3) % 4) {
                                    0 -> Blocks.BRICK
                                    1 -> Blocks.EMBER_ROCK
                                    2 -> Blocks.SANDSTONE
                                    else -> Blocks.GRAVEL
                                }
                            generatorVersion >= 15 &&
                                biome == Survival.Biome.GOBI ->
                                if (hash2(x * 47 + 13, z * 47 + 3) < 0.65f) {
                                    Blocks.GRAVEL
                                } else {
                                    Blocks.SAND
                                }
                            generatorVersion >= 15 &&
                                biome == Survival.Biome.SALT_FLAT ->
                                Blocks.SNOW
                            generatorVersion >= 15 &&
                                biome == Survival.Biome.BLACK_SAND ->
                                if (hash2(x * 47 + 17, z * 47 + 5) < 0.7f) {
                                    Blocks.BASALT
                                } else {
                                    Blocks.GRAVEL
                                }
                            generatorVersion >= 15 &&
                                biome == Survival.Biome.SWAMP ->
                                if (hash2(x * 47 + 19, z * 47 + 7) < 0.4f) {
                                    Blocks.MANGROVE_ROOT
                                } else {
                                    Blocks.DIRT
                                }
                            generatorVersion >= 15 &&
                                biome == Survival.Biome.TUNDRA ->
                                when {
                                    hash2(x * 47 + 23, z * 47 + 11) < 0.35f ->
                                        Blocks.GRAVEL
                                    hash2(x * 47 + 29, z * 47 + 13) < 0.3f ->
                                        Blocks.SNOW
                                    else -> Blocks.GRASS
                                }
                            generatorVersion >= 15 &&
                                biome == Survival.Biome.SAVANNA ->
                                if (hash2(x * 47 + 31, z * 47 + 17) < 0.45f) {
                                    Blocks.SANDSTONE
                                } else {
                                    Blocks.GRASS
                                }
                            generatorVersion >= 15 &&
                                biome == Survival.Biome.CONIFER_FOREST ->
                                if (hash2(x * 47 + 37, z * 47 + 19) < 0.25f) {
                                    Blocks.SNOW
                                } else {
                                    Blocks.GRASS
                                }
                            generatorVersion >= 9 &&
                                biome == Survival.Biome.REEF ->
                                Blocks.SAND
                            // v18 shore gradient below
                            // decides SEA+1 itself.
                            generatorVersion < 18 &&
                                hi <= SEA + 1 &&
                                !(generatorVersion >= 4 && hi == SEA + 1 &&
                                    hash2(x * 31 + 5, z * 31 + 9) >= 0.55f) ->
                                Blocks.SAND
                            // Natural deepening (v4.5.0,
                            // generator v18): riverbank
                            // green belt, climate patchy
                            // snow, shore gradient and
                            // arid exposure. Hard biome
                            // surfaces above still win.
                            generatorVersion >= 18 &&
                                riparianV > 0.25f &&
                                biome !=
                                Survival.Biome.BLACK_SAND &&
                                biome !=
                                Survival.Biome.SALT_FLAT &&
                                biome !=
                                Survival.Biome.VOLCANO &&
                                biome !=
                                Survival.Biome.GLACIER &&
                                biome !=
                                Survival.Biome.SNOW -> when {
                                biome ==
                                    Survival.Biome.RAINFOREST ->
                                    Blocks.RAIN_GRASS
                                biome ==
                                    Survival.Biome.JUNGLE ->
                                    Blocks.JUNGLE_GRASS
                                hash2(x * 67 + 3, z * 67 + 11) <
                                    if (generatorVersion >= 20) {
                                        Nature20.siltChance(
                                            slope, riparianV
                                        )
                                    } else {
                                        0.45f
                                    } -> Blocks.DIRT
                                else -> Blocks.GRASS
                            }
                            // Scree apron (v4.7.0, v20):
                            // gravel talus on grassy
                            // mountain shoulders below the
                            // steep-cliff rule.
                            generatorVersion >= 20 &&
                                slope >= 1 && hi > SEA + 6 &&
                                (biome ==
                                    Survival.Biome.PLAINS ||
                                    biome ==
                                    Survival.Biome.OAK_FOREST ||
                                    biome ==
                                    Survival.Biome.GRASSLAND ||
                                    biome ==
                                    Survival.Biome.CONIFER_FOREST ||
                                    biome ==
                                    Survival.Biome.MEADOW ||
                                    biome ==
                                    Survival.Biome.CHERRY ||
                                    biome ==
                                    Survival.Biome.MAPLE ||
                                    biome ==
                                    Survival.Biome.FLOWER_PLAINS ||
                                    biome ==
                                    Survival.Biome.TUNDRA) &&
                                hash2(x * 83 + 7, z * 83 + 13) <
                                Nature20.screeChance(
                                    slope, hi, SEA, natureMoist
                                ) -> Blocks.GRAVEL
                            generatorVersion >= 18 &&
                                hi > SEA + 6 &&
                                (biome ==
                                    Survival.Biome.PLAINS ||
                                    biome ==
                                    Survival.Biome.OAK_FOREST ||
                                    biome ==
                                    Survival.Biome.GRASSLAND ||
                                    biome ==
                                    Survival.Biome.CONIFER_FOREST ||
                                    biome ==
                                    Survival.Biome.MEADOW ||
                                    biome ==
                                    Survival.Biome.CHERRY ||
                                    biome ==
                                    Survival.Biome.MAPLE ||
                                    biome ==
                                    Survival.Biome.FLOWER_PLAINS ||
                                    biome ==
                                    Survival.Biome.TUNDRA) &&
                                natureSnow > 0f &&
                                hash2(x * 61 + 7, z * 61 + 13) <
                                natureSnow -> Blocks.SNOW
                            // Pebble strand (v4.9.0,
                            // v21): dry low shore mixes
                            // gravel into the sand-green
                            // gradient.
                            generatorVersion >= 21 &&
                                (hi >= SEA + 1 && hi <= SEA + 2) &&
                                biome !=
                                Survival.Biome.JUNGLE &&
                                biome !=
                                Survival.Biome.RAINFOREST &&
                                biome !=
                                Survival.Biome.MANGROVE &&
                                biome !=
                                Survival.Biome.WETLAND &&
                                biome !=
                                Survival.Biome.SWAMP &&
                                biome !=
                                Survival.Biome.BLACK_SAND &&
                                biome !=
                                Survival.Biome.SALT_FLAT &&
                                biome !=
                                Survival.Biome.DESERT &&
                                hash2(
                                    x * 103 + 7, z * 103 + 17
                                ) < Nature21.pebbleChance(
                                    hi, SEA, natureMoist
                                ) -> Blocks.GRAVEL
                            generatorVersion >= 18 &&
                                (hi >= SEA + 1 && hi <= SEA + 3) &&
                                biome !=
                                Survival.Biome.JUNGLE &&
                                biome !=
                                Survival.Biome.RAINFOREST &&
                                biome !=
                                Survival.Biome.MANGROVE &&
                                biome !=
                                Survival.Biome.WETLAND &&
                                biome !=
                                Survival.Biome.SWAMP &&
                                biome !=
                                Survival.Biome.BLACK_SAND &&
                                biome !=
                                Survival.Biome.SALT_FLAT &&
                                biome !=
                                Survival.Biome.DESERT ->
                                if (hash2(
                                        x * 71 + 5, z * 71 + 17
                                    ) < Nature18.shoreSandChance(
                                        hi, SEA, natureMoist
                                    )
                                ) {
                                    Blocks.SAND
                                } else {
                                    Blocks.GRASS
                                }
                            generatorVersion >= 18 &&
                                colTemp > 0.58f &&
                                natureMoist < 0.50f &&
                                (biome ==
                                    Survival.Biome.PLAINS ||
                                    biome ==
                                    Survival.Biome.GRASSLAND ||
                                    biome ==
                                    Survival.Biome.FLOWER_PLAINS) &&
                                hash2(x * 73 + 9, z * 73 + 21) <
                                Nature18.aridExposure(
                                    colTemp, natureMoist
                                ) -> if (hash2(
                                    x * 79 + 15, z * 79 + 27
                                ) < 0.5f
                            ) {
                                Blocks.SANDSTONE
                            } else {
                                Blocks.GRAVEL
                            }
                            // Shore transition: patchy sand one block
                            // above the beach line (v4).
                            generatorVersion >= 4 && hi == SEA + 2 &&
                                biome != Survival.Biome.JUNGLE &&
                                biome != Survival.Biome.RAINFOREST &&
                                hash2(x * 23 + 3, z * 23 + 17) < 0.45f ->
                                Blocks.SAND
                            steep -> when {
                                biome == Survival.Biome.DESERT ->
                                    Blocks.SANDSTONE
                                // Slope bands (v9): rock strata by
                                // height band + gravel scree, never
                                // one smooth cut face.
                                generatorVersion >= 9 &&
                                    (hi / 5) % 3 == 0 -> Blocks.GRAVEL
                                generatorVersion >= 9 &&
                                    hash2(x * 51 + 7, z * 51 + 13) <
                                    0.30f -> Blocks.GRAVEL
                                else -> Blocks.STONE
                            }
                            // Slope transition: gravel/grass mix on
                            // moderate slopes before bare rock (v4).
                            generatorVersion >= 9 && slope >= 2 &&
                                biome != Survival.Biome.DESERT &&
                                slopeHash <
                                (slope - 1) * 0.30f -> Blocks.GRAVEL
                            generatorVersion >= 4 && slope >= 3 &&
                                biome != Survival.Biome.DESERT &&
                                slopeHash <
                                (slope - 2) * 0.22f -> Blocks.GRAVEL
                            biome == Survival.Biome.DESERT -> Blocks.SAND
                            biome == Survival.Biome.SNOW && snowHere ->
                                Blocks.SNOW
                            biome == Survival.Biome.RAINFOREST -> Blocks.RAIN_GRASS
                            biome == Survival.Biome.JUNGLE -> Blocks.JUNGLE_GRASS
                            else -> Blocks.GRASS
                        }
                        y >= hi - 3 -> when {
                            riverBed -> if (desertClimate) {
                                Blocks.SANDSTONE
                            } else if (hash3(x, y, z) < 0.55f) {
                                Blocks.SAND
                            } else {
                                Blocks.GRAVEL
                            }
                            snowPlateau -> if (y == hi - 1) {
                                Blocks.DIRT
                            } else {
                                Blocks.STONE
                            }
                            snowPeak -> if (y == hi - 1 &&
                                hash3(x, y, z) > 0.82f
                            ) {
                                Blocks.ICE
                            } else {
                                Blocks.STONE
                            }
                            plateau -> if (biome == Survival.Biome.DESERT) {
                                Blocks.SANDSTONE
                            } else {
                                Blocks.DIRT
                            }
                            hi <= SEA + 1 -> Blocks.SAND
                            steep -> when {
                                biome == Survival.Biome.DESERT ->
                                    if (generatorVersion >= 4 &&
                                        (y / 4) % 2 == 0
                                    ) {
                                        Blocks.SANDSTONE
                                    } else if (generatorVersion >= 4) {
                                        Blocks.GRAVEL
                                    } else {
                                        Blocks.SANDSTONE
                                    }
                                generatorVersion >= 4 &&
                                    (y / 5) % 3 == 0 -> Blocks.GRAVEL
                                else -> Blocks.STONE
                            }
                            biome == Survival.Biome.DESERT ->
                                if (y >= hi - 1) Blocks.SAND else Blocks.SANDSTONE
                            else -> Blocks.DIRT
                        }
                        else -> Blocks.STONE
                    }
                    data[idx(lx, y, lz)] = b
                }
                if (hi < SEA) {
                    // Desert river stretches run dry (v5): the carved
                    // channel stays an open sand/sandstone wadi instead
                    // of a blue ribbon through the dunes. Everywhere
                    // else the channel fills to sea level, so rivers
                    // join lakes and the sea as one water surface.
                    val dryRiver = riverBed && desertClimate
                    if (!dryRiver) {
                        data.fillColumn(
                            lx, lz, hi + 1, SEA, Blocks.WATER
                        )
                    }
                    if (!riverBed &&
                        hash2(x * 7, z * 7) < 0.25f
                    ) {
                        data[idx(lx, hi, lz)] = Blocks.GRAVEL
                    }
                    // Frozen lakes and snow-country rivers: ice sheet.
                    if (!dryRiver &&
                        (colTemp < 0.32f ||
                            (riverBed && coldClimate))
                    ) {
                        data[idx(lx, SEA, lz)] = Blocks.ICE
                    }
                }
                // Reef coral + mangrove roots in shallow water (v9).
                if (generatorVersion >= 9 && hi < SEA &&
                    hi >= SEA - 6
                ) {
                    val roll = hash2(x * 59 + 17, z * 59 + 23)
                    when (biome) {
                        Survival.Biome.REEF -> if (roll > 0.82f) {
                            data[idx(lx, hi + 1, lz)] =
                                if (roll > 0.91f) {
                                    Blocks.CORAL_PINK
                                } else {
                                    Blocks.CORAL_ORANGE
                                }
                            if (roll > 0.96f && hi + 2 <= SEA) {
                                data[idx(lx, hi + 2, lz)] =
                                    Blocks.CORAL_PINK
                            }
                        }
                        Survival.Biome.MANGROVE -> if (roll > 0.86f) {
                            for (dy in 1..(SEA - hi + 1)) {
                                if (hi + dy < HEIGHT) {
                                    data[idx(lx, hi + dy, lz)] =
                                        Blocks.MANGROVE_ROOT
                                }
                            }
                        }
                        else -> Unit
                    }
                }
                // Volcano lava cap: crater pool on the cone top.
                if (generatorVersion >= 9 &&
                    biome == Survival.Biome.VOLCANO &&
                    ecoRareGrid[cell] > 0.972f && hi > SEA + 12
                ) {
                    data[idx(lx, hi, lz)] = Blocks.LAVA
                }
                // Desert cacti: sparse, 2-3 blocks tall, away from spawn.
                if (biome == Survival.Biome.DESERT && hi > SEA + 1) {
                    if ((abs(x - spawn[0]) >= 4 || abs(z - spawn[2]) >= 4) &&
                        hash2(x * 17 + 3, z * 17 + 11) > if (
                            generatorVersion >= 53
                        ) {
                            // Desert cacti (v6.175.0,
                            // gen v53): still sparse,
                            // no longer vanishing.
                            0.990f
                        } else {
                            0.994f
                        }
                    ) {
                        val tall = 2 + (hash2(x, z) * 2f).toInt()
                        for (dy in 1..tall) {
                            if (hi + dy < HEIGHT) data[idx(lx, hi + dy, lz)] = Blocks.CACTUS
                        }
                    }
                }
                // Berry bushes: common in jungle, rare on plains.
                if (hi > SEA + 1 && hi < snowLineLocal - 4 &&
                    (biome == Survival.Biome.JUNGLE ||
                        biome == Survival.Biome.RAINFOREST ||
                        biome == Survival.Biome.PLAINS)
                ) {
                    val chance = when {
                        valley -> 0.99f
                        biome == Survival.Biome.JUNGLE ||
                            biome == Survival.Biome.RAINFOREST -> 0.985f
                        else -> 0.997f
                    }
                    if ((abs(x - spawn[0]) >= 3 || abs(z - spawn[2]) >= 3) &&
                        hash2(x * 23 + 7, z * 23 + 3) > chance &&
                        data[idx(lx, hi + 1, lz)] == Blocks.AIR
                    ) {
                        data[idx(lx, hi + 1, lz)] = Blocks.BERRY_BUSH
                    }
                }
                // Ores and caves underground. Cave district is
                // a per-column value (v1.28.0): mountain mask +
                // ecosystem band from the sampling grid, exactly
                // caveDistrict(x, z) without per-row recompute.
                val district = if (generatorVersion >= 9) {
                    val canyonBand =
                        1f - abs(eco2Grid[cell] - 0.5f) * 2f
                    max(
                        mountainGrid[cell],
                        smoothstep(0.82f, 0.98f, canyonBand)
                    )
                } else {
                    0f
                }
                // Thresholds are per-column constants (v1.39.0):
                // the cave when-branch used to recompute them
                // for every underground row.
                val caveThreshold = when {
                    generatorVersion >= 9 ->
                        0.86f - 0.10f * district -
                            if (exaggerated) 0.03f else 0f
                    exaggerated -> 0.8f
                    generatorVersion >= 2 -> 0.84f
                    else -> 0.86f
                }
                val cavernThreshold = 0.9f - 0.05f * district
                // No STONE check per row (v1.45.0): rows
                // 2..hi-4 are exactly the fillColumn stone
                // layer (1..hi-4) and nothing before this loop
                // writes underground, so the old getLocal
                // guard was always true — one section lookup
                // per underground row, tens of thousands per
                // peak chunk. Goldens guard the invariant.
                // Column hash base once (v1.56.0): the x/z
                // terms are constant down the column.
                val hashBase = hash3ColumnBase(x, z)
                // Cave-noise column bases (v1.58.0): the x/z
                // terms are constant down the column, yet every
                // underground row remultiplied them. Cached
                // bases keep the exact float expression
                // (base + y * step), so carving is unchanged.
                val caveXBase = x * 0.11f
                val caveZBase = z * 0.11f
                val cavernXBase = x * 0.045f
                val cavernZBase = z * 0.045f
                // Row-loop bounds/switches once per column
                // (v1.70.0): each row built `y in a until b`
                // range objects and re-judged the generator
                // version, exaggerated flag and district.
                // Plain comparisons against these exact
                // bounds decide the same rows.
                val caveYEnd = hi - 5
                val cavernYEnd = hi - 10
                val stalactiteYEnd = max(7, hi - 4)
                val stalactiteColumn =
                    generatorVersion >= 9 && district >= 0.45f
                // Cave-term cursor (v1.99.0): termAt
                // walks y * 4 without the multiply
                // (up to four a row); same slots.
                var termAt = 8
                for (y in 2 until max(3, hi - 3)) {
                    // Integer ore thresholds (v1.66.0):
                    // same decisions as the old float
                    // compares, no per-row float division.
                    // Widest gate first (v1.99.0): the
                    // coal cutoff is the widest (0.036),
                    // so about 96% of rows paid all four
                    // compares only to miss every ore.
                    // Cutoffs are monotone, so r past
                    // the coal bound matches no branch;
                    // inside the gate the y gates and
                    // ore order are the old ones.
                    val r = hash3RawFromBase(hashBase, y)
                    if (r <= oreCut3) when {
                        y < 9 && r <= oreCut0 ->
                            data.setLocal(lx, y, lz, Blocks.CRYSTAL)
                        y < 16 && r <= oreCut1 ->
                            data.setLocal(lx, y, lz, Blocks.GOLD)
                        y < 30 && r <= oreCut2 ->
                            data.setLocal(lx, y, lz, Blocks.IRON_ORE)
                        else ->
                            data.setLocal(lx, y, lz, Blocks.COAL)
                    }
                    // Cave noise only inside its y range (v1.37.0):
                    // rows outside 4 until hi-5 computed the full
                    // 4-hash valueNoise and discarded it.
                    var carved = false
                    if (y >= 4 && y < caveYEnd) {
                        // Early-rejecting exact compare
                        // (v1.48.0): most rows never reach the
                        // high cave threshold and skip most of
                        // the four corner hashes.
                        if (valueNoiseAbove(
                                caveXBase + caveTerms[termAt],
                                caveZBase -
                                    caveTerms[termAt + 1],
                                caveThreshold
                            )
                        ) {
                            data.setLocal(lx, y, lz, Blocks.AIR)
                            carved = true
                        }
                    }
                    // Large caverns deep under exaggerated terrain.
                    if (exaggerated && y >= 4 && y < cavernYEnd) {
                        if (valueNoiseAbove(
                                cavernXBase +
                                    caveTerms[termAt + 2],
                                cavernZBase -
                                    caveTerms[termAt + 3],
                                cavernThreshold
                            )
                        ) {
                            data.setLocal(lx, y, lz, Blocks.AIR)
                            carved = true
                        }
                    }
                    // Stalactite candidate (v1.54.0): record
                    // carved air cells the stalactite pass
                    // could hang a cone in (v9+, district
                    // column, its exact y range) instead of
                    // rescanning every underground row of
                    // every district column afterwards. The
                    // only air in that range is carved here:
                    // rows below the surface loop are stone
                    // or ore until this loop runs.
                    if (carved && stalactiteColumn &&
                        y >= 6 && y < stalactiteYEnd
                    ) {
                        if (scratch.caveCellCount ==
                            scratch.caveCells.size
                        ) {
                            scratch.caveCells =
                                scratch.caveCells.copyOf(
                                    scratch.caveCells.size * 2
                                )
                        }
                        scratch.caveCells[scratch.caveCellCount++] =
                            (y shl 8) or (lz shl 4) or lx
                    }
                    termAt += 4
                }
                // Next sampling-grid cell (v1.64.0); this
                // loop body has no continue/break, so the
                // advance always runs exactly once.
                cell++
            }
        }
        // Stalactite cones (v9): hang from cavern roofs in cave
        // districts (between ranges / in rifts), deterministic.
        // Candidates recorded while carving (v1.54.0) replace
        // the old per-row rescan of every district column;
        // order is the old scan's (column, then y ascending)
        // and every check below is the old one, so the
        // stamped cones are cell-for-cell identical. A cone
        // written at y/y-1 never changes a later candidate's
        // air/ceiling reads (its ceiling is y+1 of a higher
        // candidate only when that candidate's own cell was
        // air, which already rejected it).
        if (generatorVersion >= 9) {
            for (ci in 0 until scratch.caveCellCount) {
                val packed = scratch.caveCells[ci]
                val lx = packed and 15
                val lz = (packed shr 4) and 15
                val y = packed shr 8
                val x = baseX + lx
                val z = baseZ + lz
                if (data.getLocal(lx, y, lz) != Blocks.AIR) {
                    continue
                }
                val ceiling = data.getLocal(lx, y + 1, lz)
                if (ceiling != Blocks.STONE &&
                    ceiling != Blocks.BASALT
                ) {
                    continue
                }
                // Glowing crystal cave (v15): crystal
                // clusters hang with the stalactites in
                // deep caverns, lit by the crystal block.
                if (generatorVersion >= 15 &&
                    hash3(x * 5 + 2, y, z * 5 + 9) > 0.90f
                ) {
                    data.setLocal(
                        lx, y, lz, Blocks.CRYSTAL
                    )
                    if (hash3(x, y * 5, z) > 0.55f &&
                        data.getLocal(lx, y - 1, lz) ==
                        Blocks.AIR
                    ) {
                        data.setLocal(
                            lx, y - 1, lz, Blocks.CRYSTAL
                        )
                    }
                } else if (
                    hash3(x * 3 + 1, y, z * 3 + 7) > 0.72f
                ) {
                    data.setLocal(
                        lx, y, lz, Blocks.STALACTITE
                    )
                    if (hash3(x, y * 3, z) > 0.6f &&
                        data.getLocal(lx, y - 1, lz) ==
                        Blocks.AIR
                    ) {
                        data.setLocal(
                            lx, y - 1, lz, Blocks.STALACTITE
                        )
                    }
                }
            }
        }
        // Trees: consider origins in a margin around the chunk so canopies
        // crossing chunk borders are identical from either side.
        val treeTop = treeTopHeight
        // Direct grid indexing (v1.62.0): candidates walk
        // the sampling grid in row order, so the cell
        // index just advances; the old form recomputed
        // cellOf's multiply inside gridHeight/gridRiver/
        // gridBiome/gridTemp for every candidate. Same
        // cells, same sampled values, same decisions.
        val treeDensityCap = when {
            // v18 moisture factor can lift wet forest
            // density past the old cap (v4.5.0).
            generatorVersion >= 18 -> 0.11f
            generatorVersion >= 10 -> 0.075f
            else -> 0.05f
        }
        val treeCut = hashRawCutoffAbove(treeDensityCap)
        // v28 canopies reach radius 4 (ancient wet
        // oak), so origins walk the full sampling
        // grid margin; older generators keep the
        // exact old origin range.
        val treeOff0 = if (generatorVersion >= 28) {
            margin - 4
        } else {
            margin - 2
        }
        val treeOff1 = if (generatorVersion >= 28) {
            margin + CHUNK + 4
        } else {
            margin + CHUNK + 2
        }
        for (gzOff in treeOff0 until treeOff1) {
            val gz = baseZ - margin + gzOff
            var treeCell = gzOff * gridSize + treeOff0
            for (gxOff in treeOff0 until treeOff1) {
                val gx = baseX - margin + gxOff
                val cell = treeCell++
                val hi = heightGrid[cell]
                if (hi <= SEA + 1 || hi >= treeTop) continue
                if (riverGrid[cell] > 0.45f) continue
                // Hash early-reject (v1.28.0): no density branch
                // exceeds the cap, so most candidates skip the
                // biome/mask work entirely. Pure reorder: the
                // same hash is compared to the same density.
                val treeRaw = hash2Raw(gx * 13 + 5, gz * 13 + 9)
                if (treeRaw > treeCut) continue
                val treeHash = hashRawToFloat(treeRaw)
                // Centre biome cache (v1.98.0): the
                // main column loop already decided
                // every centre column's raw biome
                // (v1.97.0 biomeGrid); tree survivors
                // re-ran the whole decision chain for
                // the same column. gridBiome reads
                // the cache in the centre and the
                // exact old sampled fields in the
                // margin, value for value.
                val biome = gridBiome(gx, gz)
                if (generatorVersion >= 28) {
                    // v28: every surface biome has a
                    // family; only reef/underground
                    // biomes never plant a tree.
                    if (biome == Survival.Biome.REEF ||
                        biome == Survival.Biome.CAVE ||
                        biome == Survival.Biome.STALACTITE ||
                        biome == Survival.Biome.CRYSTAL_CAVE
                    ) {
                        continue
                    }
                } else if (biome == Survival.Biome.DESERT ||
                    biome == Survival.Biome.VOLCANO ||
                    biome == Survival.Biome.GLACIER ||
                    biome == Survival.Biome.CANYON ||
                    biome == Survival.Biome.STONE_FOREST ||
                    biome == Survival.Biome.REEF ||
                    biome == Survival.Biome.BADLANDS ||
                    biome == Survival.Biome.GOBI ||
                    biome == Survival.Biome.SALT_FLAT ||
                    biome == Survival.Biome.BLACK_SAND
                ) {
                    continue
                }
                if (abs(gx - spawn[0]) < 3 && abs(gz - spawn[2]) < 3) continue
                // v10 (v1.27.0): forest biomes plant dense enough
                // to read as a forest (cherry ~19 trees/chunk);
                // older generators keep their exact densities.
                // Grid mask equivalents of isValley /
                // isSnowPlateau (v1.28.0, same booleans from
                // the sampling grid; generator >= 10 here).
                val gridValley = hasMasks &&
                    valleyGrid[cell] > 0.55f &&
                    plateauGrid[cell] <= 0.55f
                val gridSnowPlateau = hasMasks &&
                    plateauGrid[cell] > 0.55f &&
                        if (generatorVersion >= 4) {
                            tempGrid[cell] < 0.34f ||
                                hi >= snowLineLocal - 2
                        } else {
                            tempGrid[cell] < 0.42f ||
                                hi >= snowLineLocal - 6
                        }
                val density = if (generatorVersion >= 10) {
                    when {
                        gridValley -> 0.04f
                        gridSnowPlateau -> 0.006f
                        biome == Survival.Biome.RAINFOREST -> 0.065f
                        biome == Survival.Biome.JUNGLE -> 0.05f
                        biome == Survival.Biome.CHERRY -> 0.075f
                        biome == Survival.Biome.MAPLE -> 0.065f
                        biome == Survival.Biome.MANGROVE -> 0.05f
                        biome == Survival.Biome.BAMBOO -> 0.03f
                        biome == Survival.Biome.MEADOW -> 0.008f
                        biome == Survival.Biome.OASIS -> 0.07f
                        biome == Survival.Biome.MUSHROOM_ISLE -> 0.03f
                        biome == Survival.Biome.WETLAND -> 0.03f
                        biome == Survival.Biome.OAK_FOREST -> 0.06f
                        biome == Survival.Biome.CONIFER_FOREST -> 0.055f
                        biome == Survival.Biome.GRASSLAND -> 0.004f
                        biome == Survival.Biome.SAVANNA -> 0.008f
                        biome == Survival.Biome.FLOWER_PLAINS -> 0.006f
                        biome == Survival.Biome.TUNDRA -> 0.006f
                        biome == Survival.Biome.SWAMP -> 0.03f
                        else -> 0.02f
                    }
                } else {
                    when {
                        generatorVersion >= 3 && gridValley -> 0.026f
                        generatorVersion >= 3 &&
                            gridSnowPlateau -> 0.004f
                        biome == Survival.Biome.RAINFOREST -> 0.042f
                        biome == Survival.Biome.JUNGLE -> 0.03f
                        biome == Survival.Biome.CHERRY -> 0.030f
                        biome == Survival.Biome.MAPLE -> 0.028f
                        biome == Survival.Biome.MANGROVE -> 0.024f
                        biome == Survival.Biome.BAMBOO -> 0.010f
                        biome == Survival.Biome.MEADOW -> 0.004f
                        biome == Survival.Biome.OASIS -> 0.05f
                        biome == Survival.Biome.MUSHROOM_ISLE -> 0.006f
                        else -> 0.012f
                    }
                }
                // v28 signature trees in formerly
                // treeless biomes stay very sparse:
                // a dead snag or crystal cluster is a
                // landmark, not a forest.
                val sparseDensity = if (
                    generatorVersion >= 28
                ) {
                    when (biome) {
                        Survival.Biome.DESERT,
                        Survival.Biome.BADLANDS -> 0.0016f
                        Survival.Biome.VOLCANO -> 0.0012f
                        Survival.Biome.GLACIER,
                        Survival.Biome.GOBI,
                        Survival.Biome.STONE_FOREST -> 0.0025f
                        Survival.Biome.CANYON -> 0.0035f
                        Survival.Biome.SALT_FLAT -> 0.0010f
                        Survival.Biome.BLACK_SAND -> 0.0020f
                        else -> -1f
                    }
                } else {
                    -1f
                }
                val baseDensity = if (sparseDensity >= 0f) {
                    sparseDensity
                } else {
                    density
                }
                // Exact neighbour heights (v5.6.0):
                // v28 origins walk to the sampling
                // grid edge (margin 4), where cell+1 /
                // cell+gridSize leave the grid. Edge
                // survivors read the neighbour height
                // directly -- the same value the grid
                // holds one chunk over, so border
                // decisions agree from either side.
                val hEast = if (gxOff + 1 < gridSize) {
                    heightGrid[cell + 1]
                } else {
                    terrainHeight(gx + 1, gz)
                }
                val hWest = if (gxOff > 0) {
                    heightGrid[cell - 1]
                } else {
                    terrainHeight(gx - 1, gz)
                }
                val hSouth = if (gzOff + 1 < gridSize) {
                    heightGrid[cell + gridSize]
                } else {
                    terrainHeight(gx, gz + 1)
                }
                val hNorth = if (gzOff > 0) {
                    heightGrid[cell - gridSize]
                } else {
                    terrainHeight(gx, gz - 1)
                }
                // Natural deepening (v4.5.0, generator
                // v18): density graded by moisture,
                // climate, elevation, slope and river
                // proximity; transition bands mix the
                // neighbouring biome's tree species.
                val effDensity = if (
                    generatorVersion >= 18
                ) {
                    val treeSlope = maxOf(
                        abs(hEast - hi),
                        abs(hSouth - hi)
                    )
                    (baseDensity * Nature18.vegetationFactor(
                        biome, tempGrid[cell],
                        Nature19.adjustedMoisture(
                            Nature18.moisture(
                                humidityGrid[cell],
                                riverGrid[cell], hi, SEA
                            ),
                            if (generatorVersion >= 19) {
                                Nature19.sunlit(
                                    hi - hEast,
                                    hi - hSouth
                                )
                            } else {
                                0.5f
                            }
                        ),
                        hi, SEA, treeSlope,
                        riverGrid[cell]
                    )).coerceAtMost(
                        if (sparseDensity >= 0f) {
                            sparseDensity * 1.3f
                        } else {
                            treeDensityCap
                        }
                    )
                } else {
                    baseDensity
                }
                if (treeHash > effDensity) continue
                val plantBiome = if (
                    generatorVersion >= 18
                ) {
                    val top = Ecology32.topTwo(
                        tempGrid[cell], humidityGrid[cell],
                        hi, SEA, snowLineLocal,
                        ecoGrid[cell], eco2Grid[cell],
                        ecoRareGrid[cell], ecoEx,
                        anchorEntryFor(
                            gx, gz, ecoGrid[cell],
                            eco2Grid[cell]
                        ),
                        v17ShareAdjust = true,
                        v28SnowAdjust =
                            generatorVersion >= 28,
                        v36ScaleAdjust =
                            generatorVersion >= 36
                    )
                    val second = top.second
                    val plantable =
                        generatorVersion >= 28 &&
                            second != Survival.Biome.REEF &&
                            second != Survival.Biome.CAVE &&
                            second !=
                            Survival.Biome.STALACTITE &&
                            second !=
                            Survival.Biome.CRYSTAL_CAVE &&
                            second != biome ||
                        generatorVersion < 28 &&
                        second != Survival.Biome.DESERT &&
                            second !=
                            Survival.Biome.VOLCANO &&
                            second !=
                            Survival.Biome.GLACIER &&
                            second !=
                            Survival.Biome.CANYON &&
                            second !=
                            Survival.Biome.STONE_FOREST &&
                            second != Survival.Biome.REEF &&
                            second !=
                            Survival.Biome.BADLANDS &&
                            second != Survival.Biome.GOBI &&
                            second !=
                            Survival.Biome.SALT_FLAT &&
                            second !=
                            Survival.Biome.BLACK_SAND &&
                            second != biome
                    if (plantable && Nature18.shouldMix(
                            top.margin,
                            hash2(gx * 53 + 19, gz * 53 + 29)
                        )
                    ) {
                        second
                    } else {
                        biome
                    }
                } else {
                    biome
                }
                if (generatorVersion >= 28) {
                    val slope28 = maxOf(
                        abs(hEast - hi),
                        abs(hSouth - hi)
                    )
                    val sunlit28 = Nature19.sunlit(
                        hi - hEast,
                        hi - hSouth
                    )
                    val moist28 = Nature19.adjustedMoisture(
                        Nature18.moisture(
                            humidityGrid[cell],
                            riverGrid[cell], hi, SEA
                        ),
                        sunlit28
                    )
                    plantFamilyTree(
                        data, baseX, baseZ, gx, hi + 1, gz,
                        plantBiome, moist28, sunlit28, slope28,
                        intArrayOf(
                            hEast,
                            hWest,
                            hSouth,
                            hNorth
                        )
                    )
                } else when (plantBiome) {
                    Survival.Biome.RAINFOREST ->
                        plantRainTree(data, baseX, baseZ, gx, hi + 1, gz)
                    Survival.Biome.CHERRY -> plantTree(
                        data, baseX, baseZ, gx, hi + 1, gz,
                        leafOverride = Blocks.CHERRY_LEAVES
                    )
                    Survival.Biome.MAPLE -> plantTree(
                        data, baseX, baseZ, gx, hi + 1, gz,
                        leafOverride = Blocks.MAPLE_LEAVES
                    )
                    Survival.Biome.MUSHROOM_ISLE ->
                        plantMushroom(data, baseX, baseZ, gx, hi + 1, gz)
                    Survival.Biome.OAK_FOREST -> plantTree(
                        data, baseX, baseZ, gx, hi + 1, gz,
                        leafOverride = Blocks.LEAVES_DARK
                    )
                    Survival.Biome.SAVANNA -> plantTree(
                        data, baseX, baseZ, gx, hi + 1, gz,
                        leafOverride = Blocks.LEAVES_LIGHT
                    )
                    else -> plantTree(
                        data, baseX, baseZ, gx, hi + 1, gz,
                        pine = plantBiome ==
                            Survival.Biome.SNOW ||
                            plantBiome ==
                            Survival.Biome.CONIFER_FOREST ||
                            plantBiome ==
                            Survival.Biome.TUNDRA,
                        jungle = plantBiome ==
                            Survival.Biome.JUNGLE
                    )
                }
            }
        }
        // Giant trees (v1.3.0): rare in normal worlds, bigger and more
        // common when exaggerated. Plains/jungle only, never at spawn.
        // v41 (v6.144.0): every forest biome grows its
        // own giant species, denser; old saves frozen.
        if (generatorVersion >= 2) {
            val giantDensity = GiantTree.density(
                exaggerated, generatorVersion >= 41
            )
            val giantCut = hashRawCutoffAbove(giantDensity)
            for (gz in baseZ - 6 until baseZ + CHUNK + 6) {
                for (gx in baseX - 6 until baseX + CHUNK + 6) {
                    if (hash2Raw(gx * 41 + 13, gz * 41 + 29) >
                        giantCut
                    ) {
                        continue
                    }
                    // Outside the sampling grid (v1.33.0
                    // margin 4): hash survivors compute the
                    // exact same height/biome directly.
                    val inGrid = gx >= baseX - margin &&
                        gx < baseX + CHUNK + margin &&
                        gz >= baseZ - margin &&
                        gz < baseZ + CHUNK + margin
                    val hi = if (inGrid) {
                        gridHeight(gx, gz)
                    } else {
                        terrainHeightRaw(gx, gz)
                    }
                    if (hi <= SEA + 1 || hi >= treeTop) continue
                    val biome = if (inGrid) {
                        gridBiome(gx, gz)
                    } else {
                        // Height already known (v1.58.0):
                        // biomeAt recomputed the whole height
                        // formula for these candidates.
                        biomeAtHeight(gx, gz, hi + yOffset)
                    }
                    val species = if (
                        generatorVersion >= 41
                    ) {
                        GiantTree.species(biome, generatorVersion >= 65)
                    } else if (
                        biome == Survival.Biome.PLAINS ||
                        biome == Survival.Biome.JUNGLE ||
                        biome == Survival.Biome.RAINFOREST
                    ) {
                        intArrayOf(Blocks.LEAVES, Blocks.LOG)
                    } else {
                        null
                    }
                    if (species == null) continue
                    if (abs(gx - spawn[0]) < 8 && abs(gz - spawn[2]) < 8) {
                        continue
                    }
                    plantGiantTree(
                        data, baseX, baseZ, gx, hi + 1, gz,
                        species[0], species[1]
                    )
                }
            }
        }
        val sampler = GridSampler(baseX, baseZ, scratch, hasEco)
        if (generatorVersion >= 4) {
            stampDecorations(data, baseX, baseZ, sampler, spawn)
        }
        stampEco(data, baseX, baseZ, sampler, spawn)
        if (generatorVersion >= 28) {
            stampEcology28(data, baseX, baseZ, sampler, spawn)
        }
        stampWaterfalls(data, baseX, baseZ)
        // Real-Earth worlds are nature only (v6.8.0):
        // no villages, mansions, pattern or towers.
        if (!isEarth) {
            stampVillages(data, baseX, baseZ)
        }
        if (generatorVersion >= 14 && !isEarth) {
            stampMansions(data, baseX, baseZ)
            stampGiantPattern(data, baseX, baseZ)
        }
        if (generatorVersion >= 16 && !isEarth) {
            stampWatchtowers(data, baseX, baseZ)
        }
        if (generatorVersion >= 40 && !isEarth) {
            stampSkyIslands(data, baseX, baseZ)
        }
        if (generatorVersion >= 42 && !isEarth) {
            stampSurfaceAttach(data, baseX, baseZ)
        }
        if (generatorVersion >= 43 && !isEarth) {
            stampTreehouses(data, baseX, baseZ)
        }
        if (generatorVersion >= 17 && yOffset == 0 && !isEarth) {
            // Legacy-depth v17 worlds stamp here; deep
            // worlds stamp after the deep fill below so
            // the strata never overwrite the sites.
            stampExpeditionSites(data, baseX, baseZ)
        }
        if (yOffset > 0) {
            // Deep underground (v1.75.0): the whole surface
            // column above was generated in legacy
            // coordinates, bit-identical to generator v11;
            // shift it up and fill the strata below. The
            // legacy bedrock row becomes plain stone so no
            // bedrock sheet floats mid-world.
            data.shiftUp(yOffset)
            for (lz in 0 until CHUNK) {
                for (lx in 0 until CHUNK) {
                    if (data.getLocal(lx, yOffset, lz) ==
                        Blocks.BEDROCK
                    ) {
                        data.setLocal(
                            lx, yOffset, lz, Blocks.STONE
                        )
                    }
                }
            }
            fillDeepUnderground(data, baseX, baseZ, scratch)
            if (generatorVersion >= 17 && !isEarth) {
                stampExpeditionSites(data, baseX, baseZ)
            }
        }
        return data
    }

    /**
     * Fill the deep strata below the shifted surface column
     * (v1.75.0): y=0 bedrock, patchy bedrock at y=1, then
     * the four [Underground] layers up to the legacy column
     * base. Budget shape: strata go in as whole-column
     * fills, ores are one hash per cell with sparse writes,
     * caves evaluate one noise per 2x2x2 block (an eighth
     * of the per-cell cost), stalactites scan only the
     * carved-cell list. All of it runs on generation
     * workers inside the existing time-sliced pipeline.
     */
    private fun fillDeepUnderground(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        scratch: GenScratch
    ) {
        val depth = seaLevel
        val top = yOffset - 1
        if (top < 1) return
        val layers = Underground.layers(depth, generatorVersion)
        // Per-y layer table (v1.94.0): the ore loop
        // below runs per cell (depth 128: about
        // 28.7k cells a chunk) and re-derived the
        // layer -- three divisions in layerIndex,
        // a list read, four cumulative-threshold
        // additions -- for every cell, though the
        // answer depends only on y. Precompute the
        // layer index and the exact cumulative
        // thresholds once per y into the scratch;
        // the cave loop reads the same table.
        // Threshold sums keep the old left-to-right
        // float additions, so every comparison is
        // bit-identical.
        val layerByY = scratch.deepLayerByY
        val cum = scratch.deepCum
        val rawCut = scratch.deepRawCut
        val flagsByY = scratch.deepFlagsByY
        val caveBaseByY = scratch.deepCaveBaseByY
        // Constant fleck cutoffs once (v1.96.0): the
        // per-y table recomputed both, correction
        // loops included, for every row.
        val cut82 = hashRawCutoffAbove(0.82f)
        val cut86 = hashRawCutoffAbove(0.86f)
        for (y in 0..top) {
            val li = Underground.layerIndex(depth, y)
            layerByY[y] = li
            val layer = layers[li]
            // Cumulative ore thresholds (v6.3.0):
            // rarest first -- yao diamond, jade,
            // starlight, azure, copper, then the
            // old crystal/ember/gold/iron/coal
            // order. Pre-v35 layers have zero new
            // chances, so old worlds are unchanged.
            val at = y * 9
            cum[at] = layer.yaoDiamond
            cum[at + 1] = cum[at] + layer.jade
            cum[at + 2] = cum[at + 1] + layer.starlight
            cum[at + 3] = cum[at + 2] + layer.azure
            cum[at + 4] = cum[at + 3] + layer.copper
            cum[at + 5] = cum[at + 4] + layer.crystal
            cum[at + 6] = cum[at + 5] + layer.ember
            cum[at + 7] = cum[at + 6] + layer.gold
            cum[at + 8] = cum[at + 7] + layer.iron
            // Integer cutoffs for the same thresholds
            // (v1.95.0): the ore loop compares the
            // raw 24-bit hash against these instead
            // of converting and dividing per cell.
            // The coal bound keeps the old sum order
            // (iron cumulative plus coal).
            val cutAt = y * 12
            for (k in 0..8) {
                rawCut[cutAt + k] =
                    hashRawCutoffBelow(cum[at + k])
            }
            rawCut[cutAt + 9] = hashRawCutoffBelow(
                cum[at + 8] + layer.coal
            )
            rawCut[cutAt + 10] = cut82
            rawCut[cutAt + 11] = cut86
            // Layer flags + cave threshold per y
            // (v1.96.0): the ore loop compared the
            // layer name string and read the list
            // entry for every cell.
            flagsByY[y] =
                (if (layer.lava) 1 else 0) or
                    (if (layer.name == "深层矿层") 2 else 0) or
                    (if (layer.stalactite) 4 else 0)
            caveBaseByY[y] = layer.caveThreshold
        }
        // Strata fills + bedrock floor. Base block
        // per layer once (v1.96.0), not per column.
        val layerBases = IntArray(layers.size) { li ->
            val layer = layers[li]
            when {
                layer.lava -> Blocks.BASALT
                layer.name == "深层矿层" -> Blocks.BASALT
                else -> Blocks.STONE
            }
        }
        val bedrockCut = hashRawCutoffBelow(0.35f)
        for (lz in 0 until CHUNK) {
            for (lx in 0 until CHUNK) {
                data.setLocal(lx, 0, lz, Blocks.BEDROCK)
                // Layer fill scan hoist (v6.288.0):
                // count once, no indices range.
                val layerCount = layers.size
                var li = -1
                while (++li < layerCount) {
                    val layer = layers[li]
                    val from = maxOf(1, layer.fromY)
                    val to = minOf(top, layer.toY)
                    if (from > to) continue
                    data.fillColumn(
                        lx, lz, from, to, layerBases[li]
                    )
                }
                // Patchy bedrock at y=1: diggable around,
                // never a sealed sheet.
                val x = baseX + lx
                val z = baseZ + lz
                if (hash2Raw(x * 61 + 7, z * 61 + 13) <=
                    bedrockCut
                ) {
                    data.setLocal(lx, 1, lz, Blocks.BEDROCK)
                }
            }
        }
        // Ores + ember rock flecks: one hash per cell,
        // writes only where an ore lands.
        // Layer segments (v2.2.0): flags and the five
        // ore cutoffs depend only on the layer, so
        // they are constant across each layer's y
        // range, yet every cell (about 28.4k a chunk
        // at depth 128) read flagsByY[y] and the
        // coal bound from the tables, and the fleck
        // bounds rawCut[+5/+6] are the same cut82 /
        // cut86 constants in every row. Segment
        // bounds are the layer tops layerIndex uses;
        // each segment loads its flags/cutoffs once
        // per column into locals and the flecks
        // compare the constants directly. Same
        // values, same order, same writes.
        val segEnds = intArrayOf(
            minOf(top, Underground.lavaTop(depth)),
            minOf(top, Underground.deepTop(depth)),
            minOf(top, Underground.cavernTop(depth)),
            top
        )
        for (lz in 0 until CHUNK) {
            for (lx in 0 until CHUNK) {
                val x = baseX + lx
                val z = baseZ + lz
                val hashBase = hash3ColumnBase(x, z)
                var segStart = 2
                for (segEnd in segEnds) {
                    if (segStart > segEnd) {
                        segStart = maxOf(segStart, segEnd + 1)
                        continue
                    }
                    val cutAt = segStart * 12
                    val flags = flagsByY[segStart]
                    val cut0 = rawCut[cutAt]
                    val cut1 = rawCut[cutAt + 1]
                    val cut2 = rawCut[cutAt + 2]
                    val cut3 = rawCut[cutAt + 3]
                    val cut4 = rawCut[cutAt + 4]
                    val cut5 = rawCut[cutAt + 5]
                    val cut6 = rawCut[cutAt + 6]
                    val cut7 = rawCut[cutAt + 7]
                    val cut8 = rawCut[cutAt + 8]
                    val cut9 = rawCut[cutAt + 9]
                    for (y in segStart..segEnd) {
                        // Raw integer compare (v1.95.0):
                        // same decisions as the old float
                        // quotient against the cumulative
                        // thresholds, no division per cell.
                        // Widest gate first (v1.99.0): the
                        // coal bound is the widest ore
                        // cutoff (cumulative chance at most
                        // about 0.043), so about 96% of
                        // cells paid five table reads and
                        // compares only to reach the fleck
                        // checks. Cutoffs are monotone
                        // (cumulative thresholds), so past
                        // the coal bound only the fleck
                        // branches could ever match, in
                        // their old order; inside the gate
                        // the ore order is the old one.
                        val r = hash3RawFromBase(hashBase, y)
                        val ore = if (r <= cut9) {
                            when {
                                r <= cut0 ->
                                    Blocks.YAO_DIAMOND_ORE
                                r <= cut1 -> Blocks.JADE_ORE
                                r <= cut2 ->
                                    Blocks.STARLIGHT_ORE
                                r <= cut3 -> Blocks.AZURE_ORE
                                r <= cut4 -> Blocks.COPPER_ORE
                                r <= cut5 -> Blocks.CRYSTAL
                                r <= cut6 -> Blocks.EMBER_ORE
                                r <= cut7 -> Blocks.GOLD
                                r <= cut8 -> Blocks.IRON_ORE
                                else -> Blocks.COAL
                            }
                        } else {
                            when {
                                flags and 1 != 0 &&
                                    r > cut82 ->
                                    Blocks.EMBER_ROCK
                                flags and 2 != 0 &&
                                    r > cut86 ->
                                    Blocks.STONE
                                else -> -1
                            }
                        }
                        if (ore >= 0) {
                            data.setLocal(lx, y, lz, ore)
                        }
                    }
                    segStart = segEnd + 1
                }
            }
        }
        // Caves: one noise per 2x2x2 block. The district
        // term keeps big caverns under mountain/canyon
        // country, with a floor everywhere so deep mining
        // always finds cave systems.
        scratch.caveCellCount = 0
        // District per 2x2 column pair, once (v1.75.0):
        // caveDistrict runs two mask noises and the cave
        // loop would otherwise pay it per height block.
        // From the sampling grids (v1.94.0): this fill
        // only runs for v12+ worlds, where the grids
        // hold the exact mountain-mask and ecosystem
        // floats caveDistrict would recompute (128
        // noises and 64 spawn-distance roots a chunk),
        // and the district array is scratch now, not a
        // per-chunk allocation.
        val districts = scratch.deepDistricts
        val gridSize = CHUNK + GEN_MARGIN * 2
        // District cursor (v1.99.0): row-major
        // order is the old (bz / 2) * 8 + bx / 2
        // sequence without the divisions.
        var districtAt = 0
        for (bz in 0 until CHUNK step 2) {
            for (bx in 0 until CHUNK step 2) {
                val cell = (bz + GEN_MARGIN) * gridSize +
                    (bx + GEN_MARGIN)
                districts[districtAt++] =
                    caveDistrictFrom(
                        scratch.mountainGrid[cell],
                        scratch.eco2Grid[cell]
                    )
            }
        }
        // Lava-pool ceiling once (v1.96.0): the
        // carved-cell fill re-derived it per cell.
        val lavaPoolTop = Underground.lavaTop(depth) / 2 + 1
        var by = 2
        while (by <= top) {
            // Layer terms per height block (v1.96.0):
            // flags, cave base and the four by
            // products are constant across the 64
            // column pairs; expressions unchanged.
            val flags = flagsByY[by]
            val caveBase = caveBaseByY[by]
            val byA = by * 0.185f
            val byB = by * 0.115f
            val byC = by * 0.13f
            val byD = by * 0.09f
            for (bz in 0 until CHUNK step 2) {
                // District row cursor (v1.99.0):
                // same slots as (bz / 2) * 8 + bx / 2.
                var districtAt = (bz / 2) * 8
                for (bx in 0 until CHUNK step 2) {
                    val gx = baseX + bx
                    val gz = baseZ + bz
                    val district =
                        districts[districtAt++]
                    val threshold = caveBase -
                        0.04f * district
                    val carved = valueNoiseAbove(
                        gx * 0.055f + byA,
                        gz * 0.055f - byB,
                        threshold
                    ) || (flags and 1 != 0 &&
                        valueNoiseAbove(
                            gx * 0.04f - byC,
                            gz * 0.04f + byD,
                            threshold + 0.03f
                        ))
                    if (!carved) continue
                    for (dy in 0..1) {
                        val y = by + dy
                        if (y > top) continue
                        for (dz in 0..1) {
                            for (dx in 0..1) {
                                val lx = bx + dx
                                val lz = bz + dz
                                if (data.getLocal(lx, y, lz) ==
                                    Blocks.BEDROCK
                                ) {
                                    continue
                                }
                                // Lava lakes pool in the
                                // lower half of lava-layer
                                // caverns.
                                val fill = if (
                                    flags and 1 != 0 &&
                                    y <= lavaPoolTop
                                ) {
                                    Blocks.LAVA
                                } else {
                                    Blocks.AIR
                                }
                                data.setLocal(lx, y, lz, fill)
                                if (fill == Blocks.AIR &&
                                    flags and 4 != 0
                                ) {
                                    if (scratch.caveCellCount ==
                                        scratch.caveCells.size
                                    ) {
                                        scratch.caveCells =
                                            scratch.caveCells
                                                .copyOf(
                                                    scratch
                                                        .caveCells
                                                        .size * 2
                                                )
                                    }
                                    scratch.caveCells[
                                        scratch.caveCellCount++
                                    ] = (y shl 8) or
                                        (lz shl 4) or lx
                                }
                            }
                        }
                    }
                }
            }
            by += 2
        }
        // Stalactite cones from cavern roofs (deep layers).
        for (ci in 0 until scratch.caveCellCount) {
            val packed = scratch.caveCells[ci]
            val lx = packed and 15
            val lz = (packed shr 4) and 15
            val y = packed shr 8
            val x = baseX + lx
            val z = baseZ + lz
            if (data.getLocal(lx, y, lz) != Blocks.AIR) {
                continue
            }
            val ceiling = data.getLocal(lx, y + 1, lz)
            if (ceiling != Blocks.STONE &&
                ceiling != Blocks.BASALT
            ) {
                continue
            }
            if (generatorVersion >= 15 &&
                hash3(x * 5 + 2, y, z * 5 + 9) >
                (if (generatorVersion >= 35) 0.98f else 0.90f)
            ) {
                data.setLocal(lx, y, lz, Blocks.CRYSTAL)
                if (hash3(x, y * 5, z) >
                    (if (generatorVersion >= 35) 0.80f else 0.55f) &&
                    data.getLocal(lx, y - 1, lz) == Blocks.AIR
                ) {
                    data.setLocal(lx, y - 1, lz, Blocks.CRYSTAL)
                }
            } else if (
                hash3(x * 3 + 1, y, z * 3 + 7) > 0.72f
            ) {
                data.setLocal(lx, y, lz, Blocks.STALACTITE)
                if (hash3(x, y * 3, z) > 0.6f &&
                    data.getLocal(lx, y - 1, lz) ==
                    Blocks.AIR
                ) {
                    data.setLocal(
                        lx, y - 1, lz, Blocks.STALACTITE
                    )
                }
            }
        }
    }

    /**
     * Biome decorations (v1.13.0, generator v4): undergrowth, fallen
     * logs, boulders, dead stumps and ice spikes so forests, snow
     * mountains, plains and deserts are not empty sheets. Seed-hash
     * deterministic, origin margin matches trees so border-crossing
     * pieces agree from both sides, density is budgeted (~1-2% of
     * columns) so meshing cost stays flat.
     */
    private fun stampDecorations(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        sampler: GridSampler,
        spawn: IntArray
    ) {
        fun put(px: Int, py: Int, pz: Int, b: Int) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 0 || py >= HEIGHT) return
            val i = (py * CHUNK + lz) * CHUNK + lx
            if (data[i] == Blocks.AIR) data[i] = b
        }
        // Snow line once per chunk (v1.62.0): every
        // survivor branch below compared against it.
        val snowLineLocal = snowLine()
        // Integer early-reject cutoffs (v1.97.0):
        // roll < 0.972 / roll2 <= 0.90 decided on
        // the raw hash, survivors convert back.
        val rollCut = hashRawCutoffBelow(0.972f)
        val roll2Cut = hashRawCutoffAbove(0.90f)
        for (gz in baseZ - 3 until baseZ + CHUNK + 3) {
            for (gx in baseX - 3 until baseX + CHUNK + 3) {
                // Hash early-reject (v1.45.0): every branch
                // below needs roll >= 0.972 or roll2 > 0.90
                // (the loosest thresholds are the flower band
                // and rainforest undergrowth), so ~87% of
                // origins skip the biome decision and slope
                // reads entirely. Same branches, same values.
                val rollRaw = hash2Raw(gx * 53 + 19, gz * 53 + 23)
                // Independent roll for v5 ecology so v4 decoration
                // distribution in older worlds is untouched.
                // Every roll2 branch is v5+ gated (v1.58.0), so
                // v4 worlds skip the second hash; the early
                // reject below reads the same either way.
                val roll2Raw = if (generatorVersion >= 5) {
                    hash2Raw(gx * 61 + 7, gz * 61 + 13)
                } else {
                    0
                }
                if (rollRaw <= rollCut &&
                    roll2Raw <= roll2Cut
                ) {
                    continue
                }
                val roll = hashRawToFloat(rollRaw)
                val roll2 = if (generatorVersion >= 5) {
                    hashRawToFloat(roll2Raw)
                } else {
                    0f
                }
                val hi = sampler.height(gx, gz)
                if (hi <= SEA + 1) continue
                if (abs(gx - spawn[0]) < 3 && abs(gz - spawn[2]) < 3) continue
                val biome = sampler.biome(gx, gz)
                val v5 = generatorVersion >= 5
                // Slope is only read by the flower/gravel
                // bands (v1.58.0): the roll bands below and
                // the v5 roll2 flower-patch band. Other
                // survivors skip the neighbour height reads.
                val slope = if (
                    (roll >= 0.972f && roll <= 0.9885f) ||
                    (roll2 >= 0.958f && roll2 <= 0.982f)
                ) {
                    maxOf(
                        abs(sampler.height(gx + 1, gz) - hi),
                        abs(sampler.height(gx, gz + 1) - hi)
                    )
                } else {
                    0
                }
                when {
                    // Rainforest undergrowth (v8): big leaves, rain
                    // flowers and hanging vines on the ground layer.
                    generatorVersion >= 8 &&
                        biome == Survival.Biome.RAINFOREST &&
                        hi < snowLineLocal - 4 && roll2 > 0.90f -> {
                        put(
                            gx, hi + 1, gz,
                            when {
                                roll2 > 0.975f -> Blocks.RAIN_FLOWER
                                roll2 > 0.94f -> Blocks.BIG_LEAF
                                else -> Blocks.LEAVES_DARK
                            }
                        )
                    }
                    // Mushrooms under trees (v5): jungle richer.
                    v5 && (biome == Survival.Biome.PLAINS ||
                        biome == Survival.Biome.JUNGLE) &&
                        hi < snowLineLocal - 4 &&
                        roll2 > if (biome == Survival.Biome.JUNGLE) {
                            0.982f
                        } else {
                            0.991f
                        } -> {
                        put(
                            gx, hi + 1, gz,
                            if (hash2(gx * 3, gz * 3) < 0.55f) {
                                Blocks.MUSHROOM_RED
                            } else {
                                Blocks.MUSHROOM_BROWN
                            }
                        )
                        if (roll2 > 0.996f &&
                            sampler.biome(gx + 1, gz) == biome
                        ) {
                            put(gx + 1, hi + 1, gz, Blocks.MUSHROOM_BROWN)
                        }
                    }
                    // Yellow / blue flower patches (v5).
                    v5 && biome == Survival.Biome.PLAINS &&
                        hi < snowLineLocal - 4 && slope <= 2 &&
                        (roll2 >= 0.958f && roll2 <= 0.982f) -> {
                        put(
                            gx, hi + 1, gz,
                            if (roll2 > 0.971f) {
                                Blocks.FLOWER_YELLOW
                            } else {
                                Blocks.FLOWER_BLUE
                            }
                        )
                        if (roll2 > 0.977f) {
                            put(gx + 1, hi + 1, gz, Blocks.FLOWER_YELLOW)
                        }
                    }
                    // Dead bushes in the desert (v5).
                    v5 && biome == Survival.Biome.DESERT &&
                        (roll2 >= 0.976f && roll2 <= 0.992f) -> {
                        put(gx, hi + 1, gz, Blocks.DEAD_BUSH)
                    }
                    // Extra jungle undergrowth (v5 density bump).
                    v5 && biome == Survival.Biome.JUNGLE &&
                        hi < snowLineLocal - 4 && (roll2 >= 0.930f && roll2 <= 0.958f) -> {
                        put(gx, hi + 1, gz, Blocks.LEAVES_DARK)
                    }
                    // Boulders on slopes / snow country / plains.
                    roll > 0.9982f && biome != Survival.Biome.JUNGLE -> {
                        val rock = if (biome == Survival.Biome.DESERT) {
                            Blocks.SANDSTONE
                        } else {
                            Blocks.STONE
                        }
                        put(gx, hi + 1, gz, rock)
                        put(gx + 1, hi + 1, gz, Blocks.GRAVEL)
                        if (v5) put(gx, hi + 1, gz + 1, Blocks.GRAVEL)
                        if (roll > 0.9993f) put(gx, hi + 2, gz, Blocks.GRAVEL)
                    }
                    // Ice spikes in cold country.
                    biome == Survival.Biome.SNOW && roll > 0.9965f -> {
                        put(gx, hi + 1, gz, Blocks.ICE)
                        if (roll > 0.9985f) put(gx, hi + 2, gz, Blocks.ICE)
                        // Spike clusters instead of lone spikes (v5).
                        if (v5 && roll > 0.9978f) {
                            put(gx + 1, hi + 1, gz, Blocks.ICE)
                            put(gx, hi + 1, gz + 1, Blocks.SNOW)
                        }
                    }
                    // Desert dead stump + dry bush (fence post reads
                    // as a withered shrub at this scale).
                    biome == Survival.Biome.DESERT && roll > 0.9955f -> {
                        put(gx, hi + 1, gz, Blocks.LOG)
                        if (roll > 0.998f) put(gx, hi + 2, gz, Blocks.FENCE)
                        if (v5 && roll > 0.997f) {
                            put(gx + 1, hi + 1, gz, Blocks.DEAD_BUSH)
                        }
                    }
                    // Forest undergrowth bush.
                    (biome == Survival.Biome.PLAINS ||
                        biome == Survival.Biome.JUNGLE) &&
                        hi < snowLineLocal - 4 && roll > 0.991f -> {
                        put(gx, hi + 1, gz, Blocks.LEAVES)
                        if (roll > 0.997f) {
                            put(gx + 1, hi + 1, gz, Blocks.BERRY_BUSH)
                        }
                    }
                    // Fallen log, 3 long, direction by hash.
                    (biome == Survival.Biome.PLAINS ||
                        biome == Survival.Biome.JUNGLE) &&
                        hi < snowLineLocal - 4 && (roll >= 0.9885f && roll <= 0.991f) -> {
                        val alongX = hash2(gx * 7, gz * 7) > 0.5f
                        for (i in 0..2) {
                            put(
                                gx + if (alongX) i else 0, hi + 1,
                                gz + if (alongX) 0 else i, Blocks.LOG
                            )
                        }
                    }
                    // Flowers and grass tufts: sparse ground cover.
                    (biome == Survival.Biome.PLAINS ||
                        biome == Survival.Biome.JUNGLE) &&
                        hi < snowLineLocal - 4 && slope <= 2 &&
                        (roll >= 0.972f && roll <= 0.984f) -> {
                        put(
                            gx, hi + 1, gz,
                            if (roll > 0.979f) Blocks.FLOWER
                            else Blocks.GRASS_TUFT
                        )
                    }
                    // Scattered gravel patch on gentle ground.
                    slope <= 2 && (roll >= 0.984f && roll <= 0.9885f) &&
                        biome == Survival.Biome.PLAINS -> {
                        put(gx, hi + 1, gz, Blocks.GRAVEL)
                    }
                }
            }
        }
        stampReeds(data, baseX, baseZ, sampler)
    }

    /** Reeds on river/lake banks (v5), stamped by stampDecorations. */
    private fun stampReeds(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        sampler: GridSampler
    ) {
        if (generatorVersion < 5) return
        val reedCut = hashRawCutoffBelow(0.72f)
        for (lz in 0 until CHUNK) {
            for (lx in 0 until CHUNK) {
                val x = baseX + lx
                val z = baseZ + lz
                val hi = sampler.height(x, z)
                // Bank column just above the waterline, beside a river
                // channel or a lake/sea shore (neighbour below SEA).
                if ((hi < SEA || hi > SEA + 2)) continue
                // Hash before biome/water reads (v1.45.0):
                // most bank columns fail the roll, and the
                // outcome is the same conjunction either way.
                if (hash2Raw(x * 67 + 11, z * 67 + 5) <=
                    reedCut
                ) {
                    continue
                }
                val biome = sampler.biome(x, z)
                if (biome == Survival.Biome.DESERT ||
                    biome == Survival.Biome.SNOW
                ) continue
                val nearWater = sampler.river(x, z) > 0.10f ||
                    sampler.height(x + 1, z) < SEA ||
                    sampler.height(x - 1, z) < SEA ||
                    sampler.height(x, z + 1) < SEA ||
                    sampler.height(x, z - 1) < SEA
                if (!nearWater) continue
                val i = ((hi + 1) * CHUNK + lz) * CHUNK + lx
                if (data[i] == Blocks.AIR) data[i] = Blocks.REED
            }
        }
    }

    // ---- villages (v1.7.0) ---------------------------------------------
    // One candidate village per 160x160 region, decided by seed hash.
    // Houses stamp block-by-block into whichever chunk is generating, so
    // structures crossing chunk borders are identical from either side.
    // Player edits overlay on top at install time and always win.

    // Village centre/house caches (v1.37.0), same bounded shape
    // as the waterfall cache: a centre costs five terrainHeight
    // calls plus riverMask and was recomputed per generated
    // chunk, per structure-light scan, per villager scan and per
    // map marker pass. Values are seed-determined and callers
    // treat the returned arrays/lists as read-only (audited).
    private val villageCenterCache = HashMap<Long, IntArray>()
    private val villageHousesCache = HashMap<Long, List<IntArray>>()

    /** Trim half a bounded cache instead of clearing it
     *  wholesale (v1.76.0); caller holds the cache lock.
     *  Which half goes is arbitrary — values are pure
     *  functions of the seed and recompute identically. */
    private fun <V> trimCacheHalf(cache: HashMap<Long, V>) {
        var drop = ChunkPipeline.cacheTrimCount(cache.size)
        if (drop <= 0) return
        val it = cache.keys.iterator()
        while (drop > 0 && it.hasNext()) {
            it.next(); it.remove(); drop--
        }
    }

    /** Village centre for a region, or null when the region has none. */
    private fun villageCenterRaw(rx: Int, rz: Int): IntArray? {
        if (isDimension) return null
        val key = (rx.toLong() shl 32) or (rz.toLong() and 0xFFFFFFFFL)
        synchronized(villageCenterCache) {
            villageCenterCache[key]?.let {
                return if (it.isEmpty()) null else it
            }
        }
        val found = computeVillageCenter(rx, rz)
        synchronized(villageCenterCache) {
            trimCacheHalf(villageCenterCache)
            villageCenterCache[key] = found ?: IntArray(0)
        }
        return found
    }

    private fun computeVillageCenter(rx: Int, rz: Int): IntArray? {
        if (isDimension) return null
        // v39: village pass rate 55% -> 52.25%
        // (about 5% fewer villages, new saves only).
        val villageGate =
            if (generatorVersion >= 39) 0.5225f else 0.55f
        if (hash2(rx * 17 + 1013, rz * 17 - 733) > villageGate) {
            return null
        }
        val cx = rx * 160 + 36 + (hash2(rx * 31 + 7, rz * 31 + 3) * 88).toInt()
        val cz = rz * 160 + 36 + (hash2(rx * 13 - 5, rz * 13 + 11) * 88).toInt()
        if (abs(cx) < 56 && abs(cz) < 56) return null
        val h = terrainHeightRaw(cx, cz)
        if (h <= SEA + 1 || h >= snowLine() - 4) return null
        if (riverMask(cx, cz) > 0.25f) return null
        val slope = maxOf(
            abs(terrainHeightRaw(cx + 12, cz) - h),
            abs(terrainHeightRaw(cx - 12, cz) - h),
            abs(terrainHeightRaw(cx, cz + 12) - h),
            abs(terrainHeightRaw(cx, cz - 12) - h)
        )
        if (slope > 9) return null
        if (generatorVersion >= 14) {
            // Villages never sit in the carved pattern band
            // or inside a mansion footprint (v1.86.0).
            val pc = patternCenterRaw(
                Math.floorDiv(cx, GiantPattern.REGION),
                Math.floorDiv(cz, GiantPattern.REGION)
            )
            if (GiantPattern.inBandPadded(
                    cx - pc[0], cz - pc[1], 40
                )
            ) {
                return null
            }
            val mansion = mansionNearRaw(cx, cz, 72)
            if (mansion != null) return null
        }
        return intArrayOf(cx, h, cz)
    }

    /** House origins of a village (also where its villagers live). */
    private fun villageHousesRaw(center: IntArray): List<IntArray> {
        val key = (center[0].toLong() shl 32) or
            (center[2].toLong() and 0xFFFFFFFFL)
        synchronized(villageHousesCache) {
            villageHousesCache[key]?.let { return it }
        }
        val found = computeVillageHouses(center)
        synchronized(villageHousesCache) {
            trimCacheHalf(villageHousesCache)
            villageHousesCache[key] = found
        }
        return found
    }

    private fun computeVillageHouses(center: IntArray): List<IntArray> {
        val count = 3 + (hash2(center[0] * 3 + 1, center[2] * 3 - 1) * 3)
            .toInt()
        val houses = ArrayList<IntArray>()
        for (i in 0 until count) {
            val angle = i * 2.39996f +
                hash2(center[0] + i * 7, center[2] - i * 7) * 0.9f
            val radius = 10f + hash2(center[0] - i * 11, center[2] + i * 11) * 6f
            val hx = center[0] + (kotlin.math.cos(angle) * radius).toInt()
            val hz = center[2] + (kotlin.math.sin(angle) * radius).toInt()
            houses.add(intArrayOf(hx, terrainHeightRaw(hx, hz), hz))
        }
        return houses
    }

    /**
     * Village centre in world coordinates (v1.75.0): the
     * cached raw centre shifted by this world's surface
     * offset; generation stamps keep using the raw form.
     */
    fun villageCenter(rx: Int, rz: Int): IntArray? {
        val raw = villageCenterRaw(rx, rz) ?: return null
        if (yOffset == 0) return raw
        return intArrayOf(raw[0], raw[1] + yOffset, raw[2])
    }

    /** House origins in world coordinates (v1.75.0). */
    fun villageHouses(center: IntArray): List<IntArray> {
        // Callers hand back the shifted centre; the cache is
        // keyed by x/z only, so raw lookup is exact.
        val raw = villageHousesRaw(center)
        if (yOffset == 0) return raw
        return raw.map {
            intArrayOf(it[0], it[1] + yOffset, it[2])
        }
    }

    /**
     * Village houses v2 (v1.17.0, generator v6 new saves only; older
     * villages keep their exact shape): three house types with
     * different sizes and roofs, chimney, porch, fenced yard with a
     * lantern, window sills and furniture. Deterministic from the
     * house position, stamped per chunk like the old houses.
     */
    /**
     * True when column (x, z) lands in the chunk at
     * (baseX, baseZ) (v1.56.0): structure stamps run once
     * per neighbouring chunk, and positions outside the
     * chunk had their terrainHeight computed only for
     * put() to discard the write. Guarding the height
     * call with put()'s own column test skips that work;
     * terrainHeight is pure, so stamped cells are
     * unchanged.
     */
    private fun inChunkColumn(
        x: Int, z: Int, baseX: Int, baseZ: Int
    ): Boolean =
        (x >= baseX && x < baseX + CHUNK) &&
            (z >= baseZ && z < baseZ + CHUNK)

    private fun stampHouseV2(
        put: (Int, Int, Int, Int) -> Unit,
        center: IntArray, house: IntArray,
        wall: Int, roof: Int, floor: Int,
        biome: Survival.Biome,
        baseX: Int, baseZ: Int
    ) {
        val hx = house[0]
        val hz = house[2]
        val base = house[1]
        val variant = (hash2(hx * 3 + hz, hz * 5 - hx) * 3f).toInt()
            .coerceIn(0, 2)
        val halfW = if (variant == 1) 3 else 2
        val halfD = 2
        val facing = if (abs(center[0] - hx) >= abs(center[2] - hz)) {
            if (center[0] > hx) 1 else 3
        } else {
            if (center[2] > hz) 0 else 2
        }
        val doorDx = when (facing) { 1 -> halfW; 3 -> -halfW; else -> 0 }
        val doorDz = when (facing) { 0 -> halfD; 2 -> -halfD; else -> 0 }
        // Foundation, floor, cleared volume, walls.
        for (dx in -halfW..halfW) for (dz in -halfD..halfD) {
            val x = hx + dx
            val z = hz + dz
            for (y in base - 2 until base) put(x, y, z, floor)
            put(x, base, z, floor)
            for (y in base + 1..base + 8) put(x, y, z, Blocks.AIR)
            if (abs(dx) == halfW || abs(dz) == halfD) {
                for (y in base + 1..base + 3) put(x, y, z, wall)
            }
        }
        // Corner posts read as timber framing.
        for (dx in listOf(-halfW, halfW)) for (dz in listOf(-halfD, halfD)) {
            for (y in base + 1..base + 3) put(hx + dx, y, hz + dz, Blocks.LOG)
        }
        // Roofs: pyramid / gable / flat with slab trim.
        when (variant) {
            1 -> {
                for (dx in -halfW - 1..halfW + 1) {
                    for (dz in -halfD - 1..halfD + 1) {
                        val lift = (halfD + 1 - abs(dz)).coerceAtLeast(0)
                        put(hx + dx, base + 3 + lift, hz + dz, roof)
                    }
                }
            }
            2 -> {
                for (dx in -halfW - 1..halfW + 1) {
                    for (dz in -halfD - 1..halfD + 1) {
                        put(hx + dx, base + 4, hz + dz, roof)
                    }
                }
                for (dx in -halfW..halfW) {
                    put(hx + dx, base + 5, hz - halfD, Blocks.SLAB)
                    put(hx + dx, base + 5, hz + halfD, Blocks.SLAB)
                }
            }
            else -> {
                for (dx in -halfW - 1..halfW + 1) {
                    for (dz in -halfD - 1..halfD + 1) {
                        val ring = maxOf(abs(dx), abs(dz))
                        put(
                            hx + dx, base + 4 + (halfW + 1 - ring),
                            hz + dz, roof
                        )
                    }
                }
            }
        }
        // Chimney with slab cap.
        val chimX = hx + halfW - 1
        val chimZ = hz - halfD + 1
        for (y in base + 3..base + 7) {
            put(chimX, y, chimZ, Blocks.STONE_BRICK)
        }
        put(chimX, base + 8, chimZ, Blocks.SLAB)
        // Windows with sills on every wall except the door cell.
        val windows = listOf(
            -halfW to 0, halfW to 0, 0 to -halfD, 0 to halfD,
            -1 to -halfD, 1 to halfD
        )
        for ((dx, dz) in windows) {
            if (dx == doorDx && dz == doorDz) continue
            put(hx + dx, base + 2, hz + dz, Blocks.GLASS)
            val outX = when {
                dx == -halfW -> -1
                dx == halfW -> 1
                else -> 0
            }
            val outZ = when {
                dz == -halfD -> -1
                dz == halfD -> 1
                else -> 0
            }
            put(
                hx + dx + outX, base + 1, hz + dz + outZ, Blocks.SLAB
            )
        }
        // Two-high door facing the village centre.
        put(
            hx + doorDx, base + 1, hz + doorDz,
            Blocks.doorId(false, false, facing)
        )
        put(
            hx + doorDx, base + 2, hz + doorDz,
            Blocks.doorId(false, true, facing)
        )
        // Porch: posts + slab canopy + lantern beside the door.
        val outDx = when (facing) { 1 -> 1; 3 -> -1; else -> 0 }
        val outDz = when (facing) { 0 -> 1; 2 -> -1; else -> 0 }
        val sideDx = if (outDx == 0) 1 else 0
        val sideDz = if (outDz == 0) 1 else 0
        for (side in listOf(-1, 1)) {
            val px = hx + doorDx + outDx * 2 + sideDx * side
            val pz = hz + doorDz + outDz * 2 + sideDz * side
            if (!inChunkColumn(px, pz, baseX, baseZ)) continue
            val py = terrainHeightRaw(px, pz)
            put(px, py + 1, pz, Blocks.FENCE)
            put(px, py + 2, pz, Blocks.FENCE)
            put(px, base + 3, pz, Blocks.SLAB)
        }
        put(
            hx + doorDx + outDx + sideDx, base + 2,
            hz + doorDz + outDz + sideDz, Blocks.TORCH
        )
        // Fenced yard with a gate gap on the door axis.
        val yardW = halfW + 2
        val yardD = halfD + 2
        for (dx in -yardW..yardW) for (dz in -yardD..yardD) {
            if (abs(dx) != yardW && abs(dz) != yardD) continue
            val x = hx + dx
            val z = hz + dz
            val isGate = (outDx != 0 && dx == outDx * yardW && dz == 0) ||
                (outDz != 0 && dz == outDz * yardD && dx == 0)
            if (isGate) continue
            if (!inChunkColumn(x, z, baseX, baseZ)) continue
            val gy = terrainHeightRaw(x, z)
            if (gy <= SEA) continue
            val corner = abs(dx) == yardW && abs(dz) == yardD
            put(x, gy + 1, z, if (corner) Blocks.LOG else Blocks.FENCE)
            if (corner) put(x, gy + 2, z, Blocks.TORCH)
        }
        // Interior: chest, two-block bed, table, chair, shelf, torch.
        put(hx - halfW + 1, base + 1, hz - halfD + 1, Blocks.CHEST)
        put(
            hx + halfW - 1, base + 1, hz - halfD + 1,
            Blocks.bedFootId(0)
        )
        put(
            hx + halfW - 1, base + 1, hz - halfD + 2,
            Blocks.bedHeadId(0)
        )
        put(hx, base + 1, hz, Blocks.FENCE)
        put(hx, base + 2, hz, Blocks.SLAB)
        put(hx - 1, base + 1, hz + 1, Blocks.STAIRS)
        put(hx - halfW + 1, base + 1, hz + halfD - 1, Blocks.PLANKS)
        put(hx - halfW + 1, base + 2, hz + halfD - 1, Blocks.WOOL)
        put(hx + halfW - 1, base + 1, hz + halfD - 1, Blocks.TORCH)
        // Gravel path from the gate toward the campfire.
        var px = hx + doorDx + outDx * 3
        var pz = hz + doorDz + outDz * 3
        repeat(14) {
            if (abs(px - center[0]) <= 2 &&
                abs(pz - center[2]) <= 2
            ) return@repeat
            if (inChunkColumn(px, pz, baseX, baseZ)) {
                val py = terrainHeightRaw(px, pz)
                if (py > SEA) {
                    put(
                        px, py, pz,
                        if (biome == Survival.Biome.DESERT) {
                            Blocks.SANDSTONE
                        } else {
                            Blocks.GRAVEL
                        }
                    )
                }
            }
            if (abs(center[0] - px) >= abs(center[2] - pz)) {
                px += if (center[0] > px) 1 else -1
            } else {
                pz += if (center[2] > pz) 1 else -1
            }
        }
    }

    // ---- waterfalls (v1.18.0, generator v7, new saves only) -------------
    // At most one waterfall per 128x128 region, seed-hash decided, on a
    // cliff / plateau rim / canyon wall found by a deterministic scan.
    // Stamped block-by-block into whichever chunk is generating, so a
    // fall crossing a chunk border is identical from either side.
    // Player edits overlay at install time and always win: digging the
    // source or the curtain away is permanent, nothing regrows.

    private val waterfallCache = HashMap<Long, IntArray>()

    /**
     * Waterfall site for a 128x128 region as
     * (edgeX, topY, edgeZ, dirX, dirZ, bottomY), or null. The curtain
     * hangs in the column one step along (dirX, dirZ) from the edge;
     * the pool sits at bottomY+1. Null for older generators.
     */
    private fun waterfallSiteRaw(rx: Int, rz: Int): IntArray? {
        if (generatorVersion < 7) return null
        val key = (rx.toLong() shl 32) or (rz.toLong() and 0xFFFFFFFFL)
        synchronized(waterfallCache) {
            waterfallCache[key]?.let {
                return if (it.isEmpty()) null else it
            }
        }
        val found = findWaterfallSite(rx, rz)
        synchronized(waterfallCache) {
            trimCacheHalf(waterfallCache)
            waterfallCache[key] = found ?: IntArray(0)
        }
        return found
    }

    private fun findWaterfallSite(rx: Int, rz: Int): IntArray? {
        // Region look probability (v9 wider/more falls, scaling
        // with exaggeration; older generators keep the old rarity).
        // v9: ~70% of regions look (more falls), exaggerated
        // worlds up to ~84%; older generators keep 48%.
        val skipAbove = if (generatorVersion >= 9) {
            0.70f + 0.07f * ecoEx
        } else {
            0.52f
        }
        if (hash2(rx * 29 + 2713, rz * 29 - 1877) > skipAbove) {
            return null
        }
        val spawn = spawnBlock()
        var best: IntArray? = null
        var bestScore = -1e9f
        val dirs = arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0),
            intArrayOf(0, 1), intArrayOf(0, -1)
        )
        var gz = rz * 128 + 10
        while (gz < rz * 128 + 118) {
            var gx = rx * 128 + 10
            while (gx < rx * 128 + 118) {
                val top = terrainHeightRaw(gx, gz)
                if (top >= SEA + 11 && top <= snowLine() + 26) {
                    val sdx = gx - spawn[0]
                    val sdz = gz - spawn[2]
                    // Cheap integer gate first, village check
                    // once per candidate (v1.56.0): the climate
                    // and river noises ran before the spawn
                    // distance test, and nearVillage re-ran
                    // inside all four direction attempts after
                    // their bottom/behind heights were already
                    // computed. All pure predicates over the
                    // same candidate, so the chosen site is
                    // unchanged.
                    if (sdx * sdx + sdz * sdz > 48 * 48 &&
                        !nearVillage(gx, gz, 28) &&
                        !(temperatureAt(gx, gz) > 0.68f &&
                            humidityAt(gx, gz) <= 0.56f) &&
                        riverMask(gx, gz) < 0.6f
                    ) {
                        for (dir in dirs) {
                            val bottom = terrainHeightRaw(
                                gx + dir[0] * 4, gz + dir[1] * 4
                            )
                            val behind = terrainHeightRaw(
                                gx - dir[0] * 2, gz - dir[1] * 2
                            )
                            val drop = top - bottom
                            if (drop < 8 || behind < top - 3) continue
                            val score = drop -
                                abs(top - (SEA + 22)) * 0.08f +
                                hash2(gx * 7 + dir[0], gz * 7 + dir[1]) * 4f
                            if (score > bestScore) {
                                bestScore = score
                                best = intArrayOf(
                                    gx, top, gz, dir[0], dir[1], bottom
                                )
                            }
                        }
                    }
                }
                gx += 6
            }
            gz += 6
        }
        return best
    }

    /** True when a village centre is within [radius] of (x, z). */
    private fun nearVillage(x: Int, z: Int, radius: Int): Boolean {
        val rx0 = Math.floorDiv(x - radius, 160)
        val rx1 = Math.floorDiv(x + radius, 160)
        val rz0 = Math.floorDiv(z - radius, 160)
        val rz1 = Math.floorDiv(z + radius, 160)
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val center = villageCenterRaw(rx, rz) ?: continue
            val dx = center[0] - x
            val dz = center[2] - z
            if (dx * dx + dz * dz <= radius * radius) return true
        }
        return false
    }

    /** Waterfall site in world coordinates (v1.75.0). */
    fun waterfallSite(rx: Int, rz: Int): IntArray? {
        val raw = waterfallSiteRaw(rx, rz) ?: return null
        if (yOffset == 0) return raw
        val out = raw.copyOf()
        out[1] += yOffset
        out[5] += yOffset
        return out
    }

    /** Waterfall sites whose pool is within [radius] of (x, z). */
    fun waterfallSitesNear(x: Float, z: Float, radius: Float): List<IntArray> {
        if (generatorVersion < 7) return emptyList()
        val out = ArrayList<IntArray>()
        val rx0 = Math.floorDiv((x - radius).toInt(), 128)
        val rx1 = Math.floorDiv((x + radius).toInt(), 128)
        val rz0 = Math.floorDiv((z - radius).toInt(), 128)
        val rz1 = Math.floorDiv((z + radius).toInt(), 128)
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val site = waterfallSite(rx, rz) ?: continue
            val dx = site[0] + site[3] * 2 - x
            val dz = site[2] + site[4] * 2 - z
            if (dx * dx + dz * dz <= radius * radius) out.add(site)
        }
        return out
    }

    private fun stampWaterfalls(data: ChunkColumn, baseX: Int, baseZ: Int) {
        if (generatorVersion < 7) return
        fun put(px: Int, py: Int, pz: Int, b: Int) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 1 || py >= HEIGHT) return
            data[(py * CHUNK + lz) * CHUNK + lx] = b
        }
        val rx0 = Math.floorDiv(baseX - 16, 128)
        val rx1 = Math.floorDiv(baseX + CHUNK + 16, 128)
        val rz0 = Math.floorDiv(baseZ - 16, 128)
        val rz1 = Math.floorDiv(baseZ + CHUNK + 16, 128)
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val site = waterfallSiteRaw(rx, rz) ?: continue
            if (!stampReaches(site[0], site[2], baseX, baseZ, 7)) {
                continue
            }
            val top = site[1]
            val dirX = site[3]
            val dirZ = site[4]
            val bottom = site[5]
            val perpX = dirZ
            val perpZ = dirX
            // Curtain columns (v9: 3-7 wide sheet scaling with
            // exaggeration; older generators 1-3): centre always,
            // sides when the cliff edge continues at similar height.
            val halfWidth = if (generatorVersion >= 9) {
                1 + (ecoEx * 1.4f).toInt()
            } else {
                1
            }
            for (off in -halfWidth..halfWidth) {
                val edgeX = site[0] + perpX * off
                val edgeZ = site[2] + perpZ * off
                val landX = edgeX + dirX
                val landZ = edgeZ + dirZ
                // Column guard (v1.56.0): when the edge,
                // curtain and slot columns all miss this
                // chunk, every write below is discarded;
                // skip their terrainHeight calls too.
                if (!inChunkColumn(edgeX, edgeZ, baseX, baseZ) &&
                    !inChunkColumn(landX, landZ, baseX, baseZ) &&
                    !inChunkColumn(
                        edgeX + dirX * 2, edgeZ + dirZ * 2,
                        baseX, baseZ
                    )
                ) {
                    continue
                }
                val edgeH = terrainHeightRaw(edgeX, edgeZ)
                val landH = terrainHeightRaw(landX, landZ)
                if (off != 0 && (edgeH < top - 4 || edgeH - landH < 5)) {
                    continue
                }
                val sheetTop = min(top, edgeH)
                // Source water replaces the cliff-edge surface block.
                put(edgeX, sheetTop, edgeZ, Blocks.WATER)
                // Carve a slot through the slope so the sheet hangs
                // on a real face instead of floating over a ramp:
                // curtain in the first column, open air behind it.
                val sheetBottom = max(bottom + 2, SEA + 1)
                for (y in sheetBottom..sheetTop) {
                    put(landX, y, landZ, Blocks.WATERFALL)
                }
                val slotX = edgeX + dirX * 2
                val slotZ = edgeZ + dirZ * 2
                val slotH = terrainHeightRaw(slotX, slotZ)
                for (y in max(bottom + 2, SEA + 1)..min(slotH, sheetTop)) {
                    put(slotX, y, slotZ, Blocks.AIR)
                }
            }
            // Plunge pool: gravel floor + one water layer, unless the
            // fall already lands in the sea / a lake.
            if (bottom >= SEA) {
                val poolHalf = halfWidth + 1
                for (along in 2..5) {
                    for (off in -poolHalf..poolHalf) {
                        if (along == 5 && abs(off) == poolHalf) continue
                        val px = site[0] + dirX * along + perpX * off
                        val pz = site[2] + dirZ * along + perpZ * off
                        if (!inChunkColumn(px, pz, baseX, baseZ)) {
                            continue
                        }
                        val ph = terrainHeightRaw(px, pz)
                        if ((ph >= bottom - 2 && ph <= bottom + 2)) {
                            put(px, bottom, pz, Blocks.GRAVEL)
                            put(px, bottom + 1, pz, Blocks.WATER)
                        }
                    }
                }
            }
        }
    }

    /**
     * Door geometry of a village house as
     * (doorX, baseY, doorZ, facing, halfW, halfD), derived with the
     * same rules the house stampers use, so villagers can walk
     * through the real door hole in old and v6 houses alike.
     */
    fun houseDoorInfo(center: IntArray, house: IntArray): IntArray {
        val hx = house[0]
        val hz = house[2]
        val base = house[1]
        val halfW: Int
        val halfD = 2
        if (generatorVersion >= 6) {
            val variant = (hash2(hx * 3 + hz, hz * 5 - hx) * 3f).toInt()
                .coerceIn(0, 2)
            halfW = if (variant == 1) 3 else 2
        } else {
            halfW = 2
        }
        val facing = if (abs(center[0] - hx) >= abs(center[2] - hz)) {
            if (center[0] > hx) 1 else 3
        } else {
            if (center[2] > hz) 0 else 2
        }
        val doorDx = when (facing) { 1 -> halfW; 3 -> -halfW; else -> 0 }
        val doorDz = when (facing) { 0 -> halfD; 2 -> -halfD; else -> 0 }
        return intArrayOf(hx + doorDx, base, hz + doorDz, facing, halfW, halfD)
    }

    /**
     * Village square (v1.36.0, generator v11): gravel plaza around
     * the campfire, a market stall, a well and four lamp posts.
     * Deterministic from the village centre; pieces too close to a
     * house are skipped so nothing presses on a house or its yard.
     * Stamped per chunk like the houses; player edits overlay and
     * always win, so digging a piece away is permanent.
     */
    private fun stampVillageSquare(
        put: (Int, Int, Int, Int) -> Unit,
        center: IntArray, biome: Survival.Biome,
        baseX: Int, baseZ: Int
    ) {
        val cx = center[0]
        val cz = center[2]
        val houses = villageHousesRaw(center)
        fun clearOfHouses(x: Int, z: Int, radius: Int): Boolean {
            for (house in houses) {
                val dx = house[0] - x
                val dz = house[2] - z
                if (dx * dx + dz * dz <= radius * radius) return false
            }
            return true
        }
        fun ground(x: Int, z: Int): Int = terrainHeightRaw(x, z)
        // Plaza: paved disc around the campfire (seats stay).
        val pave = if (biome == Survival.Biome.DESERT) {
            Blocks.SANDSTONE
        } else {
            Blocks.GRAVEL
        }
        for (dx in -3..3) for (dz in -3..3) {
            if (dx * dx + dz * dz > 10) continue
            if (dx == 0 && dz == 0) continue
            val x = cx + dx
            val z = cz + dz
            if (!inChunkColumn(x, z, baseX, baseZ)) continue
            val gy = ground(x, z)
            if (gy > SEA) put(x, gy, z, pave)
        }
        // Market stall at (+5,+5): posts, red carpet canopy,
        // plank counter with berry-bush goods.
        val stallX = cx + 5
        val stallZ = cz + 5
        // Reach guard (v1.56.0): the stall writes a 3x3
        // footprint, so its ground height only matters
        // when that footprint touches this chunk. The
        // height is also computed once, not twice.
        val stallBase = if (
            (stallX >= baseX - 1 && stallX < baseX + CHUNK + 1) &&
            (stallZ >= baseZ - 1 && stallZ < baseZ + CHUNK + 1)
        ) {
            ground(stallX, stallZ)
        } else {
            SEA
        }
        if (clearOfHouses(stallX, stallZ, 6) && stallBase > SEA) {
            val base = stallBase
            for (dx in -1..1) for (dz in -1..1) {
                val x = stallX + dx
                val z = stallZ + dz
                for (y in base - 1..base) put(x, y, z, Blocks.PLANKS)
                for (y in base + 1..base + 4) put(x, y, z, Blocks.AIR)
            }
            for ((dx, dz) in listOf(
                -1 to -1, 1 to -1, -1 to 1, 1 to 1
            )) {
                put(stallX + dx, base + 1, stallZ + dz, Blocks.FENCE)
                put(stallX + dx, base + 2, stallZ + dz, Blocks.FENCE)
            }
            for (dx in -1..1) for (dz in -1..1) {
                put(
                    stallX + dx, base + 3, stallZ + dz,
                    Building.placedId(Items.CARPET_RED, 0)
                )
            }
            // Counter along the centre-facing edge, goods on top.
            for (dx in -1..1) {
                put(stallX + dx, base + 1, stallZ - 1, Blocks.PLANKS)
            }
            put(stallX, base + 2, stallZ - 1, Blocks.BERRY_BUSH)
            put(stallX - 1, base + 1, stallZ, Blocks.LOG)
            put(stallX + 1, base + 1, stallZ, Blocks.WOOL)
        }
        // Well at (-5,-5): stone-brick ring, water, post roof.
        val wellX = cx - 5
        val wellZ = cz - 5
        val wellBase = if (
            (wellX >= baseX - 1 && wellX < baseX + CHUNK + 1) &&
            (wellZ >= baseZ - 1 && wellZ < baseZ + CHUNK + 1)
        ) {
            ground(wellX, wellZ)
        } else {
            SEA
        }
        if (clearOfHouses(wellX, wellZ, 6) && wellBase > SEA) {
            val base = wellBase
            for (dx in -1..1) for (dz in -1..1) {
                val x = wellX + dx
                val z = wellZ + dz
                put(x, base - 1, z, Blocks.STONE_BRICK)
                if (dx == 0 && dz == 0) {
                    put(x, base, z, Blocks.WATER)
                    put(x, base + 1, z, Blocks.AIR)
                } else {
                    put(x, base, z, Blocks.STONE_BRICK)
                    put(x, base + 1, z, Blocks.STONE_BRICK)
                }
                for (y in base + 2..base + 4) put(x, y, z, Blocks.AIR)
            }
            put(wellX - 1, base + 2, wellZ, Blocks.FENCE)
            put(wellX + 1, base + 2, wellZ, Blocks.FENCE)
            for (dx in -1..1) for (dz in -1..1) {
                put(wellX + dx, base + 3, wellZ + dz, Blocks.SLAB)
            }
        }
        // Lamp posts on the other two diagonals + plaza corners:
        // fence post with a lantern that really glows at night.
        for (lamp in villageLampPositions(center)) {
            put(lamp[0], lamp[1] - 2, lamp[2], Blocks.FENCE)
            put(lamp[0], lamp[1] - 1, lamp[2], Blocks.FENCE)
            put(
                lamp[0], lamp[1], lamp[2],
                Building.placedId(Items.LANTERN, 0)
            )
        }
    }

    /**
     * Lantern cells of a v11 village square's lamp posts as
     * (x, y, z), same house-clearance and ground rules the stamp
     * uses (v1.37.0). Shared by the stamp and structureLights:
     * before this the square lamps only had an emissive face and
     * never lit the plaza around them. Empty before v11.
     */
    fun villageLampPositions(center: IntArray): List<IntArray> {
        if (generatorVersion < 11 || isDimension) return emptyList()
        val houses = villageHousesRaw(center)
        val out = ArrayList<IntArray>()
        for ((dx, dz) in listOf(5 to -5, -5 to 5, 4 to 0, 0 to -4)) {
            val x = center[0] + dx
            val z = center[2] + dz
            var clear = true
            for (house in houses) {
                val hx = house[0] - x
                val hz = house[2] - z
                if (hx * hx + hz * hz <= 25) {
                    clear = false
                    break
                }
            }
            if (!clear) continue
            val gy = terrainHeightRaw(x, z)
            if (gy <= SEA) continue
            out.add(intArrayOf(x, gy + 3, z))
        }
        return out
    }

    /**
     * True when a stamp centred at ([cx], [cz]) with the given
     * square [radius] can land a block in the chunk at
     * ([baseX], [baseZ]) (v1.37.0). Village stamps reach at most
     * 21 blocks from the centre on either axis (house offset
     * <=15 plus yard 5 / path start 6, square <=6, seats 2) and
     * waterfall stamps at most 7 from the site edge (curtain
     * half-width <=5, pool 5 along), so radius 22 / 7 skip only
     * stamps whose every put() would miss this chunk — but the
     * old code still paid hundreds of terrainHeight calls per
     * far village on every generated chunk in its region.
     */
    fun stampReaches(
        cx: Int, cz: Int, baseX: Int, baseZ: Int, radius: Int
    ): Boolean {
        val dx = maxOf(baseX - cx, cx - (baseX + CHUNK - 1), 0)
        val dz = maxOf(baseZ - cz, cz - (baseZ + CHUNK - 1), 0)
        return dx <= radius && dz <= radius
    }

    private fun stampVillages(data: ChunkColumn, baseX: Int, baseZ: Int) {
        fun put(px: Int, py: Int, pz: Int, b: Int) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 1 || py >= HEIGHT) return
            data[(py * CHUNK + lz) * CHUNK + lx] = b
        }
        val rx0 = Math.floorDiv(baseX - 32, 160)
        val rx1 = Math.floorDiv(baseX + CHUNK + 32, 160)
        val rz0 = Math.floorDiv(baseZ - 32, 160)
        val rz1 = Math.floorDiv(baseZ + CHUNK + 32, 160)
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val center = villageCenterRaw(rx, rz) ?: continue
            if (!stampReaches(center[0], center[2], baseX, baseZ, 22)) {
                continue
            }
            val biome = biomeAt(center[0], center[2])
            val wall = when (biome) {
                Survival.Biome.DESERT -> Blocks.SANDSTONE
                Survival.Biome.JUNGLE -> Blocks.LOG
                else -> Blocks.PLANKS
            }
            val roof = when (biome) {
                Survival.Biome.DESERT -> Blocks.SANDSTONE
                Survival.Biome.SNOW -> Blocks.SNOW
                Survival.Biome.JUNGLE -> Blocks.LEAVES
                else -> Blocks.BRICK
            }
            val floor = when (biome) {
                Survival.Biome.DESERT -> Blocks.SANDSTONE
                else -> Blocks.STONE_BRICK
            }
            // Central campfire with log seats.
            val cy = center[1]
            put(center[0], cy + 1, center[2], Blocks.CAMPFIRE)
            for ((dx, dz) in listOf(2 to 0, -2 to 0, 0 to 2, 0 to -2)) {
                val sx = center[0] + dx
                val sz = center[2] + dz
                if (!inChunkColumn(sx, sz, baseX, baseZ)) continue
                put(sx, terrainHeightRaw(sx, sz) + 1, sz, Blocks.LOG)
            }
            // Village square (v1.36.0, generator v11 new saves
            // only; older villages keep their exact shape).
            if (generatorVersion >= 11) {
                stampVillageSquare(::put, center, biome, baseX, baseZ)
            }
            for (house in villageHousesRaw(center)) {
                val hx = house[0]
                val hz = house[2]
                val base = house[1]
                if (base <= SEA + 1) continue
                if (generatorVersion >= 6) {
                    stampHouseV2(
                        ::put, center, house, wall, roof, floor,
                        biome, baseX, baseZ
                    )
                    continue
                }
                // Door faces the village centre (dominant axis).
                val facing = if (abs(center[0] - hx) >= abs(center[2] - hz)) {
                    if (center[0] > hx) 1 else 3
                } else {
                    if (center[2] > hz) 0 else 2
                }
                for (dx in -2..2) for (dz in -2..2) {
                    val x = hx + dx
                    val z = hz + dz
                    // Foundation + floor, clear the volume above.
                    for (y in base - 2 until base) put(x, y, z, floor)
                    put(x, base, z, floor)
                    for (y in base + 1..base + 7) put(x, y, z, Blocks.AIR)
                    val edge = abs(dx) == 2 || abs(dz) == 2
                    if (edge) {
                        for (y in base + 1..base + 3) put(x, y, z, wall)
                    }
                    // Pyramid roof.
                    val ring = maxOf(abs(dx), abs(dz))
                    put(x, base + 4 + (2 - ring), z, roof)
                }
                put(hx, base + 7, hz, roof)
                // Windows on the two side walls.
                put(hx - 2, base + 2, hz, Blocks.GLASS)
                put(hx + 2, base + 2, hz, Blocks.GLASS)
                put(hx, base + 2, hz - 2, Blocks.GLASS)
                put(hx, base + 2, hz + 2, Blocks.GLASS)
                // Two-high door on the centre-facing wall.
                val (ddx, ddz) = when (facing) {
                    0 -> 0 to 2
                    1 -> 2 to 0
                    2 -> 0 to -2
                    else -> -2 to 0
                }
                put(
                    hx + ddx, base + 1, hz + ddz,
                    Blocks.doorId(false, false, facing)
                )
                put(
                    hx + ddx, base + 2, hz + ddz,
                    Blocks.doorId(false, true, facing)
                )
                // Interior: chest, torch, bed.
                put(hx - 1, base + 1, hz - 1, Blocks.CHEST)
                put(hx + 1, base + 1, hz + 1, Blocks.TORCH)
                put(hx + 1, base + 1, hz - 1, Blocks.BED)
                // Gravel path from the door toward the campfire.
                var px = hx + ddx * 2
                var pz = hz + ddz * 2
                repeat(14) {
                    if (abs(px - center[0]) <= 2 &&
                        abs(pz - center[2]) <= 2
                    ) return@repeat
                    if (inChunkColumn(px, pz, baseX, baseZ)) {
                        val py = terrainHeightRaw(px, pz)
                        if (py > SEA) {
                            put(
                                px, py, pz,
                                if (biome == Survival.Biome.DESERT) {
                                    Blocks.SANDSTONE
                                } else {
                                    Blocks.GRAVEL
                                }
                            )
                        }
                    }
                    if (abs(center[0] - px) >= abs(center[2] - pz)) {
                        px += if (center[0] > px) 1 else -1
                    } else {
                        pz += if (center[2] > pz) 1 else -1
                    }
                }
            }
        }
    }

    // ---- forest mansions + giant ground pattern (v1.86.0) ----
    // Generator v14 new saves only. Both are pure functions
    // of the seed: centres come from region hashes, stamps
    // write block-by-block into whichever chunk generates,
    // and player edits overlay at install time and always
    // win. Old saves keep their exact terrain.

    private val patternCenterCache = HashMap<Long, IntArray>()
    private val mansionCenterCache = HashMap<Long, IntArray>()
    private val towerCenterCache = HashMap<Long, IntArray>()
    private val siteCenterCache = HashMap<Long, IntArray>()

    // Last-region pattern centre (v1.93.0): on
    // generator v14 every terrainHeight column paid
    // synchronized(patternCenterCache) plus a
    // HashMap<Long> lookup -- 576 per generation
    // grid, 209 per far chunk, with every worker
    // queueing on the same lock. A chunk's columns
    // sit in one 16384 region almost always, and the
    // centre is a pure function of the seed, so a
    // per-thread last-region memo never goes stale:
    // same region is one Long compare, a region
    // change falls through to the shared cache.
    private class PatternLast {
        var key: Long = 0L
        var center: IntArray? = null
        var hits: Long = 0L
        var misses: Long = 0L
    }
    private val patternLast =
        ThreadLocal.withInitial { PatternLast() }

    /** This thread's pattern memo hits/misses (tests). */
    internal fun patternMemoStats(): LongArray {
        val last = patternLast.get()
        return longArrayOf(last.hits, last.misses)
    }

    /**
     * Pattern centre (x, baseY raw, z) for a 16384 region.
     * Every region has exactly one; the base height is the
     * centre terrain clamped to sea+2..snowline-6 so the
     * carved band is one smooth level across the whole
     * 4950-wide figure.
     */
    fun patternCenterRaw(rx: Int, rz: Int): IntArray {
        val key = (rx.toLong() shl 32) or
            (rz.toLong() and 0xFFFFFFFFL)
        val last = patternLast.get()
        val memo = last.center
        if (memo != null && last.key == key) {
            last.hits++
            return memo
        }
        last.misses++
        synchronized(patternCenterCache) {
            patternCenterCache[key]?.let {
                last.key = key
                last.center = it
                return it
            }
        }
        val spawn = spawnCenterCache
        val c = GiantPattern.center(
            rx, rz,
            hash2(rx * 911 + 50021, rz * 911 - 30011),
            hash2(rx * 613 - 40009, rz * 613 + 20029),
            spawn[0], spawn[1]
        )
        val baseY = terrainHeightRaw(c[0], c[1]).coerceIn(
            SEA + 2, maxOf(SEA + 2, snowLine() - 6)
        )
        val found = intArrayOf(c[0], baseY, c[1])
        synchronized(patternCenterCache) {
            trimCacheHalf(patternCenterCache)
            patternCenterCache[key] = found
        }
        last.key = key
        last.center = found
        return found
    }

    /** Pattern centre in world coordinates (map markers). */
    fun patternCenter(rx: Int, rz: Int): IntArray {
        val raw = patternCenterRaw(rx, rz)
        return intArrayOf(raw[0], raw[1] + yOffset, raw[2])
    }

    /**
     * Pattern centre into a caller scratch (v3.4.0
     * heap): the map colour path called patternCenter
     * per sampled cell and allocated an IntArray each
     * time (device OOM stack). Same values, no alloc.
     */
    fun patternCenterInto(
        rx: Int, rz: Int, out: IntArray
    ): IntArray {
        val raw = patternCenterRaw(rx, rz)
        out[0] = raw[0]
        out[1] = raw[1] + yOffset
        out[2] = raw[2]
        return out
    }

    /** True when (x, z) lies in a carved pattern band. */
    fun inPatternBand(x: Int, z: Int): Boolean {
        if (generatorVersion < 14 || isDimension) return false
        val c = patternCenterRaw(
            GiantPattern.regionOf(x),
            GiantPattern.regionOf(z)
        )
        return GiantPattern.inBand(x - c[0], z - c[2])
    }

    /** Carved base height (raw) at a band column, or null. */
    private fun patternBaseAt(x: Int, z: Int): Int? {
        val c = patternCenterRaw(
            GiantPattern.regionOf(x),
            GiantPattern.regionOf(z)
        )
        return if (GiantPattern.inBand(x - c[0], z - c[2])) {
            c[1]
        } else {
            null
        }
    }

    /**
     * Carve the pattern band into a generating chunk
     * (raw coordinates, before the deep-underground shift):
     * mountains are sliced open, water drained, the band
     * floor paved with obsidian at one level, fill stone
     * below where the land falls away, and an 8-block skirt
     * clears vegetation with a gravel edge. Chunks whose
     * rectangle cannot reach the band skip after one
     * distance check.
     */
    private fun stampGiantPattern(
        data: ChunkColumn, baseX: Int, baseZ: Int
    ) {
        val rx0 = Math.floorDiv(baseX, GiantPattern.REGION)
        val rx1 = Math.floorDiv(
            baseX + CHUNK - 1, GiantPattern.REGION
        )
        val rz0 = Math.floorDiv(baseZ, GiantPattern.REGION)
        val rz1 = Math.floorDiv(
            baseZ + CHUNK - 1, GiantPattern.REGION
        )
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val c = patternCenterRaw(rx, rz)
            // Bounding-circle early exit (band + skirt).
            val nearX = c[0].coerceIn(baseX, baseX + CHUNK - 1)
            val nearZ = c[2].coerceIn(baseZ, baseZ + CHUNK - 1)
            val dx = (nearX - c[0]).toLong()
            val dz = (nearZ - c[2]).toLong()
            val reach = (GiantPattern.OUTER_R +
                GiantPattern.SKIRT).toLong()
            if (dx * dx + dz * dz > reach * reach) continue
            val baseY = c[1]
            for (lz in 0 until CHUNK) {
                for (lx in 0 until CHUNK) {
                    val x = baseX + lx
                    val z = baseZ + lz
                    if (Math.floorDiv(x, GiantPattern.REGION) != rx ||
                        Math.floorDiv(z, GiantPattern.REGION) != rz
                    ) {
                        continue
                    }
                    val ox = x - c[0]
                    val oz = z - c[2]
                    if (GiantPattern.inBand(ox, oz)) {
                        val top = data.columnTopY(lx, lz)
                        for (y in baseY + 1..top) {
                            data.setLocal(lx, y, lz, Blocks.AIR)
                        }
                        data.setLocal(
                            lx, baseY, lz, Blocks.OBSIDIAN
                        )
                        // Fill below where land falls away
                        // (ocean/cliff becomes an obsidian
                        // causeway with a stone cut face).
                        var y = baseY - 1
                        while (y > 1 && y > baseY - 48) {
                            val b = data.getLocal(lx, y, lz)
                            if (b != Blocks.AIR &&
                                b != Blocks.WATER &&
                                !WaterFlow.isFlowing(b)
                            ) {
                                break
                            }
                            data.setLocal(lx, y, lz, Blocks.STONE)
                            y--
                        }
                    } else if (GiantPattern.inBandPadded(
                            ox, oz, GiantPattern.SKIRT
                        )
                    ) {
                        // Skirt: clear vegetation/water above
                        // the surface, gravel the cut edge.
                        val ground = terrainHeightRaw(x, z)
                        val top = data.columnTopY(lx, lz)
                        for (y in ground + 1..top) {
                            val b = data.getLocal(lx, y, lz)
                            if (b == Blocks.LEAVES ||
                                b == Blocks.LEAVES_DARK ||
                                b == Blocks.LEAVES_LIGHT ||
                                b == Blocks.CHERRY_LEAVES ||
                                b == Blocks.MAPLE_LEAVES ||
                                b == Blocks.LOG ||
                                b == Blocks.WATER ||
                                WaterFlow.isFlowing(b) ||
                                Blocks.isGroundCover(b)
                            ) {
                                data.setLocal(
                                    lx, y, lz, Blocks.AIR
                                )
                            }
                        }
                        if (GiantPattern.inBandPadded(ox, oz, 1)) {
                            val surf = data.getLocal(
                                lx, ground, lz
                            )
                            if (Blocks.isSolid(surf) &&
                                surf != Blocks.OBSIDIAN
                            ) {
                                data.setLocal(
                                    lx, ground, lz, Blocks.GRAVEL
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Mansion centre (x, baseY raw, z, facing, variant)
     * for a 640x640 region, or null. Hash pass ~40%, then
     * forest biome (centre + four corners, at least 3 of
     * 5), gentle slope, no river, away from spawn and out
     * of the pattern band. No retry: same seed, same
     * answer forever.
     */
    fun mansionCenterRaw(rx: Int, rz: Int): IntArray? {
        if (generatorVersion < 14 || isDimension) return null
        val key = (rx.toLong() shl 32) or
            (rz.toLong() and 0xFFFFFFFFL)
        synchronized(mansionCenterCache) {
            mansionCenterCache[key]?.let {
                return if (it.isEmpty()) null else it
            }
        }
        val found = computeMansionCenter(rx, rz)
        synchronized(mansionCenterCache) {
            trimCacheHalf(mansionCenterCache)
            mansionCenterCache[key] = found ?: IntArray(0)
        }
        return found
    }

    private fun computeMansionCenter(
        rx: Int, rz: Int
    ): IntArray? {
        // v39: mansion pass rate 40% -> 62% plus
        // looser forest/slope gates below, so the
        // manor is findable without being common
        // (640-block regions, new saves only).
        val mansionGate =
            if (generatorVersion >= 39) 0.62f else 0.40f
        if (hash2(rx * 733 + 61001, rz * 733 - 51007) >
            mansionGate
        ) {
            return null
        }
        val cx = rx * 640 + 80 +
            (hash2(rx * 389 + 7, rz * 389 + 3) * 480).toInt()
        val cz = rz * 640 + 80 +
            (hash2(rx * 271 - 5, rz * 271 + 11) * 480).toInt()
        val spawn = spawnBlock()
        val sdx = (cx - spawn[0]).toLong()
        val sdz = (cz - spawn[2]).toLong()
        if (sdx * sdx + sdz * sdz < 192L * 192L) return null
        val h = terrainHeightRaw(cx, cz)
        if (h < SEA + 2 || h > snowLine() - 6) return null
        if (riverMask(cx, cz) > 0.25f) return null
        val slope = maxOf(
            abs(terrainHeightRaw(cx + 24, cz) - h),
            abs(terrainHeightRaw(cx - 24, cz) - h),
            abs(terrainHeightRaw(cx, cz + 24) - h),
            abs(terrainHeightRaw(cx, cz - 24) - h)
        )
        val slopeGate =
            if (generatorVersion >= 39) 18 else 14
        if (slope > slopeGate) return null
        var forest = 0
        for ((ox, oz) in listOf(
            0 to 0, -30 to -30, 30 to -30, -30 to 30, 30 to 30
        )) {
            when (biomeAt(cx + ox, cz + oz)) {
                Survival.Biome.JUNGLE,
                Survival.Biome.RAINFOREST,
                Survival.Biome.CHERRY,
                Survival.Biome.MAPLE -> forest++
                // v28: the main forests count too;
                // before, a mansion could never sit
                // in oak/conifer/bamboo forest, which
                // is most of the forest on the map.
                Survival.Biome.OAK_FOREST,
                Survival.Biome.CONIFER_FOREST,
                Survival.Biome.BAMBOO ->
                    if (generatorVersion >= 28) forest++
                else -> Unit
            }
        }
        val forestGate =
            if (generatorVersion >= 39) 2 else 3
        if (forest < forestGate) return null
        // Never inside the carved pattern band.
        val pc = patternCenterRaw(
            Math.floorDiv(cx, GiantPattern.REGION),
            Math.floorDiv(cz, GiantPattern.REGION)
        )
        if (GiantPattern.inBandPadded(cx - pc[0], cz - pc[2], 64)) {
            return null
        }
        val facing = (hash2(cx * 3 + 17, cz * 3 - 19) * 4f)
            .toInt().coerceIn(0, 3)
        val variant = (hash2(cx * 5 - 23, cz * 5 + 29) * 3f)
            .toInt().coerceIn(0, 2)
        return intArrayOf(cx, h, cz, facing, variant)
    }

    /** Mansion centre in world coordinates (map/HUD). */
    fun mansionCenter(rx: Int, rz: Int): IntArray? {
        val raw = mansionCenterRaw(rx, rz) ?: return null
        return intArrayOf(
            raw[0], raw[1] + yOffset, raw[2], raw[3], raw[4]
        )
    }

    /**
     * Nearest mansion centre within [radius] of (x, z) in
     * raw coordinates, or null. Scans the 640-regions the
     * radius touches (bounded).
     */
    fun mansionNearRaw(
        x: Int, z: Int, radius: Int
    ): IntArray? {
        if (generatorVersion < 14 || isDimension) return null
        val rx0 = Math.floorDiv(x - radius, 640)
        val rx1 = Math.floorDiv(x + radius, 640)
        val rz0 = Math.floorDiv(z - radius, 640)
        val rz1 = Math.floorDiv(z + radius, 640)
        var best: IntArray? = null
        var bestDist = Long.MAX_VALUE
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val c = mansionCenterRaw(rx, rz) ?: continue
            val dx = (c[0] - x).toLong()
            val dz = (c[2] - z).toLong()
            val d = dx * dx + dz * dz
            if (d <= radius.toLong() * radius && d < bestDist) {
                bestDist = d
                best = c
            }
        }
        return best
    }

    /** Nearest mansion within [radius], world coordinates. */
    fun mansionNear(x: Int, z: Int, radius: Int): IntArray? {
        val raw = mansionNearRaw(x, z, radius) ?: return null
        return intArrayOf(
            raw[0], raw[1] + yOffset, raw[2], raw[3], raw[4]
        )
    }

    /**
     * Stamp mansions into a generating chunk (raw
     * coordinates). Only columns of this chunk are
     * written, through the plan's pure [Mansion.blockAt],
     * so the 73x53 footprint crossing 5x4 chunks is
     * identical from every side. Foundation columns fill
     * down to the local terrain so the manor never floats
     * or buries its door on a slope.
     */
    private fun stampMansions(
        data: ChunkColumn, baseX: Int, baseZ: Int
    ) {
        val rx0 = Math.floorDiv(baseX - 56, 640)
        val rx1 = Math.floorDiv(baseX + CHUNK + 56, 640)
        val rz0 = Math.floorDiv(baseZ - 56, 640)
        val rz1 = Math.floorDiv(baseZ + CHUNK + 56, 640)
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val center = mansionCenterRaw(rx, rz) ?: continue
            if (!stampReaches(
                    center[0], center[2], baseX, baseZ, 52
                )
            ) {
                continue
            }
            val plan = Mansion.plan(center[4])
            val facing = center[3]
            val baseY = center[1]
            for (lz in 0 until CHUNK) {
                for (lx in 0 until CHUNK) {
                    val x = baseX + lx
                    val z = baseZ + lz
                    val local = Mansion.offsetToLocal(
                        x - center[0], z - center[2], facing
                    )
                    val u = local[0]
                    val v = local[1]
                    if ((u < -2 || u > Mansion.W + 2) ||
                        (v < -2 || v > Mansion.D + 6)
                    ) {
                        continue
                    }
                    val ground = terrainHeightRaw(x, z)
                    // Foundation: fill under the basement /
                    // porch down to local terrain (bounded).
                    if (((u >= 0 && u < Mansion.W) &&
                            (v >= 0 && v < Mansion.D)) ||
                        ((u >= 28 && u <= 44) && (v >= 53 && v <= 56))
                    ) {
                        val perimeter = u == 0 ||
                            u == Mansion.W - 1 || v == 0 ||
                            v >= Mansion.D - 1
                        var y = if (v >= Mansion.D) {
                            baseY - 3
                        } else {
                            baseY - 9
                        }
                        val floorY = maxOf(ground - 2, baseY - 32)
                        while (y >= floorY && y >= 1) {
                            data.setLocal(
                                lx, y, lz,
                                if (perimeter) {
                                    Blocks.STONE_BRICK
                                } else {
                                    Blocks.STONE
                                }
                            )
                            y--
                        }
                    }
                    for (dy in -8..Mansion.TOWER_HEIGHT + 4) {
                        val b = Mansion.blockAt(plan, u, v, dy)
                        if (b == Mansion.LEAVE) continue
                        val y = baseY + dy
                        if (y < 1 || y >= HEIGHT) continue
                        data.setLocal(lx, y, lz, b)
                    }
                }
            }
        }
    }

    /**
     * Loot tier of a mansion chest at world (x, y, z):
     * 0 = not a mansion chest, 1 common, 2 rare, 3 grand.
     */
    fun mansionChestTier(x: Int, y: Int, z: Int): Int {
        val center = mansionNearRaw(x, z, 56) ?: return 0
        val plan = Mansion.plan(center[4])
        val local = Mansion.offsetToLocal(
            x - center[0], z - center[2], center[3]
        )
        val dy = y - yOffset - center[1]
        for (chest in plan.chests) {
            if (chest.u == local[0] && chest.v == local[1] &&
                chest.dy == dy
            ) {
                return chest.tier
            }
        }
        return 0
    }

    /** Generous deterministic mansion loot by tier. */
    fun mansionLoot(
        x: Int, y: Int, z: Int, tier: Int
    ): List<Pair<Int, Int>> {
        val loot = ArrayList<Pair<Int, Int>>()
        val r1 = hash3(x * 3 + 101, y, z * 3 - 57)
        val r2 = hash3(x * 5 - 71, y + 7, z * 5 + 43)
        val r3 = hash3(x * 7 + 83, y - 3, z * 7 + 61)
        when (tier) {
            1 -> {
                loot.add(Items.BREAD to 3 + (r1 * 5).toInt())
                loot.add(Items.BERRY_BREAD to 2 + (r2 * 4).toInt())
                loot.add(
                    Blocks.TORCH.toInt() to 6 + (r3 * 10).toInt()
                )
                loot.add(
                    (if (r1 < 0.5f) Blocks.COAL else
                        Blocks.IRON_ORE).toInt() to
                        4 + (r1 * 8).toInt()
                )
                loot.add(
                    Blocks.PLANKS.toInt() to 8 + (r2 * 16).toInt()
                )
                if (r3 < 0.6f) {
                    loot.add(Items.COOKED_FISH to 2 + (r3 * 4).toInt())
                }
            }
            2 -> {
                loot.add(Items.BREAD to 4 + (r1 * 6).toInt())
                loot.add(Blocks.GOLD.toInt() to 3 + (r2 * 6).toInt())
                loot.add(
                    Blocks.CRYSTAL.toInt() to 1 + (r3 * 3).toInt()
                )
                loot.add(
                    Items.IRON_INGOT to 3 + (r1 * 5).toInt()
                )
                loot.add(
                    Building.placedId(Items.LANTERN, 0) to
                        2 + (r2 * 4).toInt()
                )
                if (r3 < 0.7f) {
                    loot.add(Items.EMBER_CRYSTAL to 1)
                }
            }
            else -> {
                loot.add(
                    Blocks.CRYSTAL.toInt() to 3 + (r1 * 5).toInt()
                )
                loot.add(Blocks.GOLD.toInt() to 6 + (r2 * 10).toInt())
                loot.add(
                    Items.IRON_INGOT to 6 + (r3 * 10).toInt()
                )
                loot.add(Items.EMBER_CRYSTAL to 1 + (r1 * 2).toInt())
                loot.add(Items.BERRY_BREAD to 6 + (r2 * 8).toInt())
                loot.add(
                    Blocks.OBSIDIAN.toInt() to 4 + (r3 * 8).toInt()
                )
                if (r2 < 0.8f) {
                    loot.add(Blocks.ENCHANT_TABLE.toInt() to 1)
                }
            }
        }
        return loot
    }

    /**
     * Watchtower centre (x, baseY raw, z, facing,
     * variant) for a 384x384 region, or null (v4.2.0,
     * generator v16). Hash pass ~60%, then land, gentle
     * slope, no river, away from spawn/villages and out
     * of the pattern band. Same seed, same answer.
     */
    fun towerCenterRaw(rx: Int, rz: Int): IntArray? {
        if (generatorVersion < 16 || isDimension) return null
        val key = (rx.toLong() shl 32) or
            (rz.toLong() and 0xFFFFFFFFL)
        synchronized(towerCenterCache) {
            towerCenterCache[key]?.let {
                return if (it.isEmpty()) null else it
            }
        }
        val found = computeTowerCenter(rx, rz)
        synchronized(towerCenterCache) {
            trimCacheHalf(towerCenterCache)
            towerCenterCache[key] = found ?: IntArray(0)
        }
        return found
    }

    private fun computeTowerCenter(
        rx: Int, rz: Int
    ): IntArray? {
        if (hash2(rx * 911 + 42001, rz * 911 - 33007) > 0.60f) {
            return null
        }
        val cx = rx * Watchtower.REGION + 48 +
            (hash2(rx * 613 + 13, rz * 613 + 7) * 288).toInt()
        val cz = rz * Watchtower.REGION + 48 +
            (hash2(rx * 457 - 3, rz * 457 + 19) * 288).toInt()
        val spawn = spawnBlock()
        val sdx = (cx - spawn[0]).toLong()
        val sdz = (cz - spawn[2]).toLong()
        if (sdx * sdx + sdz * sdz < 96L * 96L) return null
        val h = terrainHeightRaw(cx, cz)
        if (h < SEA + 2 || h > snowLine() - 4) return null
        if (riverMask(cx, cz) > 0.25f) return null
        val slope = maxOf(
            abs(terrainHeightRaw(cx + 6, cz) - h),
            abs(terrainHeightRaw(cx - 6, cz) - h),
            abs(terrainHeightRaw(cx, cz + 6) - h),
            abs(terrainHeightRaw(cx, cz - 6) - h)
        )
        if (slope > 5) return null
        if (nearVillage(cx, cz, 40)) return null
        val pc = patternCenterRaw(
            Math.floorDiv(cx, GiantPattern.REGION),
            Math.floorDiv(cz, GiantPattern.REGION)
        )
        if (GiantPattern.inBandPadded(cx - pc[0], cz - pc[2], 24)) {
            return null
        }
        val facing = (hash2(cx * 3 + 29, cz * 3 - 31) * 4f)
            .toInt().coerceIn(0, 3)
        val variant = (hash2(cx * 5 - 37, cz * 5 + 41) * 3f)
            .toInt().coerceIn(0, 2)
        return intArrayOf(cx, h, cz, facing, variant)
    }

    /** Watchtower centre in world coordinates. */
    fun towerCenter(rx: Int, rz: Int): IntArray? {
        val raw = towerCenterRaw(rx, rz) ?: return null
        return intArrayOf(
            raw[0], raw[1] + yOffset, raw[2], raw[3], raw[4]
        )
    }

    /** Nearest watchtower within [radius], world coords. */
    fun towerNear(x: Int, z: Int, radius: Int): IntArray? {
        val raw = towerNearRaw(x, z, radius) ?: return null
        return intArrayOf(
            raw[0], raw[1] + yOffset, raw[2], raw[3], raw[4]
        )
    }

    fun towerNearRaw(
        x: Int, z: Int, radius: Int
    ): IntArray? {
        if (generatorVersion < 16 || isDimension) return null
        val rx0 = Math.floorDiv(x - radius, Watchtower.REGION)
        val rx1 = Math.floorDiv(x + radius, Watchtower.REGION)
        val rz0 = Math.floorDiv(z - radius, Watchtower.REGION)
        val rz1 = Math.floorDiv(z + radius, Watchtower.REGION)
        var best: IntArray? = null
        var bestDist = Long.MAX_VALUE
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val c = towerCenterRaw(rx, rz) ?: continue
            val dx = (c[0] - x).toLong()
            val dz = (c[2] - z).toLong()
            val d = dx * dx + dz * dz
            if (d <= radius.toLong() * radius && d < bestDist) {
                bestDist = d
                best = c
            }
        }
        return best
    }

    /**
     * Stamp watchtowers into a generating chunk (raw
     * coordinates) through the pure [Watchtower.blockAt];
     * foundation columns fill down to local terrain so
     * the tower never floats on a slope.
     */

    // Sky island centre cache (v6.140.0): centre
    // costs a ground scan under the disc.
    private val skyIslandCache = HashMap<Long, IntArray>()

    /**
     * Sky island for a 512-region as
     * [cx, topY, cz, radius] in raw coordinates, or
     * null. Top is clearance over the highest
     * ground under the disc (see [SkyIsland]), so
     * exaggerated snow peaks never collide.
     */
    fun skyIslandCenter(rx: Int, rz: Int): IntArray? {
        if (generatorVersion < 40 || isDimension) return null
        val key = (rx.toLong() shl 32) or
            (rz.toLong() and 0xFFFFFFFFL)
        synchronized(skyIslandCache) {
            skyIslandCache[key]?.let {
                return if (it.isEmpty()) null else it
            }
        }
        val found = computeSkyIsland(rx, rz)
        synchronized(skyIslandCache) {
            trimCacheHalf(skyIslandCache)
            skyIslandCache[key] = found ?: IntArray(0)
        }
        return found
    }

    private fun computeSkyIsland(
        rx: Int, rz: Int
    ): IntArray? {
        if (hash2(rx * 911 + 42001, rz * 911 - 31007) >
            SkyIsland.PASS_RATE
        ) {
            return null
        }
        val cx = rx * SkyIsland.REGION + 90 +
            (hash2(rx * 613 + 7, rz * 613 + 3) * 332).toInt()
        val cz = rz * SkyIsland.REGION + 90 +
            (hash2(rx * 521 - 5, rz * 521 + 11) * 332).toInt()
        val spawn = spawnBlock()
        val sdx = (cx - spawn[0]).toLong()
        val sdz = (cz - spawn[2]).toLong()
        if (sdx * sdx + sdz * sdz < 160L * 160L) return null
        val radius = SkyIsland.radius(
            hash2(rx * 419 + 13, rz * 419 - 17)
        )
        var maxGround = Int.MIN_VALUE
        var gz = cz - radius
        while (gz <= cz + radius) {
            var gx = cx - radius
            while (gx <= cx + radius) {
                val h = terrainHeightRaw(gx, gz)
                if (h > maxGround) maxGround = h
                gx += 4
            }
            gz += 4
        }
        val clearance = SkyIsland.clearance(
            hash2(rx * 307 - 23, rz * 307 + 29)
        )
        val ceiling = HEIGHT - yOffset -
            SkyIsland.CEILING_MARGIN
        val top = SkyIsland.topFor(
            maxGround, clearance, ceiling
        )
        if (top < 0) return null
        return intArrayOf(cx, top, cz, radius)
    }

    /**
     * Stamp sky islands into a generating chunk
     * (raw coordinates, shifted with the surface):
     * grass disc, dirt, stone cone underside,
     * hanging vines at the rim, glowing plants, a
     * cherry tree and a loot chest at the centre.
     */
    private fun stampSkyIslands(
        data: ChunkColumn, baseX: Int, baseZ: Int
    ) {
        val reach = SkyIsland.MAX_RADIUS + 2
        val rx0 = Math.floorDiv(
            baseX - reach, SkyIsland.REGION
        )
        val rx1 = Math.floorDiv(
            baseX + CHUNK + reach, SkyIsland.REGION
        )
        val rz0 = Math.floorDiv(
            baseZ - reach, SkyIsland.REGION
        )
        val rz1 = Math.floorDiv(
            baseZ + CHUNK + reach, SkyIsland.REGION
        )
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val c = skyIslandCenter(rx, rz) ?: continue
            if (!stampReaches(
                    c[0], c[2], baseX, baseZ, reach
                )
            ) {
                continue
            }
            val top = c[1]
            val radius = c[3]
            for (lz in 0 until CHUNK) {
                for (lx in 0 until CHUNK) {
                    val x = baseX + lx
                    val z = baseZ + lz
                    val dx = x - c[0]
                    val dz = z - c[2]
                    val dist = kotlin.math.sqrt(
                        (dx * dx + dz * dz).toFloat()
                    )
                    if (dist > radius) continue
                    val thick = SkyIsland.thickness(
                        dist, radius
                    )
                    for (dy in 0 until thick) {
                        val y = top - dy
                        if (y < 1 || y >= HEIGHT) continue
                        val block = when {
                            dy == 0 -> Blocks.GRASS
                            dy <= 2 -> Blocks.DIRT
                            else -> Blocks.STONE
                        }
                        data.setLocal(lx, y, lz, block)
                    }
                    val h = hash2(x * 31 + 7, z * 31 - 3)
                    if (dist > radius - 2.5f) {
                        // Vines drip off the rim.
                        if (h > 0.55f) {
                            val len = 2 + (h * 6).toInt()
                            for (vy in 1..len) {
                                val y = top - thick - vy + 1
                                if (y >= 1) {
                                    data.setLocal(
                                        lx, y, lz,
                                        Blocks.VINE
                                    )
                                }
                            }
                        }
                    } else if (dx != 0 || dz != 0) {
                        val plant = when {
                            h > 0.93f -> Blocks.GLOW_BLOOM
                            h > 0.88f ->
                                Blocks.GLOW_MUSHROOM
                            h > 0.82f -> Blocks.FLOWER_BLUE
                            h > 0.78f -> Blocks.BERRY_BUSH
                            else -> 0
                        }
                        if (plant != 0 && top + 1 < HEIGHT) {
                            data.setLocal(
                                lx, top + 1, lz, plant
                            )
                        }
                    }
                }
            }
            // Centre chest + cherry tree, only in the
            // chunk that owns the centre column.
            if (inChunkColumn(c[0], c[2], baseX, baseZ)) {
                val lx = c[0] - baseX
                val lz = c[2] - baseZ
                if (top + 1 < HEIGHT) {
                    data.setLocal(
                        lx, top + 1, lz, Blocks.CHEST
                    )
                }
            }
            val tx = c[0] + radius / 3
            val tz = c[2] - radius / 4
            if (inChunkColumn(tx, tz, baseX, baseZ)) {
                val lx = tx - baseX
                val lz = tz - baseZ
                for (dy in 1..4) {
                    if (top + dy < HEIGHT) {
                        data.setLocal(
                            lx, top + dy, lz, Blocks.LOG
                        )
                    }
                }
                for (dy in 3..5) {
                    val r = if (dy == 5) 1 else 2
                    for (oz in -r..r) for (ox in -r..r) {
                        if (ox == 0 && oz == 0 && dy < 5) {
                            continue
                        }
                        val px = lx + ox
                        val pz = lz + oz
                        if ((px >= 0 && px < CHUNK) &&
                            (pz >= 0 && pz < CHUNK) &&
                            top + dy < HEIGHT
                        ) {
                            data.setLocal(
                                px, top + dy, pz,
                                Blocks.CHERRY_LEAVES
                            )
                        }
                    }
                }
            }
        }
    }


    /**
     * Surface attachment scatter (v6.145.0, gen
     * v42): repaint some surface columns with the
     * moss/shell/mushroom/twig variants by hash.
     * Raw coordinates, shifted with the surface.
     */
    private fun stampSurfaceAttach(
        data: ChunkColumn, baseX: Int, baseZ: Int
    ) {
        for (lz in 0 until CHUNK) {
            for (lx in 0 until CHUNK) {
                val x = baseX + lx
                val z = baseZ + lz
                val h = terrainHeightRaw(x, z)
                if (h <= SEA || h >= HEIGHT) continue
                val top = data.getLocal(lx, h, lz)
                val roll = hash2(x * 337 + 19, z * 337 - 23)
                val next = when (top) {
                    Blocks.STONE, Blocks.GRAVEL,
                    Blocks.COBBLESTONE ->
                        if (roll < 0.20f) {
                            Blocks.MOSS_STONE
                        } else {
                            top
                        }
                    Blocks.SAND ->
                        if (h <= SEA + 3 && roll < 0.22f) {
                            Blocks.SHELL_SAND
                        } else {
                            top
                        }
                    Blocks.GRASS, Blocks.DIRT,
                    Blocks.JUNGLE_GRASS, Blocks.RAIN_GRASS ->
                        when {
                            roll < 0.05f ->
                                Blocks.MUSHROOM_DIRT
                            roll < 0.11f -> Blocks.TWIG_DIRT
                            else -> top
                        }
                    else -> top
                }
                if (next != top) {
                    data.setLocal(lx, h, lz, next)
                }
            }
        }
    }


    private val treehouseCache = HashMap<Long, IntArray>()

    /** Treehouse centre [cx, groundY, cz] raw, or null. */
    fun treehouseCenter(rx: Int, rz: Int): IntArray? {
        if (generatorVersion < 43 || isDimension) return null
        val key = (rx.toLong() shl 32) or
            (rz.toLong() and 0xFFFFFFFFL)
        synchronized(treehouseCache) {
            treehouseCache[key]?.let {
                return if (it.isEmpty()) null else it
            }
        }
        val found = computeTreehouse(rx, rz)
        synchronized(treehouseCache) {
            trimCacheHalf(treehouseCache)
            treehouseCache[key] = found ?: IntArray(0)
        }
        return found
    }

    private fun computeTreehouse(
        rx: Int, rz: Int
    ): IntArray? {
        if (hash2(rx * 1031 + 51001, rz * 1031 - 41007) >
            Treehouse.PASS_RATE
        ) {
            return null
        }
        val cx = rx * Treehouse.REGION + 70 +
            (hash2(rx * 719 + 7, rz * 719 + 3) * 244).toInt()
        val cz = rz * Treehouse.REGION + 70 +
            (hash2(rx * 631 - 5, rz * 631 + 11) * 244).toInt()
        val spawn = spawnBlock()
        val sdx = (cx - spawn[0]).toLong()
        val sdz = (cz - spawn[2]).toLong()
        if (sdx * sdx + sdz * sdz < 128L * 128L) return null
        val h = terrainHeightRaw(cx, cz)
        if (h <= SEA + 1 || h >= snowLine() - 4) return null
        if (!Treehouse.isForest(biomeAt(cx, cz), generatorVersion >= 65)) return null
        return intArrayOf(cx, h, cz)
    }

    /**
     * Stamp treehouses (raw coordinates): 2x2 trunk,
     * big canopy, 7x7 plank platform house with
     * half walls, glass, leaf roof, corner chest,
     * torch and climbable vines to the ground.
     */
    private fun stampTreehouses(
        data: ChunkColumn, baseX: Int, baseZ: Int
    ) {
        val reach = 10
        val rx0 = Math.floorDiv(
            baseX - reach, Treehouse.REGION
        )
        val rx1 = Math.floorDiv(
            baseX + CHUNK + reach, Treehouse.REGION
        )
        val rz0 = Math.floorDiv(
            baseZ - reach, Treehouse.REGION
        )
        val rz1 = Math.floorDiv(
            baseZ + CHUNK + reach, Treehouse.REGION
        )
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val c = treehouseCenter(rx, rz) ?: continue
            if (!stampReaches(c[0], c[2], baseX, baseZ, reach)) {
                continue
            }
            val species = GiantTree.species(
                biomeAt(c[0], c[2]),
                generatorVersion >= 65
            ) ?: intArrayOf(Blocks.LEAVES, Blocks.LOG)
            val leaf = species[0]
            val log = species[1]
            val ground = c[1]
            val floorY = ground + Treehouse.TRUNK_H
            fun put(x: Int, y: Int, z: Int, b: Int) {
                val lx = x - baseX
                val lz = z - baseZ
                if ((lx >= 0 && lx < CHUNK) &&
                    (lz >= 0 && lz < CHUNK) &&
                    (y >= 1 && y < HEIGHT)
                ) {
                    data.setLocal(lx, y, lz, b)
                }
            }
            // Canopy first, house carved into it.
            for (dy in -2..6) {
                val r = when {
                    dy < 0 -> 6
                    dy <= 2 -> 7
                    dy <= 4 -> 5
                    else -> 3
                }
                for (dx in -r..r) for (dz in -r..r) {
                    if (kotlin.math.abs(dx) == r &&
                        kotlin.math.abs(dz) == r &&
                        hash3(c[0] + dx, floorY + dy, c[2] + dz) < 0.6f
                    ) {
                        continue
                    }
                    put(
                        c[0] + dx, floorY + dy, c[2] + dz,
                        leaf
                    )
                }
            }
            // Trunk.
            for (dy in 1..Treehouse.TRUNK_H + 4) {
                for (dx in 0..1) for (dz in 0..1) {
                    put(c[0] + dx, ground + dy, c[2] + dz, log)
                }
            }
            // Platform + room (air inside, half walls).
            val pr = Treehouse.PLATFORM_R
            for (dx in -pr..pr) for (dz in -pr..pr) {
                put(c[0] + dx, floorY, c[2] + dz, Blocks.PLANKS)
                for (dy in 1..3) {
                    val edge = kotlin.math.abs(dx) == pr ||
                        kotlin.math.abs(dz) == pr
                    val door = dz == pr && dx == 0
                    val window = dy == 2 &&
                        (dx == 0 || dz == 0)
                    val b = when {
                        !edge -> Blocks.AIR
                        door && dy <= 2 -> Blocks.AIR
                        window -> Blocks.GLASS
                        else -> Blocks.PLANKS
                    }
                    put(c[0] + dx, floorY + dy, c[2] + dz, b)
                }
                put(
                    c[0] + dx, floorY + 4, c[2] + dz,
                    Blocks.PLANKS
                )
            }
            // Corner chest + torch.
            put(
                c[0] - pr + 1, floorY + 1, c[2] - pr + 1,
                Blocks.CHEST
            )
            put(c[0] + pr - 1, floorY + 1, c[2] - pr + 1,
                Blocks.TORCH)
            // Vines from platform edge to the ground.
            for (y in ground + 1 until floorY) {
                put(c[0], y, c[2] + pr + 1, Blocks.VINE)
                put(c[0] + 1, y, c[2] + pr + 1, Blocks.VINE)
            }
        }
    }

    private fun stampWatchtowers(
        data: ChunkColumn, baseX: Int, baseZ: Int
    ) {
        val rx0 = Math.floorDiv(
            baseX - 12, Watchtower.REGION
        )
        val rx1 = Math.floorDiv(
            baseX + CHUNK + 12, Watchtower.REGION
        )
        val rz0 = Math.floorDiv(
            baseZ - 12, Watchtower.REGION
        )
        val rz1 = Math.floorDiv(
            baseZ + CHUNK + 12, Watchtower.REGION
        )
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val center = towerCenterRaw(rx, rz) ?: continue
            if (!stampReaches(
                    center[0], center[2], baseX, baseZ, 12
                )
            ) {
                continue
            }
            val facing = center[3]
            val baseY = center[1]
            for (lz in 0 until CHUNK) {
                for (lx in 0 until CHUNK) {
                    val x = baseX + lx
                    val z = baseZ + lz
                    val local = Watchtower.offsetToLocal(
                        x - center[0], z - center[2], facing
                    )
                    val u = local[0]
                    val v = local[1]
                    if ((u < -6 || u > 6) || (v < -6 || v > 6)) continue
                    if (Watchtower.blockAt(
                            u, v, 0, center[4]
                        ) == Mansion.LEAVE
                    ) {
                        continue
                    }
                    // Foundation down to local terrain.
                    val ground = terrainHeightRaw(x, z)
                    var fy = baseY - 1
                    val floorY = maxOf(ground - 2, baseY - 16)
                    while (fy >= floorY && fy >= 1) {
                        data.setLocal(lx, fy, lz, Blocks.STONE)
                        fy--
                    }
                    for (dy in 0..Watchtower.TOP_DY) {
                        val b = Watchtower.blockAt(
                            u, v, dy, center[4]
                        )
                        if (b == Mansion.LEAVE) continue
                        val y = baseY + dy
                        if (y < 1 || y >= HEIGHT) continue
                        data.setLocal(lx, y, lz, b)
                    }
                }
            }
        }
    }

    /** True when (x, y, z) is a watchtower platform chest. */
    fun isTowerChest(x: Int, y: Int, z: Int): Boolean {
        val center = towerNearRaw(x, z, 12) ?: return false
        val local = Watchtower.offsetToLocal(
            x - center[0], z - center[2], center[3]
        )
        return local[0] == Watchtower.CHEST_U &&
            local[1] == Watchtower.CHEST_V &&
            y - yOffset - center[1] == Watchtower.CHEST_DY
    }

    /** Deterministic watchtower chest loot (v4.2.0). */
    fun towerLoot(
        x: Int, y: Int, z: Int
    ): List<Pair<Int, Int>> {
        val loot = ArrayList<Pair<Int, Int>>()
        val r1 = hash3(x * 3 + 211, y, z * 3 - 113)
        val r2 = hash3(x * 5 - 127, y + 7, z * 5 + 131)
        val r3 = hash3(x * 7 + 139, y - 3, z * 7 + 149)
        loot.add(Items.BREAD to 3 + (r1 * 4).toInt())
        loot.add(Items.IRON_INGOT to 2 + (r2 * 4).toInt())
        loot.add(Blocks.GOLD.toInt() to 2 + (r3 * 4).toInt())
        loot.add(
            Building.placedId(Items.LANTERN, 0) to
                1 + (r1 * 3).toInt()
        )
        loot.add(
            Blocks.SIGNAL_WIRE.toInt() to 4 + (r2 * 6).toInt()
        )
        if (r3 < 0.5f) {
            loot.add(Blocks.CRYSTAL.toInt() to 1 + (r3 * 3).toInt())
        }
        if (r1 < 0.35f) loot.add(Items.EMBER_CRYSTAL to 1)
        return loot
    }


    /**
     * Expedition site centre (x, baseY raw, z, facing,
     * kind, variant) for a 288x288 region, or null
     * (v4.3.0, generator v17). Hash pass ~78%, then
     * spawn/pattern/village/mansion/tower avoidance;
     * the kind follows the terrain: deep water gets
     * ruins, shores salt or spring, land picks by
     * biome and roll. Same seed, same answer.
     */
    fun siteCenterRaw(rx: Int, rz: Int): IntArray? {
        if (generatorVersion < 17 || isDimension) return null
        val key = (rx.toLong() shl 32) or
            (rz.toLong() and 0xFFFFFFFFL)
        synchronized(siteCenterCache) {
            siteCenterCache[key]?.let {
                return if (it.isEmpty()) null else it
            }
        }
        val found = computeSiteCenter(rx, rz)
        synchronized(siteCenterCache) {
            trimCacheHalf(siteCenterCache)
            siteCenterCache[key] = found ?: IntArray(0)
        }
        return found
    }

    private fun computeSiteCenter(
        rx: Int, rz: Int
    ): IntArray? {
        if (hash2(rx * 104729 + 43001, rz * 104729 - 27011) >
            0.78f
        ) {
            return null
        }
        val cx = rx * ExpeditionSites.REGION + 40 +
            (hash2(rx * 719 + 17, rz * 719 + 3) * 208).toInt()
        val cz = rz * ExpeditionSites.REGION + 40 +
            (hash2(rx * 541 - 7, rz * 541 + 23) * 208).toInt()
        val spawn = spawnBlock()
        val sdx = (cx - spawn[0]).toLong()
        val sdz = (cz - spawn[2]).toLong()
        if (sdx * sdx + sdz * sdz < 80L * 80L) return null
        val pc = patternCenterRaw(
            Math.floorDiv(cx, GiantPattern.REGION),
            Math.floorDiv(cz, GiantPattern.REGION)
        )
        if (GiantPattern.inBandPadded(cx - pc[0], cz - pc[2], 32)) {
            return null
        }
        if (nearVillage(cx, cz, 40)) return null
        if (mansionNearRaw(cx, cz, 64) != null) return null
        if (towerNearRaw(cx, cz, 36) != null) return null
        val h = terrainHeightRaw(cx, cz)
        val slope = maxOf(
            abs(terrainHeightRaw(cx + 8, cz) - h),
            abs(terrainHeightRaw(cx - 8, cz) - h),
            abs(terrainHeightRaw(cx, cz + 8) - h),
            abs(terrainHeightRaw(cx, cz - 8) - h)
        )
        val roll = hash2(cx * 3 + 4307, cz * 3 - 2903)
        var baseY = h
        val kind: Int
        when {
            h <= SEA - 4 -> {
                if (slope > 5) return null
                kind = ExpeditionSites.RUINS
            }
            h <= SEA + 1 -> {
                if (slope > 3) return null
                kind = if (roll < 0.5f) {
                    ExpeditionSites.SALT
                } else {
                    ExpeditionSites.SPRING
                }
                baseY = if (kind == ExpeditionSites.SALT) {
                    SEA
                } else {
                    SEA + 1
                }
            }
            else -> {
                if (slope > 12) return null
                val biome = biomeAt(cx, cz)
                var picked = when (biome) {
                    Survival.Biome.SALT_FLAT ->
                        ExpeditionSites.SALT
                    Survival.Biome.FLOWER_PLAINS,
                    Survival.Biome.MEADOW ->
                        if (roll < 0.7f) {
                            ExpeditionSites.TERRACE
                        } else {
                            ExpeditionSites.SPRING
                        }
                    Survival.Biome.CRYSTAL_CAVE ->
                        ExpeditionSites.CRYSTAL
                    Survival.Biome.SNOW,
                    Survival.Biome.VOLCANO,
                    Survival.Biome.TUNDRA ->
                        if (roll < 0.5f) {
                            ExpeditionSites.MINE
                        } else {
                            ExpeditionSites.CRYSTAL
                        }
                    Survival.Biome.DESERT,
                    Survival.Biome.GOBI,
                    Survival.Biome.BADLANDS ->
                        when {
                            roll < 0.4f -> ExpeditionSites.MINE
                            roll < 0.7f -> ExpeditionSites.SALT
                            else -> ExpeditionSites.RIVER
                        }
                    else -> when {
                        roll < 0.22f -> ExpeditionSites.MINE
                        roll < 0.42f -> ExpeditionSites.CRYSTAL
                        roll < 0.60f -> ExpeditionSites.RIVER
                        roll < 0.75f -> ExpeditionSites.SPRING
                        roll < 0.88f -> ExpeditionSites.TERRACE
                        else -> ExpeditionSites.SALT
                    }
                }
                // Flat kinds fall back on a slope; high
                // cold ground never gets spring/terrace.
                if ((picked == ExpeditionSites.SPRING ||
                        picked == ExpeditionSites.SALT) &&
                    slope > 3
                ) {
                    picked = if (slope <= 10) {
                        ExpeditionSites.TERRACE
                    } else {
                        ExpeditionSites.MINE
                    }
                }
                if (h > snowLine() - 2 &&
                    (picked == ExpeditionSites.SPRING ||
                        picked == ExpeditionSites.TERRACE ||
                        picked == ExpeditionSites.SALT)
                ) {
                    picked = ExpeditionSites.MINE
                }
                kind = picked
            }
        }
        // Terraces rise toward local -v; face that way
        // uphill so the steps hug the hillside.
        val facing = if (kind == ExpeditionSites.TERRACE) {
            val heights = intArrayOf(
                terrainHeightRaw(cx, cz - 12),
                terrainHeightRaw(cx - 12, cz),
                terrainHeightRaw(cx, cz + 12),
                terrainHeightRaw(cx + 12, cz)
            )
            var best = 0
            for (i in 1..3) {
                if (heights[i] > heights[best]) best = i
            }
            best
        } else {
            (hash2(cx * 5 + 31, cz * 5 - 37) * 4f)
                .toInt().coerceIn(0, 3)
        }
        val variant = (hash2(cx * 7 - 41, cz * 7 + 43) * 3f)
            .toInt().coerceIn(0, 2)
        return intArrayOf(cx, baseY, cz, facing, kind, variant)
    }

    /** Expedition site centre in world coordinates. */
    fun siteCenter(rx: Int, rz: Int): IntArray? {
        val raw = siteCenterRaw(rx, rz) ?: return null
        return intArrayOf(
            raw[0], raw[1] + yOffset, raw[2],
            raw[3], raw[4], raw[5]
        )
    }

    /** Nearest expedition site within [radius], raw. */
    fun siteNearRaw(x: Int, z: Int, radius: Int): IntArray? {
        if (generatorVersion < 17 || isDimension) return null
        val rx0 = Math.floorDiv(
            x - radius, ExpeditionSites.REGION
        )
        val rx1 = Math.floorDiv(
            x + radius, ExpeditionSites.REGION
        )
        val rz0 = Math.floorDiv(
            z - radius, ExpeditionSites.REGION
        )
        val rz1 = Math.floorDiv(
            z + radius, ExpeditionSites.REGION
        )
        var best: IntArray? = null
        var bestDist = Long.MAX_VALUE
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val c = siteCenterRaw(rx, rz) ?: continue
            val dx = (c[0] - x).toLong()
            val dz = (c[2] - z).toLong()
            val d = dx * dx + dz * dz
            if (d <= radius.toLong() * radius && d < bestDist) {
                bestDist = d
                best = c
            }
        }
        return best
    }

    /** Nearest expedition site within [radius], world. */
    fun siteNear(x: Int, z: Int, radius: Int): IntArray? {
        val raw = siteNearRaw(x, z, radius) ?: return null
        return intArrayOf(
            raw[0], raw[1] + yOffset, raw[2],
            raw[3], raw[4], raw[5]
        )
    }

    /**
     * Stamp expedition sites into a generating chunk
     * through the pure [ExpeditionSites.blockAt]. Runs
     * after the deep fill (world Y = raw base + yOffset
     * + dy); surface kinds get a dirt/stone foundation
     * under their lowest claimed cell so pools, salt
     * crusts and terraces never float on a slope.
     */
    private fun stampExpeditionSites(
        data: ChunkColumn, baseX: Int, baseZ: Int
    ) {
        val reach = 18
        val rx0 = Math.floorDiv(
            baseX - reach, ExpeditionSites.REGION
        )
        val rx1 = Math.floorDiv(
            baseX + CHUNK + reach, ExpeditionSites.REGION
        )
        val rz0 = Math.floorDiv(
            baseZ - reach, ExpeditionSites.REGION
        )
        val rz1 = Math.floorDiv(
            baseZ + CHUNK + reach, ExpeditionSites.REGION
        )
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val center = siteCenterRaw(rx, rz) ?: continue
            if (!stampReaches(
                    center[0], center[2], baseX, baseZ, reach
                )
            ) {
                continue
            }
            val facing = center[3]
            val kind = center[4]
            val baseY = center[1] + yOffset
            val surfaceKind = kind == ExpeditionSites.RUINS ||
                kind == ExpeditionSites.SPRING ||
                kind == ExpeditionSites.SALT ||
                kind == ExpeditionSites.TERRACE
            for (lz in 0 until CHUNK) {
                for (lx in 0 until CHUNK) {
                    val x = baseX + lx
                    val z = baseZ + lz
                    val local = ExpeditionSites.offsetToLocal(
                        x - center[0], z - center[2], facing
                    )
                    val u = local[0]
                    val v = local[1]
                    var lowest = Int.MAX_VALUE
                    for (dy in ExpeditionSites.dyMin(kind)..
                        ExpeditionSites.dyMax(kind)) {
                        val b = ExpeditionSites.blockAt(
                            kind, u, v, dy, facing
                        )
                        if (b == Mansion.LEAVE) continue
                        val y = baseY + dy
                        if (y < 1 || y >= HEIGHT) continue
                        data.setLocal(lx, y, lz, b)
                        if (dy < lowest) lowest = dy
                    }
                    if (surfaceKind && lowest != Int.MAX_VALUE) {
                        val ground = terrainHeightRaw(x, z) +
                            yOffset
                        var fy = baseY + lowest - 1
                        val floorY = maxOf(ground - 2, fy - 16)
                        while (fy > ground && fy >= floorY &&
                            fy >= 1
                        ) {
                            data.setLocal(
                                lx, fy, lz,
                                if (kind ==
                                    ExpeditionSites.TERRACE
                                ) {
                                    Blocks.DIRT
                                } else {
                                    Blocks.STONE
                                }
                            )
                            fy--
                        }
                    }
                }
            }
        }
    }

    /**
     * Kind of the expedition-site chest at (x, y, z),
     * or -1 when the cell is not a site chest.
     */
    fun siteChestKind(x: Int, y: Int, z: Int): Int {
        val center = siteNearRaw(x, z, 18) ?: return -1
        val local = ExpeditionSites.offsetToLocal(
            x - center[0], z - center[2], center[3]
        )
        val chest = ExpeditionSites.CHESTS[center[4]]
        return if (local[0] == chest[0] &&
            local[1] == chest[1] &&
            y - yOffset - center[1] == chest[2]
        ) {
            center[4]
        } else {
            -1
        }
    }

    /** Deterministic themed site chest loot (v4.3.0). */
    fun siteLoot(
        kind: Int, x: Int, y: Int, z: Int
    ): List<Pair<Int, Int>> {
        val loot = ArrayList<Pair<Int, Int>>()
        val r1 = hash3(x * 3 + 431, y, z * 3 - 223)
        val r2 = hash3(x * 5 - 239, y + 7, z * 5 + 251)
        val r3 = hash3(x * 7 + 257, y - 3, z * 7 + 263)
        when (kind) {
            ExpeditionSites.MINE -> {
                loot.add(Blocks.COAL.toInt() to 4 + (r1 * 6).toInt())
                loot.add(
                    Blocks.IRON_ORE.toInt() to 2 + (r2 * 4).toInt()
                )
                loot.add(Items.RAIL to 4 + (r3 * 6).toInt())
                loot.add(Blocks.TORCH.toInt() to 3 + (r1 * 4).toInt())
                loot.add(Items.BREAD to 2 + (r2 * 3).toInt())
                if (r3 < 0.4f) loot.add(Items.MINECART to 1)
            }
            ExpeditionSites.RUINS -> {
                loot.add(Blocks.CRYSTAL.toInt() to 1 + (r1 * 2).toInt())
                loot.add(Blocks.GOLD.toInt() to 2 + (r2 * 4).toInt())
                loot.add(Items.GLASS_CYAN to 2 + (r3 * 3).toInt())
                loot.add(Blocks.CORAL_PINK.toInt() to 2)
                loot.add(Items.COOKED_FISH to 2 + (r1 * 3).toInt())
            }
            ExpeditionSites.CRYSTAL -> {
                loot.add(Blocks.CRYSTAL.toInt() to 2 + (r1 * 3).toInt())
                loot.add(
                    Building.placedId(Items.LANTERN, 0) to
                        1 + (r2 * 2).toInt()
                )
                loot.add(
                    Blocks.SIGNAL_WIRE.toInt() to 4 + (r3 * 6).toInt()
                )
                loot.add(Blocks.TORCH.toInt() to 4)
                if (r2 < 0.45f) loot.add(Items.EMBER_CRYSTAL to 1)
            }
            ExpeditionSites.RIVER -> {
                loot.add(Items.COOKED_FISH to 2 + (r1 * 3).toInt())
                loot.add(Items.RAW_FISH to 2 + (r2 * 4).toInt())
                loot.add(
                    Building.placedId(Items.LANTERN, 0) to 1
                )
                loot.add(Items.BERRY_BREAD to 2 + (r3 * 3).toInt())
                loot.add(Blocks.REED.toInt() to 3 + (r1 * 4).toInt())
            }
            ExpeditionSites.SPRING -> {
                loot.add(Items.BERRY_BREAD to 3 + (r1 * 3).toInt())
                loot.add(Items.BREAD to 2 + (r2 * 3).toInt())
                loot.add(Items.BERRY to 3 + (r3 * 5).toInt())
                loot.add(
                    Building.placedId(Items.LANTERN, 0) to 1
                )
            }
            ExpeditionSites.SALT -> {
                loot.add(Blocks.SNOW.toInt() to 6 + (r1 * 6).toInt())
                loot.add(Blocks.GLASS.toInt() to 2 + (r2 * 3).toInt())
                loot.add(
                    Blocks.SANDSTONE.toInt() to 3 + (r3 * 4).toInt()
                )
                loot.add(Items.BREAD to 2 + (r1 * 2).toInt())
            }
            else -> {
                loot.add(Items.WHEAT_SEEDS to 4 + (r1 * 5).toInt())
                loot.add(Items.BERRY_SEEDS to 3 + (r2 * 4).toInt())
                loot.add(Items.WHEAT to 3 + (r3 * 4).toInt())
                loot.add(Items.BERRY_BREAD to 2 + (r1 * 3).toInt())
                loot.add(
                    Blocks.FLOWER_BLUE.toInt() to 2 + (r2 * 3).toInt()
                )
            }
        }
        return loot
    }

    /**
     * Deterministic chest loot for a chest at (x, y, z): item id to count.
     * Same seed and position always give the same loot.
     */
    fun lootFor(x: Int, y: Int, z: Int): List<Pair<Int, Int>> {
        val tier = mansionChestTier(x, y, z)
        if (tier > 0) return mansionLoot(x, y, z, tier)
        if (isTowerChest(x, y, z)) return towerLoot(x, y, z)
        val siteKind = siteChestKind(x, y, z)
        if (siteKind >= 0) return siteLoot(siteKind, x, y, z)
        val loot = ArrayList<Pair<Int, Int>>()
        val r1 = hash3(x * 3 + 17, y, z * 3 - 9)
        val r2 = hash3(x * 5 - 3, y + 7, z * 5 + 21)
        val r3 = hash3(x * 7 + 41, y - 3, z * 7 + 5)
        loot.add(Items.BERRY_BREAD to 1 + (r1 * 3).toInt())
        loot.add(
            (if (r2 < 0.5f) Blocks.COAL else Blocks.GOLD).toInt() to
                2 + (r2 * 5).toInt()
        )
        if (r3 < 0.45f) loot.add(Items.BERRY to 2 + (r3 * 6).toInt())
        if (r3 >= 0.8f) loot.add(Blocks.CRYSTAL.toInt() to 1)
        loot.add(Blocks.TORCH.toInt() to 2 + (r1 * 4).toInt())
        return loot
    }

    /**
     * Generated light sources (village campfires and house torches) near
     * a chunk, as (x, y, z, scale). Pure and deterministic, so the
     * renderer can brighten faces without scanning blocks.
     */
    fun structureLights(cx: Int, cz: Int): List<FloatArray> {
        val lights = ArrayList<FloatArray>()
        if (isDimension) {
            // Arrival-platform corner lamps glow like campfires.
            val spawn = spawnBlock()
            if (abs(cx * CHUNK + 8 - spawn[0]) < 40 &&
                abs(cz * CHUNK + 8 - spawn[2]) < 40
            ) {
                for ((dx, dz) in arrayOf(
                    intArrayOf(-3, -3), intArrayOf(3, -3),
                    intArrayOf(-3, 3), intArrayOf(3, 3)
                )) {
                    lights.add(
                        floatArrayOf(
                            spawn[0] + dx + 0.5f, spawn[1] + 1.5f,
                            spawn[2] + dz + 0.5f, 1.2f
                        )
                    )
                }
            }
            return lights
        }
        val baseX = cx * CHUNK
        val baseZ = cz * CHUNK
        val rx0 = Math.floorDiv(baseX - 32, 160)
        val rx1 = Math.floorDiv(baseX + CHUNK + 32, 160)
        val rz0 = Math.floorDiv(baseZ - 32, 160)
        val rz1 = Math.floorDiv(baseZ + CHUNK + 32, 160)
        for (rz in rz0..rz1) for (rx in rx0..rx1) {
            val center = villageCenterRaw(rx, rz) ?: continue
            // No village light can reach this chunk from farther
            // than 30 blocks out (house lights sit <=16.5 from
            // the centre, torch reach <=11.5); the mesher's
            // near-filter would drop them all anyway (v1.37.0).
            if (!stampReaches(center[0], center[2], baseX, baseZ, 30)) {
                continue
            }
            lights.add(
                floatArrayOf(
                    center[0] + 0.5f,
                    center[1] + yOffset + 1.5f,
                    center[2] + 0.5f, 1.5f
                )
            )
            for (house in villageHousesRaw(center)) {
                if (house[1] <= SEA + 1) continue
                lights.add(
                    floatArrayOf(
                        house[0] + 1.5f,
                        house[1] + yOffset + 1.5f,
                        house[2] + 1.5f, 1f
                    )
                )
            }
            // Square lamp posts (v1.37.0): same lantern cells
            // the v11 stamp places, so the plaza really lights.
            for (lamp in villageLampPositions(center)) {
                lights.add(
                    floatArrayOf(
                        lamp[0] + 0.5f,
                        lamp[1] + yOffset + 0.5f,
                        lamp[2] + 0.5f, 1f
                    )
                )
            }
        }
        // Mansion torches/lanterns (v1.86.0): same spots
        // the stamp places, only for chunks the manor can
        // reach; the mesher's near-filter caps the rest.
        if (generatorVersion >= 14) {
            val mansion = mansionNearRaw(
                baseX + CHUNK / 2, baseZ + CHUNK / 2, 72
            )
            if (mansion != null) {
                val plan = Mansion.plan(mansion[4])
                for (light in plan.lights) {
                    val off = Mansion.localToOffset(
                        light[0], light[1], mansion[3]
                    )
                    val lx = mansion[0] + off[0]
                    val lz = mansion[2] + off[1]
                    if ((lx >= baseX - 16 && lx < baseX + CHUNK + 16) &&
                        (lz >= baseZ - 16 && lz < baseZ + CHUNK + 16)
                    ) {
                        lights.add(
                            floatArrayOf(
                                lx + 0.5f,
                                mansion[1] + yOffset + light[2] + 0.5f,
                                lz + 0.5f, 1f
                            )
                        )
                    }
                }
            }
        }
        // Watchtower lamp/torches (v4.2.0), same spots
        // the stamp places.
        if (generatorVersion >= 16) {
            val tower = towerNearRaw(
                baseX + CHUNK / 2, baseZ + CHUNK / 2, 40
            )
            if (tower != null) {
                for (light in Watchtower.LIGHTS) {
                    val off = Watchtower.localToOffset(
                        light[0], light[1], tower[3]
                    )
                    val lx = tower[0] + off[0]
                    val lz = tower[2] + off[1]
                    if ((lx >= baseX - 16 && lx < baseX + CHUNK + 16) &&
                        (lz >= baseZ - 16 && lz < baseZ + CHUNK + 16)
                    ) {
                        lights.add(
                            floatArrayOf(
                                lx + 0.5f,
                                tower[1] + yOffset + light[2] + 0.5f,
                                lz + 0.5f, 1.2f
                            )
                        )
                    }
                }
            }
        }
        // Expedition site lamps/torches (v4.3.0), same
        // spots the stamp places.
        if (generatorVersion >= 17) {
            val site = siteNearRaw(
                baseX + CHUNK / 2, baseZ + CHUNK / 2, 40
            )
            if (site != null) {
                for (light in
                    ExpeditionSites.LIGHTS[site[4]]) {
                    val off = ExpeditionSites.localToOffset(
                        light[0], light[1], site[3]
                    )
                    val lx = site[0] + off[0]
                    val lz = site[2] + off[1]
                    if ((lx >= baseX - 16 && lx < baseX + CHUNK + 16) &&
                        (lz >= baseZ - 16 && lz < baseZ + CHUNK + 16)
                    ) {
                        lights.add(
                            floatArrayOf(
                                lx + 0.5f,
                                site[1] + yOffset + light[2] +
                                    0.5f,
                                lz + 0.5f, 1.1f
                            )
                        )
                    }
                }
            }
        }
        return lights
    }

    /** Giant tree: 2x2 trunk, layered wide canopy. Deterministic. */
    /** Giant mushroom (v9 mushroom isle): pale stem, spotted cap. */
    private fun plantMushroom(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        x: Int, baseY: Int, z: Int
    ) {
        fun put(px: Int, py: Int, pz: Int, b: Int, onlyAir: Boolean) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 0 || py >= HEIGHT) return
            val i = (py * CHUNK + lz) * CHUNK + lx
            if (onlyAir && data[i] != Blocks.AIR) return
            data[i] = b
        }
        val stem = 3 + (hash2(x * 7 + 3, z * 7 + 9) * 3f).toInt()
        for (dy in 0 until stem) {
            put(x, baseY + dy, z, Blocks.WOOL, onlyAir = false)
        }
        for (dy in stem - 1..stem + 1) {
            val r = if (dy == stem + 1) 1 else 2
            for (dx in -r..r) for (dz in -r..r) {
                if (dx == 0 && dz == 0 && dy < stem) continue
                if (abs(dx) == r && abs(dz) == r &&
                    hash3(x + dx, baseY + dy, z + dz) < 0.5f
                ) {
                    continue
                }
                put(
                    x + dx, baseY + dy, z + dz,
                    Blocks.MUSHROOM_CAP, onlyAir = true
                )
            }
        }
    }

    /**
     * Ecosystem stamps (v9): bamboo groves, stone-forest pillars,
     * oasis ruins, wetland reed beds, meadow flower drifts and
     * glacier ice spikes. Deterministic hash placement with a
     * margin so border pieces agree from both sides; pillar and
     * ruin scale follows the exaggeration factor.
     */
    private fun stampEco(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        sampler: GridSampler,
        spawn: IntArray
    ) {
        if (generatorVersion < 9) return
        fun put(px: Int, py: Int, pz: Int, b: Int, onlyAir: Boolean = true) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 0 || py >= HEIGHT) return
            val i = (py * CHUNK + lz) * CHUNK + lx
            if (onlyAir && data[i] != Blocks.AIR) return
            data[i] = b
        }
        val ex = ecoEx
        if (generatorVersion >= 13) {
            stampStoneForest(data, baseX, baseZ, sampler, spawn)
        }
        // v10 (v1.27.0): denser ground cover so each ecosystem
        // reads at a glance; v9 thresholds unchanged.
        val v10 = generatorVersion >= 10
        val bambooAt = when {
            // Bamboo grove (v6.190.0, gen v58):
            // denser signature stalks.
            generatorVersion >= 58 -> 0.74f
            v10 -> 0.78f
            else -> 0.90f
        }
        val reedAt = when {
            // Wetland/swamp reeds (v6.193.0,
            // gen v59): denser shoreline reeds.
            // ecoCut derives from reedAt, so the
            // early-reject follows automatically.
            generatorVersion >= 59 -> 0.72f
            v10 -> 0.76f
            else -> 0.86f
        }
        val meadowAt = when {
            generatorVersion >= 56 -> 0.78f
            v10 -> 0.82f
            else -> 0.90f
        }
        val groveAt = when {
            // Cherry/maple understory (v6.187.0,
            // gen v57): denser grove floor.
            generatorVersion >= 57 -> 0.82f
            v10 -> 0.86f
            else -> 0.93f
        }
        val shroomAt = when {
            // Mushroom isle (v6.190.0, gen v58):
            // denser signature mushrooms.
            generatorVersion >= 58 -> 0.76f
            v10 -> 0.80f
            else -> 0.90f
        }
        // v19 ground bonus tops out at +0.09, so the
        // early-reject widens by exactly that; older
        // generators keep the exact old cut.
        val ecoCut = hashRawCutoffAbove(
            if (generatorVersion >= 19) {
                reedAt - 0.09f
            } else {
                reedAt
            }
        )
        for (gz in baseZ - 3 until baseZ + CHUNK + 3) {
            for (gx in baseX - 3 until baseX + CHUNK + 3) {
                // Hash early-reject (v1.45.0): reedAt is the
                // loosest threshold of every branch below in
                // both v9 and v10, so most origins skip the
                // height/biome reads. Same branches, same
                // values. Integer form since v1.97.0.
                val rollRaw = hash2Raw(gx * 67 + 29, gz * 67 + 31)
                if (rollRaw <= ecoCut) continue
                val rawRoll = hashRawToFloat(rollRaw)
                val hi = sampler.height(gx, gz)
                if (abs(gx - spawn[0]) < 4 && abs(gz - spawn[2]) < 4) {
                    continue
                }
                val biome = sampler.biome(gx, gz)
                // Aspect/understory (v4.6.0, generator
                // v19): cover density and species follow
                // moisture, riverbank and slope aspect.
                // Neutral values before v19 keep every
                // branch below bit-identical.
                val sunlit = if (generatorVersion >= 19) {
                    Nature19.sunlit(
                        hi - sampler.height(gx + 1, gz),
                        hi - sampler.height(gx, gz + 1)
                    )
                } else {
                    0.5f
                }
                val moist = if (generatorVersion >= 19) {
                    Nature19.adjustedMoisture(
                        Nature18.moisture(
                            sampler.humidity(gx, gz),
                            sampler.river(gx, gz), hi, SEA
                        ),
                        sunlit
                    )
                } else {
                    0.5f
                }
                val roll = if (generatorVersion >= 19) {
                    (rawRoll + Nature19.groundBonus(
                        moist, sunlit,
                        Nature18.riparian(
                            sampler.river(gx, gz), hi, SEA
                        )
                    )).coerceAtMost(0.999f)
                } else {
                    rawRoll
                }
                // Reed fringe (v19): low river banks
                // outside the wetlands grow reeds where
                // the v18 green belt runs.
                var reedPlaced = false
                if (generatorVersion >= 19 &&
                    biome != Survival.Biome.DESERT &&
                    biome != Survival.Biome.VOLCANO &&
                    biome != Survival.Biome.GLACIER &&
                    biome != Survival.Biome.SALT_FLAT &&
                    biome != Survival.Biome.BLACK_SAND &&
                    biome != Survival.Biome.GOBI &&
                    biome != Survival.Biome.BADLANDS &&
                    biome != Survival.Biome.CANYON &&
                    biome != Survival.Biome.STONE_FOREST &&
                    biome != Survival.Biome.REEF &&
                    biome != Survival.Biome.SNOW &&
                    biome != Survival.Biome.MUSHROOM_ISLE &&
                    biome != Survival.Biome.WETLAND &&
                    biome != Survival.Biome.SWAMP &&
                    biome != Survival.Biome.MANGROVE
                ) {
                    val fringe = Nature19.reedFringe(
                        sampler.river(gx, gz), hi, SEA, moist
                    )
                    if (fringe > 0f &&
                        roll > 0.97f - 0.25f * fringe
                    ) {
                        put(gx, hi + 1, gz, Blocks.REED)
                        if (roll > 0.985f) {
                            put(gx, hi + 2, gz, Blocks.REED)
                        }
                        reedPlaced = true
                    }
                }
                if (!reedPlaced) when (biome) {
                    Survival.Biome.BAMBOO -> if (hi > SEA && roll > bambooAt) {
                        val tall = 3 + (roll * 40f).toInt() % 4
                        for (dy in 1..tall) {
                            put(gx, hi + dy, gz, Blocks.BAMBOO)
                        }
                    }
                    Survival.Biome.STONE_FOREST -> if (
                        generatorVersion < 13 && hi > SEA &&
                        roll > 0.965f - 0.012f * ex
                    ) {
                        val tall = (6 + roll * 90f % (10f + 12f * ex))
                            .toInt()
                        for (dy in 1..tall) {
                            put(
                                gx, hi + dy, gz,
                                if (dy % 4 == 0) Blocks.GRAVEL
                                else Blocks.STONE,
                                onlyAir = false
                            )
                        }
                        put(gx, hi + tall + 1, gz, Blocks.GRAVEL)
                    }
                    Survival.Biome.WETLAND -> if (hi >= SEA &&
                        hi <= SEA + 3 && roll > reedAt
                    ) {
                        put(gx, hi + 1, gz, Blocks.REED)
                        if (roll > 0.95f) put(gx, hi + 2, gz, Blocks.REED)
                    }
                    Survival.Biome.MEADOW -> if (hi > SEA + 1 &&
                        roll + if (generatorVersion >= 20) {
                            Nature20.alpineBloom(hi, SEA, moist)
                        } else {
                            0f
                        } > meadowAt
                    ) {
                        put(
                            gx, hi + 1, gz,
                            when {
                                roll > 0.97f -> Blocks.FLOWER_YELLOW
                                roll > 0.94f -> Blocks.FLOWER_BLUE
                                roll > 0.92f -> Blocks.FLOWER
                                else -> Blocks.GRASS_TUFT
                            }
                        )
                    }
                    Survival.Biome.CHERRY -> if (hi > SEA + 1 &&
                        roll > groveAt
                    ) {
                        put(
                            gx, hi + 1, gz,
                            if (generatorVersion >= 19 &&
                                moist > 0.6f && roll > 0.97f
                            ) {
                                Blocks.BERRY_BUSH
                            } else {
                                Blocks.FLOWER
                            }
                        )
                    }
                    Survival.Biome.MAPLE -> if (hi > SEA + 1 &&
                        roll > groveAt
                    ) {
                        put(
                            gx, hi + 1, gz,
                            if (generatorVersion >= 19 &&
                                moist > 0.6f && roll > 0.96f
                            ) {
                                Blocks.MUSHROOM_BROWN
                            } else {
                                Blocks.DEAD_BUSH
                            }
                        )
                    }
                    Survival.Biome.GLACIER -> if (hi > SEA &&
                        roll > when {
                            generatorVersion >= 63 -> {
                                // Glacier pillars
                                // (v6.205.0, gen v63):
                                // denser still.
                                0.88f
                            }
                            generatorVersion >= 49 -> {
                                // Glacier pillars
                                // (v6.163.0, gen v49).
                                0.92f
                            }
                            else -> 0.955f
                        }
                    ) {
                        val tall = 2 + (roll * 60f).toInt() % 4
                        for (dy in 1..tall) {
                            put(gx, hi + dy, gz, Blocks.ICE)
                        }
                    }
                    Survival.Biome.OASIS -> if (
                        generatorVersion >= 46 &&
                        hi >= SEA && hi <= SEA + 2 &&
                        roll > if (
                            generatorVersion >= 60
                        ) {
                            // Oasis shore (v6.196.0,
                            // gen v60): denser reeds.
                            0.78f
                        } else {
                            0.82f
                        }
                    ) {
                        // Oasis shore (v6.154.0, gen v46):
                        // reeds at the water edge, two
                        // tall on the best rolls.
                        put(gx, hi + 1, gz, Blocks.REED)
                        if (roll > 0.95f) {
                            put(gx, hi + 2, gz, Blocks.REED)
                        }
                    } else if (
                        generatorVersion >= 46 &&
                        hi > SEA + 2 && roll > 0.90f &&
                        roll <= 0.9985f
                    ) {
                        put(
                            gx, hi + 1, gz,
                            Blocks.GRASS_TUFT
                        )
                    } else if (hi > SEA &&
                        roll > 0.9985f
                    ) {
                        // Sandstone ruin: broken walls + chest.
                        for (dx in -2..2) for (dz in -2..2) {
                            if (abs(dx) != 2 && abs(dz) != 2) continue
                            val wallH = 1 +
                                (hash2(gx + dx * 3, gz + dz * 3) * 3f)
                                    .toInt()
                            for (dy in 1..wallH) {
                                put(
                                    gx + dx, hi + dy, gz + dz,
                                    Blocks.SANDSTONE, onlyAir = false
                                )
                            }
                        }
                        put(gx, hi + 1, gz, Blocks.CHEST, onlyAir = false)
                        put(
                            gx + 1, hi + 1, gz, Blocks.TORCH,
                            onlyAir = false
                        )
                    }
                    Survival.Biome.MUSHROOM_ISLE -> if (hi > SEA &&
                        roll > shroomAt
                    ) {
                        put(
                            gx, hi + 1, gz,
                            if (roll > 0.95f) Blocks.MUSHROOM_RED
                            else Blocks.MUSHROOM_BROWN
                        )
                    }
                    // 32-ecosystem ground cover (v15).
                    Survival.Biome.FLOWER_PLAINS -> if (
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 56
                        ) {
                            // Flower plains (v6.184.0,
                            // gen v56): denser blooms,
                            // five-colour mix same.
                            0.76f
                        } else {
                            0.80f
                        }
                    ) {
                        put(
                            gx, hi + 1, gz,
                            when {
                                roll > 0.95f -> Blocks.FLOWER
                                roll > 0.90f -> Blocks.FLOWER_YELLOW
                                roll > 0.86f -> Blocks.FLOWER_BLUE
                                roll > 0.83f -> Blocks.RAIN_FLOWER
                                else -> Blocks.GRASS_TUFT
                            }
                        )
                    }
                    Survival.Biome.GRASSLAND -> if (
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 55
                        ) {
                            // Grassland floor (v6.181.0,
                            // gen v55): denser tufts,
                            // yellow-flower mix same.
                            0.78f
                        } else {
                            0.82f
                        }
                    ) {
                        put(
                            gx, hi + 1, gz,
                            if (roll > 0.97f) Blocks.FLOWER_YELLOW
                            else Blocks.GRASS_TUFT
                        )
                    }
                    Survival.Biome.SAVANNA -> if (
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 65
                        ) {
                            // Savanna floor (v6.211.0,
                            // gen v65): denser still,
                            // same dead-brush mix.
                            0.80f
                        } else if (
                            generatorVersion >= 51
                        ) {
                            // Savanna floor (v6.169.0,
                            // gen v51): denser tufts,
                            // same dead-brush mix.
                            0.84f
                        } else {
                            0.88f
                        }
                    ) {
                        put(
                            gx, hi + 1, gz,
                            if (roll > if (
                                    generatorVersion >= 19 &&
                                    moist < 0.3f
                                ) {
                                    0.93f
                                } else {
                                    0.96f
                                }
                            ) {
                                Blocks.DEAD_BUSH
                            } else {
                                Blocks.GRASS_TUFT
                            }
                        )
                    }
                    Survival.Biome.OAK_FOREST -> if (
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 65
                        ) {
                            // Oak understory (v6.211.0,
                            // gen v65): denser still,
                            // same berry/mushroom mix.
                            0.82f
                        } else if (
                            generatorVersion >= 50
                        ) {
                            // Oak understory (v6.166.0,
                            // gen v50): denser floor,
                            // same berry/mushroom mix.
                            0.86f
                        } else {
                            0.90f
                        }
                    ) {
                        put(
                            gx, hi + 1, gz,
                            when {
                                roll > 0.97f ->
                                    Blocks.BERRY_BUSH
                                generatorVersion >= 19 &&
                                    moist > 0.62f &&
                                    roll > 0.955f ->
                                    Blocks.MUSHROOM_BROWN
                                else -> Blocks.GRASS_TUFT
                            }
                        )
                    }
                    Survival.Biome.CONIFER_FOREST -> if (
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 64
                        ) {
                            // Conifer floor (v6.208.0,
                            // gen v64): denser snow
                            // layer, shade term same.
                            0.88f - (0.5f - sunlit) * 0.08f
                        } else if (
                            generatorVersion >= 19
                        ) {
                            // Shaded conifer floor holds
                            // its snow layer longer.
                            0.92f - (0.5f - sunlit) * 0.08f
                        } else {
                            0.92f
                        }
                    ) {
                        put(
                            gx, hi + 1, gz,
                            if (generatorVersion >= 50 &&
                                roll > 0.97f
                            ) {
                                // Conifer mushrooms
                                // (v6.166.0, gen v50):
                                // brown caps in the
                                // snow-layer floor.
                                Blocks.MUSHROOM_BROWN
                            } else {
                                Blocks.SNOW_LAYER
                            }
                        )
                    }
                    Survival.Biome.TUNDRA -> if (
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 64
                        ) {
                            // Tundra floor (v6.208.0,
                            // gen v64): denser still,
                            // same brush mix.
                            0.82f
                        } else if (
                            generatorVersion >= 51
                        ) {
                            // Tundra floor (v6.169.0,
                            // gen v51): denser snow
                            // layer, same brush mix.
                            0.86f
                        } else {
                            0.90f
                        }
                    ) {
                        put(
                            gx, hi + 1, gz,
                            if (roll > 0.96f) Blocks.DEAD_BUSH
                            else Blocks.SNOW_LAYER
                        )
                    }
                    Survival.Biome.SWAMP -> if (
                        hi >= SEA && hi <= SEA + 3 &&
                        roll > reedAt
                    ) {
                        put(gx, hi + 1, gz, Blocks.REED)
                        if (roll > 0.95f) {
                            put(gx, hi + 2, gz, Blocks.REED)
                        }
                    }
                    Survival.Biome.GOBI -> if (
                        generatorVersion >= 47 &&
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 54
                        ) {
                            // Gobi brush (v6.178.0,
                            // gen v54): denser dead
                            // brush on the gravel.
                            0.86f
                        } else {
                            0.90f
                        }
                    ) {
                        // Gobi floor (v6.157.0, gen
                        // v47): dead brush, cactus on
                        // the best rolls.
                        put(
                            gx, hi + 1, gz,
                            if (roll > 0.97f) {
                                Blocks.CACTUS
                            } else {
                                Blocks.DEAD_BUSH
                            }
                        )
                    } else if (
                        hi > SEA + 1 && roll > 0.96f
                    ) {
                        put(gx, hi + 1, gz, Blocks.DEAD_BUSH)
                    }
                    Survival.Biome.BADLANDS -> if (
                        generatorVersion >= 47 &&
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 54
                        ) {
                            // Badlands brush (v6.178.0,
                            // gen v54): denser dead
                            // brush, agave mix same.
                            0.86f
                        } else {
                            0.90f
                        }
                    ) {
                        // Badlands floor (v6.157.0,
                        // gen v47): dead brush, agave
                        // rosettes on the best rolls.
                        put(
                            gx, hi + 1, gz,
                            if (roll > 0.97f) {
                                Blocks.CANYON_AGAVE
                            } else {
                                Blocks.DEAD_BUSH
                            }
                        )
                    } else if (
                        hi > SEA + 1 && roll > 0.96f
                    ) {
                        put(gx, hi + 1, gz, Blocks.DEAD_BUSH)
                    }
                    Survival.Biome.SALT_FLAT -> if (
                        generatorVersion >= 48 &&
                        hi > SEA && roll > if (
                            generatorVersion >= 62
                        ) {
                            // Salt crystals (v6.202.0,
                            // gen v62): denser.
                            0.90f
                        } else {
                            0.94f
                        }
                    ) {
                        // Salt crystals (v6.160.0,
                        // gen v48): clusters on the
                        // best rolls, singles else.
                        put(gx, hi + 1, gz, Blocks.CRYSTAL)
                        if (roll > 0.985f) {
                            put(
                                gx, hi + 2, gz,
                                Blocks.CRYSTAL
                            )
                        }
                    } else if (
                        hi > SEA && roll > 0.985f
                    ) {
                        put(gx, hi + 1, gz, Blocks.CRYSTAL)
                    }
                    Survival.Biome.BLACK_SAND -> if (
                        hi > SEA && roll > 0.97f
                    ) {
                        val tall = 2 + (roll * 60f).toInt() % 3
                        for (dy in 1..tall) {
                            put(gx, hi + dy, gz, Blocks.BASALT)
                        }
                    } else if (
                        generatorVersion >= 48 &&
                        hi > SEA && roll > if (
                            generatorVersion >= 62
                        ) {
                            // Black-sand brush
                            // (v6.202.0, gen v62):
                            // denser.
                            0.88f
                        } else {
                            0.92f
                        }
                    ) {
                        // Black-sand brush (v6.160.0,
                        // gen v48): dead brush between
                        // the basalt pillars.
                        put(gx, hi + 1, gz, Blocks.DEAD_BUSH)
                    }
                    // Volcano lava scattered over the whole
                    // cone (v15): flow traces and pools on
                    // the flanks, not only the crater cap.
                    Survival.Biome.VOLCANO -> if (
                        generatorVersion >= 15 && hi > SEA + 3 &&
                        roll > 0.965f
                    ) {
                        put(
                            gx, hi, gz, Blocks.LAVA,
                            onlyAir = false
                        )
                        put(
                            gx, hi + 1, gz, Blocks.EMBER_ROCK
                        )
                    } else if (
                        generatorVersion >= 49 &&
                        hi > SEA + 3 && roll > if (
                            generatorVersion >= 63
                        ) {
                            // Volcano embers
                            // (v6.205.0, gen v63):
                            // denser.
                            0.90f
                        } else {
                            0.94f
                        }
                    ) {
                        // Volcano embers (v6.163.0,
                        // gen v49): ember rocks between
                        // the lava pits, no new lava.
                        put(
                            gx, hi + 1, gz, Blocks.EMBER_ROCK
                        )
                    }
                    // Signature plants (v6.148.0,
                    // generator v44 only; older saves
                    // keep these biomes bare here).
                    Survival.Biome.PLAINS -> if (
                        generatorVersion >= 44 &&
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 55
                        ) {
                            // Plains floor (v6.181.0,
                            // gen v55): denser clover
                            // and tufts at spawn.
                            0.82f
                        } else {
                            0.86f
                        }
                    ) {
                        put(
                            gx, hi + 1, gz,
                            if (roll > 0.93f) {
                                Blocks.CLOVER_PATCH
                            } else {
                                Blocks.GRASS_TUFT
                            }
                        )
                    }
                    Survival.Biome.DESERT -> if (
                        generatorVersion >= 44 &&
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 52
                        ) {
                            // Desert blooms (v6.172.0,
                            // gen v52): denser signature
                            // flowers on the sand.
                            0.90f
                        } else {
                            0.94f
                        }
                    ) {
                        put(gx, hi + 1, gz, Blocks.DESERT_BLOOM)
                    }
                    Survival.Biome.SNOW -> if (
                        generatorVersion >= 44 &&
                        hi > SEA && roll > if (
                            generatorVersion >= 52
                        ) {
                            // Snowdrops (v6.172.0,
                            // gen v52): denser signature
                            // bells on the snow.
                            0.88f
                        } else {
                            0.92f
                        }
                    ) {
                        put(gx, hi + 1, gz, Blocks.SNOWDROP)
                    }
                    Survival.Biome.CANYON -> if (
                        generatorVersion >= 44 &&
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 53
                        ) {
                            // Canyon agave (v6.175.0,
                            // gen v53): denser rosettes
                            // on the canyon floor.
                            0.88f
                        } else {
                            0.92f
                        }
                    ) {
                        put(gx, hi + 1, gz, Blocks.CANYON_AGAVE)
                    }
                    // Jungle/mangrove floor (v6.150.0,
                    // generator v45 only; older saves
                    // keep these biomes bare here).
                    Survival.Biome.JUNGLE -> if (
                        generatorVersion >= 45 &&
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 60
                        ) {
                            // Jungle floor (v6.196.0,
                            // gen v60): denser big
                            // leaves and berries.
                            0.80f
                        } else {
                            0.84f
                        }
                    ) {
                        put(
                            gx, hi + 1, gz,
                            if (roll > 0.94f) {
                                Blocks.BERRY_BUSH
                            } else {
                                Blocks.BIG_LEAF
                            }
                        )
                    }
                    Survival.Biome.MANGROVE -> if (
                        generatorVersion >= 45 &&
                        hi >= SEA && hi <= SEA + 3 &&
                        roll > if (
                            generatorVersion >= 61
                        ) {
                            // Mangrove shore (v6.199.0,
                            // gen v61): denser roots
                            // and reeds.
                            0.74f
                        } else {
                            0.78f
                        }
                    ) {
                        if (roll > 0.93f && hi > SEA + 1) {
                            put(
                                gx, hi + 1, gz,
                                Blocks.MANGROVE_ROOT
                            )
                        } else {
                            put(gx, hi + 1, gz, Blocks.REED)
                            if (roll > 0.95f) {
                                put(
                                    gx, hi + 2, gz,
                                    Blocks.REED
                                )
                            }
                        }
                    }
                    // Rainforest understory (v6.154.0,
                    // generator v46 only; older saves
                    // keep the rainforest floor bare).
                    Survival.Biome.RAINFOREST -> if (
                        generatorVersion >= 46 &&
                        hi > SEA + 1 && roll > if (
                            generatorVersion >= 61
                        ) {
                            // Rainforest floor
                            // (v6.199.0, gen v61):
                            // denser understory.
                            0.78f
                        } else {
                            0.82f
                        }
                    ) {
                        put(
                            gx, hi + 1, gz,
                            when {
                                roll > 0.97f ->
                                    Blocks.BERRY_BUSH
                                roll > 0.92f ->
                                    Blocks.RAIN_FLOWER
                                else -> Blocks.BIG_LEAF
                            }
                        )
                    }
                    else -> Unit
                }
            }
        }
    }

    /**
     * Stone-forest spires (v1.77.0, generator v13 only):
     * one candidate per 11x11 layout cell, cluster mask
     * leaves whole 33x33 blocks open, chunky tapered
     * pillars in three height bands, occasional low
     * boulders on the open ground. Enumerating layout
     * cells (about 4 per chunk) replaces the old
     * per-cell dice, so generation and mesh faces both
     * drop. Border pieces agree from both sides because
     * the candidate depends only on its layout cell.
     */
    private fun stampStoneForest(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        sampler: GridSampler,
        spawn: IntArray
    ) {
        fun put(px: Int, py: Int, pz: Int, b: Int) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 0 || py >= HEIGHT) return
            data[(py * CHUNK + lz) * CHUNK + lx] = b
        }
        val ex = ecoEx
        val cell = StoneForest.CELL
        val cx0 = Math.floorDiv(baseX - 3, cell)
        val cx1 = Math.floorDiv(baseX + CHUNK + 2, cell)
        val cz0 = Math.floorDiv(baseZ - 3, cell)
        val cz1 = Math.floorDiv(baseZ + CHUNK + 2, cell)
        for (cz in cz0..cz1) for (cx in cx0..cx1) {
            val bx = Math.floorDiv(cx, StoneForest.CLUSTER_CELLS)
            val bz = Math.floorDiv(cz, StoneForest.CLUSTER_CELLS)
            val active = StoneForest.clusterActive(
                hash2(bx * 131 + 7001, bz * 131 + 7013)
            )
            val pillar = active && hash2(
                cx * 137 + 7027, cz * 137 + 7039
            ) <= StoneForest.existProb(ex)
            val boulder = !active && StoneForest.boulderAt(
                hash2(cx * 139 + 7057, cz * 139 + 7069)
            )
            if (!pillar && !boulder) continue
            val ox = cx * cell + StoneForest.jitter(
                hash2(cx * 149 + 7079, cz * 149 + 7103)
            )
            val oz = cz * cell + StoneForest.jitter(
                hash2(cx * 151 + 7121, cz * 151 + 7127)
            )
            if (ox < baseX - 3 || ox > baseX + CHUNK + 2 ||
                oz < baseZ - 3 || oz > baseZ + CHUNK + 2
            ) {
                continue
            }
            if (abs(ox - spawn[0]) < 7 &&
                abs(oz - spawn[2]) < 7
            ) {
                continue
            }
            val hi = sampler.height(ox, oz)
            if (hi <= SEA) continue
            if (sampler.biome(ox, oz) !=
                Survival.Biome.STONE_FOREST
            ) {
                continue
            }
            if (boulder) {
                val wide = 2 + (hash2(
                    cx * 157 + 7151, cz * 157 + 7159
                ) * 2f).toInt().coerceIn(0, 1)
                for (dx in 0 until wide) {
                    for (dz in 0 until wide) {
                        put(ox + dx, hi + 1, oz + dz, Blocks.STONE)
                        if (dx == 0 && dz == 0) {
                            put(
                                ox, hi + 2, oz, Blocks.GRAVEL
                            )
                        }
                    }
                }
                continue
            }
            val tall = StoneForest.height(
                hash2(cx * 163 + 7177, cz * 163 + 7187),
                hash2(cx * 167 + 7193, cz * 167 + 7207),
                ex
            )
            val shape = StoneForest.shape(
                hash2(cx * 173 + 7211, cz * 173 + 7213)
            )
            val phase = (hash2(
                cx * 179 + 7219, cz * 179 + 7229
            ) * 5f).toInt().coerceIn(0, 4)
            // Base buried 2 into the ground so spires on
            // a slope never float; gravel strata bands
            // every 5 with a per-pillar phase.
            for (dy in -2..tall) {
                val cells = StoneForest.cellsAt(
                    shape, dy.coerceAtLeast(0), tall
                )
                val band = dy > 0 && (dy + phase) % 5 == 0
                val block = if (band) {
                    Blocks.GRAVEL
                } else {
                    Blocks.STONE
                }
                for ((dx, dz) in cells) {
                    put(ox + dx, hi + dy, oz + dz, block)
                }
            }
            put(ox, hi + tall + 1, oz, Blocks.GRAVEL)
        }
    }

    /**
     * Family tree (v5.6.0, generator v28): one of
     * the 28 surface families planted by shape,
     * age and cause (moisture/aspect/slope).
     * Canopy layers mix main leaf, accent leaf and
     * glowing points; the understory ring carries
     * the family's unique plant and saplings.
     * Deterministic from origin hashes, so chunk
     * borders agree from both sides.
     */
    private fun plantFamilyTree(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        x: Int, baseY: Int, z: Int,
        biome: Survival.Biome, moisture: Float,
        sunlit: Float, slope: Int,
        neighbourHeights: IntArray
    ) {
        fun put(px: Int, py: Int, pz: Int, b: Int, onlyAir: Boolean = true) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 0 || py >= HEIGHT) return
            val i = (py * CHUNK + lz) * CHUNK + lx
            if (onlyAir && data[i] != Blocks.AIR) return
            data[i] = b
        }
        val family = Nature28.familyOf(biome)
        val ageRoll = hash2(x * 71 + 13, z * 71 + 17)
        val age = Nature28.ageClass(ageRoll)
        val trunk = Nature28.trunkHeight(
            family, age, moisture, sunlit, slope,
            hash2(x * 73 + 19, z * 73 + 23)
        )
        val radius = Nature28.canopyRadius(family, age, moisture)
        val trunkBlock = when (family.shape) {
            Nature28.BAMBOO_CLUSTER -> Blocks.BAMBOO
            Nature28.CRYSTAL_CLUSTER -> Blocks.CRYSTAL
            else -> if (generatorVersion >= 37) {
                Plants.trunkBlockFor(biome)
            } else if (biome == Survival.Biome.VOLCANO ||
                biome == Survival.Biome.BLACK_SAND
            ) {
                Blocks.BASALT
            } else {
                Blocks.LOG
            }
        }
        val glowBlock = if (
            family.understory == Blocks.GLOW_MUSHROOM
        ) {
            Blocks.GLOW_MUSHROOM
        } else {
            Blocks.GLOW_BLOOM
        }
        fun canopyCell(px: Int, py: Int, pz: Int) {
            if (family.leaf == Blocks.AIR) return
            val h = hash3(px * 3 + 1, py, pz * 3 + 7)
            val block = when {
                h < family.glow -> glowBlock
                h < family.glow + 0.16f &&
                    (family.accent == Blocks.LEAVES ||
                        family.accent == Blocks.LEAVES_DARK ||
                        family.accent == Blocks.LEAVES_LIGHT ||
                        family.accent == Blocks.CHERRY_LEAVES ||
                        family.accent == Blocks.MAPLE_LEAVES ||
                        family.accent == Blocks.SNOW ||
                        family.accent == Blocks.ICE ||
                        family.accent == Blocks.MUSHROOM_RED ||
                        family.accent == Blocks.EMBER_ORE ||
                        family.accent == Blocks.GLOW_BLOOM) ->
                    family.accent
                else -> family.leaf
            }
            put(px, py, pz, block)
        }
        fun disc(cy: Int, r: Int, droop: Int = 0) {
            for (dx in -r..r) for (dz in -r..r) {
                if (dx == 0 && dz == 0 && cy <= baseY + trunk) {
                    continue
                }
                val edge = maxOf(abs(dx), abs(dz)) == r
                if (edge && abs(dx) == r && abs(dz) == r &&
                    hash3(x + dx, cy, z + dz) < 0.6f
                ) {
                    continue
                }
                canopyCell(x + dx, cy, z + dz)
                // Fluffy canopy (v6.9.0): sparse leaf
                // tufts one cell past the disc edge so
                // crowns stop looking knife-cut.
                if (edge && generatorVersion >= 37 &&
                    hash3(x + dx * 7, cy * 3, z + dz * 7) <
                    Plants.FLUFF_CHANCE
                ) {
                    val fx = x + dx + when {
                        dx == r -> 1; dx == -r -> -1; else -> 0
                    }
                    val fz = z + dz + when {
                        dz == r -> 1; dz == -r -> -1; else -> 0
                    }
                    canopyCell(fx, cy, fz)
                }
                if (droop > 0 && edge) {
                    for (i in 1..droop) {
                        if (hash3(
                                x + dx * 5, cy - i, z + dz * 5
                            ) > 0.35f
                        ) {
                            canopyCell(x + dx, cy - i, z + dz)
                        }
                    }
                }
            }
        }
        if (age == 0 && family.shape != Nature28.SNAG &&
            family.shape != Nature28.CRYSTAL_CLUSTER
        ) {
            // Sapling: a sprout block, or a 2-trunk
            // miniature with a leaf tuft.
            if (trunk <= 1) {
                put(x, baseY, z, Blocks.TREE_SAPLING, false)
            } else {
                put(x, baseY, z, trunkBlock, false)
                put(x, baseY + 1, z, trunkBlock, false)
                disc(baseY + 2, 1)
                canopyCell(x, baseY + 3, z)
            }
        } else when (family.shape) {
            Nature28.SNAG -> {
                for (dy in 0 until trunk) {
                    put(x, baseY + dy, z, trunkBlock, false)
                }
                // Bare branch stubs, accent tips.
                for ((dx, dz, dy) in listOf(
                    intArrayOf(1, 0, trunk - 1),
                    intArrayOf(-1, 0, trunk - 2),
                    intArrayOf(0, 1, trunk - 2),
                    intArrayOf(0, -1, trunk - 1)
                )) {
                    if (dy < 1) continue
                    if (hash2(x + dx * 31, z + dz * 37) < 0.35f) {
                        continue
                    }
                    put(x + dx, baseY + dy, z + dz, trunkBlock)
                    if (family.accent != Blocks.DEAD_BUSH) {
                        put(
                            x + dx, baseY + dy + 1, z + dz,
                            family.accent
                        )
                    }
                }
            }
            Nature28.CRYSTAL_CLUSTER -> {
                for ((dx, dz, tall) in listOf(
                    intArrayOf(0, 0, trunk + 1),
                    intArrayOf(1, 0, trunk - 1),
                    intArrayOf(-1, 1, trunk),
                    intArrayOf(0, -1, trunk - 2)
                )) {
                    for (dy in 0 until maxOf(1, tall)) {
                        put(
                            x + dx, baseY + dy, z + dz,
                            Blocks.CRYSTAL, false
                        )
                    }
                }
                put(x + 1, baseY, z + 1, Blocks.GLOW_BLOOM)
                put(x - 1, baseY, z - 1, Blocks.GLOW_BLOOM)
            }
            Nature28.BAMBOO_CLUSTER -> {
                for ((dx, dz) in listOf(
                    intArrayOf(0, 0), intArrayOf(1, 0),
                    intArrayOf(-1, 1), intArrayOf(0, -1),
                    intArrayOf(1, 1)
                )) {
                    val tall = trunk - 1 +
                        (hash2(x + dx * 41, z + dz * 43) * 3f)
                            .toInt()
                    for (dy in 0 until maxOf(2, tall)) {
                        put(x + dx, baseY + dy, z + dz, Blocks.BAMBOO)
                    }
                    canopyCell(x + dx, baseY + maxOf(2, tall), z + dz)
                }
            }
            Nature28.MUSHROOM -> {
                for (dy in 0 until trunk) {
                    put(x, baseY + dy, z, Blocks.LOG, false)
                }
                disc(baseY + trunk, radius)
                disc(baseY + trunk + 1, maxOf(1, radius - 1))
            }
            Nature28.CONE -> {
                for (dy in 0 until trunk) {
                    put(x, baseY + dy, z, trunkBlock, false)
                }
                var level = 0
                var cy = baseY + trunk - 3
                while (cy <= baseY + trunk + 1) {
                    val r = maxOf(
                        1, radius - level / 2
                    )
                    disc(cy, r)
                    cy++
                    level++
                }
                if (family.snowCap) {
                    put(x, baseY + trunk + 2, z, Blocks.SNOW)
                } else {
                    canopyCell(x, baseY + trunk + 2, z)
                }
            }
            Nature28.UMBRELLA, Nature28.PALM,
            Nature28.FLAT_TOP -> {
                for (dy in 0 until trunk) {
                    put(x, baseY + dy, z, trunkBlock, false)
                }
                if (age == 2) {
                    put(x + 1, baseY + trunk - 2, z, trunkBlock)
                    put(x - 1, baseY + trunk - 2, z, trunkBlock)
                }
                disc(
                    baseY + trunk, radius,
                    droop = if (family.shape == Nature28.PALM) {
                        1
                    } else {
                        0
                    }
                )
                disc(baseY + trunk + 1, maxOf(1, radius - 1))
            }
            Nature28.WEEPING -> {
                for (dy in 0 until trunk) {
                    put(x, baseY + dy, z, trunkBlock, false)
                }
                disc(baseY + trunk - 1, radius, droop = 2)
                disc(baseY + trunk, radius)
                disc(baseY + trunk + 1, maxOf(1, radius - 1))
            }
            Nature28.MULTI -> {
                for ((dx, dz) in listOf(
                    intArrayOf(0, 0), intArrayOf(1, 0),
                    intArrayOf(0, 1)
                )) {
                    for (dy in 0 until trunk) {
                        put(
                            x + dx, baseY + dy, z + dz,
                            trunkBlock, false
                        )
                    }
                }
                disc(baseY + trunk - 1, radius)
                disc(baseY + trunk, radius)
                disc(baseY + trunk + 1, maxOf(1, radius - 1))
            }
            Nature28.COLUMN -> {
                for (dy in 0 until trunk) {
                    put(x, baseY + dy, z, trunkBlock, false)
                }
                disc(baseY + trunk - 3, radius)
                disc(baseY + trunk - 1, radius)
                disc(baseY + trunk + 1, maxOf(1, radius - 1))
                canopyCell(x, baseY + trunk + 2, z)
            }
            else -> { // ROUND
                for (dy in 0 until trunk) {
                    put(x, baseY + dy, z, trunkBlock, false)
                }
                if (age == 2) {
                    put(x + 1, baseY + trunk - 2, z, trunkBlock)
                    put(x, baseY + trunk - 2, z + 1, trunkBlock)
                    put(x - 1, baseY + trunk - 3, z, trunkBlock)
                }
                disc(baseY + trunk - 2, radius)
                disc(baseY + trunk - 1, radius)
                disc(baseY + trunk, maxOf(1, radius - 1))
                canopyCell(x, baseY + trunk + 1, z)
            }
        }
        // Hanging vines on wet families.
        if (family.vine && age > 0) {
            for ((dx, dz) in listOf(
                intArrayOf(radius, 0), intArrayOf(-radius, 1),
                intArrayOf(1, radius), intArrayOf(-1, -radius)
            )) {
                if (hash2(x + dx * 47, z + dz * 53) < 0.4f) {
                    continue
                }
                val len = 2 +
                    (hash2(x + dx, z + dz) * 3f).toInt()
                for (i in 1..len) {
                    put(
                        x + dx, baseY + trunk - 1 - i,
                        z + dz, Blocks.VINE
                    )
                }
            }
        }
        // Understory ring: unique plant + saplings
        // on the neighbours' own ground heights.
        val dirs = arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0),
            intArrayOf(0, 1), intArrayOf(0, -1)
        )
        for ((i, dir) in dirs.withIndex()) {
            val gy = neighbourHeights[i] + 1
            val h = hash2(
                x * 59 + dir[0] * 7, z * 59 + dir[1] * 11
            )
            if (h < Nature28.saplingChance(moisture, age) * 0.5f &&
                family.shape != Nature28.SNAG &&
                family.shape != Nature28.CRYSTAL_CLUSTER
            ) {
                put(x + dir[0], gy, z + dir[1], Blocks.TREE_SAPLING)
            } else if (h > 0.62f) {
                put(
                    x + dir[0], gy, z + dir[1],
                    family.understory
                )
            }
        }
    }

    /**
     * Forest floor + unique plants (v5.6.0,
     * generator v28): fallen logs and stumps in
     * every forest biome (caused by moisture and
     * shade), plus each family's understory plant
     * scattered through its biome so the unique
     * flora reads away from trees too. Origin
     * margin 4 matches the longest fallen log.
     */
    private fun stampEcology28(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        sampler: GridSampler, spawn: IntArray
    ) {
        fun put(px: Int, py: Int, pz: Int, b: Int) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 0 || py >= HEIGHT) return
            val i = (py * CHUNK + lz) * CHUNK + lx
            if (data[i] == Blocks.AIR) data[i] = b
        }
        val cut = hashRawCutoffAbove(0.030f)
        // Origin range (v5.6.0): features extend
        // at most +3 (fallen log) / +1 (sapling)
        // from their origin, so origins three out
        // on the west/north and the chunk interior
        // cover every stamp that can land here;
        // east/south outside origins never reach
        // in. All sampler reads (origin +1, fallen
        // +3) stay inside the margin-4 grid.
        for (gz in baseZ - 3 until baseZ + CHUNK) {
            for (gx in baseX - 3 until baseX + CHUNK) {
                val raw = hash2Raw(gx * 83 + 29, gz * 83 + 31)
                if (raw > cut) continue
                val roll = hashRawToFloat(raw)
                val hi = sampler.height(gx, gz)
                if (hi <= SEA + 1) continue
                if (abs(gx - spawn[0]) < 4 &&
                    abs(gz - spawn[2]) < 4
                ) {
                    continue
                }
                val biome = sampler.biome(gx, gz)
                val family = Nature28.FAMILIES.firstOrNull {
                    it.biome == biome
                } ?: continue
                val slope = maxOf(
                    abs(sampler.height(gx + 1, gz) - hi),
                    abs(sampler.height(gx, gz + 1) - hi)
                )
                val sunlit = Nature19.sunlit(
                    hi - sampler.height(gx + 1, gz),
                    hi - sampler.height(gx, gz + 1)
                )
                val moist = Nature19.adjustedMoisture(
                    Nature18.moisture(
                        sampler.humidity(gx, gz),
                        sampler.river(gx, gz), hi, SEA
                    ),
                    sunlit
                )
                val fallen = Nature28.fallenChance(
                    moist, sunlit, slope
                )
                val stump = Nature28.stumpChance(moist, sunlit)
                when {
                    roll < fallen -> {
                        val alongX =
                            hash2(gx * 89, gz * 89) > 0.5f
                        val len = 3 +
                            (hash2(gx * 97, gz * 97) * 2f).toInt()
                        for (i in 0 until len) {
                            val px = gx + if (alongX) i else 0
                            val pz = gz + if (alongX) 0 else i
                            val gy = sampler.height(px, pz) + 1
                            put(px, gy, pz, Blocks.LOG)
                            if (i == len / 2) {
                                put(
                                    px, gy + 1, pz,
                                    if (moist > 0.6f) {
                                        Blocks.GLOW_MUSHROOM
                                    } else {
                                        Blocks.LEAVES_DARK
                                    }
                                )
                            }
                        }
                    }
                    roll < fallen + stump -> {
                        put(gx, hi + 1, gz, Blocks.STUMP)
                        if (hash2(gx * 101, gz * 101) > 0.55f) {
                            put(
                                gx + 1,
                                sampler.height(gx + 1, gz) + 1,
                                gz, Blocks.TREE_SAPLING
                            )
                        }
                    }
                    roll < fallen + stump + 0.012f -> {
                        put(gx, hi + 1, gz, family.understory)
                    }
                }
            }
        }
    }

    private fun plantGiantTree(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        x: Int, baseY: Int, z: Int,
        leaf: Int = Blocks.LEAVES,
        log: Int = Blocks.LOG
    ) {
        fun put(px: Int, py: Int, pz: Int, b: Int, onlyAir: Boolean) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 0 || py >= HEIGHT) return
            val i = (py * CHUNK + lz) * CHUNK + lx
            if (onlyAir && data[i] != Blocks.AIR) return
            data[i] = b
        }
        val trunk = giantTrunkHeight(x, z, exaggerated) +
            if (generatorVersion >= 9) {
                (ecoEx * 4f).toInt()
            } else {
                0
            }
        // Continuous canopy (v1.10.0): every height level from the skirt
        // to the crown is filled, radius swelling then tapering, so
        // there are no empty gaps between layers. Only the outer
        // corners are hashed away for a natural outline.
        val profile = if (exaggerated) {
            intArrayOf(4, 6, 6, 5, 5, 4, 3, 2)
        } else {
            intArrayOf(3, 5, 5, 4, 4, 3, 2, 1)
        }
        for ((level, r) in profile.withIndex()) {
            val dy = trunk - 5 + level
            for (dx in -r..r + 1) {
                for (dz in -r..r + 1) {
                    val corner = abs(dx) >= r && abs(dz) >= r
                    if (corner &&
                        hash3(x + dx, baseY + dy, z + dz) < 0.6f
                    ) continue
                    put(x + dx, baseY + dy, z + dz, leaf, true)
                }
            }
        }
        for (dy in 0 until trunk) {
            for (dx in 0..1) {
                for (dz in 0..1) {
                    put(x + dx, baseY + dy, z + dz, log, false)
                }
            }
        }
    }

    /**
     * Rainforest emergent tree (v1.24.0): tall trunk, three canopy
     * layers, vines hanging from the canopy edge. Deterministic
     * from the origin hash so chunk borders agree.
     */
    private fun plantRainTree(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        x: Int, baseY: Int, z: Int
    ) {
        fun put(px: Int, py: Int, pz: Int, b: Int, onlyAir: Boolean) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 0 || py >= HEIGHT) return
            val i = (py * CHUNK + lz) * CHUNK + lx
            if (onlyAir && data[i] != Blocks.AIR) return
            data[i] = b
        }
        val trunk = 10 + (hash2(x * 7 + 1, z * 7 + 3) * 4f).toInt()
        // Three canopy layers: wide skirt, mid crown, top tuft.
        val layers = arrayOf(
            intArrayOf(trunk - 4, 3), intArrayOf(trunk - 1, 3),
            intArrayOf(trunk + 2, 2), intArrayOf(trunk + 4, 1)
        )
        for ((dy, r) in layers) {
            for (dx in -r..r) {
                for (dz in -r..r) {
                    if (dx == 0 && dz == 0 && dy <= trunk) continue
                    if (abs(dx) == r && abs(dz) == r &&
                        hash3(x + dx, baseY + dy, z + dz) < 0.55f
                    ) continue
                    val leaf = if (hash3(x + dx * 3, baseY + dy, z + dz * 3) > 0.6f) {
                        Blocks.LEAVES_DARK
                    } else {
                        Blocks.LEAVES
                    }
                    put(x + dx, baseY + dy, z + dz, leaf, onlyAir = true)
                }
            }
        }
        for (dy in 0 until trunk) put(x, baseY + dy, z, Blocks.LOG, onlyAir = false)
        // Vines hang from the skirt edge, 2..5 long.
        for ((dx, dz) in arrayOf(
            intArrayOf(3, 0), intArrayOf(-3, 1), intArrayOf(1, 3),
            intArrayOf(-1, -3), intArrayOf(2, -2), intArrayOf(-2, 2)
        )) {
            if (hash2(x + dx * 13, z + dz * 17) < 0.45f) continue
            val len = 2 + (hash2(x + dx, z + dz) * 4f).toInt()
            for (i in 1..len) {
                put(
                    x + dx, baseY + trunk - 4 - i, z + dz,
                    Blocks.VINE, onlyAir = true
                )
            }
        }
    }

    private fun plantTree(
        data: ChunkColumn, baseX: Int, baseZ: Int,
        x: Int, baseY: Int, z: Int, pine: Boolean = false,
        jungle: Boolean = false, leafOverride: Int = Blocks.AIR
    ) {
        fun put(px: Int, py: Int, pz: Int, b: Int, onlyAir: Boolean) {
            val lx = px - baseX
            val lz = pz - baseZ
            if (lx < 0 || lx >= CHUNK || lz < 0 || lz >= CHUNK) return
            if (py < 0 || py >= HEIGHT) return
            val i = (py * CHUNK + lz) * CHUNK + lx
            if (onlyAir && data[i] != Blocks.AIR) return
            data[i] = b
        }
        // Species variety (v4): tall-thin, wide oak, round light,
        // dark conifer-ish and the classic shape mix in one forest.
        val species = if (generatorVersion >= 4 && !jungle && !pine) {
            (hash2(x * 41 + 3, z * 41 + 7) * 5f).toInt()
        } else {
            0
        }
        val leafBlock = when {
            leafOverride != Blocks.AIR -> leafOverride
            species == 3 -> Blocks.LEAVES_LIGHT
            species == 4 -> Blocks.LEAVES_DARK
            else -> Blocks.LEAVES
        }
        val trunk = (when {
            jungle -> 7
            pine -> 6
            species == 1 -> 7
            species == 2 -> 3
            else -> 4
        }) + (hash2(x, z) * 2f).toInt()
        for (dy in trunk - 2..trunk + 1) {
            val r = when {
                species == 1 -> if (dy >= trunk) 1 else 1
                species == 2 -> if (dy >= trunk) 2 else 3
                species == 3 -> if (dy == trunk - 1 || dy == trunk) 2 else 1
                dy >= trunk -> if (jungle) 2 else 1
                else -> if (jungle) 3 else 2
            }
            for (dx in -r..r) {
                for (dz in -r..r) {
                    if (dx == 0 && dz == 0 && dy <= trunk) continue
                    if (abs(dx) == r && abs(dz) == r &&
                        hash3(x + dx, baseY + dy, z + dz) < 0.6f
                    ) continue
                    // Pines carry a dusting of snow on the canopy.
                    val leaf = if (pine && dy == trunk + 1 &&
                        hash3(x + dx, baseY + dy, z + dz) > 0.45f
                    ) Blocks.SNOW else leafBlock
                    put(x + dx, baseY + dy, z + dz, leaf, onlyAir = true)
                }
            }
        }
        val trunkBlock = if (pine && generatorVersion >= 37) {
            Blocks.PINE_LOG
        } else {
            Blocks.LOG
        }
        for (dy in 0 until trunk) put(x, baseY + dy, z, trunkBlock, onlyAir = false)
    }

    // ---- raycast (voxel DDA) -------------------------------------------

    fun raycast(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        maxDist: Float
    ): Hit? = raycastD(
        ox.toDouble(), oy.toDouble(), oz.toDouble(),
        dx, dy, dz, maxDist
    )

    /**
     * Double-origin raycast (v1.80.0): a Float origin
     * at ~10M blocks quantises to whole blocks, so
     * the crosshair dug/placed the wrong cell far
     * from spawn. Cell stepping stays integer; only
     * the fractional entry distances need Double.
     */
    fun raycastD(
        ox: Double, oy: Double, oz: Double,
        dx: Float, dy: Float, dz: Float,
        maxDist: Float
    ): Hit? {
        var x = kotlin.math.floor(ox).toInt()
        var y = kotlin.math.floor(oy).toInt()
        var z = kotlin.math.floor(oz).toInt()
        val stepX = if (dx > 0) 1 else -1
        val stepY = if (dy > 0) 1 else -1
        val stepZ = if (dz > 0) 1 else -1
        val tDeltaX = if (dx != 0f) abs(1f / dx) else Float.MAX_VALUE
        val tDeltaY = if (dy != 0f) abs(1f / dy) else Float.MAX_VALUE
        val tDeltaZ = if (dz != 0f) abs(1f / dz) else Float.MAX_VALUE
        var tMaxX = if (dx != 0f) ((if (dx > 0) x + 1 - ox else ox - x) * tDeltaX).toFloat() else Float.MAX_VALUE
        var tMaxY = if (dy != 0f) ((if (dy > 0) y + 1 - oy else oy - y) * tDeltaY).toFloat() else Float.MAX_VALUE
        var tMaxZ = if (dz != 0f) ((if (dz > 0) z + 1 - oz else oz - z) * tDeltaZ).toFloat() else Float.MAX_VALUE
        var nx = 0
        var ny = 0
        var nz = 0
        var t = 0f
        repeat(256) {
            val b = get(x, y, z)
            // Fluids are never targeted (v4.3.0): the
            // crosshair passes through source, flowing
            // water, waterfall curtain and lava alike,
            // so long-press digging fluid does nothing.
            if (b != Blocks.AIR && !Fluid.isFluid(b)) {
                return Hit(x, y, z, nx, ny, nz, b, t)
            }
            if (tMaxX < tMaxY && tMaxX < tMaxZ) {
                x += stepX; t = tMaxX; tMaxX += tDeltaX
                nx = -stepX; ny = 0; nz = 0
            } else if (tMaxY < tMaxZ) {
                y += stepY; t = tMaxY; tMaxY += tDeltaY
                nx = 0; ny = -stepY; nz = 0
            } else {
                z += stepZ; t = tMaxZ; tMaxZ += tDeltaZ
                nx = 0; ny = 0; nz = -stepZ
            }
            if (t > maxDist) return null
        }
        return null
    }

    // ---- save encoding ---------------------------------------------------
    //
    // v2 format: magic "TW2" + seed(8) + chunkCount(4) +
    //   per chunk: cx(4) cz(4) editCount(4) + per edit: localIndex(4) block(1)
    // v3 format (v1.47.0): magic "TW3", same layout but block(2)
    //   little-endian, so ids above 255 fit. Written only when some
    //   edit actually exceeds 255; a world with no wide edits still
    //   encodes as TW2 byte for byte, so old versions keep reading
    //   saves that never used a wide block.
    // v1 format (pre-infinite, 96x48x96 island): seed(8) + count(4) +
    //   per edit: index(4) block(1). Detected by missing magic; edits are
    //   migrated by offsetting coordinates by (-48, -48) so the old island
    //   centre lands on the new spawn area.

    fun encodeEdits(): ByteArray = synchronized(editsLock) {
        encodeEditsFrom(seed, editsByChunk)
    }

    /**
     * Order-preserving deep copy of the edit table (v1.50.0):
     * the main thread captures this, then encoding and disk
     * writes run on the save worker instead of spiking the
     * frame that happened to trigger the debounced save.
     * LinkedHashMap copies keep iteration order, so
     * [encodeEditsFrom] over the snapshot produces exactly
     * the bytes [encodeEdits] would have at capture time.
     */
    fun editsSnapshot(): Map<Long, Map<Int, Int>> =
        synchronized(editsLock) {
            // Clean outer reuse (v1.88.0): with no
            // chunk edited since the last snapshot the
            // outer map itself was still recopied on
            // the main thread every save. The cached
            // outer map is never mutated (an edit
            // marks its chunk dirty and the next
            // snapshot builds a fresh outer map), so
            // handing the same read-only snapshot to
            // the save worker again is byte-identical.
            val outer = snapshotOuterCache
            if (outer != null && snapshotDirty.isEmpty() &&
                outer.size == editsByChunk.size
            ) {
                lastSnapshotCopiedEntries = 0
                return@synchronized outer
            }
            val copy = LinkedHashMap<Long, Map<Int, Int>>(
                editsByChunk.size
            )
            var copied = 0
            for ((key, edits) in editsByChunk) {
                val cached = if (key in snapshotDirty) {
                    null
                } else {
                    snapshotCache[key]
                }
                if (cached != null) {
                    copy[key] = cached
                } else {
                    val fresh = LinkedHashMap(edits)
                    snapshotCache[key] = fresh
                    copy[key] = fresh
                    copied += edits.size
                }
            }
            snapshotDirty.clear()
            if (snapshotCache.size > editsByChunk.size) {
                snapshotCache.keys.retainAll(editsByChunk.keys)
            }
            lastSnapshotCopiedEntries = copied
            snapshotOuterCache = copy
            copy
        }

    /** True when [bytes] is a pre-infinite (v1) save needing migration. */
    fun isLegacySave(bytes: ByteArray): Boolean = !hasMagic(bytes)

    fun applyEncoded(bytes: ByteArray): Boolean {
        return when {
            hasWideMagic(bytes) -> applyMagic(bytes, wide = true)
            hasMagic(bytes) -> applyMagic(bytes, wide = false)
            else -> applyV1(bytes)
        }
    }

    private fun applyMagic(bytes: ByteArray, wide: Boolean): Boolean {
        if (bytes.size < 15) return false
        val editBytes = if (wide) 6L else 5L
        // Validate the whole payload before mutating anything
        // (v1.22.0 audit): the old code applied chunk by chunk and
        // returned false mid-way, leaving a half-applied corrupt
        // save in the edit table; count * editBytes could also
        // overflow Int and bypass the length check into an
        // out-of-bounds read.
        var p = 11
        val chunkCount = readInt(bytes, p); p += 4
        if (chunkCount < 0 || chunkCount > 1_000_000) return false
        val maxPerChunk = CHUNK * HEIGHT * CHUNK
        var scan = p
        repeat(chunkCount) {
            if (scan + 12 > bytes.size) return false
            scan += 8
            val count = readInt(bytes, scan); scan += 4
            if (count < 0 || count > maxPerChunk) return false
            if (scan.toLong() + count.toLong() * editBytes > bytes.size) {
                return false
            }
            scan += (count.toLong() * editBytes).toInt()
        }
        repeat(chunkCount) {
            val cx = readInt(bytes, p); p += 4
            val cz = readInt(bytes, p); p += 4
            val count = readInt(bytes, p); p += 4
            // Chunk coordinate bounds (v6.177.0): a
            // corrupt save or LAN payload could park
            // edits at cx=2e9, and every later save
            // snapshot/encode carried those unreachable
            // chunks forever. Legal edits sit within
            // the player clamp (+/-1e7 blocks); drop
            // chunks past +/-20M blocks whole, still
            // reading their bytes so nothing desyncs.
            val inBounds = (cx >= -1_250_000 && cx <= 1_250_000) &&
                (cz >= -1_250_000 && cz <= 1_250_000)
            // Lazy edit table (v6.183.0): the map used
            // to be created up front for every chunk,
            // so a corrupt payload of empty or
            // all-invalid chunks left that many empty
            // maps in editsByChunk for every later
            // save snapshot/encode to carry. Create it
            // on the first legal edit instead.
            var edits: HashMap<Int, Int>? = null
            repeat(count) {
                val index = readInt(bytes, p); p += 4
                var block = bytes[p++].toInt() and 0xFF
                if (wide) {
                    block = block or
                        ((bytes[p++].toInt() and 0xFF) shl 8)
                }
                // Out-of-range ids drop whole, never truncate
                // into another block (v1.47.0).
                if (inBounds &&
                    (index >= 0 && index < maxPerChunk) &&
                    (block >= 0 && block <= Blocks.MAX_ID)
                ) {
                    synchronized(editsLock) {
                        val table = edits ?: run {
                            snapshotDirty.add(
                                chunkKey(cx, cz)
                            )
                            editsByChunk.getOrPut(
                                chunkKey(cx, cz)
                            ) { HashMap() }.also {
                                edits = it
                            }
                        }
                        table[index] = block
                        noteLightEdit(
                            chunkKey(cx, cz), index, block
                        )
                        noteFarmEdit(
                            chunkKey(cx, cz), index, block
                        )
                    }
                }
            }
            // If the chunk is already loaded, refresh it with the edits.
            val applied = edits
            if (applied != null) {
                chunks[chunkKey(cx, cz)]?.let { data ->
                    applied.forEach { (index, block) ->
                        data[index] = block
                    }
                }
            }
        }
        return true
    }

    private fun applyV1(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        var p = 8
        val count = readInt(bytes, p); p += 4
        // Long math: count * 5 overflowed Int for corrupt saves.
        if (count < 0 || bytes.size.toLong() < 12L + count.toLong() * 5L) {
            return false
        }
        repeat(count) {
            val index = readInt(bytes, p); p += 4
            val block = bytes[p++].toInt() and 0xFF
            // Old island was 96x48x96; centre it on the origin.
            // Index bounds (v6.192.0): only oy was
            // checked, so a negative index wrapped
            // through Kotlin's signed % into negative
            // ox/oz and still placed a block off-island.
            if (index >= 0 &&
                index < LEGACY_SX * LEGACY_SZ * HEIGHT
            ) {
                val ox = index % LEGACY_SX
                val oz = (index / LEGACY_SX) % LEGACY_SZ
                val oy = index / (LEGACY_SX * LEGACY_SZ)
                if ((oy >= 0 && oy < HEIGHT)) {
                    set(
                        ox - LEGACY_SX / 2, oy,
                        oz - LEGACY_SZ / 2, block
                    )
                }
            }
        }
        return true
    }

    private fun writeInt(out: ByteArray, start: Int, value: Int): Int {
        var p = start
        var v = value
        repeat(4) { out[p++] = (v and 0xFF).toByte(); v = v shr 8 }
        return p
    }

    private fun writeLong(out: ByteArray, start: Int, value: Long): Int {
        var p = start
        var v = value
        repeat(8) { out[p++] = (v and 0xFF).toByte(); v = v shr 8 }
        return p
    }

    private fun readInt(bytes: ByteArray, start: Int): Int {
        var v = 0
        for (i in 3 downTo 0) v = (v shl 8) or (bytes[start + i].toInt() and 0xFF)
        return v
    }

    companion object {
        /** World height in blocks (v1.2.0: 512; v1.75.0:
         *  1024 so a 312-deep underground keeps the full
         *  mountain height above it). Sections of [SECTION]
         *  stack to this height; edit indices are plain
         *  ints, so raising it needs no save-format change
         *  and old worlds keep their exact terrain. */
        const val HEIGHT = 1024
        const val SECTION = 16
        /** Legacy alias kept for older call sites. */
        const val SY = HEIGHT
        const val SEA = 15
        /** Gentle spawn biomes rotated by seed (v10). */
        val SPAWN_BIOMES = listOf(
            Survival.Biome.PLAINS, Survival.Biome.CHERRY,
            Survival.Biome.MAPLE, Survival.Biome.BAMBOO,
            Survival.Biome.MEADOW, Survival.Biome.JUNGLE,
            Survival.Biome.PLAINS, Survival.Biome.CHERRY
        )
        const val CHUNK = 16

        /** Direct-mapped column-cache slots (v1.56.0). */
        const val COLUMN_CACHE_SLOTS = 64

        /**
         * Exact integer ore cutoffs (v1.66.0) for the
         * float thresholds 0.006 / 0.011 / 0.020 / 0.036
         * over raw / 0xFFFFFF: entry i is the largest raw
         * value whose float quotient is still below
         * threshold i (verified at both neighbours in
         * V166Test), so the ore loop compares integers
         * and never divides.
         */
        val ORE_CUTOFFS = intArrayOf(
            100663, 184549, 335544, 603979
        )

        /** Shared empty result for [lightEditIndices]. */
        private val EMPTY_INDICES = IntArray(0)

        /**
         * Encode an edit table snapshot (v1.50.0): the exact
         * TW2/TW3 byte layout [encodeEdits] has always
         * written, callable on the save worker thread over an
         * [editsSnapshot] copy. Wide only when needed
         * (v1.47.0): TW2 stays the default so old versions can
         * read worlds without wide blocks.
         */
        fun encodeEditsFrom(
            seed: Long,
            editsByChunk: Map<Long, Map<Int, Int>>
        ): ByteArray {
            var wide = false
            for ((_, edits) in editsByChunk) {
                for ((_, block) in edits) {
                    if (block > 255) {
                        wide = true
                        break
                    }
                }
                if (wide) break
            }
            val editBytes = if (wide) 6 else 5
            var size = 3 + 8 + 4
            for ((_, edits) in editsByChunk) {
                size += 12 + edits.size * editBytes
            }
            val out = ByteArray(size)
            var p = 0
            out[p++] = 'T'.code.toByte()
            out[p++] = 'W'.code.toByte()
            out[p++] = (if (wide) '3' else '2').code.toByte()
            p = writeLongBytes(out, p, seed)
            p = writeIntBytes(out, p, editsByChunk.size)
            for ((key, edits) in editsByChunk) {
                p = writeIntBytes(out, p, (key shr 32).toInt())
                p = writeIntBytes(out, p, key.toInt())
                p = writeIntBytes(out, p, edits.size)
                for ((index, block) in edits) {
                    p = writeIntBytes(out, p, index)
                    out[p++] = block.toByte()
                    if (wide) out[p++] = (block shr 8).toByte()
                }
            }
            return out
        }

        private fun writeIntBytes(
            out: ByteArray, start: Int, value: Int
        ): Int {
            var p = start
            var v = value
            repeat(4) {
                out[p++] = (v and 0xFF).toByte(); v = v shr 8
            }
            return p
        }

        private fun writeLongBytes(
            out: ByteArray, start: Int, value: Long
        ): Int {
            var p = start
            var v = value
            repeat(8) {
                out[p++] = (v and 0xFF).toByte(); v = v shr 8
            }
            return p
        }
        /** Sampling-grid margin around a chunk while generating
         *  (v1.33.0; see generateChunk for why 4 is enough). */
        const val GEN_MARGIN = 4
        /** Sampling-grid cells per chunk generation (24x24). */
        private const val GEN_GRID_CELLS =
            (CHUNK + GEN_MARGIN * 2) * (CHUNK + GEN_MARGIN * 2)
        /** Per-thread generation scratch (v1.43.0). */
        private val genScratch =
            ThreadLocal.withInitial { GenScratch() }
        /** Per-thread noise corner cache (v1.94.0). */
        private val noiseCache =
            ThreadLocal.withInitial { NoiseCache() }
        private const val LEGACY_SX = 96
        private const val LEGACY_SZ = 96

        /** Giant-tree trunk height for an origin (deterministic). */
        fun giantTrunkHeight(x: Int, z: Int, exaggerated: Boolean): Int {
            var h = x.toLong() * 374761393L + z.toLong() * 668265263L
            h = (h xor (h shr 13)) * 1274126177L
            val extra = ((h and 0xFFL) % 5L).toInt()
            return if (exaggerated) 16 + extra else 11 + extra
        }

        /** TW2 or TW3 save magic (v1.47.0). */
        fun hasMagic(bytes: ByteArray): Boolean =
            bytes.size >= 3 &&
                bytes[0] == 'T'.code.toByte() &&
                bytes[1] == 'W'.code.toByte() &&
                (bytes[2] == '2'.code.toByte() ||
                    bytes[2] == '3'.code.toByte())

        /** TW3 (wide, two bytes per edit) save magic. */
        fun hasWideMagic(bytes: ByteArray): Boolean =
            bytes.size >= 3 &&
                bytes[0] == 'T'.code.toByte() &&
                bytes[1] == 'W'.code.toByte() &&
                bytes[2] == '3'.code.toByte()

        fun seedFromEncoded(bytes: ByteArray): Long? {
            val offset = if (hasMagic(bytes)) 3 else 0
            if (bytes.size < offset + 12) return null
            var s = 0L
            for (i in 7 downTo 0) {
                s = (s shl 8) or (bytes[offset + i].toLong() and 0xFF)
            }
            return s
        }

        inline fun clampPitch(p: Float): Float = min(1.55f, max(-1.55f, p))
    }
}
