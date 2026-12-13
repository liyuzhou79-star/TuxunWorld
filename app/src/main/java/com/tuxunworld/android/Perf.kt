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

    /** Font size choices (v1.17.0): standard / large / extra large.
     *  Default is large: all game text went up one size. */
    val FONT_SCALES = listOf(1.0f, 1.15f, 1.3f)
    val FONT_SCALE_LABELS = listOf("标准", "大", "特大")
    const val DEFAULT_FONT_SCALE_INDEX = 1

    fun fontScale(index: Int): Float =
        FONT_SCALES[index.coerceIn(0, FONT_SCALES.size - 1)]

    fun nextFontScaleIndex(index: Int): Int =
        (index + 1).mod(FONT_SCALES.size)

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
     * Extract the six frustum planes from a column-major MVP matrix
     * (v1.16.0). [out] receives 24 floats: plane i is
     * (a, b, c, d) with a*x + b*y + c*z + d >= 0 inside.
     */
    fun frustumPlanes(mvp: FloatArray, out: FloatArray) {
        // Column-major storage: row r is
        // (mvp[r], mvp[4+r], mvp[8+r], mvp[12+r]). Each plane is
        // row3 +/- rowAxis (Gribb-Hartmann).
        val combos = arrayOf(
            intArrayOf(0, 1),   // left:   w + x
            intArrayOf(0, -1),  // right:  w - x
            intArrayOf(1, 1),   // bottom: w + y
            intArrayOf(1, -1),  // top:    w - y
            intArrayOf(2, 1),   // near:   w + z
            intArrayOf(2, -1)   // far:    w - z
        )
        for (i in combos.indices) {
            val axis = combos[i][0]
            val sign = combos[i][1].toFloat()
            var a = mvp[3] + sign * mvp[axis]
            var b = mvp[7] + sign * mvp[4 + axis]
            var c = mvp[11] + sign * mvp[8 + axis]
            var d = mvp[15] + sign * mvp[12 + axis]
            val len = kotlin.math.sqrt(a * a + b * b + c * c)
            if (len > 1e-9f) {
                a /= len; b /= len; c /= len; d /= len
            }
            out[i * 4] = a
            out[i * 4 + 1] = b
            out[i * 4 + 2] = c
            out[i * 4 + 3] = d
        }
    }

    /**
     * True when an axis-aligned box intersects the frustum: for each
     * plane, the corner farthest along the plane normal must be
     * inside (p-vertex test). Exact enough to cull whole chunks
     * behind or beside the camera (v1.16.0).
     */
    fun aabbVisible(
        planes: FloatArray,
        minX: Float, minY: Float, minZ: Float,
        maxX: Float, maxY: Float, maxZ: Float
    ): Boolean {
        for (i in 0 until 6) {
            val a = planes[i * 4]
            val b = planes[i * 4 + 1]
            val c = planes[i * 4 + 2]
            val d = planes[i * 4 + 3]
            val x = if (a >= 0f) maxX else minX
            val y = if (b >= 0f) maxY else minY
            val z = if (c >= 0f) maxZ else minZ
            if (a * x + b * y + c * z + d < 0f) return false
        }
        return true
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
