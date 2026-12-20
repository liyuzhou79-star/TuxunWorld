package com.tuxunworld.android

/**
 * Chest storage + bag/chest transfer logic (v1.87.0).
 *
 * A chest is a fixed grid of [ChestStore.SLOTS] stacks keyed by
 * (dimension, x, y, z) and persisted in the save meta. The bag
 * itself stays a count map ([Inventory]); the chest screen shows
 * it as stacks of at most [Inventory.MAX_STACK]. All transfers go
 * through [ChestTransfer] so the rules (pick up / put down /
 * merge / swap / quick-move / sort) are unit tested without any
 * Android view. Nothing is ever destroyed: closing the screen
 * returns the cursor stack to the bag, digging a chest drops
 * its contents.
 */
data class SlotStack(val item: Int = 0, val count: Int = 0) {
    val isEmpty: Boolean get() = item <= 0 || count <= 0
    companion object {
        val EMPTY = SlotStack()
    }
}

/** Position key for one chest (dimension included: same xyz in
 *  the star-sand dimension is a different chest). */
data class ChestKey(val dim: Int, val x: Int, val y: Int, val z: Int)

class ChestStore {
    @PublishedApi internal val chests = LinkedHashMap<ChestKey, MutableList<SlotStack>>()

    /**
     * Slots of the chest at [key], created empty on
     * first use. The returned list is live: mutate it,
     * then save. Opening a chest moves it to the tail
     * (v6.101.0) so the save cap keeps recently used
     * chests instead of the oldest 512.
     */
    fun slots(key: ChestKey): MutableList<SlotStack> {
        val existing = chests.remove(key)
        if (existing != null) {
            chests[key] = existing
            return existing
        }
        val created = MutableList(SLOTS) { SlotStack.EMPTY }
        chests[key] = created
        // Memory cap (v6.110.0): opened empty chests
        // accumulated forever. Past the cap the oldest
        // empty entries drop; chests holding items are
        // never evicted.
        if (chests.size > MAX_RESIDENT) {
            val it = chests.entries.iterator()
            while (chests.size > MAX_RESIDENT &&
                it.hasNext()
            ) {
                val entry = it.next()
                if (entry.key != key &&
                    entry.value.all { s -> s.isEmpty }
                ) {
                    it.remove()
                }
            }
        }
        return created
    }

    inline fun peek(key: ChestKey): List<SlotStack>? = chests[key]

    inline fun has(key: ChestKey): Boolean = chests.containsKey(key)

    /** Remove and return the contents (digging the chest). */
    fun takeAll(key: ChestKey): List<SlotStack> =
        chests.remove(key)?.filter { !it.isEmpty } ?: emptyList()

    fun clear() = chests.clear()

    val size: Int get() = chests.size

    /**
     * Compact save encoding:
     * "dim,x,y,z:item.count,item.count;dim,x,y,z:..."
     * Empty chests are dropped. At most [MAX_CHESTS] chests.
     */
    /**
     * Detached snapshot for off-thread encoding
     * (v1.89.0): slot stacks are immutable, so copying
     * the per-chest lists under the caller's lock is
     * enough; the string building then runs on the
     * save worker instead of the main thread (worst
     * case 512 chests x 27 slots of formatting).
     * Later chest edits never leak into the snapshot.
     */
    fun snapshot(): List<Pair<ChestKey, List<SlotStack>>> {
        // Manual walk (v6.400.0): no entry list,
        // takeLast copy or map lambda; newest
        // MAX_RESIDENT in the same order.
        var skip = chests.size - MAX_RESIDENT
        if (skip < 0) skip = 0
        val out = ArrayList<Pair<ChestKey, List<SlotStack>>>(
            minOf(chests.size, MAX_RESIDENT)
        )
        for ((key, slots) in chests) {
            if (skip > 0) {
                skip--
                continue
            }
            out.add(key to ArrayList(slots))
        }
        return out
    }

    fun encode(): String = encodeSnapshot(snapshot())

    companion object {
        const val SLOTS = 27
        const val MAX_CHESTS = 512
        /** In-memory entries cap (v6.110.0). */
        const val MAX_RESIDENT = 1024

        /** Encode a [snapshot]; byte-identical to the
         *  old in-place [encode] (v1.89.0). */
        fun encodeSnapshot(
            snapshot: List<Pair<ChestKey, List<SlotStack>>>
        ): String {
        val sb = StringBuilder()
        var written = 0
        // Newest MAX_CHESTS non-empty (v6.101.0): the
        // old head-first write dropped every chest
        // past the first 512 from the save.
        // Manual walk (v6.408.0): count non-empty,
        // then skip the oldest excess in place.
        var nonEmpty = 0
        for ((_, slots) in snapshot) {
            var any = false
            for (slot in slots) if (!slot.isEmpty) { any = true; break }
            if (any) nonEmpty++
        }
        var skip = nonEmpty - MAX_CHESTS
        if (skip < 0) skip = 0
        for ((key, slots) in snapshot) {
            var any = false
            for (slot in slots) if (!slot.isEmpty) { any = true; break }
            if (!any) continue
            if (skip > 0) { skip--; continue }
            if (written > 0) sb.append(';')
            sb.append(key.dim).append(',').append(key.x).append(',')
                .append(key.y).append(',').append(key.z).append(':')
            var first = true
            for (slot in slots) {
                if (!first) sb.append(',')
                first = false
                if (slot.isEmpty) {
                    sb.append('0')
                } else {
                    sb.append(slot.item).append('.').append(slot.count)
                }
            }
            written++
        }
        return sb.toString()
        }
    }

    /** Load from [encode] output. Bad entries are skipped, never
     *  fatal; null/blank clears to empty (old saves). */
    fun decode(text: String?) {
        chests.clear()
        if (text.isNullOrBlank()) return
        // Scalar segments (v6.448.0): indexOf scan,
        // no split lists; format/bounds unchanged.
        // Int range parse (v6.464.0): no substring.
        // Keep the newest MAX_CHESTS (v6.116.0).
        var segStart = 0
        while (true) {
            val semi = text.indexOf(';', segStart)
            val segEnd = if (semi < 0) text.length else semi
            val colon = text.indexOf(':', segStart)
            if (colon > segStart && colon < segEnd) {
                val c1 = text.indexOf(',', segStart)
                val c2 = if (c1 < 0 || c1 >= colon) -1 else
                    text.indexOf(',', c1 + 1)
                val c3 = if (c2 < 0 || c2 >= colon) -1 else
                    text.indexOf(',', c2 + 1)
                val c4 = if (c3 < 0 || c3 >= colon) -1 else
                    text.indexOf(',', c3 + 1)
                if (c1 > segStart && c2 > c1 && c3 > c2 &&
                    c3 < colon && c4 !in segStart until colon
                ) {
                    val dim = Inventory.parseIntRange(
                        text, segStart, c1)
                    val x = Inventory.parseIntRange(
                        text, c1 + 1, c2)
                    val y = Inventory.parseIntRange(
                        text, c2 + 1, c3)
                    val z = Inventory.parseIntRange(
                        text, c3 + 1, colon)
                    // Bounds hoist VII (v6.324.0): direct
                    // comparisons, no range contains.
                    if (dim != null && x != null &&
                        y != null && z != null &&
                        !(dim < 0 || dim > 1) &&
                        y >= 0 && y <= 4096 &&
                        x >= -20_000_000 &&
                        x <= 20_000_000 &&
                        z >= -20_000_000 &&
                        z <= 20_000_000
                    ) {
                        val slots = MutableList(SLOTS) {
                            SlotStack.EMPTY
                        }
                        var partStart = colon + 1
                        var i = 0
                        while (i < SLOTS &&
                            partStart <= segEnd
                        ) {
                            val comma = text.indexOf(
                                ',', partStart)
                            val partEnd = if (comma < 0 ||
                                comma > segEnd
                            ) segEnd else comma
                            if (partEnd > partStart &&
                                !(partEnd == partStart + 1 &&
                                    text[partStart] == '0')
                            ) {
                                val dot = text.indexOf(
                                    '.', partStart)
                                if (dot > partStart &&
                                    dot < partEnd
                                ) {
                                    val item =
                                        Inventory.parseIntRange(
                                            text, partStart, dot)
                                    val count =
                                        Inventory.parseIntRange(
                                            text, dot + 1, partEnd)
                                    // Known items only
                                    // (v6.171.0).
                                    if (item != null &&
                                        count != null &&
                                        item > 0 && count > 0 &&
                                        Inventory.isKnownItem(item)
                                    ) {
                                        slots[i] = SlotStack(
                                            item,
                                            minOf(count,
                                                Inventory.MAX_STACK)
                                        )
                                    }
                                }
                            }
                            if (comma < 0 || comma >= segEnd) {
                                partStart = segEnd + 1
                            } else {
                                partStart = comma + 1
                            }
                            i++
                        }
                        if (slots.any { !it.isEmpty }) {
                            val key = ChestKey(dim, x, y, z)
                            chests.remove(key)
                            chests[key] = slots
                            while (chests.size > MAX_CHESTS) {
                                chests.remove(
                                    chests.keys.first())
                            }
                        }
                    }
                }
            }
            if (semi < 0) break
            segStart = semi + 1
        }
    }
    // SLOTS / MAX_CHESTS live in the companion above
    // alongside encodeSnapshot (v1.89.0).
}

/** Bag display stacks + chest sort order (v1.87.0). */
object BagStacks {
    /**
     * Expand bag counts into display stacks of at most
     * [Inventory.MAX_STACK], ordered by category then item id
     * (the "整理" order). Creative mode shows one stack per
     * known item handled by the caller; here counts rule.
     */
    // Sort-key precompute (v6.378.0), packed (v6.394.0):
    // category in the high
    // word, sign-flipped item id in the low word, so a
    // plain LongArray sort gives category-then-id order
    // with no Triple/Pair/comparator allocations.
    private fun packKey(item: Int): Long =
        (Items.categoryOf(item).toLong() shl 32) or
            ((item xor Int.MIN_VALUE).toLong() and
                0xFFFFFFFFL)

    private fun expand(
        keys: LongArray,
        n: Int,
        countOf: (Int) -> Int
    ): List<SlotStack> {
        keys.sort(0, n)
        val out = ArrayList<SlotStack>()
        var i = 0
        while (i < n) {
            val item = (keys[i] and 0xFFFFFFFFL).toInt() xor
                Int.MIN_VALUE
            var left = countOf(item)
            while (left > 0) {
                val take = minOf(Inventory.MAX_STACK, left)
                out.add(SlotStack(item, take))
                left -= take
            }
            i++
        }
        return out
    }

    fun fromCounts(counts: Map<Int, Int>): List<SlotStack> {
        val keys = LongArray(counts.size)
        var n = 0
        for ((item, total) in counts) {
            if (total > 0) keys[n++] = packKey(item)
        }
        return expand(keys, n) { counts[it] ?: 0 }
    }

    /** Same stacks straight from the bag (v6.394.0):
     *  no snapshot HashMap copy on the chest path. */
    fun fromInventory(inv: Inventory): List<SlotStack> {
        var cap = 16
        var keys = LongArray(cap)
        var n = 0
        inv.forEachCount { item, total ->
            if (total > 0) {
                if (n == cap) {
                    cap *= 2
                    keys = keys.copyOf(cap)
                }
                keys[n++] = packKey(item)
            }
        }
        return expand(keys, n) { inv.count(it) }
    }

    /** Creative chest catalog (v6.396.0): packed keys
     *  straight into a LongArray, no concatenated lists,
     *  Pairs or comparator. Duplicates kept as before. */
    fun creativeStacks(variants: List<Int>): List<SlotStack> {
        val keys = LongArray(
            Blocks.PLACEABLE.size + Items.ALL.size +
                variants.size
        )
        var n = 0
        for (item in Blocks.PLACEABLE) keys[n++] = packKey(item)
        for (item in Items.ALL) keys[n++] = packKey(item)
        for (item in variants) keys[n++] = packKey(item)
        keys.sort()
        val out = ArrayList<SlotStack>(n)
        var i = 0
        while (i < n) {
            val item = (keys[i] and 0xFFFFFFFFL).toInt() xor
                Int.MIN_VALUE
            out.add(SlotStack(item, Inventory.MAX_STACK))
            i++
        }
        return out
    }

    /** Merge same items and order by category then id; empties
     *  sink to the end. Returns a new list of the same size. */
    fun sorted(slots: List<SlotStack>): List<SlotStack> {
        val totals = HashMap<Int, Int>()
        for (slot in slots) {
            if (!slot.isEmpty) {
                totals[slot.item] = (totals[slot.item] ?: 0) + slot.count
            }
        }
        val merged = fromCounts(totals)
        return merged + List(slots.size - merged.size) { SlotStack.EMPTY }
    }
}

/**
 * Cursor transfer state machine for the chest screen.
 * [cursor] is the stack "in hand" (null = empty hand). Every
 * operation conserves items except creative-mode bag picks
 * (free) and creative-mode returns to the bag (discarded,
 * the bag is infinite there).
 */
class ChestTransfer(
    private val inventory: Inventory,
    val chest: MutableList<SlotStack>
) {
    var cursor: SlotStack? = null
        private set

    /** Item the detail bar should describe: cursor first. */
    inline fun detailItem(fallback: Int): Int = cursor?.item ?: fallback

    private inline fun creative(): Boolean = inventory.creative

    /** Replace the cursor stack (quick-move remainder). */
    fun replaceCursor(stack: SlotStack?) {
        cursor = stack
    }

    /** Return the cursor stack to the bag (close / cancel). */
    fun returnCursorToBag() {
        val held = cursor ?: return
        if (!creative()) inventory.add(held.item, held.count)
        cursor = null
    }

    /**
     * Tap chest slot [index]: pick up, put down, merge (the
     * remainder stays in hand) or swap. Returns true when
     * something changed.
     */
    fun clickChest(index: Int): Boolean {
        // Chest bounds hoist (v6.290.0): direct
        // size check, no indices range.
        if (index < 0 || index >= chest.size) return false
        val slot = chest[index]
        val held = cursor
        return when {
            held == null -> {
                if (slot.isEmpty) false
                else {
                    cursor = slot
                    chest[index] = SlotStack.EMPTY
                    true
                }
            }
            slot.isEmpty -> {
                chest[index] = held
                cursor = null
                true
            }
            slot.item == held.item -> {
                val room = Inventory.MAX_STACK - slot.count
                if (room <= 0) {
                    // Full stack of the same item: swap is a
                    // no-op visually; keep both as they are.
                    false
                } else {
                    val move = minOf(room, held.count)
                    chest[index] = SlotStack(slot.item, slot.count + move)
                    cursor = if (move == held.count) {
                        null
                    } else {
                        SlotStack(held.item, held.count - move)
                    }
                    true
                }
            }
            else -> {
                chest[index] = held
                cursor = slot
                true
            }
        }
    }

    /**
     * Tap a bag stack of [item] (the bag shows stacks; the
     * underlying count may be larger). Empty hand picks up to
     * one stack; same item in hand returns it all to the bag;
     * a different item swaps (hand returns, stack picked).
     */
    fun clickBag(item: Int): Boolean {
        if (item <= 0) return false
        val held = cursor
        if (held != null && held.item == item) {
            returnCursorToBag()
            return true
        }
        val available = if (creative()) {
            Inventory.MAX_STACK
        } else {
            minOf(Inventory.MAX_STACK, inventory.count(item))
        }
        if (available <= 0) return false
        if (held != null) returnCursorToBag()
        if (!creative()) inventory.remove(item, available)
        cursor = SlotStack(item, available)
        return true
    }

    /** Tap empty bag space: put the cursor back into the bag. */
    fun clickBagEmpty(): Boolean {
        if (cursor == null) return false
        returnCursorToBag()
        return true
    }

    /**
     * Quick-move a chest slot into the bag (long-press /
     * double-tap). The bag is a count map, so it always fits.
     */
    fun quickChestToBag(index: Int): Boolean {
        // Chest bounds hoist (v6.290.0): direct
        // size check, no indices range.
        if (index < 0 || index >= chest.size) return false
        val slot = chest[index]
        if (slot.isEmpty) return false
        if (!creative()) inventory.add(slot.item, slot.count)
        chest[index] = SlotStack.EMPTY
        return true
    }

    /**
     * Quick-move one stack of [item] from the bag into the
     * chest: same-item stacks first, then empty slots.
     * Returns how many moved (0 = chest full for this item).
     */
    fun quickBagToChest(item: Int): Int {
        if (item <= 0) return 0
        var want = if (creative()) {
            Inventory.MAX_STACK
        } else {
            minOf(Inventory.MAX_STACK, inventory.count(item))
        }
        if (want <= 0) return 0
        var moved = 0
        // Chest scan hoist (v6.252.0): while steps.
        val chestCount = chest.size
        var i = -1
        while (++i < chestCount) {
            if (want <= 0) break
            val slot = chest[i]
            if (!slot.isEmpty && slot.item == item &&
                slot.count < Inventory.MAX_STACK
            ) {
                val move = minOf(
                    Inventory.MAX_STACK - slot.count, want
                )
                chest[i] = SlotStack(item, slot.count + move)
                want -= move
                moved += move
            }
        }
        i = -1
        while (++i < chestCount) {
            if (want <= 0) break
            if (chest[i].isEmpty) {
                val move = minOf(Inventory.MAX_STACK, want)
                chest[i] = SlotStack(item, move)
                want -= move
                moved += move
            }
        }
        if (moved > 0 && !creative()) inventory.remove(item, moved)
        return moved
    }

    /** Sort the chest side (merge + category order). */
    fun sortChest() {
        val next = BagStacks.sorted(chest)
        val chestCount = chest.size
        var i = -1
        while (++i < chestCount) chest[i] = next[i]
    }

    /** Seed loot into empty slots (first opening of a loot
     *  chest). Overflow beyond the grid goes to the bag so
     *  nothing is lost. Returns stacks placed in the chest. */
    fun seedLoot(loot: List<Pair<Int, Int>>): Int {
        var placed = 0
        for ((item, count) in loot) {
            var left = count
            val chestCount = chest.size
            var i = -1
            while (++i < chestCount) {
                if (left <= 0) break
                if (chest[i].isEmpty) {
                    val move = minOf(Inventory.MAX_STACK, left)
                    chest[i] = SlotStack(item, move)
                    left -= move
                    placed++
                }
            }
            if (left > 0 && !creative()) inventory.add(item, left)
        }
        return placed
    }
}

/** Grid geometry for the chest screen (v1.87.0): one function
 *  owns cell positions so rows can never overlap. Units dp. */
object ChestGrid {
    const val MIN_CELL_DP = 52f
    const val GAP_DP = 7f
    const val CHEST_COLS = 6

    inline fun colsFor(widthDp: Float, minCellDp: Float = MIN_CELL_DP): Int {
        if (widthDp <= 0f) return 1
        val cols = ((widthDp + GAP_DP) / (minCellDp + GAP_DP)).toInt()
        return cols.coerceIn(1, 12)
    }

    inline fun cellSize(widthDp: Float, cols: Int): Float =
        (widthDp - GAP_DP * (cols - 1)) / cols

    /** Rect (x, y, w, h) of cell [index]; square, aligned. */
    inline fun cellRect(index: Int, widthDp: Float, cols: Int): FloatArray {
        val cell = cellSize(widthDp, cols)
        val col = index % cols
        val row = index / cols
        return floatArrayOf(
            col * (cell + GAP_DP), row * (cell + GAP_DP), cell, cell
        )
    }

    inline fun contentHeight(count: Int, widthDp: Float, cols: Int): Float {
        if (count <= 0) return 0f
        val rows = (count + cols - 1) / cols
        val cell = cellSize(widthDp, cols)
        return rows * cell + (rows - 1) * GAP_DP
    }
}

/** Dirty-cell diffing (v1.87.0): only cells whose item, count
 *  or selection changed get rebound/redrawn. */
object DirtyCells {
    fun changed(
        old: List<SlotStack>, new: List<SlotStack>,
        oldSelected: Int, newSelected: Int
    ): List<Int> {
        val out = ArrayList<Int>()
        val n = maxOf(old.size, new.size)
        for (i in 0 until n) {
            val a = old.getOrNull(i) ?: SlotStack.EMPTY
            val b = new.getOrNull(i) ?: SlotStack.EMPTY
            if (a != b || (i == oldSelected) != (i == newSelected)) {
                out.add(i)
            }
        }
        return out
    }
}

/**
 * Icon bitmap cache model (v1.87.0): keyed by (item, style),
 * bounded LRU. The Android side stores bitmaps; this model
 * owns the eviction/invalidation accounting and is tested.
 */
// Cap 96 (v3.4.0 heap): each icon bitmap is
// 112x112 ARGB (~50KB), so 256 pinned ~12.8MB of
// the 256MB heap; 96 pins ~4.8MB and still covers
// a full inventory screen plus hotbar.
class IconCacheModel(private val cap: Int = 96) {
    private val keys = LinkedHashSet<Long>()
    var hits = 0
        private set
    var misses = 0
        private set
    var evictions = 0
        private set
    var invalidations = 0
        private set

    inline fun key(item: Int, style: Int): Long =
        (item.toLong() shl 8) or (style.toLong() and 0xFF)

    /** True when present (and marks it recently used). */
    fun touch(item: Int, style: Int): Boolean {
        val k = key(item, style)
        return if (keys.remove(k)) {
            keys.add(k)
            hits++
            true
        } else {
            misses++
            false
        }
    }

    /** Insert; returns the evicted key or -1. */
    fun put(item: Int, style: Int): Long {
        val k = key(item, style)
        keys.remove(k)
        keys.add(k)
        if (keys.size > cap) {
            val eldest = keys.first()
            keys.remove(eldest)
            evictions++
            return eldest
        }
        return -1L
    }

    /** Style switch: every cached icon is stale. */
    fun invalidateAll() {
        if (keys.isNotEmpty()) invalidations++
        keys.clear()
    }

    val size: Int get() = keys.size
}

/**
 * Settings panel geometry (v1.87.0), mirrored in tuxunui.cpp:
 * taller rows (whole row is the touch target), bigger slider
 * track/knob and toggle pill, and bottom padding so the last
 * row can scroll fully above the footer. Units dp.
 */
object SettingsLayout {
    const val ROW_BUTTON_H = 62f
    const val ROW_TOGGLE_H = 60f
    const val ROW_CYCLE_H = 62f
    const val ROW_SLIDER_H = 78f
    const val ROW_TEXT_H = 46f
    const val ROW_GAP = 6f
    const val BOTTOM_PAD = 44f
    const val SLIDER_TRACK_H = 16f
    const val SLIDER_KNOB = 36f
    const val TOGGLE_PILL_W = 96f
    const val TOGGLE_PILL_H = 42f

    /** Content height including bottom padding. */
    inline fun contentHeight(rowHeights: List<Float>): Float {
        if (rowHeights.isEmpty()) return BOTTOM_PAD
        return rowHeights.sum() +
            ROW_GAP * rowHeights.size + BOTTOM_PAD
    }

    /** Furthest scroll: last row bottom sits BOTTOM_PAD above
     *  the viewport bottom, never hidden by the footer. */
    inline fun maxScroll(contentH: Float, viewportH: Float): Float =
        maxOf(0f, contentH - viewportH)

    /** True when [rowBottom] is fully visible at [scroll]. */
    inline fun rowFullyVisible(
        rowBottom: Float, scroll: Float, viewportH: Float
    ): Boolean = rowBottom - scroll <= viewportH
}

/**
 * Dynamic-text atlas update plan (v1.87.0): which cells of
 * the label atlas actually changed between two panel data
 * sets. Identical text = zero upload; a few changed cells =
 * partial upload; anything else = full rebuild.
 */
object DynTextPlan {
    const val MAX_PARTIAL = 8

    sealed class Plan {
        object None : Plan()
        data class Partial(val cells: List<Int>) : Plan()
        object Full : Plan()
    }

    fun plan(old: List<String>, new: List<String>): Plan {
        if (old == new) return Plan.None
        if (old.size != new.size) return Plan.Full
        val changed = ArrayList<Int>()
        val newCount = new.size
        var i = -1
        while (++i < newCount) {
            if (old[i] != new[i]) {
                changed.add(i)
                if (changed.size > MAX_PARTIAL) return Plan.Full
            }
        }
        return if (changed.isEmpty()) Plan.None else Plan.Partial(changed)
    }
}
