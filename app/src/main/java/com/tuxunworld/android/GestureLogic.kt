package com.tuxunworld.android

import kotlin.math.abs

/**
 * Slider-vs-scroll gesture arbitration (v1.16.0), pure logic shared by
 * the fallback settings page and mirrored in cpp/panel_gesture.h for
 * the native panel: a touch starting on a slider does not change the
 * value until its direction is known. Horizontal-dominant movement
 * drags the slider; vertical-dominant movement scrolls the page and
 * leaves the value untouched; a tap (no real movement) still sets it.
 */
object GestureLogic {
    enum class Intent { UNDECIDED, SLIDER, SCROLL }

    /** Horizontal must beat vertical by this factor to own the touch. */
    const val HORIZONTAL_RATIO = 1.4f

    fun decide(dx: Float, dy: Float, slopPx: Float): Intent {
        val ax = abs(dx)
        val ay = abs(dy)
        if (ax <= slopPx && ay <= slopPx) return Intent.UNDECIDED
        return if (ax > ay * HORIZONTAL_RATIO) {
            Intent.SLIDER
        } else {
            Intent.SCROLL
        }
    }
}

/**
 * Digging crack feedback (v1.16.0): crack segments in face-local
 * 0..1 coordinates, growing with dig progress. Only the target block
 * shows them; the chunk around it never flashes.
 */
object DigCracks {
    // Deterministic crack polylines radiating from the face centre,
    // each entry is (x1, y1, x2, y2); later entries appear later.
    private val SEGMENTS = arrayOf(
        floatArrayOf(0.50f, 0.50f, 0.38f, 0.34f),
        floatArrayOf(0.50f, 0.50f, 0.64f, 0.38f),
        floatArrayOf(0.50f, 0.50f, 0.42f, 0.66f),
        floatArrayOf(0.50f, 0.50f, 0.66f, 0.62f),
        floatArrayOf(0.38f, 0.34f, 0.24f, 0.26f),
        floatArrayOf(0.64f, 0.38f, 0.80f, 0.30f),
        floatArrayOf(0.42f, 0.66f, 0.28f, 0.80f),
        floatArrayOf(0.66f, 0.62f, 0.82f, 0.76f),
        floatArrayOf(0.38f, 0.34f, 0.34f, 0.16f),
        floatArrayOf(0.64f, 0.38f, 0.74f, 0.52f),
        floatArrayOf(0.42f, 0.66f, 0.54f, 0.82f),
        floatArrayOf(0.50f, 0.50f, 0.52f, 0.30f)
    )

    /** How many crack segments show at [progress] 0..1. */
    fun segmentCount(progress: Float): Int {
        if (progress <= 0.04f) return 0
        val n = (progress * SEGMENTS.size).toInt() + 1
        return n.coerceIn(1, SEGMENTS.size)
    }

    /** Segment [index] as (x1, y1, x2, y2) in face-local space. */
    fun segment(index: Int): FloatArray = SEGMENTS[index]
}
