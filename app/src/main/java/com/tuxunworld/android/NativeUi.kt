package com.tuxunworld.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES30
import android.opengl.GLUtils

/**
 * Bridge to the C++ UI library (libtuxunui.so).
 *
 * HUD and main-menu drawing + touch hit-testing live in C++ (OpenGL ES).
 * Chinese text is pre-rendered here into a label atlas texture that the
 * native side samples; block faces sample the world texture atlas.
 * If the library cannot load, [loaded] stays false and the Kotlin HUD /
 * menu keep working exactly as before.
 */
object NativeUi {
    val loaded: Boolean = try {
        System.loadLibrary("tuxunui")
        true
    } catch (e: Throwable) {
        false
    }

    /** True once the GL surface handed textures to the native side. */
    @Volatile
    var ready: Boolean = false
        private set

    var onReady: (() -> Unit)? = null

    external fun nativeVersion(): String
    external fun nativeInit(atlasTex: Int, labelTex: Int)
    external fun nativeResize(width: Int, height: Int, density: Float)
    external fun nativeDrawHud(
        fly: Boolean, selected: Int, creative: Boolean,
        joyX: Float, joyForward: Float, sprint: Boolean, pressedMask: Int,
        joyScale: Float, joyAlpha: Float, items: IntArray, counts: IntArray
    )

    external fun nativeDrawMenu(hasSave: Boolean)
    external fun nativeTouchHud(
        action: Int, pointerId: Int, x: Float, y: Float, selected: Int
    ): Int

    external fun nativeHudState(out: FloatArray)
    external fun nativeTouchMenu(
        action: Int, x: Float, y: Float, hasSave: Boolean
    ): Int

    fun initOnGlThread(atlasTex: Int) {
        if (!loaded) return
        try {
            val labelTex = uploadLabelTexture()
            nativeInit(atlasTex, labelTex)
            val first = !ready
            ready = true
            if (first) onReady?.invoke()
        } catch (e: Throwable) {
            ready = false
        }
    }

    fun resize(width: Int, height: Int, density: Float) {
        if (!loaded) return
        try {
            nativeResize(width, height, density)
        } catch (e: Throwable) {
            ready = false
        }
    }

    // Label atlas: 6 columns, 256x96 cells, 1536x960. Order must match
    // the Label enum in tuxunui.cpp.
    private val LABELS = listOf(
        "跳", "降", "挖", "放", "飞", "停", "包", "合", "疾跑", "∞",
        "草方块", "泥土", "石头", "沙子", "原木", "树叶", "木板", "玻璃",
        "砖块", "水", "煤矿石", "水晶矿石", "基岩", "沙砾", "雪块",
        "石砖", "金矿石", "工作台",
        "木棍", "木镐", "石镐", "木斧", "石斧",
        "图寻世界", "方块沙盒，挖矿盖房", "继续游戏", "存档列表",
        "开始新世界", "设置", "玩法说明", "关于", "v0.6.0 · 免费开源",
        "0", "1", "2", "3", "4", "5", "6", "7", "8", "9",
        "飞行开", "合成", "背包", "暂停"
    )

    private fun uploadLabelTexture(): Int {
        val cols = 6
        val cellW = 256
        val cellH = 96
        val rows = (LABELS.size + cols - 1) / cols
        val bitmap = Bitmap.createBitmap(
            cols * cellW, rows * cellH, Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setShadowLayer(4f, 0f, 2f, Color.BLACK)
        }
        LABELS.forEachIndexed { index, text ->
            val cx = (index % cols) * cellW + cellW / 2f
            val cy = (index / cols) * cellH + cellH / 2f
            var size = 52f
            paint.textSize = size
            while (paint.measureText(text) > cellW - 24 && size > 18f) {
                size -= 4f
                paint.textSize = size
            }
            val baseline = cy - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(text, cx, baseline, paint)
        }
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER,
            GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER,
            GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S,
            GLES30.GL_CLAMP_TO_EDGE
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T,
            GLES30.GL_CLAMP_TO_EDGE
        )
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return ids[0]
    }
}
