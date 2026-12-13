package com.tuxunworld.android

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Frame-rate / display-mode pure logic (unit tested). The activity applies
 * these decisions to the window and surface; the renderer paces frames.
 */
object Perf {
    /** Frame-rate cap choices in settings; 0 means unlimited. */
    val FPS_CAPS = listOf(60, 90, 120, 144, 0)

    fun fpsCapLabel(cap: Int): String = if (cap <= 0) "不限" else cap.toString()

    /** Next cap when the settings row is tapped. */
    fun nextFpsCap(cap: Int): Int {
        val idx = FPS_CAPS.indexOf(cap)
        return FPS_CAPS[(idx + 1).mod(FPS_CAPS.size)]
    }

    /** Render-resolution scale choices: performance / balanced / sharp. */
    val RENDER_SCALES = listOf(0.70f, 0.85f, 1.0f)
    val RENDER_SCALE_LABELS = listOf("性能 70%", "均衡 85%", "清晰 100%")

    fun nextRenderScaleIndex(index: Int): Int =
        (index + 1).mod(RENDER_SCALES.size)

    /** Surface pixel size for a view size at [scale], at least 1x1. */
    fun scaledSize(width: Int, height: Int, scale: Float): IntArray {
        val s = scale.coerceIn(0.5f, 1f)
        return intArrayOf(
            max(1, (width * s).roundToInt()),
            max(1, (height * s).roundToInt())
        )
    }

    /**
     * Pick the display mode with the highest refresh rate at the current
     * physical size; falls back to the highest refresh rate overall.
     * [modes] entries are (modeId, width, height, refreshRate).
     * Returns the modeId, or -1 when there are no modes.
     */
    fun pickHighRefreshMode(
        modes: List<IntArray>, rates: List<Float>,
        currentWidth: Int, currentHeight: Int
    ): Int {
        if (modes.isEmpty()) return -1
        var bestSameSize = -1
        var bestSameRate = 0f
        var bestAny = -1
        var bestAnyRate = 0f
        for (i in modes.indices) {
            val rate = rates.getOrElse(i) { 0f }
            if (rate > bestAnyRate) {
                bestAnyRate = rate
                bestAny = modes[i][0]
            }
            val sameSize = modes[i][1] == currentWidth && modes[i][2] == currentHeight
            if (sameSize && rate > bestSameRate) {
                bestSameRate = rate
                bestSameSize = modes[i][0]
            }
        }
        return if (bestSameSize >= 0) bestSameSize else bestAny
    }

    /** Highest refresh rate among [rates], or 60 when unknown. */
    fun maxRefreshRate(rates: List<Float>): Float =
        rates.maxOrNull()?.takeIf { it > 0f } ?: 60f

    /**
     * How long to sleep (ms) before drawing the next frame to honour
     * [capFps]. [elapsedMs] is time since the previous frame start.
     * Unlimited (cap <= 0) never sleeps; a slow frame never sleeps.
     */
    fun paceSleepMs(capFps: Int, elapsedMs: Float): Long {
        if (capFps <= 0) return 0L
        val targetMs = 1000f / capFps
        val remaining = targetMs - elapsedMs
        // Leave ~1ms of slack for vsync so pacing does not halve the rate.
        return if (remaining > 1.5f) (remaining - 1f).toLong() else 0L
    }

    /**
     * Simple sphere frustum test for a chunk: true when the chunk centre
     * is not clearly behind the camera. [forward] need not be normalised
     * but should be roughly unit length; [radius] is the chunk bound.
     */
    fun chunkVisible(
        camX: Float, camY: Float, camZ: Float,
        forwardX: Float, forwardY: Float, forwardZ: Float,
        centerX: Float, centerY: Float, centerZ: Float,
        radius: Float
    ): Boolean {
        val dx = centerX - camX
        val dy = centerY - camY
        val dz = centerZ - camZ
        val distSq = dx * dx + dy * dy + dz * dz
        if (distSq <= radius * radius) return true
        val dot = dx * forwardX + dy * forwardY + dz * forwardZ
        // Behind the camera by more than the bounding radius: culled.
        return dot > -radius
    }
}
