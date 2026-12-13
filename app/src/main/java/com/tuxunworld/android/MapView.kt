package com.tuxunworld.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Fullscreen map (v1.24.0): pinch / drag / button zoom over a huge
 * span, player + spawn + village + dimension markers, explored
 * chunks stay bright while unexplored land is dimmed. Sampling is
 * capped (coarse cells when zoomed out) so opening the map never
 * stalls the frame rate; the same page serves native and fallback
 * HUDs, which keeps both in sync by construction.
 */
class MapView(context: Context, private val state: GameState) :
    View(context) {

    /** Centre of the view in world blocks. */
    var centerX = state.px
    var centerZ = state.pz

    /** Pixels per block. */
    var scale = 0.55f
        private set

    private val paint = Paint().apply { style = Paint.Style.FILL }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
        setShadowLayer(3f, 0f, 1f, Color.BLACK)
    }
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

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
    }

    fun zoomBy(factor: Float) = setScale(scale * factor)

    fun centerOnPlayer() {
        centerX = state.px
        centerZ = state.pz
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaler.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                dragging = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging && event.pointerCount == 1) {
                    centerX -= (event.x - lastX) / scale
                    centerZ -= (event.y - lastY) / scale
                    invalidate()
                }
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
            }
        }
        return true
    }

    private fun screenX(worldX: Float): Float =
        width / 2f + (worldX - centerX) * scale

    private fun screenY(worldZ: Float): Float =
        height / 2f + (worldZ - centerZ) * scale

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
        // Cell size in blocks: keep the sample grid bounded.
        var cell = 1
        while (cell * scale < 5f && cell < 64) cell *= 2
        val halfW = width / 2f / scale
        val halfH = height / 2f / scale
        val x0 = floor(centerX - halfW).toInt()
        val x1 = floor(centerX + halfW).toInt()
        val z0 = floor(centerZ - halfH).toInt()
        val z1 = floor(centerZ + halfH).toInt()
        val explored = synchronized(state.exploredChunks) {
            HashSet(state.exploredChunks)
        }
        var z = z0 - Math.floorMod(z0, cell)
        while (z <= z1) {
            var x = x0 - Math.floorMod(x0, cell)
            while (x <= x1) {
                paint.color = colorAt(w, x + cell / 2, z + cell / 2)
                val left = screenX(x.toFloat())
                val top = screenY(z.toFloat())
                val size = cell * scale + 0.7f
                canvas.drawRect(left, top, left + size, top + size, paint)
                // Unexplored land stays dim until visited.
                val key = (w.chunkXOf(x).toLong() shl 32) or
                    (w.chunkZOf(z).toLong() and 0xFFFFFFFFL)
                if (key !in explored) {
                    paint.color = 0x8C0A141E.toInt()
                    canvas.drawRect(
                        left, top, left + size, top + size, paint
                    )
                }
                x += cell
            }
            z += cell
        }
        // Village markers in view (region scan, capped).
        if (!w.isDimension) {
            val rx0 = Math.floorDiv(x0, 160)
            val rx1 = Math.floorDiv(x1, 160)
            val rz0 = Math.floorDiv(z0, 160)
            val rz1 = Math.floorDiv(z1, 160)
            if ((rx1 - rx0 + 1) * (rz1 - rz0 + 1) <= 400) {
                for (rz in rz0..rz1) for (rx in rx0..rx1) {
                    val c = w.villageCenter(rx, rz) ?: continue
                    drawMarker(
                        canvas, c[0].toFloat(), c[2].toFloat(),
                        0xFFFFC44A.toInt(), "村"
                    )
                }
            }
        }
        // Spawn / respawn marker.
        val homeX = if (state.hasRespawn) state.respawnX else w.spawnX()
        val homeZ = if (state.hasRespawn) state.respawnZ else w.spawnZ()
        drawMarker(canvas, homeX, homeZ, 0xFF7AE08A.toInt(), "家")
        // Player arrow.
        val px = screenX(state.px)
        val py = screenY(state.pz)
        val s = sin(state.yaw)
        val c = cos(state.yaw)
        fun ax(lx: Float, ly: Float) = px + lx * c + ly * s
        fun ay(lx: Float, ly: Float) = py + lx * s - ly * c
        val d = resources.displayMetrics.density
        val path = Path()
        path.moveTo(ax(0f, 14f * d), ay(0f, 14f * d))
        path.lineTo(ax(-9f * d, -10f * d), ay(-9f * d, -10f * d))
        path.lineTo(px, py)
        path.lineTo(ax(9f * d, -10f * d), ay(9f * d, -10f * d))
        path.close()
        paint.color = Color.WHITE
        canvas.drawPath(path, paint)
        // Header: dimension + span + north.
        textPaint.textSize = 17f * d *
            Perf.fontScale(state.fontScaleIndex)
        val span = (width / scale).toInt()
        val title = (if (w.isDimension) "星砂维度地图" else "世界地图") +
            " · 横跨约 " + span + " 格 · 北 ↑"
        canvas.drawText(title, 16f * d, 30f * d, textPaint)
        val hint = "双指缩放 · 拖动平移 · 亮处是去过的地方"
        canvas.drawText(hint, 16f * d, height - 16f * d, textPaint)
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
        val d = resources.displayMetrics.density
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

        /** Pure zoom clamp (unit-tested). */
        fun clampScale(value: Float): Float =
            value.coerceIn(MIN_SCALE, MAX_SCALE)

        /** Cell blocks for a scale (unit-tested, bounded grid). */
        fun cellBlocks(scale: Float): Int {
            var cell = 1
            while (cell * scale < 5f && cell < 64) cell *= 2
            return cell
        }

        fun spanBlocks(widthPx: Int, scale: Float): Int =
            if (scale <= 0f) 0 else (widthPx / scale).toInt()

        fun isFiniteSpan(widthPx: Int, scale: Float): Boolean =
            abs(spanBlocks(widthPx, scale)) > 0
    }
}
