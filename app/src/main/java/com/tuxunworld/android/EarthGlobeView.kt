package com.tuxunworld.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 3D Earth globe picker (v6.503.0): orthographic sphere
 * rendered from the true-colour surface bitmap, drag to
 * rotate, tap to pick a point. Independent Canvas path --
 * never touches chunk streaming or the fragment shader
 * budget. Labels are vector-drawn text with back-face
 * culling; place tiers follow Earth1to1.PlaceTier.
 */
class EarthGlobeView(
    context: Context,
    private val surface: Bitmap
) : View(context) {
    var centerLon = Earth1to1.SPAWN_LON
    var centerLat = 28.0
    var pickedLon = Earth1to1.SPAWN_LON
    var pickedLat = Earth1to1.SPAWN_LAT
    var onPick: ((Double, Double) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = 0f

    init {
        textPaint.color = Color.WHITE
        textPaint.textSize = 30f
        textPaint.setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * 0.46f
        // atmosphere halo
        paint.style = Paint.Style.FILL
        paint.color = 0xFF0B2A4A.toInt()
        canvas.drawCircle(cx, cy, r * 1.04f, paint)
        paint.color = 0xFF123E66.toInt()
        canvas.drawCircle(cx, cy, r * 1.015f, paint)
        // surface: sample grid, orthographic projection
        // Sampling step follows globe size
        // (v6.508.0): big screens sample finer
        // instead of stretching 4px cells.
        val step = when {
            r > 700f -> 2
            r > 380f -> 3
            else -> 4
        }
        val lon0 = centerLon * PI / 180.0
        val lat0 = centerLat * PI / 180.0
        val sinLat0 = sin(lat0)
        val cosLat0 = cos(lat0)
        var py = (cy - r).toInt()
        while (py < cy + r) {
            var px = (cx - r).toInt()
            while (px < cx + r) {
                val dx = ((px - cx) / r).toDouble()
                val dy = ((cy - py) / r).toDouble()
                val d2 = dx * dx + dy * dy
                if (d2 <= 1.0) {
                    val dz = sqrt(1.0 - d2)
                    val lat = asin(
                        (dy * cosLat0 + dz * sinLat0)
                            .coerceIn(-1.0, 1.0)
                    )
                    val lon = lon0 + atan2(
                        dx, dz * cosLat0 - dy * sinLat0
                    )
                    var lonDeg = lon * 180.0 / PI
                    lonDeg = ((lonDeg + 540.0) % 360.0) - 180.0
                    val latDeg = lat * 180.0 / PI
                    val bx = ((lonDeg + 180.0) / 360.0 *
                        (surface.width - 1)).toInt()
                        .coerceIn(0, surface.width - 1)
                    val by = ((90.0 - latDeg) / 180.0 *
                        (surface.height - 1)).toInt()
                        .coerceIn(0, surface.height - 1)
                    var col = surface.getPixel(bx, by)
                    // limb shading
                    val shade = 0.55f + 0.45f * dz.toFloat()
                    col = Color.rgb(
                        (Color.red(col) * shade).toInt(),
                        (Color.green(col) * shade).toInt(),
                        (Color.blue(col) * shade).toInt()
                    )
                    paint.color = col
                    canvas.drawRect(
                        px.toFloat(), py.toFloat(),
                        px + step.toFloat(),
                        py + step.toFloat(), paint
                    )
                }
                px += step
            }
            py += step
        }
        // labels (front face only, tiered + de-collided;
        // real GeoNames pack when downloaded, v6.505.0)
        val labels = Earth1to1.pickLabels(
            Earth1to1.places,
            Earth1to1.PlaceTier.CONTINENT,
            centerLon, centerLat, 170.0
        )
        for (p in labels) {
            val s = project(p.lon, p.lat, cx, cy, r)
                ?: continue
            paint.color = 0xFFFFD54F.toInt()
            canvas.drawCircle(s[0], s[1], 4f, paint)
            canvas.drawText(p.name, s[0] + 8f, s[1] + 8f,
                textPaint)
        }
        // picked marker
        project(pickedLon, pickedLat, cx, cy, r)?.let { s ->
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            paint.color = 0xFFFF5252.toInt()
            canvas.drawCircle(s[0], s[1], 14f, paint)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(s[0], s[1], 4f, paint)
        }
    }

    private fun project(
        lonDeg: Double, latDeg: Double,
        cx: Float, cy: Float, r: Float
    ): FloatArray? {
        val lon = lonDeg * PI / 180.0
        val lat = latDeg * PI / 180.0
        val lon0 = centerLon * PI / 180.0
        val lat0 = centerLat * PI / 180.0
        val cosc = sin(lat0) * sin(lat) +
            cos(lat0) * cos(lat) * cos(lon - lon0)
        if (cosc < 0.12) return null
        val x = cx + r * (cos(lat) * sin(lon - lon0)).toFloat()
        val y = cy - r * (cos(lat0) * sin(lat) -
            sin(lat0) * cos(lat) * cos(lon - lon0)).toFloat()
        return floatArrayOf(x, y)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x; lastY = event.y
                downX = event.x; downY = event.y
                moved = 0f
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                moved += kotlin.math.abs(dx) +
                    kotlin.math.abs(dy)
                centerLon -= dx * 0.35
                centerLat = (centerLat + dy * 0.35)
                    .coerceIn(-80.0, 80.0)
                centerLon = ((centerLon + 540.0) % 360.0) - 180.0
                lastX = event.x; lastY = event.y
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                if (moved < 12f) pickAt(event.x, event.y)
                parent?.requestDisallowInterceptTouchEvent(false)
            }
            MotionEvent.ACTION_CANCEL ->
                parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    private fun pickAt(px: Float, py: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * 0.46f
        val dx = ((px - cx) / r).toDouble()
        val dy = ((cy - py) / r).toDouble()
        val d2 = dx * dx + dy * dy
        if (d2 > 1.0) return
        val dz = sqrt(1.0 - d2)
        val lat0 = centerLat * PI / 180.0
        val lat = asin(
            (dy * cos(lat0) + dz * sin(lat0))
                .coerceIn(-1.0, 1.0)
        )
        val lon = centerLon * PI / 180.0 + atan2(
            dx, dz * cos(lat0) - dy * sin(lat0)
        )
        pickedLat = lat * 180.0 / PI
        pickedLon = ((lon * 180.0 / PI + 540.0) % 360.0) - 180.0
        invalidate()
        onPick?.invoke(pickedLon, pickedLat)
    }
}
