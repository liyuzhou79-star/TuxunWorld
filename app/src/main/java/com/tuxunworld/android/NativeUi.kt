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
 * HUD, main menu and (since v0.7.0) the settings / save list / inventory /
 * crafting / pause panels are drawn and hit-tested in C++ (OpenGL ES).
 * Chinese text is pre-rendered here into label atlas textures that the
 * native side samples; block faces sample the world texture atlas.
 * Arbitrary strings (save names, sizes, recipe costs) go through a
 * dynamic label atlas rebuilt whenever panel data changes.
 * If the library cannot load, [loaded] stays false and the Kotlin UI
 * keeps working exactly as before.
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

    /** Degrade to the Kotlin UI for this session (hotfix guard). */
    fun disable() {
        ready = false
    }

    external fun nativeVersion(): String
    external fun nativeInit(atlasTex: Int, labelTex: Int)
    external fun nativeResize(width: Int, height: Int, density: Float)
    external fun nativeSetFontScale(scale: Float)
    external fun nativeDrawHud(
        fly: Boolean, selected: Int, creative: Boolean,
        joyX: Float, joyForward: Float, sprint: Boolean, pressedMask: Int,
        joyScale: Float, joyAlpha: Float, items: IntArray, counts: IntArray,
        health: Int, air: Float, hurtFlash: Float,
        // v0.9.0: per-slot durability fraction (-1 = none), minimap.
        durability: FloatArray, minimapColors: IntArray, minimapMode: Int,
        yaw: Float, markerDx: Float, markerDz: Float, sleepFade: Float,
        hunger: Int, buttonScale: Float, hotbarAlpha: Float,
        layout: FloatArray,
        // v1.19.0: experience level (-1 hides the bar) + progress.
        xpLevel: Int, xpFraction: Float
    )

    external fun nativeDrawMenu(hasSave: Boolean)
    external fun nativeTouchHud(
        action: Int, pointerId: Int, x: Float, y: Float, selected: Int
    ): Int

    external fun nativeHudState(out: FloatArray)
    external fun nativeTouchMenu(
        action: Int, x: Float, y: Float, hasSave: Boolean
    ): Int

    // ---- generic native panel (settings/saves/inventory/craft/pause) ----

    external fun nativePanelSet(
        kind: Int, titleLabel: Int, subtitleDyn: Int,
        totalRows: Int, windowStart: Int,
        footer0: Int, footer1: Int,
        types: IntArray, items: IntArray, counts: IntArray,
        labels: IntArray, dyn1: IntArray, dyn2: IntArray,
        values: FloatArray, flags: IntArray,
        dynWidths: FloatArray, restoreScroll: Float
    )

    external fun nativePanelSetDynTex(tex: Int)
    external fun nativePanelDraw()
    external fun nativePanelTouch(action: Int, x: Float, y: Float): Int
    external fun nativePanelState(out: FloatArray)
    external fun nativePanelClose()

    /** One panel row; see tuxunui.cpp for the type/flag meanings. */
    class PanelRow(
        val type: Int,
        val item: Int = 0,
        val count: Int = 0,
        val label: Int = -1,
        val dyn1: Int = -1,
        val dyn2: Int = -1,
        val value: Float = 0f,
        val flags: Int = FLAG_ENABLED
    )

    class PanelData(
        val kind: Int,
        val titleLabel: Int,
        val subtitleDyn: Int,
        val totalRows: Int,
        val windowStart: Int,
        val footer0: Int,
        val footer1: Int,
        val rows: List<PanelRow>,
        val dynTexts: List<String>,
        val restoreScroll: Float = -1f
    )

    const val PANEL_SETTINGS = 1
    const val PANEL_SAVES = 2
    const val PANEL_INVENTORY = 3
    const val PANEL_CRAFT = 4
    const val PANEL_PAUSE = 5
    const val PANEL_ENCHANT = 6

    const val ROW_BUTTON = 0
    const val ROW_SLIDER = 1
    const val ROW_TOGGLE = 2
    const val ROW_ITEM = 3
    const val ROW_RECIPE = 4
    const val ROW_SAVE = 5
    const val ROW_TEXT = 6
    const val ROW_CYCLE = 7
    const val ROW_TABS = 8
    const val ROW_PREVIEW = 9
    const val ROW_HOTBAR = 10

    const val FLAG_ENABLED = 1
    const val FLAG_PRIMARY = 2
    const val FLAG_ON = 4

    @Volatile
    private var pendingPanel: PanelData? = null

    /** Queue panel data; applied atomically on the GL thread. */
    fun queuePanel(data: PanelData) {
        pendingPanel = data
    }

    fun clearPendingPanel() {
        pendingPanel = null
    }

    /** GL thread: upload the dynamic atlas and hand the panel to C++. */
    fun applyPendingPanelOnGlThread() {
        val data = pendingPanel ?: return
        pendingPanel = null
        if (!loaded) return
        try {
            val (tex, widths) = uploadDynamicTexture(data.dynTexts)
            nativePanelSetDynTex(tex)
            val n = data.rows.size
            nativePanelSet(
                data.kind, data.titleLabel, data.subtitleDyn,
                data.totalRows, data.windowStart,
                data.footer0, data.footer1,
                IntArray(n) { data.rows[it].type },
                IntArray(n) { data.rows[it].item },
                IntArray(n) { data.rows[it].count },
                IntArray(n) { data.rows[it].label },
                IntArray(n) { data.rows[it].dyn1 },
                IntArray(n) { data.rows[it].dyn2 },
                FloatArray(n) { data.rows[it].value },
                IntArray(n) { data.rows[it].flags },
                widths, data.restoreScroll
            )
        } catch (e: Throwable) {
            ready = false
        }
    }

    fun initOnGlThread(atlasTex: Int) {
        if (!loaded) return
        // Dynamic label handle belongs to the old surface
        // generation (v1.75.0): reusing it in a fresh context
        // can name the world atlas texture, and uploading the
        // mostly-transparent label atlas into it turns every
        // block transparent. Force a fresh handle.
        dynTexId = 0
        lastDynTexts = emptyList()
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

    fun setFontScale(scale: Float) {
        if (!loaded) return
        try {
            nativeSetFontScale(scale)
        } catch (e: Throwable) {
            // Older library without the symbol: keep default size.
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

    // Fixed label atlas: 6 columns, 256x96 cells (202 labels, 34 rows).
    // Order must match the Label enum in tuxunui.cpp; append only.
    val LABELS = listOf(
        "跳", "降", "挖", "放", "飞", "停", "包", "合", "疾跑", "∞",
        "草方块", "泥土", "石头", "沙子", "原木", "树叶", "木板", "玻璃",
        "砖块", "水", "煤矿石", "水晶矿石", "基岩", "沙砾", "雪块",
        "石砖", "金矿石", "工作台",
        "木棍", "木镐", "石镐", "木斧", "石斧",
        "图寻世界", "方块沙盒，挖矿盖房", "继续游戏", "存档列表",
        "开始新世界", "设置", "玩法说明", "关于", "v1.3.0 · 免费开源",
        "0", "1", "2", "3", "4", "5", "6", "7", "8", "9",
        "飞行开", "合成", "背包", "暂停",
        // v0.7.0 panels (56..)
        "关闭", "新建世界", "改名", "删除", "已暂停", "回到出生点",
        "保存并回主菜单", "视距（区块）", "视角灵敏度", "音量",
        "摇杆大小", "摇杆透明度", "静音", "显示帧率", "帧率上限",
        "渲染分辨率", "高帧更耗电、更发热",
        "模式：生存（放方块消耗数量）", "模式：创造（放方块不消耗）",
        "点一个方块或工具，换进快捷栏", "点一行合成一次，材料从背包里扣",
        "材料不够", "开", "关",
        // v0.8.0 new blocks (80..)
        "仙人掌", "砂岩", "冰块",
        // v0.9.0 (83..)
        "床", "北",
        // v1.0.0 (85..)
        "丛林草", "浆果丛", "浆果", "浆果面包",
        // v1.5.0-v1.7.0 blocks that used to fall back to the stick label,
        // then farming (v1.8.0). Append only; indices 89..
        "羊毛", "木楼梯", "木半砖", "木栅栏", "木门", "火把",
        "石楼梯", "石半砖", "石墙", "宝箱",
        "耕地", "湿润耕地", "浆果幼苗", "浆果苗", "成熟浆果",
        "小麦幼苗", "小麦苗", "成熟小麦",
        "木锄", "石锄", "浆果种子", "小麦种子", "小麦", "面包",
        // v1.12.0 fishing + iron (113..)
        "铁矿石", "钓鱼竿", "鲜鱼", "熟鱼", "铁锭", "铁镐", "铁斧", "铁锄",
        // v1.13.0 tree variety (121..)
        "深绿树叶", "浅绿树叶", "小花", "草丛",
        // v1.15.0 ecology (125..)
        "红蘑菇", "棕蘑菇", "黄花", "蓝花", "枯灌木", "芦苇",
        // v1.18.0 waterfall (131..)
        "瀑布水帘",
        // v1.19.0 enchanting (132..)
        "附魔台", "附魔",
        // v1.20.0 star-sand dimension (134..)
        "星门", "星砂", "熔纹岩", "熔晶矿石", "熔岩", "熔晶块", "熔晶",
        // v1.23.0 star-glow signal blocks (141..)
        "星辉线", "星辉开关", "星辉压力板", "星辉灯",
        // v1.24.0 rainforest blocks (145..)
        "藤蔓", "雨林草", "大叶植物", "雨林花",
        "樱花叶", "竹子", "返回",
        // v1.26.0 pistons (152..)
        "活塞", "黏性活塞",
        // v1.27.0 rails + minecart (154..)
        "轨道", "动力轨", "矿车",
        // v1.30.0 building blocks (157..)
        "红羊毛", "蓝羊毛", "黄羊毛", "绿羊毛", "砖瓦",
        "瓦顶楼梯", "木窗", "石柱", "木梁", "灯笼",
        // v1.36.0 building blocks II (167..)
        "红地毯", "蓝地毯", "篱笆门", "烟囱砖", "青玻璃", "粉玻璃",
        // v1.38.0 building blocks III (173..)
        "书架", "画框", "花盆", "砖楼梯",
        // v1.40.0 building blocks IV (177..)
        "木桌", "木椅", "长凳",
        // v1.42.0 building blocks V (180..)
        "柜子", "苔石墙", "砖墙", "原木台阶",
        // v1.44.0 building blocks VI (184..)
        "黄地毯", "绿地毯", "紫地毯", "白地毯",
        // v1.46.0 building blocks VII (188..)
        "苔纹石砖",
        // v1.47.0 building blocks VIII (189..)
        "蓝纹石砖",
        // v1.49.0 building blocks IX (190..)
        "枫木台阶",
        // v1.51.0 building blocks X (191..)
        "展示柜",
        // v1.53.0 building blocks XI (192..)
        "青石台阶",
        // v1.55.0 building blocks XII (193..)
        "樱木台阶",
        // v1.57.0 building blocks XIII (194..)
        "石砖台阶",
        // v1.59.0 building blocks XIV (195..)
        "竹木台阶",
        // v1.61.0 building blocks XV (196..)
        "苔纹台阶",
        // v1.63.0 building blocks XVI (197..)
        "蓝纹台阶",
        // v1.65.0 building blocks XVII (198..)
        "沙岩台阶",
        // v1.67.0 building blocks XVIII (199..)
        "玄武岩台阶",
        // v1.69.0 building blocks XIX (200..)
        "木遮阳篷",
        // v1.71.0 building blocks XX (201..)
        "石栏杆",
        // v1.78.0 building blocks XXI (202..)
        "木拱桥面"
    )

    // Label indices used from Kotlin when building panels.
    const val L_CLOSE = 56
    const val L_BACK = 151
    const val L_NEW_SAVE = 57
    const val L_PAUSED = 60
    const val L_RESPAWN = 61
    const val L_SAVE_HOME = 62
    const val L_VIEW_DIST = 63
    const val L_SENSITIVITY = 64
    const val L_VOLUME = 65
    const val L_JOY_SIZE = 66
    const val L_JOY_ALPHA = 67
    const val L_MUTE = 68
    const val L_SHOW_FPS = 69
    const val L_FPS_CAP = 70
    const val L_RENDER_SCALE = 71
    const val L_FPS_NOTE = 72
    const val L_MODE_SURVIVAL = 73
    const val L_MODE_CREATIVE = 74
    const val L_BAG_HINT = 75
    const val L_CRAFT_HINT = 76
    const val L_NOT_ENOUGH = 77
    const val L_CONTINUE = 35
    const val L_SETTINGS = 38
    const val L_HELP = 39
    const val L_CRAFT_FULL = 53
    const val L_BAG_FULL = 54
    const val L_ENCHANT = 133

    private fun uploadLabelTexture(): Int {
        val cols = 6
        val cellW = 256
        val cellH = 96
        val rows = (LABELS.size + cols - 1) / cols
        val bitmap = Bitmap.createBitmap(cols * cellW, rows * cellH, Bitmap.Config.ARGB_8888)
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
        val tex = uploadBitmap(bitmap)
        bitmap.recycle()
        return tex
    }

    // Dynamic atlas: 4 columns, 512x48 cells, 2048x1536 (128 strings).
    // Text is left-aligned; widths[i] is the used fraction of the cell.
    // Incremental since v1.87.0: identical text uploads nothing,
    // a few changed cells redraw + partial-upload only those
    // cells, anything else rebuilds. Tapping a bag cell or
    // flipping a settings toggle used to repaint and re-upload
    // the whole 2048x1536 atlas every time.
    private var dynTexId = 0
    private var dynBitmap: Bitmap? = null
    private var lastDynTexts: List<String> = emptyList()
    private var lastDynWidths: FloatArray = FloatArray(1)

    private fun dynPaint(): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.LEFT
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setShadowLayer(3f, 0f, 2f, Color.BLACK)
        }

    /** Draw one cell; returns its used width fraction. */
    private fun drawDynCell(
        canvas: Canvas, paint: Paint, index: Int, text: String
    ): Float {
        val cols = 4
        val cellW = 512
        val cellH = 48
        val x = (index % cols) * cellW + 10f
        val cy = (index / cols) * cellH + cellH / 2f
        var size = 34f
        paint.textSize = size
        while (paint.measureText(text) > cellW - 20 && size > 16f) {
            size -= 2f
            paint.textSize = size
        }
        val baseline = cy - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, x, baseline, paint)
        return ((paint.measureText(text) + 20f) / cellW)
            .coerceIn(0.05f, 1f)
    }

    private fun uploadDynamicTexture(texts: List<String>): Pair<Int, FloatArray> {
        val cols = 4
        val cellW = 512
        val cellH = 48
        val rows = 32
        val capped = texts.take(cols * rows)
        val plan = if (dynTexId == 0 || dynBitmap == null) {
            DynTextPlan.Plan.Full
        } else {
            DynTextPlan.plan(lastDynTexts, capped)
        }
        when (plan) {
            is DynTextPlan.Plan.None -> {
                return dynTexId to lastDynWidths
            }
            is DynTextPlan.Plan.Partial -> {
                val bitmap = dynBitmap!!
                val canvas = Canvas(bitmap)
                val paint = dynPaint()
                val clear = Paint().apply {
                    xfermode = android.graphics.PorterDuffXfermode(
                        android.graphics.PorterDuff.Mode.CLEAR
                    )
                }
                val widths = lastDynWidths.copyOf()
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, dynTexId)
                for (index in plan.cells) {
                    val cx = (index % cols) * cellW
                    val cy = (index / cols) * cellH
                    canvas.drawRect(
                        cx.toFloat(), cy.toFloat(),
                        (cx + cellW).toFloat(),
                        (cy + cellH).toFloat(), clear
                    )
                    widths[index] = drawDynCell(
                        canvas, paint, index, capped[index]
                    )
                    val cell = Bitmap.createBitmap(
                        bitmap, cx, cy, cellW, cellH
                    )
                    GLUtils.texSubImage2D(
                        GLES30.GL_TEXTURE_2D, 0, cx, cy, cell
                    )
                    cell.recycle()
                }
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
                lastDynTexts = capped
                lastDynWidths = widths
                return dynTexId to widths
            }
            is DynTextPlan.Plan.Full -> {
                val bitmap = dynBitmap ?: Bitmap.createBitmap(
                    cols * cellW, rows * cellH,
                    Bitmap.Config.ARGB_8888
                ).also { dynBitmap = it }
                bitmap.eraseColor(Color.TRANSPARENT)
                val canvas = Canvas(bitmap)
                val paint = dynPaint()
                val widths = FloatArray(maxOf(1, capped.size))
                capped.forEachIndexed { index, text ->
                    widths[index] = drawDynCell(
                        canvas, paint, index, text
                    )
                }
                val tex = uploadBitmap(bitmap, reuse = dynTexId)
                dynTexId = tex
                lastDynTexts = capped
                lastDynWidths = widths
                return tex to widths
            }
        }
    }

    private fun uploadBitmap(bitmap: Bitmap, reuse: Int = 0): Int {
        var id = reuse
        if (id == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            id = ids[0]
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE
        )
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return id
    }
}
