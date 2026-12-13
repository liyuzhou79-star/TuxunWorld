package com.tuxunworld.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.text.Editable
import android.text.TextWatcher
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.view.ViewGroup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

class MainActivity : Activity() {
    private lateinit var glView: GLSurfaceView
    private lateinit var renderer: Renderer
    private lateinit var state: GameState
    private lateinit var menuOverlay: FrameLayout
    private lateinit var menuTouchView: View
    private lateinit var hudOverlay: FrameLayout
    private lateinit var pauseOverlay: FrameLayout
    private lateinit var inventoryOverlay: FrameLayout
    private lateinit var inventoryGrid: LinearLayout
    private lateinit var craftOverlay: FrameLayout
    private lateinit var craftList: LinearLayout
    private lateinit var modeButton: Button
    private lateinit var pickupToast: TextView
    private lateinit var hudView: HudView
    private lateinit var settingsOverlay: FrameLayout
    private lateinit var savesOverlay: FrameLayout
    private lateinit var saveListView: ListView
    private lateinit var saveSearch: EditText
    private lateinit var saveTotalText: TextView
    private lateinit var infoText: TextView
    private lateinit var targetText: TextView
    private lateinit var digBar: ProgressBar
    private lateinit var continueButton: Button
    private lateinit var saveStore: SaveStore
    private var saveEntries: List<SaveEntry> = emptyList()
    private var filteredSaves: List<SaveEntry> = emptyList()
    private var currentSaveId: String? = null
    private var currentSaveName: String = "世界1"
    // Settings values (persisted).
    private var settingVolume = 0.9f
    private var settingMuted = false
    private val handler = Handler(Looper.getMainLooper())
    private var saveScheduled = false
    private var hasSave = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radiusDp: Int = 14, strokeColor: Int = 0, strokeDp: Int = 0): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = dp(radiusDp).toFloat()
        d.setColor(color)
        if (strokeDp > 0) d.setStroke(dp(strokeDp), strokeColor)
        return d
    }

    private fun circle(color: Int): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(color)
        d.setStroke(dp(2), 0x66FFFFFF)
        return d
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE

        saveStore = SaveStore(File(filesDir, "saves"))
        val world = World(DEFAULT_SEED)
        state = GameState(world)
        renderer = Renderer(state)
        renderer.onEdit = { scheduleSave() }
        renderer.onBreak = { SoundFx.playBreak(); runOnUiThread { glView.performHapticFeedback(1) } }
        renderer.onPlace = {
            SoundFx.playPlace()
            runOnUiThread { glView.performHapticFeedback(1); updateHotbar() }
        }
        renderer.onPickup = { item ->
            SoundFx.playPickup()
            runOnUiThread {
                updateHotbar()
                showPickupToast("+1 " + itemName(item))
                scheduleSave()
            }
        }
        renderer.onStep = { SoundFx.playStep() }
        renderer.onJump = { SoundFx.playJump() }
        renderer.onSplash = { SoundFx.playSplash() }
        renderer.onPlaceDenied = { item ->
            SoundFx.playDenied()
            runOnUiThread {
                showPickupToast(
                    if (item > 100) itemName(item) + "不能当方块放，选中它挖方块更快"
                    else "没有" + itemName(item) + "了，挖一点或开创造模式"
                )
            }
        }

        state.uiDensity = resources.displayMetrics.density
        NativeUi.onReady = {
            runOnUiThread {
                if (!state.playing) showMenu()
            }
        }
        glView = GLSurfaceView(this)
        glView.setEGLContextClientVersion(3)
        glView.preserveEGLContextOnPause = true
        glView.setRenderer(renderer)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

        val root = FrameLayout(this)
        root.addView(glView, FrameLayout.LayoutParams(-1, -1))
        hudOverlay = buildHud()
        root.addView(hudOverlay, FrameLayout.LayoutParams(-1, -1))
        menuOverlay = buildMenu()
        root.addView(menuOverlay, FrameLayout.LayoutParams(-1, -1))
        menuTouchView = buildMenuTouch()
        root.addView(menuTouchView, FrameLayout.LayoutParams(-1, -1))
        menuTouchView.visibility = View.GONE
        pauseOverlay = buildPause()
        root.addView(pauseOverlay, FrameLayout.LayoutParams(-1, -1))
        inventoryOverlay = buildInventory()
        root.addView(inventoryOverlay, FrameLayout.LayoutParams(-1, -1))
        craftOverlay = buildCraft()
        root.addView(craftOverlay, FrameLayout.LayoutParams(-1, -1))
        loadSettings()
        settingsOverlay = buildSettings()
        root.addView(settingsOverlay, FrameLayout.LayoutParams(-1, -1))
        savesOverlay = buildSaves()
        root.addView(savesOverlay, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        migrateLegacySave()
        refreshSaveEntries()
        hudOverlay.visibility = View.GONE
        pauseOverlay.visibility = View.GONE
        inventoryOverlay.visibility = View.GONE
        craftOverlay.visibility = View.GONE
        settingsOverlay.visibility = View.GONE
        savesOverlay.visibility = View.GONE
        handler.post(infoTicker)
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
    }

    override fun onPause() {
        super.onPause()
        if (state.playing) saveGame()
        glView.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            savesOverlay.visibility == View.VISIBLE -> closeSaves()
            settingsOverlay.visibility == View.VISIBLE -> closeSettings()
            craftOverlay.visibility == View.VISIBLE -> closeCraft()
            inventoryOverlay.visibility == View.VISIBLE -> closeInventory()
            pauseOverlay.visibility == View.VISIBLE -> resumeGame()
            state.playing -> pauseGame()
            else -> super.onBackPressed()
        }
    }

    // ---- menu ---------------------------------------------------------------

    private fun menuButton(text: String, primary: Boolean = false): Button {
        val b = Button(this)
        b.text = text
        b.textSize = 19f
        b.setTextColor(Color.WHITE)
        b.isAllCaps = false
        b.background = rounded(if (primary) 0xE63E8E41.toInt() else 0xCC1E3A4A.toInt(), 16, 0x55FFFFFF, 1)
        b.stateListAnimator = null
        val lp = LinearLayout.LayoutParams(dp(300), dp(58))
        lp.topMargin = dp(12)
        b.layoutParams = lp
        return b
    }

    private fun buildMenu(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x33000000)

        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.gravity = Gravity.CENTER_HORIZONTAL
        panel.setPadding(dp(36), dp(24), dp(36), dp(28))
        panel.background = rounded(0xD9122433.toInt(), 24, 0x44FFFFFF, 1)

        val title = TextView(this)
        title.text = "TuxunWorld"
        title.textSize = 42f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        val subtitle = TextView(this)
        subtitle.text = "图寻世界 · 方块沙盒，挖矿盖房"
        subtitle.textSize = 16f
        subtitle.setTextColor(0xFFBFE3F2.toInt())
        subtitle.gravity = Gravity.CENTER
        panel.addView(subtitle)

        continueButton = menuButton("继续游戏", primary = true)
        continueButton.setOnClickListener { onMenuButton(0) }
        panel.addView(continueButton)

        val savesButton = menuButton("存档列表")
        savesButton.setOnClickListener { onMenuButton(1) }
        panel.addView(savesButton)

        val newButton = menuButton("开始新世界")
        newButton.setOnClickListener { onMenuButton(2) }
        panel.addView(newButton)

        val settingsButton = menuButton("设置")
        settingsButton.setOnClickListener { onMenuButton(3) }
        panel.addView(settingsButton)

        val helpButton = menuButton("玩法说明")
        helpButton.setOnClickListener { onMenuButton(4) }
        panel.addView(helpButton)

        val aboutButton = menuButton("关于")
        aboutButton.setOnClickListener { onMenuButton(5) }
        panel.addView(aboutButton)

        val version = TextView(this)
        version.text = "v0.6.0 · 免费开源"
        version.textSize = 13f
        version.setTextColor(0x99FFFFFF.toInt())
        version.gravity = Gravity.CENTER
        val vlp = LinearLayout.LayoutParams(-2, -2)
        vlp.topMargin = dp(16)
        version.layoutParams = vlp
        panel.addView(version)

        val scroll = ScrollView(this)
        scroll.addView(panel)
        val lp = FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)
        lp.leftMargin = dp(16)
        lp.rightMargin = dp(16)
        lp.topMargin = dp(12)
        lp.bottomMargin = dp(12)
        overlay.addView(scroll, lp)
        return overlay
    }

    /** Main-menu actions, shared by the C++ menu and the Kotlin fallback. */
    private fun onMenuButton(index: Int) {
        SoundFx.playClick()
        when (index) {
            0 -> {
                val latest = saveEntries.firstOrNull()
                if (latest != null && loadSave(latest)) startPlaying()
            }
            1 -> openSaves()
            2 -> {
                if (saveEntries.size >= SaveStore.MAX_SAVES) {
                    AlertDialog.Builder(this)
                        .setTitle("存档已满")
                        .setMessage(
                            "存档最多 ${SaveStore.MAX_SAVES} 个，先删掉一些旧存档再新建。"
                        )
                        .setPositiveButton("知道了", null)
                        .show()
                } else {
                    newGame()
                }
            }
            3 -> openSettings()
            4 -> showHelp()
            5 -> showAbout()
        }
    }

    /** Show the main menu: C++ drawn when native UI is ready, else Kotlin. */
    private fun showMenu() {
        if (NativeUi.ready) {
            menuOverlay.visibility = View.GONE
            menuTouchView.visibility = View.VISIBLE
        } else {
            menuTouchView.visibility = View.GONE
            menuOverlay.visibility = View.VISIBLE
        }
    }

    private fun hideMenu() {
        menuOverlay.visibility = View.GONE
        menuTouchView.visibility = View.GONE
    }

    /** Transparent touch catcher forwarding menu taps to the C++ hit test. */
    private fun buildMenuTouch(): View {
        val view = View(this)
        view.setOnTouchListener { _, event ->
            if (state.playing) return@setOnTouchListener false
            try {
                val action = when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> 0
                    MotionEvent.ACTION_MOVE -> 1
                    MotionEvent.ACTION_UP -> 2
                    MotionEvent.ACTION_CANCEL -> 3
                    else -> -1
                }
                if (action >= 0) {
                    val code = NativeUi.nativeTouchMenu(
                        action, event.x, event.y, state.hasSaveUi
                    )
                    if (code > 0) onMenuButton(code - 1)
                }
            } catch (e: Throwable) {
                // Native menu died: bring back the Kotlin menu.
                menuTouchView.visibility = View.GONE
                menuOverlay.visibility = View.VISIBLE
            }
            true
        }
        return view
    }

    private fun buildPause(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x88000000.toInt())
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.gravity = Gravity.CENTER_HORIZONTAL
        panel.setPadding(dp(36), dp(24), dp(36), dp(28))
        panel.background = rounded(0xE6122433.toInt(), 24, 0x44FFFFFF, 1)

        val title = TextView(this)
        title.text = "已暂停"
        title.textSize = 30f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        val resume = menuButton("继续游戏", primary = true)
        resume.setOnClickListener { resumeGame() }
        panel.addView(resume)

        val settings = menuButton("设置")
        settings.setOnClickListener { openSettings() }
        panel.addView(settings)

        val respawn = menuButton("回到出生点")
        respawn.setOnClickListener {
            state.px = state.world.spawnX()
            state.pz = state.world.spawnZ()
            state.py = state.world.spawnY()
            state.vx = 0f; state.vy = 0f; state.vz = 0f
            saveGame()
            resumeGame()
        }
        panel.addView(respawn)

        val help = menuButton("玩法说明")
        help.setOnClickListener { showHelp() }
        panel.addView(help)

        val home = menuButton("保存并回主菜单")
        home.setOnClickListener {
            saveGame()
            state.playing = false
            state.frozen = false
            pauseOverlay.visibility = View.GONE
            hudOverlay.visibility = View.GONE
            showMenu()
            refreshSaveEntries()
        }
        panel.addView(home)

        val scroll = ScrollView(this)
        scroll.addView(panel)
        overlay.addView(scroll, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        return overlay
    }

    private fun showHelp() {
        val text = """
            左下摇杆移动，另一根手指拖动屏幕转动视角——两只手可以同时操作，挖、放、跳也能同时按。
            摇杆往前推满自动疾跑（摇杆会变橙），不用再按疾跑键；飞行时推满同样加速。
            「跳」跳跃；掉进水里会自动浮起来，按住「跳」游得更快，贴着岸边能爬上岸。实在卡住，暂停里有「回到出生点」。
            右上角「飞行」开关飞行模式：飞行时「跳」上升、「降」下降。
            准星对准方块，按住「挖」把它挖掉（石头类要按久一点，看准星下面的进度条）；点「放」放方块，按住连放。
            挖掉的方块掉在地上，走过去自动捡进背包；生存模式放方块消耗数量，创造模式不消耗（背包里切换）。
            右上角「合成」做木板、木棍、工作台和工具；选中镐挖石头矿石更快，选中斧砍木头更快。
            世界无限大：一直往前走，地形一直生成，没有边界。地下有煤、金和水晶矿石，挖开岸边水会往低处流。
            主菜单「存档列表」里每个世界单独存档，可改名、载入、删除，最多 10000 个；「设置」里能调视距、灵敏度、音量和摇杆。
            世界会自动保存：方块改动、背包、位置都会留着，退出重进还在。
        """.trimIndent()
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 17f
        tv.setTextColor(Color.WHITE)
        tv.setPadding(dp(24), dp(16), dp(24), dp(16))
        tv.setLineSpacing(0f, 1.35f)
        val scroll = ScrollView(this)
        scroll.addView(tv)
        AlertDialog.Builder(this)
            .setTitle("玩法说明")
            .setView(scroll)
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun showAbout() {
        AlertDialog.Builder(this)
            .setTitle("关于 TuxunWorld")
            .setMessage(
                "TuxunWorld（图寻世界）v0.6.0\n\n" +
                    "一款方块沙盒游戏：程序生成的海岛世界，挖矿、盖房子、看日出日落。\n\n" +
                    "代码与贴图全部原创，贴图由程序现场生成。\n" +
                    "免费开源，协议 GPLv3，源码见 GitHub 仓库 TuxunWorld。"
            )
            .setPositiveButton("好", null)
            .show()
    }

    // ---- HUD ------------------------------------------------------------------

    private fun buildHud(): FrameLayout {
        val hud = FrameLayout(this)

        // Self-drawn multi-touch HUD (joystick/buttons/hotbar/look).
        hudView = HudView(
            this, state,
            onAction = { role ->
                SoundFx.playClick()
                when (role) {
                    TouchRole.FLY -> {
                        state.fly = !state.fly
                        hudView.invalidate()
                    }
                    TouchRole.PAUSE -> pauseGame()
                    TouchRole.BAG -> openInventory()
                    TouchRole.CRAFT -> openCraft()
                    else -> Unit
                }
            },
            onHotbarTap = { index ->
                state.selected = index
                SoundFx.playClick()
                hudView.performHapticFeedback(1)
                hudView.invalidate()
            }
        )
        hud.addView(hudView, FrameLayout.LayoutParams(-1, -1))

        // Crosshair
        val cross = TextView(this)
        cross.text = "+"
        cross.textSize = 26f
        cross.setTextColor(0xE6FFFFFF.toInt())
        cross.gravity = Gravity.CENTER
        cross.setShadowLayer(3f, 0f, 0f, Color.BLACK)
        hud.addView(cross, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))

        // Target block name + dig progress, under the crosshair.
        val targetBox = LinearLayout(this)
        targetBox.orientation = LinearLayout.VERTICAL
        targetBox.gravity = Gravity.CENTER_HORIZONTAL
        targetText = TextView(this)
        targetText.textSize = 15f
        targetText.setTextColor(Color.WHITE)
        targetText.gravity = Gravity.CENTER
        targetText.setShadowLayer(3f, 0f, 0f, Color.BLACK)
        targetBox.addView(targetText)
        digBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        digBar.max = 100
        digBar.progress = 0
        digBar.visibility = View.INVISIBLE
        targetBox.addView(digBar, LinearLayout.LayoutParams(dp(110), dp(10)))
        val tbLp = FrameLayout.LayoutParams(dp(200), -2, Gravity.CENTER)
        tbLp.topMargin = dp(64)
        hud.addView(targetBox, tbLp)

        // Info top-left.
        infoText = TextView(this)
        infoText.textSize = 13f
        infoText.setTextColor(0xE6FFFFFF.toInt())
        infoText.setShadowLayer(3f, 0f, 0f, Color.BLACK)
        infoText.background = rounded(0x66000000, 10)
        infoText.setPadding(dp(10), dp(6), dp(10), dp(6))
        val infoLp = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START)
        infoLp.leftMargin = dp(12)
        infoLp.topMargin = dp(10)
        hud.addView(infoText, infoLp)

        // Pickup toast, floats up above the hotbar.
        pickupToast = TextView(this)
        pickupToast.textSize = 17f
        pickupToast.setTextColor(Color.WHITE)
        pickupToast.typeface = android.graphics.Typeface.DEFAULT_BOLD
        pickupToast.gravity = Gravity.CENTER
        pickupToast.setShadowLayer(4f, 0f, 0f, Color.BLACK)
        pickupToast.background = rounded(0xAA1E3A4A.toInt(), 12)
        pickupToast.setPadding(dp(14), dp(7), dp(14), dp(7))
        pickupToast.alpha = 0f
        val toastLp = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        toastLp.bottomMargin = dp(96)
        hud.addView(pickupToast, toastLp)
        return hud
    }

    private fun itemName(item: Int): String = Items.name(item)

    private fun rebuildHotbar() {
        if (::hudView.isInitialized) hudView.invalidate()
    }

    private fun updateHotbar() {
        if (::hudView.isInitialized) hudView.invalidate()
    }

    private fun showPickupToast(text: String) {
        pickupToast.animate().cancel()
        pickupToast.text = text
        pickupToast.alpha = 1f
        pickupToast.scaleX = 0.82f
        pickupToast.scaleY = 0.82f
        pickupToast.translationY = 0f
        pickupToast.animate().scaleX(1f).scaleY(1f).setDuration(130)
            .withEndAction {
                pickupToast.animate().alpha(0f)
                    .translationY(-dp(34).toFloat()).setDuration(750).start()
            }.start()
    }

    // ---- inventory panel ------------------------------------------------------

    private fun buildInventory(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x99000000.toInt())
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(22), dp(18), dp(22), dp(18))
        panel.background = rounded(0xE6122433.toInt(), 24, 0x44FFFFFF, 1)

        val title = TextView(this)
        title.text = "背包"
        title.textSize = 28f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        val hint = TextView(this)
        hint.text = "点一个方块或工具，把它换进当前选中的快捷栏格子"
        hint.textSize = 14f
        hint.setTextColor(0xFFBFE3F2.toInt())
        hint.gravity = Gravity.CENTER
        panel.addView(hint)

        modeButton = menuButton("模式：生存（放方块消耗数量）")
        modeButton.setOnClickListener {
            state.inventory.creative = !state.inventory.creative
            SoundFx.playClick()
            refreshInventory()
            updateHotbar()
            scheduleSave()
        }
        val modeLp = LinearLayout.LayoutParams(dp(420), dp(52))
        modeLp.topMargin = dp(12)
        modeLp.gravity = Gravity.CENTER_HORIZONTAL
        modeButton.layoutParams = modeLp
        panel.addView(modeButton)

        inventoryGrid = LinearLayout(this)
        inventoryGrid.orientation = LinearLayout.VERTICAL
        val gridScroll = ScrollView(this)
        gridScroll.addView(inventoryGrid)
        val gridLp = LinearLayout.LayoutParams(dp(560), dp(300))
        gridLp.topMargin = dp(14)
        panel.addView(gridScroll, gridLp)

        val close = menuButton("关闭", primary = true)
        close.setOnClickListener { closeInventory() }
        val closeLp = LinearLayout.LayoutParams(dp(300), dp(54))
        closeLp.topMargin = dp(14)
        closeLp.gravity = Gravity.CENTER_HORIZONTAL
        close.layoutParams = closeLp
        panel.addView(close)

        val scroll = ScrollView(this)
        scroll.addView(panel)
        val lp = FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)
        lp.leftMargin = dp(14)
        lp.rightMargin = dp(14)
        lp.topMargin = dp(10)
        lp.bottomMargin = dp(10)
        overlay.addView(scroll, lp)
        return overlay
    }

    private fun refreshInventory() {
        modeButton.text = if (state.inventory.creative) {
            "模式：创造（放方块不消耗）"
        } else {
            "模式：生存（放方块消耗数量）"
        }
        inventoryGrid.removeAllViews()
        val items = Blocks.NAMES.keys.map { it.toInt() }.sorted() + Items.ALL
        var row: LinearLayout? = null
        for ((index, item) in items.withIndex()) {
            if (index % 4 == 0) {
                row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                inventoryGrid.addView(row)
            }
            val cell = FrameLayout(this)
            cell.background = rounded(0x33FFFFFF, 12)
            val swatch = BlockIconView(this, item)
            val swLp = FrameLayout.LayoutParams(dp(52), dp(52), Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            swLp.topMargin = dp(10)
            cell.addView(swatch, swLp)
            val name = TextView(this)
            name.text = itemName(item)
            name.textSize = 14f
            name.setTextColor(Color.WHITE)
            name.gravity = Gravity.CENTER
            val nameLp = FrameLayout.LayoutParams(-1, dp(22), Gravity.BOTTOM)
            nameLp.bottomMargin = dp(24)
            cell.addView(name, nameLp)
            val count = TextView(this)
            val have = state.inventory.count(item)
            count.text = if (state.inventory.creative) "∞" else "× $have"
            count.textSize = 15f
            count.setTextColor(0xFFFFD98A.toInt())
            count.typeface = android.graphics.Typeface.DEFAULT_BOLD
            count.gravity = Gravity.CENTER
            cell.addView(count, FrameLayout.LayoutParams(-1, dp(24), Gravity.BOTTOM))
            cell.alpha = if (!state.inventory.creative && have == 0) 0.5f else 1f
            cell.setOnClickListener {
                val hotbar = state.hotbar.toMutableList()
                hotbar[state.selected.coerceIn(0, hotbar.size - 1)] = item
                state.hotbar = hotbar
                rebuildHotbar()
                SoundFx.playClick()
                it.performHapticFeedback(1)
                showPickupToast(itemName(item) + " 已放入快捷栏")
                scheduleSave()
            }
            val cellLp = LinearLayout.LayoutParams(dp(128), dp(112))
            cellLp.leftMargin = dp(5)
            cellLp.rightMargin = dp(5)
            cellLp.topMargin = dp(5)
            cellLp.bottomMargin = dp(5)
            cell.layoutParams = cellLp
            row?.addView(cell)
        }
    }

    private fun openInventory() {
        if (!state.playing) return
        state.frozen = true
        state.digHeld = false
        state.placeHeld = false
        refreshInventory()
        inventoryOverlay.visibility = View.VISIBLE
        inventoryOverlay.alpha = 0f
        inventoryOverlay.animate().alpha(1f).setDuration(160).start()
    }

    private fun closeInventory() {
        inventoryOverlay.visibility = View.GONE
        if (pauseOverlay.visibility != View.VISIBLE &&
            craftOverlay.visibility != View.VISIBLE
        ) state.frozen = false
        updateHotbar()
        saveGame()
    }

    // ---- crafting panel -------------------------------------------------------

    private fun buildCraft(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x99000000.toInt())
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(22), dp(18), dp(22), dp(18))
        panel.background = rounded(0xE6122433.toInt(), 24, 0x44FFFFFF, 1)

        val title = TextView(this)
        title.text = "合成"
        title.textSize = 28f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        val hint = TextView(this)
        hint.text = "点一行合成一次，材料从背包里扣；做好的工具在背包里换到快捷栏"
        hint.textSize = 14f
        hint.setTextColor(0xFFBFE3F2.toInt())
        hint.gravity = Gravity.CENTER
        panel.addView(hint)

        craftList = LinearLayout(this)
        craftList.orientation = LinearLayout.VERTICAL
        val listScroll = ScrollView(this)
        listScroll.addView(craftList)
        val listLp = LinearLayout.LayoutParams(dp(620), dp(330))
        listLp.topMargin = dp(14)
        panel.addView(listScroll, listLp)

        val close = menuButton("关闭", primary = true)
        close.setOnClickListener { closeCraft() }
        val closeLp = LinearLayout.LayoutParams(dp(300), dp(54))
        closeLp.topMargin = dp(14)
        closeLp.gravity = Gravity.CENTER_HORIZONTAL
        close.layoutParams = closeLp
        panel.addView(close)

        val scroll = ScrollView(this)
        scroll.addView(panel)
        val lp = FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)
        lp.leftMargin = dp(14)
        lp.rightMargin = dp(14)
        lp.topMargin = dp(10)
        lp.bottomMargin = dp(10)
        overlay.addView(scroll, lp)
        return overlay
    }

    private fun refreshCraft() {
        craftList.removeAllViews()
        for (recipe in Crafting.RECIPES) {
            val canCraft = Crafting.canCraft(state.inventory, recipe)
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = rounded(0x33FFFFFF, 14)
            row.setPadding(dp(16), dp(10), dp(16), dp(10))
            row.alpha = if (canCraft) 1f else 0.55f

            val swatch = BlockIconView(this, recipe.result)
            row.addView(swatch, LinearLayout.LayoutParams(dp(54), dp(54)))

            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            val resultText = TextView(this)
            resultText.text = itemName(recipe.result) + " ×" + recipe.resultCount +
                "   （背包里有 " + state.inventory.count(recipe.result) + "）"
            resultText.textSize = 19f
            resultText.setTextColor(Color.WHITE)
            resultText.typeface = android.graphics.Typeface.DEFAULT_BOLD
            texts.addView(resultText)
            val costText = TextView(this)
            costText.text = "材料：" + recipe.costText()
            costText.textSize = 15f
            costText.setTextColor(
                if (canCraft) 0xFF9FE8A8.toInt() else 0xFFFF9A8A.toInt()
            )
            texts.addView(costText)
            val textsLp = LinearLayout.LayoutParams(0, -2, 1f)
            textsLp.leftMargin = dp(16)
            texts.layoutParams = textsLp
            row.addView(texts)

            val action = TextView(this)
            action.text = if (canCraft) "合成" else "材料不够"
            action.textSize = 17f
            action.setTextColor(Color.WHITE)
            action.typeface = android.graphics.Typeface.DEFAULT_BOLD
            action.gravity = Gravity.CENTER
            action.background = rounded(
                if (canCraft) 0xE63E8E41.toInt() else 0x88666666.toInt(), 12
            )
            action.setPadding(dp(18), dp(12), dp(18), dp(12))
            row.addView(action)

            row.setOnClickListener {
                if (Crafting.craft(state.inventory, recipe)) {
                    SoundFx.playCraft()
                    it.performHapticFeedback(1)
                    it.animate().cancel()
                    it.scaleX = 1f
                    it.scaleY = 1f
                    it.animate().scaleX(1.03f).scaleY(1.06f).setDuration(110)
                        .withEndAction {
                            it.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                        }.start()
                    showPickupToast(
                        "合成 " + itemName(recipe.result) + " ×" + recipe.resultCount
                    )
                    updateHotbar()
                    refreshCraft()
                    scheduleSave()
                } else {
                    SoundFx.playDenied()
                    val missing = Crafting.missingText(state.inventory, recipe)
                    showPickupToast(missing ?: "材料不够")
                    it.animate().cancel()
                    it.translationX = 0f
                    it.animate().translationX(dp(7).toFloat()).setDuration(55)
                        .withEndAction {
                            it.animate().translationX(-dp(7).toFloat()).setDuration(55)
                                .withEndAction {
                                    it.animate().translationX(0f).setDuration(55).start()
                                }.start()
                        }.start()
                }
            }
            val rowLp = LinearLayout.LayoutParams(-1, -2)
            rowLp.topMargin = dp(6)
            rowLp.bottomMargin = dp(6)
            row.layoutParams = rowLp
            craftList.addView(row)
        }
    }

    private fun openCraft() {
        if (!state.playing) return
        state.frozen = true
        state.digHeld = false
        state.placeHeld = false
        refreshCraft()
        craftOverlay.visibility = View.VISIBLE
        craftOverlay.alpha = 0f
        craftOverlay.animate().alpha(1f).setDuration(160).start()
    }

    private fun closeCraft() {
        craftOverlay.visibility = View.GONE
        if (pauseOverlay.visibility != View.VISIBLE &&
            inventoryOverlay.visibility != View.VISIBLE
        ) state.frozen = false
        updateHotbar()
        saveGame()
    }

    private fun updateFlyButton() {
        if (::hudView.isInitialized) hudView.invalidate()
    }

    private val infoTicker = object : Runnable {
        override fun run() {
            if (state.playing) {
                val t = state.timeOfDay
                val phase = when {
                    t < 0.04f || t >= 0.96f -> "清晨"
                    t < 0.20f -> "上午"
                    t < 0.30f -> "中午"
                    t < 0.46f -> "下午"
                    t < 0.54f -> "黄昏"
                    else -> "夜晚"
                }
                infoText.text = currentSaveName +
                    " · 坐标 ${state.px.toInt()}, ${state.py.toInt()}, ${state.pz.toInt()}" +
                    (if (state.showFps) " · ${state.fps.toInt()} 帧" else "") +
                    " · $phase" +
                    if (state.fly) " · 飞行中" else ""
                hudView.invalidate()
                val hit = state.hit
                targetText.text = if (hit != null) Blocks.NAMES[hit.block] ?: "" else ""
                if (state.digProgress > 0f) {
                    digBar.visibility = View.VISIBLE
                    digBar.progress = (state.digProgress * 100).toInt()
                } else {
                    digBar.visibility = View.INVISIBLE
                }
            }
            handler.postDelayed(this, 200)
        }
    }

    // ---- game flow ----------------------------------------------------------

    private fun startPlaying() {
        hideMenu()
        pauseOverlay.visibility = View.GONE
        inventoryOverlay.visibility = View.GONE
        craftOverlay.visibility = View.GONE
        settingsOverlay.visibility = View.GONE
        savesOverlay.visibility = View.GONE
        hudOverlay.visibility = View.VISIBLE
        rebuildHotbar()
        updateFlyButton()
        state.frozen = false
        state.playing = true
    }

    private fun pauseGame() {
        if (!state.playing) return
        saveGame()
        state.frozen = true
        state.joyX = 0f
        state.joyForward = 0f
        state.digHeld = false
        state.placeHeld = false
        state.jumpHeld = false
        state.downHeld = false
        state.sprintHeld = false
        pauseOverlay.visibility = View.VISIBLE
    }

    private fun resumeGame() {
        pauseOverlay.visibility = View.GONE
        state.frozen = false
        state.playing = true
    }

    private fun newGame() {
        val seed = Random.nextLong()
        val world = World(seed)
        state.world = world
        state.resetPlayerToSpawn()
        state.fly = false
        state.selected = 0
        state.inventory.resetStarter()
        state.inventory.creative = false
        state.hotbar = Blocks.HOTBAR.map { it.toInt() }
        state.timeOfDay = 0.08f
        currentSaveId = saveStore.newId()
        currentSaveName = "世界" + (saveEntries.size + 1)
        renderer.markAllDirty()
        saveGame()
        refreshSaveEntries()
        startPlaying()
    }

    private fun scheduleSave() {
        if (saveScheduled) return
        saveScheduled = true
        handler.postDelayed({
            saveScheduled = false
            saveGame()
        }, 900)
    }

    private fun saveGame() {
        try {
            val id = currentSaveId ?: saveStore.newId().also { currentSaveId = it }
            val meta = SaveMeta(
                name = currentSaveName,
                seed = state.world.seed,
                updatedAt = System.currentTimeMillis(),
                px = state.px, py = state.py, pz = state.pz,
                yaw = state.yaw, pitch = state.pitch,
                timeOfDay = state.timeOfDay,
                fly = state.fly,
                selected = state.selected,
                inventory = state.inventory.encode(),
                creative = state.inventory.creative,
                hotbar = Inventory.encodeHotbar(state.hotbar),
                legacyPos = false
            )
            saveStore.write(id, state.world.encodeEdits(), meta)
        } catch (e: Exception) {
            // Saving must never crash the game.
        }
    }

    private fun loadSave(entry: SaveEntry): Boolean {
        return try {
            val bytes = saveStore.readWorldBytes(entry.id) ?: return false
            val seed = World.seedFromEncoded(bytes) ?: entry.seed
            val world = World(seed)
            if (!world.applyEncoded(bytes)) return false
            val meta = saveStore.readMeta(entry.id) ?: SaveMeta()
            state.world = world
            currentSaveId = entry.id
            currentSaveName = entry.name
            if (meta.legacyPos) {
                // Pre-infinite island coordinates: centre on the origin.
                state.px = meta.px - 48f
                state.pz = meta.pz - 48f
                state.py = meta.py
            } else {
                state.px = meta.px
                state.py = meta.py
                state.pz = meta.pz
            }
            if (state.py <= 1f) {
                state.px = world.spawnX()
                state.pz = world.spawnZ()
                state.py = world.spawnY()
            }
            state.yaw = meta.yaw
            state.pitch = meta.pitch
            state.timeOfDay = meta.timeOfDay
            state.fly = meta.fly
            state.selected = meta.selected.coerceIn(0, Blocks.HOTBAR.size - 1)
            state.inventory.resetStarter()
            state.inventory.decode(meta.inventory.ifEmpty { null })
            state.inventory.creative = meta.creative
            state.hotbar = Inventory.decodeHotbar(
                meta.hotbar.ifEmpty { null },
                Blocks.HOTBAR.map { it.toInt() }
            )
            state.vx = 0f; state.vy = 0f; state.vz = 0f
            renderer.markAllDirty()
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Migrate the old single save (world_save.bin + player prefs) once. */
    private fun migrateLegacySave() {
        try {
            val legacyBin = File(filesDir, "world_save.bin")
            if (!legacyBin.exists()) return
            if (saveStore.list().isNotEmpty()) return
            val bytes = legacyBin.readBytes()
            val seed = World.seedFromEncoded(bytes) ?: DEFAULT_SEED
            val prefs = getSharedPreferences("player", Context.MODE_PRIVATE)
            val meta = SaveMeta(
                name = "世界1",
                seed = seed,
                updatedAt = legacyBin.lastModified(),
                px = prefs.getFloat("px", 48.5f),
                py = prefs.getFloat("py", 24f),
                pz = prefs.getFloat("pz", 48.5f),
                yaw = prefs.getFloat("yaw", 0.6f),
                pitch = prefs.getFloat("pitch", -0.08f),
                timeOfDay = prefs.getFloat("time", 0.08f),
                fly = prefs.getBoolean("fly", false),
                selected = prefs.getInt("selected", 0),
                inventory = prefs.getString("inventory", "") ?: "",
                creative = prefs.getBoolean("creative", false),
                hotbar = prefs.getString("hotbar", "") ?: "",
                legacyPos = true
            )
            saveStore.write("legacy", bytes, meta)
        } catch (e: Exception) {
            // Migration must never crash startup; old file stays untouched.
        }
    }

    private fun refreshSaveEntries() {
        // Listing stats file lengths only; run it off the UI thread so a
        // huge save collection never stalls the menu.
        Thread {
            val entries = try {
                saveStore.list()
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                saveEntries = entries
                hasSave = entries.isNotEmpty()
                state.hasSaveUi = hasSave
                if (::continueButton.isInitialized) {
                    continueButton.isEnabled = hasSave
                    continueButton.alpha = if (hasSave) 1f else 0.45f
                }
                applySaveFilter()
            }
        }.start()
    }

    // ---- settings -----------------------------------------------------------

    private fun loadSettings() {
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        state.viewChunks = prefs.getInt("viewChunks", 4).coerceIn(3, 6)
        state.sensitivity = prefs.getFloat("sensitivity", 1f).coerceIn(0.4f, 2.2f)
        settingVolume = prefs.getFloat("volume", 0.9f).coerceIn(0f, 1f)
        settingMuted = prefs.getBoolean("muted", false)
        state.showFps = prefs.getBoolean("showFps", true)
        if (::hudView.isInitialized) {
            hudView.joyScale = prefs.getFloat("joyScale", 1f).coerceIn(0.7f, 1.4f)
            hudView.joyAlpha = prefs.getFloat("joyAlpha", 0.85f).coerceIn(0.3f, 1f)
        }
        applyVolume()
    }

    private fun persistSettings() {
        getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putInt("viewChunks", state.viewChunks)
            .putFloat("sensitivity", state.sensitivity)
            .putFloat("volume", settingVolume)
            .putBoolean("muted", settingMuted)
            .putBoolean("showFps", state.showFps)
            .putFloat("joyScale", hudView.joyScale)
            .putFloat("joyAlpha", hudView.joyAlpha)
            .apply()
    }

    private fun applyVolume() {
        SoundFx.volume = if (settingMuted) 0f else settingVolume
    }

    private fun settingRow(
        parent: LinearLayout, title: String,
        valueText: () -> String, max: Int, progress: Int,
        onChange: (Int) -> Unit
    ) {
        val label = TextView(this)
        label.textSize = 17f
        label.setTextColor(Color.WHITE)
        label.text = title + "：" + valueText()
        val labelLp = LinearLayout.LayoutParams(-1, -2)
        labelLp.topMargin = dp(16)
        label.layoutParams = labelLp
        parent.addView(label)
        val seek = SeekBar(this)
        seek.max = max
        seek.progress = progress
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                if (!fromUser) return
                onChange(value)
                label.text = title + "：" + valueText()
                persistSettings()
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) {
                SoundFx.playClick()
            }
        })
        parent.addView(seek, LinearLayout.LayoutParams(-1, dp(44)))
    }

    private fun buildSettings(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x99000000.toInt())
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(28), dp(20), dp(28), dp(22))
        panel.background = rounded(0xE6122433.toInt(), 24, 0x44FFFFFF, 1)
        val title = TextView(this)
        title.text = "设置"
        title.textSize = 28f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        settingRow(content, "视距（区块）", { state.viewChunks.toString() }, 3,
            state.viewChunks - 3) { state.viewChunks = it + 3 }
        settingRow(content, "视角灵敏度",
            { String.format("%.1f", state.sensitivity) }, 18,
            ((state.sensitivity - 0.4f) * 10).toInt()) {
            state.sensitivity = 0.4f + it / 10f
        }
        settingRow(content, "音量", { (settingVolume * 100).toInt().toString() + "%" },
            100, (settingVolume * 100).toInt()) {
            settingVolume = it / 100f
            applyVolume()
        }
        settingRow(content, "摇杆大小",
            { String.format("%.1f", hudView.joyScale) }, 7,
            ((hudView.joyScale - 0.7f) * 10).toInt()) {
            hudView.joyScale = 0.7f + it / 10f
            hudView.invalidate()
        }
        settingRow(content, "摇杆透明度",
            { (hudView.joyAlpha * 100).toInt().toString() + "%" }, 70,
            ((hudView.joyAlpha - 0.3f) * 100).toInt()) {
            hudView.joyAlpha = 0.3f + it / 100f
            hudView.invalidate()
        }
        val muteSwitch = Switch(this)
        muteSwitch.text = "静音"
        muteSwitch.textSize = 17f
        muteSwitch.setTextColor(Color.WHITE)
        muteSwitch.isChecked = settingMuted
        muteSwitch.setOnCheckedChangeListener { _, checked ->
            settingMuted = checked
            applyVolume()
            persistSettings()
        }
        val muteLp = LinearLayout.LayoutParams(-1, dp(52))
        muteLp.topMargin = dp(10)
        muteSwitch.layoutParams = muteLp
        content.addView(muteSwitch)
        val fpsSwitch = Switch(this)
        fpsSwitch.text = "显示帧率"
        fpsSwitch.textSize = 17f
        fpsSwitch.setTextColor(Color.WHITE)
        fpsSwitch.isChecked = state.showFps
        fpsSwitch.setOnCheckedChangeListener { _, checked ->
            state.showFps = checked
            persistSettings()
        }
        fpsSwitch.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
        content.addView(fpsSwitch)

        val scrollContent = ScrollView(this)
        scrollContent.addView(content)
        val contentLp = LinearLayout.LayoutParams(dp(520), dp(360))
        panel.addView(scrollContent, contentLp)

        val close = menuButton("关闭", primary = true)
        close.setOnClickListener { closeSettings() }
        val closeLp = LinearLayout.LayoutParams(dp(300), dp(54))
        closeLp.topMargin = dp(14)
        closeLp.gravity = Gravity.CENTER_HORIZONTAL
        close.layoutParams = closeLp
        panel.addView(close)

        val scroll = ScrollView(this)
        scroll.addView(panel)
        val lp = FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)
        lp.leftMargin = dp(14)
        lp.rightMargin = dp(14)
        lp.topMargin = dp(10)
        lp.bottomMargin = dp(10)
        overlay.addView(scroll, lp)
        return overlay
    }

    private fun openSettings() {
        if (state.playing) state.frozen = true
        settingsOverlay.visibility = View.VISIBLE
        settingsOverlay.alpha = 0f
        settingsOverlay.animate().alpha(1f).setDuration(160).start()
    }

    private fun closeSettings() {
        settingsOverlay.visibility = View.GONE
        persistSettings()
        if (state.playing && pauseOverlay.visibility != View.VISIBLE &&
            inventoryOverlay.visibility != View.VISIBLE &&
            craftOverlay.visibility != View.VISIBLE
        ) state.frozen = false
    }

    // ---- save list ------------------------------------------------------------

    private fun buildSaves(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x99000000.toInt())
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(24), dp(18), dp(24), dp(18))
        panel.background = rounded(0xE6122433.toInt(), 24, 0x44FFFFFF, 1)
        val title = TextView(this)
        title.text = "存档列表"
        title.textSize = 28f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        saveTotalText = TextView(this)
        saveTotalText.textSize = 15f
        saveTotalText.setTextColor(0xFFBFE3F2.toInt())
        saveTotalText.gravity = Gravity.CENTER
        panel.addView(saveTotalText)

        saveSearch = EditText(this)
        saveSearch.hint = "搜索存档名字"
        saveSearch.setTextColor(Color.WHITE)
        saveSearch.setHintTextColor(0x88FFFFFF.toInt())
        saveSearch.background = rounded(0x33FFFFFF, 12)
        saveSearch.setPadding(dp(16), dp(10), dp(16), dp(10))
        saveSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(text: Editable?) = applySaveFilter()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        })
        val searchLp = LinearLayout.LayoutParams(dp(620), dp(52))
        searchLp.topMargin = dp(12)
        panel.addView(saveSearch, searchLp)

        saveListView = ListView(this)
        saveListView.dividerHeight = dp(6)
        saveListView.adapter = saveAdapter
        saveListView.setOnItemClickListener { _, _, position, _ ->
            val entry = filteredSaves.getOrNull(position) ?: return@setOnItemClickListener
            SoundFx.playClick()
            if (loadSave(entry)) {
                savesOverlay.visibility = View.GONE
                menuOverlay.visibility = View.GONE
                startPlaying()
            }
        }
        val listLp = LinearLayout.LayoutParams(dp(620), dp(320))
        listLp.topMargin = dp(10)
        panel.addView(saveListView, listLp)

        val buttons = LinearLayout(this)
        buttons.orientation = LinearLayout.HORIZONTAL
        buttons.gravity = Gravity.CENTER
        val newSave = menuButton("新建世界", primary = true)
        newSave.layoutParams = LinearLayout.LayoutParams(dp(280), dp(54)).apply {
            topMargin = dp(12)
        }
        newSave.setOnClickListener {
            if (saveEntries.size >= SaveStore.MAX_SAVES) {
                AlertDialog.Builder(this)
                    .setTitle("存档已满")
                    .setMessage("存档最多 ${SaveStore.MAX_SAVES} 个，先删掉一些旧存档再新建。")
                    .setPositiveButton("知道了", null)
                    .show()
            } else {
                savesOverlay.visibility = View.GONE
                newGame()
            }
        }
        buttons.addView(newSave)
        val close = menuButton("关闭")
        close.layoutParams = LinearLayout.LayoutParams(dp(220), dp(54)).apply {
            topMargin = dp(12)
            leftMargin = dp(14)
        }
        close.setOnClickListener { closeSaves() }
        buttons.addView(close)
        panel.addView(buttons)

        val scroll = ScrollView(this)
        scroll.addView(panel)
        val lp = FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)
        lp.leftMargin = dp(12)
        lp.rightMargin = dp(12)
        lp.topMargin = dp(8)
        lp.bottomMargin = dp(8)
        overlay.addView(scroll, lp)
        return overlay
    }

    private val saveAdapter = object : BaseAdapter() {
        override fun getCount(): Int = filteredSaves.size
        override fun getItem(position: Int): SaveEntry = filteredSaves[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(10), dp(10), dp(10))
                background = rounded(0x33FFFFFF, 14)
                val texts = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    tag = "texts"
                    addView(TextView(this@MainActivity).apply { tag = "name" })
                    addView(TextView(this@MainActivity).apply { tag = "detail" })
                }
                addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
                addView(Button(this@MainActivity).apply {
                    text = "改名"
                    tag = "rename"
                    isAllCaps = false
                }, LinearLayout.LayoutParams(dp(96), dp(52)))
                addView(Button(this@MainActivity).apply {
                    text = "删除"
                    tag = "delete"
                    isAllCaps = false
                }, LinearLayout.LayoutParams(dp(96), dp(52)).apply { leftMargin = dp(8) })
            }
            val entry = filteredSaves[position]
            val texts = row.findViewWithTag<LinearLayout>("texts")
            val nameView = texts.findViewWithTag<TextView>("name")
            nameView.text = entry.name +
                if (entry.id == currentSaveId) "（当前）" else ""
            nameView.textSize = 19f
            nameView.setTextColor(Color.WHITE)
            nameView.typeface = android.graphics.Typeface.DEFAULT_BOLD
            val detailView = texts.findViewWithTag<TextView>("detail")
            val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
                .format(Date(entry.updatedAt))
            detailView.text = "大小 " + SaveStore.formatSize(entry.sizeBytes) +
                " · 上次游玩 " + date
            detailView.textSize = 14f
            detailView.setTextColor(0xFFBFE3F2.toInt())
            row.findViewWithTag<Button>("rename").setOnClickListener {
                renameSaveDialog(entry)
            }
            row.findViewWithTag<Button>("delete").setOnClickListener {
                deleteSaveDialog(entry)
            }
            return row
        }
    }

    private fun applySaveFilter() {
        if (!::saveSearch.isInitialized) return
        val query = saveSearch.text?.toString()?.trim().orEmpty()
        filteredSaves = if (query.isEmpty()) saveEntries
        else saveEntries.filter { it.name.contains(query, ignoreCase = true) }
        saveAdapter.notifyDataSetChanged()
        val total = saveStore.totalSize(saveEntries)
        saveTotalText.text = "共 ${saveEntries.size} 个存档（上限 ${SaveStore.MAX_SAVES}）" +
            " · 全部大小 " + SaveStore.formatSize(total)
    }

    private fun renameSaveDialog(entry: SaveEntry) {
        val input = EditText(this)
        input.setText(entry.name)
        input.setSelection(entry.name.length)
        AlertDialog.Builder(this)
            .setTitle("给存档改名")
            .setView(input)
            .setPositiveButton("保存") { _, _ ->
                val newName = SaveStore.sanitizeName(input.text.toString())
                if (saveStore.rename(entry.id, newName)) {
                    if (entry.id == currentSaveId) currentSaveName = newName
                    refreshSaveEntries()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun deleteSaveDialog(entry: SaveEntry) {
        AlertDialog.Builder(this)
            .setTitle("删除存档？")
            .setMessage(
                "「${entry.name}」占 " + SaveStore.formatSize(entry.sizeBytes) +
                    "，删掉就找不回来了。确定删除吗？"
            )
            .setPositiveButton("确定删除") { _, _ ->
                if (saveStore.delete(entry.id)) {
                    if (entry.id == currentSaveId) currentSaveId = null
                    refreshSaveEntries()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun openSaves() {
        refreshSaveEntries()
        savesOverlay.visibility = View.VISIBLE
        savesOverlay.alpha = 0f
        savesOverlay.animate().alpha(1f).setDuration(160).start()
    }

    private fun closeSaves() {
        savesOverlay.visibility = View.GONE
    }

    companion object {
        private const val DEFAULT_SEED = 20261213L
    }
}

/** Isometric block icon view, shared by inventory and crafting panels. */
class BlockIconView(context: Context, private val item: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        Textures.drawBlockIcon(
            canvas,
            android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat()),
            item, paint
        )
    }
}
