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

    inline fun decide(dx: Float, dy: Float, slopPx: Float): Intent {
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
    // v1.24.0: 24 segments in 10 stages so the crack web visibly
    // grows across the whole face in step with dig progress.
    @PublishedApi
    internal val SEGMENTS = arrayOf(
        floatArrayOf(0.50f, 0.50f, 0.40f, 0.36f),
        floatArrayOf(0.50f, 0.50f, 0.62f, 0.38f),
        floatArrayOf(0.50f, 0.50f, 0.43f, 0.64f),
        floatArrayOf(0.50f, 0.50f, 0.64f, 0.61f),
        floatArrayOf(0.40f, 0.36f, 0.27f, 0.27f),
        floatArrayOf(0.62f, 0.38f, 0.77f, 0.30f),
        floatArrayOf(0.43f, 0.64f, 0.31f, 0.77f),
        floatArrayOf(0.64f, 0.61f, 0.78f, 0.73f),
        floatArrayOf(0.27f, 0.27f, 0.16f, 0.18f),
        floatArrayOf(0.77f, 0.30f, 0.88f, 0.22f),
        floatArrayOf(0.31f, 0.77f, 0.20f, 0.87f),
        floatArrayOf(0.78f, 0.73f, 0.89f, 0.83f),
        floatArrayOf(0.40f, 0.36f, 0.36f, 0.18f),
        floatArrayOf(0.62f, 0.38f, 0.70f, 0.52f),
        floatArrayOf(0.43f, 0.64f, 0.52f, 0.80f),
        floatArrayOf(0.50f, 0.50f, 0.51f, 0.31f),
        floatArrayOf(0.36f, 0.18f, 0.30f, 0.07f),
        floatArrayOf(0.70f, 0.52f, 0.86f, 0.52f),
        floatArrayOf(0.52f, 0.80f, 0.56f, 0.94f),
        floatArrayOf(0.50f, 0.50f, 0.33f, 0.50f),
        floatArrayOf(0.33f, 0.50f, 0.15f, 0.46f),
        floatArrayOf(0.64f, 0.61f, 0.68f, 0.80f),
        floatArrayOf(0.51f, 0.31f, 0.60f, 0.14f),
        floatArrayOf(0.15f, 0.46f, 0.06f, 0.38f)
    )

    const val STAGES = 10

    /** Crack stage 0..9 for [progress] 0..1 (strictly monotonic). */
    inline fun stage(progress: Float): Int {
        if (progress <= 0f) return 0
        return (progress * STAGES).toInt().coerceIn(0, STAGES - 1)
    }

    /** How many crack segments show at [progress] 0..1. */
    inline fun segmentCount(progress: Float): Int {
        if (progress <= 0.02f) return 0
        val n = ((stage(progress) + 1) * SEGMENTS.size + STAGES - 1) / STAGES
        return n.coerceIn(1, SEGMENTS.size)
    }

    inline fun segmentTotal(): Int = SEGMENTS.size

    /** Segment [index] as (x1, y1, x2, y2) in face-local space. */
    inline fun segment(index: Int): FloatArray = SEGMENTS[index]
}
