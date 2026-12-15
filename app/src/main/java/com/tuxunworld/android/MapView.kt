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

    private val patternScratch = IntArray(3)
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

    // Tapped point awaiting mark/cancel in the popup.
    private var tapX: Int? = null
    private var tapZ: Int? = null
    private var popupMarkRect: RectF? = null
    private var popupCancelRect: RectF? = null
    private var popupTeleportRect: RectF? = null

    // Bitmap cache: world rect [cacheX0,cacheZ0] + cell size.
    @Volatile private var cacheBitmap: Bitmap? = null
    @Volatile private var cacheX0 = 0
    @Volatile private var cacheZ0 = 0
    @Volatile private var cacheCell = 1
    @Volatile private var cacheScale = 0f
    @Volatile private var cacheHighlight: Survival.Biome? = null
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
    private val renderExecutor = Executors.newSingleThreadExecutor { r ->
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
        legendExecutor.shutdownNow()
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
                legendTapDown =
                    legendButtonRect().contains(event.x, event.y)
                legendDragging = legendOpen && !legendTapDown &&
                    legendPanelRect().contains(event.x, event.y)
                if (legendDragging) {
                    val panel = legendPanelRect()
                    val d = density()
                    val filterTop = panel.top + 54f * d
                    val row = ((event.y - filterTop) /
                        (40f * d)).toInt()
                    if (event.y >= filterTop && row in 0..2) {
                        when (row) {
                            0 -> showVillages = !showVillages
                            1 -> showMansions = !showMansions
                            else ->
                                showWatchtowers = !showWatchtowers
                        }
                        legendDragging = false
                        invalidate()
                    }
                }
                dragging = !scaling && !legendTapDown &&
                    !legendDragging
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Second finger: pinch takes over, drag stops
                // so the two gestures never fight (v1.73.0).
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (legendDragging && event.pointerCount == 1) {
                    legendScroll -= event.y - lastY
                    invalidate()
                }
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
                // Distribution row tap: highlight toggle,
                // throttled, zoom/pan follow via render.
                if (legendDragging &&
                    event.actionMasked == MotionEvent.ACTION_UP &&
                    hypot(event.x - downX, event.y - downY) <
                    14f * density() &&
                    event.eventTime - highlightTapMs > 200
                ) {
                    val panel = legendPanelRect()
                    val d = density()
                    val listTop = panel.top + 54f * d +
                        3 * 40f * d + 8f * d
                    val idx = ((event.y - listTop +
                        legendScroll) / (30f * d)).toInt()
                    val rows = legendRows
                    if (event.y >= listTop && idx in rows.indices) {
                        val biome = rows[idx].biome
                        highlightBiome =
                            if (highlightBiome == biome) {
                                null
                            } else {
                                biome
                            }
                        highlightTapMs = event.eventTime
                        // Force re-render with highlight.
                        // Bumping the generation voids any
                        // in-flight render (v4.8.0): it
                        // used to land after the tap, cover
                        // the view, and startRender then
                        // judged a cache hit and skipped --
                        // the highlight never reached the
                        // bitmap until the player panned.
                        renderGeneration++
                        cacheBitmap = null
                        cacheHighlight = highlightBiome
                        // Immediate, not debounced
                        // (v5.6.0): the tap must light
                        // or clear on this gesture, and
                        // tap-again cancels the same way.
                        pendingRender?.let {
                            mainHandler.removeCallbacks(it)
                        }
                        startRender()
                        invalidate()
                    }
                }
                if (legendTapDown &&
                    event.actionMasked == MotionEvent.ACTION_UP &&
                    hypot(event.x - downX, event.y - downY) <
                    14f * density()
                ) {
                    legendOpen = !legendOpen
                    legendLastMs = 0L
                    invalidate()
                }
                legendTapDown = false
                legendDragging = false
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
        val teleport = popupTeleportRect
        if (tapX != null && teleport != null &&
            teleport.contains(x, y)
        ) {
            if (MapTeleport.canTeleport(state.inventory.creative)) {
                val tx = tapX!!
                val tz = tapZ!!
                tapX = null; tapZ = null
                invalidate()
                onTeleportRequest?.invoke(tx, tz)
            }
            // Survival: the greyed button explains itself in
            // the popup; tapping it does nothing.
            return
        }
        val mark = popupMarkRect
        val cancel = popupCancelRect
        if (tapX != null && mark != null && mark.contains(x, y)) {
            state.hasMapMarker = true
            state.mapMarkerX = tapX!!.toFloat()
            state.mapMarkerZ = tapZ!!.toFloat()
            tapX = null; tapZ = null
            onMarkerChanged?.invoke()
            invalidate()
            return
        }
        if (tapX != null && cancel != null && cancel.contains(x, y)) {
            if (state.hasMapMarker &&
                abs(state.mapMarkerX - tapX!!) < 1f &&
                abs(state.mapMarkerZ - tapZ!!) < 1f
            ) {
                state.hasMapMarker = false
                onMarkerChanged?.invoke()
            }
            tapX = null; tapZ = null
            invalidate()
            return
        }
        tapX = floor(
            centerX + ((x - width / 2f) / scale).toDouble()
        ).toInt()
        tapZ = floor(
            centerZ + ((y - height / 2f) / scale).toDouble()
        ).toInt()
        invalidate()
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
        var cell = cellBlocks(scale)
        // Graded cell caps (v4.4.0): buffered grid at
        // most ~50k cells, visible about 20k, so drag
        // and zoom stay on the existing bitmap while
        // the background refills without heap spikes.
        while ((width / scale * CACHE_MARGIN / cell) *
            (height / scale * CACHE_MARGIN / cell) > 50000f &&
            cell < 1024
        ) {
            cell *= 2
        }
        // Skip if the cache already covers the view at this cell.
        val bmp = cacheBitmap
        if (bmp != null && cacheCell == cell &&
            cacheHighlight == highlightBiome
        ) {
            val halfW = width / 2f / scale
            val halfH = height / 2f / scale
            val coverX1 = cacheX0 + bmp.width * cell
            val coverZ1 = cacheZ0 + bmp.height * cell
            if (centerX - halfW >= cacheX0 && centerX + halfW <= coverX1 &&
                centerZ - halfH >= cacheZ0 && centerZ + halfH <= coverZ1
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
        renderExecutor.execute {
            val pixels = IntArray(cols * rows)
            for (r in 0 until rows) {
                if (gen != renderGeneration) return@execute
                val z = z0 + r * cell + cell / 2
                for (c in 0 until cols) {
                    val x = x0 + c * cell + cell / 2
                    var color = colorAt(w, x, z, cell)
                    val key = (w.chunkXOf(x).toLong() shl 32) or
                        (w.chunkZOf(z).toLong() and 0xFFFFFFFFL)
                    if (key !in explored) {
                        color = dim(color)
                    }
                    pixels[r * cols + c] = color
                }
            }
            if (gen != renderGeneration) return@execute
            val bitmap = Bitmap.createBitmap(
                pixels, cols, rows, Bitmap.Config.ARGB_8888
            )
            mainHandler.post {
                if (gen == renderGeneration) {
                    cacheBitmap = bitmap
                    cacheX0 = x0; cacheZ0 = z0
                    cacheCell = cell; cacheScale = scale
                    cacheHighlight = highlightBiome
                    invalidate()
                }
            }
        }
    }

    private inline fun dim(color: Int): Int {
        val r = (Color.red(color) * 0.45f).toInt()
        val g = (Color.green(color) * 0.45f).toInt()
        val b = (Color.blue(color) * 0.5f).toInt() + 8
        return Color.rgb(r, g, b.coerceAtMost(255))
    }

    private inline fun shadeColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun colorAt(
        w: World, x: Int, z: Int, cell: Int = 1
    ): Int {
        // Giant ground pattern (v1.86.0): coloured from the
        // pure geometry function, so the ring and bars read
        // at minimum zoom even before chunks generate;
        // unexplored cells are still dimmed by the caller.
        if (w.generatorVersion >= 14 && !w.isDimension) {
            // Scratch centre (v3.4.0 heap): no
            // IntArray allocation per sampled cell.
            val pc = w.patternCenterInto(
                Math.floorDiv(x, GiantPattern.REGION),
                Math.floorDiv(z, GiantPattern.REGION),
                patternScratch
            )
            if (GiantPattern.mapCoverage(
                    x, z, cell, pc[0], pc[2]
                )
            ) {
                return Blocks.color(Blocks.OBSIDIAN)
            }
        }
        // Height/slope shading (v1.73.0) makes ridges and
        // valleys read clearly at every zoom.
        val h = w.terrainHeight(x, z)
        val slope = maxOf(
            abs(h - w.terrainHeight(x + 2, z)),
            abs(h - w.terrainHeight(x, z + 2))
        )
        val shade = MapZoom.shade(h, slope, w.seaLevel)
        if (h < w.seaLevel) {
            return highlightOverlay(
                w, x, z, Blocks.color(Blocks.WATER)
            )
        }
        // 32-ecosystem map (v3.4.0): vivid biome colour
        // blocks like the approved preview, height shade
        // kept mild so colours stay distinct. One
        // decision for loaded and unloaded cells
        // (v4.3.0): the old loaded-top-block colour made
        // the same place change colour once its chunk
        // loaded (green, then white).
        if (w.generatorVersion >= 15 && !w.isDimension) {
            val mild = 0.90f + (shade - 1f) * 0.35f
            val display = w.displayBiomeAt(x, z)
            val base = shadeColor(
                w.mapSurfaceColor(x, z, h, display), mild
            )
            return highlightOverlay(w, x, z, base, display)
        }
        if (w.isChunkLoaded(w.chunkXOf(x), w.chunkZOf(z))) {
            val b = w.topBlockAt(x, z)
            if (b != Blocks.AIR) {
                return highlightOverlay(
                    w, x, z,
                    shadeColor(Blocks.color(b), shade)
                )
            }
            return highlightOverlay(
                w, x, z, Blocks.color(Blocks.WATER)
            )
        }
        if (h <= w.seaLevel + 1) {
            return highlightOverlay(
                w, x, z,
                shadeColor(Blocks.color(Blocks.SAND), shade)
            )
        }
        return highlightOverlay(w, x, z, shadeColor(when (w.biomeAt(x, z)) {
            Survival.Biome.DESERT -> Blocks.color(Blocks.SAND)
            Survival.Biome.SNOW -> Blocks.color(Blocks.SNOW)
            Survival.Biome.RAINFOREST -> Blocks.color(Blocks.RAIN_GRASS)
            Survival.Biome.MUSHROOM_ISLE -> Blocks.color(Blocks.MYCELIUM)
            Survival.Biome.VOLCANO -> Blocks.color(Blocks.BASALT)
            Survival.Biome.GLACIER -> Blocks.color(Blocks.ICE)
            Survival.Biome.CHERRY -> Blocks.color(Blocks.CHERRY_LEAVES)
            Survival.Biome.MAPLE -> Blocks.color(Blocks.MAPLE_LEAVES)
            Survival.Biome.CANYON -> Blocks.color(Blocks.SANDSTONE)
            else -> Blocks.color(Blocks.GRASS)
        }, shade))
    }

    /**
     * Distribution highlight (v4.4.0, fixed v4.8.0):
     * solid translucent fill over the parent biome's
     * whole fused region, never an outline. Applies
     * to every generator and to sea rows (reef /
     * mangrove) -- the old shape only ran inside the
     * generator>=15 land branch, so older worlds and
     * ocean rows tapped to nothing.
     */
    private fun highlightOverlay(
        w: World, x: Int, z: Int, base: Int,
        display: Survival.Biome? = null
    ): Int {
        val hl = highlightBiome ?: return base
        if (w.isDimension) return base
        // Hit test (v5.6.0 re-convicted): the old
        // parent-only test left fused plateau cells
        // unlit -- display biome and parent biome
        // disagree exactly where the player taps.
        // Either identity matching lights the cell.
        val shown = display ?: w.displayBiomeAt(x, z)
        if (!MapHighlight.matches(
                shown, w.parentBiomeAt(x, z), hl
            )
        ) {
            return base
        }
        // Strong translucent solid fill: mostly the
        // highlight colour, no white wash (the old
        // +90 lift washed pink/white biomes out to
        // invisibility against snow).
        val hc = Ecology32.mapColor(hl)
        return Color.rgb(
            (Color.red(base) * 0.30f +
                Color.red(hc) * 0.70f)
                .toInt().coerceIn(0, 255),
            (Color.green(base) * 0.30f +
                Color.green(hc) * 0.70f)
                .toInt().coerceIn(0, 255),
            (Color.blue(base) * 0.30f +
                Color.blue(hc) * 0.70f)
                .toInt().coerceIn(0, 255)
        )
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
            textPaint.textSize = 17f * density()
            canvas.drawText(
                "地图生成中…", 16f * density(), 30f * density(), textPaint
            )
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
        if (MapMarkers.buildingsVisible(width / scale)) {
            maybeScanMarkers(w)
            drawVillageMarkers(canvas, w)
            drawMansionMarkers(canvas, w)
            drawWatchtowerMarkers(canvas, w)
        }
        val homeX = if (state.hasRespawn) state.respawnX else w.spawnX()
        val homeZ = if (state.hasRespawn) state.respawnZ else w.spawnZ()
        drawMarker(canvas, homeX, homeZ, 0xFF7AE08A.toInt(), "家")
        drawMarkerInfo(canvas, w, homeX, homeZ, "家")
        if (state.hasMapMarker) {
            drawPin(canvas, state.mapMarkerX, state.mapMarkerZ)
            drawMarkerInfo(
                canvas, w, state.mapMarkerX, state.mapMarkerZ, "标点"
            )
        }
        drawPlayerArrow(canvas)
        val d = density()
        textPaint.textSize = 17f * d * Perf.fontScale(state.fontScaleIndex)
        val span = (width / scale).toInt()
        val title = (if (w.isDimension) "星砂维度地图" else "世界地图") +
            " · 横跨约 " + span + " 格 · 北 ↑"
        // Title/hint chips: same dark translucent,
        // thin-border style as the legend panel.
        fun chip(text: String, top: Float) {
            val tw = textPaint.measureText(text)
            val rect = RectF(
                10f * d, top, 10f * d + tw + 20f * d,
                top + 30f * d
            )
            paint.style = Paint.Style.FILL
            paint.color = 0xD9182028.toInt()
            canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f * d
            paint.color = 0x66FFFFFF
            canvas.drawRoundRect(rect, 6f * d, 6f * d, paint)
            paint.style = Paint.Style.FILL
            textPaint.color = Color.WHITE
            canvas.drawText(text, 20f * d, top + 21f * d, textPaint)
        }
        chip(title, 10f * d)
        val hint = if (state.inventory.creative) {
            "双指缩放 · 拖动平移 · 点任意处标记或传送"
        } else {
            "双指缩放 · 拖动平移 · 点任意处看坐标并标记"
        }
        textPaint.textSize = 13f * d *
            Perf.fontScale(state.fontScaleIndex)
        chip(hint, height - 42f * d)
        drawTapPopup(canvas, w)
        drawLegend(canvas)
    }

    /**
     * Background building-marker scan (v5.6.0):
     * every region in the viewport is checked (no
     * stride skip -- that hid most mansions at
     * wide spans), results are capped to the
     * nearest [MAX_VILLAGE_MARKERS] of each kind
     * and cached by viewport+filter key. Runs off
     * the UI thread; onDraw paints the cache.
     */
    private fun maybeScanMarkers(w: World) {
        if (w.isDimension) return
        if (!MapMarkers.buildingsVisible(width / scale)) return
        val halfW = width / 2f / scale
        val halfH = height / 2f / scale
        val x0 = floor(centerX - halfW).toInt()
        val x1 = floor(centerX + halfW).toInt()
        val z0 = floor(centerZ - halfH).toInt()
        val z1 = floor(centerZ + halfH).toInt()
        val key = "$x0,$z0,$x1,$z1,$showVillages," +
            "$showMansions,$showWatchtowers," +
            w.generatorVersion
        if (key == markerKey || markerScanning) return
        markerKey = key
        markerScanning = true
        val cx = centerX
        val cz = centerZ
        markerExecutor.execute {
            fun cap(list: MutableList<IntArray>): List<IntArray> {
                list.sortBy {
                    val dx = it[0] - cx
                    val dz = it[2] - cz
                    dx * dx + dz * dz
                }
                return if (list.size > MAX_VILLAGE_MARKERS) {
                    list.subList(0, MAX_VILLAGE_MARKERS)
                        .toList()
                } else {
                    list
                }
            }
            if (showVillages) {
                val out = ArrayList<IntArray>()
                for (rz in Math.floorDiv(z0, 160)..
                    Math.floorDiv(z1, 160)) {
                    for (rx in Math.floorDiv(x0, 160)..
                        Math.floorDiv(x1, 160)) {
                        w.villageCenter(rx, rz)?.let {
                            out.add(it)
                        }
                    }
                }
                villageMarkers = cap(out)
            } else {
                villageMarkers = emptyList()
            }
            if (showMansions && w.generatorVersion >= 14) {
                val out = ArrayList<IntArray>()
                for (rz in Math.floorDiv(z0, 640)..
                    Math.floorDiv(z1, 640)) {
                    for (rx in Math.floorDiv(x0, 640)..
                        Math.floorDiv(x1, 640)) {
                        w.mansionCenter(rx, rz)?.let {
                            out.add(it)
                        }
                    }
                }
                mansionMarkers = cap(out)
            } else {
                mansionMarkers = emptyList()
            }
            if (showWatchtowers && w.generatorVersion >= 16) {
                val out = ArrayList<IntArray>()
                for (rz in Math.floorDiv(z0, Watchtower.REGION)..
                    Math.floorDiv(z1, Watchtower.REGION)) {
                    for (rx in Math.floorDiv(x0, Watchtower.REGION)..
                        Math.floorDiv(x1, Watchtower.REGION)) {
                        w.towerCenter(rx, rz)?.let {
                            out.add(it)
                        }
                    }
                }
                towerMarkers = cap(out)
            } else {
                towerMarkers = emptyList()
            }
            markerScanning = false
            mainHandler.post { invalidate() }
        }
    }

    private fun drawVillageMarkers(canvas: Canvas, w: World) {
        if (w.isDimension || !showVillages) return
        for ((i, c) in villageMarkers.withIndex()) {
            drawMarker(
                canvas, c[0].toFloat(), c[2].toFloat(),
                MapMarkers.VILLAGE_COLOR, "村庄"
            )
            if (scale >= 0.25f && i < 24) {
                drawMarkerInfo(
                    canvas, w, c[0].toFloat(),
                    c[2].toFloat(), "村庄"
                )
            }
        }
    }

    /**
     * Forest mansion markers (v5.6.0): shown
     * whenever the legend filter is on and the
     * span is within 30k blocks -- no near/
     * explored gate, no stride skip.
     */
    private fun drawMansionMarkers(canvas: Canvas, w: World) {
        if (w.isDimension || w.generatorVersion < 14 ||
            !showMansions
        ) {
            return
        }
        for ((i, c) in mansionMarkers.withIndex()) {
            drawMansionMarker(
                canvas, c[0].toFloat(), c[2].toFloat()
            )
            if (scale >= 0.25f && i < 24) {
                drawMarkerInfo(
                    canvas, w, c[0].toFloat(),
                    c[2].toFloat(), "林间大宅"
                )
            }
        }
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

    private fun drawTapPopup(canvas: Canvas, w: World) {
        val tx = tapX ?: run {
            popupMarkRect = null
            popupCancelRect = null
            popupTeleportRect = null
            return
        }
        val tz = tapZ ?: return
        val d = density()
        val dist = hypot(tx - state.pxD, tz - state.pzD).toInt()
        // Name from the same sampled cell the colour
        // block shows (v3.4.0): at small zoom one cell
        // covers many blocks, naming the exact tapped
        // column disagreed with the visible block.
        val cell = cellBlocks(scale)
        val sampleX = Math.floorDiv(tx, cell) * cell + cell / 2
        val sampleZ = Math.floorDiv(tz, cell) * cell + cell / 2
        val biome = biomeName(
            w.displayBiomeAt(sampleX, sampleZ),
            w.terrainHeight(sampleX, sampleZ),
            w.seaLevel
        )
        val creative = MapTeleport.canTeleport(state.inventory.creative)
        val lines = listOf(
            "坐标 $tx, $tz",
            "距你约 $dist 格 · $biome",
            if (creative) "创造模式可传送到这里" else "生存模式不能传送"
        )
        textPaint.textSize = 15f * d *
            Perf.fontScale(state.fontScaleIndex)
        val textW = lines.maxOf { textPaint.measureText(it) }
        val boxW = maxOf(textW + 24f * d, 252f * d)
        val boxH = 118f * d
        var left = screenX(tx.toDouble()) - boxW / 2f
        var top = screenY(tz.toDouble()) - boxH - 26f * d
        left = left.coerceIn(8f * d, maxOf(8f * d, width - boxW - 8f * d))
        top = top.coerceIn(8f * d, maxOf(8f * d, height - boxH - 8f * d))
        val box = RectF(left, top, left + boxW, top + boxH)
        paint.color = 0xF0182028.toInt()
        canvas.drawRoundRect(box, 14f * d, 14f * d, paint)
        canvas.drawText(lines[0], left + 12f * d, top + 24f * d, textPaint)
        canvas.drawText(lines[1], left + 12f * d, top + 46f * d, textPaint)
        canvas.drawText(lines[2], left + 12f * d, top + 68f * d, textPaint)
        val isMarked = state.hasMapMarker &&
            abs(state.mapMarkerX - tx) < 1f &&
            abs(state.mapMarkerZ - tz) < 1f
        val btnY = top + boxH - 40f * d
        val btnW = (boxW - 32f * d) / 3f
        val markRect = RectF(
            left + 10f * d, btnY, left + 10f * d + btnW,
            top + boxH - 8f * d
        )
        val teleportRect = RectF(
            markRect.right + 6f * d, btnY,
            markRect.right + 6f * d + btnW, top + boxH - 8f * d
        )
        val cancelRect = RectF(
            teleportRect.right + 6f * d, btnY,
            teleportRect.right + 6f * d + btnW, top + boxH - 8f * d
        )
        popupMarkRect = markRect
        popupTeleportRect = teleportRect
        popupCancelRect = cancelRect
        paint.color = 0xFF2E6E4E.toInt()
        canvas.drawRoundRect(markRect, 9f * d, 9f * d, paint)
        paint.color = if (creative) 0xFF2E5A8A.toInt() else 0xFF333D46.toInt()
        canvas.drawRoundRect(teleportRect, 9f * d, 9f * d, paint)
        paint.color = 0xFF3A454F.toInt()
        canvas.drawRoundRect(cancelRect, 9f * d, 9f * d, paint)
        textPaint.textSize = 15f * d
        val markLabel = if (isMarked) "已标记" else "标记"
        val cancelLabel = if (isMarked) "取消标记" else "关闭"
        fun btnText(rect: RectF, label: String) {
            canvas.drawText(
                label,
                rect.centerX() - textPaint.measureText(label) / 2f,
                rect.centerY() + 5.5f * d, textPaint
            )
        }
        btnText(markRect, markLabel)
        btnText(teleportRect, "传送")
        btnText(cancelRect, cancelLabel)
        drawPin(canvas, tx.toFloat(), tz.toFloat())
    }

    /** Info line above a marker: name · terrain · distance. */
    private fun drawMarkerInfo(
        canvas: Canvas, w: World, worldX: Float, worldZ: Float,
        markerName: String
    ) {
        val x = screenX(worldX)
        val y = screenY(worldZ)
        if (x < -80f || y < -40f || x > width + 80f ||
            y > height + 40f
        ) {
            return
        }
        val d = density()
        val bx = floor(worldX).toInt()
        val bz = floor(worldZ).toInt()
        val terrain = RegionLabel.name(
            w.displayBiomeAt(bx, bz), w.terrainHeight(bx, bz), w.seaLevel,
            inDimension = w.isDimension
        )
        val dist = hypot(worldX - state.px, worldZ - state.pz).toInt()
        val info = RegionLabel.markerInfo(markerName, terrain, dist)
        textPaint.textSize =
            13f * d * Perf.fontScale(state.fontScaleIndex)
        val tw = textPaint.measureText(info)
        val left = (x - tw / 2f - 7f * d)
            .coerceIn(4f * d, maxOf(4f * d, width - tw - 18f * d))
        paint.color = 0xB0101820.toInt()
        canvas.drawRoundRect(
            RectF(left, y - 46f * d, left + tw + 14f * d, y - 24f * d),
            8f * d, 8f * d, paint
        )
        canvas.drawText(info, left + 7f * d, y - 30f * d, textPaint)
    }

    /** Solid colour dot, no ring, no character (v4.4.0). */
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
        // Full name beside the dot (v4.8.0): the label
        // parameter used to be accepted and never
        // drawn, so villages were an anonymous dot
        // until zoomed far in.
        if (label.isNotEmpty()) {
            val d = density()
            textPaint.textSize = 13f * d
            textPaint.color = Color.WHITE
            canvas.drawText(
                label, x + 9f * d, y + 4.5f * d, textPaint
            )
        }
    }

    /** Mansion: larger solid purple dot (v4.4.0). */
    private fun drawMansionMarker(
        canvas: Canvas, worldX: Float, worldZ: Float
    ) {
        val x = screenX(worldX)
        val y = screenY(worldZ)
        if (x < -40f || y < -40f || x > width + 40f ||
            y > height + 40f
        ) {
            return
        }
        paint.color = MapMarkers.MANSION_COLOR
        canvas.drawCircle(
            x, y,
            MapMarkers.dotRadiusDp(scale, true) * density(),
            paint
        )
    }

    /** Watchtower markers: solid red dots (v4.4.0). */
    private fun drawWatchtowerMarkers(canvas: Canvas, w: World) {
        if (w.isDimension || w.generatorVersion < 16 ||
            !showWatchtowers
        ) {
            return
        }
        for ((i, c) in towerMarkers.withIndex()) {
            drawMarker(
                canvas, c[0].toFloat(), c[2].toFloat(),
                MapMarkers.WATCHTOWER_COLOR, "瞭望塔"
            )
            if (scale >= 0.25f && i < 24) {
                drawMarkerInfo(
                    canvas, w, c[0].toFloat(),
                    c[2].toFloat(), "瞭望塔"
                )
            }
        }
    }

    // ---- distribution legend (v3.4.0) -------------------
    // Right-edge arrow capsule toggles a legend panel:
    // colour chip + biome name + share of the visible
    // viewport, sampled on a background thread and
    // throttled while dragging/zooming.
    private var legendOpen = false
    // Legend filter (v3.4.0): only village / mansion
    // markers can be toggled, default shown.
    private var showVillages = true
    private var showMansions = true
    private var showWatchtowers = true
    // Distribution highlight (v4.4.0): selected parent
    // biome, solid translucent fill, tap again to clear.
    @Volatile private var highlightBiome: Survival.Biome? = null
    private var highlightTapMs = 0L
    // Buffer perf (v4.4.0): cache hits vs renders.
    private var bufferHits = 0
    private var bufferRenders = 0
    private var legendAnim = 0f
    private var legendScroll = 0f
    private var legendDragging = false
    private var legendTapDown = false
    @Volatile private var legendRows: List<MapLegend.Row> =
        emptyList()
    @Volatile private var legendSpan = 0
    private var legendLastMs = 0L
    private var legendLastX = 0.0
    private var legendLastZ = 0.0
    private var legendLastScale = 0f
    @Volatile private var legendSampling = false
    private val legendExecutor =
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "map-legend").apply { isDaemon = true }
        }

    private fun legendPanelWidth(): Float = 196f * density()

    private fun legendButtonRect(): RectF {
        val d = density()
        val panelVisible = legendPanelWidth() * legendAnim
        val right = width - panelVisible - 8f * d
        val cy = height / 2f
        return RectF(
            right - 68f * d, cy - 19f * d,
            right, cy + 19f * d
        )
    }

    private fun legendPanelRect(): RectF {
        val d = density()
        val w = legendPanelWidth()
        val left = width - w * legendAnim
        return RectF(
            left, 54f * d, left + w, height - 54f * d
        )
    }

    private fun maybeSampleLegend() {
        if (width == 0 || height == 0) return
        val now = System.currentTimeMillis()
        val span = width / scale
        if (!MapLegend.shouldResample(
                legendOpen, now, legendLastMs,
                centerX, centerZ, scale,
                legendLastX, legendLastZ, legendLastScale,
                span
            ) || legendSampling
        ) {
            return
        }
        legendSampling = true
        legendLastMs = now
        legendLastX = centerX
        legendLastZ = centerZ
        legendLastScale = scale
        val cx = centerX
        val cz = centerZ
        val sc = scale
        val vw = width
        val vh = height
        val w = state.world
        legendExecutor.execute {
            val counts = HashMap<Survival.Biome, Int>()
            var sea = 0
            val halfW = vw / 2f / sc
            val halfH = vh / 2f / sc
            for (r in 0 until MapLegend.SAMPLE_ROWS) {
                val z = floor(
                    cz - halfH + (r + 0.5) * 2.0 * halfH /
                        MapLegend.SAMPLE_ROWS
                ).toInt()
                for (c in 0 until MapLegend.SAMPLE_COLS) {
                    val x = floor(
                        cx - halfW + (c + 0.5) * 2.0 * halfW /
                            MapLegend.SAMPLE_COLS
                    ).toInt()
                    val h = w.terrainHeight(x, z)
                    if (h < w.seaLevel && !w.isDimension) {
                        val b = w.parentBiomeAtHeight(
                            x, z, h
                        )
                        if (b == Survival.Biome.REEF ||
                            b == Survival.Biome.MANGROVE
                        ) {
                            counts[b] = (counts[b] ?: 0) + 1
                        } else {
                            sea++
                        }
                    } else {
                        val b = w.parentBiomeAtHeight(
                            x, z, h
                        )
                        counts[b] = (counts[b] ?: 0) + 1
                    }
                }
            }
            legendRows = MapLegend.rows(counts, sea)
            legendSpan = (vw / sc).toInt()
            legendSampling = false
            mainHandler.post { invalidate() }
        }
    }

    private fun drawLegend(canvas: Canvas) {
        // Slide animation toward open/closed.
        val target = if (legendOpen) 1f else 0f
        if (legendAnim != target) {
            val step = 0.09f
            legendAnim = if (legendAnim < target) {
                minOf(target, legendAnim + step)
            } else {
                maxOf(target, legendAnim - step)
            }
            invalidate()
        }
        maybeSampleLegend()
        val d = density()
        // Panel (slides in from the right edge).
        if (legendAnim > 0f) {
            val panel = legendPanelRect()
            // Unified dark translucent panel, thin border,
            // restrained radius (v4.4.0 map UI redo).
            paint.style = Paint.Style.FILL
            paint.color = 0xE6182028.toInt()
            canvas.drawRoundRect(
                panel, 10f * d, 10f * d, paint
            )
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f * d
            paint.color = 0x66FFFFFF
            canvas.drawRoundRect(
                panel, 10f * d, 10f * d, paint
            )
            paint.style = Paint.Style.FILL
            val rows = legendRows
            textPaint.textSize = 15f * d
            textPaint.color = Color.WHITE
            canvas.drawText(
                "当前区域生态分布",
                panel.left + 14f * d, panel.top + 26f * d,
                textPaint
            )
            textPaint.textSize = 12f * d
            textPaint.color = 0xFFB8C8D4.toInt()
            canvas.drawText(
                "可见范围约 " + legendSpan + " 格",
                panel.left + 14f * d, panel.top + 46f * d,
                textPaint
            )
            // Filter toggles (v3.4.0): village / mansion
            // only, 44dp touch rows, coexist with the
            // distribution list below.
            val filterTop = panel.top + 54f * d
            val filterRowH = 40f * d
            val filterStates = listOf(
                showVillages, showMansions, showWatchtowers
            )
            for ((i, building) in
                MapMarkers.BUILDINGS.withIndex()) {
                val item = building.first to filterStates[i]
                val y = filterTop + i * filterRowH
                paint.color = 0xFF22384A.toInt()
                canvas.drawRoundRect(
                    RectF(
                        panel.left + 10f * d, y + 3f * d,
                        panel.right - 10f * d,
                        y + filterRowH - 3f * d
                    ),
                    6f * d, 6f * d, paint
                )
                // Same solid dot colour as the map marker.
                paint.color = if (item.second) {
                    building.second
                } else {
                    0xFF44555F.toInt()
                }
                canvas.drawCircle(
                    panel.left + 29f * d, y + filterRowH / 2f,
                    6f * d, paint
                )
                textPaint.textSize = 15f * d
                textPaint.color = Color.WHITE
                canvas.drawText(
                    item.first, panel.left + 50f * d,
                    y + 28f * d, textPaint
                )
                textPaint.textSize = 12f * d
                textPaint.color = 0xFFB8C8D4.toInt()
                val stateText =
                    if (item.second) "显示" else "隐藏"
                canvas.drawText(
                    stateText,
                    panel.right - 16f * d -
                        textPaint.measureText(stateText),
                    y + 28f * d, textPaint
                )
            }
            val rowH = 30f * d
            val listTop = filterTop + 3 * filterRowH + 8f * d
            val listH = panel.bottom - listTop - 10f * d
            legendScroll = MapLegend.clampScroll(
                legendScroll, rows.size, rowH, listH
            )
            canvas.save()
            canvas.clipRect(
                panel.left, listTop, panel.right,
                panel.bottom - 8f * d
            )
            textPaint.textSize = 13.5f * d
            for ((i, row) in rows.withIndex()) {
                val y = listTop + i * rowH - legendScroll
                if (y + rowH < listTop ||
                    y > panel.bottom
                ) {
                    continue
                }
                if (row.biome != null &&
                    row.biome == highlightBiome
                ) {
                    paint.color = 0x33FFFFFF
                    canvas.drawRoundRect(
                        RectF(
                            panel.left + 8f * d, y + 2f * d,
                            panel.right - 8f * d,
                            y + rowH - 2f * d
                        ),
                        4f * d, 4f * d, paint
                    )
                }
                paint.color = row.color
                canvas.drawRoundRect(
                    RectF(
                        panel.left + 14f * d, y + 6f * d,
                        panel.left + 32f * d, y + 24f * d
                    ),
                    3f * d, 3f * d, paint
                )
                textPaint.color = Color.WHITE
                canvas.drawText(
                    row.label, panel.left + 40f * d,
                    y + 18f * d, textPaint
                )
                val pct = String.format(
                    java.util.Locale.US, "%.1f%%", row.pct
                )
                textPaint.color = 0xFFB8C8D4.toInt()
                canvas.drawText(
                    pct,
                    panel.right - 12f * d -
                        textPaint.measureText(pct),
                    y + 18f * d, textPaint
                )
            }
            if (rows.isEmpty()) {
                textPaint.color = 0xFFB8C8D4.toInt()
                canvas.drawText(
                    "采样中…", panel.left + 14f * d,
                    listTop + 20f * d, textPaint
                )
            }
            canvas.restore()
        }
        // Expand button (v4.8.0 redo): dark
        // translucent, thin border, small radius --
        // the old full capsule read as a cartoon pill
        // against the restrained panel.
        val btn = legendButtonRect()
        paint.style = Paint.Style.FILL
        paint.color = 0xE6182028.toInt()
        canvas.drawRoundRect(
            btn, 8f * d, 8f * d, paint
        )
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * d
        paint.color = 0x66FFFFFF
        canvas.drawRoundRect(
            btn, 8f * d, 8f * d, paint
        )
        paint.style = Paint.Style.FILL
        paint.color = 0xFFD8E4EC.toInt()
        val cx = btn.left + 20f * d
        val cy = btn.centerY()
        val dir = if (legendOpen) 1f else -1f
        val path = Path()
        path.moveTo(cx + dir * 6f * d, cy)
        path.lineTo(cx - dir * 4f * d, cy - 7f * d)
        path.lineTo(cx - dir * 4f * d, cy + 7f * d)
        path.close()
        canvas.drawPath(path, paint)
        textPaint.textSize = 14f * d
        textPaint.color = Color.WHITE
        canvas.drawText(
            "分布", btn.left + 32f * d, cy + 5f * d,
            textPaint
        )
    }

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
