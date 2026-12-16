package com.tuxunworld.android

/**
 * Player inventory: item id -> count. Block items reuse their block id
 * (see [Blocks]); non-block items (sticks, tools) use ids above 100 and
 * are defined in [Items]. Pure logic, no Android dependencies, so it can
 * be unit tested on the JVM.
 */
class Inventory {
    @PublishedApi internal val counts = HashMap<Int, Int>()

    /** Creative mode: placing never consumes, counts display as infinite. */
    var creative: Boolean = false

    inline fun count(item: Int): Int = counts[item] ?: 0

    fun add(item: Int, amount: Int = 1) {
        if (amount <= 0) return
        // Cap totals so a corrupt save cannot overflow Int (v1.22.0).
        counts[item] = minOf(MAX_COUNT.toLong(), count(item).toLong() + amount).toInt()
    }

    /** Remove [amount] if available. Returns false (and changes nothing) when short. */
    fun remove(item: Int, amount: Int = 1): Boolean {
        if (amount <= 0) return true
        val have = count(item)
        if (have < amount) return false
        if (have == amount) counts.remove(item) else counts[item] = have - amount
        return true
    }

    /** Creative mode affords everything: every item is infinite. */
    inline fun canAfford(cost: Map<Int, Int>): Boolean =
        creative || cost.all { (item, amount) -> count(item) >= amount }

    /** Pay a crafting cost atomically: either everything is deducted or nothing is. */
    fun pay(cost: Map<Int, Int>): Boolean {
        if (creative) return true
        if (!canAfford(cost)) return false
        for ((item, amount) in cost) remove(item, amount)
        return true
    }

    /** True when the player may place this block right now. */
    inline fun canPlace(item: Int): Boolean = creative || count(item) > 0

    /** Consume one block for placing. Creative mode never consumes. */
    inline fun consumeForPlace(item: Int): Boolean {
        if (creative) return true
        return remove(item, 1)
    }

    /** Empty-handed survival start (v1.17.0). */
    fun resetEmpty() {
        counts.clear()
    }

    /** Long-press drop size: one stack of 64 (creative: not consumed). */
    inline fun dropAmount(item: Int): Int =
        if (creative) MAX_STACK else minOf(MAX_STACK, count(item))

    fun clear() {
        counts.clear()
    }

    /** Starter kit for a new world (and for pre-inventory saves). */
    fun resetStarter() {
        counts.clear()
        for (block in Blocks.HOTBAR) counts[block.toInt()] = STARTER_COUNT
        // A few seeds so a new world can start farming right away.
        counts[Items.BERRY_SEEDS] = 4
        counts[Items.WHEAT_SEEDS] = 8
    }

    fun snapshot(): Map<Int, Int> = HashMap(counts)

    /** Visit every stored entry without copying the map. */
    fun forEachCount(action: (Int, Int) -> Unit) {
        for ((item, count) in counts) action(item, count)
    }

    /** Compact save encoding: "item:count,item:count". Empty string = empty bag. */
    fun encode(): String =
        counts.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }

    /**
     * Load from [encode] output. Null/blank/garbage input leaves the bag
     * untouched and returns false, so old saves without inventory fields
     * simply keep whatever default the caller set up.
     */
    fun decode(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val parsed = HashMap<Int, Int>()
        val parts = text.split(",")
        if (parts.size > MAX_ENTRIES) return false
        for (part in parts) {
            val kv = part.split(":")
            if (kv.size != 2) return false
            val item = kv[0].toIntOrNull() ?: return false
            val amount = kv[1].toIntOrNull() ?: return false
            if (item <= 0 || amount < 0 || amount > MAX_COUNT) return false
            if (amount > 0) parsed[item] = amount
        }
        counts.clear()
        counts.putAll(parsed)
        return true
    }

    companion object {
        const val STARTER_COUNT = 16
        /** Corrupt-save guards (v1.22.0): entry and per-item caps. */
        const val MAX_ENTRIES = 512
        const val MAX_COUNT = 1_000_000

        /** One stack holds at most this many (v1.17.0). Totals in
         *  old saves are unchanged; only display/drop split by it. */
        const val MAX_STACK = 64

        /** How many stacks [count] items make (0 when empty). */
        inline fun stacksFor(count: Int): Int =
            if (count <= 0) 0 else (count + MAX_STACK - 1) / MAX_STACK

        /** Count label: "×12", "×192（3组）", creative "∞". */
        inline fun countLabel(count: Int, creative: Boolean): String = when {
            creative -> "∞"
            count <= 0 -> "×0"
            count <= MAX_STACK -> "×$count"
            else -> "×$count（${stacksFor(count)}组）"
        }

        /** Hotbar save encoding helpers (list of item ids). */
        inline fun encodeHotbar(hotbar: List<Int>): String = hotbar.joinToString(",")

        fun decodeHotbar(text: String?, fallback: List<Int>): List<Int> {
            if (text.isNullOrBlank()) return fallback
            val ids = text.split(",").map { it.toIntOrNull() ?: return fallback }
            if (ids.size != fallback.size) return fallback
            if (ids.any { it <= 0 }) return fallback
            return ids
        }
    }
}

/** What a dug block drops into the world as a pickup. */
object Drops {
    /** Item id dropped by [block], or null for no drop (bedrock, water, air). */
    inline fun yieldFor(block: Int): Int? = when (block) {
        Blocks.AIR, Blocks.WATER, Blocks.WATERFALL, Blocks.LAVA,
        Blocks.FLOW_LAVA_1, (Blocks.FLOW_LAVA_1 + 1),
        Blocks.FLOW_LAVA_3, Blocks.BEDROCK -> null
        Blocks.EMBER_ORE -> Items.EMBER_CRYSTAL
        Blocks.GRASS -> Blocks.DIRT.toInt()
        Blocks.JUNGLE_GRASS -> Blocks.DIRT.toInt()
        // Same topsoil rule (v6.63.0).
        Blocks.RAIN_GRASS -> Blocks.DIRT.toInt()
        Blocks.MYCELIUM -> Blocks.DIRT.toInt()
        Blocks.SNOW_LAYER -> Blocks.SNOW.toInt()
        Blocks.BERRY_BUSH -> Items.BERRY
        Blocks.FARMLAND_DRY, Blocks.FARMLAND_WET -> Blocks.DIRT.toInt()
        Blocks.BERRY_CROP_1, Blocks.BERRY_CROP_2 -> Items.BERRY_SEEDS
        Blocks.BERRY_CROP_3 -> Items.BERRY
        Blocks.WHEAT_CROP_1, Blocks.WHEAT_CROP_2 -> Items.WHEAT_SEEDS
        Blocks.WHEAT_CROP_3 -> Items.WHEAT
        else -> Blocks.baseItem(block)
    }
}
