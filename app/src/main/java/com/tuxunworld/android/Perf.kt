package com.tuxunworld.android

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Frame-rate / display-mode pure logic (unit tested). The activity applies
 * these decisions to the window and surface; the renderer paces frames.
 */
object Perf {
    // Static unit-circle tables (v1.33.0): the rainbow arc and
    // horizon disc recomputed cos/sin for fixed segment angles
    // every frame (~784 + ~160 trig calls). Built with the exact
    // formulas the draw code used, so vertices are unchanged.
    val RAINBOW_COS = FloatArray(29) { seg ->
        val t = seg.toFloat() / 28f
        kotlin.math.cos((0.08f + t * 0.84f) * Math.PI.toFloat())
    }
    val RAINBOW_SIN = FloatArray(29) { seg ->
        val t = seg.toFloat() / 28f
        kotlin.math.sin((0.08f + t * 0.84f) * Math.PI.toFloat())
    }
    val HORIZON_COS = FloatArray(41) { seg ->
        kotlin.math.cos(seg * Math.PI.toFloat() * 2f / 40f)
    }
    val HORIZON_SIN = FloatArray(41) { seg ->
        kotlin.math.sin(seg * Math.PI.toFloat() * 2f / 40f)
    }
    /**
     * Drop-shadow ground cache verdict (v6.127.0):
     * the ground under a drop only changes when the
     * drop crosses a cell, falls across a block, or
     * the block under it is dug away. Same cell and
     * start height with a fresh cache (< 0.25s of
     * drop age) reuses the scanned ground instead of
     * paying up to nine world lookups per drop per
     * frame; anything else rescans.
     */
    /**
     * Finite clamp (v6.129.0): Float.coerceIn returns
     * NaN verbatim (both comparisons are false), so a
     * corrupt save / preference / peer field holding
     * NaN used to flow straight into earth scale,
     * abstract-terrain odds, sensitivity, volume and
     * joystick settings and never self-heal. Non-finite
     * values fall back, finite ones clamp as before.
     */
    inline fun finiteClamp(
        value: Float, fallback: Float,
        min: Float, max: Float
    ): Float =
        (if (value.isFinite()) value else fallback)
            .coerceIn(min, max)

    /**
     * Resting-drop sleep verdict (v6.130.0): a drop
     * that landed (vy == 0) with near-zero horizontal
     * speed used to pay gravity integration plus a
     * world lookup every frame forever. While resting
     * and the last ground check is fresh (< 0.25s of
     * drop age) the tick skips both; the periodic
     * recheck means digging the block away still
     * drops it within a quarter second. Magnet,
     * pickup and despawn checks stay per-frame.
     */
    inline fun dropResting(
        vx: Float, vy: Float, vz: Float,
        age: Float, restCheckedAge: Float
    ): Boolean =
        vy == 0f &&
            vx * vx + vz * vz < 0.0001f &&
            age - restCheckedAge < 0.25f

    /**
     * O(1) removal for unordered lists (v6.136.0):
     * iterator remove shifts every later element, so
     * a burst of dying particles paid O(n^2) moves on
     * the GL thread. The last element fills the hole;
     * order is meaningless for point clouds.
     */
    fun <T> swapRemove(list: MutableList<T>, index: Int) {
        val last = list.size - 1
        if (index != last) list[index] = list[last]
        list.removeAt(last)
    }

    inline fun dropShadowStale(
        cellX: Int, cellZ: Int, startY: Int,
        cachedX: Int, cachedZ: Int, cachedY: Int,
        age: Float, cachedAge: Float
    ): Boolean =
        cellX != cachedX || cellZ != cachedZ ||
            startY != cachedY ||
            age - cachedAge >= 0.25f

    // Drop shadow disc (v1.39.0): 12 fixed segment angles were
    // 24 trig calls per drop per frame (up to 256 drops).
    val SHADOW_COS = FloatArray(13) { seg ->
        kotlin.math.cos(seg * Math.PI.toFloat() * 2f / 12f)
    }
    val SHADOW_SIN = FloatArray(13) { seg ->
        kotlin.math.sin(seg * Math.PI.toFloat() * 2f / 12f)
    }

    // Static neighbour direction tables (v6.161.0):
    // neighbourMasks / pullMeshWaitNeighbours built
    // fresh dxs/dzs arrays per call and
    // markMeshedNeighboursDirty a fresh offsets
    // array, up to 13 small allocations per chunk
    // install on the GL thread, exactly on loading
    // frames. Order is load-bearing: DX/DZ are
    // W/E/N/S (mask bit per side), the flat offsets
    // are E/W/S/N pairs (border-hash neighbour
    // index). Values unchanged, allocation gone.
    val NEIGHBOUR_DX = intArrayOf(-1, 1, 0, 0)
    val NEIGHBOUR_DZ = intArrayOf(0, 0, -1, 1)
    val MESHED_NEIGHBOUR_OFFSETS =
        intArrayOf(1, 0, -1, 0, 0, 1, 0, -1)

    @PublishedApi internal val FRUSTUM_AXES = intArrayOf(0, 0, 1, 1, 2, 2)
    @PublishedApi internal val FRUSTUM_SIGNS = floatArrayOf(1f, -1f, 1f, -1f, 1f, -1f)

    /** Frame-rate cap choices in settings; 0 means unlimited. */
    val FPS_CAPS = listOf(60, 90, 120, 144, 0)

    inline fun fpsCapLabel(cap: Int): String = if (cap <= 0) "不限" else cap.toString()

    // Direct cap check (v6.364.0): fixed five tiers,
    // no list scan or boxing.
    inline fun isFpsCap(cap: Int): Boolean =
        cap == 60 || cap == 90 || cap == 120 ||
            cap == 144 || cap == 0

    /** Next cap when the settings row is tapped. */
    inline fun nextFpsCap(cap: Int): Int = when (cap) {
        60 -> 90
        90 -> 120
        120 -> 144
        144 -> 0
        else -> 60
    }

    /** Render-resolution scale choices: performance / balanced / sharp. */
    val RENDER_SCALES = listOf(0.70f, 0.85f, 1.0f)
    val RENDER_SCALE_LABELS = listOf("性能 70%", "均衡 85%", "清晰 100%")

    /** Font size choices (v1.17.0): standard / large / extra large.
     *  Default is large: all game text went up one size. */
    val FONT_SCALES = listOf(1.0f, 1.15f, 1.3f)
    val FONT_SCALE_LABELS = listOf("标准", "大", "特大")
    const val DEFAULT_FONT_SCALE_INDEX = 1

    inline fun fontScale(index: Int): Float =
        FONT_SCALES[index.coerceIn(0, FONT_SCALES.size - 1)]

    inline fun nextFontScaleIndex(index: Int): Int =
        (index + 1).mod(FONT_SCALES.size)

    inline fun nextRenderScaleIndex(index: Int): Int =
        (index + 1).mod(RENDER_SCALES.size)

    /** Anti-aliasing choices (v1.24.0): off / 2x / 4x MSAA samples.
     *  Default is the balanced 2x; the setting notes the cost. */
    val MSAA_SAMPLES = listOf(0, 2, 4)
    val MSAA_LABELS = listOf("关（最省电）", "2x（均衡）", "4x（最清晰·吃性能）")
    const val DEFAULT_MSAA_INDEX = 1

    inline fun msaaSamples(index: Int): Int =
        MSAA_SAMPLES[index.coerceIn(0, MSAA_SAMPLES.size - 1)]

    // ---- lighting quality (v4.0.0): off / basic / fine --------
    // Basic (default) = dual-channel light propagation + smooth
    // lighting + AO + day/night colour, baked at mesh time.
    // Fine adds sun shadow map (PCF), water reflection/caustics
    // and atmosphere fog in the shader, at real GPU cost. Off
    // keeps the old face shading for the highest frame rate.
    val LIGHTING_LABELS = arrayOf(
        "关（帧率最高）", "基础（推荐）", "精美（吃性能）"
    )
    const val DEFAULT_LIGHTING_INDEX = 1
    val LIGHTING_AO = floatArrayOf(0f, 0.55f, 0.8f)

    inline fun lightingAo(index: Int): Float =
        LIGHTING_AO[index.coerceIn(0, LIGHTING_AO.size - 1)]

    // ---- brightness / exposure (v1.25.0 calibration) ------------
    // Midday was reading dark and cold; default tier lifts
    // exposure and warms neutrally (not a warm filter).
    val BRIGHTNESS_LABELS = arrayOf("标准", "明亮（推荐）", "更亮")
    const val DEFAULT_BRIGHTNESS_INDEX = 1
    val BRIGHTNESS_FACTORS = floatArrayOf(1.0f, 1.12f, 1.24f)

    inline fun brightnessFactor(index: Int): Float =
        BRIGHTNESS_FACTORS[index.coerceIn(0, BRIGHTNESS_FACTORS.size - 1)]

    inline fun nextBrightnessIndex(index: Int): Int =
        (index + 1).mod(BRIGHTNESS_LABELS.size)

    // Creative dig speed (v1.25.0): normal rhythm by default so a
    // tap cannot chain-break blocks; instant is opt-in.
    val DIG_SPEED_LABELS = arrayOf("正常频率（推荐）", "毫秒级秒挖")
    const val DEFAULT_DIG_SPEED_INDEX = 0

    inline fun nextDigSpeedIndex(index: Int): Int =
        (index + 1).mod(DIG_SPEED_LABELS.size)

    /** Seconds to break any creative block (bedrock excluded). */
    inline fun creativeDigSeconds(index: Int): Float =
        if (index == 1) 0.03f else 0.28f

    /** Pause before the next block can start breaking. */
    inline fun digCooldownSeconds(index: Int, creative: Boolean): Float =
        when {
            !creative -> 0.12f
            index == 1 -> 0.05f
            else -> 0.22f
        }

    inline fun nextLightingIndex(index: Int): Int =
        (index + 1).mod(LIGHTING_LABELS.size)

    inline fun nextMsaaIndex(index: Int): Int =
        (index + 1).mod(MSAA_SAMPLES.size)

    /** Surface pixel size for a view size at [scale], at least 1x1. */
    inline fun scaledSize(width: Int, height: Int, scale: Float): IntArray {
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
        // Mode scan hoist (v6.280.0): count
        // once, no indices range.
        val modeCount = modes.size
        var i = -1
        while (++i < modeCount) {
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
    inline fun maxRefreshRate(rates: List<Float>): Float =
        rates.maxOrNull()?.takeIf { it > 0f } ?: 60f

    /**
     * How long to sleep (ms) before drawing the next frame to honour
     * [capFps]. [elapsedMs] is time since the previous frame start.
     * Unlimited (cap <= 0) never sleeps; a slow frame never sleeps.
     */
    inline fun paceSleepMs(capFps: Int, elapsedMs: Float): Long {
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
    inline fun frustumPlanes(mvp: FloatArray, out: FloatArray) {
        // Column-major storage: row r is
        // (mvp[r], mvp[4+r], mvp[8+r], mvp[12+r]). Each plane is
        // row3 +/- rowAxis (Gribb-Hartmann).
        // Static table (v1.22.0): this ran every frame and built
        // seven arrays per call.
        for (i in 0 until 6) {
            val axis = FRUSTUM_AXES[i]
            val sign = FRUSTUM_SIGNS[i]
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
    inline fun aabbVisible(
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
     * Per-plane x/z terms of the [aabbVisible] test for one
     * chunk column (v1.66.0): every height band of a mesh
     * shares the same x/z footprint, yet the band test
     * recomputed a*x and c*z (and re-picked the far corner)
     * for all six planes of every band. [out] receives 12
     * floats: per plane the a*x and c*z products with x/z
     * chosen exactly as [aabbVisible] chooses them.
     */
    inline fun frustumColumnTerms(
        planes: FloatArray,
        minX: Float, minZ: Float,
        maxX: Float, maxZ: Float,
        out: FloatArray
    ) {
        for (i in 0 until 6) {
            val a = planes[i * 4]
            val c = planes[i * 4 + 2]
            out[i * 2] = a * if (a >= 0f) maxX else minX
            out[i * 2 + 1] = c * if (c >= 0f) maxZ else minZ
        }
    }

    /**
     * [aabbVisible] for one height slice of a column whose
     * x/z terms [frustumColumnTerms] already computed
     * (v1.66.0). The sum keeps the original association
     * ((a*x + b*y) + c*z) + d with the same products, so
     * the verdict is bit-identical for every box.
     */
    inline fun aabbColumnVisible(
        planes: FloatArray,
        terms: FloatArray,
        minY: Float, maxY: Float
    ): Boolean {
        for (i in 0 until 6) {
            val b = planes[i * 4 + 1]
            val y = if (b >= 0f) maxY else minY
            if (terms[i * 2] + b * y + terms[i * 2 + 1] +
                planes[i * 4 + 3] < 0f
            ) {
                return false
            }
        }
        return true
    }

    /**
     * Near-corner (n-vertex) x/z terms (v1.83.0): the
     * counterpart of [frustumColumnTerms]. Where the
     * p-vertex terms answer "any part inside", these
     * answer "every part inside": if the near corner
     * of the whole column passes all six planes, every
     * height band of the column is inside too, so the
     * per-band AABB tests can be skipped. Synthetic
     * frustum model at radius 26: 276 of 475 visible
     * columns fully inside, band tests 1425 -> 597
     * per frame at 3 bands per column.
     */
    /**
     * Both column term sets in one plane pass
     * (v6.151.0): the draw loop ran
     * [frustumColumnTerms] and
     * [frustumColumnNearTerms] back to back over
     * the same six planes for every visible mesh
     * every frame, re-reading a/c and re-picking
     * corners. One pass writes the identical
     * products to both arrays, bit for bit.
     */
    inline fun frustumColumnBothTerms(
        planes: FloatArray,
        minX: Float, minZ: Float,
        maxX: Float, maxZ: Float,
        outP: FloatArray,
        outN: FloatArray
    ) {
        for (i in 0 until 6) {
            val a = planes[i * 4]
            val c = planes[i * 4 + 2]
            if (a >= 0f) {
                outP[i * 2] = a * maxX
                outN[i * 2] = a * minX
            } else {
                outP[i * 2] = a * minX
                outN[i * 2] = a * maxX
            }
            if (c >= 0f) {
                outP[i * 2 + 1] = c * maxZ
                outN[i * 2 + 1] = c * minZ
            } else {
                outP[i * 2 + 1] = c * minZ
                outN[i * 2 + 1] = c * maxZ
            }
        }
    }

    inline fun frustumColumnNearTerms(
        planes: FloatArray,
        minX: Float, minZ: Float,
        maxX: Float, maxZ: Float,
        out: FloatArray
    ) {
        for (i in 0 until 6) {
            val a = planes[i * 4]
            val c = planes[i * 4 + 2]
            out[i * 2] = a * if (a >= 0f) minX else maxX
            out[i * 2 + 1] = c * if (c >= 0f) minZ else maxZ
        }
    }

    /**
     * True when the whole height slice of a column is
     * inside every frustum plane (v1.83.0), using the
     * near terms from [frustumColumnNearTerms]. Fully
     * inside implies [aabbColumnVisible]; the converse
     * is false for columns crossing a plane, which
     * keep the per-band tests exactly as before.
     */
    inline fun aabbColumnFullyInside(
        planes: FloatArray,
        nearTerms: FloatArray,
        minY: Float, maxY: Float
    ): Boolean {
        for (i in 0 until 6) {
            val b = planes[i * 4 + 1]
            val y = if (b >= 0f) minY else maxY
            if (nearTerms[i * 2] + b * y +
                nearTerms[i * 2 + 1] +
                planes[i * 4 + 3] < 0f
            ) {
                return false
            }
        }
        return true
    }

    /**
     * Counting-bucket offsets for distance-ordered
     * band drawing (v1.83.0): visible bands used to
     * draw in hash-snapshot order, so opaque depth
     * rejection worked against random depth order
     * and translucent blending was simply wrong
     * order. Bands now bucket by chunk distance
     * (opaque near-to-far for early-z, translucent
     * far-to-near for blending) in O(n + buckets)
     * with reused scratch and no allocation. Fills
     * [out] (size buckets + 1) with start offsets;
     * distances clamp into the last bucket. The
     * scatter that consumes these offsets is stable:
     * equal-distance bands keep cull order.
     */
    inline fun bucketOffsets(
        dists: IntArray, count: Int,
        buckets: Int, out: IntArray
    ) {
        for (i in 0..buckets) out[i] = 0
        for (i in 0 until count) {
            val d = dists[i].coerceIn(0, buckets - 1)
            out[d + 1]++
        }
        for (i in 0 until buckets) out[i + 1] += out[i]
    }

    /**
     * Simple sphere frustum test for a chunk: true when the chunk centre
     * is not clearly behind the camera. [forward] need not be normalised
     * but should be roughly unit length; [radius] is the chunk bound.
     */
    /**
     * Which draw passes a visible band belongs to
     * (v1.80.0): bit 0 opaque, bit 1 translucent. The
     * cull loop used to append every visible band to
     * one list and both passes scanned all of it,
     * although translucent bands are the minority
     * (model: 1468 bands / 150 translucent scanned
     * 2936 entries a frame). Splitting at cull time
     * keeps each pass's order identical and scans
     * only its own bands.
     */
    inline fun bandPassMask(opaqueCount: Int, transCount: Int): Int =
        (if (opaqueCount > 0) 1 else 0) or
            (if (transCount > 0) 2 else 0)

    inline fun chunkVisible(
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

/**
 * Direct-mapped cache for minimap unloaded-cell estimate
 * colours (v1.54.0). The estimate is a pure function of
 * the world seed formula and the sample point, so a hit
 * returns exactly what recomputing would; a slot collision
 * simply recomputes and overwrites. Keys are the full
 * sample coordinates, never a hash alone. The owner
 * clears the cache when the world instance changes.
 * Colours are opaque ARGB ints, so [MISS] (0) can never
 * be a stored colour.
 */
class MinimapEstimateCache {
    @PublishedApi internal val keys = LongArray(SLOTS)
    @PublishedApi internal val occupied = BooleanArray(SLOTS)
    @PublishedApi internal val colors = IntArray(SLOTS)

    @PublishedApi internal inline fun slot(x: Int, z: Int): Int {
        var h = x * 73856093 xor (z * 83492791)
        h = h xor (h ushr 13)
        return h and (SLOTS - 1)
    }

    @PublishedApi internal inline fun key(x: Int, z: Int): Long =
        (x.toLong() shl 32) or (z.toLong() and 0xFFFFFFFFL)

    /** Cached colour for ([x], [z]), or [MISS]. */
    inline fun get(x: Int, z: Int): Int {
        val slot = slot(x, z)
        return if (occupied[slot] && keys[slot] == key(x, z)) {
            colors[slot]
        } else {
            MISS
        }
    }

    inline fun put(x: Int, z: Int, color: Int) {
        if (color == MISS) return
        val slot = slot(x, z)
        keys[slot] = key(x, z)
        occupied[slot] = true
        colors[slot] = color
    }

    inline fun clear() {
        occupied.fill(false)
    }

    companion object {
        const val MISS = 0
        const val SLOTS = 32768
    }
}
