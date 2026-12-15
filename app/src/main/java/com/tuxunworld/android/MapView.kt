package com.tuxunworld.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Fullscreen map: pinch / drag / button zoom, player + home +
 * village markers, explored land bright, and a tap-to-mark pin.
 *
 * ANR fix (v1.25.0): the base map is rendered on a background
 * thread into a bitmap cache covering 1.6x the visible span;
 * the UI thread only blits that bitmap with pan/zoom offset, so
 * dragging never re-samples terrain. Re-renders are debounced,
 * sample cells have an 8px floor (bounded grid), and village
 * markers are capped/aggregated at huge spans.
 */
/**
 * Map marker visibility (v5.6.0, pure): buildings
 * show whenever their legend filter is on and the
 * span is within [BUILDING_HIDE_SPAN]. The old
 * triple hiding -- mansion only within 256 blocks
 * or explored, everything hidden past 4096 span,
 * and stride-skipped region scans -- made mansions
 * effectively unfindable on the map.
 */
object MapMarkers {
    const val MANSION_NEAR_BLOCKS = 256.0
    const val MANSION_EXPLORED_CHUNK_RADIUS = 3
    const val VILLAGE_COLOR = 0xFFFFC44A.toInt()
    const val MANSION_COLOR = 0xFFB48AE8.toInt()
    const val WATCHTOWER_COLOR = 0xFFE63A3A.toInt()
    /** Buildings hide beyond this east-west span. */
    const val BUILDING_HIDE_SPAN = 30000f

    fun buildingsVisible(spanBlocks: Float): Boolean =
        spanBlocks <= BUILDING_HIDE_SPAN

    /** Solid dot radius dp, clamped across zoom. */
    fun dotRadiusDp(scale: Float, big: Boolean): Float {
        val base = 3.2f + scale * 5f
        return (if (big) base * 1.35f else base)
            .coerceIn(3.5f, if (big) 9f else 7f)
    }

    /** Building filter table: new buildings join here. */
    val BUILDINGS: List<Triple<String, Int, Int>> = listOf(
        Triple("村庄", VILLAGE_COLOR, 0),
        Triple("林间大宅", MANSION_COLOR, 1),
        Triple("瞭望塔", WATCHTOWER_COLOR, 2)
    )

    fun mansionVisible(
        filterOn: Boolean, generatorVersion: Int,
        isDimension: Boolean, distance: Double,
        exploredNearCentre: Boolean
    ): Boolean = filterOn && !isDimension &&
        generatorVersion >= 14

    fun villageVisible(
        filterOn: Boolean, isDimension: Boolean
    ): Boolean = filterOn && !isDimension
}

class MapView(context: Context, private val state: GameState) :
    View(context) {

    // Double centre (v1.81.0 far coordinates): Float
    // snapped to whole blocks at 10M, so dragging and
    // pinch zoom jumped a block at a time.
    var centerX = state.pxD
    var centerZ = state.pzD
    var scale = 0.55f
        private set

    /** Called after the persistent marker changes (save hook). */
    var onMarkerChanged: (() -> Unit)? = null

    /**
     * Creative teleport request (v1.73.0): the activity shows
     * the confirmation dialog and performs the move.
     */
    var onTeleportRequest: ((Int, Int) -> Unit)? = null

    private val paint = Paint().apply { style = Paint.Style.FILL }
    private val bitmapPaint = Paint().apply { isFilterBitmap = true }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
        setShadowLayer(3f, 0f, 1f, Color.BLACK)
    }
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downMs = 0L
    private var dragging = false
    // Active drag pointer + scale state (v1.73.0): the drag
    // baseline always belongs to a finger still on screen,
    // so lifting one pinch finger never jumps the map.
    private var activePointerId = -1
    private var scaling = false
    private var scaleEndedMs = 0L

    // Bitmap cache: world rect [cacheX0,cacheZ0] + cell size.
    @Volatile private var cacheBitmap: Bitmap? = null
    @Volatile private var cacheX0 = 0
    @Volatile private var cacheZ0 = 0
    @Volatile private var cacheCell = 1
    @Volatile private var cacheScale = 0f
    @Volatile private var cacheGrid: MapEngine.Grid? = null
    private var renderGeneration = 0
    // Building markers (v5.6.0): scanned on a
    // background thread for the current viewport
    // (every region, no stride skip) and cached;
    // onDraw only paints the cached dots, so
    // opening/panning the map never spikes a frame
    // scanning tens of thousands of regions.
    @Volatile private var villageMarkers: List<IntArray> =
        emptyList()
    @Volatile private var mansionMarkers: List<IntArray> =
        emptyList()
    @Volatile private var towerMarkers: List<IntArray> =
        emptyList()
    @Volatile private var markerKey = ""
    @Volatile private var markerScanning = false
    private val markerExecutor =
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "map-markers").apply { isDaemon = true }
        }
    // Parallel row sampling (v6.4.0): terrain decisions
    // are pure functions, so four row bands sample at
    // once and the refill lands roughly 4x sooner.
    private val renderExecutor =
        Executors.newFixedThreadPool(4) { r ->
            Thread(r, "map-render").apply { isDaemon = true }
        }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRender: Runnable? = null

    private val scaler = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(
                d: ScaleGestureDetector
            ): Boolean {
                scaling = true
                dragging = false
                return true
            }

            override fun onScale(d: ScaleGestureDetector): Boolean {
                // Anchor at the pinch focus (v1.73.0): the
                // world point under the fingers stays put.
                val old = scale
                val next = clampScale(old * d.scaleFactor)
                if (next != old && width > 0 && height > 0) {
                    val c = MapZoom.anchoredCenter(
                        centerX, centerZ, old, next,
                        d.focusX, d.focusY,
                        width.toFloat(), height.toFloat()
                    )
                    centerX = c[0]
                    centerZ = c[1]
                }
                setScale(next)
                return true
            }

            override fun onScaleEnd(d: ScaleGestureDetector) {
                scaling = false
                scaleEndedMs = System.currentTimeMillis()
                // v3.8.0: re-render only after the pinch
                // ends; swapping the bitmap mid-gesture
                // made the map jump under the fingers.
                scheduleRender()
            }
        }
    )

    fun setScale(value: Float) {
        // Span cap (v5.6.0): zoom out to about
        // 200k blocks across, whatever the screen
        // width; MIN_SCALE is the floor for narrow
        // screens.
        val minForWidth = if (width > 0) {
            width / MAX_SPAN_BLOCKS
        } else {
            MIN_SCALE
        }
        scale = value.coerceIn(
            maxOf(MIN_SCALE, minForWidth), MAX_SCALE
        )
        invalidate()
        if (!scaling) scheduleRender()
    }

    fun zoomBy(factor: Float) = setScale(scale * factor)

    fun centerOnPlayer() {
        centerX = state.pxD
        centerZ = state.pzD
        invalidate()
        scheduleRender()
    }

    override fun onDetachedFromWindow() {
        pendingRender?.let { mainHandler.removeCallbacks(it) }
        renderExecutor.shutdownNow()
        markerExecutor.shutdownNow()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaler.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastX = event.x; lastY = event.y
                downX = event.x; downY = event.y
                downMs = event.eventTime
                dragging = !scaling
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Second finger: pinch takes over, drag stops
                // so the two gestures never fight (v1.73.0).
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging && !scaling && event.pointerCount == 1 &&
                    event.getPointerId(0) == activePointerId &&
                    System.currentTimeMillis() - scaleEndedMs > 60
                ) {
                    centerX -= ((event.x - lastX) / scale).toDouble()
                    centerZ -= ((event.y - lastY) / scale).toDouble()
                    invalidate()
                    // v3.8.0: no render scheduling per move
                    // (it kept resetting the debounce and
                    // swapped bitmaps mid-drag); onDraw
                    // schedules only past the cache edge,
                    // and ACTION_UP schedules the refill.
                }
                if (event.pointerCount == 1) {
                    lastX = event.x; lastY = event.y
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // One pinch finger lifted: re-baseline the
                // drag on the remaining finger at its current
                // position so the next move does not jump.
                val upIndex = event.actionIndex
                val remaining = if (upIndex == 0) 1 else 0
                if (remaining < event.pointerCount) {
                    activePointerId = event.getPointerId(remaining)
                    lastX = event.getX(remaining)
                    lastY = event.getY(remaining)
                    downX = lastX; downY = lastY
                    downMs = event.eventTime
                }
                dragging = false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasDragging = dragging
                dragging = false
                if (wasDragging) scheduleRender()
                activePointerId = -1
                val moved = hypot(event.x - downX, event.y - downY)
                val quick = event.eventTime - downMs < 350
                if (event.actionMasked == MotionEvent.ACTION_UP &&
                    wasDragging && !scaling && quick &&
                    moved < 14f * density() &&
                    System.currentTimeMillis() - scaleEndedMs > 120
                ) {
                    handleTap(event.x, event.y)
                }
            }
        }
        return true
    }

    private inline fun density(): Float = resources.displayMetrics.density

    private fun handleTap(x: Float, y: Float) {
        // Tap sets the pin directly (no popup text,
        // v6.11.0); creative also asks to teleport.
        val tx = floor(
            centerX + ((x - width / 2f) / scale).toDouble()
        ).toInt()
        val tz = floor(
            centerZ + ((y - height / 2f) / scale).toDouble()
        ).toInt()
        if (state.hasMapMarker &&
            abs(state.mapMarkerX - tx) < 1f &&
            abs(state.mapMarkerZ - tz) < 1f
        ) {
            state.hasMapMarker = false
        } else {
            state.hasMapMarker = true
            state.mapMarkerX = tx.toFloat()
            state.mapMarkerZ = tz.toFloat()
        }
        onMarkerChanged?.invoke()
        invalidate()
        if (MapTeleport.canTeleport(state.inventory.creative)) {
            onTeleportRequest?.invoke(tx, tz)
        }
    }

    // Screen conversion subtracts in Double first
    // (v1.81.0) so markers keep sub-block placement
    // at 10M instead of snapping to whole blocks.
    private inline fun screenX(worldX: Double): Float =
        width / 2f + ((worldX - centerX) * scale).toFloat()

    private inline fun screenY(worldZ: Double): Float =
        height / 2f + ((worldZ - centerZ) * scale).toFloat()

    private inline fun screenX(worldX: Float): Float =
        screenX(worldX.toDouble())

    private inline fun screenY(worldZ: Float): Float =
        screenY(worldZ.toDouble())

    /** Debounced background re-render of the base bitmap. */
    private fun scheduleRender() {
        pendingRender?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable { startRender() }
        pendingRender = task
        mainHandler.postDelayed(task, RENDER_DEBOUNCE_MS)
    }

    private fun startRender() {
        if (width == 0 || height == 0) return
        val cell = MapEngine.cellFor(
            scale, width, height, CACHE_MARGIN, 50000
        )
        // Skip if the cache already covers the view at
        // this cell size (highlight is an overlay now,
        // it never invalidates the base grid).
        val bmp = cacheBitmap
        if (bmp != null && cacheCell == cell) {
            val halfW = width / 2f / scale
            val halfH = height / 2f / scale
            val coverX1 = cacheX0 + bmp.width * cell
            val coverZ1 = cacheZ0 + bmp.height * cell
            if (centerX - halfW >= cacheX0 &&
                centerX + halfW <= coverX1 &&
                centerZ - halfH >= cacheZ0 &&
                centerZ + halfH <= coverZ1
            ) {
                bufferHits++
                return
            }
        }
        bufferRenders++
        val gen = ++renderGeneration
        val spanX = (width / scale * CACHE_MARGIN).toInt()
        val spanZ = (height / scale * CACHE_MARGIN).toInt()
        val x0 = floor(centerX - spanX / 2f).toInt()
        val z0 = floor(centerZ - spanZ / 2f).toInt()
        val cols = (spanX / cell).coerceIn(1, MAX_GRID)
        val rows = (spanZ / cell).coerceIn(1, MAX_GRID)
        val w = state.world
        val explored = synchronized(state.exploredChunks) {
            HashSet(state.exploredChunks)
        }
        val colors = IntArray(cols * rows)
        val biomeIds = ByteArray(cols * rows)
        val parentIds = ByteArray(cols * rows)
        val bands = 4
        val latch = java.util.concurrent.CountDownLatch(bands)
        for (band in 0 until bands) {
            renderExecutor.execute {
                // One pattern scratch per band thread:
                // shared scratch across threads was the
                // aliasing class of bug this project has
                // already paid for once.
                val scratch = IntArray(3)
                val rFrom = rows * band / bands
                val rTo = rows * (band + 1) / bands
                for (r in rFrom until rTo) {
                    if (gen != renderGeneration) break
                    val z = z0 + r * cell + cell / 2
                    for (c in 0 until cols) {
                        val x = x0 + c * cell + cell / 2
                        val sampled = MapEngine.sample(
                            w, x, z, cell, scratch
                        )
                        var color = sampled.color
                        val key =
                            (w.chunkXOf(x).toLong() shl 32) or
                                (w.chunkZOf(z).toLong() and
                                    0xFFFFFFFFL)
                        // Template maps show the whole
                        // place at once (v6.11.0): no
                        // unexplored dimming.
                        if (!w.isEarth && key !in explored) {
                            color = MapEngine.unexplored(color)
                        }
                        val i = r * cols + c
                        colors[i] = color
                        biomeIds[i] = sampled.display?.let {
                            (it.ordinal + 1).toByte()
                        } ?: MapEngine.SEA_ID
                        parentIds[i] = sampled.parent?.let {
                            (it.ordinal + 1).toByte()
                        } ?: MapEngine.SEA_ID
                    }
                }
                latch.countDown()
            }
        }
        renderExecutor.execute {
            latch.await()
            if (gen != renderGeneration) return@execute
            val grid = MapEngine.Grid(
                x0, z0, cell, cols, rows,
                colors, biomeIds, parentIds
            )
            val bitmap = Bitmap.createBitmap(
                colors, cols, rows, Bitmap.Config.ARGB_8888
            )
            mainHandler.post {
                if (gen == renderGeneration) {
                    cacheBitmap = bitmap
                    cacheGrid = grid
                    cacheX0 = x0; cacheZ0 = z0
                    cacheCell = cell; cacheScale = scale
                    invalidate()
                }
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = state.world
        paint.color = 0xFF0D1B26.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        if (width == 0 || height == 0) return
        val bmp = cacheBitmap
        if (bmp == null) {
            scheduleRender()
        } else {
            val dst = RectF(
                screenX(cacheX0.toDouble()),
                screenY(cacheZ0.toDouble()),
                screenX((cacheX0 + bmp.width * cacheCell).toDouble()),
                screenY((cacheZ0 + bmp.height * cacheCell).toDouble())
            )
            canvas.drawBitmap(
                bmp, Rect(0, 0, bmp.width, bmp.height), dst, bitmapPaint
            )
            // Pan/zoom beyond the cache triggers a debounced refill.
            if (dst.left > 0 || dst.top > 0 || dst.right < width ||
                dst.bottom < height || cacheCell != cellBlocks(scale)
            ) {
                scheduleRender()
            }
        }
        // No legend, labels or text on either map
        // (v6.11.0): pure colour blocks (template real
        // rendering / main-world biomes) plus the
        // player arrow, home dot and pin only.
        val homeX = if (state.hasRespawn) state.respawnX else w.spawnX()
        val homeZ = if (state.hasRespawn) state.respawnZ else w.spawnZ()
        drawMarker(canvas, homeX, homeZ, 0xFF7AE08A.toInt(), "")
        if (state.hasMapMarker) {
            drawPin(canvas, state.mapMarkerX, state.mapMarkerZ)
        }
        drawPlayerArrow(canvas)
    }

    private fun drawPlayerArrow(canvas: Canvas) {
        val px = screenX(state.pxD)
        val py = screenY(state.pzD)
        val s = sin(state.yaw)
        val c = cos(state.yaw)
        fun ax(lx: Float, ly: Float) = px + lx * c + ly * s
        fun ay(lx: Float, ly: Float) = py + lx * s - ly * c
        val d = density()
        val path = Path()
        path.moveTo(ax(0f, 14f * d), ay(0f, 14f * d))
        path.lineTo(ax(-9f * d, -10f * d), ay(-9f * d, -10f * d))
        path.lineTo(px, py)
        path.lineTo(ax(9f * d, -10f * d), ay(9f * d, -10f * d))
        path.close()
        paint.color = Color.WHITE
        canvas.drawPath(path, paint)
    }

    private fun drawPin(canvas: Canvas, worldX: Float, worldZ: Float) {
        val x = screenX(worldX)
        val y = screenY(worldZ)
        val d = density()
        paint.color = 0xFFE63A3A.toInt()
        val path = Path()
        path.moveTo(x, y)
        path.lineTo(x - 8f * d, y - 18f * d)
        path.lineTo(x + 8f * d, y - 18f * d)
        path.close()
        canvas.drawPath(path, paint)
        canvas.drawCircle(x, y - 20f * d, 8f * d, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(x, y - 20f * d, 3.5f * d, paint)
    }

    private fun drawMarker(
        canvas: Canvas, worldX: Float, worldZ: Float,
        color: Int, label: String
    ) {
        val x = screenX(worldX)
        val y = screenY(worldZ)
        if (x < -40f || y < -40f || x > width + 40f ||
            y > height + 40f
        ) {
            return
        }
        paint.color = color
        canvas.drawCircle(
            x, y,
            MapMarkers.dotRadiusDp(scale, false) * density(),
            paint
        )
    }

    private var bufferHits = 0
    private var bufferRenders = 0

    companion object {
        const val MIN_SCALE = 0.0054f
        const val MAX_SPAN_BLOCKS = 200000f
        const val MAX_SCALE = 3.2f
        const val RENDER_DEBOUNCE_MS = 90L
        const val CACHE_MARGIN = 1.8f
        const val MAX_GRID = 512
        const val MAX_VILLAGE_MARKERS = 160

        inline fun clampScale(value: Float): Float =
            value.coerceIn(MIN_SCALE, MAX_SCALE)

        /**
         * Cell blocks for a scale: 5px floor (v1.73.0, finer
         * detail) keeps the sample grid bounded even at a
         * 4127-block span (ANR fix, unit-tested). A 3px
         * floor was tried in v1.74.0 and reverted: the
         * sample grid at mid zoom exceeded the bounded
         * budget the ANR fix relies on.
         */
        inline fun cellBlocks(scale: Float): Int {
            var cell = 1
            while (cell * scale < 4f && cell < 512) cell *= 2
            return cell
        }

        /** Sample cells across a width at [scale] (bounded). */
        inline fun gridCells(widthPx: Int, scale: Float): Int =
            (widthPx / (cellBlocks(scale) * scale)).toInt() + 2

        inline fun spanBlocks(widthPx: Int, scale: Float): Int =
            if (scale <= 0f) 0 else (widthPx / scale).toInt()

        inline fun isFiniteSpan(widthPx: Int, scale: Float): Boolean =
            abs(spanBlocks(widthPx, scale)) > 0

        /** Terrain/biome display name (shared RegionLabel). */
        inline fun biomeName(
            biome: Survival.Biome, height: Int,
            seaLevel: Int = World.SEA
        ): String =
            RegionLabel.name(biome, height, seaLevel)
    }
}
