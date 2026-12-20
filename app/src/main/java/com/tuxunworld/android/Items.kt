package com.tuxunworld.android

/**
 * Non-block items (sticks and tools) and the original crafting recipes.
 * Item ids above 100; block items reuse their block id. Pure logic, no
 * Android dependencies, unit tested on the JVM.
 */
object Items {
    const val STICK = 101
    const val WOOD_PICK = 102
    const val STONE_PICK = 103
    const val WOOD_AXE = 104
    const val STONE_AXE = 105
    const val BERRY = 106
    const val BERRY_BREAD = 107
    // Farming (v1.8.0).
    const val WOOD_HOE = 108
    const val STONE_HOE = 109
    const val BERRY_SEEDS = 110
    const val WHEAT_SEEDS = 111
    const val WHEAT = 112
    const val BREAD = 113
    // Fishing + iron tools (v1.12.0).
    const val FISHING_ROD = 114
    const val RAW_FISH = 115
    const val COOKED_FISH = 116
    const val IRON_INGOT = 117
    const val IRON_PICK = 118
    const val IRON_AXE = 119
    const val IRON_HOE = 120
    // Star-sand dimension (v1.20.0): ember crystal from ember ore.
    const val EMBER_CRYSTAL = 121
    // Pistons (v1.26.0): bag items; placed variants encode facing
    // and state in block id variants 128..163 (see Piston.kt).
    const val PISTON = 128
    const val STICKY_PISTON = 129
    // Rails + minecart (v1.27.0): bag items; placed rail variants
    // encode shape/kind/power in block ids 164..193 (see Rail.kt).
    const val RAIL = 130
    const val POWERED_RAIL = 131
    const val MINECART = 132
    // Building expansion (v1.30.0): bag items; placed variants
    // encode kind/facing/axis in block ids 194+ (see Building.kt).
    const val WOOL_RED = 133
    const val WOOL_BLUE = 134
    const val WOOL_YELLOW = 135
    const val WOOL_GREEN = 136
    const val ROOF_TILE = 137
    const val ROOF_STAIRS = 138
    const val WINDOW = 139
    const val PILLAR = 140
    const val BEAM = 141
    const val LANTERN = 142
    // Building expansion II (v1.36.0): carpet, fence gate,
    // chimney brick, coloured glass (see Building.kt).
    const val CARPET_RED = 143
    const val CARPET_BLUE = 144
    const val FENCE_GATE = 145
    const val CHIMNEY_BRICK = 146
    const val GLASS_CYAN = 147
    const val GLASS_PINK = 148
    // Building expansion III (v1.38.0): bookshelf, picture frame,
    // flower pot, brick stairs (see Building.kt).
    const val BOOKSHELF = 149
    const val FRAME = 150
    const val FLOWER_POT = 151
    const val BRICK_STAIRS = 152
    // Building expansion IV (v1.40.0): table, chair, bench.
    const val TABLE = 153
    const val CHAIR = 154
    const val BENCH = 155
    // Building expansion V (v1.42.0): cabinet, walls, log stairs.
    const val CABINET = 156
    const val MOSSY_WALL = 157
    const val BRICK_WALL = 158
    const val LOG_STAIRS = 159
    // Building expansion VI (v1.44.0): carpet colours.
    const val CARPET_YELLOW = 160
    const val CARPET_GREEN = 161
    const val CARPET_PURPLE = 162
    const val CARPET_WHITE = 163
    // Building expansion VII (v1.46.0): mossy stone brick.
    const val MOSSY_STONE_BRICK = 164
    // Building expansion VIII (v1.47.0): blue-pattern stone
    // brick, block id 256 (first past the old byte ceiling).
    const val BLUE_PATTERN_BRICK = 165
    // Building expansion IX (v1.49.0): maple stairs, block
    // ids 257..260 (facing variants, see Building.kt).
    const val MAPLE_STAIRS = 166
    // Building expansion X (v1.51.0): display cabinet, block
    // ids 261..264 (facing variants, see Building.kt).
    const val DISPLAY_CABINET = 167
    // Building expansion XI (v1.53.0): bluestone stairs, block
    // ids 265..268 (facing variants, see Building.kt).
    const val BLUESTONE_STAIRS = 168
    // Building expansion XII (v1.55.0): cherry-wood stairs,
    // block ids 269..272 (facing variants, see Building.kt).
    const val CHERRY_STAIRS = 169
    // Building expansion XIII (v1.57.0): stone-brick stairs,
    // block ids 273..276 (facing variants, see Building.kt).
    const val STONE_BRICK_STAIRS = 170
    // Building expansion XIV (v1.59.0): bamboo stairs,
    // block ids 277..280 (facing variants, see Building.kt).
    const val BAMBOO_STAIRS = 171
    // Building expansion XV (v1.61.0): mossy stairs,
    // block ids 281..284 (facing variants, see Building.kt).
    const val MOSSY_STAIRS = 172
    // Building expansion XVI (v1.63.0): blue-pattern stairs,
    // block ids 285..288 (facing variants, see Building.kt).
    const val BLUE_PATTERN_STAIRS = 173
    // Building expansion XVII (v1.65.0): sandstone stairs,
    // block ids 289..292 (facing variants, see Building.kt).
    const val SANDSTONE_STAIRS = 174
    // Building expansion XVIII (v1.67.0): basalt stairs,
    // block ids 293..296 (facing variants, see Building.kt).
    const val BASALT_STAIRS = 175
    // Building expansion XIX (v1.69.0): wooden awning, block
    // ids 297..300 (facing variants, see Building.kt).
    const val AWNING = 176
    // Building expansion XX (v1.71.0): stone balustrade,
    // block ids 301..304 (facing variants, see Building.kt).
    const val BALUSTRADE = 177
    // Building expansion XXI (v1.78.0): wooden arch bridge
    // deck, block ids 305..308 (facing variants).
    const val ARCH_DECK = 178
    // Ore expansion (v6.3.0): copper ingot smelted
    // from copper ore, yao diamond gem and its pick.
    const val COPPER_INGOT = 179
    const val YAO_DIAMOND = 180
    const val YAO_PICK = 181

    val ALL = listOf(
        STICK, WOOD_PICK, STONE_PICK, WOOD_AXE, STONE_AXE, BERRY, BERRY_BREAD,
        WOOD_HOE, STONE_HOE, BERRY_SEEDS, WHEAT_SEEDS, WHEAT, BREAD,
        FISHING_ROD, RAW_FISH, COOKED_FISH, IRON_INGOT,
        IRON_PICK, IRON_AXE, IRON_HOE, EMBER_CRYSTAL,
        PISTON, STICKY_PISTON, RAIL, POWERED_RAIL, MINECART,
        WOOL_RED, WOOL_BLUE, WOOL_YELLOW, WOOL_GREEN,
        ROOF_TILE, ROOF_STAIRS, WINDOW, PILLAR, BEAM, LANTERN,
        CARPET_RED, CARPET_BLUE, FENCE_GATE, CHIMNEY_BRICK,
        GLASS_CYAN, GLASS_PINK,
        BOOKSHELF, FRAME, FLOWER_POT, BRICK_STAIRS,
        TABLE, CHAIR, BENCH,
        CABINET, MOSSY_WALL, BRICK_WALL, LOG_STAIRS,
        CARPET_YELLOW, CARPET_GREEN, CARPET_PURPLE, CARPET_WHITE,
        MOSSY_STONE_BRICK, BLUE_PATTERN_BRICK, MAPLE_STAIRS,
        DISPLAY_CABINET, BLUESTONE_STAIRS, CHERRY_STAIRS,
        STONE_BRICK_STAIRS, BAMBOO_STAIRS, MOSSY_STAIRS,
        BLUE_PATTERN_STAIRS, SANDSTONE_STAIRS, BASALT_STAIRS,
        AWNING, BALUSTRADE, ARCH_DECK,
        COPPER_INGOT, YAO_DIAMOND, YAO_PICK
    )

    // Item lookup (v6.362.0): BooleanArray table
    // instead of linear List scan + boxing per check.
    private val ALL_TABLE: BooleanArray =
        BooleanArray((ALL.maxOrNull() ?: 0) + 1).also { tab ->
            for (id in ALL) tab[id] = true
        }

    fun isItem(item: Int): Boolean =
        item >= 0 && item < ALL_TABLE.size && ALL_TABLE[item]

    val NAMES = mapOf(
        STICK to "木棍",
        WOOD_PICK to "木镐",
        STONE_PICK to "石镐",
        WOOD_AXE to "木斧",
        STONE_AXE to "石斧",
        BERRY to "浆果",
        BERRY_BREAD to "浆果面包",
        WOOD_HOE to "木锄",
        STONE_HOE to "石锄",
        BERRY_SEEDS to "浆果种子",
        WHEAT_SEEDS to "小麦种子",
        WHEAT to "小麦",
        BREAD to "面包",
        FISHING_ROD to "钓鱼竿",
        RAW_FISH to "鲜鱼",
        COOKED_FISH to "熟鱼",
        IRON_INGOT to "铁锭",
        IRON_PICK to "铁镐",
        IRON_AXE to "铁斧",
        IRON_HOE to "铁锄",
        EMBER_CRYSTAL to "熔晶",
        PISTON to "活塞",
        STICKY_PISTON to "黏性活塞",
        RAIL to "轨道",
        POWERED_RAIL to "动力轨",
        MINECART to "矿车",
        WOOL_RED to "红羊毛",
        WOOL_BLUE to "蓝羊毛",
        WOOL_YELLOW to "黄羊毛",
        WOOL_GREEN to "绿羊毛",
        ROOF_TILE to "砖瓦",
        ROOF_STAIRS to "瓦顶楼梯",
        WINDOW to "木窗",
        PILLAR to "石柱",
        BEAM to "木梁",
        LANTERN to "灯笼",
        CARPET_RED to "红地毯",
        CARPET_BLUE to "蓝地毯",
        FENCE_GATE to "篱笆门",
        CHIMNEY_BRICK to "烟囱砖",
        GLASS_CYAN to "青玻璃",
        GLASS_PINK to "粉玻璃",
        BOOKSHELF to "书架",
        FRAME to "画框",
        FLOWER_POT to "花盆",
        BRICK_STAIRS to "砖楼梯",
        TABLE to "木桌",
        CHAIR to "木椅",
        BENCH to "长凳",
        CABINET to "柜子",
        MOSSY_WALL to "苔石墙",
        BRICK_WALL to "砖墙",
        LOG_STAIRS to "原木台阶",
        CARPET_YELLOW to "黄地毯",
        CARPET_GREEN to "绿地毯",
        CARPET_PURPLE to "紫地毯",
        CARPET_WHITE to "白地毯",
        MOSSY_STONE_BRICK to "苔纹石砖",
        BLUE_PATTERN_BRICK to "蓝纹石砖",
        MAPLE_STAIRS to "枫木台阶",
        DISPLAY_CABINET to "展示柜",
        BLUESTONE_STAIRS to "青石台阶",
        CHERRY_STAIRS to "樱木台阶",
        STONE_BRICK_STAIRS to "石砖台阶",
        BAMBOO_STAIRS to "竹木台阶",
        MOSSY_STAIRS to "苔纹台阶",
        BLUE_PATTERN_STAIRS to "蓝纹台阶",
        SANDSTONE_STAIRS to "沙岩台阶",
        BASALT_STAIRS to "玄武岩台阶",
        AWNING to "木遮阳篷",
        BALUSTRADE to "石栏杆",
        ARCH_DECK to "木拱桥面",
        COPPER_INGOT to "铜锭",
        YAO_DIAMOND to "曜钻",
        YAO_PICK to "曜钻镐"
    )

    inline fun name(item: Int): String = when {
        // Enchanted variant (v1.19.0): "石镐·疾掘II".
        Enchants.isVariant(item) -> Enchants.displayName(item)
        Blocks.isPlaceable(item) -> Blocks.NAMES[item] ?: "物品"
        item > 100 -> NAMES[item] ?: "物品"
        else -> Blocks.NAMES[item] ?: "物品"
    }

    /** Hotbar / panel colour, ARGB. */
    inline fun color(item: Int): Int = when (Enchants.baseItem(item)) {
        STICK -> 0xFFB07F45.toInt()
        WOOD_PICK, WOOD_AXE -> 0xFFC49A5C.toInt()
        STONE_PICK, STONE_AXE -> 0xFF8B8B92.toInt()
        BERRY -> 0xFFC83A4A.toInt()
        BERRY_BREAD -> 0xFFD89A4A.toInt()
        WOOD_HOE -> 0xFFC49A5C.toInt()
        STONE_HOE -> 0xFF8B8B92.toInt()
        BERRY_SEEDS -> 0xFF8A4A6A.toInt()
        WHEAT_SEEDS -> 0xFFB8A84A.toInt()
        WHEAT -> 0xFFE3B84A.toInt()
        BREAD -> 0xFFC98A4A.toInt()
        FISHING_ROD -> 0xFF8A6A3A.toInt()
        RAW_FISH -> 0xFF7AB8D8.toInt()
        COOKED_FISH -> 0xFFD89A5A.toInt()
        IRON_INGOT -> 0xFFD8D8DE.toInt()
        IRON_PICK, IRON_AXE, IRON_HOE -> 0xFFC8CCD4.toInt()
        EMBER_CRYSTAL -> 0xFFFF7A2E.toInt()
        PISTON -> 0xFFB08A5C.toInt()
        STICKY_PISTON -> 0xFF6FA84A.toInt()
        RAIL -> 0xFF8A8F9A.toInt()
        POWERED_RAIL -> 0xFFC84A3A.toInt()
        MINECART -> 0xFF6E7684.toInt()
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
        COPPER_INGOT -> 0xFFD87A3E.toInt()
        YAO_DIAMOND -> 0xFF9AE6FF.toInt()
        YAO_PICK -> 0xFF7AD8F2.toInt()
        else -> Blocks.color(item)
    }

    /** Inventory tab categories (v1.17.0). */
    const val CAT_ALL = 0
    const val CAT_BLOCKS = 1
    const val CAT_TOOLS = 2
    const val CAT_FOOD = 3
    val CATEGORY_NAMES = listOf("全部", "方块", "工具", "食物材料")

    inline fun categoryOf(item: Int): Int = when {
        Enchants.isVariant(item) -> CAT_TOOLS
        item <= 100 || Blocks.isPlaceable(item) ||
            item == PISTON || item == STICKY_PISTON ||
            item == RAIL || item == POWERED_RAIL ||
            item == MINECART || Building.isBuildingItem(item) ->
            CAT_BLOCKS
        isTool(item) -> CAT_TOOLS
        else -> CAT_FOOD
    }

    inline fun inCategory(item: Int, category: Int): Boolean =
        category == CAT_ALL || categoryOf(item) == category

    inline fun isTool(item: Int): Boolean {
        val base = Enchants.baseItem(item)
        return base == WOOD_PICK || base == STONE_PICK || base == WOOD_AXE ||
            base == STONE_AXE || base == WOOD_HOE || base == STONE_HOE ||
            base == FISHING_ROD || base == IRON_PICK || base == YAO_PICK ||
            base == IRON_AXE ||
            base == IRON_HOE
    }

    inline fun isHoe(item: Int): Boolean {
        val base = Enchants.baseItem(item)
        return base == WOOD_HOE || base == STONE_HOE || base == IRON_HOE
    }

    /** Hunger restored by eating this item (0 = not food). */
    inline fun foodValue(item: Int): Float = when (item) {
        BERRY -> 4f
        BERRY_BREAD -> 10f
        BREAD -> 12f
        RAW_FISH -> 6f
        COOKED_FISH -> 16f
        // Mushrooms are edible raw (v6.65.0),
        // below berries.
        Blocks.MUSHROOM_BROWN -> 3f
        Blocks.MUSHROOM_RED -> 2f
        else -> 0f
    }

    inline fun isFood(item: Int): Boolean = foodValue(item) > 0f

    /** Max durability of a tool kind (0 = not a tool). */
    inline fun maxDurability(item: Int): Int = when (Enchants.baseItem(item)) {
        WOOD_PICK, WOOD_AXE, WOOD_HOE -> 60
        STONE_PICK, STONE_AXE, STONE_HOE -> 140
        FISHING_ROD -> 80
        IRON_PICK, IRON_AXE, IRON_HOE -> 320
        YAO_PICK -> 900
        else -> 0
    }

    @PublishedApi internal inline fun isStoneLike(block: Int): Boolean = when (block) {
        Blocks.STONE, Blocks.BRICK, Blocks.STONE_BRICK,
        Blocks.STONE_STAIRS, Blocks.STONE_STAIRS_E, Blocks.STONE_STAIRS_N,
        Blocks.STONE_STAIRS_W, Blocks.STONE_SLAB, Blocks.STONE_WALL,
        Blocks.COAL, Blocks.GOLD, Blocks.CRYSTAL, Blocks.GRAVEL,
        Blocks.IRON_ORE, Blocks.EMBER_ROCK, Blocks.EMBER_ORE,
        Blocks.COPPER_ORE, Blocks.AZURE_ORE,
        Blocks.STARLIGHT_ORE, Blocks.JADE_ORE,
        Blocks.YAO_DIAMOND_ORE, Blocks.OBSIDIAN,
        Blocks.COBBLESTONE,
        Blocks.EMBER_BLOCK -> true
        else -> Piston.isAny(block) || Building.isStoneLike(block)
    }

    @PublishedApi internal inline fun isWoodLike(block: Int): Boolean = when (block) {
        Blocks.LOG, Blocks.PINE_LOG, Blocks.CHERRY_LOG,
        Blocks.MANGROVE_LOG, Blocks.PALM_LOG,
        Blocks.DEAD_LOG, Blocks.PLANKS, Blocks.WORKBENCH, Blocks.LEAVES,
        Blocks.SLAB, Blocks.FENCE,
        // Bamboo and stumps chop like wood (v6.62.0).
        Blocks.BAMBOO, Blocks.STUMP -> true
        else -> ((Blocks.isStairs(block) &&
            block < Blocks.STONE_STAIRS && !Building.isAny(block)) ||
            Blocks.isDoor(block) || Building.isWoodLike(block))
    }

    @PublishedApi internal inline fun isSoilLike(block: Int): Boolean = when (block) {
        Blocks.GRASS, Blocks.JUNGLE_GRASS, Blocks.DIRT, Blocks.SAND,
        Blocks.GRAVEL, Blocks.SNOW, Blocks.FARMLAND_DRY,
        Blocks.FARMLAND_WET,
        // Soft ground the hoe should speed up (v6.62.0).
        Blocks.STAR_SAND, Blocks.SNOW_LAYER,
        Blocks.MYCELIUM, Blocks.RAIN_GRASS -> true
        else -> false
    }

    /**
     * Dig speed multiplier when the selected hotbar item is [item] and the
     * target is [block]. 1f = bare hands / wrong tool.
     */
    inline fun digMultiplier(item: Int, block: Int): Float {
        val base = Enchants.baseItem(item)
        val plain = when {
            // v1.24.0: right tool clearly faster, wrong tool stays
            // near bare hands, better tiers pull further ahead.
            base == WOOD_PICK && isStoneLike(block) -> 2.6f
            base == STONE_PICK && isStoneLike(block) -> 4.2f
            base == WOOD_AXE && isWoodLike(block) -> 2.6f
            base == STONE_AXE && isWoodLike(block) -> 4.2f
            base == WOOD_HOE && isSoilLike(block) -> 2.2f
            base == STONE_HOE && isSoilLike(block) -> 3.2f
            base == YAO_PICK && isStoneLike(block) -> 9.0f
            base == IRON_PICK && isStoneLike(block) -> 6.5f
            base == IRON_AXE && isWoodLike(block) -> 6.5f
            base == IRON_HOE && isSoilLike(block) -> 4.5f
            else -> 1f
        }
        // 疾掘 (v1.19.0) multiplies on top; smaller bonus off-tool.
        return plain * Enchants.digFactor(item, plain > 1f)
    }

    /** One-line true description for the inventory info popup. */
    fun describe(item: Int): String {
        val base = Enchants.baseItem(item)
        val food = foodValue(base)
        if (food > 0f) return "食物 · 吃了恢复 " + food.toInt() + " 点饥饿"
        val plain = describePlain(base)
        // Enchanted tools list each enchantment's effect (v1.34.0).
        val enchants = Enchants.enchantsOf(item)
        if (enchants.isEmpty()) return plain
        // Manual build (v6.414.0): bag info refreshes
        // this per enchanted row.
        val sb = StringBuilder(plain).append(" · ")
        var first = true
        for ((type, level) in enchants) {
            if (!first) sb.append('；')
            first = false
            sb.append(Enchants.typeName(type))
                .append(Enchants.roman(level)).append('：')
                .append(Enchants.effectText(type, level))
        }
        return sb.toString()
    }

    private fun describePlain(base: Int): String {
        return when {
            base == YAO_PICK ->
                "镐 · 曜钻打造，挖石头和矿石飞快"
            base == COPPER_INGOT ->
                "材料 · 铜矿石烧炼而成"
            base == YAO_DIAMOND ->
                "材料 · 极深处才有的曜钻，做曜钻镐"
            base == WOOD_PICK || base == STONE_PICK || base == IRON_PICK ->
                "镐 · 挖石头和矿石更快"
            base == WOOD_AXE || base == STONE_AXE || base == IRON_AXE ->
                "斧 · 砍木头更快"
            base == WOOD_HOE || base == STONE_HOE || base == IRON_HOE ->
                "锄 · 松土种地、挖土更快"
            base == FISHING_ROD -> "鱼竿 · 对着水面点「放」钓鱼"
            base == PISTON ->
                "机关 · 接星辉线通电伸出推方块，朝向看放置方向"
            base == STICKY_PISTON ->
                "机关 · 通电推方块，断电缩回时拉回一格"
            base == RAIL ->
                "轨道 · 铺在固体方块上，邻接自动转弯上坡"
            base == POWERED_RAIL ->
                "轨道 · 接星辉线通电加速，断电刹车驻车"
            base == MINECART ->
                "矿车 · 对准轨道点放下，点车乘坐，跳跃下车"
            base == WOOL_RED || base == WOOL_BLUE ||
                base == WOOL_YELLOW || base == WOOL_GREEN ->
                "方块 · 彩色羊毛，铺地毯盖彩墙都好看"
            base == ROOF_TILE -> "方块 · 砖瓦，盖屋顶铺地面"
            base == ROOF_STAIRS ->
                "方块 · 瓦顶楼梯，朝向看放置方向，搭斜屋顶"
            base == WINDOW -> "方块 · 木框玻璃窗，透光，朝向看放置方向"
            base == PILLAR -> "方块 · 石柱，撑门廊搭亭子"
            base == BEAM -> "方块 · 木梁，沿朝向横放，搭房梁"
            base == LANTERN -> "方块 · 灯笼，夜里照亮周围"
            base == CARPET_RED || base == CARPET_BLUE ||
                base == CARPET_YELLOW || base == CARPET_GREEN ||
                base == CARPET_PURPLE || base == CARPET_WHITE ->
                "方块 · 地毯，铺在地上直接踩过去"
            base == FENCE_GATE ->
                "方块 · 篱笆门，配栅栏围院子，点放开合"
            base == CHIMNEY_BRICK ->
                "方块 · 烟囱砖，砌烟囱和壁炉"
            base == GLASS_CYAN || base == GLASS_PINK ->
                "方块 · 彩色玻璃，透光，装窗户好看"
            base == BOOKSHELF ->
                "方块 · 书架，正面朝放置方向，装书房好看"
            base == FRAME ->
                "方块 · 画框，立在地上，朝向看放置方向"
            base == FLOWER_POT ->
                "方块 · 花盆，摆在地上或桌上添点绿"
            base == BRICK_STAIRS ->
                "方块 · 砖楼梯，朝向看放置方向，砌台阶门廊"
            base == TABLE ->
                "方块 · 木桌，摆在地上，桌面还能再摆花盆"
            base == CHAIR ->
                "方块 · 木椅，椅面朝放置方向，围桌摆一圈"
            base == BENCH ->
                "方块 · 长凳，沿朝向横放，摆院子门廊"
            base == CABINET ->
                "方块 · 柜子，柜门朝放置方向，靠墙摆一排"
            base == MOSSY_WALL ->
                "方块 · 苔石墙，围院子跳不过，配篱笆门"
            base == BRICK_WALL ->
                "方块 · 砖墙，围院子跳不过，配篱笆门"
            base == LOG_STAIRS ->
                "方块 · 原木台阶，朝向看放置方向，搭门廊"
            base == MOSSY_STONE_BRICK ->
                "方块 · 苔纹石砖，砌旧墙和庭院地面"
            base == BLUE_PATTERN_BRICK ->
                "方块 · 蓝纹石砖，灰砖上描蓝纹，砌墙铺地都好看"
            base == MAPLE_STAIRS ->
                "方块 · 枫木台阶，朝向看放置方向，搭门廊楼梯"
            base == DISPLAY_CABINET ->
                "方块 · 展示柜，玻璃柜门朝放置方向，靠墙摆一排"
            base == BLUESTONE_STAIRS ->
                "方块 · 青石台阶，朝向看放置方向，砌门廊楼梯"
            base == CHERRY_STAIRS ->
                "方块 · 樱木台阶，粉褐木面带花瓣点，搭门廊楼梯"
            base == STONE_BRICK_STAIRS ->
                "方块 · 石砖台阶，灰砖错缝带磨边，砌门廊楼梯"
            base == BAMBOO_STAIRS ->
                "方块 · 竹木台阶，青绿竹节面，搭门廊楼梯"
            base == MOSSY_STAIRS ->
                "方块 · 苔纹台阶，灰砖带苔斑，砌庭院门廊"
            base == BLUE_PATTERN_STAIRS ->
                "方块 · 蓝纹台阶，灰砖描蓝纹，砌门廊楼梯"
            base == SANDSTONE_STAIRS ->
                "方块 · 沙岩台阶，暖沙色带层理纹，砌门廊楼梯"
            base == BASALT_STAIRS ->
                "方块 · 玄武岩台阶，深灰柱状节理纹，砌门廊楼梯"
            base == AWNING ->
                "方块 · 木遮阳篷，红白条纹篷面朝放置方向斜下，装门窗上方"
            base == BALUSTRADE ->
                "方块 · 石栏杆，横在朝向前方连排围阳台桥边，跳不过去"
            base == ARCH_DECK ->
                "方块 · 木拱桥面，沿朝向连排跨河跨沟，桥心微拱走得稳"
            // Newer ores (v6.67.0): real descriptions
            // instead of the generic material line.
            base == Blocks.COPPER_ORE ->
                "矿石 · 浅层常见，烧炼成铜锭"
            base == Blocks.AZURE_ORE ->
                "矿石 · 洞里微微发蓝光，挖了涨经验"
            base == Blocks.STARLIGHT_ORE ->
                "矿石 · 星辉微光，越深越常见"
            base == Blocks.JADE_ORE ->
                "矿石 · 翠玉微光，深处才有"
            base == Blocks.YAO_DIAMOND_ORE ->
                "矿石 · 极深处曜钻，微光最亮，经验最高"
            // Desc bounds hoist (v6.308.0): direct
            // comparisons, no range contains.
            base >= 1 && base <= 127 -> {
                val h = Blocks.hardness(base)
                when {
                    h >= 4f -> "方块 · 很硬，徒手挖要好几秒"
                    h >= 2f -> "方块 · 偏硬，用对工具挖得快"
                    h >= 1f -> "方块 · 硬度中等"
                    else -> "方块 · 松软好挖"
                }
            }
            else -> "材料 · 合成时用得上"
        }
    }
}

class Recipe(
    val result: Int,
    val resultCount: Int,
    val cost: Map<Int, Int>
) {
    fun costText(): String {
        // Manual build (v6.412.0): recipe lists
        // refresh this per row.
        val sb = StringBuilder()
        var first = true
        for ((id, count) in cost) {
            if (!first) sb.append(" + ")
            first = false
            sb.append(Items.name(id)).append('×')
                .append(count)
        }
        return sb.toString()
    }
}

object Crafting {
    val RECIPES = listOf(
        Recipe(Blocks.PLANKS.toInt(), 4, mapOf(Blocks.LOG.toInt() to 1)),
        Recipe(Items.STICK, 4, mapOf(Blocks.PLANKS.toInt() to 2)),
        Recipe(Blocks.WORKBENCH.toInt(), 1, mapOf(Blocks.PLANKS.toInt() to 4)),
        Recipe(
            Items.WOOD_PICK, 1,
            mapOf(Blocks.PLANKS.toInt() to 3, Items.STICK to 2)
        ),
        Recipe(
            Items.STONE_PICK, 1,
            mapOf(Blocks.STONE.toInt() to 3, Items.STICK to 2)
        ),
        Recipe(
            Items.WOOD_AXE, 1,
            mapOf(Blocks.PLANKS.toInt() to 3, Items.STICK to 2)
        ),
        Recipe(
            Items.STONE_AXE, 1,
            mapOf(Blocks.STONE.toInt() to 3, Items.STICK to 2)
        ),
        Recipe(Items.BERRY_BREAD, 1, mapOf(Items.BERRY to 3)),
        // Bed: plank frame + leaf stuffing (original recipe).
        Recipe(
            Blocks.BED.toInt(), 1,
            mapOf(Blocks.PLANKS.toInt() to 3, Blocks.LEAVES.toInt() to 3)
        ),
        // Building blocks (v1.5.0), original ratios.
        Recipe(Blocks.STAIRS.toInt(), 4, mapOf(Blocks.PLANKS.toInt() to 6)),
        Recipe(Blocks.SLAB.toInt(), 6, mapOf(Blocks.PLANKS.toInt() to 3)),
        Recipe(
            Blocks.FENCE.toInt(), 3,
            mapOf(Items.STICK to 4, Blocks.PLANKS.toInt() to 2)
        ),
        Recipe(Blocks.DOOR_CLOSED.toInt(), 1, mapOf(Blocks.PLANKS.toInt() to 6)),
        Recipe(
            Blocks.TORCH.toInt(), 4,
            mapOf(Items.STICK to 2, Blocks.LEAVES.toInt() to 1)
        ),
        // Stone building variants (v1.6.0).
        Recipe(
            Blocks.STONE_STAIRS.toInt(), 4,
            mapOf(Blocks.STONE_BRICK.toInt() to 6)
        ),
        Recipe(
            Blocks.STONE_SLAB.toInt(), 6,
            mapOf(Blocks.STONE_BRICK.toInt() to 3)
        ),
        Recipe(
            Blocks.STONE_WALL.toInt(), 6,
            mapOf(Blocks.STONE.toInt() to 6)
        ),
        // Farming (v1.8.0), original ratios.
        Recipe(
            Items.WOOD_HOE, 1,
            mapOf(Blocks.PLANKS.toInt() to 2, Items.STICK to 2)
        ),
        Recipe(
            Items.STONE_HOE, 1,
            mapOf(Blocks.STONE.toInt() to 2, Items.STICK to 2)
        ),
        Recipe(Items.BERRY_SEEDS, 2, mapOf(Items.BERRY to 1)),
        Recipe(Items.WHEAT_SEEDS, 2, mapOf(Items.WHEAT to 1)),
        Recipe(Items.BREAD, 1, mapOf(Items.WHEAT to 3)),
        // Fishing + iron (v1.12.0), original ratios. Smelting is a
        // simplified craft: coal ore + iron ore -> iron ingot.
        Recipe(
            Items.FISHING_ROD, 1,
            mapOf(Items.STICK to 3, Blocks.LEAVES.toInt() to 2)
        ),
        Recipe(
            Items.IRON_INGOT, 1,
            mapOf(Blocks.COAL.toInt() to 1, Blocks.IRON_ORE.toInt() to 1)
        ),
        Recipe(
            Items.IRON_PICK, 1,
            mapOf(Items.IRON_INGOT to 3, Items.STICK to 2)
        ),
        // Ore expansion (v6.3.0): copper smelting,
        // yao diamond gem and pick.
        Recipe(
            Items.COPPER_INGOT, 1,
            mapOf(Blocks.COAL.toInt() to 1, Blocks.COPPER_ORE.toInt() to 1)
        ),
        Recipe(
            Items.YAO_DIAMOND, 1,
            mapOf(Blocks.YAO_DIAMOND_ORE.toInt() to 1, Blocks.COAL.toInt() to 1)
        ),
        Recipe(
            Items.YAO_PICK, 1,
            mapOf(Items.YAO_DIAMOND to 3, Items.STICK to 2)
        ),
        Recipe(
            Items.IRON_AXE, 1,
            mapOf(Items.IRON_INGOT to 3, Items.STICK to 2)
        ),
        Recipe(
            Items.IRON_HOE, 1,
            mapOf(Items.IRON_INGOT to 2, Items.STICK to 2)
        ),
        Recipe(
            Items.COOKED_FISH, 1,
            mapOf(Items.RAW_FISH to 1, Blocks.COAL.toInt() to 1)
        ),
        // Glass by firing sand (v6.70.0), same
        // smelting shorthand as iron.
        Recipe(
            Blocks.GLASS.toInt(), 2,
            mapOf(Blocks.SAND.toInt() to 2, Blocks.COAL.toInt() to 1)
        ),
        // Chest and campfire (v6.71.0) finally craftable.
        Recipe(
            Blocks.CHEST.toInt(), 1,
            mapOf(Blocks.PLANKS.toInt() to 8)
        ),
        Recipe(
            Blocks.CAMPFIRE.toInt(), 1,
            mapOf(
                Blocks.LOG.toInt() to 3,
                Blocks.COAL.toInt() to 1,
                Items.STICK to 2
            )
        ),
        // Star gate (v1.20.0), original ratio.
        Recipe(
            Blocks.STAR_GATE.toInt(), 1,
            mapOf(
                Blocks.CRYSTAL.toInt() to 2,
                Blocks.STONE_BRICK.toInt() to 4,
                Blocks.GOLD.toInt() to 2
            )
        ),
        // Ember block (v1.20.0): four ember crystals fused.
        Recipe(
            Blocks.EMBER_BLOCK.toInt(), 1,
            mapOf(Items.EMBER_CRYSTAL to 4)
        ),
        // Star-glow signal contraptions (v1.23.0), original ratios.
        Recipe(
            Blocks.SIGNAL_WIRE.toInt(), 4,
            mapOf(Blocks.CRYSTAL.toInt() to 1, Items.STICK to 2)
        ),
        Recipe(
            Blocks.SIGNAL_LEVER.toInt(), 1,
            mapOf(Items.STICK to 1, Blocks.STONE.toInt() to 2)
        ),
        Recipe(
            Blocks.SIGNAL_PLATE.toInt(), 1,
            mapOf(Blocks.STONE_BRICK.toInt() to 2, Blocks.PLANKS.toInt() to 2)
        ),
        Recipe(
            Blocks.SIGNAL_LAMP.toInt(), 1,
            mapOf(
                Blocks.CRYSTAL.toInt() to 1, Blocks.GLASS.toInt() to 2,
                Items.STICK to 1
            )
        ),
        // Pistons (v1.26.0), original ratios.
        Recipe(
            Items.PISTON, 1,
            mapOf(
                Blocks.PLANKS.toInt() to 3, Blocks.STONE.toInt() to 2,
                Items.IRON_INGOT to 1, Blocks.SIGNAL_WIRE.toInt() to 1
            )
        ),
        Recipe(
            Items.STICKY_PISTON, 1,
            mapOf(
                Items.PISTON to 1, Blocks.LEAVES.toInt() to 2,
                Items.BERRY to 1
            )
        ),
        // Rails + minecart (v1.27.0), original ratios.
        Recipe(
            Items.RAIL, 8,
            mapOf(
                Items.IRON_INGOT to 2, Items.STICK to 3,
                Blocks.STONE.toInt() to 1
            )
        ),
        Recipe(
            Items.POWERED_RAIL, 4,
            mapOf(
                Items.IRON_INGOT to 2, Blocks.CRYSTAL.toInt() to 1,
                Items.STICK to 2
            )
        ),
        Recipe(
            Items.MINECART, 1,
            mapOf(Items.IRON_INGOT to 3, Blocks.PLANKS.toInt() to 2)
        ),
        // Building expansion (v1.30.0), original ratios. Dyed
        // wool: plain wool plus a natural dye source.
        Recipe(
            Items.WOOL_RED, 1,
            mapOf(Blocks.WOOL.toInt() to 1, Items.BERRY to 1)
        ),
        Recipe(
            Items.WOOL_BLUE, 1,
            mapOf(Blocks.WOOL.toInt() to 1, Blocks.FLOWER_BLUE.toInt() to 1)
        ),
        Recipe(
            Items.WOOL_YELLOW, 1,
            mapOf(
                Blocks.WOOL.toInt() to 1,
                Blocks.FLOWER_YELLOW.toInt() to 1
            )
        ),
        Recipe(
            Items.WOOL_GREEN, 1,
            mapOf(Blocks.WOOL.toInt() to 1, Blocks.LEAVES.toInt() to 1)
        ),
        Recipe(
            Items.ROOF_TILE, 4,
            mapOf(Blocks.BRICK.toInt() to 2, Blocks.STONE.toInt() to 2)
        ),
        Recipe(
            Items.ROOF_STAIRS, 4,
            mapOf(Items.ROOF_TILE to 6)
        ),
        Recipe(
            Items.WINDOW, 2,
            mapOf(Blocks.PLANKS.toInt() to 2, Blocks.GLASS.toInt() to 2)
        ),
        Recipe(
            Items.PILLAR, 2,
            mapOf(Blocks.STONE_BRICK.toInt() to 3)
        ),
        Recipe(
            Items.BEAM, 2,
            mapOf(Blocks.LOG.toInt() to 2)
        ),
        Recipe(
            Items.LANTERN, 1,
            mapOf(
                Items.STICK to 2, Blocks.GLASS.toInt() to 1,
                Blocks.COAL.toInt() to 1
            )
        ),
        // Building expansion II (v1.36.0), original ratios.
        Recipe(
            Items.CARPET_RED, 2,
            mapOf(Blocks.WOOL.toInt() to 1, Items.BERRY to 1)
        ),
        Recipe(
            Items.CARPET_BLUE, 2,
            mapOf(
                Blocks.WOOL.toInt() to 1,
                Blocks.FLOWER_BLUE.toInt() to 1
            )
        ),
        Recipe(
            Items.FENCE_GATE, 2,
            mapOf(Items.STICK to 4, Blocks.PLANKS.toInt() to 2)
        ),
        Recipe(
            Items.CHIMNEY_BRICK, 4,
            mapOf(Blocks.BRICK.toInt() to 4, Blocks.COAL.toInt() to 1)
        ),
        Recipe(
            Items.GLASS_CYAN, 2,
            mapOf(
                Blocks.GLASS.toInt() to 2,
                Blocks.FLOWER_BLUE.toInt() to 1
            )
        ),
        Recipe(
            Items.GLASS_PINK, 2,
            mapOf(Blocks.GLASS.toInt() to 2, Items.BERRY to 1)
        ),
        // Building expansion III (v1.38.0), original ratios.
        Recipe(
            Items.BOOKSHELF, 1,
            mapOf(Blocks.PLANKS.toInt() to 4, Items.BERRY to 2)
        ),
        Recipe(
            Items.FRAME, 2,
            mapOf(Items.STICK to 4, Blocks.WOOL.toInt() to 1)
        ),
        Recipe(
            Items.FLOWER_POT, 1,
            mapOf(
                Blocks.BRICK.toInt() to 2,
                Blocks.FLOWER_YELLOW.toInt() to 1
            )
        ),
        Recipe(
            Items.BRICK_STAIRS, 4,
            mapOf(Items.CHIMNEY_BRICK to 6)
        ),
        // Building expansion IV (v1.40.0), original ratios.
        Recipe(
            Items.TABLE, 1,
            mapOf(Blocks.PLANKS.toInt() to 4, Items.STICK to 2)
        ),
        Recipe(
            Items.CHAIR, 2,
            mapOf(Blocks.PLANKS.toInt() to 2, Items.STICK to 2)
        ),
        Recipe(
            Items.BENCH, 1,
            mapOf(Blocks.PLANKS.toInt() to 3, Items.STICK to 2)
        ),
        // Building expansion V (v1.42.0), original ratios.
        Recipe(
            Items.CABINET, 1,
            mapOf(Blocks.PLANKS.toInt() to 6)
        ),
        Recipe(
            Items.MOSSY_WALL, 6,
            mapOf(Blocks.STONE.toInt() to 6, Blocks.LEAVES.toInt() to 2)
        ),
        Recipe(
            Items.BRICK_WALL, 6,
            mapOf(Blocks.BRICK.toInt() to 6)
        ),
        Recipe(
            Items.LOG_STAIRS, 4,
            mapOf(Blocks.LOG.toInt() to 6)
        ),
        // Building expansion VI (v1.44.0), original ratios:
        // wool plus a natural dye source, two carpets each.
        Recipe(
            Items.CARPET_YELLOW, 2,
            mapOf(
                Blocks.WOOL.toInt() to 1,
                Blocks.FLOWER_YELLOW.toInt() to 1
            )
        ),
        Recipe(
            Items.CARPET_GREEN, 2,
            mapOf(Blocks.WOOL.toInt() to 1, Blocks.LEAVES.toInt() to 1)
        ),
        Recipe(
            Items.CARPET_PURPLE, 2,
            mapOf(
                Blocks.WOOL.toInt() to 1, Items.BERRY to 1,
                Blocks.FLOWER_BLUE.toInt() to 1
            )
        ),
        Recipe(
            Items.CARPET_WHITE, 2,
            mapOf(Blocks.WOOL.toInt() to 1, Blocks.SNOW.toInt() to 1)
        ),
        // Enchanting table (v1.19.0), original ratio.
        Recipe(
            Blocks.ENCHANT_TABLE.toInt(), 1,
            mapOf(
                Blocks.CRYSTAL.toInt() to 2,
                Blocks.PLANKS.toInt() to 4,
                Blocks.STONE.toInt() to 2
            )
        ),
        // Mossy stone brick (v1.46.0), original ratio.
        Recipe(
            Items.MOSSY_STONE_BRICK, 4,
            mapOf(Blocks.STONE_BRICK to 4, Blocks.LEAVES to 2)
        ),
        // Blue-pattern stone brick (v1.47.0), original ratio.
        Recipe(
            Items.BLUE_PATTERN_BRICK, 4,
            mapOf(Blocks.STONE_BRICK to 4, Blocks.FLOWER_BLUE to 2)
        ),
        // Maple stairs (v1.49.0), original ratio.
        Recipe(
            Items.MAPLE_STAIRS, 4,
            mapOf(Blocks.PLANKS.toInt() to 6)
        ),
        // Display cabinet (v1.51.0), original ratio.
        Recipe(
            Items.DISPLAY_CABINET, 1,
            mapOf(Blocks.PLANKS.toInt() to 4, Blocks.GLASS.toInt() to 2)
        ),
        // Bluestone stairs (v1.53.0), original ratio.
        Recipe(
            Items.BLUESTONE_STAIRS, 4,
            mapOf(Blocks.STONE_BRICK to 6)
        ),
        // Cherry-wood stairs (v1.55.0), original ratio.
        Recipe(
            Items.CHERRY_STAIRS, 4,
            mapOf(Blocks.PLANKS.toInt() to 6)
        ),
        // Stone-brick stairs (v1.57.0), original ratio.
        Recipe(
            Items.STONE_BRICK_STAIRS, 4,
            mapOf(Blocks.STONE_BRICK to 6)
        ),
        // Bamboo stairs (v1.59.0), original ratio.
        Recipe(
            Items.BAMBOO_STAIRS, 4,
            mapOf(Blocks.BAMBOO to 6)
        ),
        // Mossy stairs (v1.61.0), original ratio.
        Recipe(
            Items.MOSSY_STAIRS, 4,
            mapOf(Items.MOSSY_STONE_BRICK to 6)
        ),
        // Blue-pattern stairs (v1.63.0), original ratio.
        Recipe(
            Items.BLUE_PATTERN_STAIRS, 4,
            mapOf(Items.BLUE_PATTERN_BRICK to 6)
        ),
        // Sandstone stairs (v1.65.0), original ratio.
        Recipe(
            Items.SANDSTONE_STAIRS, 4,
            mapOf(Blocks.SANDSTONE to 6)
        ),
        // Basalt stairs (v1.67.0), original ratio: basalt
        // itself drops stone, so the recipe uses stone+coal.
        Recipe(
            Items.BASALT_STAIRS, 4,
            mapOf(Blocks.STONE to 6, Blocks.COAL to 1)
        ),
        // Wooden awning (v1.69.0), original ratio.
        Recipe(
            Items.AWNING, 2,
            mapOf(Blocks.WOOL to 3, Blocks.PLANKS to 3)
        ),
        // Stone balustrade (v1.71.0), original ratio.
        Recipe(
            Items.BALUSTRADE, 2,
            mapOf(Blocks.STONE_BRICK to 3, Items.STICK to 2)
        ),
        // Wooden arch bridge deck (v1.78.0), original ratio.
        Recipe(
            Items.ARCH_DECK, 2,
            mapOf(Blocks.PLANKS to 5, Items.STICK to 2)
        ),
        // Cobblestone chain (v4.2.0): lava-meets-water
        // cobble and watchtower rubble enter crafting.
        Recipe(
            Blocks.STONE_BRICK.toInt(), 2,
            mapOf(Blocks.COBBLESTONE to 4)
        ),
        Recipe(
            Blocks.STONE_WALL.toInt(), 4,
            mapOf(Blocks.COBBLESTONE to 6)
        ),
        Recipe(
            Blocks.STONE.toInt(), 2,
            mapOf(Blocks.COBBLESTONE to 2, Blocks.COAL.toInt() to 1)
        ),
        Recipe(
            Blocks.SIGNAL_LAMP.toInt(), 1,
            mapOf(
                Blocks.OBSIDIAN to 2,
                Blocks.CRYSTAL.toInt() to 1,
                Blocks.GLASS.toInt() to 2
            )
        ),
        // Sandstone from pressed sand (v6.72.0).
        Recipe(
            Blocks.SANDSTONE.toInt(), 1,
            mapOf(Blocks.SAND.toInt() to 4)
        ),
        // Fired brick (v6.73.0).
        Recipe(
            Blocks.BRICK.toInt(), 2,
            mapOf(
                Blocks.STONE.toInt() to 2,
                Blocks.GRAVEL.toInt() to 2
            )
        ),
        // Crushed cobble gravel (v6.74.0).
        Recipe(
            Blocks.GRAVEL.toInt(), 2,
            mapOf(Blocks.COBBLESTONE to 2)
        ),
        // Mixed dirt (v6.75.0).
        Recipe(
            Blocks.DIRT.toInt(), 2,
            mapOf(
                Blocks.GRAVEL.toInt() to 1,
                Blocks.SAND.toInt() to 1
            )
        ),
        // Seeded grass block (v6.76.0).
        Recipe(
            Blocks.GRASS.toInt(), 1,
            mapOf(
                Blocks.DIRT.toInt() to 1,
                Items.WHEAT_SEEDS to 1
            )
        ),
        // Rebound cobble (v6.77.0).
        Recipe(
            Blocks.COBBLESTONE, 2,
            mapOf(
                Blocks.STONE.toInt() to 1,
                Blocks.GRAVEL.toInt() to 1
            )
        ),
        // Sifted sand (v6.78.0).
        Recipe(
            Blocks.SAND.toInt(), 2,
            mapOf(Blocks.GRAVEL.toInt() to 2)
        ),
        // Cast obsidian (v6.79.0).
        Recipe(
            Blocks.OBSIDIAN, 2,
            mapOf(
                Blocks.STONE.toInt() to 2,
                Blocks.CRYSTAL.toInt() to 1
            )
        ),
        // Pressed ice (v6.120.0): snow blocks pack
        // into ice, so snow country builds with ice
        // without hunting a frozen lake to mine.
        Recipe(
            Blocks.ICE.toInt(), 2,
            mapOf(Blocks.SNOW.toInt() to 2)
        ),
        // Seeded jungle grass (v6.132.0): digging it
        // drops dirt, so the block itself was
        // unobtainable in survival while plain grass
        // already had a seeding recipe. Same ratio,
        // berry seeds for the jungle topsoil.
        Recipe(
            Blocks.JUNGLE_GRASS.toInt(), 1,
            mapOf(
                Blocks.DIRT.toInt() to 1,
                Items.BERRY_SEEDS to 1
            )
        ),
        // Seeded rainforest grass (v6.135.0): same
        // topsoil rule as jungle grass -- digging
        // drops dirt, so the block itself needs a
        // seeding recipe to exist in survival.
        Recipe(
            Blocks.RAIN_GRASS.toInt(), 1,
            mapOf(
                Blocks.DIRT.toInt() to 1,
                Items.BERRY_SEEDS to 1
            )
        )
    )

    /**
     * 2x2 crafting grid match (v6.137.0): the recipe
     * whose cost is exactly the placed cells (same
     * item in several cells counts several times),
     * or null. Tapping an item never shows a recipe;
     * only what the player placed can match.
     */
    fun matchGrid(cells: List<Int>): Recipe? {
        val counts = HashMap<Int, Int>()
        for (item in cells) {
            if (item > 0) {
                counts[item] = (counts[item] ?: 0) + 1
            }
        }
        if (counts.isEmpty()) return null
        return RECIPES.firstOrNull { it.cost == counts }
    }

    inline fun canCraft(inventory: Inventory, recipe: Recipe): Boolean =
        inventory.creative || inventory.canAfford(recipe.cost)

    /** First missing material as "名字×数量", or null when craftable. */
    fun missingText(inventory: Inventory, recipe: Recipe): String? {
        if (inventory.creative) return null
        for ((item, amount) in recipe.cost) {
            val have = inventory.count(item)
            if (have < amount) return "${Items.name(item)}还差 ${amount - have} 个"
        }
        return null
    }

    /**
     * Craft once: deduct materials (never in creative mode) and add the
     * result. Returns false without changing anything when materials are short.
     */
    fun craft(inventory: Inventory, recipe: Recipe): Boolean {
        if (!inventory.creative && !inventory.pay(recipe.cost)) return false
        inventory.add(recipe.result, recipe.resultCount)
        return true
    }
}

/**
 * Durability of the currently-used tool of each kind. One value per tool
 * kind (spare tools of the same kind start fresh when the current one
 * breaks). Pure logic, unit tested. Old saves without the field load full.
 */
class ToolDurability {
    @PublishedApi internal val left = HashMap<Int, Int>()

    inline fun remaining(item: Int): Int {
        val max = Items.maxDurability(item)
        if (max == 0) return 0
        return (left[item] ?: max).coerceIn(0, max)
    }

    /** 0..1 fraction for the durability bar; -1 when not a tool. */
    inline fun fraction(item: Int): Float {
        val max = Items.maxDurability(item)
        if (max == 0) return -1f
        return remaining(item).toFloat() / max
    }

    /**
     * Wear the tool by one use. Returns true when it just broke (remaining
     * hit zero); the caller removes one from the inventory and the next
     * spare of the same kind starts at full durability.
     */
    fun wear(item: Int, creative: Boolean): Boolean {
        if (creative || !Items.isTool(item)) return false
        val now = remaining(item) - 1
        if (now <= 0) {
            left.remove(item)
            return true
        }
        left[item] = now
        return false
    }

    fun reset() = left.clear()

    /** Set remaining durability (enchanting carries it to the variant). */
    fun setRemaining(item: Int, value: Int) {
        val max = Items.maxDurability(item)
        if (max == 0) return
        if (value >= max) left.remove(item)
        else if (value > 0) left[item] = value
    }

    /** Save encoding "item:left,..."; empty = everything full. */
    fun encode(): String {
        // IntArray key sort (v6.390.0): no entry list,
        // no comparator lambda on the save path.
        if (left.isEmpty()) return ""
        val keys = IntArray(left.size)
        var i = 0
        for (k in left.keys) keys[i++] = k
        keys.sort()
        val sb = StringBuilder()
        for (k in keys) {
            if (sb.isNotEmpty()) sb.append(',')
            sb.append(k).append(':').append(left[k])
        }
        return sb.toString()
    }

    fun decode(text: String?): Boolean {
        left.clear()
        if (text.isNullOrBlank()) return false
        // Scalar segments (v6.442.0): indexOf scan, no
        // split lists; format and bounds unchanged.
        // Int range parse (v6.462.0): no substring.
        var segStart = 0
        while (true) {
            val comma = text.indexOf(',', segStart)
            val segEnd = if (comma < 0) text.length else comma
            val colon = text.indexOf(':', segStart)
            val colon2 = if (colon in segStart until segEnd) {
                text.indexOf(':', colon + 1)
            } else -1
            if (colon in segStart until segEnd &&
                colon2 !in segStart until segEnd
            ) {
                val item = Inventory.parseIntRange(
                    text, segStart, colon)
                val value = Inventory.parseIntRange(
                    text, colon + 1, segEnd)
                if (item != null && value != null) {
                    val max = Items.maxDurability(item)
                    if (max > 0 && value >= 1 && value < max) {
                        left[item] = value
                    }
                }
            }
            if (comma < 0) break
            segStart = comma + 1
        }
        return true
    }
}
