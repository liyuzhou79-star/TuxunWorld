package com.tuxunworld.android

/**
 * Creative inventory, rebuilt from scratch
 * (v6.152.0, device order: the old creative bag
 * was wholly wrong, delete it and rethink; do
 * not reuse its code. Survival bag untouched).
 *
 * Shape follows the classic creative inventory
 * the player approved as reference: icon tabs
 * along the top and bottom edges of a light
 * panel, a scrolling slot grid in the middle,
 * the hotbar under the grid with a delete slot.
 * Pure logic here; the view lives in
 * MainActivity.refreshCreativeBag and shares
 * nothing with the survival bag's layout or
 * selection state.
 */
object CreativeBag {
    const val TAB_BUILDING = 0
    const val TAB_NATURE = 1
    const val TAB_FUNCTIONAL = 2
    const val TAB_MECHANICAL = 3
    const val TAB_DECOR = 4
    const val TAB_SEARCH = 5
    const val TAB_TOOLS = 6
    const val TAB_FOOD = 7
    const val TAB_INGREDIENTS = 8
    const val TAB_ALL = 9

    /** One tab: label plus the item whose icon
     *  stands for it, like the classic tabs. */
    class Tab(val id: Int, val label: String, val icon: Int)

    val TOP_TABS = listOf(
        Tab(TAB_BUILDING, "建筑", Blocks.BRICK),
        Tab(TAB_NATURE, "自然", Blocks.GRASS),
        Tab(TAB_FUNCTIONAL, "功能", Blocks.WORKBENCH),
        Tab(TAB_MECHANICAL, "机械", Items.PISTON),
        Tab(TAB_DECOR, "装饰", Items.BOOKSHELF),
        Tab(TAB_SEARCH, "搜索", Blocks.CRYSTAL)
    )
    val BOTTOM_TABS = listOf(
        Tab(TAB_TOOLS, "工具", Items.IRON_PICK),
        Tab(TAB_FOOD, "食物", Items.BREAD),
        Tab(TAB_INGREDIENTS, "材料", Items.IRON_INGOT),
        Tab(TAB_ALL, "全部", Blocks.CHEST)
    )
    val ALL_TABS = TOP_TABS + BOTTOM_TABS
    /** One merged tab row (v6.210.0 device order):
     *  all first and default, then categories,
     *  search last. No second row. */
    val SINGLE_TABS = listOf(
        Tab(TAB_ALL, "全部", Blocks.CHEST)
    ) + TOP_TABS.filter { it.id != TAB_SEARCH } +
        BOTTOM_TABS.filter { it.id != TAB_ALL } +
        listOf(Tab(TAB_SEARCH, "搜索", Blocks.CRYSTAL))
    /** Grid cells built per batch (v6.210.0):
     *  building the whole catalog at once crashed
     *  all/search on device. */
    const val GRID_BATCH_ROWS = 8

    /** Every item the creative grid can offer.
     *  Built once (v6.368.0): tab switches and
     *  search keystrokes rebuilt and deduped the
     *  whole catalog on every call. Read-only. */
    private val catalogCache: List<Int> =
        (Blocks.PLACEABLE + Items.ALL).distinct()

    fun catalog(): List<Int> = catalogCache

    /** Catalog names built once (v6.372.0):
     *  search re-ran the long Items.name chain
     *  for every item on every keystroke.
     *  Same order as the catalog. */
    private val catalogNames: List<String> =
        catalogCache.map { Items.name(it) }

    /** Category tab results built once
     *  (v6.370.0): every tab switch re-filtered
     *  the whole catalog and re-ran the long
     *  categoryOf chain per item. Read-only;
     *  contents and order unchanged. */
    private val tabCache: Array<List<Int>> =
        Array(TAB_ALL + 1) { tab ->
            if (tab == TAB_ALL || tab == TAB_SEARCH) {
                catalogCache
            } else {
                catalogCache.filter { categoryOf(it) == tab }
            }
        }

    /**
     * The one category tab an item belongs to.
     * Every catalog item lands in exactly one of
     * the eight category tabs; search and all are
     * views over the whole catalog, not homes.
     */
    fun categoryOf(item: Int): Int {
        val base = Enchants.baseItem(item)
        if (Items.isTool(base)) return TAB_TOOLS
        if (Items.isFood(base) ||
            base == Items.BERRY_SEEDS ||
            base == Items.WHEAT_SEEDS ||
            base == Items.WHEAT
        ) {
            return TAB_FOOD
        }
        if (base == Items.STICK ||
            base == Items.IRON_INGOT ||
            base == Items.COPPER_INGOT ||
            base == Items.EMBER_CRYSTAL ||
            base == Items.YAO_DIAMOND ||
            base == Blocks.COAL || base == Blocks.GOLD ||
            base == Blocks.CRYSTAL ||
            base == Blocks.IRON_ORE ||
            base == Blocks.COPPER_ORE ||
            base == Blocks.AZURE_ORE ||
            base == Blocks.STARLIGHT_ORE ||
            base == Blocks.JADE_ORE ||
            base == Blocks.YAO_DIAMOND_ORE ||
            base == Blocks.EMBER_ORE
        ) {
            return TAB_INGREDIENTS
        }
        if (base == Items.PISTON ||
            base == Items.STICKY_PISTON ||
            base == Items.RAIL ||
            base == Items.POWERED_RAIL ||
            base == Items.MINECART ||
            Signal.isSignalBlock(base)
        ) {
            return TAB_MECHANICAL
        }
        if (Building.isBuildingItem(base)) {
            return when (base) {
                Items.TABLE, Items.CHAIR, Items.BENCH,
                Items.CABINET, Items.DISPLAY_CABINET,
                Items.LANTERN, Items.FENCE_GATE ->
                    TAB_FUNCTIONAL
                Items.WOOL_RED, Items.WOOL_BLUE,
                Items.WOOL_YELLOW, Items.WOOL_GREEN,
                Items.CARPET_RED, Items.CARPET_BLUE,
                Items.CARPET_YELLOW, Items.CARPET_GREEN,
                Items.CARPET_PURPLE, Items.CARPET_WHITE,
                Items.WINDOW, Items.GLASS_CYAN,
                Items.GLASS_PINK, Items.BOOKSHELF,
                Items.FRAME, Items.FLOWER_POT,
                Items.AWNING -> TAB_DECOR
                else -> TAB_BUILDING
            }
        }
        if (base == Blocks.WORKBENCH ||
            base == Blocks.CHEST ||
            base == Blocks.TORCH ||
            Blocks.isDoor(base) || Blocks.isBed(base) ||
            base == Blocks.FENCE ||
            base == Blocks.ENCHANT_TABLE ||
            base == Blocks.CAMPFIRE ||
            base == Blocks.STAR_GATE
        ) {
            return TAB_FUNCTIONAL
        }
        if (base == Blocks.GLASS || base == Blocks.WOOL) {
            return TAB_DECOR
        }
        if (Blocks.isGroundCover(base) ||
            base == Blocks.GRASS || base == Blocks.DIRT ||
            base == Blocks.JUNGLE_GRASS ||
            base == Blocks.RAIN_GRASS ||
            base == Blocks.MYCELIUM ||
            base == Blocks.SAND || base == Blocks.GRAVEL ||
            base == Blocks.SNOW || base == Blocks.ICE ||
            base == Blocks.LEAVES ||
            base == Blocks.LEAVES_DARK ||
            base == Blocks.LEAVES_LIGHT ||
            base == Blocks.CHERRY_LEAVES ||
            base == Blocks.MAPLE_LEAVES ||
            base == Blocks.LOG || base == Blocks.PINE_LOG ||
            base == Blocks.CHERRY_LOG ||
            base == Blocks.MANGROVE_LOG ||
            base == Blocks.PALM_LOG ||
            base == Blocks.DEAD_LOG ||
            base == Blocks.CACTUS ||
            base == Blocks.BERRY_BUSH ||
            base == Blocks.STUMP ||
            base == Blocks.MANGROVE_ROOT ||
            base == Blocks.MUSHROOM_CAP ||
            base == Blocks.MOSS_STONE ||
            base == Blocks.SHELL_SAND ||
            base == Blocks.MUSHROOM_DIRT ||
            base == Blocks.TWIG_DIRT ||
            base == Blocks.STAR_SAND ||
            base == Blocks.EMBER_ROCK ||
            base == Blocks.BASALT ||
            base == Blocks.STALACTITE ||
            base == Blocks.FARMLAND_DRY ||
            base == Blocks.FARMLAND_WET
        ) {
            return TAB_NATURE
        }
        return TAB_BUILDING
    }

    // Range scan (v6.494.0): query bounds
    // scanned in place, names matched with
    // regionMatches; no trim copy on
    // every search keystroke.
    private fun containsRange(
        field: String, query: String,
        start: Int, end: Int
    ): Boolean {
        val len = end - start
        if (len <= 0) return true
        val last = field.length - len
        var i = 0
        while (i <= last) {
            if (field.regionMatches(
                    i, query, start, len)
            ) return true
            i++
        }
        return false
    }

    /** Items shown for [tab]; search filters the
     *  whole catalog by name. */
    fun itemsFor(tab: Int, query: String): List<Int> {
        val all = catalog()
        return when (tab) {
            TAB_ALL -> all
            TAB_SEARCH -> {
                var start = 0
                var end = query.length
                while (start < end &&
                    query[start].isWhitespace()) start++
                while (end > start &&
                    query[end - 1].isWhitespace()) end--
                if (start >= end) {
                    all
                } else {
                    all.filterIndexed { i, _ ->
                        containsRange(
                            catalogNames[i], query,
                            start, end)
                    }
                }
            }
            else -> if (tab >= 0 && tab <= TAB_ALL) tabCache[tab] else all.filter { categoryOf(it) == tab }
        }
    }

    /** Grid columns that fill [contentWDp] with
     *  classic square slots, never fewer than 9. */
    fun cols(contentWDp: Float): Int =
        (contentWDp / 68f).toInt().coerceIn(9, 16)
}

/**
 * Creative cursor (v6.152.0): what the hand
 * holds. Tap a grid item to hold it, tap a
 * hotbar slot to put it down or swap, tap a
 * hotbar slot empty-handed to pick it up, tap
 * the delete slot to clear the hand. No counts:
 * creative is infinite.
 */
class CreativeCursor {
    var held: Int = 0
        private set

    fun open() {
        held = 0
    }

    fun clickCatalog(item: Int) {
        if (item > 0) held = item
    }

    /** Returns the new hotbar, or null when only
     *  the hand changed. */
    fun clickHotbar(slot: Int, hotbar: List<Int>): List<Int>? {
        // Hotbar bounds hoist (v6.292.0): direct
        // size check, no indices range.
        if (slot < 0 || slot >= hotbar.size) return null
        if (held <= 0) {
            held = hotbar[slot]
            if (held <= 0) return null
            val next = hotbar.toMutableList()
            next[slot] = 0
            return next
        }
        val next = hotbar.toMutableList()
        val old = next[slot]
        next[slot] = held
        held = old
        return next
    }

    fun clickDelete() {
        held = 0
    }
}
