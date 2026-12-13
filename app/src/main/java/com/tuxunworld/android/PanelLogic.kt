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

    /** Hotbar alpha: full while touched, fades after idle time. */
    fun idleAlpha(idleSeconds: Float): Float {
        if (idleSeconds <= IDLE_FADE_START_SECONDS) return 1f
        val t = (idleSeconds - IDLE_FADE_START_SECONDS).coerceIn(0f, 1f)
        return 1f - (1f - IDLE_ALPHA) * t
    }
}
