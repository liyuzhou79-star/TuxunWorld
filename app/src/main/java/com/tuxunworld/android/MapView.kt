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


    fun mansionVisible(
        filterOn: Boolean, generatorVersion: Int,
        isDimension: Boolean, distance: Double,
        exploredNearCentre: Boolean
    ): Boolean = filterOn && !isDimension &&
        generatorVersion >= 14

    fun villageVisible(
        filterOn: Boolean, isDimension: Boolean
    ): Boolean = filterOn && !isDimension

    /**
     * Region scan stride for a viewport (v6.139.0):
     * village regions are 160 blocks, so a 30000-block
     * span touches ~190x190 regions; scanning every
     * one is wasteful and the old 20000-region cap
     * returned an empty list (villages vanished when
     * zoomed out, unlike mansions/towers). Stride
     * grows so at most ~3600 regions are scanned,
     * spread evenly over the whole viewport.
     */
    fun scanStride(spanBlocks: Float, region: Int): Int {
        val across = (spanBlocks / region).toInt() + 3
        var stride = 1
        while ((across / stride) * (across / stride) > 3600) {
            stride++
        }
        return stride
    }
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
    // Map draw scratch (v6.176.0): reused every frame,
    // coordinates identical, zero per-frame allocation.
    // Button and panel keep separate rects because one
    // frame reads both in sequence.
    private val dstScratch = RectF()
    private val srcScratch = Rect()
    private val legendButtonScratch = RectF()
    private val legendPanelScratch = RectF()
    private val arrowPath = Path()
    private val pinPath = Path()
    // No bilinear filtering (v6.141.0): map
    // pixels stay sharp, boundaries never blur.
    private val bitmapPaint = Paint().apply {
        isFilterBitmap = false
    }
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
    // Scalar keys (v6.432.0): no per-frame key strings.
    @Volatile private var markerKeySet = false
    @Volatile private var markerKeyX = 0
    @Volatile private var markerKeyZ = 0
    @Volatile private var markerKeySpan = 0
    @Volatile private var markerScanning = false
    private var markerExecutor =
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "map-markers").apply { isDaemon = true }
        }
    // Parallel row sampling (v6.4.0): terrain decisions
    // are pure functions, so four row bands sample at
    // once and the refill lands roughly 4x sooner.
    private var renderExecutor =
        Executors.newFixedThreadPool(4) { r ->
            Thread(r, "map-render").apply { isDaemon = true }
        }

    // Executors die on detach; a re-attached map must
    // revive them or every tile request is rejected
    // and the Earth map stays blank (v6.512.0).
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (renderExecutor.isShutdown) {
            renderExecutor =
                Executors.newFixedThreadPool(4) { r ->
                    Thread(r, "map-render").apply {
                        isDaemon = true
                    }
                }
        }
        if (markerExecutor.isShutdown) {
            markerExecutor =
                Executors.newSingleThreadExecutor { r ->
                    Thread(r, "map-markers").apply {
                        isDaemon = true
                    }
                }
        }
        invalidate()
    }

    // Main-world legend/distribution (v6.85.0):
    // restored after v6.11.0 removed it from both
    // maps. Default closed; template maps never
    // draw it (no legend/labels/text there).
    private var legendOpen = false
    private var highlightBiome: Survival.Biome? = null
    private var highlightSea = false
    private var legendScroll = 0f
    private var showVillages = true
    private var showMansions = true
    private var showTowers = true
    private var legendRowsCache: List<MapLegend.Row> =
        emptyList()
    private var legendKeySet = false
    private var legendKeyGrid = 0
    private var legendKeyX = 0
    private var legendKeyZ = 0
    private var legendKeyScale = 0
    private var highlightBitmap: Bitmap? = null
    private var highlightKeySet = false
    private var highlightKeyGrid = 0
    private var highlightKeyBiome = -1
    private var highlightKeySea = false
    // Earth tile pyramid (v6.508.0): rendered tiles
    // LRU + in-flight set; only Earth 1:1 uses them.
    private val earthTileCache =
        EarthTiles.TileCache<Bitmap>()
    private val earthTilesInFlight =
        java.util.Collections.synchronizedSet(
            HashSet<Long>()
        )
    // Synchronous coarse tiles (64px) so first paint
    // always has land/sea while full tiles render
    // behind them (v6.512.0 blank-map root fix).
    private val earthCoarseCache =
        EarthTiles.TileCache<Bitmap>(128)
    @Volatile private var earthLevelNow = Int.MIN_VALUE
    private val earthTileFailures =
        java.util.Collections.synchronizedMap(
            HashMap<Long, Int>()
        )
    private var skeletonBitmap: Bitmap? = null
    private var skeletonKey = Long.MIN_VALUE
    private var skeletonCx = 0.0
    private var skeletonCz = 0.0
    private var skeletonScale = 0f
    private var earthLabelsCache: List<Earth1to1.Place> =
        emptyList()
    private var earthLabelsKey = Long.MIN_VALUE
    private var earthLabelsPlaces: List<Earth1to1.Place>? =
        null
    private val borderPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        isAntiAlias = true
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val borderPath = Path()
    private val labelStrokePaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        isAntiAlias = true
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
                val next = (old * d.scaleFactor).coerceIn(
                        if (state.world.isEarth1to1 && width > 0) {
                            width / EARTH_MAX_SPAN_BLOCKS
                        } else MIN_SCALE, MAX_SCALE
                    )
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
        val maxSpan = if (state.world.isEarth1to1) {
            EARTH_MAX_SPAN_BLOCKS
        } else {
            MAX_SPAN_BLOCKS
        }
        val minForWidth = if (width > 0) {
            width / maxSpan
        } else {
            MIN_SCALE
        }
        val floor = if (state.world.isEarth1to1) {
            minForWidth
        } else {
            maxOf(MIN_SCALE, minForWidth)
        }
        scale = value.coerceIn(floor, MAX_SCALE)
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
                    if (!state.world.isEarth && !state.world.isEarth1to1 && legendOpen &&
                        legendPanelRect().contains(downX, downY)
                    ) {
                        legendScroll -= event.y - lastY
                        invalidate()
                    } else {
                        centerX -= ((event.x - lastX) / scale).toDouble()
                        centerZ -= ((event.y - lastY) / scale).toDouble()
                        invalidate()
                    }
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
        if (!state.world.isEarth) {
            if (legendButtonRect().contains(x, y)) {
                legendOpen = !legendOpen
                invalidate()
                return
            }
            if (legendOpen && legendPanelRect().contains(x, y)) {
                handleLegendTap(x, y)
                invalidate()
                return
            }
        }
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
            state.mapMarkerXD = tx.toDouble()
            state.mapMarkerZD = tz.toDouble()
        }
        onMarkerChanged?.invoke()
        invalidate()
        // Pin preview + teleport (v6.12.0): template
        // worlds always allow it (big real maps);
        // main world keeps the creative rule.
        if (MapTeleport.canTeleport(state.inventory.creative) ||
            state.world.isEarth
        ) {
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
        // Earth 1:1 renders tiles in onDraw/request
        // (v6.508.0); the single-bitmap sampler below
        // stays for main world / template maps only.
        if (state.world.isEarth1to1) {
            invalidate()
            return
        }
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
        // Only the viewed chunk rectangle is queried
        // (v6.109.0); template maps never dim, so they
        // skip the copy entirely.
        val explored = if (w.isEarth || w.isEarth1to1) {
            emptySet()
        } else {
            synchronized(state.exploredChunks) {
                ExploredMap.visibleSubset(
                    state.exploredChunks,
                    w.chunkXOf(x0), w.chunkXOf(x0 + spanX),
                    w.chunkZOf(z0), w.chunkZOf(z0 + spanZ)
                )
            }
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
                        if (!w.isEarth && !w.isEarth1to1 && key !in explored) {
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
        if (w.isEarth1to1) {
            drawEarthTiles(canvas)
            drawEarthSkeleton(canvas)
            drawEarthUrbanOverlay(canvas)
            drawEarthBorders(canvas)
            drawEarthCityOverlay(canvas)
        }
        val bmp = if (w.isEarth1to1) null else cacheBitmap
        if (w.isEarth1to1) {
            // tiles drawn above; no bitmap cache
        } else if (bmp == null) {
            scheduleRender()
        } else {
            val dst = dstScratch
            dst.set(
                screenX(cacheX0.toDouble()),
                screenY(cacheZ0.toDouble()),
                screenX((cacheX0 + bmp.width * cacheCell).toDouble()),
                screenY((cacheZ0 + bmp.height * cacheCell).toDouble())
            )
            srcScratch.set(0, 0, bmp.width, bmp.height)
            bitmapPaint.isFilterBitmap = w.isEarth1to1
            canvas.drawBitmap(
                bmp, srcScratch, dst, bitmapPaint
            )
            // Pan/zoom beyond the cache triggers a debounced refill.
            if (dst.left > 0 || dst.top > 0 || dst.right < width ||
                dst.bottom < height || cacheCell != cellBlocks(scale)
            ) {
                scheduleRender()
            }
        }
        // Template maps: no legend, labels or text
        // (v6.11.0 rule kept). Main world: legend +
        // distribution restored (v6.85.0), default
        // closed behind the legend button.
        if (!w.isEarth && !w.isEarth1to1) {
            drawHighlight(canvas)
            drawBuildingDots(canvas)
        }
        if (w.isEarth1to1) drawEarthLabels(canvas)
        val homeX = if (state.hasRespawn) state.respawnX else w.spawnX()
        val homeZ = if (state.hasRespawn) state.respawnZ else w.spawnZ()
        drawMarker(canvas, homeX, homeZ, 0xFF7AE08A.toInt(), "")
        if (state.hasMapMarker) {
            drawPin(canvas, state.mapMarkerX, state.mapMarkerZ)
        }
        drawPlayerArrow(canvas)
        if (!w.isEarth && !w.isEarth1to1) {
            drawScaleAndCenter(canvas)
            drawLegend(canvas)
        } else if (w.isEarth1to1) {
            drawScaleAndCenter(canvas)
        }
    }

    /**
     * Earth place labels (v6.505.0): tier by span so
     * cities are findable from global to local view;
     * de-collided, capped, vector text.
     */
    private fun drawEarthLabels(canvas: Canvas) {
        val span = width / scale
        val tier = when {
            span > 8_000_000f -> Earth1to1.PlaceTier.GLOBAL
            span > 2_000_000f ->
                Earth1to1.PlaceTier.CONTINENT
            span > 300_000f -> Earth1to1.PlaceTier.REGION
            span > 40_000f -> Earth1to1.PlaceTier.TOWN
            else -> Earth1to1.PlaceTier.LOCAL
        }
        val cLon = Earth1to1.lonAtLocal(centerX.toInt())
        val cLat = Earth1to1.latAtLocal(centerZ.toInt())
        val spanDeg = span / Earth1to1.M_PER_DEG_LON
        // Cache by view bucket: pickLabels scans the
        // 34k place list, doing it every frame starved
        // tile rendering on the UI thread (v6.512.0).
        val bucket = maxOf(1.0, span / 8.0)
        val labelKey = ((centerX / bucket).toLong() *
            1000003L) xor (centerZ / bucket).toLong() xor
            (tier.ordinal.toLong() shl 40) xor
            (span / 1000f).toInt().toLong()
        val labels = if (labelKey == earthLabelsKey &&
            earthLabelsPlaces === Earth1to1.places
        ) {
            earthLabelsCache
        } else {
            Earth1to1.pickLabels(
                Earth1to1.places, tier, cLon, cLat,
                spanDeg.coerceAtLeast(0.01)
            ).also {
                earthLabelsCache = it
                earthLabelsKey = labelKey
                earthLabelsPlaces = Earth1to1.places
            }
        }
        val labelPx = (when (tier) {
            Earth1to1.PlaceTier.GLOBAL -> 17f
            Earth1to1.PlaceTier.CONTINENT -> 16f
            Earth1to1.PlaceTier.REGION -> 15f
            Earth1to1.PlaceTier.TOWN -> 14f
            Earth1to1.PlaceTier.LOCAL -> 13f
        }) * density()
        textPaint.textSize = labelPx
        labelStrokePaint.textSize = labelPx
        labelStrokePaint.strokeWidth = 3f * density()
        for (place in labels) {
            val wx = (Earth1to1.wrapLon(place.lon -
                Earth1to1.SPAWN_LON) *
                Earth1to1.M_PER_DEG_LON)
            val wz = ((Earth1to1.SPAWN_LAT - place.lat) *
                Earth1to1.M_PER_DEG_LAT)
            val sx = screenX(wx)
            val sy = screenY(wz)
            if (sx < -80f || sx > width + 80f ||
                sy < -40f || sy > height + 40f) continue
            // Pure-black city face by population radius
            // (v6.512.0), yellow pinpoint at the centre.
            paint.color = Color.BLACK
            val discR = (EarthUrban.cityRadiusM(place.pop) *
                scale).coerceIn(
                    3f * density(), 140f * density()
                )
            if (span > 60000f) {
                canvas.drawCircle(sx, sy, discR, paint)
            }
            paint.color = 0xFFFFD54F.toInt()
            canvas.drawCircle(sx, sy, 4f * density(), paint)
            // Vector label with black outline so it
            // stays readable over relief (v6.508.0).
            canvas.drawText(place.name, sx + 8f, sy + 8f,
                labelStrokePaint)
            canvas.drawText(place.name, sx + 8f, sy + 8f,
                textPaint)
        }
        // Pin shows its concrete city/village name
        // (v6.506.0): nearest named place to the pin.
        if (state.hasMapMarker) {
            val px = screenX(state.mapMarkerXD)
            val py = screenY(state.mapMarkerZD)
            textPaint.textSize = 30f * density()
            labelStrokePaint.textSize = 30f * density()
            labelStrokePaint.strokeWidth = 4f * density()
            val pinLabel = EarthUrban.placeLabelAt(
                state.mapMarkerX.toInt(),
                state.mapMarkerZ.toInt(),
                "平原",
                Earth1to1.elevAtLocal(
                    state.mapMarkerX.toInt(),
                    state.mapMarkerZ.toInt()
                )
            )
            canvas.drawText(
                pinLabel, px + 14f * density(),
                py - 14f * density(), labelStrokePaint
            )
            canvas.drawText(
                pinLabel, px + 14f * density(),
                py - 14f * density(), textPaint
            )
        }
    }

    /**
     * Earth tile pyramid draw (v6.508.0): pick the
     * native level for the scale, draw cached tiles,
     * queue missing ones on the render pool, and show
     * the parent tile quadrant as placeholder until
     * the native tile lands (never a long-lived blur:
     * placeholder only while its render is in flight).
     */
    private fun drawEarthTiles(canvas: Canvas) {
        val level = EarthTiles.levelForScale(scale)
        earthLevelNow = level
        val span = EarthTiles.tileSpanM(level)
        val range = EarthTiles.visibleRange(
            level, centerX, centerZ, scale, width, height
        )
        bitmapPaint.isFilterBitmap = true
        var tz = range[1]
        while (tz <= range[3]) {
            var tx = range[0]
            while (tx <= range[2]) {
                val dst = dstScratch
                dst.set(
                    screenX(tx * span),
                    screenY(tz * span),
                    screenX((tx + 1) * span),
                    screenY((tz + 1) * span)
                )
                val k = EarthTiles.key(
                    level, EarthTiles.wrapTx(level, tx), tz
                )
                val bmp = earthTileCache.get(k)
                if (bmp != null) {
                    srcScratch.set(
                        0, 0, bmp.width, bmp.height
                    )
                    canvas.drawBitmap(
                        bmp, srcScratch, dst, bitmapPaint
                    )
                } else {
                    if (!drawParentPlaceholder(
                            canvas, level, tx, tz, dst
                        )
                    ) {
                        drawCoarseEarthTile(
                            canvas, level, tx, tz, k, dst
                        )
                    }
                    requestEarthTile(level, tx, tz, k)
                }
                tx++
            }
            tz++
        }
    }

    private fun drawParentPlaceholder(
        canvas: Canvas, level: Int, tx: Int, tz: Int,
        dst: RectF
    ): Boolean {
        if (level <= EarthTiles.MIN_LEVEL) return false
        val ptx = Math.floorDiv(tx, 2)
        val ptz = Math.floorDiv(tz, 2)
        val pk = EarthTiles.key(
            level - 1,
            EarthTiles.wrapTx(level - 1, ptx), ptz
        )
        val parent = earthTileCache.get(pk)
        if (parent == null) {
            // Zooming out: children already rendered
            // cover this tile at higher resolution.
            var drewChild = false
            var cy = 0
            while (cy < 2) {
                var cx = 0
                while (cx < 2) {
                    val ck = EarthTiles.key(
                        level + 1,
                        EarthTiles.wrapTx(
                            level + 1, tx * 2 + cx
                        ),
                        tz * 2 + cy
                    )
                    val child = earthTileCache.get(ck)
                    if (child != null &&
                        level < EarthTiles.MAX_LEVEL
                    ) {
                        val q = RectF(
                            dst.left + cx * dst.width() / 2,
                            dst.top + cy * dst.height() / 2,
                            dst.left +
                                (cx + 1) * dst.width() / 2,
                            dst.top +
                                (cy + 1) * dst.height() / 2
                        )
                        srcScratch.set(
                            0, 0, child.width, child.height
                        )
                        canvas.drawBitmap(
                            child, srcScratch, q,
                            bitmapPaint
                        )
                        drewChild = true
                    }
                    cx++
                }
                cy++
            }
            return drewChild
        }
        val half = EarthTiles.TILE_PX / 2
        val qx = (tx - ptx * 2) * half
        val qy = (tz - ptz * 2) * half
        srcScratch.set(qx, qy, qx + half, qy + half)
        canvas.drawBitmap(
            parent, srcScratch, dst, bitmapPaint
        )
        return true
    }

    /**
     * Synchronous 64px tile (v6.512.0): ~4k samples,
     * cached, drawn stretched under the label layer
     * until the full tile lands. First paint always
     * has coastlines; never a blank dark screen.
     */
    private fun drawCoarseEarthTile(
        canvas: Canvas, level: Int, tx: Int, tz: Int,
        k: Long, dst: RectF
    ) {
        var bmp = earthCoarseCache.get(k)
        if (bmp == null) {
            val colors = IntArray(64 * 64)
            try {
                EarthTiles.renderTile(
                    level, tx, tz, colors, 64
                )
            } catch (e: Throwable) {
                return
            }
            bmp = Bitmap.createBitmap(
                colors, 64, 64, Bitmap.Config.ARGB_8888
            )
            earthCoarseCache.put(k, bmp)
        }
        srcScratch.set(0, 0, bmp.width, bmp.height)
        canvas.drawBitmap(bmp, srcScratch, dst, bitmapPaint)
    }

    /**
     * Global trunk road / railway skeleton
     * (v6.513.0, Natural Earth public domain):
     * pure-black lines, trunk+rail at global zoom,
     * secondary roads join when closer.
     */
    private fun drawEarthSkeleton(canvas: Canvas) {
        if (!EarthRoads.loaded || width == 0) return
        val span = width / scale
        // Cache the vector layer in a bitmap keyed by
        // quantized centre+scale (77k lines must not
        // redraw per frame); pan offsets the bitmap.
        val bucket = (span / 4).coerceAtLeast(1000f)
        val qx = Math.floor(centerX / bucket).toLong()
        val qz = Math.floor(centerZ / bucket).toLong()
        val qs = (scale * 100000).toLong()
        val key = qx * 1000003L xor qz * 9176L xor qs
        var bmp = skeletonBitmap
        if (bmp == null || key != skeletonKey ||
            bmp.width != width || bmp.height != height
        ) {
            bmp = Bitmap.createBitmap(
                width, height, Bitmap.Config.ARGB_8888
            )
            val c = Canvas(bmp)
            val ccx = (qx + 0.5) * bucket
            val ccz = (qz + 0.5) * bucket
            skeletonCx = ccx; skeletonCz = ccz
            skeletonScale = scale; skeletonKey = key
            skeletonBitmap = bmp
            val halfW = (width / 2f / scale).toInt() +
                bucket.toInt()
            val halfH = (height / 2f / scale).toInt() +
                bucket.toInt()
            val x0 = ccx.toInt() - halfW
            val x1 = ccx.toInt() + halfW
            val z0 = ccz.toInt() - halfH
            val z1 = ccz.toInt() + halfH
            borderPaint.color = Color.BLACK
            for (line in EarthRoads.linesNearBox(
                x0, z0, x1, z1
            )) {
                if (span > 3_000_000f &&
                    line.kind == EarthRoads.KIND_SECONDARY
                ) continue
                borderPaint.strokeWidth =
                    when (line.kind) {
                        EarthRoads.KIND_TRUNK ->
                            (20f * scale).coerceIn(
                                1.4f * density(),
                                7f * density()
                            )
                        EarthRoads.KIND_RAIL ->
                            (8f * scale).coerceIn(
                                1f * density(),
                                5f * density()
                            )
                        else ->
                            (12f * scale).coerceIn(
                                0.8f * density(),
                                5f * density()
                            )
                    }
                borderPath.reset()
                var i = 0
                var started = false
                while (i < line.pts.size) {
                    val sx = width / 2f +
                        ((line.pts[i] - ccx) * scale)
                            .toFloat()
                    val sy = height / 2f +
                        ((line.pts[i + 1] - ccz) * scale)
                            .toFloat()
                    if (!started) {
                        borderPath.moveTo(sx, sy)
                        started = true
                    } else {
                        borderPath.lineTo(sx, sy)
                    }
                    i += 2
                }
                c.drawPath(borderPath, borderPaint)
            }
        }
        val dx = ((skeletonCx - centerX) * scale)
            .toFloat()
        val dy = ((skeletonCz - centerZ) * scale)
            .toFloat()
        canvas.drawBitmap(bmp, dx, dy, bitmapPaint)
    }

    /**
     * Pure-black generated city/road overlay
     * (v6.512.0): corridor roads between named
     * places at regional zoom, street grid inside
     * cities at local zoom. City discs draw with
     * the labels. Generated fabric, real positions.
     */
    private fun drawEarthUrbanOverlay(canvas: Canvas) {
        val span = width / scale
        if (span > 2_000_000f) return
        val halfW = (width / 2f / scale).toInt() + 64
        val halfH = (height / 2f / scale).toInt() + 64
        val x0 = centerX.toInt() - halfW
        val x1 = centerX.toInt() + halfW
        val z0 = centerZ.toInt() - halfH
        val z1 = centerZ.toInt() + halfH
        borderPaint.color = Color.BLACK
        for (seg in EarthUrban.corridorsNearBox(
            x0, z0, x1, z1
        )) {
            borderPaint.strokeWidth =
                (seg[4] * scale).coerceIn(
                    1.2f * density(), 8f * density()
                )
            canvas.drawLine(
                screenX(seg[0].toDouble()),
                screenY(seg[1].toDouble()),
                screenX(seg[2].toDouble()),
                screenY(seg[3].toDouble()),
                borderPaint
            )
        }
        if (span > 36000f) return
        // Irregular fallback streets (v6.513.0):
        // radial spokes + rings, never a net grid.
        // Real packs draw over this where present.
        borderPaint.strokeWidth =
            (EarthUrban.STREET_M * scale).coerceIn(
                1f * density(), 10f * density()
            )
        for (place in EarthUrban.placesNearBox(
            x0, z0, x1, z1
        )) {
            if (EarthCity.covers(
                    Earth1to1.localXOfLon(place.lon)
                        .toInt(),
                    Earth1to1.localZOfLat(place.lat)
                        .toInt()
                )
            ) continue
            val cx = Earth1to1.localXOfLon(place.lon)
            val cz = Earth1to1.localZOfLat(place.lat)
            val r = EarthUrban.cityRadiusM(place.pop)
                .toDouble()
            val seed = (place.lon * 1000).toInt() * 31 +
                (place.lat * 1000).toInt()
            for (ang in EarthUrban.spokeAngles(seed)) {
                canvas.drawLine(
                    screenX(cx), screenY(cz),
                    screenX(cx + kotlin.math.cos(ang) * r),
                    screenY(cz + kotlin.math.sin(ang) * r),
                    borderPaint
                )
            }
            for (frac in listOf(0.22, 0.45, 0.68, 0.88)) {
                val rr = (r * frac * scale).toFloat()
                canvas.drawCircle(
                    screenX(cx), screenY(cz), rr,
                    borderPaint
                )
            }
        }
    }

    private fun requestEarthTile(
        level: Int, tx: Int, tz: Int, k: Long
    ) {
        if ((earthTileFailures[k] ?: 0) >= 3) return
        if (!earthTilesInFlight.add(k)) return
        val task = Runnable {
            try {
                // Stale level (user zoomed past): skip
                // instead of clogging the queue ahead
                // of the tiles now on screen.
                if (level != earthLevelNow) return@Runnable
                val colors = IntArray(
                    EarthTiles.TILE_PX * EarthTiles.TILE_PX
                )
                EarthTiles.renderTile(level, tx, tz, colors)
                val bmp = Bitmap.createBitmap(
                    colors, EarthTiles.TILE_PX,
                    EarthTiles.TILE_PX,
                    Bitmap.Config.ARGB_8888
                )
                earthTileCache.put(k, bmp)
                earthTileFailures.remove(k)
                mainHandler.post { invalidate() }
            } catch (e: Throwable) {
                // Failure must not wedge the tile
                // forever: count it, repaint (coarse
                // fallback shows), retry up to 3 times.
                earthTileFailures[k] =
                    (earthTileFailures[k] ?: 0) + 1
                mainHandler.post { invalidate() }
            } finally {
                earthTilesInFlight.remove(k)
            }
        }
        try {
            renderExecutor.execute(task)
        } catch (e: Throwable) {
            // Executor shut down under us: revive and
            // retry once instead of losing the tile.
            earthTilesInFlight.remove(k)
            onAttachedToWindow()
            if (earthTilesInFlight.add(k)) {
                try {
                    renderExecutor.execute(task)
                } catch (e2: Throwable) {
                    earthTilesInFlight.remove(k)
                }
            }
        }
    }

    /**
     * Country borders (v6.508.0): black vector lines,
     * width follows zoom level, off-view polylines
     * skipped by bounding box. Data: Natural Earth
     * 50m shared arcs baked into earth_borders.
     */
    private fun drawEarthBorders(canvas: Canvas) {
        val lines = EarthTiles.borders
        if (lines.isEmpty()) return
        val level = EarthTiles.levelForScale(scale)
        borderPaint.strokeWidth =
            EarthTiles.borderWidthDp(level) * density()
        val halfW = width / 2.0 / scale
        val halfH = height / 2.0 / scale
        val lonC = Earth1to1.lonAtLocal(centerX.toInt())
        val latC = Earth1to1.latAtLocal(centerZ.toInt())
        val dLon = halfW / Earth1to1.M_PER_DEG_LON
        val dLat = halfH / Earth1to1.M_PER_DEG_LAT
        for (line in lines) {
            if (!line.intersects(
                    lonC - dLon, latC - dLat,
                    lonC + dLon, latC + dLat
                )
            ) continue
            borderPath.reset()
            var i = 0
            while (i < line.pts.size) {
                val wx = Earth1to1.localXOfLon(
                    line.pts[i].toDouble()
                )
                // localXOfLon wraps to spawn ring; shift
                // by whole laps so the line sits in the
                // lap the view is looking at.
                val laps = Math.round(
                    (centerX - wx) /
                        Earth1to1.WIDTH_M.toDouble()
                )
                val sx = screenX(
                    wx + laps * Earth1to1.WIDTH_M
                )
                val sy = screenY(
                    Earth1to1.localZOfLat(
                        line.pts[i + 1].toDouble()
                    )
                )
                if (i == 0) {
                    borderPath.moveTo(sx, sy)
                } else {
                    borderPath.lineTo(sx, sy)
                }
                i += 2
            }
            canvas.drawPath(borderPath, borderPaint)
        }
    }

    /**
     * Street-level city overlay (v6.508.0): when the
     * downloaded city pack is present and zoomed in,
     * roads draw as black vector lines at true width
     * and buildings as grey footprints, so street
     * zoom shows the real street pattern. Bounded by
     * the pack spatial index query for the view rect.
     */
    private fun drawEarthCityOverlay(canvas: Canvas) {
        val span = width / scale
        if (span > 30000f) return
        val halfW = (width / 2f / scale).toInt() + 64
        val halfH = (height / 2f / scale).toInt() + 64
        val x0 = centerX.toInt() - halfW
        val x1 = centerX.toInt() + halfW
        val z0 = centerZ.toInt() - halfH
        val z1 = centerZ.toInt() + halfH
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        for (data in EarthCity.packsNear(x0, z0, x1, z1)) {
        for (b in data.buildingsNear(x0, z0, x1, z1)) {
            borderPath.reset()
            var i = 0
            while (i < b.pts.size) {
                val sx = screenX(b.pts[i].toDouble())
                val sy = screenY(b.pts[i + 1].toDouble())
                if (i == 0) {
                    borderPath.moveTo(sx, sy)
                } else {
                    borderPath.lineTo(sx, sy)
                }
                i += 2
            }
            borderPath.close()
            canvas.drawPath(borderPath, paint)
        }
        borderPaint.color = Color.BLACK
        for (r in data.roadsNear(x0, z0, x1, z1)) {
            borderPaint.strokeWidth =
                maxOf(1f, r.widthM * scale)
            borderPath.reset()
            var i = 0
            while (i < r.pts.size) {
                val sx = screenX(r.pts[i].toDouble())
                val sy = screenY(r.pts[i + 1].toDouble())
                if (i == 0) {
                    borderPath.moveTo(sx, sy)
                } else {
                    borderPath.lineTo(sx, sy)
                }
                i += 2
            }
            canvas.drawPath(borderPath, borderPaint)
        }
        }
    }

    private fun legendButtonRect(): RectF {
        val d = density()
        legendButtonScratch.set(
            12f * d, 44f * d, 96f * d, 96f * d
        )
        return legendButtonScratch
    }

    private fun legendPanelRect(): RectF {
        val d = density()
        val panelW = 248f * d
        legendPanelScratch.set(
            width - panelW - 12f * d, 108f * d,
            width - 12f * d, height - 24f * d
        )
        return legendPanelScratch
    }

    private fun legendRows(): List<MapLegend.Row> {
        val grid = cacheGrid ?: return emptyList()
        val span = width / scale
        val keyGrid = System.identityHashCode(grid)
        val keyX = (centerX / (span / 20 + 1)).toInt()
        val keyZ = (centerZ / (span / 20 + 1)).toInt()
        val keyScale = (scale * 1000).toInt()
        if (legendKeySet && keyGrid == legendKeyGrid &&
            keyX == legendKeyX && keyZ == legendKeyZ &&
            keyScale == legendKeyScale
        ) return legendRowsCache
        val halfW = width / 2f / scale
        val halfH = height / 2f / scale
        val c0 = (((centerX - halfW) - grid.x0) / grid.cell)
            .toInt().coerceIn(0, grid.cols - 1)
        val c1 = (((centerX + halfW) - grid.x0) / grid.cell)
            .toInt().coerceIn(0, grid.cols - 1)
        val r0 = (((centerZ - halfH) - grid.z0) / grid.cell)
            .toInt().coerceIn(0, grid.rows - 1)
        val r1 = (((centerZ + halfH) - grid.z0) / grid.cell)
            .toInt().coerceIn(0, grid.rows - 1)
        val counts = HashMap<Survival.Biome, Int>()
        var sea = 0
        // Entries, no array clone (v6.388.0).
        val biomes = Survival.Biome.entries
        for (r in r0..r1) {
            for (c in c0..c1) {
                val id = grid.biomeIds[r * grid.cols + c]
                    .toInt()
                if (id == 0) {
                    sea++
                // Map bounds hoist (v6.298.0): direct
                // size checks, no indices ranges.
                } else if (id >= 1 &&
                    id - 1 < biomes.size) {
                    val b = biomes[id - 1]
                    counts[b] = (counts[b] ?: 0) + 1
                }
            }
        }
        legendRowsCache = MapLegend.rows(counts, sea)
        legendKeySet = true
        legendKeyGrid = keyGrid
        legendKeyX = keyX
        legendKeyZ = keyZ
        legendKeyScale = keyScale
        return legendRowsCache
    }

    private fun drawHighlight(canvas: Canvas) {
        val grid = cacheGrid ?: return
        val biome = highlightBiome
        if (biome == null && !highlightSea) return
        val keyGrid = System.identityHashCode(grid)
        val keyBiome = biome?.ordinal ?: -1
        if (!highlightKeySet || keyGrid != highlightKeyGrid ||
            keyBiome != highlightKeyBiome ||
            highlightSea != highlightKeySea
        ) {
            val colors = IntArray(grid.cols * grid.rows)
            // Entries, no array clone (v6.388.0).
            val biomes = Survival.Biome.entries
            // Map color scan hoist (v6.260.0): while.
            val colorCount = colors.size
            var i = -1
            while (++i < colorCount) {
                val dId = grid.biomeIds[i].toInt()
                val pId = grid.parentIds[i].toInt()
                val hit = if (highlightSea) {
                    dId == 0
                } else if (biome != null) {
                    val display = biomes.getOrNull(dId - 1)
                    val parent = biomes.getOrNull(pId - 1)
                    display != null && parent != null &&
                        MapHighlight.matches(display, parent, biome)
                } else {
                    false
                }
                colors[i] = if (hit) 0x66FFD54A else 0
            }
            highlightBitmap = Bitmap.createBitmap(
                colors, grid.cols, grid.rows,
                Bitmap.Config.ARGB_8888
            )
            highlightKeySet = true
            highlightKeyGrid = keyGrid
            highlightKeyBiome = keyBiome
            highlightKeySea = highlightSea
        }
        val bmp = highlightBitmap ?: return
        val dst = dstScratch
        dst.set(
            screenX(grid.x0.toDouble()),
            screenY(grid.z0.toDouble()),
            screenX((grid.x0 + grid.cols * grid.cell).toDouble()),
            screenY((grid.z0 + grid.rows * grid.cell).toDouble())
        )
        srcScratch.set(0, 0, bmp.width, bmp.height)
        canvas.drawBitmap(
            bmp, srcScratch, dst,
            bitmapPaint
        )
    }

    private fun scanBuildingMarkers() {
        val span = width / scale
        if (!MapMarkers.buildingsVisible(span)) return
        val keyX = (centerX / 200).toInt()
        val keyZ = (centerZ / 200).toInt()
        val keySpan = (span / 200).toInt()
        if ((markerKeySet && keyX == markerKeyX &&
                keyZ == markerKeyZ &&
                keySpan == markerKeySpan) ||
            markerScanning
        ) return
        markerKeySet = true
        markerKeyX = keyX
        markerKeyZ = keyZ
        markerKeySpan = keySpan
        markerScanning = true
        val w = state.world
        val cx = centerX
        val cz = centerZ
        val halfW = width / 2f / scale
        val halfH = height / 2f / scale
        markerExecutor.execute {
            fun scan(
                region: Int,
                center: (Int, Int) -> IntArray?
            ): List<IntArray> {
                val out = ArrayList<IntArray>()
                val rx0 = floor((cx - halfW) / region).toInt() - 1
                val rx1 = floor((cx + halfW) / region).toInt() + 1
                val rz0 = floor((cz - halfH) / region).toInt() - 1
                val rz1 = floor((cz + halfH) / region).toInt() + 1
                val stride = MapMarkers.scanStride(span, region)
                var rz = rz0
                while (rz <= rz1) {
                    var rx = rx0
                    while (rx <= rx1) {
                        val c = center(rx, rz)
                        if (c != null) {
                            out.add(intArrayOf(c[0], c[2]))
                            if (out.size >= 400) return out
                        }
                        rx += stride
                    }
                    rz += stride
                }
                return out
            }
            // Villages mark at the same range as
            // mansions/towers (v6.139.0); stride
            // sampling keeps the scan bounded.
            villageMarkers =
                scan(160) { rx, rz -> w.villageCenter(rx, rz) }
            mansionMarkers = scan(640) { rx, rz ->
                w.mansionCenter(rx, rz)
            }
            towerMarkers = scan(Watchtower.REGION) { rx, rz ->
                w.towerCenter(rx, rz)
            }
            markerScanning = false
            mainHandler.post { invalidate() }
        }
    }

    private fun drawBuildingDots(canvas: Canvas) {
        scanBuildingMarkers()
        fun dots(markers: List<IntArray>, color: Int, big: Boolean) {
            paint.color = color
            val radius = MapMarkers.dotRadiusDp(scale, big) *
                density()
            for (m in markers) {
                val x = screenX(m[0].toFloat())
                val y = screenY(m[1].toFloat())
                if (x < -20f || y < -20f || x > width + 20f ||
                    y > height + 20f
                ) {
                    continue
                }
                canvas.drawCircle(x, y, radius, paint)
            }
        }
        if (showVillages) {
            dots(villageMarkers, MapMarkers.VILLAGE_COLOR, false)
        }
        if (showMansions) {
            dots(mansionMarkers, MapMarkers.MANSION_COLOR, true)
        }
        if (showTowers) {
            dots(towerMarkers, MapMarkers.WATCHTOWER_COLOR, false)
        }
    }

    private fun drawScaleAndCenter(canvas: Canvas) {
        val d = density()
        val options = intArrayOf(
            10, 20, 50, 100, 200, 500, 1000, 2000, 5000,
            10000, 20000, 50000
        )
        var blocks = options.last()
        for (option in options) {
            if (option * scale >= 70f * d) {
                blocks = option
                break
            }
        }
        val barW = blocks * scale
        val x = 14f * d
        val y = height - 34f * d
        paint.color = 0xCC0D1B26.toInt()
        canvas.drawRoundRect(
            x - 6f * d, y - 22f * d, x + barW + 6f * d,
            y + 22f * d, 0f, 0f, paint
        )
        paint.color = Color.WHITE
        canvas.drawRect(x, y, x + barW, y + 4f * d, paint)
        textPaint.textSize = 13f * d
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            blocks.toString() + " 格",
            x, y - 6f * d, textPaint
        )
    }

    private fun handleLegendTap(x: Float, y: Float) {
        val d = density()
        val panel = legendPanelRect()
        val rowH = 36f * d
        val contentY = y - panel.top + legendScroll
        val row = (contentY / rowH).toInt()
        when (row) {
            1 -> showVillages = !showVillages
            2 -> showMansions = !showMansions
            3 -> showTowers = !showTowers
            else -> {
                val rows = legendRows()
                val index = row - 4
                if (index >= 0 && index < rows.size) {
                    val picked = rows[index]
                    if (picked.biome == null) {
                        highlightSea = !highlightSea
                        highlightBiome = null
                    } else if (highlightBiome == picked.biome) {
                        highlightBiome = null
                    } else {
                        highlightBiome = picked.biome
                        highlightSea = false
                    }
                }
            }
        }
    }

    private fun drawLegend(canvas: Canvas) {
        val d = density()
        val button = legendButtonRect()
        paint.color = if (legendOpen) {
            0xE62E7A3E.toInt()
        } else {
            0xCC16262E.toInt()
        }
        canvas.drawRoundRect(
            button, 0f, 0f, paint
        )
        textPaint.textSize = 17f * d
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE
        canvas.drawText(
            "图例", button.centerX(),
            button.centerY() + 6f * d, textPaint
        )
        if (!legendOpen) return
        val panel = legendPanelRect()
        paint.color = 0xE614222E.toInt()
        canvas.drawRoundRect(panel, 0f, 0f, paint)
        val rows = legendRows()
        val rowH = 36f * d
        val totalRows = 4 + rows.size
        legendScroll = MapLegend.clampScroll(
            legendScroll, totalRows, rowH, panel.height()
        )
        canvas.save()
        canvas.clipRect(panel)
        fun rowText(
            row: Int, label: String, color: Int?,
            right: String, selected: Boolean
        ) {
            val top = panel.top + row * rowH - legendScroll
            if (top + rowH < panel.top || top > panel.bottom) {
                return
            }
            if (selected) {
                paint.color = 0x663E8A4E
                canvas.drawRect(
                    panel.left, top, panel.right, top + rowH,
                    paint
                )
            }
            if (color != null) {
                paint.color = color
                canvas.drawRoundRect(
                    panel.left + 12f * d, top + 8f * d,
                    panel.left + 32f * d, top + 28f * d,
                    0f, 0f, paint
                )
            }
            textPaint.textSize = 15f * d
            textPaint.textAlign = Paint.Align.LEFT
            textPaint.color = Color.WHITE
            canvas.drawText(
                label, panel.left + 42f * d,
                top + 24f * d, textPaint
            )
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(
                right, panel.right - 12f * d,
                top + 24f * d, textPaint
            )
        }
        rowText(0, "图例", null, "", false)
        rowText(
            1, "村庄", MapMarkers.VILLAGE_COLOR,
            "", showVillages
        )
        rowText(
            2, "林间大宅", MapMarkers.MANSION_COLOR,
            "", showMansions
        )
        rowText(
            3, "瞭望塔", MapMarkers.WATCHTOWER_COLOR,
            "", showTowers
        )
        for ((i, row) in rows.withIndex()) {
            val selected = if (row.biome == null) {
                highlightSea
            } else {
                highlightBiome == row.biome
            }
            rowText(
                4 + i, row.label, row.color,
                "", selected
            )
        }
        canvas.restore()
    }

    private fun drawPlayerArrow(canvas: Canvas) {
        val px = screenX(state.pxD)
        val py = screenY(state.pzD)
        val s = sin(state.yaw)
        val c = cos(state.yaw)
        fun ax(lx: Float, ly: Float) = px + lx * c + ly * s
        fun ay(lx: Float, ly: Float) = py + lx * s - ly * c
        val d = density()
        val path = arrowPath
        path.rewind()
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
        val path = pinPath
        path.rewind()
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
        /** Whole planet across (v6.505.0). */
        const val EARTH_MAX_SPAN_BLOCKS = 45000000f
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
            while (cell * scale < 4f && cell < 131072) cell *= 2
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
