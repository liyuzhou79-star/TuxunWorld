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
        if (item <= 0 || amount <= 0) return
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

    /** Owned enchanted variants, ascending (v6.392.0):
     *  walks counts directly, no snapshot copy. */
    fun ownedVariants(): List<Int> {
        val out = ArrayList<Int>()
        for ((item, count) in counts) {
            if (count > 0 && Enchants.isVariant(item)) {
                out.add(item)
            }
        }
        out.sort()
        return out
    }

    /** Visit every stored entry without copying the map. */
    fun forEachCount(action: (Int, Int) -> Unit) {
        for ((item, count) in counts) action(item, count)
    }

    /** Compact save encoding: "item:count,item:count". Empty string = empty bag. */
    fun encode(): String {
        // IntArray key sort (v6.390.0): no entry list,
        // no comparator lambda on the save path.
        if (counts.isEmpty()) return ""
        val keys = IntArray(counts.size)
        var i = 0
        for (k in counts.keys) keys[i++] = k
        keys.sort()
        val sb = StringBuilder()
        for (k in keys) {
            if (sb.isNotEmpty()) sb.append(',')
            sb.append(k).append(':').append(counts[k])
        }
        return sb.toString()
    }

    /**
     * Load from [encode] output. Null/blank/garbage input leaves the bag
     * untouched and returns false, so old saves without inventory fields
     * simply keep whatever default the caller set up.
     */
    fun decode(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        // Tolerant per-entry decode (v6.105.0): one
        // corrupt entry used to reject the whole bag
        // and fall back to the starter kit, losing a
        // long-played inventory. Bad entries are
        // skipped; only an all-bad text returns false
        // and leaves the current bag untouched.
        val parsed = HashMap<Int, Int>()
        // Scalar segments (v6.444.0): indexOf scan,
        // no split list; format/bounds unchanged.
        var segStart = 0
        while (true) {
            if (parsed.size >= MAX_ENTRIES) break
            val comma = text.indexOf(',', segStart)
            val segEnd = if (comma < 0) text.length else comma
            val kvColon = text.indexOf(':', segStart)
            val colon2 = if (kvColon in segStart until segEnd) {
                text.indexOf(':', kvColon + 1)
            } else -1
            val item = if (kvColon > segStart &&
                kvColon < segEnd &&
                colon2 !in segStart until segEnd
            ) parseIntRange(text, segStart, kvColon)
                else null
            val amount = if (item != null) {
                parseIntRange(text, kvColon + 1, segEnd)
            } else null
            if (item != null && amount != null &&
                item > 0 && amount > 0 &&
                isKnownItem(item)
            ) {
            val total = (parsed[item] ?: 0).toLong() +
                amount.coerceAtMost(MAX_COUNT)
            parsed[item] = minOf(MAX_COUNT.toLong(), total)
                .toInt()
            }
            if (comma < 0) break
            segStart = comma + 1
        }
        if (parsed.isEmpty()) return false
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

        /**
         * Int range parse (v6.460.0): parse
         * text[start, end) with exactly the
         * toIntOrNull contract (sign, unicode
         * digits, overflow to null) but no
         * substring allocation on decode paths.
         */
        fun parseIntRange(
            text: String, start: Int, end: Int
        ): Int? {
            if (start >= end) return null
            var i = start
            var neg = false
            when (text[i]) {
                '-' -> { neg = true; i++ }
                '+' -> i++
            }
            if (i >= end) return null
            var result = 0
            val limit = if (neg) Int.MIN_VALUE
                else -Int.MAX_VALUE
            val multmin = limit / 10
            while (i < end) {
                val d = Character.digit(text[i], 10)
                if (d < 0) return null
                if (result < multmin) return null
                result *= 10
                if (result < limit + d) return null
                result -= d
                i++
            }
            return if (neg) result else -result
        }

        /**
         * Long range parse (v6.472.0): same
         * contract as parseIntRange for Long
         * fields (LAN seed), no substring.
         */
        fun parseLongRange(
            text: String, start: Int, end: Int
        ): Long? {
            if (start >= end) return null
            var i = start
            var neg = false
            when (text[i]) {
                '-' -> { neg = true; i++ }
                '+' -> i++
            }
            if (i >= end) return null
            var result = 0L
            val limit = if (neg) Long.MIN_VALUE
                else -Long.MAX_VALUE
            val multmin = limit / 10
            while (i < end) {
                val d = Character.digit(text[i], 10)
                if (d < 0) return null
                if (result < multmin) return null
                result *= 10
                if (result < limit + d) return null
                result -= d
                i++
            }
            return if (neg) result else -result
        }

        /**
         * Double range parse (v6.476.0): plain
         * decimal fields (cart coordinates) read
         * in place with no substring; mantissa
         * up to 15 digits and scale within the
         * exact pow10 range keep the result
         * correctly rounded, anything exotic
         * falls back to substring toDoubleOrNull
         * so the contract is unchanged.
         */
        fun parseDoubleRange(
            text: String, start: Int, end: Int
        ): Double? {
            var i = start
            var neg = false
            if (i < end && (text[i] == '-' ||
                    text[i] == '+')
            ) {
                neg = text[i] == '-'
                i++
            }
            var mantissa = 0L
            var digits = 0
            var scale = 0
            var seenDigit = false
            while (i < end && text[i] in '0'..'9') {
                if (digits >= 15) return text
                    .subSequence(start, end).toString()
                    .toDoubleOrNull()
                mantissa = mantissa * 10 +
                    (text[i] - '0')
                digits++
                seenDigit = true
                i++
            }
            if (i < end && text[i] == '.') {
                i++
                while (i < end &&
                    text[i] in '0'..'9'
                ) {
                    if (digits >= 15) return text
                        .subSequence(start, end).toString()
                        .toDoubleOrNull()
                    mantissa = mantissa * 10 +
                        (text[i] - '0')
                    digits++
                    scale--
                    seenDigit = true
                    i++
                }
            }
            if (!seenDigit) return text
                .subSequence(start, end).toString()
                .toDoubleOrNull()
            if (i < end && (text[i] == 'e' ||
                    text[i] == 'E')
            ) {
                i++
                var expNeg = false
                if (i < end && (text[i] == '-' ||
                        text[i] == '+')
                ) {
                    expNeg = text[i] == '-'
                    i++
                }
                var exp = 0
                var expDigits = false
                while (i < end &&
                    text[i] in '0'..'9'
                ) {
                    exp = exp * 10 + (text[i] - '0')
                    if (exp > 300) return text
                        .subSequence(start, end).toString()
                        .toDoubleOrNull()
                    expDigits = true
                    i++
                }
                if (!expDigits) return text
                    .subSequence(start, end).toString()
                    .toDoubleOrNull()
                scale += if (expNeg) -exp else exp
            }
            if (i != end) return text
                .subSequence(start, end).toString()
                .toDoubleOrNull()
            var result = mantissa.toDouble()
            if (scale > 0) {
                result *= Math.pow(10.0, scale.toDouble())
            } else if (scale < 0) {
                result /= Math.pow(10.0, (-scale).toDouble())
            }
            return if (neg) -result else result
        }

        /**
         * Known item (v6.168.0): placeable blocks, the
         * item table, or an enchanted variant. Save
         * decode used to accept any positive id, so a
         * corrupt entry took a MAX_ENTRIES slot, sat
         * in the hotbar as a held fake, and re-encoded
         * forever.
         */
        fun isKnownItem(item: Int): Boolean =
            Blocks.isPlaceable(item) ||
                Items.isItem(item) ||
                Enchants.isVariant(item)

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
        fun encodeHotbar(hotbar: List<Int>): String {
            // Manual build (v6.402.0): no joinToString
            // lambda on the save path, same bytes.
            if (hotbar.isEmpty()) return ""
            val sb = StringBuilder()
            var i = 0
            while (i < hotbar.size) {
                if (i > 0) sb.append(',')
                sb.append(hotbar[i])
                i++
            }
            return sb.toString()
        }

        /**
         * Hotbar migration (v6.82.0): old 12-slot saves
         * keep their first 10 slots, short lists pad
         * with empty (0) slots, negatives become empty.
         * Never resets to the fallback for a size change.
         */
        fun decodeHotbar(text: String?, fallback: List<Int>): List<Int> {
            if (text.isNullOrBlank()) return fallback
            // Per-slot tolerant decode (v6.131.0): one
            // corrupt slot used to return the whole
            // fallback hotbar, wiping a long-played
            // arrangement; same rule as the bag decode
            // (v6.105.0). Bad/negative slots go empty,
            // good slots keep their place.
            // Scalar slots (v6.446.0): indexOf scan,
            // no split list; format/bounds unchanged.
            val out = ArrayList<Int>(fallback.size)
            val fallbackCount = fallback.size
            var segStart = 0
            var i = -1
            while (++i < fallbackCount) {
                val id = if (segStart > text.length) 0 else {
                    val comma = text.indexOf(',', segStart)
                    val segEnd = if (comma < 0) {
                        text.length
                    } else comma
                    val v = parseIntRange(
                        text, segStart, segEnd) ?: 0
                    segStart = if (comma < 0) {
                        text.length + 1
                    } else comma + 1
                    v
                }
                out.add(
                    if (id <= 0 || !isKnownItem(id)) 0 else id
                )
            }
            return out
        }
    }
}

/**
 * Classic bag slots (v6.81.0): 27 storage cells (3x9)
 * plus the hotbar. Counts stay total-per-item in
 * [Inventory]; this object only decides how a total
 * is split for display and where a pickup lands.
 * Hotbar slots hold up to one stack each, storage
 * shows the remainder, so nothing is double-counted
 * and old saves keep every item.
 */
object BagSlots {
    const val STORAGE_SLOTS = 27
    const val COLS = 9

    /** Count shown in hotbar slot [slot]. */
    fun slotCount(
        hotbar: List<Int>, slot: Int, total: Int
    ): Int {
        // Hotbar bounds hoist (v6.292.0): direct
        // size check, no indices range.
        if (slot < 0 || slot >= hotbar.size || total <= 0) return 0
        val item = hotbar[slot]
        if (item <= 0) return 0
        var remaining = total
        // Bag scan hoist (v6.250.0): while steps,
        // no range objects per call.
        var i = -1
        while (++i <= slot) {
            if (hotbar[i] != item) continue
            val here = minOf(Inventory.MAX_STACK, remaining)
            if (i == slot) return here
            remaining -= here
            if (remaining <= 0) return 0
        }
        return 0
    }

    /** Count left for storage after hotbar stacks. */
    fun storageCount(
        hotbar: List<Int>, item: Int, total: Int
    ): Int {
        if (item <= 0 || total <= 0) return 0
        var remaining = total
        val hotbarCount = hotbar.size
        var slot = -1
        while (++slot < hotbarCount) {
            if (hotbar[slot] != item) continue
            remaining -= minOf(Inventory.MAX_STACK, remaining)
            if (remaining <= 0) return 0
        }
        return remaining
    }

    /**
     * Pickup scan order (classic): same-item hotbar
     * stack with room first, then the first empty
     * hotbar slot, else -1 = storage only.
     */
    fun pickupSlot(
        hotbar: List<Int>, item: Int, totalBefore: Int,
        slotCounts: List<Int>? = null
    ): Int {
        if (item <= 0) return -1
        val hotbarCount = hotbar.size
        var slot = -1
        while (++slot < hotbarCount) {
            if (hotbar[slot] == item &&
                slotCount(hotbar, slot, totalBefore) <
                Inventory.MAX_STACK
            ) {
                return slot
            }
        }
        // Empty means empty (v6.84.0): a slot whose
        // item count is 0 (old prefill) is a free slot.
        slot = -1
        while (++slot < hotbarCount) {
            // No mapped counts (v6.428.0): direct 0/1.
            val count = slotCounts?.getOrElse(slot) { 0 }
                ?: if (hotbar[slot] > 0) 1 else 0
            if (hotbar[slot] <= 0 || count <= 0) {
                return slot
            }
        }
        return -1
    }

    /**
     * Allocation-free [pickupSlot] (v6.133.0): magnet
     * vacuuming many drops in one frame paid a mapped
     * slotCounts list per pickup. Same scan order and
     * verdicts; counts ride a reused IntArray.
     */
    fun pickupSlotArray(
        hotbar: List<Int>, item: Int, totalBefore: Int,
        slotCounts: IntArray
    ): Int {
        if (item <= 0) return -1
        val hotbarCount = hotbar.size
        var slot = -1
        while (++slot < hotbarCount) {
            if (hotbar[slot] == item &&
                slotCount(hotbar, slot, totalBefore) <
                Inventory.MAX_STACK
            ) {
                return slot
            }
        }
        slot = -1
        while (++slot < hotbarCount) {
            val count = if (slot < slotCounts.size) {
                slotCounts[slot]
            } else {
                0
            }
            if (hotbar[slot] <= 0 || count <= 0) {
                return slot
            }
        }
        return -1
    }

    /** Survival display: count-0 slots render empty. */
    fun displayItem(item: Int, count: Int, creative: Boolean): Int =
        if (item > 0 && (creative || count > 0)) item else 0

    /**
     * Custom storage layout (v6.137.0): 27 cells,
     * cell -> item id (0 = empty). The player puts
     * an item in a cell and it stays in that cell:
     * reconcile keeps every still-owned item in
     * its cell (empty cells stay empty, nothing is
     * sorted or compacted), drops cells whose item
     * left storage, and puts newly owned items
     * into the first empty cell. Counts stay in
     * [Inventory]; this only remembers places.
     */
    fun reconcileLayout(
        layout: List<Int>, owned: List<Int>
    ): List<Int> {
        // Layout reconcile tables (v6.382.0): BooleanArray
        // lookups + one forward empty-slot scan, no sets.
        var maxId = 0
        for (item in owned) if (item > maxId) maxId = item
        for (item in layout) if (item > maxId) maxId = item
        val ownedTab = BooleanArray(maxId + 1)
        for (item in owned) if (item > 0) ownedTab[item] = true
        val placedTab = BooleanArray(maxId + 1)
        val out = MutableList(STORAGE_SLOTS) { 0 }
        for (i in 0 until minOf(layout.size, STORAGE_SLOTS)) {
            val item = layout[i]
            if (item > 0 && ownedTab[item] && !placedTab[item]) {
                out[i] = item
                placedTab[item] = true
            }
        }
        var empty = 0
        for (item in owned) {
            if (item <= 0 || placedTab[item]) continue
            while (empty < STORAGE_SLOTS && out[empty] != 0) empty++
            if (empty >= STORAGE_SLOTS) break
            out[empty] = item
            placedTab[item] = true
        }
        return out
    }

    fun encodeLayout(layout: List<Int>): String {
        // Manual build (v6.402.0): no take copy or
        // joinToString lambda, same bytes.
        val n = minOf(layout.size, STORAGE_SLOTS)
        if (n == 0) return ""
        val sb = StringBuilder()
        var i = 0
        while (i < n) {
            if (i > 0) sb.append(',')
            sb.append(layout[i])
            i++
        }
        return sb.toString()
    }

    /** Tolerant per-cell decode; bad cells go empty. */
    fun decodeLayout(text: String?): List<Int> {
        // Scalar cells (v6.446.0): indexOf scan, no
        // split list; format/bounds unchanged.
        val out = ArrayList<Int>(STORAGE_SLOTS)
        var segStart = 0
        var i = 0
        while (i < STORAGE_SLOTS) {
            val id = if (text == null ||
                segStart > text.length
            ) 0 else {
                val comma = text.indexOf(',', segStart)
                val segEnd = if (comma < 0) {
                    text.length
                } else comma
                val v = Inventory.parseIntRange(
                    text, segStart, segEnd) ?: 0
                segStart = if (comma < 0) {
                    text.length + 1
                } else comma + 1
                v
            }
            out.add(
                if (id <= 0 || !Inventory.isKnownItem(id)) 0
                else id
            )
            i++
        }
        return out
    }

    /** Pad a survival display list to whole 9-cell rows. */
    fun padToGrid(items: List<Int>): List<Int> {
        val target = maxOf(
            STORAGE_SLOTS,
            ((items.size + COLS - 1) / COLS) * COLS
        )
        if (items.size >= target) return items
        return items + List(target - items.size) { 0 }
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
