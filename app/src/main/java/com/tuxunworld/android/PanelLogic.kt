package com.tuxunworld.android

import kotlin.math.max
import kotlin.math.min

/**
 * Pure logic for the native (C++) panels: which window of rows to send
 * to the native side, and slider value conversions. Unit tested.
 */
object PanelLogic {
    /** Rows per window sent to the native panel (save list). */
    const val WINDOW_ROWS = 48

    /**
     * Window start (first row index sent to native) for a list of
     * [totalRows] when [firstVisible] is the first row on screen.
     * The window keeps a margin above the visible area so small scrolls
     * do not need a refill.
     */
    inline fun windowStart(totalRows: Int, firstVisible: Int): Int {
        if (totalRows <= WINDOW_ROWS) return 0
        val margin = WINDOW_ROWS / 4
        val start = (firstVisible - margin).coerceIn(0, totalRows - WINDOW_ROWS)
        return start
    }

    /** True when scrolling to [firstVisible] needs a fresh window. */
    inline fun needsRefill(totalRows: Int, windowStart: Int, firstVisible: Int, visibleRows: Int): Boolean {
        if (totalRows <= WINDOW_ROWS) return false
        val margin = 6
        val windowEnd = windowStart + WINDOW_ROWS
        if (firstVisible < windowStart + margin && windowStart > 0) return true
        if (firstVisible + visibleRows > windowEnd - margin &&
            windowEnd < totalRows
        ) return true
        return false
    }

    /** Clamp a scroll offset (px) for [contentPx] of rows in [viewportPx]. */
    inline fun clampScroll(scrollPx: Float, contentPx: Float, viewportPx: Float): Float {
        val maxScroll = max(0f, contentPx - viewportPx)
        return scrollPx.coerceIn(0f, maxScroll)
    }

    /** Slider fraction 0..1 -> value in [min, max]. */
    inline fun sliderToValue(fraction: Float, min: Float, max: Float): Float =
        min + fraction.coerceIn(0f, 1f) * (max - min)

    /** Value in [min, max] -> slider fraction 0..1. */
    inline fun valueToSlider(value: Float, min: Float, max: Float): Float {
        if (max <= min) return 0f
        return ((value - min) / (max - min)).coerceIn(0f, 1f)
    }

    /** Stepped slider: snap [value] to [steps] equal steps in [min, max]. */
    inline fun snapStepped(value: Float, min: Float, max: Float, steps: Int): Float {
        if (steps <= 0) return value.coerceIn(min, max)
        val stepSize = (max - min) / steps
        val snapped = min + Math.round((value - min) / stepSize) * stepSize
        return snapped.coerceIn(min, max)
    }

    inline fun visibleRowCount(viewportPx: Float, rowPx: Float): Int {
        if (rowPx <= 0f) return 1
        return min(64, max(1, (viewportPx / rowPx).toInt() + 2))
    }
}

/** Minimal HUD sizing / idle-fade maths (v1.1.0, unit tested). */
object HudLayout {
    const val BUTTON_SCALE_MIN = 0.7f
    const val BUTTON_SCALE_MAX = 1.3f
    const val IDLE_FADE_START_SECONDS = 4f
    const val IDLE_ALPHA = 0.45f

    inline fun clampButtonScale(scale: Float): Float =
        Perf.finiteClamp(
            scale, 1f, BUTTON_SCALE_MIN, BUTTON_SCALE_MAX
        )

    inline fun buttonSize(baseDp: Float, scale: Float): Float =
        baseDp * clampButtonScale(scale)

    // Custom button layout: offsets (dp) from default positions.
    // Indices: 0 jump 1 dig 2 place 3 down 4 craft 5 bag 6 fly 7 pause
    //          8 joystick 9 hotbar
    const val LAYOUT_COUNT = 10
    val LAYOUT_NAMES = listOf(
        "跳", "挖", "放", "降", "合成", "背包", "飞行", "暂停", "摇杆", "快捷栏"
    )

    inline fun defaultLayout(): FloatArray = FloatArray(LAYOUT_COUNT * 2)

    fun encodeLayout(layout: FloatArray): String {
        // Manual build (v6.404.0): direct append, same bytes.
        if (layout.isEmpty()) return ""
        val sb = StringBuilder()
        var i = 0
        while (i < layout.size) {
            if (i > 0) sb.append(',')
            sb.append(layout[i].toInt())
            i++
        }
        return sb.toString()
    }

    fun decodeLayout(text: String?): FloatArray {
        val out = defaultLayout()
        if (text.isNullOrBlank()) return out
        // Scalar layout decode (v6.452.0): comma
        // indices, no split sub-list on every load.
        // Panel scan hoist (v6.254.0): while steps.
        val outCount = out.size
        var start = 0
        var i = -1
        while (++i < outCount) {
            val comma = text.indexOf(',', start)
            val end = if (comma < 0) text.length else comma
            // Finite + clamped (v6.128.0): a corrupt
            // or hand-edited preference holding NaN /
            // Infinity / 1e30 used to be accepted
            // verbatim; a NaN offset makes the button
            // undrawable and untappable, a huge one
            // throws it off-screen. The layout editor
            // only ever produces on-screen offsets, so
            // +/-1000dp keeps every legal layout and
            // bad entries fall back to the default 0.
            // Float range parse (v6.480.0):
            // layout offsets read in place.
            val v = Inventory.parseDoubleRange(
                text, start, end)?.toFloat()
            out[i] = if (v != null && v.isFinite()) {
                v.coerceIn(-1000f, 1000f)
            } else {
                0f
            }
            if (comma < 0) break
            start = comma + 1
        }
        return out
    }

    /**
     * Default rect (x, y, w, h in dp) of a layout item on a screen of
     * [widthDp] x [heightDp]. Mirrors the C++ HUD layout.
     */
    fun defaultRect(
        index: Int, widthDp: Float, heightDp: Float,
        buttonScale: Float, joyScale: Float
    ): FloatArray {
        val s = clampButtonScale(buttonScale)
        fun btn(right: Float, bottom: Float, size: Float): FloatArray {
            val sz = size * s
            return floatArrayOf(widthDp - right - sz, heightDp - bottom - sz, sz, sz)
        }
        fun top(right: Float, size: Float): FloatArray {
            val sz = size * s
            return floatArrayOf(widthDp - right - sz, 8f, sz, sz)
        }
        return when (index) {
            0 -> btn(14f, 14f, 68f)
            1 -> btn(92f, 96f, 60f)
            2 -> btn(96f, 22f, 60f)
            3 -> btn(20f, 92f, 50f)
            4 -> top(168f, 48f)
            5 -> top(112f, 48f)
            6 -> top(56f, 48f)
            7 -> top(8f, 44f)
            8 -> {
                val r = 64f * joyScale
                floatArrayOf(18f, heightDp - 64f - r * 2, r * 2, r * 2)
            }
            else -> {
                val slot = minOf(42f, widthDp * 0.56f / 12f)
                val w = slot * 12f
                val h = slot * 1.08f
                floatArrayOf((widthDp - w) / 2f, heightDp - 4f - h, w, h)
            }
        }
    }

    /** Clamp an offset so the item stays inside the safe area. */
    inline fun clampOffset(
        rect: FloatArray, dx: Float, dy: Float,
        widthDp: Float, heightDp: Float, margin: Float = 4f
    ): FloatArray {
        val x = (rect[0] + dx).coerceIn(margin, maxOf(margin, widthDp - margin - rect[2]))
        val y = (rect[1] + dy).coerceIn(margin, maxOf(margin, heightDp - margin - rect[3]))
        return floatArrayOf(x - rect[0], y - rect[1])
    }

    /** Hotbar alpha: full while touched, fades after idle time. */
    inline fun idleAlpha(idleSeconds: Float): Float {
        if (idleSeconds <= IDLE_FADE_START_SECONDS) return 1f
        val t = (idleSeconds - IDLE_FADE_START_SECONDS).coerceIn(0f, 1f)
        return 1f - (1f - IDLE_ALPHA) * t
    }
}

/**
 * Hold-and-slide look (v1.1.0): while an action button (dig / place /
 * jump / down) is held, finger movement turns the view without
 * interrupting the action; releasing stops it. Pure logic, tested;
 * the C++ touch handler mirrors it.
 */
class HoldSlideLook {
    var heldRole: Int = -1
        private set

    fun begin(role: Int) {
        heldRole = role
    }

    /** Look delta for a finger move, or null when not holding. */
    fun move(dx: Float, dy: Float): FloatArray? {
        // Bounds hoist (v6.336.0): roles 3..6 direct.
        if (heldRole < 3 || heldRole > 6) return null
        return floatArrayOf(dx, dy)
    }

    fun end() {
        heldRole = -1
    }

    companion object {
        // Role codes shared with the C++ HUD: jump/dig/place/down.
        val HOLD_ROLES = setOf(3, 4, 5, 6)
    }
}

/**
 * Custom world seeds (v1.3.0). Blank = random; a plain integer is used
 * as-is; any other text is hashed with FNV-1a 64 over its UTF-8 bytes.
 * The hash is fixed forever: the same text always makes the same world.
 */
object SeedParse {
    fun parse(text: String?, random: () -> Long): Long {
        // Range parse (v6.480.0): trim bounds
        // scanned in place; numeric seeds read
        // with no trim copy, text seeds hash the
        // same trimmed string as before.
        if (text == null) return random()
        var start = 0
        var end = text.length
        while (start < end &&
            text[start].isWhitespace()) start++
        while (end > start &&
            text[end - 1].isWhitespace()) end--
        if (start >= end) return random()
        Inventory.parseLongRange(text, start, end)
            ?.let { return it }
        return hashText(text.substring(start, end))
    }

    fun hashText(text: String): Long {
        var hash = -3750763034362895579L // FNV-1a 64 offset basis
        for (byte in text.toByteArray(Charsets.UTF_8)) {
            hash = hash xor (byte.toLong() and 0xFFL)
            hash *= 1099511628211L // FNV prime; overflow wraps by design
        }
        return hash
    }
}

/**
 * Fresh random seed for a blank seed field (v1.27.0 root fix):
 * entropy is mixed and the result is guaranteed to differ from
 * every existing save seed (and the menu backdrop seed), so
 * consecutive new worlds can never repeat a map by collision.
 * Pure logic; the activity supplies system entropy.
 */
object FreshSeed {
    fun next(existing: Set<Long>, entropy: () -> Long): Long {
        var candidate = mix(entropy())
        var guard = 0
        while ((candidate in existing || candidate == 0L) &&
            guard < 64
        ) {
            candidate = mix(candidate xor entropy() xor
                (guard + 1).toLong() * -7046029254386353131L)
            guard++
        }
        if (candidate in existing || candidate == 0L) {
            candidate = mix(candidate + 1L)
            while (candidate in existing || candidate == 0L) {
                candidate++
            }
        }
        return candidate
    }

    private fun mix(v: Long): Long {
        var h = v
        h = h xor (h ushr 33)
        h *= -49064778989728563L
        h = h xor (h ushr 29)
        h *= -4265267296055464877L
        h = h xor (h ushr 32)
        return h
    }
}

/**
 * Explored-chunk set per save (v1.27.0): encoded into the save
 * meta so each world keeps its own explored map and a new
 * world starts fully unexplored. Capped; bad data is dropped.
 */
object ExploredMap {
    const val MAX_ENTRIES = 6000

    fun key(cx: Int, cz: Int): Long =
        (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)

    /**
     * Keys the save actually encodes (v6.98.0): the
     * newest [MAX_ENTRIES] in insertion order. This
     * used to keep the oldest prefix, so once a
     * long-played world passed 6000 explored chunks
     * every newly explored area was silently dropped
     * from the save and the map reverted on reload.
     * Copying only the encoded tail also keeps the
     * save capture cheap at the 40000 in-memory cap.
     */
    fun snapshotForSave(keys: Collection<Long>): List<Long> {
        if (keys.size <= MAX_ENTRIES) return ArrayList(keys)
        val skip = keys.size - MAX_ENTRIES
        val out = ArrayList<Long>(MAX_ENTRIES)
        var index = 0
        for (k in keys) {
            if (index++ < skip) continue
            out.add(k)
        }
        return out
    }

    fun encode(keys: Collection<Long>): String {
        val sb = StringBuilder()
        var count = 0
        for (k in snapshotForSave(keys)) {
            if (count > 0) sb.append(';')
            sb.append((k shr 32).toInt()).append(',')
                .append(k.toInt())
            count++
        }
        return sb.toString()
    }

    /**
     * Explored keys inside a chunk rectangle
     * (v6.109.0): the map render copied the whole
     * set (up to the 40000 in-memory cap) on every
     * pan/zoom buffer render, while it only ever
     * queries chunks inside the current view.
     */
    fun visibleSubset(
        keys: Collection<Long>,
        cx0: Int, cx1: Int, cz0: Int, cz1: Int
    ): HashSet<Long> {
        val out = HashSet<Long>()
        for (k in keys) {
            val cx = (k shr 32).toInt()
            if (cx < cx0 || cx > cx1) continue
            val cz = k.toInt()
            if (cz < cz0 || cz > cz1) continue
            out.add(k)
        }
        return out
    }

    fun decode(text: String?): LinkedHashSet<Long> {
        // Order is recency (v6.119.0): the in-memory set
        // trims oldest-first and the save keeps the
        // newest tail, both by insertion order. A plain
        // HashSet here scrambled that order on every
        // reload, so trimming/saving then dropped newly
        // explored chunks at random. Keep text order,
        // move duplicates to the tail, and over the cap
        // evict oldest (keep newest, like encode).
        val out = LinkedHashSet<Long>()
        if (text.isNullOrEmpty()) return out
        // Scalar explored decode (v6.454.0):
        // semicolon/comma indices, no split list.
        // Int range parse (v6.470.0): no substring.
        var start = 0
        while (start <= text.length) {
            val semi = text.indexOf(';', start)
            val end = if (semi < 0) text.length else semi
            val comma = text.indexOf(',', start)
            if (comma > start && comma < end) {
                val cx = Inventory.parseIntRange(
                    text, start, comma)
                val cz = Inventory.parseIntRange(
                    text, comma + 1, end)
                if (cx != null && cz != null &&
                    !(cx < -1000000 || cx > 1000000 ||
                        cz < -1000000 || cz > 1000000)
                ) {
                    val k = key(cx, cz)
                    out.remove(k)
                    out.add(k)
                    if (out.size > MAX_ENTRIES) {
                        out.remove(out.first())
                    }
                }
            }
            if (semi < 0) break
            start = semi + 1
        }
        return out
    }
}

/**
 * Inventory one-screen layout (v1.73.0): four fixed zones --
 * mode + category tabs, the item array (the only scrolling
 * region, clipped to its viewport), the selected-item info
 * line and the hotbar -- stacked without overlap under the
 * title band and above the footer. All units are dp; the C++
 * panel mirrors these formulas exactly. Pure and unit tested.
 */
object BagLayout {
    const val TITLE_H = 60f
    const val FOOTER_H = 56f
    const val SIDE_PAD = 18f
    const val GAP = 6f
    const val CELL_TARGET = 60f
    const val MIN_COLS = 8
    const val MAX_COLS = 16
    const val HOTBAR_SLOTS = 10
    /** Classic storage grid (v6.81.0): 3 rows x 9. */
    const val STORAGE_COLS = 9

    /**
     * Survival bag cell (v6.117.0): armor + crafting on
     * the left, 3x9 storage on the right, hotbar along
     * the bottom. The cell is the largest that fills
     * the panel width and still fits one screen tall,
     * so there are no big side blanks and no scrolling
     * for the classic 27 cells.
     */
    inline fun survivalCellDp(
        panelWDp: Float, panelHDp: Float
    ): Float = min(
        (panelWDp - 20f) / 13.85f,
        (panelHDp - 92f) / 5.15f
    ).coerceIn(30f, 96f)

    /** Text-zone growth with the font setting (capped). */
    inline fun textScale(fontScale: Float): Float =
        1f + (fontScale.coerceIn(0.8f, 1.6f) - 1f) * 0.7f

    inline fun panelW(screenWDp: Float): Float = min(920f, screenWDp - 12f)
    inline fun panelH(screenHDp: Float): Float = min(640f, screenHDp - 8f)
    inline fun contentW(panelWDp: Float): Float = panelWDp - SIDE_PAD * 2f

    /**
     * Compact zone scale for short panels (v1.74.0): in
     * landscape the panel is ~312-404dp tall and the four
     * fixed zones at full height left the array viewport
     * overlapping the info line. Below 560dp the zones
     * shrink proportionally (floor 0.55) so the zones
     * never overlap and the viewport keeps >= 48dp.
     */
    inline fun compact(panelHDp: Float): Float =
        (panelHDp / 560f).coerceIn(0.55f, 1f)

    inline fun modeH(fontScale: Float, panelHDp: Float = 640f): Float =
        38f * textScale(fontScale) * compact(panelHDp)
    inline fun tabsH(fontScale: Float, panelHDp: Float = 640f): Float =
        40f * textScale(fontScale) * compact(panelHDp)
    inline fun infoH(fontScale: Float, panelHDp: Float = 640f): Float =
        38f * textScale(fontScale) * compact(panelHDp)
    inline fun hotbarH(fontScale: Float, panelHDp: Float = 640f): Float =
        (50f + 6f * (textScale(fontScale) - 1f)) * compact(panelHDp)

    /** Y (panel space) of each fixed zone. */
    inline fun modeY(): Float = TITLE_H + 4f
    inline fun tabsY(fontScale: Float, panelHDp: Float = 640f): Float =
        modeY() + modeH(fontScale, panelHDp) + GAP
    inline fun gridY(fontScale: Float, panelHDp: Float = 640f): Float =
        tabsY(fontScale, panelHDp) + tabsH(fontScale, panelHDp) + 8f
    inline fun footerY(panelHDp: Float): Float = panelHDp - FOOTER_H
    inline fun hotbarY(panelHDp: Float, fontScale: Float): Float =
        footerY(panelHDp) - GAP - hotbarH(fontScale, panelHDp)
    inline fun infoY(panelHDp: Float, fontScale: Float): Float =
        hotbarY(panelHDp, fontScale) - GAP - infoH(fontScale, panelHDp)

    /** Height of the scrolling array viewport (never negative). */
    inline fun gridH(panelHDp: Float, fontScale: Float): Float =
        max(
            48f,
            infoY(panelHDp, fontScale) - 8f -
                gridY(fontScale, panelHDp)
        )

    inline fun cols(contentWDp: Float): Int = STORAGE_COLS

    /** Square cell pitch: cell + gap, same across and down. */
    inline fun cellPitch(contentWDp: Float): Float =
        contentWDp / cols(contentWDp)

    inline fun rows(itemCount: Int, contentWDp: Float): Int =
        if (itemCount <= 0) 0
        else (itemCount + cols(contentWDp) - 1) / cols(contentWDp)

    inline fun gridContentH(itemCount: Int, contentWDp: Float): Float =
        if (itemCount <= 0) 0f
        else rows(itemCount, contentWDp) * cellPitch(contentWDp) - GAP

    inline fun maxScroll(
        itemCount: Int, contentWDp: Float,
        panelHDp: Float, fontScale: Float
    ): Float = max(
        0f,
        gridContentH(itemCount, contentWDp) - gridH(panelHDp, fontScale)
    )

    inline fun clampScroll(
        scroll: Float, itemCount: Int, contentWDp: Float,
        panelHDp: Float, fontScale: Float
    ): Float = scroll.coerceIn(
        0f, maxScroll(itemCount, contentWDp, panelHDp, fontScale)
    )

    /**
     * Rect (x, y, w, h in panel dp) of array cell [index] at
     * [scroll]. Cells are square, row/column aligned and never
     * overlap each other or the fixed zones once clipped to
     * the grid viewport [gridY, gridY + gridH].
     */
    inline fun cellRect(
        index: Int, scroll: Float,
        contentWDp: Float, fontScale: Float
    ): FloatArray {
        val c = cols(contentWDp)
        val pitch = cellPitch(contentWDp)
        val col = index % c
        val row = index / c
        return floatArrayOf(
            SIDE_PAD + col * pitch + GAP / 2f,
            gridY(fontScale) + row * pitch + GAP / 2f - scroll,
            pitch - GAP, pitch - GAP
        )
    }

    /** Rect of hotbar slot [slot] (fixed zone, never scrolls). */
    inline fun hotbarRect(
        slot: Int, contentWDp: Float,
        panelHDp: Float, fontScale: Float
    ): FloatArray {
        val pitch = contentWDp / HOTBAR_SLOTS
        return floatArrayOf(
            SIDE_PAD + slot * pitch + GAP / 2f,
            hotbarY(panelHDp, fontScale),
            pitch - GAP, hotbarH(fontScale, panelHDp)
        )
    }

    /** Hotbar name text height that fits a slot at any font. */
    inline fun hotbarNameH(contentWDp: Float, fontScale: Float): Float =
        min(13f * fontScale, contentWDp / HOTBAR_SLOTS * 0.24f)

    /** Category tab text height that fits a tab. */
    inline fun tabTextH(contentWDp: Float, fontScale: Float): Float =
        min(24f * fontScale, contentWDp / 4f * 0.16f)

    /** Icon size inside a cell: large and clear (v1.73.0). */
    inline fun iconSize(cellDp: Float): Float = cellDp * 0.88f
}

/**
 * Inventory selection state (v1.73.0): the single source for
 * what is picked and what the info line shows. Opening the
 * bag clears the pick and shows the held item; tapping a
 * cell makes the info line follow that exact cell; swapping
 * into the hotbar shows the swapped-in item. Nothing reads
 * a stale previous pick. Pure and unit tested.
 */
class BagSelection {
    var selected: Int = -1
        private set
    var info: Int = -1
        private set
    /** Hotbar slot the pick came from, -1 = storage. */
    var heldFromSlot: Int = -1
        private set
    /** Storage cell the pick came from, -1 = none. */
    var heldFromCell: Int = -1
        private set

    fun open(heldItem: Int) {
        selected = -1
        heldFromSlot = -1
        heldFromCell = -1
        info = heldItem
    }

    /**
     * Click storage cell [index] (v6.137.0): the
     * cell is a place, not a sort position. Pick
     * up from a cell, then click another cell to
     * move/swap there (empty cell included); a
     * hotbar pick placed on a cell swaps with
     * that cell's item. Returns (newHotbar,
     * newLayout), either may be null = unchanged.
     */
    fun clickStorageCell(
        index: Int, item: Int,
        hotbar: List<Int>, layout: List<Int>
    ): Pair<List<Int>?, List<Int>?> {
        // Panel bounds hoist (v6.294.0): direct
        // size checks, no indices ranges.
        if (index < 0 || index >= layout.size) return null to null
        if (selected > 0 && heldFromCell >= 0) {
            val from = heldFromCell
            info = selected
            selected = -1
            heldFromCell = -1
            if (from == index || from < 0 ||
                from >= layout.size) {
                return null to null
            }
            val next = layout.toMutableList()
            next[from] = layout[index]
            next[index] = layout[from]
            return null to next
        }
        if (selected > 0 && heldFromSlot >= 0) {
            val nextHot = hotbar.toMutableList()
            val nextLayout = layout.toMutableList()
            if (heldFromSlot >= 0 &&
                heldFromSlot < nextHot.size) {
                nextHot[heldFromSlot] =
                    if (item > 0 && item != selected) {
                        item
                    } else {
                        0
                    }
            }
            nextLayout[index] = selected
            info = selected
            selected = -1
            heldFromSlot = -1
            return nextHot to nextLayout
        }
        if (item <= 0) {
            selected = -1
            heldFromCell = -1
            return null to null
        }
        info = item
        selected = item
        heldFromCell = index
        heldFromSlot = -1
        return null to null
    }

    /** Clear any pick (crafting grid placement). */
    fun clearPick() {
        selected = -1
        heldFromSlot = -1
        heldFromCell = -1
    }

    /**
     * Click a storage cell (v6.126.0 click-take/
     * click-place): pick up, switch pick, cancel
     * on same item, or place a hotbar pick back
     * into storage (returns hotbar with that slot
     * cleared; the total-count model puts the
     * remainder back in storage by itself).
     */
    fun clickStorage(
        item: Int, hotbar: List<Int>
    ): List<Int>? {
        if (selected > 0 && heldFromSlot >= 0) {
            val next = hotbar.toMutableList()
            if (heldFromSlot >= 0 &&
                heldFromSlot < next.size) {
                next[heldFromSlot] = 0
            }
            info = selected
            selected = -1
            heldFromSlot = -1
            return next
        }
        if (item <= 0) {
            selected = -1
            heldFromSlot = -1
            heldFromCell = -1
            return null
        }
        info = item
        if (selected == item) {
            selected = -1
        } else {
            selected = item
        }
        heldFromSlot = -1
        return null
    }

    /**
     * Click a hotbar cell (v6.126.0): pick up from
     * the slot, swap two hotbar slots, replace a
     * slot with a storage pick (old item returns
     * to storage via the remainder), or cancel by
     * clicking the source slot again.
     */
    fun clickHotbarCell(
        slot: Int, hotbar: List<Int>
    ): List<Int>? {
        if (slot < 0 || slot >= hotbar.size) return null
        if (selected <= 0) {
            val item = hotbar[slot]
            info = item
            if (item > 0) {
                selected = item
                heldFromSlot = slot
                heldFromCell = -1
            }
            return null
        }
        if (heldFromSlot == slot) {
            selected = -1
            heldFromSlot = -1
            heldFromCell = -1
            info = hotbar[slot]
            return null
        }
        val next = hotbar.toMutableList()
        if (heldFromSlot >= 0 &&
            heldFromSlot >= 0 &&
            heldFromSlot < next.size
        ) {
            next[heldFromSlot] = hotbar[slot]
        }
        next[slot] = selected
        info = selected
        selected = -1
        heldFromSlot = -1
        heldFromCell = -1
        return next
    }

    /** Tap an array cell: info follows it, pick toggles. */
    fun clickItem(item: Int) {
        info = item
        selected = if (selected == item) -1 else item
    }

    /** Show an item in the info line without picking it. */
    fun showInfo(item: Int) {
        info = item
    }

    /** Category switch clears the pick, info stays truthful. */
    fun categoryChanged() {
        selected = -1
        heldFromSlot = -1
        heldFromCell = -1
    }

    /**
     * Tap hotbar [slot]. With a pick, returns the new hotbar
     * with the picked item swapped into that slot (other
     * slots untouched) and the info line shows it; without a
     * pick, returns null and the info line shows the slot's
     * own item.
     */
    fun clickHotbar(slot: Int, hotbar: List<Int>): List<Int>? {
        if (slot < 0 || slot >= hotbar.size) return null
        val pick = selected
        if (pick <= 0) {
            info = hotbar[slot]
            return null
        }
        val next = hotbar.toMutableList()
        next[slot] = pick
        info = pick
        selected = -1
        return next
    }
}

/** Fullscreen-map zoom maths (v1.73.0), pure and tested. */
object MapZoom {
    /**
     * Centre after zooming from [oldScale] to [newScale] with
     * the pinch focus at ([focusX], [focusY]) px: the world
     * point under the focus stays under the focus (no jump).
     * Returns [centerX, centerZ].
     */
    inline fun anchoredCenter(
        centerX: Float, centerZ: Float,
        oldScale: Float, newScale: Float,
        focusX: Float, focusY: Float,
        widthPx: Float, heightPx: Float
    ): FloatArray {
        if (oldScale <= 0f || newScale <= 0f) {
            return floatArrayOf(centerX, centerZ)
        }
        val worldX = centerX + (focusX - widthPx / 2f) / oldScale
        val worldZ = centerZ + (focusY - heightPx / 2f) / oldScale
        return floatArrayOf(
            worldX - (focusX - widthPx / 2f) / newScale,
            worldZ - (focusY - heightPx / 2f) / newScale
        )
    }

    /**
     * Double-centre variant (v1.81.0 far coordinates):
     * a Float centre snapped to whole blocks at 10M,
     * so pinch zoom jumped. Returns [centerX, centerZ].
     */
    inline fun anchoredCenter(
        centerX: Double, centerZ: Double,
        oldScale: Float, newScale: Float,
        focusX: Float, focusY: Float,
        widthPx: Float, heightPx: Float
    ): DoubleArray {
        if (oldScale <= 0f || newScale <= 0f) {
            return doubleArrayOf(centerX, centerZ)
        }
        val worldX = centerX +
            ((focusX - widthPx / 2f) / oldScale).toDouble()
        val worldZ = centerZ +
            ((focusY - heightPx / 2f) / oldScale).toDouble()
        return doubleArrayOf(
            worldX - ((focusX - widthPx / 2f) / newScale).toDouble(),
            worldZ - ((focusY - heightPx / 2f) / newScale).toDouble()
        )
    }

    /** World point under a screen point (px -> blocks). */
    inline fun worldAt(
        centerX: Float, centerZ: Float, scale: Float,
        xPx: Float, yPx: Float, widthPx: Float, heightPx: Float
    ): FloatArray = floatArrayOf(
        centerX + (xPx - widthPx / 2f) / scale,
        centerZ + (yPx - heightPx / 2f) / scale
    )

    /**
     * Height/slope shading factor for the map base bitmap:
     * higher and steeper ground reads brighter, deep water
     * darker. Bounded so colours never blow out.
     */
    inline fun shade(height: Int, slope: Int, sea: Int): Float {
        val byHeight = 1f + (height - sea).coerceIn(-24, 90) * 0.0022f
        val bySlope = 1f + slope.coerceIn(0, 24) * 0.006f
        return (byHeight * bySlope).coerceIn(0.72f, 1.28f)
    }
}

/** Panel fling physics (v3.8.0), mirrored in tuxunui.cpp:
 * release velocity from the last drag samples keeps the
 * list gliding with exponential decay; touching down or
 * hitting either end stops it. Units px and px/s. */
object PanelFling {
    const val MIN_VELOCITY = 140f
    const val MAX_VELOCITY = 4200f
    const val DECAY_PER_SEC = 3.2f
    const val STOP_VELOCITY = 24f

    /** Scroll velocity at release: finger moving up
     * (dy negative over dt) scrolls content up (positive). */
    fun releaseVelocity(dyPx: Float, dtMs: Long): Float {
        if (dtMs <= 0L) return 0f
        val v = -dyPx * 1000f / dtMs
        return if (kotlin.math.abs(v) < MIN_VELOCITY) 0f
        else v.coerceIn(-MAX_VELOCITY, MAX_VELOCITY)
    }

    /** One frame step: returns (scroll, velocity) clamped
     * to [0, maxScroll]; velocity dies at either end. */
    fun step(
        scroll: Float, velocity: Float,
        dtSec: Float, maxScroll: Float
    ): FloatArray {
        if (velocity == 0f || dtSec <= 0f) {
            return floatArrayOf(scroll, velocity)
        }
        var next = scroll + velocity * dtSec
        var v = velocity *
            kotlin.math.exp(-DECAY_PER_SEC * dtSec)
        if (kotlin.math.abs(v) < STOP_VELOCITY) v = 0f
        if (next <= 0f) { next = 0f; v = 0f }
        if (next >= maxScroll) { next = maxScroll; v = 0f }
        return floatArrayOf(next, v)
    }
}

/** Creative/survival switching rules (v1.73.0). */
object ModeSwitch {
    /** LAN guests may not switch: the host world sets the mode. */
    inline fun canSwitch(lanGuest: Boolean): Boolean = !lanGuest

    // Short label only (v6.126.0): the long form
    // truncated in the bag title row.
    inline fun label(creative: Boolean, lanGuest: Boolean): String =
        if (creative) "创造" else "生存"

    class Result(
        val creative: Boolean,
        val fly: Boolean,
        val fallProtect: Boolean
    )

    /**
     * Toggle the mode. Switching to survival forces flight
     * off and grants fall protection for the drop; switching
     * to creative keeps the current flight state (flight
     * becomes available immediately).
     */
    inline fun toggle(creative: Boolean, fly: Boolean): Result {
        val next = !creative
        return Result(
            creative = next,
            fly = if (next) fly else false,
            fallProtect = !next && fly
        )
    }
}

/** Creative map teleport rules (v1.73.0). */
object MapTeleport {
    inline fun canTeleport(creative: Boolean): Boolean = creative

    /**
     * Safe landing feet Y for a map point: one block above
     * the highest solid surface (terrain or a loaded
     * building top, whichever is higher), never below the
     * water surface. [topSolidY] is -1 when unloaded.
     */
    inline fun landingY(terrainH: Int, topSolidY: Int, sea: Int): Float {
        val surface = max(terrainH, topSolidY)
        return max(surface, sea) + 1.01f
    }
}

/**
* Exaggerated-terrain guide text for the slider "?" window
* (v1.75.0). Order is player-first: what this band feels
* like and how likely the rare landforms are, then how the
* generator works, then the full number table. Depth,
* layer bounds, ore rates and the snow line are read from
* the generator's own constants; land shares, biome shares
* and peak heights are fixed-seed grid sampling (4 seeds,
* 16-block grid over +-1600 blocks, 161604 samples per
* row, measured on the v11 surface formula that v12 keeps)
* and the text says so.
*/
object TerrainGuide {
/** One sampled row: level label + measured shares. */
class Sample(
val level: Float,
val landPct: Float,
val h50: Int,
val h90: Int,
val h99: Int,
val hMax: Int,
/** Rare-biome shares %, in [RARE_NAMES] order. */
val rare: FloatArray,
/** Top biome shares as display text. */
val topBiomes: String
)

val RARE_NAMES = arrayOf(
"火山", "峡谷", "石林", "蘑菇岛", "绿洲",
"珊瑚礁", "冰川", "热带雨林"
)

// Sampled 2026-12-14, method in the class doc. Heights
// are legacy-formula surface y (sea 15); display adds
// the depth shift. Level -1 = exaggeration off.
val SAMPLES = listOf(
Sample(-1f, 62.1f, 17, 53, 71, 82,
floatArrayOf(1.6f, 1.3f, 1.5f, 0.6f, 0.6f,
7.3f, 3.1f, 1.3f),
"平原38% 雪原11% 珊瑚礁7% 樱花林7% 芦苇荡6%"),
Sample(0.1f, 69.8f, 18, 74, 103, 124,
floatArrayOf(1.6f, 1.9f, 2.0f, 0.6f, 0.9f,
6.5f, 4.4f, 2.3f),
"平原33% 雪原13% 草甸7% 珊瑚礁7% 芦苇荡6%"),
Sample(0.3f, 76.8f, 21, 112, 160, 186,
floatArrayOf(1.7f, 3.7f, 2.4f, 0.5f, 1.4f,
5.1f, 7.1f, 4.2f),
"平原26% 雪原15% 沙漠8% 冰川7% 草甸7%"),
Sample(0.6f, 80.0f, 25, 151, 220, 257,
floatArrayOf(1.8f, 5.6f, 2.5f, 0.3f, 1.7f,
4.4f, 9.8f, 5.6f),
"平原21% 雪原17% 冰川10% 沙漠9% 草甸7%"),
Sample(1f, 81.6f, 29, 186, 273, 319,
floatArrayOf(1.9f, 7.1f, 2.6f, 0.3f, 1.7f,
4.1f, 11.6f, 6.4f),
"平原19% 雪原18% 冰川12% 沙漠9% 峡谷7%"),
Sample(2f, 84.1f, 35, 240, 349, 408,
floatArrayOf(2.1f, 9.3f, 2.7f, 0.3f, 1.7f,
3.6f, 13.5f, 7.3f),
"雪原19% 平原16% 冰川14% 沙漠9% 峡谷9%"),
Sample(3f, 85.5f, 38, 274, 397, 462,
floatArrayOf(2.2f, 10.1f, 2.6f, 0.2f, 1.6f,
3.3f, 14.6f, 7.6f),
"雪原20% 冰川15% 平原14% 峡谷10% 沙漠9%"),
Sample(4.5f, 86.8f, 42, 307, 445, 496,
floatArrayOf(2.1f, 9.1f, 2.3f, 0.2f, 1.4f,
3.1f, 15.4f, 7.3f),
"雪原23% 冰川15% 平原13% 草甸9% 峡谷9%"),
Sample(6f, 87.6f, 45, 332, 480, 496,
floatArrayOf(2.1f, 8.8f, 2.2f, 0.2f, 1.4f,
2.9f, 15.9f, 7.5f),
"雪原24% 冰川16% 平原12% 草甸10% 峡谷9%"),
Sample(8f, 88.3f, 47, 357, 496, 496,
floatArrayOf(2.0f, 8.6f, 2.0f, 0.2f, 1.3f,
2.7f, 16.3f, 7.7f),
"雪原25% 冰川16% 平原11% 草甸10% 峡谷9%"),
Sample(10f, 88.8f, 49, 376, 496, 496,
floatArrayOf(2.0f, 8.4f, 1.9f, 0.2f, 1.3f,
2.6f, 16.6f, 7.9f),
"雪原25% 冰川17% 草甸10% 平原10% 沙漠9%")
)

/** Nearest sampled row for a slider state. */
fun sampleFor(exaggerated: Boolean, level: Float): Sample {
if (!exaggerated) return SAMPLES[0]
val l = TerrainScale.clampLevel(level)
return SAMPLES.drop(1).minByOrNull {
kotlin.math.abs(
kotlin.math.ln(it.level / l)
)
}?: SAMPLES[2]
}

/** One-line character of a depth band. */
fun bandCharacter(band: Int): String = when (band) {
0 -> "平缓好走、山水秀气，地下 128 格够挖很久，" +
"适合安家种田、慢慢探索。"
1 -> "山明显高起来，峡谷和瀑布变多，地下 160 格，" +
"溶洞层开始有规模。"
2 -> "高山雪峰成片、峡谷深切，地下 208 格，" +
"深层矿和大溶洞都值得专门下矿。"
3 -> "群山压顶、雪线之上连成片，地下 256 格，" +
"挖到熔岩层是一次真正的远征。"
else -> "最夸张的一档：巨峰、深峡、宽瀑布，地下 " +
"312 格到底，帧率吃紧时会自动降细节保流畅。"
}

private fun pct(v: Float): String =
String.format(java.util.Locale.US, "%.1f%%", v)

private fun orePct(v: Float): String =
if (v <= 0f) "—" else String.format(
java.util.Locale.US, "%.1f%%", v * 100f
)

/**
* Full guide text for the current slider state; the
* window re-renders this on every slider move so the
* numbers always match the thumb position.
*/
fun text(exaggerated: Boolean, level: Float): String {
val depth = TerrainScale.depthFor(exaggerated, level)
val band = TerrainScale.depthBand(exaggerated, level)
val sample = sampleFor(exaggerated, level)
val shift = depth - World.SEA
val k = if (!exaggerated) {
0f
} else {
TerrainScale.factorV9(level)
}
val snowLine = (42f + 46f * k).toInt()
.coerceAtMost(190) + shift
val levelLabel = if (!exaggerated) {
"夸张关"
} else {
"夸张 ×" + TerrainScale.label(level)
}
val sb = StringBuilder()
sb.appendLine("这一档什么样")
sb.appendLine(
"$levelLabel · 地下深 $depth 格（海平面到基岩）"
)
sb.appendLine(bandCharacter(band))
sb.appendLine()
sb.appendLine("稀有地貌出现概率")
sb.appendLine(
"（固定种子采样：4 颗种子、每 16 格取一点、" +
"共 161604 个采样点，下同）"
)
var rareI = -1
while (++rareI < RARE_NAMES.size) {
val i = rareI
sb.appendLine(
" ${RARE_NAMES[i]} ${pct(sample.rare[i])}"
)
}
sb.appendLine(" 陆地占比 ${pct(sample.landPct)}")
sb.appendLine()
sb.appendLine("生成器怎么工作")
sb.appendLine(
"同一颗种子生成的世界完全一样。地形由大陆、" +
"丘陵、山脉区、高原、谷地、河流几层噪声" +
"叠出来，温度和湿度决定生态，稀有生态" +
"由另外三层大区噪声决定位置，所以樱花林、" +
"冰川这类都是一大片而不是碎点。夸张程度" +
"放大山高、峡谷深度、瀑布宽度和巨树大小，" +
"也按档位定地下深度；只对这个新存档生效，" +
"老存档地形和深度都不变。"
)
sb.appendLine(
"地下分四层：浅层煤铁多、溶洞层大洞加钟乳石、" +
"深层矿层水晶和金富集、最底熔岩层有熔岩湖" +
"和熔晶。越往下矿越值钱，基岩在最底一层，" +
"倒数第二层是斑驳基岩，绕着挖能到底。"
)
sb.appendLine()
sb.appendLine("详细数值")
sb.appendLine("  程度档位：$levelLabel")
sb.appendLine("  地下深度：$depth 格")
sb.appendLine("  海平面：y=$depth")
sb.appendLine("  雪线：y=$snowLine")
sb.appendLine(
"  典型地面：y=${sample.h50 + shift}" +
"（采样中位数）"
)
sb.appendLine(
  "高山：采样 90% 的点低于 " +
"y=${sample.h90 + shift}，" +
"99% 低于 y=${sample.h99 + shift}"
)
sb.appendLine(
"  采样最高峰：y=${sample.hMax + shift}" +
"（海平面上 ${sample.hMax - World.SEA} 格）"
)
sb.appendLine("  主要生态：${sample.topBiomes}")
sb.appendLine()
sb.appendLine("  地下分层（y 从低到高）：")
for (layer in Underground.layers(depth)) {
sb.appendLine(
"  ${layer.name}：y=${layer.fromY}~" +
"${layer.toY}" +
if (layer.stalactite) " · 钟乳石" else "" +
if (layer.lava) " · 熔岩湖" else ""
)
sb.appendLine(
" 煤${orePct(layer.coal)} " +
"铁${orePct(layer.iron)} " +
"金${orePct(layer.gold)} " +
"水晶${orePct(layer.crystal)} " +
"熔晶${orePct(layer.ember)}"
)
}
sb.appendLine()
sb.appendLine(
"矿率是每格岩石出矿的概率，实际挖到多少还看" +
"溶洞挖空了多少。程度越高山越高、地下越深，" +
"生成和绘制越吃性能；帧率低时游戏会自动" +
"缩小细节半径保流畅，设置里的视距不变。"
)
return sb.toString().trimEnd()
}
}

/**
 * Map distribution legend (v3.4.0): viewport biome
 * shares for the right-hand legend menu. Pure logic:
 * counts in, sorted percentage rows out; resampling is
 * throttled so dragging/zooming never stalls a frame.
 */
/**
 * Distribution highlight hit test (v5.6.0): a cell
 * lights when either its display biome or its
 * fused parent biome is the tapped legend row.
 * Parent-only matching left plateau/fused cells
 * dark; display-only would miss derived children
 * of a tapped parent. Pure and unit tested.
 */
object MapHighlight {
    fun matches(
        display: Survival.Biome,
        parent: Survival.Biome,
        highlight: Survival.Biome
    ): Boolean = display == highlight || parent == highlight
}

object MapLegend {

    /** One legend row: label, vivid colour, share %. */
    class Row(
        val label: String,
        val color: Int,
        val pct: Float,
        val biome: Survival.Biome? = null
    )

    const val SAMPLE_COLS = 72
    const val SAMPLE_ROWS = 48
    const val THROTTLE_MS = 250L
    const val SEA_LABEL = "海洋"
    const val SEA_COLOR = 0xFF2E6EA8.toInt()

    /**
     * Rows from sampled counts: [seaCount] open-water
     * samples plus per-biome counts, sorted by share
     * descending, percentages of all samples.
     */
    fun rows(
        counts: Map<Survival.Biome, Int>, seaCount: Int
    ): List<Row> {
        val total = counts.values.sum() + seaCount
        if (total <= 0) return emptyList()
        val out = ArrayList<Row>()
        if (seaCount > 0) {
            out.add(
                Row(
                    SEA_LABEL, SEA_COLOR,
                    seaCount * 100f / total
                )
            )
        }
        for ((biome, n) in counts) {
            if (n <= 0) continue
            out.add(
                Row(
                    Ecology32.legendName(biome),
                    Ecology32.mapColor(biome),
                    n * 100f / total,
                    biome
                )
            )
        }
        out.sortByDescending { it.pct }
        return out
    }

    /**
     * Resample gate: menu open, throttle elapsed, and
     * the viewport actually moved/zoomed since the last
     * sample (centre moved by at least 2% of span or
     * scale changed by at least 2%).
     */
    fun shouldResample(
        open: Boolean, nowMs: Long, lastMs: Long,
        centerX: Double, centerZ: Double, scale: Float,
        lastX: Double, lastZ: Double, lastScale: Float,
        spanBlocks: Float
    ): Boolean {
        if (!open) return false
        if (lastMs == 0L) return true
        if (nowMs - lastMs < THROTTLE_MS) return false
        val moved = maxOf(
            kotlin.math.abs(centerX - lastX),
            kotlin.math.abs(centerZ - lastZ)
        )
        if (moved > spanBlocks * 0.02) return true
        if (lastScale > 0f &&
            kotlin.math.abs(scale / lastScale - 1f) > 0.02f
        ) {
            return true
        }
        return false
    }

    /** Legend scroll clamp for [rowCount] rows. */
    fun clampScroll(
        scroll: Float, rowCount: Int,
        rowHeight: Float, viewHeight: Float
    ): Float {
        val maxScroll = maxOf(
            0f, rowCount * rowHeight - viewHeight
        )
        return scroll.coerceIn(0f, maxScroll)
    }
}
