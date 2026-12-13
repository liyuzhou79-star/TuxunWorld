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
    fun windowStart(totalRows: Int, firstVisible: Int): Int {
        if (totalRows <= WINDOW_ROWS) return 0
        val margin = WINDOW_ROWS / 4
        val start = (firstVisible - margin).coerceIn(0, totalRows - WINDOW_ROWS)
        return start
    }

    /** True when scrolling to [firstVisible] needs a fresh window. */
    fun needsRefill(totalRows: Int, windowStart: Int, firstVisible: Int, visibleRows: Int): Boolean {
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
    fun clampScroll(scrollPx: Float, contentPx: Float, viewportPx: Float): Float {
        val maxScroll = max(0f, contentPx - viewportPx)
        return scrollPx.coerceIn(0f, maxScroll)
    }

    /** Slider fraction 0..1 -> value in [min, max]. */
    fun sliderToValue(fraction: Float, min: Float, max: Float): Float =
        min + fraction.coerceIn(0f, 1f) * (max - min)

    /** Value in [min, max] -> slider fraction 0..1. */
    fun valueToSlider(value: Float, min: Float, max: Float): Float {
        if (max <= min) return 0f
        return ((value - min) / (max - min)).coerceIn(0f, 1f)
    }

    /** Stepped slider: snap [value] to [steps] equal steps in [min, max]. */
    fun snapStepped(value: Float, min: Float, max: Float, steps: Int): Float {
        if (steps <= 0) return value.coerceIn(min, max)
        val stepSize = (max - min) / steps
        val snapped = min + Math.round((value - min) / stepSize) * stepSize
        return snapped.coerceIn(min, max)
    }

    fun visibleRowCount(viewportPx: Float, rowPx: Float): Int {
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

    fun clampButtonScale(scale: Float): Float =
        scale.coerceIn(BUTTON_SCALE_MIN, BUTTON_SCALE_MAX)

    fun buttonSize(baseDp: Float, scale: Float): Float =
        baseDp * clampButtonScale(scale)

    // Custom button layout: offsets (dp) from default positions.
    // Indices: 0 jump 1 dig 2 place 3 down 4 craft 5 bag 6 fly 7 pause
    //          8 joystick 9 hotbar
    const val LAYOUT_COUNT = 10
    val LAYOUT_NAMES = listOf(
        "跳", "挖", "放", "降", "合成", "背包", "飞行", "暂停", "摇杆", "快捷栏"
    )

    fun defaultLayout(): FloatArray = FloatArray(LAYOUT_COUNT * 2)

    fun encodeLayout(layout: FloatArray): String =
        layout.joinToString(",") { it.toInt().toString() }

    fun decodeLayout(text: String?): FloatArray {
        val out = defaultLayout()
        if (text.isNullOrBlank()) return out
        val parts = text.split(",")
        for (i in out.indices) {
            out[i] = parts.getOrNull(i)?.toFloatOrNull() ?: 0f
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
    fun clampOffset(
        rect: FloatArray, dx: Float, dy: Float,
        widthDp: Float, heightDp: Float, margin: Float = 4f
    ): FloatArray {
        val x = (rect[0] + dx).coerceIn(margin, maxOf(margin, widthDp - margin - rect[2]))
        val y = (rect[1] + dy).coerceIn(margin, maxOf(margin, heightDp - margin - rect[3]))
        return floatArrayOf(x - rect[0], y - rect[1])
    }

    /** Hotbar alpha: full while touched, fades after idle time. */
    fun idleAlpha(idleSeconds: Float): Float {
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
        if (heldRole !in HOLD_ROLES) return null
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
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return random()
        trimmed.toLongOrNull()?.let { return it }
        return hashText(trimmed)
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

    fun encode(keys: Collection<Long>): String {
        val sb = StringBuilder()
        var count = 0
        for (k in keys) {
            if (count >= MAX_ENTRIES) break
            if (count > 0) sb.append(';')
            sb.append((k shr 32).toInt()).append(',')
                .append(k.toInt())
            count++
        }
        return sb.toString()
    }

    fun decode(text: String?): HashSet<Long> {
        val out = HashSet<Long>()
        if (text.isNullOrEmpty()) return out
        for (part in text.split(';')) {
            if (out.size >= MAX_ENTRIES) break
            val comma = part.indexOf(',')
            if (comma <= 0) continue
            val cx = part.substring(0, comma).toIntOrNull() ?: continue
            val cz = part.substring(comma + 1).toIntOrNull() ?: continue
            if (cx !in -1000000..1000000 ||
                cz !in -1000000..1000000
            ) {
                continue
            }
            out.add(key(cx, cz))
        }
        return out
    }
}
