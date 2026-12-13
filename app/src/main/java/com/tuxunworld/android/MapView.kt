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
class MapView(context: Context, private val state: GameState) :
    View(context) {

    var centerX = state.px
    var centerZ = state.pz
    var scale = 0.55f
        private set

    /** Called after the persistent marker changes (save hook). */
    var onMarkerChanged: (() -> Unit)? = null

    private val paint = Paint().apply { style = Paint.Style.FILL }
    private val bitmapPaint = Paint().apply { isFilterBitmap = false }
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

    // Tapped point awaiting mark/cancel in the popup.
    private var tapX: Int? = null
    private var tapZ: Int? = null
    private var popupMarkRect: RectF? = null
    private var popupCancelRect: RectF? = null

    // Bitmap cache: world rect [cacheX0,cacheZ0] + cell size.
    @Volatile private var cacheBitmap: Bitmap? = null
    @Volatile private var cacheX0 = 0
    @Volatile private var cacheZ0 = 0
    @Volatile private var cacheCell = 1
    @Volatile private var cacheScale = 0f
    private var renderGeneration = 0
    private val renderExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "map-render").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRender: Runnable? = null

    private val scaler = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                setScale(scale * d.scaleFactor)
                return true
            }
        }
    )

    fun setScale(value: Float) {
        scale = value.coerceIn(MIN_SCALE, MAX_SCALE)
        invalidate()
        scheduleRender()
    }

    fun zoomBy(factor: Float) = setScale(scale * factor)

    fun centerOnPlayer() {
        centerX = state.px
        centerZ = state.pz
        invalidate()
        scheduleRender()
    }

    override fun onDetachedFromWindow() {
        pendingRender?.let { mainHandler.removeCallbacks(it) }
        renderExecutor.shutdownNow()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaler.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x; lastY = event.y
                downX = event.x; downY = event.y
                downMs = event.eventTime
                dragging = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging && event.pointerCount == 1) {
                    centerX -= (event.x - lastX) / scale
                    centerZ -= (event.y - lastY) / scale
                    invalidate()
                    scheduleRender()
                }
                lastX = event.x; lastY = event.y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                val moved = hypot(event.x - downX, event.y - downY)
                val quick = event.eventTime - downMs < 350
                if (event.actionMasked == MotionEvent.ACTION_UP &&
                    quick && moved < 14f * density()
                ) {
                    handleTap(event.x, event.y)
                }
            }
        }
        return true
    }

    private fun density(): Float = resources.displayMetrics.density

    private fun handleTap(x: Float, y: Float) {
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
        tapX = floor(centerX + (x - width / 2f) / scale).toInt()
        tapZ = floor(centerZ + (y - height / 2f) / scale).toInt()
        invalidate()
    }

    private fun screenX(worldX: Float): Float =
        width / 2f + (worldX - centerX) * scale

    private fun screenY(worldZ: Float): Float =
        height / 2f + (worldZ - centerZ) * scale

    /** Debounced background re-render of the base bitmap. */
    private fun scheduleRender() {
        pendingRender?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable { startRender() }
        pendingRender = task
        mainHandler.postDelayed(task, RENDER_DEBOUNCE_MS)
    }

    private fun startRender() {
        if (width == 0 || height == 0) return
        val cell = cellBlocks(scale)
        // Skip if the cache already covers the view at this cell.
        val bmp = cacheBitmap
        if (bmp != null && cacheCell == cell) {
            val halfW = width / 2f / scale
            val halfH = height / 2f / scale
            val coverX1 = cacheX0 + bmp.width * cell
            val coverZ1 = cacheZ0 + bmp.height * cell
            if (centerX - halfW >= cacheX0 && centerX + halfW <= coverX1 &&
                centerZ - halfH >= cacheZ0 && centerZ + halfH <= coverZ1
            ) {
                return
            }
        }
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
                    var color = colorAt(w, x, z)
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
                    invalidate()
                }
            }
        }
    }

    private fun dim(color: Int): Int {
        val r = (Color.red(color) * 0.45f).toInt()
        val g = (Color.green(color) * 0.45f).toInt()
        val b = (Color.blue(color) * 0.5f).toInt() + 8
        return Color.rgb(r, g, b.coerceAtMost(255))
    }

    private fun colorAt(w: World, x: Int, z: Int): Int {
        if (w.isChunkLoaded(w.chunkXOf(x), w.chunkZOf(z))) {
            val b = w.topBlockAt(x, z)
            if (b != Blocks.AIR) return Blocks.color(b)
            return Blocks.color(Blocks.WATER)
        }
        val h = w.terrainHeight(x, z)
        if (h < World.SEA) return Blocks.color(Blocks.WATER)
        if (h <= World.SEA + 1) return Blocks.color(Blocks.SAND)
        return when (w.biomeAt(x, z)) {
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
            textPaint.textSize = 17f * density()
            canvas.drawText(
                "地图生成中…", 16f * density(), 30f * density(), textPaint
            )
        } else {
            val dst = RectF(
                screenX(cacheX0.toFloat()),
                screenY(cacheZ0.toFloat()),
                screenX((cacheX0 + bmp.width * cacheCell).toFloat()),
                screenY((cacheZ0 + bmp.height * cacheCell).toFloat())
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
        drawVillageMarkers(canvas, w)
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
        canvas.drawText(title, 16f * d, 30f * d, textPaint)
        val hint = "双指缩放 · 拖动平移 · 点任意处看坐标并标记"
        canvas.drawText(hint, 16f * d, height - 16f * d, textPaint)
        drawTapPopup(canvas, w)
    }

    private fun drawVillageMarkers(canvas: Canvas, w: World) {
        if (w.isDimension) return
        val halfW = width / 2f / scale
        val halfH = height / 2f / scale
        val x0 = floor(centerX - halfW).toInt()
        val x1 = floor(centerX + halfW).toInt()
        val z0 = floor(centerZ - halfH).toInt()
        val z1 = floor(centerZ + halfH).toInt()
        val rx0 = Math.floorDiv(x0, 160)
        val rx1 = Math.floorDiv(x1, 160)
        val rz0 = Math.floorDiv(z0, 160)
        val rz1 = Math.floorDiv(z1, 160)
        val regions = (rx1 - rx0 + 1).toLong() * (rz1 - rz0 + 1)
        // Aggregate at huge spans: stride so at most ~64 regions scan.
        var stride = 1
        while (regions / (stride * stride) > 64) stride++
        var drawn = 0
        var rz = rz0
        while (rz <= rz1 && drawn < MAX_VILLAGE_MARKERS) {
            var rx = rx0
            while (rx <= rx1 && drawn < MAX_VILLAGE_MARKERS) {
                val c = w.villageCenter(rx, rz)
                if (c != null) {
                    drawMarker(
                        canvas, c[0].toFloat(), c[2].toFloat(),
                        0xFFFFC44A.toInt(), "村"
                    )
                    // Village info only when zoomed in enough
                    // that labels cannot pile up (v1.27.0).
                    if (scale >= 0.25f) {
                        drawMarkerInfo(
                            canvas, w, c[0].toFloat(),
                            c[2].toFloat(), "村庄"
                        )
                    }
                    drawn++
                }
                rx += stride
            }
            rz += stride
        }
    }

    private fun drawPlayerArrow(canvas: Canvas) {
        val px = screenX(state.px)
        val py = screenY(state.pz)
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
            popupMarkRect = null; popupCancelRect = null; return
        }
        val tz = tapZ ?: return
        val d = density()
        val dist = hypot(tx - state.px, tz - state.pz).toInt()
        val biome = biomeName(w.biomeAt(tx, tz), w.terrainHeight(tx, tz))
        val lines = listOf(
            "坐标 $tx, $tz",
            "距你约 $dist 格 · $biome"
        )
        textPaint.textSize = 15f * d
        val textW = lines.maxOf { textPaint.measureText(it) }
        val boxW = maxOf(textW + 24f * d, 190f * d)
        val boxH = 96f * d
        var left = screenX(tx.toFloat()) - boxW / 2f
        var top = screenY(tz.toFloat()) - boxH - 26f * d
        left = left.coerceIn(8f * d, width - boxW - 8f * d)
        top = top.coerceIn(8f * d, height - boxH - 8f * d)
        val box = RectF(left, top, left + boxW, top + boxH)
        paint.color = 0xF01C2B22.toInt()
        canvas.drawRoundRect(box, 14f * d, 14f * d, paint)
        canvas.drawText(lines[0], left + 12f * d, top + 24f * d, textPaint)
        canvas.drawText(lines[1], left + 12f * d, top + 46f * d, textPaint)
        val isMarked = state.hasMapMarker &&
            abs(state.mapMarkerX - tx) < 1f &&
            abs(state.mapMarkerZ - tz) < 1f
        val btnY = top + boxH - 40f * d
        val markRect = RectF(
            left + 10f * d, btnY, left + boxW / 2f - 5f * d,
            top + boxH - 8f * d
        )
        val cancelRect = RectF(
            left + boxW / 2f + 5f * d, btnY, left + boxW - 10f * d,
            top + boxH - 8f * d
        )
        popupMarkRect = markRect
        popupCancelRect = cancelRect
        paint.color = 0xFF2E7A4A.toInt()
        canvas.drawRoundRect(markRect, 9f * d, 9f * d, paint)
        paint.color = 0xFF44555F.toInt()
        canvas.drawRoundRect(cancelRect, 9f * d, 9f * d, paint)
        textPaint.textSize = 15f * d
        val markLabel = if (isMarked) "已标记" else "标记"
        val cancelLabel = if (isMarked) "取消标记" else "关闭"
        canvas.drawText(
            markLabel,
            markRect.centerX() - textPaint.measureText(markLabel) / 2f,
            markRect.centerY() + 5.5f * d, textPaint
        )
        canvas.drawText(
            cancelLabel,
            cancelRect.centerX() -
                textPaint.measureText(cancelLabel) / 2f,
            cancelRect.centerY() + 5.5f * d, textPaint
        )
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
            w.biomeAt(bx, bz), w.terrainHeight(bx, bz), World.SEA,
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
        val d = density()
        paint.color = color
        canvas.drawCircle(x, y, 9f * d, paint)
        paint.color = 0xFF10222E.toInt()
        canvas.drawCircle(x, y, 7f * d, paint)
        textPaint.textSize = 12f * d
        val tw = textPaint.measureText(label)
        canvas.drawText(label, x - tw / 2f, y + 4.5f * d, textPaint)
    }

    companion object {
        const val MIN_SCALE = 0.045f
        const val MAX_SCALE = 3.2f
        const val RENDER_DEBOUNCE_MS = 120L
        const val CACHE_MARGIN = 1.6f
        const val MAX_GRID = 420
        const val MAX_VILLAGE_MARKERS = 60

        fun clampScale(value: Float): Float =
            value.coerceIn(MIN_SCALE, MAX_SCALE)

        /**
         * Cell blocks for a scale: 8px floor keeps the sample grid
         * bounded even at a 4127-block span (ANR fix, unit-tested).
         */
        fun cellBlocks(scale: Float): Int {
            var cell = 1
            while (cell * scale < 8f && cell < 128) cell *= 2
            return cell
        }

        /** Sample cells across a width at [scale] (bounded). */
        fun gridCells(widthPx: Int, scale: Float): Int =
            (widthPx / (cellBlocks(scale) * scale)).toInt() + 2

        fun spanBlocks(widthPx: Int, scale: Float): Int =
            if (scale <= 0f) 0 else (widthPx / scale).toInt()

        fun isFiniteSpan(widthPx: Int, scale: Float): Boolean =
            abs(spanBlocks(widthPx, scale)) > 0

        /** Terrain/biome display name (shared RegionLabel). */
        fun biomeName(biome: Survival.Biome, height: Int): String =
            RegionLabel.name(biome, height, World.SEA)
    }
}
