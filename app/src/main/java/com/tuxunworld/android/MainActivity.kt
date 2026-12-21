package com.tuxunworld.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.os.Build
import android.view.Display
import android.view.Surface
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
    private lateinit var inventoryPanel: LinearLayout
    private lateinit var inventoryTabs: LinearLayout
    private lateinit var inventoryPreview: TextView
    private lateinit var inventoryHotbarRow: LinearLayout
    private lateinit var craftOverlay: FrameLayout
    private lateinit var craftList: LinearLayout
    private lateinit var enchantOverlay: FrameLayout
    private lateinit var enchantList: LinearLayout
    private lateinit var enchantHint: TextView
    private lateinit var modeButton: Button
    private lateinit var pauseModeButton: Button
    private var inventoryCategory = Items.CAT_ALL
    private var inventoryQuery = ""
    private lateinit var pickupToast: TextView
    private lateinit var hudView: HudView
    private lateinit var settingsOverlay: FrameLayout
    private lateinit var savesOverlay: FrameLayout
    private lateinit var templateOverlay: FrameLayout
    private var savesTemplateTab = false
    private lateinit var savesTabMain: Button
    private lateinit var savesTabTemplate: Button
    private lateinit var saveListView: ListView
    private lateinit var saveSearch: EditText
    private lateinit var saveTotalText: TextView
    private lateinit var infoText: TextView
    private lateinit var targetText: TextView
    private lateinit var digBar: ProgressBar
    private lateinit var continueButton: Button
    private lateinit var saveStore: SaveStore
    private lateinit var panelLayer: FrameLayout
    private lateinit var panelSearch: EditText
    private var settingsReturnToPause = false
    /** Settings group page: 0 groups, 1 picture, 2 controls,
     *  3 sound, 4 game (v1.25.0 two-level settings). */
    private var settingsPage = 0
    private var savesWindowStart = 0
    private var panelStateScratch = FloatArray(5)
    private var saveEntries: List<SaveEntry> = emptyList()
    private var filteredSaves: List<SaveEntry> = emptyList()
    private var currentSaveId: String? = null
    private var currentSaveName: String = "世界1"
    // Star-sand dimension (v1.20.0): both worlds stay alive so the
    // portal swap is instant; state.world points at the current one.
    private var mainWorld: World? = null
    private var dimWorld: World? = null
    private var dimension = 0
    // Double positions (v1.81.0 far coordinates):
    // Float snapped to whole blocks at 10M.
    private var mainPos: DoubleArray? = null
    private var dimPos: DoubleArray? = null
    // LAN multiplayer (v1.21.0).
    private val lanSession = LanSession { event ->
        runOnUiThread { onLanEvent(event) }
    }
    private val remotePlayers = HashMap<Int, RemotePlayer>()
    /** Guest in a host world: local saves stay untouched. */
    private var lanGuestMode = false
    private var lanPrevSaveId: String? = null
    private var lanPrevSaveName: String = ""
    private var lanPosTickerRunning = false
    // Settings values (persisted).
    private var settingVolume = 0.9f
    private var settingMuted = false
    /** Background music / ambience toggles (v4.1.0). */
    private var settingMusic = true
    private var settingAmbience = true
    /** 夸张的地形生成器 default for new saves (v1.3.0). */
    private var settingExaggerated = false
    /** Art style: 0 pixel (default), 1 realistic (v1.13.0). */
    private var settingStyle = 0
    /** Anti-aliasing index into Perf.MSAA_SAMPLES (v1.24.0). */
    private var settingMsaaIndex = Perf.DEFAULT_MSAA_INDEX
    /** Exaggerated level default for new saves (v1.24.0). */
    private var settingExaggeratedLevel = TerrainScale.DEFAULT_LEVEL
    /** Abstract stacking defaults (v3.4.0). */
    private var settingAbstract = false
    private var settingAbstractProb = 0.75f
    private var settingAbstractArea = 1f
    private var settingAbstractLayers = 3
    private var settingAbstractLayerHeight = 18
    /**
     * Inventory selection (v1.73.0): single source for the
     * picked item and the info line; reset on every open so
     * the display always follows the actual tapped cell.
     */
    private val bagSel = BagSelection()
    /**
     * 2x2 crafting grid (v6.137.0): item ids the
     * player placed, 0 = empty. Session only;
     * placing never deducts, crafting does.
     */
    private val craftGrid = IntArray(4)
    /** Native panel long-press timing (v1.24.0 bag drop). */
    private var panelTouchDown = false
    private var panelTouchStartX = 0f
    private var panelTouchStartY = 0f
    private var ignoreNextPanelClick = false
    private val handler = Handler(Looper.getMainLooper())
    private var saveScheduled = false
    // Background encode+write for saves (v1.50.0); the main
    // thread only captures an immutable snapshot.
    private val saveWriter = SaveWriteQueue()
    private var hasSave = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Font size with the player's font setting applied (v1.17.0). */
    private fun fs(base: Float): Float =
        base * Perf.fontScale(state.fontScaleIndex)

    /**
     * Pixel bevel panel/button (v6.88.0): square
     * corners, dark outline, light top edge and
     * dark bottom edge, classic voxel-sandbox
     * style drawn in code. Every Android-side
     * button/panel routes through here, so the
     * whole UI converts at once. radiusDp kept
     * for call-site compatibility, ignored.
     */
    private fun rounded(
        color: Int, radiusDp: Int = 14,
        strokeColor: Int = 0, strokeDp: Int = 0
    ): android.graphics.drawable.Drawable {
        fun layer(c: Int): GradientDrawable {
            val d = GradientDrawable()
            d.shape = GradientDrawable.RECTANGLE
            d.cornerRadius = 0f
            d.setColor(c)
            return d
        }
        val edge = dp(3)
        val outline = layer(0xFF101418.toInt())
        val face = layer(color)
        val top = layer(0x66FFFFFF)
        val bottom = layer(0x66000000)
        val layers = android.graphics.drawable.LayerDrawable(
            arrayOf(outline, face, top, bottom)
        )
        layers.setLayerInset(1, edge, edge, edge, edge)
        // Light top strip inside the outline.
        layers.setLayerInset(2, edge, edge, edge, edge * 4)
        // Dark bottom strip.
        layers.setLayerInset(3, edge, edge * 4, edge, edge)
        return layers
    }

    /**
     * Pixel dialog (v6.95.0): every AlertDialog gets the
     * square bevel face and pixel buttons, matching the
     * menus. Content and actions are unchanged.
     */
    private fun AlertDialog.showPixel(): AlertDialog {
        show()
        window?.setBackgroundDrawable(
            rounded(0xF01C2B22.toInt(), 0)
        )
        for (which in intArrayOf(
            AlertDialog.BUTTON_POSITIVE,
            AlertDialog.BUTTON_NEGATIVE,
            AlertDialog.BUTTON_NEUTRAL
        )) {
            getButton(which)?.apply {
                setTextColor(
                    if (which == AlertDialog.BUTTON_POSITIVE) {
                        0xFFFFD98A.toInt()
                    } else {
                        Color.WHITE
                    }
                )
                background = rounded(
                    if (which == AlertDialog.BUTTON_POSITIVE) {
                        0xE63E8E41.toInt()
                    } else {
                        0xCC1E3A4A.toInt()
                    }, 0
                )
            }
        }
        return this
    }

    private fun AlertDialog.Builder.showPixel(): AlertDialog =
        create().showPixel()

    /** Pixel button background with pressed state (v6.99.0). */
    private fun pixelState(
        face: Int, pressed: Int
    ): android.graphics.drawable.StateListDrawable {
        val states =
            android.graphics.drawable.StateListDrawable()
        states.addState(
            intArrayOf(android.R.attr.state_pressed),
            rounded(pressed, 0)
        )
        states.addState(intArrayOf(), rounded(face, 0))
        return states
    }

    /**
     * Classic inventory slot (v6.118.0), original
     * redraw of the approved reference: dark grey
     * face 8B8B8B on a light grey panel, dark top/
     * left edge 373737, white bottom/right edge
     * (inset look). Selected: lighter face, thicker
     * white edge. Every item cell in the game uses
     * this, empty cells included.
     */
    private fun slotDrawable(
        selected: Boolean
    ): android.graphics.drawable.Drawable {
        fun layer(c: Int): GradientDrawable {
            val d = GradientDrawable()
            d.shape = GradientDrawable.RECTANGLE
            d.cornerRadius = 0f
            d.setColor(c)
            return d
        }
        val edge = dp(2) // v6.126.0 fine groove
        val layers = android.graphics.drawable.LayerDrawable(
            arrayOf(
                layer(0xFF373737.toInt()),
                layer(0xFFFFFFFF.toInt()),
                layer(
                    if (selected) 0xFFA6A6A6.toInt()
                    else 0xFF8B8B8B.toInt()
                )
            )
        )
        layers.setLayerInset(1, edge, edge, 0, 0)
        layers.setLayerInset(2, edge, edge, edge, edge)
        return layers
    }

    /**
     * Pixel compound-button box (v6.103.0): square
     * outline, green face with white core when checked.
     */
    private fun pixelCheckDrawable(
    ): android.graphics.drawable.StateListDrawable {
        fun box(checked: Boolean):
            android.graphics.drawable.Drawable {
            val outer = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(
                    if (checked) 0xFF2E7A3E.toInt()
                    else 0xFF16262E.toInt()
                )
                setStroke(dp(2), 0xFF101418.toInt())
                setSize(dp(26), dp(26))
            }
            if (!checked) return outer
            val core = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(0xFFFFFFFF.toInt())
                setSize(dp(12), dp(12))
            }
            val layers =
                android.graphics.drawable.LayerDrawable(
                    arrayOf(outer, core)
                )
            layers.setLayerInset(1, dp(7), dp(7), dp(7), dp(7))
            return layers
        }
        val states =
            android.graphics.drawable.StateListDrawable()
        states.addState(
            intArrayOf(android.R.attr.state_checked), box(true)
        )
        states.addState(intArrayOf(), box(false))
        return states
    }

    /** Pixel seek bar: square thumb, green fill (v6.103.0). */
    private fun pixelizeSeek(seek: SeekBar) {
        seek.thumb = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(0xFF2E5A3E.toInt())
            setStroke(dp(2), 0xFF101418.toInt())
            setSize(dp(30), dp(30))
        }
        val track = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(0xAA0A1620.toInt())
            setSize(0, dp(12))
        }
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(0xFF57B84A.toInt())
            setSize(0, dp(12))
        }
        val clip = android.graphics.drawable.ClipDrawable(
            fill, Gravity.LEFT,
            android.graphics.drawable.ClipDrawable.HORIZONTAL
        )
        val layers = android.graphics.drawable.LayerDrawable(
            arrayOf(track, clip)
        )
        layers.setId(0, android.R.id.background)
        layers.setId(1, android.R.id.progress)
        seek.progressDrawable = layers
        seek.splitTrack = false
    }

    /** Pixel dig progress bar (v6.107.0). */
    private fun pixelDigBar(bar: ProgressBar) {
        val track = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(0xAA0A1620.toInt())
            setStroke(dp(1), 0xFF101418.toInt())
        }
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(0xFF57B84A.toInt())
        }
        val clip = android.graphics.drawable.ClipDrawable(
            fill, Gravity.LEFT,
            android.graphics.drawable.ClipDrawable.HORIZONTAL
        )
        val layers = android.graphics.drawable.LayerDrawable(
            arrayOf(track, clip)
        )
        layers.setId(0, android.R.id.background)
        layers.setId(1, android.R.id.progress)
        bar.progressDrawable = layers
    }

    /** Pixel text field face (v6.103.0). */
    private fun pixelizeInput(input: EditText) {
        input.background = rounded(0xCC16262E.toInt(), 0)
        input.setTextColor(Color.WHITE)
        input.setHintTextColor(0xFF9FC6D8.toInt())
        input.setPadding(dp(14), dp(10), dp(14), dp(10))
    }

    /** Pixel switch: square track + knob (v6.104.0). */
    private fun pixelizeSwitch(sw: Switch) {
        fun state(checked: Boolean, thumb: Boolean):
            GradientDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(
                    when {
                        thumb && checked -> 0xFFBFE8C8.toInt()
                        thumb -> 0xFF8A9BA8.toInt()
                        checked -> 0xFF2E7A3E.toInt()
                        else -> 0xAA33424E.toInt()
                    }
                )
                setStroke(dp(2), 0xFF101418.toInt())
                if (thumb) setSize(dp(34), dp(34))
                else setSize(dp(64), dp(36))
            }
        fun states(thumb: Boolean):
            android.graphics.drawable.StateListDrawable {
            val s =
                android.graphics.drawable.StateListDrawable()
            s.addState(
                intArrayOf(android.R.attr.state_checked),
                state(true, thumb)
            )
            s.addState(intArrayOf(), state(false, thumb))
            return s
        }
        sw.thumbDrawable = states(true)
        sw.trackDrawable = states(false)
        sw.switchMinWidth = dp(72)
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

        installCrashLogger()
        Breadcrumbs.add("启动")
        Textures.init(this)
        SoundFx.init(this)
        saveStore = SaveStore(File(filesDir, "saves"))
        val world = World(DEFAULT_SEED)
        state = GameState(world)
        renderer = Renderer(state)
        renderer.onEdit = { scheduleSave() }
        renderer.onBreak = { block ->
            SoundFx.playBreakBlock(block)
            runOnUiThread { glView.performHapticFeedback(1) }
        }
        renderer.onDigTick = { block -> SoundFx.playDigTick(block) }
        renderer.onPlace = { block ->
            SoundFx.playPlaceBlock(block)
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
        renderer.onStep = { ground -> SoundFx.playStepOn(ground) }
        renderer.onJump = { SoundFx.playJump() }
        renderer.onSplash = { SoundFx.playSplash() }
        renderer.onHurt = {
            SoundFx.playHurt()
            runOnUiThread { glView.performHapticFeedback(1) }
        }
        renderer.onDeath = {
            SoundFx.playDeath()
            runOnUiThread {
                if (dimension == 1) {
                    // Death in the dimension returns to the main
                    // world; next portal trip starts at the platform.
                    Breadcrumbs.add("维度死亡回主世界")
                    dimPos = null
                    dimension = 0
                    val main = mainWorld
                    if (main != null) {
                        state.world = main
                        val bedOk = state.hasRespawn &&
                            Blocks.isBed(
                                main.get(
                                    kotlin.math.floor(state.respawnXD).toInt(),
                                    kotlin.math.floor(state.respawnY - 1f)
                                        .toInt(),
                                    kotlin.math.floor(state.respawnZD).toInt()
                                )
                            )
                        if (bedOk) {
                            state.pxD = state.respawnXD
                            state.py = state.respawnY
                            state.pzD = state.respawnZD
                        } else {
                            state.px = main.spawnX()
                            state.py = main.spawnY()
                            state.pz = main.spawnZ()
                        }
                        state.vx = 0f; state.vy = 0f; state.vz = 0f
                        renderer.markAllDirty()
                    }
                    showPickupToast("你倒下了，已回到主世界")
                } else {
                    showPickupToast("你倒下了，已回到重生点")
                }
                saveGame()
            }
        }
        renderer.onPortal = {
            runOnUiThread { switchDimension() }
        }
        renderer.onBlockEdit = { edit ->
            if (lanSession.isActive) lanSession.sendEdit(edit)
        }
        renderer.onMonsterWarn = { SoundFx.playMonsterWarn() }
        renderer.onMonsterHit = { SoundFx.playMonsterHit() }
        renderer.onMonsterDie = {
            SoundFx.playMonsterDie()
            runOnUiThread { showPickupToast("打倒怪物！") }
        }
        renderer.onToast = { text ->
            runOnUiThread { showPickupToast(text); scheduleSave() }
        }
        renderer.onToolBroken = { item ->
            SoundFx.playToolBreak()
            runOnUiThread {
                showPickupToast(itemName(item) + " 损坏了")
                updateHotbar()
                scheduleSave()
            }
        }
        renderer.onSleep = { SoundFx.playSleep() }
        renderer.onRainLevel = { level -> SoundFx.setRain(level) }
        renderer.onAmbience = { biome, night, underground,
            inWater, dimension, weatherKind, playing ->
            SoundFx.setAmbience(
                Ambience.choose(
                    biome, night, underground, inWater,
                    dimension, weatherKind
                )
            )
            SoundFx.setMusic(
                Ambience.musicFor(
                    playing, night, underground, dimension
                )
            )
        }
        renderer.onThunder = { SoundFx.playThunder() }
        renderer.onWaterfallLevel = { level ->
            SoundFx.setWaterfall(level)
        }
        renderer.onLevelUp = { SoundFx.playLevelUp() }
        renderer.onOpenEnchant = {
            runOnUiThread { openEnchant() }
        }
        renderer.onOpenChest = { x, y, z, loot ->
            runOnUiThread { openChest(x, y, z, loot) }
        }
        renderer.onEat = { item ->
            SoundFx.playEat()
            runOnUiThread {
                showPickupToast(
                    "吃了" + itemName(item) + "，饥饿 +" +
                        Items.foodValue(item).toInt()
                )
                updateHotbar()
                scheduleSave()
            }
        }
        renderer.onPlaceDenied = { item ->
            SoundFx.playDenied()
            runOnUiThread {
                showPickupToast(
                    when {
                        Items.isFood(item) -> "没有" + itemName(item) + "了，去采浆果吧"
                        Farming.isSeed(item) ->
                            "没有" + itemName(item) + "了，挖草或合成种子吧"
                        item > 100 && !Blocks.isPlaceable(item) &&
                            item != Items.PISTON &&
                            item != Items.STICKY_PISTON &&
                            item != Items.RAIL &&
                            item != Items.POWERED_RAIL &&
                            !Building.isBuildingItem(item) ->
                            itemName(item) + "不能当方块放，选中它挖方块更快"
                        else -> "没有" + itemName(item) + "了，挖一点或开创造模式"
                    }
                )
            }
        }

        renderer.onFrameError = { error ->
            Breadcrumbs.add("帧循环异常已兜底")
            writeCrashEntry(Thread.currentThread(), error)
        }
        state.uiDensity = resources.displayMetrics.density
        NativeUi.onReady = {
            runOnUiThread {
                if (!state.playing) showMenu()
            }
        }
        // Settings first: the anti-aliasing choice decides the EGL
        // config, which must be set before the renderer starts.
        loadSettings()
        glView = GLSurfaceView(this)
        glView.setEGLContextClientVersion(3)
        val msaa = Perf.msaaSamples(settingMsaaIndex)
        if (msaa > 0) {
            glView.setEGLConfigChooser(MsaaConfigChooser(msaa))
        }
        glView.preserveEGLContextOnPause = true
        glView.setRenderer(renderer)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        val root = FrameLayout(this)
        rootLayout = root
        root.addView(glView, FrameLayout.LayoutParams(-1, -1))
        hudOverlay = buildHud()
        root.addView(hudOverlay, FrameLayout.LayoutParams(-1, -1))
        menuOverlay = buildMenu()
        root.addView(menuOverlay, FrameLayout.LayoutParams(-1, -1))
        menuTouchView = buildMenuTouch()
        root.addView(menuTouchView, FrameLayout.LayoutParams(-1, -1))
        menuTouchView.visibility = View.GONE
        pauseOverlay = buildOverlayGuarded("buildPause") { buildPause() }
        root.addView(pauseOverlay, FrameLayout.LayoutParams(-1, -1))
        inventoryOverlay = buildOverlayGuarded("buildInventory") { buildInventory() }
        attachView(root, inventoryOverlay, FrameLayout.LayoutParams(-1, -1))
        craftOverlay = buildOverlayGuarded("buildCraft") { buildCraft() }
        root.addView(craftOverlay, FrameLayout.LayoutParams(-1, -1))
        enchantOverlay = buildOverlayGuarded("buildEnchant") { buildEnchant() }
        root.addView(enchantOverlay, FrameLayout.LayoutParams(-1, -1))
        chestOverlay = buildOverlayGuarded("buildChest") { buildChest() }
        attachView(root, chestOverlay, FrameLayout.LayoutParams(-1, -1))
        settingsOverlay = buildOverlayGuarded("buildSettings") { buildSettings() }
        root.addView(settingsOverlay, FrameLayout.LayoutParams(-1, -1))
        savesOverlay = buildOverlayGuarded("buildSaves") { buildSaves() }
        root.addView(savesOverlay, FrameLayout.LayoutParams(-1, -1))
        templateOverlay = buildOverlayGuarded("buildTemplateLibrary") {
            buildTemplateLibrary()
        }
        templateOverlay.visibility = View.GONE
        root.addView(templateOverlay, FrameLayout.LayoutParams(-1, -1))
        panelLayer = buildPanelLayer()
        root.addView(panelLayer, FrameLayout.LayoutParams(-1, -1))
        panelLayer.visibility = View.GONE
        setContentView(root)
        applyDisplayMode()
        applyRenderScale()
        root.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val w = right - left
            val h = bottom - top
            if (w > 0 && h > 0 && (w != state.uiWidth || h != state.uiHeight)) {
                state.uiWidth = w
                state.uiHeight = h
                // Debounce (v3.5.0): IME/insets animation
                // fires many layout passes; only the
                // settled size resizes the GL surface.
                handler.removeCallbacks(layoutScaleJob)
                handler.postDelayed(layoutScaleJob, 250L)
                if (NativeUi.ready) {
                    glView.queueEvent {
                        NativeUi.resize(w, h, state.uiDensity)
                    }
                }
            }
        }

        migrateLegacySave()
        refreshSaveEntries()
        Breadcrumbs.add("主菜单")
        maybeAutoCopyCrashLog()
        hudOverlay.visibility = View.GONE
        pauseOverlay.visibility = View.GONE
        inventoryOverlay.visibility = View.GONE
        craftOverlay.visibility = View.GONE
        enchantOverlay.visibility = View.GONE
        chestOverlay.visibility = View.GONE
        settingsOverlay.visibility = View.GONE
        savesOverlay.visibility = View.GONE
        handler.post(infoTicker)
        handler.post(logCaptureTicker)
    }

    override fun onResume() {
        super.onResume()
        SoundFx.resumeLoops()
        glView.onResume()
        applyDisplayMode()
    }

    /**
     * Ask the system for the highest refresh rate this screen offers
     * (144Hz where supported), honouring the settings frame-rate cap.
     * Every API is version-gated; on older systems the window attributes
     * still request the fastest mode.
     */
    private fun applyDisplayMode() {
        try {
            val display: Display? = if (Build.VERSION.SDK_INT >= 30) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val modes = display?.supportedModes ?: return
            val current = display.mode
            val modeArrays = modes.map {
                intArrayOf(it.modeId, it.physicalWidth, it.physicalHeight)
            }
            val rates = modes.map { it.refreshRate }
            val bestId = Perf.pickHighRefreshMode(
                modeArrays, rates, current.physicalWidth, current.physicalHeight
            )
            val maxRate = Perf.maxRefreshRate(rates)
            val targetRate = if (state.fpsCap > 0) {
                min(state.fpsCap.toFloat(), maxRate)
            } else {
                maxRate
            }
            state.refreshRate = current.refreshRate
            val attrs = window.attributes
            if (bestId >= 0) attrs.preferredDisplayModeId = bestId
            attrs.preferredRefreshRate = targetRate
            window.attributes = attrs
            if (Build.VERSION.SDK_INT >= 30) {
                glView.holder.surface?.let { surface ->
                    if (surface.isValid) {
                        surface.setFrameRate(
                            targetRate,
                            Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE
                        )
                    }
                }
            }
            // Re-read after the request settles.
            handler.postDelayed({
                try {
                    val d: Display? = if (Build.VERSION.SDK_INT >= 30) {
                        display
                    } else {
                        @Suppress("DEPRECATION")
                        windowManager.defaultDisplay
                    }
                    d?.mode?.refreshRate?.let { state.refreshRate = it }
                } catch (e: Exception) {
                    // Refresh readout is best-effort.
                }
            }, 600)
        } catch (e: Exception) {
            // High-refresh request must never crash startup.
        }
    }

    // Last applied surface size (v3.5.0): setFixedSize
    // can rebuild the EGL window surface on some
    // drivers, so identical requests are skipped and
    // layout-driven calls are debounced below.
    private var appliedScaleIndex = -1
    private var appliedSurfaceW = -1
    private var appliedSurfaceH = -1
    private val layoutScaleJob = Runnable { applyRenderScale() }

    /** Render-resolution scaling: smaller GL surface, UI space unchanged. */
    private fun applyRenderScale() {
        try {
            val w = state.uiWidth
            val h = state.uiHeight
            if (w <= 0 || h <= 0) return
            val idx = state.renderScaleIndex.coerceIn(
                0, Perf.RENDER_SCALES.size - 1
            )
            val scale = Perf.RENDER_SCALES[idx]
            val size = Perf.scaledSize(w, h, scale)
            if (idx == appliedScaleIndex &&
                size[0] == appliedSurfaceW &&
                size[1] == appliedSurfaceH
            ) {
                return
            }
            appliedScaleIndex = idx
            appliedSurfaceW = size[0]
            appliedSurfaceH = size[1]
            glView.holder.setFixedSize(size[0], size[1])
        } catch (e: Exception) {
            // Scaling is an optimisation, never a crash source.
        }
    }

    override fun onPause() {
        super.onPause()
        if (state.playing) saveGame()
        // Backgrounding can end in a kill: the save must be on
        // disk before we return (v1.50.0).
        saveWriter.flush()
        // Loops must not keep playing in the background.
        SoundFx.pauseLoops()
        glView.onPause()
    }

    override fun onDestroy() {
        saveWriter.flush()
        // Stop the info ticker and pending saves with the activity
        // (v1.22.0 audit: callbacks outlived the destroyed screen).
        handler.removeCallbacksAndMessages(null)
        SoundFx.pauseLoops()
        lanSession.stop(silent = true)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            state.panelKind != 0 -> closeNativePanel()
            savesOverlay.visibility == View.VISIBLE -> closeSaves()
            settingsOverlay.visibility == View.VISIBLE -> closeSettings()
            enchantOverlay.visibility == View.VISIBLE -> closeEnchant()
            chestOverlay.visibility == View.VISIBLE -> closeChest()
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
        b.textSize = fs(19f)
        b.setTextColor(Color.WHITE)
        b.isAllCaps = false
        val faceColor =
            if (primary) 0xE63E8E41.toInt()
            else 0xCC1E3A4A.toInt()
        val pressedColor =
            if (primary) 0xE62E6E31.toInt()
            else 0xCC142A38.toInt()
        val states =
            android.graphics.drawable.StateListDrawable()
        states.addState(
            intArrayOf(android.R.attr.state_pressed),
            rounded(pressedColor, 0)
        )
        states.addState(
            intArrayOf(), rounded(faceColor, 0)
        )
        b.background = states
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
        title.setShadowLayer(
            dp(4).toFloat(), dp(4).toFloat(),
            dp(4).toFloat(), 0xFF101418.toInt()
        )
        title.textSize = fs(42f)
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        val subtitle = TextView(this)
        subtitle.text = ""
        subtitle.textSize = fs(16f)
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

        val helpButton = menuButton("模板库")
        helpButton.setOnClickListener { onMenuButton(4) }
        panel.addView(helpButton)

        val aboutButton = menuButton("关于")
        aboutButton.setOnClickListener { onMenuButton(5) }
        panel.addView(aboutButton)

        val version = TextView(this)
        version.text = "v" + appVersionName()
        version.textSize = fs(13f)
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
                        .showPixel()
                } else {
                    showNewGameDialog()
                }
            }
            3 -> openSettings()
            4 -> openTemplateLibrary()
            5 -> showAbout()
        }
    }

    /** Show the main menu: C++ drawn when native UI is ready, else Kotlin. */
    private fun showMenu() {
        // Menu music + soft forest ambience (v4.1.0).
        SoundFx.setMusic(
            Ambience.musicFor(
                playing = false, night = false,
                underground = false, dimension = false
            )
        )
        SoundFx.setAmbience(
            Ambience.Choice(Ambience.FOREST_DAY, 0.45f)
        )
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
        panel.background = rounded(0xF01C2B22.toInt(), 24, 0x44FFFFFF, 1)

        val title = TextView(this)
        title.text = "已暂停"
        title.textSize = fs(30f)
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

        pauseModeButton = menuButton(modeLabel())
        pauseModeButton.setOnClickListener {
            toggleMode()
            pauseModeButton.text = modeLabel()
        }
        panel.addView(pauseModeButton)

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

        val help = menuButton("模板库")
        help.setOnClickListener { openTemplateLibrary() }
        panel.addView(help)

        val lan = menuButton("局域网联机")
        lan.setOnClickListener { showLanDialog() }
        panel.addView(lan)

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

    private fun showAbout() {
        AlertDialog.Builder(this)
            .setTitle("关于 TuxunWorld")
            .setMessage(
                "TuxunWorld（图寻世界）v" + appVersionName() + "\n\n" +
                    "一款方块沙盒游戏：无限程序世界，挖矿、盖房子、合成工具、打怪求生，看日出日落。\n\n" +
                    "代码与贴图全部原创，贴图由程序现场生成。\n" +
                    "免费开源，协议 GPLv3，源码见 GitHub 仓库 TuxunWorld。"
            )
            .setPositiveButton("好", null)
            .showPixel()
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
                        if (!state.inventory.creative) {
                            showPickupToast("生存模式不能飞行，创造模式才能飞")
                        } else {
                            state.fly = !state.fly
                        }
                        hudView.invalidate()
                    }
                    TouchRole.PAUSE -> pauseGame()
                    TouchRole.BAG -> openInventory()
                    TouchRole.CRAFT -> openCraft()
                    TouchRole.MINIMAP -> openMap()
                    else -> Unit
                }
            },
            onHotbarTap = { index ->
                if (index >= state.hotbar.size) {
                    openInventory()
                } else {
                    state.selected = index
                }
                SoundFx.playClick()
                hudView.performHapticFeedback(1)
                hudView.invalidate()
            },
            onHotbarLongPress = { index -> dropHotbarStack(index) }
        )
        hud.addView(hudView, FrameLayout.LayoutParams(-1, -1))

        // Crosshair
        val cross = TextView(this)
        cross.text = "+"
        cross.textSize = fs(26f)
        cross.setTextColor(0xE6FFFFFF.toInt())
        cross.gravity = Gravity.CENTER
        cross.setShadowLayer(3f, 0f, 0f, Color.BLACK)
        hud.addView(cross, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER))

        // Target block name + dig progress, under the crosshair.
        val targetBox = LinearLayout(this)
        targetBox.orientation = LinearLayout.VERTICAL
        targetBox.gravity = Gravity.CENTER_HORIZONTAL
        targetText = TextView(this)
        targetText.textSize = fs(15f)
        targetText.setTextColor(Color.WHITE)
        targetText.gravity = Gravity.CENTER
        targetText.setShadowLayer(3f, 0f, 0f, Color.BLACK)
        targetText.background = rounded(0xAA16262E.toInt(), 10, 0x44FFFFFF, 1)
        targetText.setPadding(dp(12), dp(5), dp(12), dp(5))
        targetBox.addView(targetText)
        digBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        digBar.max = 100
        pixelDigBar(digBar)
        digBar.progress = 0
        digBar.visibility = View.INVISIBLE
        targetBox.addView(digBar, LinearLayout.LayoutParams(dp(110), dp(10)))
        val tbLp = FrameLayout.LayoutParams(dp(200), -2, Gravity.CENTER)
        tbLp.topMargin = dp(64)
        hud.addView(targetBox, tbLp)

        // Info top-left.
        infoText = TextView(this)
        infoText.textSize = fs(13f)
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
        pickupToast.textSize = fs(17f)
        pickupToast.setTextColor(Color.WHITE)
        pickupToast.typeface = android.graphics.Typeface.DEFAULT_BOLD
        pickupToast.gravity = Gravity.CENTER
        pickupToast.setShadowLayer(4f, 0f, 0f, Color.BLACK)
        pickupToast.background = rounded(0xAA1E3A4A.toInt(), 12)
        pickupToast.setPadding(dp(14), dp(7), dp(14), dp(7))
        // Villager dialogue + trade is two lines; cap the width so it
        // wraps instead of running off the screen (v1.17.0).
        pickupToast.maxWidth = dp(560)
        pickupToast.alpha = 0f
        val toastLp = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        toastLp.bottomMargin = dp(96)
        hud.addView(pickupToast, toastLp)
        return hud
    }

    private fun itemName(item: Int): String = Items.name(item)

    /**
     * Bag contents: every placeable block and plain item, plus owned
     * enchanted variants as their own stacks (v1.19.0).
     */
    private fun bagItems(): List<Int> {
        val variants = state.inventory.ownedVariants()
        // Survival skips the search filter
        // (v6.374.0): it was computed over the
        // whole catalog then thrown away on
        // the survival path.
        val allItems = Blocks.PLACEABLE + Items.ALL + variants
        if (state.inventory.creative) {
            val catalog = allItems.filter {
                Items.inCategory(it, inventoryCategory)
            }
            return UiLogic.filterItems(
                catalog, inventoryQuery,
                { itemName(it) }, { Items.describe(it) },
                { Items.CATEGORY_NAMES[Items.categoryOf(it)] }
            )
        }
        // Survival custom layout (v6.137.0): only
        // what is really owned (storage remainder
        // after hotbar stacks), each item staying
        // in the cell the player put it in; empty
        // cells stay empty, new pickups fill the
        // first empty cell. No sorting, ever.
        val owned = allItems.filter { item ->
            BagSlots.storageCount(
                state.hotbar, item, state.inventory.count(item)
            ) > 0
        }
        val layout = BagSlots.reconcileLayout(
            state.bagLayout, owned
        )
        if (layout != state.bagLayout) {
            state.bagLayout = layout
        }
        return layout
    }

    /** Display count for a storage cell (0 = empty). */
    private fun bagCellCount(item: Int): Int = when {
        item <= 0 -> 0
        state.inventory.creative -> -1
        else -> BagSlots.storageCount(
            state.hotbar, item, state.inventory.count(item)
        )
    }

    /** Display count for a hotbar slot in the bag. */
    private fun bagHotbarCount(slot: Int, item: Int): Int = when {
        item <= 0 -> 0
        state.inventory.creative -> -1
        else -> BagSlots.slotCount(
            state.hotbar, slot, state.inventory.count(item)
        )
    }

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

    /**
     * Bag info line (v6.117.0): name only. No hardness,
     * use, food or owned-count narration anywhere; the
     * count lives on the cell badge.
     */
    private fun bagInfoText(): String {
        val item = bagSel.info
        return if (item <= 0) "" else itemName(item)
    }

    /** Apply a click-take/place hotbar result. */
    private fun applyBagHotbar(next: List<Int>?) {
        if (next == null) return
        state.hotbar = next
        rebuildHotbar()
        updateHotbar()
        scheduleSave()
    }

    /** Swap the picked bag item into a hotbar slot (v1.24.0). */
    private fun swapBagIntoHotbar(slot: Int) {
        val item = bagSel.selected
        // Main bounds hoist (v6.300.0): direct
        // size checks, no indices ranges.
        if (item <= 0 || slot < 0 ||
            slot >= state.hotbar.size) return
        val next = bagSel.clickHotbar(slot, state.hotbar) ?: return
        state.hotbar = next
        state.selected = slot
        rebuildHotbar()
        updateHotbar()
        SoundFx.playClick()
        showPickupToast(itemName(item) + " 已放入快捷栏")
        scheduleSave()
    }

    /**
     * Creative/survival switch (v1.73.0): immediate effect,
     * saved with the world; LAN guests cannot switch.
     */
    private fun toggleMode() {
        if (!ModeSwitch.canSwitch(lanGuestMode)) {
            SoundFx.playDenied()
            showPickupToast("联机客人不能切换模式，模式由房主世界决定")
            return
        }
        val result = ModeSwitch.toggle(
            state.inventory.creative, state.fly
        )
        state.inventory.creative = result.creative
        state.fly = result.fly
        SoundFx.playClick()
        showPickupToast(
            if (result.creative) {
                "已切换到创造模式：物品无限，可以飞行"
            } else {
                "已切换到生存模式：放方块消耗数量"
            }
        )
        updateHotbar()
        scheduleSave()
    }

    private fun modeLabel(): String =
        ModeSwitch.label(state.inventory.creative, lanGuestMode)

    /** Long-press a bag item: drop one stack (64) in front. */
    private fun dropBagStack(item: Int) {
        val amount = state.inventory.dropAmount(item)
        if (amount <= 0) {
            showPickupToast("没有" + itemName(item) + "了，丢不出来")
            return
        }
        if (!state.inventory.creative) {
            state.inventory.remove(item, amount)
        }
        renderer.requestDropStack(item, amount)
        SoundFx.playClick()
        showPickupToast(
            "丢出 " + itemName(item) + " ×" + amount +
                if (state.inventory.creative) "（创造模式不减数量）" else ""
        )
        updateHotbar()
        scheduleSave()
    }

    /** Long-press a hotbar slot: drop one stack (64) in front. */
    private fun dropHotbarStack(index: Int) {
        val item = state.hotbar.getOrNull(index) ?: return
        if (item <= 0) return
        val amount = state.inventory.dropAmount(item)
        if (amount <= 0) {
            showPickupToast("没有" + itemName(item) + "了，丢不出来")
            return
        }
        if (!state.inventory.creative) {
            state.inventory.remove(item, amount)
        }
        renderer.requestDropStack(item, amount)
        SoundFx.playClick()
        showPickupToast(
            "丢出 " + itemName(item) + " ×" + amount +
                if (state.inventory.creative) "（创造模式不减数量）" else ""
        )
        updateHotbar()
        scheduleSave()
    }

    // ---- inventory panel ------------------------------------------------------

    private var inventoryGridScroll: ScrollView? = null
    private var inventorySearchView: EditText? = null
    private var inventoryTitleView: TextView? = null
    private var inventoryCloseView: Button? = null

    /**
     * Fallback bag (v1.73.0): same four fixed zones as the
     * native panel -- mode + tabs, scrolling array (the only
     * scrolling region), fixed info line, fixed hotbar --
     * inside a panel that always fits the screen.
     */
    private fun buildInventory(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x99000000.toInt())
        val panel = LinearLayout(this)
        inventoryPanel = panel
        creativeRoot = null
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(10), dp(8), dp(10), dp(8))
        panel.background = rounded(0xFFC6C6C6.toInt(), 0)

        val title = TextView(this)
        inventoryTitleView = title
        title.text = "背包"
        title.textSize = fs(24f)
        title.setTextColor(0xFF2B2B2B.toInt())
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        modeButton = menuButton(modeLabel())
        modeButton.setOnClickListener {
            toggleMode()
            refreshInventory()
        }
        val modeLp = LinearLayout.LayoutParams(-1, dp(44))
        modeLp.topMargin = dp(6)
        modeButton.layoutParams = modeLp
        panel.addView(modeButton)

        // Catalog search (v6.7.0): name / description /
        // category, stacked with the category tabs.
        val search = EditText(this)
        pixelizeInput(search)
        search.hint = "搜索物品"
        search.textSize = fs(16f)
        search.setTextColor(Color.WHITE)
        search.setHintTextColor(0x99FFFFFF.toInt())
        search.background = rounded(0xCC16262E.toInt(), 10, 0x44FFFFFF, 1)
        search.setPadding(dp(14), dp(8), dp(14), dp(8))
        search.isSingleLine = true
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                c: CharSequence?, a: Int, b: Int, d: Int
            ) = Unit
            override fun onTextChanged(
                c: CharSequence?, a: Int, b: Int, d: Int
            ) {
                inventoryQuery = c?.toString() ?: ""
                refreshInventory()
            }
            override fun afterTextChanged(e: Editable?) = Unit
        })
        inventorySearchView = search
        panel.addView(
            search,
            LinearLayout.LayoutParams(-1, dp(48)).apply {
                topMargin = dp(6)
            }
        )

        inventoryTabs = LinearLayout(this)
        inventoryTabs.orientation = LinearLayout.HORIZONTAL
        inventoryTabs.layoutParams = LinearLayout.LayoutParams(-1, dp(46))
            .apply { topMargin = dp(6) }
        panel.addView(inventoryTabs)

        inventoryGrid = LinearLayout(this)
        inventoryGrid.orientation = LinearLayout.VERTICAL
        val gridScroll = ScrollView(this)
        gridScroll.isFillViewport = false
        attachView(
            gridScroll, inventoryGrid,
            FrameLayout.LayoutParams(-1, -2)
        )
        inventoryGridScroll = gridScroll
        panel.addView(
            gridScroll,
            LinearLayout.LayoutParams(-1, 0, 1f).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        )

        inventoryPreview = TextView(this)
        inventoryPreview.textSize = fs(15f)
        inventoryPreview.setTextColor(0xFF2B2B2B.toInt())
        inventoryPreview.gravity = Gravity.CENTER
        inventoryPreview.maxLines = 2
        inventoryPreview.ellipsize =
            android.text.TextUtils.TruncateAt.END
        inventoryPreview.background = rounded(0xCC16262E.toInt(), 12)
        inventoryPreview.setPadding(dp(14), dp(6), dp(14), dp(6))
        panel.addView(
            inventoryPreview,
            LinearLayout.LayoutParams(-1, dp(46))
        )

        inventoryHotbarRow = LinearLayout(this)
        inventoryHotbarRow.orientation = LinearLayout.HORIZONTAL
        inventoryHotbarRow.gravity = Gravity.CENTER
        panel.addView(
            inventoryHotbarRow,
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(6)
            }
        )

        val close = menuButton("关闭", primary = true)
        inventoryCloseView = close
        close.setOnClickListener { closeInventory() }
        val closeLp = LinearLayout.LayoutParams(dp(300), dp(48))
        closeLp.topMargin = dp(8)
        closeLp.gravity = Gravity.CENTER_HORIZONTAL
        close.layoutParams = closeLp
        panel.addView(close)

        val lp = FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)
        lp.leftMargin = dp(8)
        lp.rightMargin = dp(8)
        lp.topMargin = dp(6)
        lp.bottomMargin = dp(6)
        overlay.addView(panel, lp)
        return overlay
    }


    /**
     * One-screen classic survival bag (v6.117.0):
     * no player figure; armor column + crafting with
     * its info on the left, 3x9 storage on the right,
     * hotbar along the bottom, cells sized to fill
     * the panel width on one screen. Slot artwork is
     * the Kenney CC0 slot (see slotDrawable).
     */
    private fun refreshSurvivalBag() {
        creativeRoot?.visibility = View.GONE
        inventoryGridScroll?.visibility = View.VISIBLE
        modeButton.visibility = View.GONE
        inventoryTitleView?.visibility = View.GONE
        inventorySearchView?.visibility = View.GONE
        inventoryTabs.visibility = View.GONE
        inventoryPreview.visibility = View.GONE
        inventoryHotbarRow.visibility = View.GONE
        inventoryCloseView?.visibility = View.GONE
        inventoryGrid.removeAllViews()
        val dm = resources.displayMetrics
        val screenWDp = dm.widthPixels / dm.density
        val screenHDp = dm.heightPixels / dm.density
        val panelWDp = screenWDp - 16f
        val panelHDp = screenHDp - 12f
        val cellDp = BagLayout.survivalCellDp(panelWDp, panelHDp)
        val cell = dp(cellDp.toInt())
        val gap = dp(2)

        fun cellView(
            item: Int, count: Int, selected: Boolean,
            label: String = "",
            wDp: Float = cellDp, hDp: Float = cellDp,
            onClick: () -> Unit,
            onLong: (() -> Unit)? = null
        ): FrameLayout {
            val frame = FrameLayout(this)
            frame.background = slotDrawable(selected)
            if (item > 0 && count > 0) {
                val icon = android.widget.ImageView(this)
                icon.setImageBitmap(itemIconBitmap(item))
                val iconDp = (min(wDp, hDp) * 0.84f).toInt()
                frame.addView(
                    icon,
                    FrameLayout.LayoutParams(
                        dp(iconDp), dp(iconDp), Gravity.CENTER
                    )
                )
                if (count > 1) {
                    val badge = TextView(this)
                    badge.text = count.toString()
                    badge.textSize = fs(14f)
                    badge.setTextColor(Color.WHITE)
                    badge.typeface =
                        android.graphics.Typeface.DEFAULT_BOLD
                    badge.setShadowLayer(
                        3f, 0f, 1f, Color.BLACK
                    )
                    badge.setPadding(dp(2), 0, dp(2), 0)
                    frame.addView(
                        badge,
                        FrameLayout.LayoutParams(
                            -2, -2, Gravity.END or Gravity.BOTTOM
                        ).apply {
                            rightMargin = dp(3)
                            bottomMargin = dp(3)
                        }
                    )
                }
            } else if (label.isNotEmpty()) {
                val text = TextView(this)
                text.text = label
                text.textSize = fs(13f)
                text.setTextColor(0xFF2B2B2B.toInt())
                text.typeface =
                    android.graphics.Typeface.DEFAULT_BOLD
                text.gravity = Gravity.CENTER
                frame.addView(
                    text,
                    FrameLayout.LayoutParams(-1, -1)
                )
            }
            frame.setOnClickListener {
                onClick()
                refreshInventory()
            }
            if (onLong != null) {
                frame.setOnLongClickListener {
                    onLong()
                    refreshInventory()
                    true
                }
            }
            frame.layoutParams = LinearLayout.LayoutParams(
                dp(wDp.toInt()), dp(hDp.toInt())
            ).apply {
                leftMargin = gap; rightMargin = gap
                topMargin = gap; bottomMargin = gap
            }
            return frame
        }

        // Title row: bag + mode + close.
        val titleRow = LinearLayout(this)
        titleRow.orientation = LinearLayout.HORIZONTAL
        titleRow.gravity = Gravity.CENTER_VERTICAL
        val titleText = TextView(this)
        titleText.text = "背包"
        titleText.textSize = fs(22f)
        titleText.setTextColor(0xFF2B2B2B.toInt())
        titleText.typeface = android.graphics.Typeface.DEFAULT_BOLD
        titleRow.addView(
            titleText,
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        val modeBtn = menuButton(modeLabel())
        modeBtn.textSize = fs(15f)
        modeBtn.setOnClickListener {
            toggleMode()
            refreshInventory()
        }
        titleRow.addView(
            modeBtn,
            LinearLayout.LayoutParams(dp(96), dp(40)).apply {
                rightMargin = dp(8)
            }
        )
        val closeBtn = menuButton("关闭", primary = true)
        closeBtn.setOnClickListener { closeInventory() }
        titleRow.addView(
            closeBtn,
            LinearLayout.LayoutParams(dp(96), dp(40))
        )
        inventoryGrid.addView(titleRow)

        // Crafting grid (v6.137.0): only what the
        // player placed can match a recipe. Tapping
        // a block never auto-shows its recipe.
        val recipe = Crafting.matchGrid(craftGrid.toList())

        // Main row: armor + crafting | storage 3x9.
        val main = LinearLayout(this)
        main.orientation = LinearLayout.HORIZONTAL
        main.gravity = Gravity.TOP
        val armorCol = LinearLayout(this)
        armorCol.orientation = LinearLayout.VERTICAL
        for (label in listOf("头盔", "胸甲", "护腿", "靴子")) {
            armorCol.addView(
                cellView(0, 0, false, label, onClick = {
                    showPickupToast("盔甲系统还没做，先占个位")
                })
            )
        }
        main.addView(armorCol)

        val craftCol = LinearLayout(this)
        craftCol.orientation = LinearLayout.VERTICAL
        val craftTitle = TextView(this)
        craftTitle.text = "合成"
        craftTitle.textSize = fs(16f)
        craftTitle.setTextColor(0xFF2B2B2B.toInt())
        craftTitle.typeface =
            android.graphics.Typeface.DEFAULT_BOLD
        craftTitle.gravity = Gravity.CENTER
        craftCol.addView(craftTitle)
        val craftRow = LinearLayout(this)
        craftRow.orientation = LinearLayout.HORIZONTAL
        craftRow.gravity = Gravity.CENTER_VERTICAL
        val grid2 = LinearLayout(this)
        grid2.orientation = LinearLayout.VERTICAL
        for (r in 0 until 2) {
            val rowLayout = LinearLayout(this)
            rowLayout.orientation = LinearLayout.HORIZONTAL
            for (c in 0 until 2) {
                val cellIndex = r * 2 + c
                val placed = craftGrid[cellIndex]
                rowLayout.addView(
                    cellView(
                        placed, if (placed > 0) 1 else 0,
                        false, onClick = {
                            val pick = bagSel.selected
                            if (pick > 0) {
                                craftGrid[cellIndex] = pick
                                bagSel.showInfo(pick)
                                bagSel.clearPick()
                            } else if (placed > 0) {
                                craftGrid[cellIndex] = 0
                            }
                            SoundFx.playClick()
                        }
                    )
                )
            }
            grid2.addView(rowLayout)
        }
        craftRow.addView(grid2)
        val arrow = TextView(this)
        arrow.text = "→"
        arrow.textSize = fs(28f)
        arrow.setTextColor(0xFF2B2B2B.toInt())
        arrow.gravity = Gravity.CENTER
        craftRow.addView(
            arrow,
            LinearLayout.LayoutParams(dp(40), -2)
        )
        craftRow.addView(
            cellView(
                recipe?.result ?: 0,
                recipe?.resultCount ?: 0,
                recipe != null &&
                    Crafting.canCraft(state.inventory, recipe),
                onClick = {
                    if (recipe != null) {
                        if (Crafting.craft(
                                state.inventory, recipe
                            )
                        ) {
                            craftGrid.fill(0)
                            SoundFx.playCraft()
                            showPickupToast(
                                "合成 " + itemName(recipe.result) +
                                    " ×" + recipe.resultCount
                            )
                            updateHotbar()
                            scheduleSave()
                        } else {
                            SoundFx.playDenied()
                            showPickupToast(
                                Crafting.missingText(
                                    state.inventory, recipe
                                ) ?: "材料不够"
                            )
                        }
                    }
                }
            )
        )
        craftCol.addView(craftRow)
        val info = TextView(this)
        info.text = bagInfoText()
        info.textSize = fs(15f)
        info.setTextColor(0xFF2B2B2B.toInt())
        info.typeface = android.graphics.Typeface.DEFAULT_BOLD
        info.maxLines = 4
        craftCol.addView(
            info,
            LinearLayout.LayoutParams(
                (cell * 3.7f).toInt(), -2
            ).apply {
                topMargin = dp(4)
                leftMargin = dp(4)
                rightMargin = dp(4)
            }
        )
        main.addView(craftCol)

        val storageCol = LinearLayout(this)
        storageCol.orientation = LinearLayout.VERTICAL
        val items = bagItems()
        var rowLayout: LinearLayout? = null
        for ((index, item) in items.withIndex()) {
            if (index % 9 == 0) {
                rowLayout = LinearLayout(this)
                rowLayout.orientation = LinearLayout.HORIZONTAL
                storageCol.addView(rowLayout)
            }
            rowLayout?.addView(
                cellView(
                    item, bagCellCount(item),
                    item > 0 && item == bagSel.selected &&
                        bagSel.heldFromCell == index,
                    onClick = {
                        val (nextHot, nextLayout) =
                            bagSel.clickStorageCell(
                                index, item, state.hotbar,
                                state.bagLayout
                            )
                        if (nextLayout != null) {
                            state.bagLayout = nextLayout
                        }
                        applyBagHotbar(nextHot)
                        if (nextHot != null ||
                            nextLayout != null
                        ) {
                            scheduleSave()
                        }
                        SoundFx.playClick()
                    },
                    onLong = {
                        if (item > 0) {
                            bagSel.showInfo(item)
                            dropBagStack(item)
                        }
                    }
                )
            )
        }
        main.addView(storageCol)
        inventoryGrid.addView(main)

        // Hotbar row along the bottom, full width.
        val hotRow = LinearLayout(this)
        hotRow.orientation = LinearLayout.HORIZONTAL
        hotRow.gravity = Gravity.CENTER_HORIZONTAL
        val hotWDp = cellDp
        for ((slot, item) in state.hotbar.withIndex()) {
            val count = bagHotbarCount(slot, item)
            hotRow.addView(
                cellView(
                    BagSlots.displayItem(item, count, false),
                    count, slot == state.selected,
                    wDp = hotWDp,
                    onClick = {
                        val wasHeld = bagSel.selected > 0
                        val fromCell = bagSel.heldFromCell
                        val pick = bagSel.selected
                        val target = state.hotbar[slot]
                        val next = bagSel.clickHotbarCell(
                            slot, state.hotbar
                        )
                        applyBagHotbar(next)
                        if (next != null && fromCell >= 0 &&
                            pick > 0 &&
                            BagSlots.storageCount(
                                state.hotbar, pick,
                                state.inventory.count(pick)
                            ) <= 0
                        ) {
                            // Swapped-out item takes the
                            // source cell (v6.137.0).
                            val layout =
                                state.bagLayout.toMutableList()
                            if (fromCell >= 0 &&
                                fromCell < layout.size) {
                                layout[fromCell] =
                                    if (target > 0 &&
                                        target != pick
                                    ) {
                                        target
                                    } else {
                                        0
                                    }
                                state.bagLayout = layout
                            }
                        }
                        if (next != null) scheduleSave()
                        if (!wasHeld) state.selected = slot
                        SoundFx.playClick()
                        updateHotbar()
                    },
                    onLong = { dropHotbarStack(slot) }
                )
            )
        }
        inventoryGrid.addView(hotRow)
    }

    /**
     * Creative bag, rebuilt from scratch
     * (v6.152.0 device order). The old creative
     * branch is deleted, not reused: classic
     * icon tabs top and bottom, scrolling slot
     * grid, name line, hotbar with delete slot.
     * Survival (refreshSurvivalBag) is untouched.
     */
    private var creativeRoot: LinearLayout? = null
    private var creativeTopTabs: LinearLayout? = null
    private var creativeBottomTabs: LinearLayout? = null
    private var creativeSearchRow: LinearLayout? = null
    private var creativeGrid: LinearLayout? = null
    private var creativeGridScroll: ScrollView? = null
    private var creativeNameIcon:
        android.widget.ImageView? = null
    private var creativeNameText: TextView? = null
    private var creativeHotbarRow: LinearLayout? = null
    private var creativeTab = CreativeBag.TAB_ALL
    private var creativeQuery = ""
    private val creativeCursor = CreativeCursor()
    private var creativeItems: List<Int> = emptyList()
    private var creativeShown = 0

    private fun refreshInventory() {
        if (!state.inventory.creative) {
            refreshSurvivalBag()
            return
        }
        refreshCreativeBag()
    }

    private fun creativeCellDp(): Int {
        val dm = resources.displayMetrics
        val contentWDp = dm.widthPixels / dm.density - 36f
        val cols = CreativeBag.cols(contentWDp)
        return (contentWDp / cols).toInt().coerceAtLeast(44)
    }

    private fun buildCreativeRoot(): LinearLayout {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        creativeTopTabs = LinearLayout(this)
        creativeTopTabs?.orientation =
            LinearLayout.HORIZONTAL
        val tabScroll =
            android.widget.HorizontalScrollView(this)
        tabScroll.isHorizontalScrollBarEnabled = false
        tabScroll.addView(creativeTopTabs)
        root.addView(
            tabScroll,
            LinearLayout.LayoutParams(-1, dp(60))
        )
        creativeSearchRow = LinearLayout(this)
        creativeSearchRow?.orientation =
            LinearLayout.HORIZONTAL
        val search = EditText(this)
        pixelizeInput(search)
        search.hint = "搜索物品"
        search.textSize = fs(16f)
        search.setTextColor(0xFF2B2B2B.toInt())
        search.setHintTextColor(0x882B2B2B.toInt())
        search.background = rounded(
            0xFF8B8B8B.toInt(), 0, 0xFF373737.toInt(), 2
        )
        search.setPadding(dp(14), dp(8), dp(14), dp(8))
        search.isSingleLine = true
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                c: CharSequence?, a: Int, b: Int, d: Int
            ) = Unit
            override fun onTextChanged(
                c: CharSequence?, a: Int, b: Int, d: Int
            ) {
                creativeQuery = c?.toString() ?: ""
                refreshCreativeGrid()
            }
            override fun afterTextChanged(e: Editable?) = Unit
        })
        creativeSearchRow?.addView(
            search, LinearLayout.LayoutParams(-1, dp(48))
        )
        root.addView(
            creativeSearchRow,
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
        )
        creativeGrid = LinearLayout(this)
        creativeGrid?.orientation = LinearLayout.VERTICAL
        creativeGridScroll = ScrollView(this)
        creativeGridScroll?.isFillViewport = false
        creativeGridScroll?.setOnScrollChangeListener {
                v, _, scrollY, _, _ ->
            val child = (v as ScrollView).getChildAt(0)
            if (child != null &&
                scrollY + v.height >= child.height - dp(240)
            ) {
                appendCreativeRows()
            }
        }
        attachView(
            creativeGridScroll!!, creativeGrid!!,
            FrameLayout.LayoutParams(-1, -2)
        )
        root.addView(
            creativeGridScroll,
            LinearLayout.LayoutParams(-1, 0, 1f).apply {
                topMargin = dp(6)
                bottomMargin = dp(6)
            }
        )
        val nameRow = LinearLayout(this)
        nameRow.orientation = LinearLayout.HORIZONTAL
        nameRow.gravity = Gravity.CENTER_VERTICAL
        creativeNameIcon = android.widget.ImageView(this)
        nameRow.addView(
            creativeNameIcon,
            LinearLayout.LayoutParams(dp(40), dp(40))
        )
        creativeNameText = TextView(this)
        creativeNameText?.textSize = fs(18f)
        creativeNameText?.setTextColor(0xFF2B2B2B.toInt())
        creativeNameText?.typeface =
            android.graphics.Typeface.DEFAULT_BOLD
        creativeNameText?.maxLines = 1
        creativeNameText?.ellipsize =
            android.text.TextUtils.TruncateAt.END
        nameRow.addView(
            creativeNameText,
            LinearLayout.LayoutParams(0, -2, 1f).apply {
                leftMargin = dp(10)
            }
        )
        val toSurvival = menuButton("生存")
        toSurvival.setOnClickListener {
            toggleMode()
            SoundFx.playClick()
            refreshInventory()
        }
        nameRow.addView(
            toSurvival,
            LinearLayout.LayoutParams(dp(110), dp(44))
        )
        root.addView(
            nameRow, LinearLayout.LayoutParams(-1, dp(40))
        )
        creativeHotbarRow = LinearLayout(this)
        creativeHotbarRow?.orientation =
            LinearLayout.HORIZONTAL
        creativeHotbarRow?.gravity = Gravity.CENTER
        root.addView(
            creativeHotbarRow,
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(4)
                bottomMargin = dp(6)
            }
        )
        return root
    }

    private fun creativeTabCell(
        tab: CreativeBag.Tab
    ): LinearLayout {
        val selected = tab.id == creativeTab
        val cell = LinearLayout(this)
        cell.orientation = LinearLayout.VERTICAL
        cell.gravity = Gravity.CENTER
        cell.background = rounded(
            if (selected) {
                0xFFFFFFFF.toInt()
            } else {
                0xFF9A9A9A.toInt()
            },
            0, 0xFF373737.toInt(), 2
        )
        val icon = android.widget.ImageView(this)
        icon.setImageBitmap(itemIconBitmap(tab.icon))
        cell.addView(
            icon, LinearLayout.LayoutParams(dp(32), dp(32))
        )
        val label = TextView(this)
        label.text = tab.label
        label.textSize = fs(13f)
        label.setTextColor(0xFF2B2B2B.toInt())
        label.gravity = Gravity.CENTER
        cell.addView(label)
        cell.setOnClickListener {
            if (creativeTab != tab.id) {
                creativeTab = tab.id
                SoundFx.playClick()
                it.performHapticFeedback(1)
                refreshCreativeBag()
                creativeGridScroll?.scrollTo(0, 0)
            }
        }
        cell.layoutParams = LinearLayout.LayoutParams(
            dp(76), dp(56)
        ).apply {
            leftMargin = dp(3)
            rightMargin = dp(3)
        }
        return cell
    }

    private fun refreshCreativeTabs() {
        creativeTopTabs?.removeAllViews()
        for (tab in CreativeBag.SINGLE_TABS) {
            creativeTopTabs?.addView(creativeTabCell(tab))
        }
        val close = LinearLayout(this)
        close.orientation = LinearLayout.VERTICAL
        close.gravity = Gravity.CENTER
        close.background = rounded(
            0xFF9A9A9A.toInt(), 0, 0xFF373737.toInt(), 2
        )
        val x = TextView(this)
        x.text = "✕"
        x.textSize = fs(24f)
        x.setTextColor(0xFFB03030.toInt())
        x.gravity = Gravity.CENTER
        close.addView(x)
        val label = TextView(this)
        label.text = "关闭"
        label.textSize = fs(13f)
        label.setTextColor(0xFF2B2B2B.toInt())
        label.gravity = Gravity.CENTER
        close.addView(label)
        close.setOnClickListener {
            SoundFx.playClick()
            closeInventory()
        }
        close.layoutParams = LinearLayout.LayoutParams(
            dp(76), dp(56)
        ).apply {
            leftMargin = dp(3)
            rightMargin = dp(3)
        }
        creativeTopTabs?.addView(close)
        creativeSearchRow?.visibility =
            if (creativeTab == CreativeBag.TAB_SEARCH) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    private fun refreshCreativeGrid() {
        val grid = creativeGrid ?: return
        grid.removeAllViews()
        creativeItems = CreativeBag.itemsFor(
            creativeTab, creativeQuery
        )
        creativeShown = 0
        if (creativeItems.isEmpty()) {
            val empty = TextView(this)
            empty.text = "没有物品"
            empty.textSize = fs(16f)
            empty.setTextColor(0xFF2B2B2B.toInt())
            empty.gravity = Gravity.CENTER
            empty.setPadding(dp(16), dp(32), dp(16), dp(32))
            grid.addView(empty)
            return
        }
        appendCreativeRows()
        grid.alpha = 0f
        grid.animate().alpha(1f).setDuration(140).start()
    }

    /** Build the next batch of grid rows only
     *  (v6.210.0): all/search used to build the
     *  whole catalog synchronously and crash. */
    private fun appendCreativeRows() {
        val grid = creativeGrid ?: return
        if (creativeShown >= creativeItems.size) return
        val cellDp = creativeCellDp()
        val dm = resources.displayMetrics
        val cols = CreativeBag.cols(
            dm.widthPixels / dm.density - 36f
        )
        val end = minOf(
            creativeItems.size,
            creativeShown + cols * CreativeBag.GRID_BATCH_ROWS
        )
        var row: LinearLayout? = null
        for (index in creativeShown until end) {
            val item = creativeItems[index]
            if (index % cols == 0) {
                row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_HORIZONTAL
                grid.addView(row)
            }
            val cell = FrameLayout(this)
            cell.background = slotDrawable(
                item == creativeCursor.held
            )
            val icon = android.widget.ImageView(this)
            icon.setImageBitmap(itemIconBitmap(item))
            val iconDp = (cellDp * 0.84f).toInt()
            cell.addView(
                icon,
                FrameLayout.LayoutParams(
                    dp(iconDp), dp(iconDp), Gravity.CENTER
                )
            )
            cell.setOnClickListener {
                creativeCursor.clickCatalog(item)
                creativeNameText?.text = itemName(item)
                SoundFx.playClick()
                it.performHapticFeedback(1)
                refreshCreativeName()
            }
            cell.setOnLongClickListener {
                creativeNameText?.text = itemName(item)
                true
            }
            cell.layoutParams = LinearLayout.LayoutParams(
                dp(cellDp - 4), dp(cellDp - 4)
            ).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
                topMargin = dp(2)
                bottomMargin = dp(2)
            }
            row?.addView(cell)
        }
        creativeShown = end
    }

    private fun refreshCreativeName() {
        val held = creativeCursor.held
        if (held > 0) {
            creativeNameIcon?.visibility = View.VISIBLE
            creativeNameIcon?.setImageBitmap(
                itemIconBitmap(held)
            )
            creativeNameText?.text = itemName(held)
        } else {
            creativeNameIcon?.visibility = View.INVISIBLE
            if (creativeNameText?.text.isNullOrEmpty()) {
                creativeNameText?.text = ""
            }
        }
    }

    private fun refreshCreativeHotbar() {
        val row = creativeHotbarRow ?: return
        row.removeAllViews()
        val cellDp = creativeCellDp()
        for ((slot, item) in state.hotbar.withIndex()) {
            val cell = FrameLayout(this)
            cell.background = slotDrawable(
                slot == state.selected
            )
            if (item > 0) {
                val icon = android.widget.ImageView(this)
                icon.setImageBitmap(itemIconBitmap(item))
                val iconDp = (cellDp * 0.84f).toInt()
                cell.addView(
                    icon,
                    FrameLayout.LayoutParams(
                        dp(iconDp), dp(iconDp),
                        Gravity.CENTER
                    )
                )
            }
            cell.setOnClickListener {
                val next = creativeCursor.clickHotbar(
                    slot, state.hotbar
                )
                if (next != null) {
                    state.hotbar = next
                    updateHotbar()
                    scheduleSave()
                }
                state.selected = slot
                SoundFx.playClick()
                it.performHapticFeedback(1)
                refreshCreativeName()
                refreshCreativeHotbar()
            }
            cell.setOnLongClickListener {
                if (item > 0) {
                    creativeNameText?.text = itemName(item)
                }
                true
            }
            cell.layoutParams = LinearLayout.LayoutParams(
                dp(cellDp - 4), dp(cellDp - 4)
            ).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
            row.addView(cell)
        }
        val delete = FrameLayout(this)
        delete.background = slotDrawable(false)
        val x = TextView(this)
        x.text = "✕"
        x.textSize = fs(26f)
        x.setTextColor(0xFFB03030.toInt())
        x.gravity = Gravity.CENTER
        delete.addView(
            x, FrameLayout.LayoutParams(-1, -1)
        )
        delete.setOnClickListener {
            creativeCursor.clickDelete()
            creativeNameText?.text = ""
            SoundFx.playClick()
            refreshCreativeName()
        }
        delete.layoutParams = LinearLayout.LayoutParams(
            dp(cellDp - 4), dp(cellDp - 4)
        ).apply {
            leftMargin = dp(10)
            rightMargin = dp(2)
        }
        row.addView(delete)
    }

    private fun refreshCreativeBag() {
        if (creativeRoot == null) {
            creativeRoot = buildCreativeRoot()
            inventoryPanel.addView(
                creativeRoot,
                LinearLayout.LayoutParams(-1, 0, 1f)
            )
        }
        for (i in 0 until inventoryPanel.childCount) {
            val child = inventoryPanel.getChildAt(i)
            child.visibility =
                if (child === creativeRoot) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
        }
        refreshCreativeTabs()
        refreshCreativeGrid()
        refreshCreativeName()
        refreshCreativeHotbar()
    }


    private var mapOverlay: FrameLayout? = null

    /** Fullscreen map page (v1.24.0), shared by native + fallback. */
    private fun openMap() {
        if (mapOverlay != null || !state.playing) return
        state.frozen = true
        SoundFx.playClick()
        val overlay = FrameLayout(this)
        val map = MapView(this, state)
        map.onMarkerChanged = { scheduleSave(); hudView.invalidate() }
        map.onTeleportRequest = { tx, tz ->
            confirmMapTeleport(tx, tz)
        }
        overlay.addView(map, FrameLayout.LayoutParams(-1, -1))
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.END
        fun mapButton(text: String, action: () -> Unit): Button {
            val b = menuButton(text)
            b.layoutParams = LinearLayout.LayoutParams(dp(84), dp(52))
                .apply { leftMargin = dp(10) }
            b.setOnClickListener { action() }
            return b
        }
        bar.addView(mapButton("放大") { map.zoomBy(1.5f) })
        bar.addView(mapButton("缩小") { map.zoomBy(1f / 1.5f) })
        bar.addView(mapButton("回玩家") { map.centerOnPlayer() })
        bar.addView(mapButton("关闭") { closeMap() })
        val barLp = FrameLayout.LayoutParams(-1, dp(64), Gravity.TOP)
        barLp.topMargin = dp(44)
        barLp.rightMargin = dp(12)
        overlay.addView(bar, barLp)
        overlay.alpha = 0f
        overlay.scaleX = 0.96f
        overlay.scaleY = 0.96f
        (window.decorView as? FrameLayout)?.addView(
            overlay, FrameLayout.LayoutParams(-1, -1)
        ) ?: run {
            val root = findViewById<FrameLayout>(android.R.id.content)
            root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        }
        mapOverlay = overlay
        overlay.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(220).start()
    }

    /**
     * Creative map teleport (v1.73.0): confirm first, then
     * land safely above the surface at the tapped point.
     * Position is saved; terrain is never modified.
     */
    private fun confirmMapTeleport(tx: Int, tz: Int) {
        if (!MapTeleport.canTeleport(state.inventory.creative) &&
            !state.world.isEarth
        ) {
            showPickupToast("生存模式不能传送，切到创造模式再试")
            return
        }
        val w = state.world
        val dist = kotlin.math.hypot(
            tx - state.pxD, tz - state.pzD
        ).toInt()
        val terrain = MapView.biomeName(
            w.biomeAt(tx, tz), w.terrainHeight(tx, tz),
            w.seaLevel
        )
        // Pin preview (v6.12.0): the map itself stays
        // label-free; tapping a pin shows the real
        // place name first, teleport only on confirm.
        val placeName = if (w.isEarth1to1) {
            EarthUrban.placeLabelAt(
                tx, tz, terrain,
                Earth1to1.elevAtLocal(tx, tz)
            )
        } else if (w.isBeijing) {
            BeijingTemplate.nameAt(tx, tz, w.earthScale)
        } else if (w.isEarth) {
            EarthTemplate.nameAt(tx, tz, w.earthScale)
        } else {
            ""
        }
        AlertDialog.Builder(this)
            .setTitle(
                if (placeName.isNotEmpty()) {
                    "传送到$placeName？"
                } else {
                    "传送到标记点？"
                }
            )
            .setMessage(
                (if (placeName.isNotEmpty()) {
                    "$placeName · "
                } else {
                    ""
                }) +
                    "坐标 $tx, $tz · $terrain · 距你约 $dist 格\n" +
                    "将落在地表上方的安全位置。"
            )
            .setPositiveButton("传送") { _, _ ->
                val topSolid = if (
                    w.isChunkLoaded(w.chunkXOf(tx), w.chunkZOf(tz))
                ) {
                    w.heightAt(tx, tz)
                } else {
                    -1
                }
                state.pxD = tx + 0.5
                state.pzD = tz + 0.5
                state.py = MapTeleport.landingY(
                    w.terrainHeight(tx, tz), topSolid, w.seaLevel
                )
                state.vx = 0f; state.vy = 0f; state.vz = 0f
                state.digHeld = false
                state.placeHeld = false
                SoundFx.playClick()
                showPickupToast("已传送到 $tx, $tz")
                maybeFetchOsmCity(tx, tz)
                closeMap()
                scheduleSave()
            }
            .setNegativeButton("取消", null)
            .showPixel()
    }

    private fun closeMap() {
        val overlay = mapOverlay ?: return
        mapOverlay = null
        SoundFx.playClick()
        overlay.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f)
            .setDuration(180)
            .withEndAction {
                (overlay.parent as? android.view.ViewGroup)
                    ?.removeView(overlay)
            }
            .start()
        state.frozen = false
        hudView.invalidate()
    }

    private fun openInventory() {
        if (!state.playing) return
        // Selection reset (v1.73.0): info shows the held item
        // until a cell is tapped; no stale pick survives.
        bagSel.open(state.hotbar.getOrElse(state.selected) { -1 })
        creativeCursor.open()
        craftGrid.fill(0)
        state.frozen = true
        state.digHeld = false
        state.placeHeld = false
        // Creative uses its own rebuilt tab bag
        // (v6.152.0); survival keeps its classic
        // slot bag. The two share no layout.
        if (!::inventoryGrid.isInitialized ||
            inventoryOverlay.childCount == 0
        ) {
            try {
                val rebuilt = buildInventory()
                val idx =
                    rootLayout.indexOfChild(inventoryOverlay)
                (inventoryOverlay.parent as?
                    android.view.ViewGroup)
                    ?.removeView(inventoryOverlay)
                inventoryOverlay = rebuilt
                if (idx >= 0) {
                    rootLayout.addView(
                        inventoryOverlay, idx,
                        FrameLayout.LayoutParams(-1, -1)
                    )
                } else {
                    attachView(
                        rootLayout, inventoryOverlay,
                        FrameLayout.LayoutParams(-1, -1)
                    )
                }
                inventoryOverlay.visibility = View.GONE
            } catch (e: Throwable) {
                Breadcrumbs.add("背包界面重建失败已兜底")
                writeCrashEntry(Thread.currentThread(), e)
                state.frozen = false
                showPickupToast("背包界面打开失败")
                return
            }
        }
        refreshInventory()
        inventoryOverlay.visibility = View.VISIBLE
        inventoryOverlay.alpha = 0f
        inventoryOverlay.animate().alpha(1f).setDuration(160).start()
    }

    private fun closeInventory() {
        craftGrid.fill(0)
        inventoryOverlay.visibility = View.GONE
        if (pauseOverlay.visibility != View.VISIBLE &&
            craftOverlay.visibility != View.VISIBLE
        ) state.frozen = false
        updateHotbar()
        saveGame()
    }

    // ---- chest screen (v1.87.0) -------------------------------------------
    // Left: bag stacks + hotbar below. Right: the chest grid.
    // Cell views are pooled and only dirty cells rebind; item
    // icons are cached bitmaps keyed by (item, art style).

    private class ChestCell(
        val root: FrameLayout,
        val icon: android.widget.ImageView,
        val count: TextView,
        var shown: SlotStack = SlotStack.EMPTY,
        var shownSelected: Boolean = false,
        var shownCreative: Boolean = false
    )

    private lateinit var chestOverlay: FrameLayout
    private lateinit var chestBagGrid: LinearLayout
    private lateinit var chestGrid: LinearLayout
    private lateinit var chestDetail: TextView
    private lateinit var chestHotbarRow: LinearLayout
    private lateinit var chestCursorView: FrameLayout
    private lateinit var chestCursorIcon: android.widget.ImageView
    private lateinit var chestCursorCount: TextView
    private var chestTransfer: ChestTransfer? = null
    private var chestDetailItem = -1
    private var chestLastTapKey = ""
    private var chestLastTapMs = 0L
    private val chestBagCells = ArrayList<ChestCell>()
    private val chestCells = ArrayList<ChestCell>()
    private val chestHotbarCells = ArrayList<ChestCell>()
    private var chestBagCols = 0
    private var chestBagRowsBuilt = -1
    private val iconBitmaps = HashMap<Long, android.graphics.Bitmap>()
    private val iconCacheModel = IconCacheModel()

    /** Cached item icon bitmap (v1.87.0); style switch clears. */
    private fun itemIconBitmap(item: Int): android.graphics.Bitmap {
        val key = iconCacheModel.key(item, settingStyle)
        iconBitmaps[key]?.let {
            iconCacheModel.touch(item, settingStyle)
            return it
        }
        iconCacheModel.touch(item, settingStyle)
        val size = 112
        val bmp = android.graphics.Bitmap.createBitmap(
            size, size, android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        Textures.drawBlockIcon(
            canvas,
            android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat()),
            item, paint
        )
        if (Enchants.isVariant(item)) {
            val r = size * 0.10f
            paint.color = 0xFFF2C230.toInt()
            val marks = if (Enchants.isDual(item)) 2 else 1
            for (i in 0 until marks) {
                val mx = size * 0.16f + i * r * 2.4f
                val my = size * 0.16f
                val path = android.graphics.Path()
                path.moveTo(mx, my - r)
                path.lineTo(mx + r, my)
                path.lineTo(mx, my + r)
                path.lineTo(mx - r, my)
                path.close()
                canvas.drawPath(path, paint)
            }
        }
        val evicted = iconCacheModel.put(item, settingStyle)
        if (evicted >= 0) iconBitmaps.remove(evicted)?.recycle()
        iconBitmaps[key] = bmp
        return bmp
    }

    private fun clearIconCache() {
        iconCacheModel.invalidateAll()
        for (bmp in iconBitmaps.values) bmp.recycle()
        iconBitmaps.clear()
        // Force every pooled cell to rebind its icon.
        for (cell in chestBagCells + chestCells + chestHotbarCells) {
            cell.shown = SlotStack(-1, -1)
        }
    }

    private fun makeChestCell(cellDp: Int): ChestCell {
        val root = FrameLayout(this)
        root.background = slotDrawable(false)
        val icon = android.widget.ImageView(this)
        val iconDp = (cellDp * 0.84f).toInt().coerceAtLeast(24)
        root.addView(
            icon,
            FrameLayout.LayoutParams(
                dp(iconDp), dp(iconDp), Gravity.CENTER
            )
        )
        val count = TextView(this)
        count.textSize = fs(14f)
        count.setTextColor(Color.WHITE)
        count.typeface = android.graphics.Typeface.DEFAULT_BOLD
        count.setShadowLayer(3f, 0f, 1f, Color.BLACK)
        count.background = rounded(0x590A1620, 6)
        count.setPadding(dp(3), 0, dp(3), 0)
        root.addView(
            count,
            FrameLayout.LayoutParams(
                -2, -2, Gravity.END or Gravity.BOTTOM
            ).apply {
                rightMargin = dp(3)
                bottomMargin = dp(3)
            }
        )
        root.layoutParams = LinearLayout.LayoutParams(
            dp(cellDp), dp(cellDp)
        ).apply {
            leftMargin = dp(3)
            rightMargin = dp(3)
            topMargin = dp(3)
            bottomMargin = dp(3)
        }
        return ChestCell(root, icon, count)
    }

    /** Bind one cell; skips work when nothing changed. */
    private fun bindChestCell(
        cell: ChestCell, stack: SlotStack,
        selected: Boolean, creative: Boolean
    ) {
        if (cell.shown == stack &&
            cell.shownSelected == selected &&
            cell.shownCreative == creative
        ) return
        cell.shown = stack
        cell.shownSelected = selected
        cell.shownCreative = creative
        cell.root.background = slotDrawable(selected)
        if (stack.item <= 0) {
            cell.icon.setImageBitmap(null)
            cell.count.text = ""
            cell.count.visibility = View.GONE
            cell.root.alpha = 1f
        } else {
            // Count 0 still shows the icon (hotbar slot you
            // own none of), just dimmed.
            cell.icon.setImageBitmap(itemIconBitmap(stack.item))
            cell.count.text = if (creative) "∞" else "×${stack.count}"
            cell.count.visibility = View.VISIBLE
            cell.root.alpha =
                if (!creative && stack.count <= 0) 0.55f else 1f
        }
    }

    private fun chestHeader(
        title: String, sortAction: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val label = TextView(this)
        label.text = title
        label.textSize = fs(20f)
        label.setTextColor(Color.WHITE)
        label.typeface = android.graphics.Typeface.DEFAULT_BOLD
        row.addView(
            label,
            LinearLayout.LayoutParams(0, dp(44), 1f)
        )
        val sort = menuButton("整理")
        sort.textSize = fs(15f)
        sort.layoutParams = LinearLayout.LayoutParams(dp(88), dp(48))
        sort.setOnClickListener { sortAction() }
        row.addView(sort)
        return row
    }

    private fun buildChest(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x99000000.toInt())
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(14), dp(10), dp(14), dp(10))
        panel.background = rounded(0xFFC6C6C6.toInt(), 0)
        // Tap blank panel space: put the held stack back.
        panel.isClickable = true
        panel.setOnClickListener {
            val t = chestTransfer ?: return@setOnClickListener
            if (t.clickBagEmpty()) {
                SoundFx.playClick()
                refreshChest()
                scheduleSave()
            }
        }

        val titleRow = LinearLayout(this)
        titleRow.orientation = LinearLayout.HORIZONTAL
        titleRow.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = "箱子"
        title.textSize = fs(23f)
        title.setTextColor(0xFF2B2B2B.toInt())
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        titleRow.addView(
            title,
            LinearLayout.LayoutParams(0, dp(46), 1f)
        )
        val hint = TextView(this)
        hint.text = ""
        hint.textSize = fs(13f)
        hint.setTextColor(0xFFBFE3F2.toInt())
        titleRow.addView(hint)
        val close = menuButton("关闭", primary = true)
        close.textSize = fs(16f)
        close.layoutParams = LinearLayout.LayoutParams(
            dp(100), dp(48)
        ).apply { leftMargin = dp(10) }
        close.setOnClickListener { closeChest() }
        titleRow.addView(close)
        panel.addView(titleRow)

        val middle = LinearLayout(this)
        middle.orientation = LinearLayout.HORIZONTAL

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(chestHeader("背包") {
            SoundFx.playClick()
            chestBagGridScroll?.scrollTo(0, 0)
            showPickupToast("背包已按类别整理")
            refreshChest()
        })
        chestBagGrid = LinearLayout(this)
        chestBagGrid.orientation = LinearLayout.VERTICAL
        chestBagGrid.isClickable = true
        chestBagGrid.setOnClickListener {
            val t = chestTransfer ?: return@setOnClickListener
            if (t.clickBagEmpty()) {
                SoundFx.playClick()
                refreshChest()
                scheduleSave()
            }
        }
        val bagScroll = ScrollView(this)
        bagScroll.isFillViewport = false
        attachView(
            bagScroll, chestBagGrid,
            FrameLayout.LayoutParams(-1, -2)
        )
        chestBagGridScroll = bagScroll
        left.addView(
            bagScroll,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )
        middle.addView(
            left,
            LinearLayout.LayoutParams(0, -1, 1f)
        )

        val divider = View(this)
        divider.setBackgroundColor(0x44FFFFFF)
        middle.addView(
            divider,
            LinearLayout.LayoutParams(dp(2), -1).apply {
                leftMargin = dp(8)
                rightMargin = dp(8)
            }
        )

        val right = LinearLayout(this)
        right.orientation = LinearLayout.VERTICAL
        right.addView(chestHeader("箱子") {
            val t = chestTransfer ?: return@chestHeader
            synchronized(state.chestLock) { t.sortChest() }
            SoundFx.playClick()
            showPickupToast("箱子已整理")
            refreshChest()
            scheduleSave()
        })
        chestGrid = LinearLayout(this)
        chestGrid.orientation = LinearLayout.VERTICAL
        val chestScroll = ScrollView(this)
        chestScroll.isFillViewport = false
        attachView(
            chestScroll, chestGrid,
            FrameLayout.LayoutParams(-1, -2)
        )
        right.addView(
            chestScroll,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )
        middle.addView(
            right,
            LinearLayout.LayoutParams(0, -1, 1f)
        )
        panel.addView(
            middle,
            LinearLayout.LayoutParams(-1, 0, 1f).apply {
                topMargin = dp(4)
            }
        )

        chestDetail = TextView(this)
        chestDetail.textSize = fs(14f)
        chestDetail.setTextColor(0xFF2B2B2B.toInt())
        chestDetail.maxLines = 2
        chestDetail.background = rounded(0xFFB8B8B8.toInt(), 0)
        chestDetail.setPadding(dp(12), dp(5), dp(12), dp(5))
        panel.addView(
            chestDetail,
            LinearLayout.LayoutParams(-1, dp(48)).apply {
                topMargin = dp(6)
            }
        )

        chestHotbarRow = LinearLayout(this)
        chestHotbarRow.orientation = LinearLayout.HORIZONTAL
        chestHotbarRow.gravity = Gravity.CENTER
        panel.addView(
            chestHotbarRow,
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(6)
            }
        )

        val lp = FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)
        lp.leftMargin = dp(8)
        lp.rightMargin = dp(8)
        lp.topMargin = dp(6)
        lp.bottomMargin = dp(6)
        overlay.addView(panel, lp)

        // Held stack follows the finger, semi-transparent.
        chestCursorView = FrameLayout(this)
        chestCursorView.alpha = 0.88f
        chestCursorView.visibility = View.GONE
        chestCursorView.isClickable = false
        chestCursorIcon = android.widget.ImageView(this)
        chestCursorView.addView(
            chestCursorIcon,
            FrameLayout.LayoutParams(dp(50), dp(50), Gravity.CENTER)
        )
        chestCursorCount = TextView(this)
        chestCursorCount.textSize = fs(14f)
        chestCursorCount.setTextColor(Color.WHITE)
        chestCursorCount.typeface = android.graphics.Typeface.DEFAULT_BOLD
        chestCursorCount.setShadowLayer(3f, 0f, 1f, Color.BLACK)
        chestCursorCount.background = rounded(0xCC0A1620.toInt(), 6)
        chestCursorCount.setPadding(dp(5), 0, dp(5), 0)
        chestCursorView.addView(
            chestCursorCount,
            FrameLayout.LayoutParams(
                -2, -2, Gravity.END or Gravity.BOTTOM
            )
        )
        overlay.addView(
            chestCursorView,
            FrameLayout.LayoutParams(dp(58), dp(58))
        )
        overlay.setOnTouchListener { _, event ->
            if (chestCursorView.visibility == View.VISIBLE) {
                chestCursorView.x = event.x - dp(29)
                chestCursorView.y = event.y - dp(29)
            }
            false
        }
        return overlay
    }

    private var chestBagGridScroll: ScrollView? = null

    private fun chestBagStacks(): List<SlotStack> {
        if (state.inventory.creative) {
            // Category key computed once per item
            // (v6.376.0), packed (v6.396.0): no list
            // concat, Pairs or comparator.
            return BagStacks.creativeStacks(
                state.inventory.ownedVariants()
            )
        }
        return BagStacks.fromInventory(state.inventory)
    }

    /** True when this tap is the second half of a double-tap. */
    private fun chestDoubleTap(key: String): Boolean {
        val now = System.currentTimeMillis()
        val hit = key == chestLastTapKey && now - chestLastTapMs < 340L
        chestLastTapKey = key
        chestLastTapMs = now
        return hit
    }

    /** Quick-move the held stack into the chest grid. */
    private fun quickCursorToChest(t: ChestTransfer): Boolean {
        val held = t.cursor ?: return false
        var left = held.count
        synchronized(state.chestLock) {
            // Chest scan hoist (v6.262.0): while steps.
            val chestCount = t.chest.size
            var i = -1
            while (++i < chestCount) {
                if (left <= 0) break
                val slot = t.chest[i]
                if (!slot.isEmpty && slot.item == held.item &&
                    slot.count < Inventory.MAX_STACK
                ) {
                    val move = minOf(
                        Inventory.MAX_STACK - slot.count, left
                    )
                    t.chest[i] = SlotStack(held.item, slot.count + move)
                    left -= move
                }
            }
            i = -1
            while (++i < chestCount) {
                if (left <= 0) break
                if (t.chest[i].isEmpty) {
                    val move = minOf(Inventory.MAX_STACK, left)
                    t.chest[i] = SlotStack(held.item, move)
                    left -= move
                }
            }
        }
        if (left == held.count) return false
        // Remainder (if any) stays in hand, exactly.
        t.replaceCursor(
            if (left > 0) SlotStack(held.item, left) else null
        )
        return true
    }

    private fun onChestCellTap(index: Int, view: View) {
        val t = chestTransfer ?: return
        val slotItem = synchronized(state.chestLock) {
            t.chest.getOrNull(index)?.item ?: 0
        }
        if (slotItem > 0) chestDetailItem = slotItem
        if (chestDoubleTap("chest:$index")) {
            val moved = if (t.cursor != null) {
                t.returnCursorToBag()
                true
            } else {
                synchronized(state.chestLock) {
                    t.quickChestToBag(index)
                }
            }
            if (moved) {
                SoundFx.playClick()
                view.performHapticFeedback(1)
            }
            refreshChest()
            scheduleSave()
            return
        }
        val changed = synchronized(state.chestLock) {
            t.clickChest(index)
        }
        if (changed) {
            SoundFx.playClick()
            view.performHapticFeedback(1)
        }
        refreshChest()
        scheduleSave()
    }

    private fun onChestCellLong(index: Int, view: View): Boolean {
        val t = chestTransfer ?: return false
        val slotItem = synchronized(state.chestLock) {
            t.chest.getOrNull(index)?.item ?: 0
        }
        if (slotItem > 0) chestDetailItem = slotItem
        val moved = if (t.cursor != null) {
            t.returnCursorToBag()
            true
        } else {
            synchronized(state.chestLock) {
                t.quickChestToBag(index)
            }
        }
        if (moved) {
            SoundFx.playClick()
            view.performHapticFeedback(
                android.view.HapticFeedbackConstants.LONG_PRESS
            )
        }
        refreshChest()
        scheduleSave()
        return true
    }

    private fun onBagCellTap(stack: SlotStack, view: View) {
        val t = chestTransfer ?: return
        chestDetailItem = stack.item
        if (chestDoubleTap("bag:${stack.item}")) {
            val moved = if (t.cursor != null) {
                quickCursorToChest(t)
            } else {
                synchronized(state.chestLock) {
                    t.quickBagToChest(stack.item)
                } > 0
            }
            if (moved) {
                SoundFx.playClick()
                view.performHapticFeedback(1)
            } else {
                view.performHapticFeedback(
                    android.view.HapticFeedbackConstants.LONG_PRESS
                )
                showPickupToast("箱子满了，放不进去")
            }
            refreshChest()
            scheduleSave()
            return
        }
        if (t.clickBag(stack.item)) {
            SoundFx.playClick()
            view.performHapticFeedback(1)
        }
        refreshChest()
        scheduleSave()
    }

    private fun onBagCellLong(stack: SlotStack, view: View): Boolean {
        val t = chestTransfer ?: return false
        chestDetailItem = stack.item
        val moved = if (t.cursor != null) {
            quickCursorToChest(t)
        } else {
            synchronized(state.chestLock) {
                t.quickBagToChest(stack.item)
            } > 0
        }
        if (moved) {
            SoundFx.playClick()
        } else {
            showPickupToast("箱子满了，放不进去")
        }
        view.performHapticFeedback(
            android.view.HapticFeedbackConstants.LONG_PRESS
        )
        refreshChest()
        scheduleSave()
        return true
    }

    private fun refreshChest() {
        val t = chestTransfer ?: return
        val screenWDp = resources.displayMetrics.widthPixels /
            resources.displayMetrics.density
        val sideWDp = (screenWDp - 60f) / 2f
        val cols = ChestGrid.colsFor(sideWDp).coerceIn(4, 6)
        val cellDp = ChestGrid.cellSize(sideWDp, cols).toInt()
            .coerceAtLeast(48)

        // Bag side: pooled cells, dirty-only rebind.
        val stacks = chestBagStacks()
        val rows = if (stacks.isEmpty()) {
            0
        } else {
            (stacks.size + cols - 1) / cols
        }
        if (cols != chestBagCols || rows != chestBagRowsBuilt) {
            chestBagCols = cols
            chestBagRowsBuilt = rows
            chestBagGrid.removeAllViews()
            while (chestBagCells.size < stacks.size) {
                chestBagCells.add(makeChestCell(cellDp))
            }
            for (r in 0 until rows) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    if (idx < stacks.size) {
                        val cell = chestBagCells[idx]
                        (cell.root.parent as? android.view.ViewGroup)
                            ?.removeView(cell.root)
                        cell.root.layoutParams =
                            LinearLayout.LayoutParams(
                                dp(cellDp), dp(cellDp)
                            ).apply {
                                leftMargin = dp(3)
                                rightMargin = dp(3)
                                topMargin = dp(3)
                                bottomMargin = dp(3)
                            }
                        attachView(row, cell.root)
                    }
                }
                chestBagGrid.addView(row)
            }
        }
        while (chestBagCells.size < stacks.size) {
            // Grew within the same row count: rebuild structure.
            chestBagRowsBuilt = -1
            refreshChest()
            return
        }
        for ((idx, stack) in stacks.withIndex()) {
            val cell = chestBagCells[idx]
            bindChestCell(
                cell, stack,
                // v3.8.0: no whole-row gold frame for every
                // same-item stack while holding one; the
                // detail bar names what is in hand.
                selected = false,
                creative = state.inventory.creative
            )
            cell.root.setOnClickListener { v ->
                onBagCellTap(stack, v)
            }
            cell.root.setOnLongClickListener { v ->
                onBagCellLong(stack, v)
            }
        }

        // Chest side: 27 fixed slots.
        if (chestCells.isEmpty()) {
            var row: LinearLayout? = null
            for (i in 0 until ChestStore.SLOTS) {
                if (i % ChestGrid.CHEST_COLS == 0) {
                    row = LinearLayout(this)
                    row.orientation = LinearLayout.HORIZONTAL
                    chestGrid.addView(row)
                }
                val cell = makeChestCell(cellDp)
                chestCells.add(cell)
                row?.let { attachView(it, cell.root) }
            }
        }
        val chestSlots = synchronized(state.chestLock) {
            ArrayList(t.chest)
        }
        for ((idx, stack) in chestSlots.withIndex()) {
            val cell = chestCells[idx]
            bindChestCell(
                cell, stack, selected = false, creative = false
            )
            cell.root.setOnClickListener { v ->
                onChestCellTap(idx, v)
            }
            cell.root.setOnLongClickListener { v ->
                onChestCellLong(idx, v)
            }
        }

        // Hotbar: always each slot's own item (no stale label).
        if (chestHotbarCells.isEmpty()) {
            // Chest hotbar scan hoist (v6.264.0):
            // count once, no indices range.
            val hotbarCount = state.hotbar.size
            var slot = -1
            while (++slot < hotbarCount) {
                val cell = makeChestCell(52)
                chestHotbarCells.add(cell)
                attachView(chestHotbarRow, cell.root)
            }
        }
        val hotbarCellDp = ((screenWDp - 60f) / 12f).toInt()
            .coerceIn(37, 64)
        for ((slot, item) in state.hotbar.withIndex()) {
            val cell = chestHotbarCells[slot]
            cell.root.layoutParams = LinearLayout.LayoutParams(
                dp(hotbarCellDp), dp(56)
            ).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
            val hotIconDp = (hotbarCellDp - 8).coerceAtLeast(24)
            cell.icon.layoutParams = FrameLayout.LayoutParams(
                dp(hotIconDp), dp(hotIconDp), Gravity.CENTER
            )
            bindChestCell(
                cell,
                SlotStack(
                    item,
                    if (state.inventory.creative) {
                        Inventory.MAX_STACK
                    } else {
                        state.inventory.count(item)
                    }
                ),
                selected = slot == state.selected,
                creative = state.inventory.creative
            )
            cell.root.setOnClickListener {
                val held = t.cursor
                if (held != null) {
                    val next = state.hotbar.toMutableList()
                    next[slot] = held.item
                    state.hotbar = next
                    state.selected = slot
                    chestDetailItem = held.item
                    t.returnCursorToBag()
                    showPickupToast(
                        itemName(held.item) + " 已放入快捷栏"
                    )
                } else {
                    state.selected = slot
                    chestDetailItem = item
                }
                SoundFx.playClick()
                updateHotbar()
                refreshChest()
                scheduleSave()
            }
        }

        // Detail bar follows cursor, else last tapped/held.
        val detail = t.detailItem(chestDetailItem)
        // Name only (v6.117.0), count on the badge.
        chestDetail.text =
            if (detail <= 0) "" else itemName(detail)

        // Cursor follow view.
        val held = t.cursor
        if (held == null) {
            chestCursorView.visibility = View.GONE
        } else {
            chestCursorIcon.setImageBitmap(itemIconBitmap(held.item))
            chestCursorCount.text = "×${held.count}"
            if (chestCursorView.visibility != View.VISIBLE) {
                chestCursorView.visibility = View.VISIBLE
                chestCursorView.x =
                    (chestOverlay.width - dp(58)) / 2f
                chestCursorView.y = dp(90).toFloat()
            }
        }
    }

    private fun openChest(x: Int, y: Int, z: Int, loot: Boolean) {
        if (!state.playing) return
        // Chest hotfix (v5.5.0): if the startup build
        // failed and left an empty fallback overlay,
        // rebuild it in place instead of crashing on
        // uninitialised grids or a parented child.
        if (!::chestGrid.isInitialized ||
            chestOverlay.childCount == 0
        ) {
            try {
                val rebuilt = buildChest()
                val idx = rootLayout.indexOfChild(chestOverlay)
                (chestOverlay.parent as?
                    android.view.ViewGroup)
                    ?.removeView(chestOverlay)
                chestOverlay = rebuilt
                chestBagCells.clear()
                chestCells.clear()
                chestHotbarCells.clear()
                chestBagRowsBuilt = -1
                if (idx >= 0) {
                    rootLayout.addView(
                        chestOverlay, idx,
                        FrameLayout.LayoutParams(-1, -1)
                    )
                } else {
                    attachView(
                        rootLayout, chestOverlay,
                        FrameLayout.LayoutParams(-1, -1)
                    )
                }
                chestOverlay.visibility = View.GONE
            } catch (e: Throwable) {
                Breadcrumbs.add("箱子界面重建失败已兜底")
                writeCrashEntry(Thread.currentThread(), e)
                showPickupToast("箱子界面打开失败，东西还在箱子里")
                return
            }
        }
        state.frozen = true
        state.digHeld = false
        state.placeHeld = false
        val key = ChestKey(
            if (state.world.isDimension) 1 else 0, x, y, z
        )
        val slots = synchronized(state.chestLock) {
            state.chestStore.slots(key)
        }
        val transfer = ChestTransfer(state.inventory, slots)
        chestTransfer = transfer
        if (loot) {
            val reward = state.world.lootFor(x, y, z)
            synchronized(state.chestLock) {
                transfer.seedLoot(reward)
            }
            SoundFx.playClick()
            // Manual build (v6.424.0): no joinToString
            // lambda on the treasure toast, same text.
            val rewardSb = StringBuilder("宝箱里有：")
            var rewardFirst = true
            for ((itemId, count) in reward) {
                if (!rewardFirst) rewardSb.append('、')
                rewardFirst = false
                rewardSb.append(Items.name(itemId))
                rewardSb.append('×')
                rewardSb.append(count)
            }
            rewardSb.append("，点格子拿走")
            showPickupToast(rewardSb.toString())
        } else {
            SoundFx.playClick()
        }
        chestDetailItem =
            state.hotbar.getOrElse(state.selected) { -1 }
        chestBagRowsBuilt = -1
        try {
            refreshChest()
        } catch (e: Throwable) {
            // Overlay failed to build: never crash the game,
            // loot already seeded stays in the chest store.
            Breadcrumbs.add("箱子界面打开失败已兜底")
            state.frozen = false
            showPickupToast("箱子界面打开失败，东西还在箱子里")
            scheduleSave()
            return
        }
        chestOverlay.visibility = View.VISIBLE
        chestOverlay.alpha = 0f
        chestOverlay.animate().alpha(1f).setDuration(160).start()
        scheduleSave()
    }

    private fun closeChest() {
        // Held stack goes back to the bag, never lost.
        chestTransfer?.returnCursorToBag()
        chestTransfer = null
        chestOverlay.visibility = View.GONE
        if (pauseOverlay.visibility != View.VISIBLE &&
            inventoryOverlay.visibility != View.VISIBLE &&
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
        panel.background = rounded(0xF01C2B22.toInt(), 24, 0x44FFFFFF, 1)

        val title = TextView(this)
        title.text = "合成"
        title.textSize = fs(28f)
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        val hint = TextView(this)
        hint.text = ""
        hint.textSize = fs(14f)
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
            resultText.text =
                itemName(recipe.result) + " ×" + recipe.resultCount
            resultText.textSize = fs(19f)
            resultText.setTextColor(Color.WHITE)
            resultText.typeface = android.graphics.Typeface.DEFAULT_BOLD
            texts.addView(resultText)
            val costText = TextView(this)
            costText.text = "材料：" + recipe.costText()
            costText.textSize = fs(15f)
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
            action.textSize = fs(17f)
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
        if (openNativePanel(NativeUi.PANEL_CRAFT)) return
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

// ---- enchanting panel (v1.19.0) -------------------------------------------
    // C++ panel kind 6 normally; this Kotlin overlay is the fallback.
    // Both list Enchants.optionsFor rows and share applyEnchantOption.

    private fun enchantRowTitle(option: Enchants.Option): String {
        // Full result name (v1.34.0): both enchantments visible,
        // and a full-slot overwrite names what would be lost.
        val suffix = when {
            option.overwrites -> "（覆盖" +
                Enchants.typeName(option.replacedType) +
                Enchants.roman(option.replacedLevel) + "）"
            option.addsSecond -> "（第二附魔）"
            else -> ""
        }
        return itemName(option.source) + " → " +
            itemName(option.result) + suffix
    }

    private fun enchantRowCost(option: Enchants.Option): String {
        val effect = Enchants.effectText(option.type, option.targetLevel)
        if (state.inventory.creative) return effect + " · 创造免费"
        val missing = Enchants.missingText(
            state.inventory, state.experience, option
        )
        return if (missing != null) {
            effect + " · " + missing
        } else {
            effect + " · 消耗 " +
                Enchants.costLevels(option.targetLevel) + " 级 + " +
                Enchants.costCrystal(option.targetLevel) + " 水晶矿石"
        }
    }

    private fun enchantSubtitle(): String =
        "当前 " + state.experience.level + " 级 · 水晶矿石 " +
            state.inventory.count(Blocks.CRYSTAL.toInt()) +
            " 个 · 工具可带两种附魔，点一行附魔"

    /** Apply one enchant option; true when it went through. */
    private fun applyEnchantOption(option: Enchants.Option): Boolean {
        val remaining = state.durability.remaining(option.source)
        val result = Enchants.apply(
            state.inventory, state.experience, option
        )
        if (result < 0) {
            SoundFx.playDenied()
            showPickupToast(
                Enchants.missingText(
                    state.inventory, state.experience, option
                ) ?: "等级或水晶不够"
            )
            return false
        }
        // The enchanted tool keeps the source tool's remaining
        // durability; if it was the selected hotbar item, swap the
        // slot to the variant so it is in hand right away.
        state.durability.setRemaining(result, remaining)
        val selectedItem =
            state.hotbar.getOrNull(state.selected) ?: 0
        if (selectedItem == option.source) {
            val hotbar = state.hotbar.toMutableList()
            hotbar[state.selected.coerceIn(0, hotbar.size - 1)] = result
            state.hotbar = hotbar
            rebuildHotbar()
        }
        SoundFx.playLevelUp()
        showPickupToast(
            "附魔成功：" + itemName(result) + "（" +
                Enchants.effectText(option.type, option.targetLevel) +
                "）"
        )
        updateHotbar()
        scheduleSave()
        return true
    }

    private fun buildEnchant(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x99000000.toInt())
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(22), dp(18), dp(22), dp(18))
        panel.background = rounded(0xF01C2B22.toInt(), 24, 0x44FFFFFF, 1)

        val title = TextView(this)
        title.text = "附魔"
        title.textSize = fs(28f)
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        enchantHint = TextView(this)
        enchantHint.textSize = fs(14f)
        enchantHint.setTextColor(0xFFBFE3F2.toInt())
        enchantHint.gravity = Gravity.CENTER
        panel.addView(enchantHint)

        enchantList = LinearLayout(this)
        enchantList.orientation = LinearLayout.VERTICAL
        val listScroll = ScrollView(this)
        listScroll.addView(enchantList)
        val listLp = LinearLayout.LayoutParams(dp(620), dp(330))
        listLp.topMargin = dp(14)
        panel.addView(listScroll, listLp)

        val close = menuButton("关闭", primary = true)
        close.setOnClickListener { closeEnchant() }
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

    private fun refreshEnchant() {
        enchantHint.text = enchantSubtitle()
        enchantList.removeAllViews()
        val options = Enchants.optionsFor(state.inventory)
        if (options.isEmpty()) {
            val empty = TextView(this)
            empty.text = "没有工具"
            empty.textSize = fs(16f)
            empty.setTextColor(Color.WHITE)
            empty.gravity = Gravity.CENTER
            empty.setPadding(dp(16), dp(24), dp(16), dp(24))
            enchantList.addView(empty)
            return
        }
        for (option in options) {
            val can = Enchants.canAfford(
                state.inventory, state.experience, option
            )
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = rounded(0x33FFFFFF, 14)
            row.setPadding(dp(16), dp(10), dp(16), dp(10))
            row.alpha = if (can) 1f else 0.55f

            val swatch = BlockIconView(this, option.result)
            row.addView(swatch, LinearLayout.LayoutParams(dp(54), dp(54)))

            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            val nameText = TextView(this)
            nameText.text = enchantRowTitle(option)
            nameText.textSize = fs(19f)
            nameText.setTextColor(Color.WHITE)
            nameText.typeface = android.graphics.Typeface.DEFAULT_BOLD
            texts.addView(nameText)
            val costText = TextView(this)
            costText.text = enchantRowCost(option)
            costText.textSize = fs(15f)
            costText.setTextColor(
                if (can) 0xFF9FE8A8.toInt() else 0xFFFF9A8A.toInt()
            )
            texts.addView(costText)
            val textsLp = LinearLayout.LayoutParams(0, -2, 1f)
            textsLp.leftMargin = dp(16)
            texts.layoutParams = textsLp
            row.addView(texts)

            val action = TextView(this)
            action.text = if (can) "附魔" else "材料不够"
            action.textSize = fs(17f)
            action.setTextColor(Color.WHITE)
            action.typeface = android.graphics.Typeface.DEFAULT_BOLD
            action.gravity = Gravity.CENTER
            action.background = rounded(
                if (can) 0xE63E8E41.toInt() else 0x88666666.toInt(), 12
            )
            action.setPadding(dp(18), dp(12), dp(18), dp(12))
            row.addView(action)

            row.setOnClickListener {
                it.performHapticFeedback(1)
                if (applyEnchantOption(option)) refreshEnchant()
            }
            val rowLp = LinearLayout.LayoutParams(-1, -2)
            rowLp.topMargin = dp(6)
            rowLp.bottomMargin = dp(6)
            row.layoutParams = rowLp
            enchantList.addView(row)
        }
    }

    private fun openEnchant() {
        if (!state.playing) return
        state.frozen = true
        state.digHeld = false
        state.placeHeld = false
        if (openNativePanel(NativeUi.PANEL_ENCHANT)) return
        refreshEnchant()
        enchantOverlay.visibility = View.VISIBLE
        enchantOverlay.alpha = 0f
        enchantOverlay.animate().alpha(1f).setDuration(160).start()
    }

    private fun closeEnchant() {
        enchantOverlay.visibility = View.GONE
        if (pauseOverlay.visibility != View.VISIBLE &&
            inventoryOverlay.visibility != View.VISIBLE &&
            craftOverlay.visibility != View.VISIBLE
        ) state.frozen = false
        updateHotbar()
        saveGame()
    }

    private fun updateFlyButton() {
        if (::hudView.isInitialized) hudView.invalidate()
    }

    private val infoTicker = object : Runnable {
        override fun run() {
            try {
                tickInfo()
            } catch (e: Throwable) {
                // The info line must never crash the game.
            }
            handler.postDelayed(this, 200)
        }

        private fun tickInfo() {
            if (state.playing) {
                val t = state.timeOfDay
                val phase = if (dimension == 1) {
                    "星砂原野"
                } else when {
                    t < 0.04f || t >= 0.96f -> "清晨"
                    t < 0.20f -> "上午"
                    t < 0.30f -> "中午"
                    t < 0.46f -> "下午"
                    t < 0.54f -> "黄昏"
                    else -> "夜晚"
                }
                // Slim capsule (v1.71.0): coordinates, fps
                // and short time/weather only.
                infoText.text = InfoCapsule.text(
                    state.pxD, state.py, state.pzD,
                    state.fps, state.showFps, phase,
                    state.weatherKind, state.weatherEnabled,
                    dimension == 1
                )
                if (!NativeUi.ready) hudView.invalidate()
                val hit = state.hit
                targetText.text = if (hit != null) {
                    UiLogic.crosshairCard(
                        Blocks.NAMES[hit.block] ?: "",
                        hit.block, Blocks.hardness(hit.block)
                    )
                } else ""
                targetText.visibility =
                    if (targetText.text.isEmpty()) View.INVISIBLE
                    else View.VISIBLE
                if (state.digProgress > 0f) {
                    digBar.visibility = View.VISIBLE
                    digBar.progress = (state.digProgress * 100).toInt()
                } else {
                    digBar.visibility = View.INVISIBLE
                }
            }
        }
    }

    // ---- game flow ----------------------------------------------------------

    /** Lazily build the dimension world, loading its saved edits. */
    private fun ensureDimWorld(): World? {
        dimWorld?.let { return it }
        val main = mainWorld ?: return null
        val dim = World(
            World.StarDimension.seedFor(main.seed),
            generatorVersion = 1, exaggerated = false, dimension = 1
        )
        val id = currentSaveId
        if (id != null) {
            val bytes = saveStore.readDimBytes(id)
            if (bytes != null && bytes.isNotEmpty()) {
                // A damaged dimension file must not block the main
                // world: fall back to a fresh dimension.
                try {
                    dim.applyEncoded(bytes)
                } catch (e: Throwable) {
                    Breadcrumbs.add("维度存档损坏已重置")
                }
            }
        }
        dimWorld = dim
        return dim
    }

    /** Star-gate travel (v1.20.0), UI thread like a save load. */
    private fun switchDimension() {
        if (!state.playing) return
        try {
            val fx = kotlin.math.sin(state.yaw)
            val fz = -kotlin.math.cos(state.yaw)
            if (dimension == 0) {
                val dim = ensureDimWorld() ?: return
                Breadcrumbs.add("星门前往星砂原野")
                mainPos = doubleArrayOf(
                    state.pxD + fx * 1.6, state.py.toDouble(),
                    state.pzD + fz * 1.6
                )
                dimension = 1
                state.world = dim
                val pos = dimPos
                if (pos != null) {
                    state.pxD = pos[0]
                    state.py = pos[1].toFloat()
                    state.pzD = pos[2]
                } else {
                    // First arrival: safe platform, gate behind you.
                    state.px = dim.spawnX()
                    state.py = dim.spawnY()
                    state.pz = dim.spawnZ() + 1.5f
                }
                showPickupToast("星砂原野：小心熔岩和熔岩兽")
            } else {
                val main = mainWorld ?: return
                Breadcrumbs.add("星门返回主世界")
                dimPos = doubleArrayOf(
                    state.pxD + fx * 1.6, state.py.toDouble(),
                    state.pzD + fz * 1.6
                )
                dimension = 0
                state.world = main
                val pos = mainPos
                if (pos != null) {
                    state.pxD = pos[0]
                    state.py = pos[1].toFloat()
                    state.pzD = pos[2]
                } else {
                    state.px = main.spawnX()
                    state.py = main.spawnY()
                    state.pz = main.spawnZ()
                }
                showPickupToast("已回到主世界")
            }
            state.vx = 0f; state.vy = 0f; state.vz = 0f
            state.sleepFade = 1f
            SoundFx.playSleep()
            renderer.markAllDirty()
            saveGame()
        } catch (e: Throwable) {
            Breadcrumbs.add("星门传送异常已兜底")
            writeCrashEntry(Thread.currentThread(), e)
        }
    }

    // ---- LAN multiplayer (v1.21.0) ---------------------------------------

    private fun localIpAddress(): String? {
        return try {
            val interfaces = java.net.NetworkInterface
                .getNetworkInterfaces()
            var fallback: String? = null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is java.net.Inet4Address &&
                        addr.isSiteLocalAddress
                    ) {
                        val ip = addr.hostAddress ?: continue
                        if (iface.name.startsWith("wlan")) return ip
                        if (fallback == null) fallback = ip
                    }
                }
            }
            fallback
        } catch (e: Exception) {
            null
        }
    }

    private fun lanPlayerName(): String {
        val model = android.os.Build.MODEL ?: "玩家"
        return LanProtocol.sanitizeName(model)
    }

    private fun showLanDialog() {
        Breadcrumbs.add("打开联机")
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(dp(24), dp(8), dp(24), dp(4))
        val status = TextView(this)
        status.textSize = fs(16f)
        status.text = when (lanSession.mode) {
            1 -> {
                val ip = localIpAddress() ?: "未知"
                "已开房。让朋友连同一个 WiFi，在联机里输入你的 IP：" +
                    ip + "（房间码 " + LanProtocol.roomCode(ip) + "）\n" +
                    "当前客人 " + lanSession.peerCount + " 人（最多 " +
                    LanProtocol.MAX_GUESTS + " 人）。客人会进入你现在的世界。"
            }
            2 -> "已加入房主的世界（客人模式）：你的改动会同步给房主，" +
                "退出联机后回到自己的存档。"
            else -> "同一 WiFi 下和朋友一起玩：一台开房，另一台输入" +
                "房主的 IP 加入。客人进入房主的世界，位置和挖/放方块" +
                "实时同步；背包、血量、怪物各算各的。"
        }
        layout.addView(status)
        val ipInput = EditText(this)
        pixelizeInput(ipInput)
        ipInput.hint = "房主 IP（例如 192.168.1.5）"
        ipInput.inputType =
            android.text.InputType.TYPE_CLASS_TEXT
        layout.addView(ipInput)
        val chatInput = EditText(this)
        pixelizeInput(chatInput)
        chatInput.hint = "发一句聊天（联机中可用）"
        layout.addView(chatInput)
        val scroll = ScrollView(this)
        scroll.addView(layout)
        val builder = AlertDialog.Builder(this)
            .setTitle("局域网联机")
            .setView(scroll)
            .setNegativeButton("关闭", null)
        if (!lanSession.isActive) {
            builder.setPositiveButton("开房") { _, _ ->
                saveGame()
                lanSession.startHost(lanPlayerName()) {
                    val main = mainWorld ?: state.world
                    LanProtocol.Msg.WorldMsg(
                        seed = main.seed,
                        generatorVersion = main.generatorVersion,
                        exaggerated = main.exaggerated,
                        exaggeratedLevel = main.exaggeratedLevel,
                        undergroundDepth = main.undergroundDepth,
                        abstractProb = main.abstractProb,
                        abstractArea = main.abstractArea,
                        abstractLayers = main.abstractLayers,
                        abstractLayerHeight =
                            main.abstractLayerHeight,
                        earthTemplate = main.earthTemplate,
                        dimension = dimension,
                        px = state.px, py = state.py, pz = state.pz,
                        pxD = state.pxD, pzD = state.pzD,
                        editsB64 = LanProtocol.encodeBytes(
                            main.encodeEdits()
                        ),
                        dimEditsB64 = LanProtocol.encodeBytes(
                            dimWorld?.encodeEdits()
                        )
                    )
                }
                showPickupToast("正在开房…")
            }
            builder.setNeutralButton("加入") { _, _ ->
                val ip = ipInput.text.toString().trim()
                if (ip.isEmpty()) {
                    showPickupToast("先输入房主的 IP")
                } else {
                    lanPrevSaveId = currentSaveId
                    lanPrevSaveName = currentSaveName
                    saveGame()
                    lanSession.join(ip, lanPlayerName())
                    showPickupToast("正在连接 " + ip + " …")
                }
            }
        } else {
            builder.setPositiveButton("发送聊天") { _, _ ->
                val text = chatInput.text.toString()
                if (text.isNotBlank()) {
                    lanSession.sendChat(text)
                    showPickupToast("你：" + text.trim())
                }
            }
            builder.setNeutralButton("断开联机") { _, _ ->
                lanSession.stop(silent = true)
                onLanDisconnected("已断开联机")
            }
        }
        builder.showPixel()
    }

    private fun startLanPosTicker() {
        if (lanPosTickerRunning) return
        lanPosTickerRunning = true
        val ticker = object : Runnable {
            override fun run() {
                if (!lanSession.isActive) {
                    lanPosTickerRunning = false
                    return
                }
                if (state.playing) {
                    lanSession.sendPos(
                        dimension, state.pxD, state.py,
                        state.pzD, state.yaw
                    )
                }
                handler.postDelayed(this, 100)
            }
        }
        handler.post(ticker)
    }

    private fun refreshRemotePlayers() {
        state.remotePlayers = remotePlayers.values.toList()
    }

    private fun onLanEvent(event: LanSession.Event) {
        try {
            when (event) {
                LanSession.Event.HostReady -> {
                    Breadcrumbs.add("联机开房")
                    val ip = localIpAddress() ?: "未知"
                    showPickupToast(
                        "已开房，IP " + ip + "，房间码 " +
                            LanProtocol.roomCode(ip)
                    )
                    startLanPosTicker()
                }
                is LanSession.Event.GuestReady -> {
                    Breadcrumbs.add("联机加入")
                    startLanPosTicker()
                }
                is LanSession.Event.PeerJoined -> {
                    // Roster cap (v6.186.0): a room holds
                    // host + MAX_GUESTS, so the remote
                    // roster never legitimately passes
                    // MAX_GUESTS; a peer flooding JOINs
                    // with fresh ids grew the map (and
                    // the toast queue) without bound.
                    // Duplicates are ignored too.
                    if (event.id != lanSession.myId &&
                        event.id !in remotePlayers &&
                        remotePlayers.size <
                            LanProtocol.MAX_GUESTS
                    ) {
                        remotePlayers[event.id] =
                            RemotePlayer(event.id, event.name)
                        refreshRemotePlayers()
                        showPickupToast(event.name + " 加入了联机")
                    }
                }
                is LanSession.Event.PeerLeft -> {
                    val gone = remotePlayers.remove(event.id)
                    refreshRemotePlayers()
                    if (gone != null) {
                        showPickupToast(gone.name + " 离开了联机")
                    }
                }
                is LanSession.Event.WorldReceived ->
                    loadLanWorld(event.world)
                is LanSession.Event.PosReceived -> {
                    val p = remotePlayers[event.pos.id]
                    if (p != null) {
                        p.dimension = event.pos.dimension
                        p.xD = if (event.pos.xD.isFinite()) {
                            event.pos.xD
                        } else {
                            event.pos.x.toDouble()
                        }
                        p.y = event.pos.y
                        p.zD = if (event.pos.zD.isFinite()) {
                            event.pos.zD
                        } else {
                            event.pos.z.toDouble()
                        }
                        p.yaw = event.pos.yaw
                        p.lastSeenMs = System.currentTimeMillis()
                    }
                }
                is LanSession.Event.EditReceived ->
                    renderer.applyRemoteEdit(event.edit)
                is LanSession.Event.ChatReceived -> {
                    val name = remotePlayers[event.id]?.name ?: "玩家"
                    showPickupToast(name + "：" + event.text)
                }
                is LanSession.Event.Disconnected ->
                    onLanDisconnected(event.reason)
                is LanSession.Event.Error -> {
                    Breadcrumbs.add("联机出错")
                    showPickupToast(event.message)
                }
            }
        } catch (e: Throwable) {
            Breadcrumbs.add("联机事件异常已兜底")
            writeCrashEntry(Thread.currentThread(), e)
        }
    }

    /** Guest: enter the host's world without touching local saves. */
    private fun loadLanWorld(world: LanProtocol.Msg.WorldMsg) {
        if (world.earthTemplate != EarthTemplate.NONE) {
            ensureEarthLoaded(world.earthTemplate)
        }
        val edits = LanProtocol.decodeBytes(world.editsB64)
        if (edits != null && edits.size > LanProtocol.MAX_WORLD_BYTES) {
            showPickupToast("房主世界改动太多，加入失败")
            lanSession.stop(silent = true)
            return
        }
        val main = World(
            world.seed, world.generatorVersion, world.exaggerated,
            exaggeratedLevel = world.exaggeratedLevel,
            undergroundDepth = world.undergroundDepth,
            abstractProb = world.abstractProb,
            abstractArea = world.abstractArea,
            abstractLayers = world.abstractLayers,
            abstractLayerHeight = world.abstractLayerHeight,
            earthTemplate = world.earthTemplate
        )
        if (edits != null) main.applyEncoded(edits)
        mainWorld = main
        dimWorld = null
        dimension = world.dimension
        mainPos = null
        dimPos = null
        val dimEdits = LanProtocol.decodeBytes(world.dimEditsB64)
        // Dimension cap (v6.204.0): main edits were
        // bounded by MAX_WORLD_BYTES but dimension
        // edits were not; oversized dimension edits
        // drop whole instead of kicking the guest.
        if (dimEdits != null &&
            dimEdits.size <= LanProtocol.MAX_WORLD_BYTES
        ) {
            val dim = World(
                World.StarDimension.seedFor(world.seed),
                generatorVersion = 1, exaggerated = false, dimension = 1
            )
            dim.applyEncoded(dimEdits)
            dimWorld = dim
        }
        state.world = if (dimension == 1) {
            ensureDimWorld() ?: main.also { dimension = 0 }
        } else {
            main
        }
        // Spawn beside the host (Double when the host
        // sent it, v1.81.0).
        state.pxD = (if (world.pxD.isFinite()) {
            world.pxD
        } else {
            world.px.toDouble()
        }) + 1.5
        state.py = world.py + 0.1f
        state.pzD = (if (world.pzD.isFinite()) {
            world.pzD
        } else {
            world.pz.toDouble()
        }) + 1.5
        state.vx = 0f; state.vy = 0f; state.vz = 0f
        lanGuestMode = true
        currentSaveName = "联机世界"
        // Same flush-before-clear rule as newGame
        // (v3.9.0): a queued own-world save must not
        // capture the guest's blank explored map.
        saveWriter.flush()
        // Guest explored map starts blank in the host world.
        setExplored(emptyList())
        // Minecarts are local-only (not synced); start with none.
        renderer.requestLoadCarts("")
        renderer.markAllDirty()
        hideNativePanel()
        pauseOverlay.visibility = View.GONE
        startPlaying()
        showPickupToast("已进入房主的世界，一起玩吧")
    }

    private fun onLanDisconnected(reason: String) {
        val wasGuest = lanGuestMode
        lanGuestMode = false
        remotePlayers.clear()
        refreshRemotePlayers()
        showPickupToast(reason)
        if (wasGuest) {
            // Back to the guest's own save, exactly as it was left.
            val prevId = lanPrevSaveId
            refreshSaveEntries()
            val entry = saveEntries.firstOrNull { it.id == prevId }
            if (entry != null && loadSave(entry)) {
                startPlaying()
            } else {
                state.playing = false
                hudOverlay.visibility = View.GONE
                showMenu()
                refreshSaveEntries()
            }
        }
    }

    private fun startPlaying() {
        Breadcrumbs.add("进入游戏")
        hideNativePanel()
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
        Breadcrumbs.add("暂停")
        if (!state.playing) return
        SoundFx.setWaterfall(0f)
        saveGame()
        state.frozen = true
        state.joyX = 0f
        state.joyForward = 0f
        state.digHeld = false
        state.placeHeld = false
        state.jumpHeld = false
        state.downHeld = false
        state.sprintHeld = false
        if (openNativePanel(NativeUi.PANEL_PAUSE)) return
        if (::pauseModeButton.isInitialized) {
            pauseModeButton.text = modeLabel()
        }
        pauseOverlay.visibility = View.VISIBLE
    }

    private fun resumeGame() {
        pauseOverlay.visibility = View.GONE
        hideNativePanel()
        state.frozen = false
        state.playing = true
    }

    /** New-world dialog: name + custom seed + exaggerated terrain. */
    private fun showNewGameDialog() {
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(dp(24), dp(8), dp(24), dp(4))
        val nameInput = EditText(this)
        nameInput.hint = "世界名字"
        pixelizeInput(nameInput)
        nameInput.setText("世界" + (saveEntries.size + 1))
        layout.addView(nameInput)
        val seedInput = EditText(this)
        seedInput.hint = "种子（留空随机）"
        pixelizeInput(seedInput)
        layout.addView(seedInput)
        val modeGroup = android.widget.RadioGroup(this)
        modeGroup.orientation = LinearLayout.HORIZONTAL
        val survivalRadio = android.widget.RadioButton(this)
        survivalRadio.text = "生存"
        survivalRadio.buttonDrawable = pixelCheckDrawable()
        survivalRadio.setTextColor(Color.WHITE)
        survivalRadio.id = View.generateViewId()
        val creativeRadio = android.widget.RadioButton(this)
        creativeRadio.text = "创造"
        creativeRadio.buttonDrawable = pixelCheckDrawable()
        creativeRadio.setTextColor(Color.WHITE)
        creativeRadio.id = View.generateViewId()
        modeGroup.addView(survivalRadio)
        modeGroup.addView(creativeRadio)
        // Check AFTER adding to the group (v1.24.0): checking the
        // button first left the group unaware, so tapping creative
        // showed both selected and neither could be cleared.
        modeGroup.check(survivalRadio.id)
        layout.addView(modeGroup)
        // Templates live in the template library
        // (v6.10.0); new-world creates main worlds only.
        val templateHint = TextView(this)
        templateHint.text = ""
        templateHint.textSize = fs(14f)
        layout.addView(templateHint)
        val exaggeratedCheck = android.widget.CheckBox(this)
        exaggeratedCheck.text = "夸张的地形生成器"
        exaggeratedCheck.buttonDrawable = pixelCheckDrawable()
        exaggeratedCheck.setTextColor(Color.WHITE)
        exaggeratedCheck.isChecked = settingExaggerated
        layout.addView(exaggeratedCheck)
        // Guide window state (v1.75.0): while open, slider
        // and checkbox moves re-render its text live.
        var guideText: TextView? = null
        // Exaggerated level slider (v1.24.0): 0.1 gentlest (still
        // exaggerated) .. 10 wildest, default 0.3 = previous terrain.
        val levelLabel = TextView(this)
        var levelValue = settingExaggeratedLevel
        fun levelText(): String =
            "夸张程度：" + TerrainScale.label(levelValue) +
                " · 地下深 " + TerrainScale.depthFor(
                    exaggeratedCheck.isChecked, levelValue
                ) + " 格" +
                "（0.1 最平缓，0.3 是原来的程度，10 最夸张）"
        levelLabel.text = levelText()
        levelLabel.textSize = fs(15f)
        layout.addView(levelLabel)
        val levelSeek = GuardedSeekBar(this)
        pixelizeSeek(levelSeek)
        levelSeek.max = 100
        levelSeek.progress =
            (TerrainScale.levelToSlider(levelValue) * 100).toInt()
        levelSeek.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    bar: SeekBar?, value: Int, fromUser: Boolean
                ) {
                    levelValue = TerrainScale.sliderToLevel(value / 100f)
                    levelLabel.text = levelText()
                    guideText?.text = TerrainGuide.text(
                        exaggeratedCheck.isChecked, levelValue
                    )
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            }
        )
        // Slider row with the circular "?" guide button on
        // its right (v1.75.0), 48dp touch target.
        val sliderRow = LinearLayout(this)
        sliderRow.orientation = LinearLayout.HORIZONTAL
        sliderRow.gravity = Gravity.CENTER_VERTICAL
        sliderRow.addView(
            levelSeek,
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        val guideButton = Button(this)
        guideButton.text = "?"
        guideButton.isAllCaps = false
        guideButton.textSize = fs(18f)
        guideButton.setTextColor(Color.WHITE)
        guideButton.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFF2E7DA8.toInt())
            setStroke(dp(2), 0xFFBFE3F2.toInt())
        }
        guideButton.contentDescription = "夸张程度说明"
        guideButton.setOnClickListener {
            guideText = showTerrainGuide(
                exaggeratedCheck.isChecked, levelValue
            ) { guideText = null }
        }
        sliderRow.addView(
            guideButton,
            LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                leftMargin = dp(8)
            }
        )
        layout.addView(sliderRow)
        // Abstract stacking (v3.4.0): entry only while
        // exaggerated is on; probability slider plus an
        // expand-more secondary menu (area / layers /
        // layer height). Touch rows are 52dp tall.
        val abstractCheck = android.widget.CheckBox(this)
        abstractCheck.text = "抽象的地形生成器"
        abstractCheck.buttonDrawable = pixelCheckDrawable()
        abstractCheck.setTextColor(Color.WHITE)
        abstractCheck.textSize = fs(16f)
        abstractCheck.isChecked = settingAbstract
        abstractCheck.layoutParams =
            LinearLayout.LayoutParams(-1, dp(52))
        layout.addView(abstractCheck)
        var abstractProbValue = settingAbstractProb
        val abstractProbLabel = TextView(this)
        fun abstractProbText(): String =
            "堆叠概率：" +
                (abstractProbValue * 100).toInt() +
                "% 面积层叠（默认 75%）"
        abstractProbLabel.text = abstractProbText()
        abstractProbLabel.textSize = fs(15f)
        layout.addView(abstractProbLabel)
        val abstractProbSeek = GuardedSeekBar(this)
        pixelizeSeek(abstractProbSeek)
        abstractProbSeek.max = 100
        abstractProbSeek.progress =
            (abstractProbValue * 100).toInt()
        abstractProbSeek.layoutParams =
            LinearLayout.LayoutParams(-1, dp(52))
        abstractProbSeek.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    bar: SeekBar?, value: Int,
                    fromUser: Boolean
                ) {
                    abstractProbValue = value / 100f
                    abstractProbLabel.text =
                        abstractProbText()
                }
                override fun onStartTrackingTouch(
                    bar: SeekBar?
                ) {}
                override fun onStopTrackingTouch(
                    bar: SeekBar?
                ) {}
            }
        )
        layout.addView(abstractProbSeek)
        val abstractMoreButton = Button(this)
        abstractMoreButton.text = "展开更多"
        abstractMoreButton.isAllCaps = false
        abstractMoreButton.setTextColor(Color.WHITE)
        abstractMoreButton.stateListAnimator = null
        abstractMoreButton.background = pixelState(
            0xCC1E3A4A.toInt(), 0xCC142A38.toInt()
        )
        abstractMoreButton.textSize = fs(15f)
        abstractMoreButton.layoutParams =
            LinearLayout.LayoutParams(-1, dp(52))
        layout.addView(abstractMoreButton)
        val abstractMore = LinearLayout(this)
        abstractMore.orientation = LinearLayout.VERTICAL
        abstractMore.visibility = View.GONE
        var abstractAreaValue = settingAbstractArea
        var abstractLayersValue = settingAbstractLayers
        var abstractLayerHeightValue =
            settingAbstractLayerHeight
        fun abstractSlider(
            label: () -> String, max: Int, progress: Int,
            onChange: (Int) -> Unit
        ) {
            val tv = TextView(this)
            tv.text = label()
            tv.textSize = fs(15f)
            abstractMore.addView(tv)
            val seek = GuardedSeekBar(this)
            pixelizeSeek(seek)
            seek.max = max
            seek.progress = progress
            seek.layoutParams =
                LinearLayout.LayoutParams(-1, dp(52))
            seek.setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(
                        bar: SeekBar?, value: Int,
                        fromUser: Boolean
                    ) {
                        onChange(value)
                        tv.text = label()
                    }
                    override fun onStartTrackingTouch(
                        bar: SeekBar?
                    ) {}
                    override fun onStopTrackingTouch(
                        bar: SeekBar?
                    ) {}
                }
            )
            abstractMore.addView(seek)
        }
        abstractSlider(
            {
                "堆叠面积倍率：" + String.format(
                    java.util.Locale.US, "%.1f",
                    abstractAreaValue
                )
            },
            26,
            ((abstractAreaValue - 0.4f) * 10).toInt()
        ) { abstractAreaValue = 0.4f + it / 10f }
        abstractSlider(
            { "堆叠层数：" + abstractLayersValue + " 层" },
            5, abstractLayersValue - 1
        ) { abstractLayersValue = it + 1 }
        abstractSlider(
            {
                "层高差：" + abstractLayerHeightValue + " 格"
            },
            42, abstractLayerHeightValue - 6
        ) { abstractLayerHeightValue = it + 6 }
        layout.addView(abstractMore)
        abstractMoreButton.setOnClickListener {
            val show = abstractMore.visibility != View.VISIBLE
            abstractMore.visibility =
                if (show) View.VISIBLE else View.GONE
            abstractMoreButton.text = if (show) {
                "收起（面积 / 层数 / 层高差）"
            } else {
                "展开更多（面积 / 层数 / 层高差）"
            }
        }
        fun refreshAbstractVisibility() {
            val vis = if (exaggeratedCheck.isChecked) {
                View.VISIBLE
            } else {
                View.GONE
            }
            abstractCheck.visibility = vis
            val sub = if (exaggeratedCheck.isChecked &&
                abstractCheck.isChecked
            ) {
                View.VISIBLE
            } else {
                View.GONE
            }
            abstractProbLabel.visibility = sub
            abstractProbSeek.visibility = sub
            abstractMoreButton.visibility = sub
            if (sub == View.GONE) {
                abstractMore.visibility = View.GONE
            }
        }
        abstractCheck.setOnCheckedChangeListener { _, _ ->
            refreshAbstractVisibility()
        }
        refreshAbstractVisibility()
        exaggeratedCheck.setOnCheckedChangeListener { _, _ ->
            refreshAbstractVisibility()
            levelLabel.text = levelText()
            guideText?.text = TerrainGuide.text(
                exaggeratedCheck.isChecked, levelValue
            )
        }
        val note = TextView(this)
        note.text = "夸张地形：程度越高山越高、谷越深、瀑布越宽、巨树越大、" +
            "地下越深（128 到 312 格）；程度低则平缓小巧，夸张元素都还在。" +
            "只对这个新存档生效，老存档地形和地下深度不变。" +
            "同一种子生成的世界完全一样。点滑杆右边的问号看每一档的概率和数值。"
        note.textSize = fs(14f)
        layout.addView(note)
        val newScroll = ScrollView(this)
        newScroll.isVerticalScrollBarEnabled = true
        newScroll.isScrollbarFadingEnabled = false
        newScroll.addView(layout)
        AlertDialog.Builder(this)
            .setTitle("新建世界")
            .setView(newScroll)
            .setPositiveButton("创建") { _, _ ->
                settingExaggerated = exaggeratedCheck.isChecked
                settingExaggeratedLevel = levelValue
                settingAbstract = abstractCheck.isChecked
                settingAbstractProb = abstractProbValue
                settingAbstractArea = abstractAreaValue
                settingAbstractLayers = abstractLayersValue
                settingAbstractLayerHeight =
                    abstractLayerHeightValue
                persistSettings()
                newGame(
                    nameInput.text.toString(),
                    seedInput.text.toString(),
                    exaggeratedCheck.isChecked,
                    creativeRadio.isChecked,
                    levelValue,
                    if (exaggeratedCheck.isChecked &&
                        abstractCheck.isChecked
                    ) {
                        abstractProbValue
                    } else {
                        0f
                    },
                    abstractAreaValue, abstractLayersValue,
                    abstractLayerHeightValue,
                    EarthTemplate.NONE
                )
            }
            .setNegativeButton("取消", null)
            .showPixel()
    }

    /**
     * Terrain guide floating window (v1.75.0): scrollable
     * text, round close button top-right, tapping outside
     * dismisses without touching the slider behind it.
     * Returns the text view so the dialog can refresh it
     * live while the slider moves; [onClose] clears that
     * reference.
     */
    private fun showTerrainGuide(
        exaggerated: Boolean,
        level: Float,
        onClose: () -> Unit
    ): TextView {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(20), dp(12), dp(12), dp(12))
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val title = TextView(this)
        title.text = "夸张程度说明"
        title.textSize = fs(19f)
        title.setTextColor(Color.WHITE)
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        header.addView(
            title, LinearLayout.LayoutParams(0, -2, 1f)
        )
        val closeButton = Button(this)
        closeButton.text = "×"
        closeButton.isAllCaps = false
        closeButton.textSize = fs(20f)
        closeButton.setTextColor(Color.WHITE)
        // Pixel close with pressed state (v6.115.0).
        closeButton.stateListAnimator = null
        closeButton.background = pixelState(
            0xFF44586A.toInt(), 0xFF2E3E4C.toInt()
        )
        closeButton.contentDescription = "关闭说明"
        header.addView(
            closeButton, LinearLayout.LayoutParams(dp(48), dp(48))
        )
        root.addView(header)
        val body = TextView(this)
        body.text = TerrainGuide.text(exaggerated, level)
        body.textSize = fs(15f)
        body.setTextColor(Color.WHITE)
        body.setLineSpacing(0f, 1.3f)
        body.typeface = android.graphics.Typeface.MONOSPACE
        val scroll = ScrollView(this)
        scroll.addView(body)
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        )
        val dialog = AlertDialog.Builder(this)
            .setView(root)
            .create()
        closeButton.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener { onClose() }
        dialog.setCanceledOnTouchOutside(true)
        dialog.showPixel()
        // Near-full width, tall enough to read the table;
        // the body scrolls to the bottom on any screen.
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.94f).toInt(),
            (resources.displayMetrics.heightPixels * 0.86f).toInt()
        )
        return body
    }

    private var seedCounter = 0L
    private val secureRandom = java.security.SecureRandom()

    /** System-entropy seed, unique against all existing saves. */
    private fun freshSeed(): Long {
        val existing = HashSet<Long>()
        for (entry in saveEntries) existing.add(entry.seed)
        existing.add(DEFAULT_SEED)
        mainWorld?.let { existing.add(it.seed) }
        return FreshSeed.next(existing) {
            secureRandom.nextLong() xor System.nanoTime() xor
                (++seedCounter * -7046029254386353131L)
        }
    }

    /** Replace the explored map (per-save isolation, v1.27.0). */
    private fun setExplored(keys: Collection<Long>) {
        synchronized(state.exploredChunks) {
            state.exploredChunks.clear()
            state.exploredChunks.addAll(keys)
        }
    }

    /** Load template data from assets once, per template. */
    private fun ensureEarthLoaded(
        template: Int = EarthTemplate.ICELAND
    ) {
        when (EarthTemplate.migrate(template)) {
            EarthTemplate.BEIJING,
            EarthTemplate.BEIJING5 -> {
                if (BeijingTemplate.loaded &&
                    BeijingTemplate.loadedId == template
                ) {
                    mergeFootwayPack(template)
                    return
                }
                val asset = if (
                    template == EarthTemplate.BEIJING5
                ) {
                    "earth/beijing_ring5"
                } else {
                    "earth/beijing_ring2"
                }
                assets.open(asset).use {
                    BeijingTemplate.load(it, template)
                }
                mergeFootwayPack(template)
            }
            EarthTemplate.SHANGHAI -> {
                // On-demand pack (v6.22.0): load the
                // downloaded Shanghai data when present;
                // absent/corrupt pack leaves a superflat
                // plain instead of blocking entry.
                if (BeijingTemplate.loaded &&
                    BeijingTemplate.loadedId ==
                    EarthTemplate.SHANGHAI
                ) {
                    return
                }
                val f = shanghaiPackFile()
                if (f.isFile && f.length() > 0L) {
                    try {
                        f.inputStream().use {
                            BeijingTemplate.load(
                                it, EarthTemplate.SHANGHAI
                            )
                        }
                    } catch (e: Throwable) {
                        // Corrupt pack must never block.
                    }
                }
            }
            Earth1to1.TEMPLATE_ID -> {
                if (!Earth1to1.l0Loaded) {
                    try {
                        assets.open("earth/earth_l0_elev")
                            .use { Earth1to1.loadL0(it) }
                    } catch (e: Throwable) {
                        // L0 failure must never crash the
                        // detail page (v6.511.0): l0 stays
                        // unloaded, page opens as usual.
                    }
                }
                // Downloaded packs load on every entry
                // (v6.506.0), not only from the detail
                // page: place labels and the city
                // overlay must be there after a save
                // reload too.
                loadEarthPlacesPack()
                loadEarthCityPack()
                if (!EarthRoads.loaded) {
                    try {
                        assets.open("earth/earth_roads")
                            .use { EarthRoads.load(it) }
                    } catch (e: Throwable) {
                        // No skeleton beats no entry.
                    }
                }
                // Country borders + fine tile pack
                // cache (v6.508.0): borders ship in
                // assets; fine tiles register from the
                // download cache when present (none
                // hosted yet, absent = L0 sampling).
                if (EarthTiles.borders.isEmpty()) {
                    try {
                        assets.open("earth/earth_borders")
                            .use {
                                EarthTiles.loadBorders(it)
                            }
                    } catch (e: Throwable) {
                        // No borders beats no entry.
                    }
                }
                loadEarthTilePackCache()
            }
            EarthTemplate.ICELAND -> {
                if (EarthTemplate.loaded) return
                assets.open("earth/iceland_height").use { h ->
                    assets.open("earth/iceland_biome").use { b ->
                        EarthTemplate.load(h, b)
                    }
                }
            }
        }
    }

    /** Downloaded template packs live here. */
    private fun footwayPackFile(): File = File(
        File(filesDir, "template-packs"),
        BeijingTemplate.FOOTWAY_PACK_FILE
    )

    private fun shanghaiPackFile(): File = File(
        File(filesDir, "template-packs"),
        BeijingTemplate.SHANGHAI_PACK_FILE
    )

    /**
     * Merge the downloaded ring-5 footway pack when
     * present (v6.21.0); absent or unreadable pack
     * leaves the template exactly as shipped.
     */
    private fun mergeFootwayPack(template: Int) {
        if (template != EarthTemplate.BEIJING5) return
        if (BeijingTemplate.extraRoadsLoaded) return
        val f = footwayPackFile()
        if (!f.isFile || f.length() == 0L) return
        try {
            f.inputStream().use {
                BeijingTemplate.loadExtraRoads(it)
            }
        } catch (e: Throwable) {
            // Corrupt pack must never block entry.
        }
    }

    /**
     * Download a template pack in the background,
     * reporting progress percent (or -1 on failure)
     * on the UI thread.
     */
    private fun downloadTemplatePack(
        url: String,
        dest: File,
        tmpName: String,
        onProgress: (Int) -> Unit,
        sha256Pin: String? = null
    ) {
        Thread {
            var ok = false
            try {
                val dir = File(filesDir, "template-packs")
                dir.mkdirs()
                val tmp = File(dir, tmpName)
                val conn = java.net.URL(url)
                    .openConnection()
                    as java.net.HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 60000
                conn.instanceFollowRedirects = true
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(65536)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val pct = (done * 100 /
                                    total).toInt()
                                runOnUiThread {
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
                ok = tmp.length() > 0 && (sha256Pin == null ||
                    EarthPacks.sha256Hex(tmp.readBytes()) ==
                        sha256Pin) && tmp.renameTo(dest)
                if (!ok) tmp.delete()
            } catch (e: Throwable) {
                ok = false
            }
            runOnUiThread { onProgress(if (ok) 100 else -1) }
        }.start()
    }

    private fun downloadFootwayPack(
        onProgress: (Int) -> Unit
    ) = downloadTemplatePack(
        BeijingTemplate.FOOTWAY_PACK_URL,
        footwayPackFile(), "footway.tmp", onProgress
    )

    private fun downloadShanghaiPack(
        onProgress: (Int) -> Unit
    ) = downloadTemplatePack(
        BeijingTemplate.SHANGHAI_PACK_URL,
        shanghaiPackFile(), "shanghai.tmp", onProgress
    )

    private fun earthPlacesPackFile(): File = File(
        File(filesDir, "template-packs"),
        EarthPacks.PLACES_L1.file
    )

    /**
     * Load GeoNames places (v6.505.0 download pack;
     * v6.512.0 the same 34298 places ship in-APK as
     * assets/earth/earth_places, so city/village
     * names, black city fabric and real place labels
     * work with nothing downloaded).
     */
    private fun loadEarthPlacesPack() {
        if (Earth1to1.packPlaces.isNotEmpty()) return
        try {
            // v6.513.0: expanded GeoNames set ships
            // in-APK; an older downloaded pack must
            // not shadow the bigger shipped one.
            assets.open("earth/earth_places").use {
                Earth1to1.packPlaces =
                    EarthPacks.parsePlaces(it)
            }
        } catch (e: Throwable) {
            // Corrupt asset must never block entry;
            // built-in globe labels remain.
        }
        if (Earth1to1.packPlaces.isNotEmpty()) {
            Thread {
                try {
                    EarthUrban.warmUp()
                } catch (e: Throwable) {
                    // Index builds lazily on first use.
                }
            }.apply { isDaemon = true }.start()
        }
    }

    private fun downloadEarthPlacesPack(
        onProgress: (Int) -> Unit
    ) = downloadTemplatePack(
        EarthPacks.PLACES_L1.url,
        earthPlacesPackFile(), "earth_places.tmp",
        onProgress, EarthPacks.PLACES_L1.sha256
    )

    private fun earthCityPackFile(): File = File(
        File(filesDir, "template-packs"),
        EarthPacks.MEIZHOU_CITY.file
    )

    /** Load downloaded Meizhou city pack (v6.506.0). */
    /**
     * Register downloaded fine-elevation tiles from
     * filesDir/earth-tiles (v6.508.0 flow): each file
     * t<level>_<tx>_<tz> parses through the pack
     * format check; malformed files are skipped.
     * No fine pack is hosted yet -- this is the cache
     * half of the download flow, ready for regional
     * packs. Bounded scan so a stuffed folder cannot
     * stall entry.
     */
    private fun loadEarthTilePackCache() {
        if (EarthTiles.TilePack.count() > 0) {
            installFineElevHook()
            return
        }
        val dir = File(filesDir, "earth-tiles")
        val files = dir.listFiles() ?: return
        var loaded = 0
        for (f in files) {
            if (loaded >= 512) break
            val parts = f.name.removePrefix("t")
                .split("_")
            if (parts.size != 3) continue
            val level = parts[0].toIntOrNull() ?: continue
            val tx = parts[1].toIntOrNull() ?: continue
            val tz = parts[2].toIntOrNull() ?: continue
            if (level !in 0..EarthTiles.MAX_LEVEL) {
                continue
            }
            try {
                val tile = f.inputStream().use {
                    EarthTiles.TilePack.parse(it)
                } ?: continue
                EarthTiles.TilePack.register(
                    level, tx, tz, tile
                )
                loaded++
            } catch (e: Throwable) {
                // Skip corrupt tile, keep entering.
            }
        }
        if (loaded == 0) loadEarthElevPack()
        installFineElevHook()
    }

    /** Route Earth generation through fine tiles. */
    private fun installFineElevHook() {
        if (EarthTiles.TilePack.count() == 0) return
        Earth1to1.fineElev = { x, z ->
            EarthTiles.TilePack.elevAtLocal(x, z)
        }
    }

    private fun earthElevPackFile(): File = File(
        File(filesDir, "template-packs"),
        EarthPacks.MEIZHOU_ELEV.file
    )

    /**
     * Load the Meizhou fine-elevation region pack
     * (v6.509.0): SHA-256 verify, parse TWET1, write
     * each tile to filesDir/earth-tiles and register.
     * Corrupt pack is deleted, never registered, and
     * never blocks entry (L0 fallback stays).
     */
    private fun loadEarthElevPack() {
        val f = earthElevPackFile()
        if (!f.isFile || f.length() == 0L) return
        try {
            val bytes = f.readBytes()
            if (!EarthPacks.verify(
                    bytes, EarthPacks.MEIZHOU_ELEV
                )
            ) {
                f.delete()
                return
            }
            val tiles = EarthTiles.TilePack
                .parseRegionPack(bytes)
            if (tiles.isEmpty()) {
                f.delete()
                return
            }
            val dir = File(filesDir, "earth-tiles")
            dir.mkdirs()
            for (t in tiles) {
                File(
                    dir,
                    EarthTiles.TilePack.fileName(
                        t.level, t.tx, t.tz
                    )
                ).writeBytes(t.gz)
                EarthTiles.TilePack.register(
                    t.level, t.tx, t.tz, t.tile
                )
            }
            installFineElevHook()
        } catch (e: Throwable) {
            // Corrupt pack must never block entry.
        }
    }

    private fun downloadEarthElevPack(
        onProgress: (Int) -> Unit
    ) = downloadTemplatePack(
        EarthPacks.MEIZHOU_ELEV.url,
        earthElevPackFile(), "earth_elev.tmp",
        onProgress, EarthPacks.MEIZHOU_ELEV.sha256
    )

    private fun cityPackFile(pack: EarthPacks.Pack) =
        File(File(filesDir, "template-packs"), pack.file)

    /**
     * Load every downloaded real city pack
     * (v6.513.0): pre-baked catalog packs (SHA
     * pinned) plus on-demand OSM cache packs.
     * Corrupt packs are skipped/deleted, never
     * block entry; skeleton+fallback stay.
     */
    private fun loadEarthCityPack() {
        for (pack in EarthPacks.CITY_PACKS) {
            val f = cityPackFile(pack)
            if (!f.isFile || f.length() == 0L) continue
            if (EarthCity.packs.any {
                    it.name == pack.id
                }
            ) continue
            try {
                val bytes = f.readBytes()
                if (!EarthPacks.verify(bytes, pack)) {
                    f.delete()
                    continue
                }
                val d = EarthCity.parse(
                    bytes.inputStream()
                )
                EarthCity.register(
                    EarthCity.Data(
                        d.roads, d.buildings, pack.id,
                        d.originLon, d.originLat
                    )
                )
            } catch (e: Throwable) {
                // Skip corrupt pack, keep entering.
            }
        }
        val dir = File(filesDir, "earth-osm-cache")
        val files = dir.listFiles() ?: return
        for (f in files.take(64)) {
            if (!f.isFile || f.length() == 0L) continue
            if (EarthCity.packs.any {
                    it.name == f.name
                }
            ) continue
            try {
                val d = f.inputStream().use {
                    EarthCity.parse(it)
                }
                if (d.roads.isEmpty() &&
                    d.buildings.isEmpty()
                ) continue
                EarthCity.register(
                    EarthCity.Data(
                        d.roads, d.buildings, f.name,
                        d.originLon, d.originLat
                    )
                )
            } catch (e: Throwable) {
                // Skip corrupt cache pack.
            }
        }
    }

    private fun downloadEarthCityPack(
        onProgress: (Int) -> Unit
    ) = downloadCityPack(
        EarthPacks.MEIZHOU_CITY, onProgress
    )

    private fun downloadCityPack(
        pack: EarthPacks.Pack,
        onProgress: (Int) -> Unit
    ) = downloadTemplatePack(
        pack.url, cityPackFile(pack),
        pack.file + ".tmp", onProgress, pack.sha256
    )

    private val osmFetchInFlight =
        java.util.Collections.synchronizedSet(
            HashSet<String>()
        )

    /**
     * On-demand real OSM pack for wherever the
     * player lands (v6.513.0): any city/town/village
     * in any country. Cache hit loads instantly;
     * otherwise Overpass endpoints rotate in the
     * background with honest toasts. Failure keeps
     * skeleton + fallback fabric, never blocks.
     */
    private fun maybeFetchOsmCity(tx: Int, tz: Int) {
        if (!state.world.isEarth1to1) return
        if (EarthCity.covers(tx, tz)) return
        val lon = Earth1to1.lonAtLocal(tx)
        val lat = Earth1to1.latAtLocal(tz)
        val cacheName = EarthOsmFetch.cacheFileName(
            lon, lat
        )
        if (!osmFetchInFlight.add(cacheName)) return
        Thread {
            try {
                val dir = File(
                    filesDir, "earth-osm-cache"
                )
                dir.mkdirs()
                val cache = File(dir, cacheName)
                if (cache.isFile && cache.length() > 0) {
                    val d = cache.inputStream().use {
                        EarthCity.parse(it)
                    }
                    EarthCity.register(
                        EarthCity.Data(
                            d.roads, d.buildings,
                            cacheName, d.originLon,
                            d.originLat
                        )
                    )
                    return@Thread
                }
                val near = Earth1to1.nearestPlace(
                    lon, lat
                )
                val pop = near?.pop ?: 0
                val name = near?.name ?: "当地"
                // Only fetch near a named place or on
                // land the player actually visits.
                runOnUiThread {
                    showPickupToast(
                        "正在下载" + name +
                            "真实道路建筑（OpenStreetMap）…"
                    )
                }
                val query = EarthOsmFetch.buildQuery(
                    lon, lat, pop
                )
                var data: EarthCity.Data? = null
                for (endpoint in EarthOsmFetch.ENDPOINTS) {
                    try {
                        val conn = java.net.URL(endpoint)
                            .openConnection()
                            as java.net.HttpURLConnection
                        conn.requestMethod = "POST"
                        conn.connectTimeout = 15000
                        conn.readTimeout = 120000
                        conn.doOutput = true
                        conn.setRequestProperty(
                            "User-Agent",
                            "TuxunWorld/6.513 " +
                                "(Earth template; " +
                                "OSM ODbL)"
                        )
                        conn.setRequestProperty(
                            "Content-Type",
                            "application/x-www-form-" +
                                "urlencoded"
                        )
                        val body = "data=" +
                            java.net.URLEncoder.encode(
                                query, "UTF-8"
                            )
                        conn.outputStream.use {
                            it.write(
                                body.toByteArray(
                                    Charsets.UTF_8
                                )
                            )
                        }
                        if (conn.responseCode != 200) {
                            continue
                        }
                        val json = conn.inputStream
                            .bufferedReader(
                                Charsets.UTF_8
                            ).readText()
                        data = EarthOsmFetch.parseOverpass(
                            json, lon, lat, cacheName
                        )
                        if (data != null) break
                    } catch (e: Throwable) {
                        // Next endpoint.
                    }
                }
                if (data == null) {
                    runOnUiThread {
                        showPickupToast(
                            name + "真实道路下载失败，" +
                                "先用骨架路网，联网后" +
                                "再来会自动重试"
                        )
                    }
                    return@Thread
                }
                cache.writeBytes(
                    EarthOsmFetch.writePack(data)
                )
                EarthCity.register(data)
                runOnUiThread {
                    showPickupToast(
                        name + "真实道路已载入（道路 " +
                            data.roads.size + " 条、建筑 " +
                            data.buildings.size +
                            " 栋，新区块生效）"
                    )
                }
            } catch (e: Throwable) {
                // Fallback fabric stays; never crash.
            } finally {
                osmFetchInFlight.remove(cacheName)
            }
        }.apply { isDaemon = true }.start()
    }

    private fun newGame(
        name: String = "",
        seedText: String = "",
        exaggerated: Boolean = settingExaggerated,
        creative: Boolean = false,
        exaggeratedLevel: Float = settingExaggeratedLevel,
        abstractProb: Float = if (settingExaggerated &&
            settingAbstract
        ) {
            settingAbstractProb
        } else {
            0f
        },
        abstractArea: Float = settingAbstractArea,
        abstractLayers: Int = settingAbstractLayers,
        abstractLayerHeight: Int =
            settingAbstractLayerHeight,
        earthTemplate: Int = EarthTemplate.NONE,
        earthScale: Float = 1f
    ) {
        // Blank seed = truly fresh random (v1.27.0 root fix):
        // system entropy, never equal to an existing save seed
        // or the menu backdrop seed.
        val seed = SeedParse.parse(seedText) { freshSeed() }
        // Generator v13 (v1.77.0): v12 deep underground
        // by slider band plus spaced stone-forest spires.
        // Old saves keep their own version, depth and
        // terrain exactly.
        val template = earthTemplate != EarthTemplate.NONE
        val world = World(
            seed, generatorVersion = 65,
            // Generation settings never enter templates.
            exaggerated = exaggerated && !template,
            exaggeratedLevel = TerrainScale.clampLevel(exaggeratedLevel),
            undergroundDepth = TerrainScale.depthFor(
                exaggerated && !template, exaggeratedLevel
            ),
            abstractProb = if (template) 0f else abstractProb,
            abstractArea = abstractArea,
            abstractLayers = abstractLayers,
            abstractLayerHeight = abstractLayerHeight,
            earthTemplate = earthTemplate,
            earthScale = earthScale
        )
        mainWorld = world
        dimWorld = null
        dimension = 0
        mainPos = null
        dimPos = null
        state.world = world
        state.resetPlayerToSpawn()
        state.fly = false
        state.selected = 0
        // Survival starts empty-handed; creative has everything.
        if (creative) state.inventory.resetStarter()
        else state.inventory.resetEmpty()
        state.inventory.creative = creative
        // Survival starts with an empty hotbar (v6.84.0):
        // no prefill, pickups fill the first empty slot.
        state.hotbar = if (creative) {
            Blocks.HOTBAR.map { it.toInt() }
        } else {
            List(Blocks.HOTBAR.size) { 0 }
        }
        state.bagLayout = List(BagSlots.STORAGE_SLOTS) { 0 }
        craftGrid.fill(0)
        state.timeOfDay = 0.08f
        state.health = Survival.MAX_HEALTH
        state.air = 1f
        state.hurtFlash = 0f
        state.durability.reset()
        state.hunger = Hunger.MAX
        state.hasRespawn = false
        state.hasMapMarker = false
        state.sleepFade = 0f
        state.villagerBook.decode(null)
        state.experience.reset()
        state.wearCounter.reset()
        state.fortuneCounter.reset()
        state.smeltCounter.reset()
        // Queued saves capture explored/mansion/chest
        // on the worker (v3.9.0): land them before
        // these shared tables are cleared below.
        saveWriter.flush()
        // New world: explored map starts blank (v1.27.0).
        setExplored(emptyList())
        synchronized(state.mansionLock) {
            state.mansionEntries.clear()
        }
        synchronized(state.chestLock) {
            state.chestStore.clear()
        }
        currentSaveId = saveStore.newId()
        currentSaveName = SaveStore.sanitizeName(
            name.ifBlank { "世界" + (saveEntries.size + 1) }
        )
        renderer.requestLoadCarts("")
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
        DiagLog.detail("save", "saveGame")
        // Guests play in the host's world; never write it over the
        // guest's own saves (v1.21.0).
        if (lanGuestMode) return
        DiagLog.noteSave()
        try {
            val id = currentSaveId ?: saveStore.newId().also { currentSaveId = it }
            val main = mainWorld ?: state.world
            val meta = SaveMeta(
                name = currentSaveName,
                seed = main.seed,
                updatedAt = System.currentTimeMillis(),
                px = state.px, py = state.py, pz = state.pz,
                yaw = state.yaw, pitch = state.pitch,
                timeOfDay = state.timeOfDay,
                fly = state.fly,
                selected = state.selected,
                inventory = state.inventory.encode(),
                creative = state.inventory.creative,
                hotbar = Inventory.encodeHotbar(state.hotbar),
                bagLayout = BagSlots.encodeLayout(state.bagLayout),
                legacyPos = false,
                health = state.health,
                durability = state.durability.encode(),
                hasRespawn = state.hasRespawn,
                respawnX = state.respawnX,
                respawnY = state.respawnY,
                respawnZ = state.respawnZ,
                hasMapMarker = state.hasMapMarker,
                mapMarkerX = state.mapMarkerX,
                mapMarkerZ = state.mapMarkerZ,
                hunger = state.hunger,
                generatorVersion = main.generatorVersion,
                exaggerated = main.exaggerated,
                exaggeratedLevel = main.exaggeratedLevel,
                undergroundDepth = main.undergroundDepth,
                abstractProb = main.abstractProb,
                abstractArea = main.abstractArea,
                abstractLayers = main.abstractLayers,
                abstractLayerHeight = main.abstractLayerHeight,
                earthTemplate = main.earthTemplate,
                earthScale = main.earthScale,
                villagers = state.villagerBook.encode(),
                experience = state.experience.encode(),
                dimension = dimension,
                hasMainPos = mainPos != null,
                mainX = mainPos?.get(0)?.toFloat() ?: 0f,
                mainY = mainPos?.get(1)?.toFloat() ?: 0f,
                mainZ = mainPos?.get(2)?.toFloat() ?: 0f,
                hasDimPos = dimPos != null,
                dimX = dimPos?.get(0)?.toFloat() ?: 0f,
                dimY = dimPos?.get(1)?.toFloat() ?: 0f,
                dimZ = dimPos?.get(2)?.toFloat() ?: 0f,
                // Exact Double positions (v1.81.0).
                pxD = state.pxD, pzD = state.pzD,
                mainXD = mainPos?.get(0) ?: Double.NaN,
                mainZD = mainPos?.get(2) ?: Double.NaN,
                dimXD = dimPos?.get(0) ?: Double.NaN,
                dimZD = dimPos?.get(2) ?: Double.NaN,
                respawnXD = state.respawnXD,
                respawnZD = state.respawnZD,
                mapMarkerXD = state.mapMarkerXD,
                mapMarkerZD = state.mapMarkerZD,
                carts = renderer.cartsSnapshot()
            )
            // Capture on the main thread, encode + write on the
            // save worker (v1.50.0): the debounced save used to
            // spike the main thread with three edit-table scans
            // plus fsync'd atomic writes. Snapshots are
            // order-preserving, so the bytes on disk are exactly
            // what the synchronous save wrote. flush points
            // (pause/destroy/load/delete/rename) restore the
            // synchronous guarantee where it matters.
            val mainSeed = main.seed
            val dim = dimWorld
            val dimSeed = dim?.seed ?: 0L
            // Capture + encode on the save worker
            // (v3.9.0): the explored prefix copy (up
            // to 6000 entries), the mansion table copy
            // and the chest snapshot (up to 512x27
            // slots) still ran on the main thread
            // inside the save frame. They now capture
            // under the same locks on the worker, the
            // same capture-point shift editsSnapshot
            // took in v3.5.0; encoded bytes keep the
            // same format and order. World switches
            // flush the queue before clearing these
            // collections (loadSave, newGame, LAN
            // join), so a queued save can never
            // capture the next world's tables.
            val store = saveStore
            val exploredRef = state.exploredChunks
            val mansionRef = state.mansionEntries
            val mansionLockRef = state.mansionLock
            val chestRef = state.chestStore
            val chestLockRef = state.chestLock
            saveWriter.enqueue(id) {
                val exploredCopy = synchronized(exploredRef) {
                    ExploredMap.snapshotForSave(exploredRef)
                }
                val mansionCopy = synchronized(mansionLockRef) {
                    LinkedHashMap(mansionRef)
                }
                val chestCopy = synchronized(chestLockRef) {
                    chestRef.snapshot()
                }
                // Edit-table copy on the save worker, not
                // in the frame (v3.5.0): the snapshot is
                // lock-guarded and order-preserving, so
                // disk bytes are unchanged; edits landing
                // between saveGame and the worker run are
                // simply included. World switches flush
                // the queue first (loadSave), so a queued
                // save never writes into the wrong id.
                val mainEdits = main.editsSnapshot()
                val dimEdits = dim?.editsSnapshot()
                meta.mansionState =
                    MansionState.encode(mansionCopy)
                meta.chests =
                    ChestStore.encodeSnapshot(chestCopy)
                meta.explored = ExploredMap.encode(exploredCopy)
                store.write(
                    id, World.encodeEditsFrom(mainSeed, mainEdits),
                    meta
                )
                if (dimEdits != null) {
                    store.writeDim(
                        id, World.encodeEditsFrom(dimSeed, dimEdits)
                    )
                }
            }
        } catch (e: Exception) {
            // Saving must never crash the game.
        }
    }

    private fun loadSave(entry: SaveEntry): Boolean {
        // A queued save for this world must land before we read
        // it back (v1.50.0).
        saveWriter.flush()
        return try {
            val bytes = saveStore.readWorldBytes(entry.id) ?: return false
            val seed = World.seedFromEncoded(bytes) ?: entry.seed
            val meta = saveStore.readMeta(entry.id) ?: SaveMeta()
            if (meta.earthTemplate != EarthTemplate.NONE) {
                ensureEarthLoaded(meta.earthTemplate)
            }
            val world = World(
                seed, meta.generatorVersion, meta.exaggerated,
                exaggeratedLevel = meta.exaggeratedLevel,
                undergroundDepth = meta.undergroundDepth,
                abstractProb = meta.abstractProb,
                abstractArea = meta.abstractArea,
                abstractLayers = meta.abstractLayers,
                abstractLayerHeight = meta.abstractLayerHeight,
                earthTemplate = meta.earthTemplate,
                earthScale = meta.earthScale
            )
            if (!world.applyEncoded(bytes)) return false
            mainWorld = world
            dimWorld = null
            dimension = meta.dimension
            mainPos = if (meta.hasMainPos) {
                doubleArrayOf(
                    if (meta.mainXD.isFinite()) meta.mainXD
                    else meta.mainX.toDouble(),
                    meta.mainY.toDouble(),
                    if (meta.mainZD.isFinite()) meta.mainZD
                    else meta.mainZ.toDouble()
                )
            } else {
                null
            }
            dimPos = if (meta.hasDimPos) {
                doubleArrayOf(
                    if (meta.dimXD.isFinite()) meta.dimXD
                    else meta.dimX.toDouble(),
                    meta.dimY.toDouble(),
                    if (meta.dimZD.isFinite()) meta.dimZD
                    else meta.dimZ.toDouble()
                )
            } else {
                null
            }
            if (meta.migratedRemovedTemplate) {
                // Removed town template (v6.11.0): the
                // save opens as a main world with name,
                // seed, inventory and edits kept; the
                // old town position no longer matches
                // the terrain, so respawn at spawn.
                dimension = 0
                mainPos = null
                dimPos = null
                meta.hasRespawn = false
                meta.legacyPos = false
                meta.py = 0f
            }
            currentSaveId = entry.id
            state.world = if (dimension == 1) {
                ensureDimWorld() ?: world.also { dimension = 0 }
            } else {
                world
            }
            currentSaveName = entry.name
            if (meta.legacyPos) {
                // Pre-infinite island coordinates: centre on the origin.
                state.px = meta.px - 48f
                state.pz = meta.pz - 48f
                state.py = meta.py
            } else {
                // Double position when present (v1.81.0),
                // Float fallback for old saves.
                state.pxD = if (meta.pxD.isFinite()) {
                    meta.pxD
                } else {
                    meta.px.toDouble()
                }
                state.py = meta.py
                state.pzD = if (meta.pzD.isFinite()) {
                    meta.pzD
                } else {
                    meta.pz.toDouble()
                }
            }
            if (state.py <= 1f) {
                state.px = state.world.spawnX()
                state.pz = state.world.spawnZ()
                state.py = state.world.spawnY()
            }
            state.yaw = meta.yaw
            state.pitch = meta.pitch
            state.timeOfDay = meta.timeOfDay
            state.fly = meta.fly && meta.creative
            state.selected = meta.selected.coerceIn(0, Blocks.HOTBAR.size - 1)
            state.inventory.resetStarter()
            state.inventory.decode(meta.inventory.ifEmpty { null })
            state.inventory.creative = meta.creative
            state.hotbar = Inventory.decodeHotbar(
                meta.hotbar.ifEmpty { null },
                if (meta.creative) {
                    Blocks.HOTBAR.map { it.toInt() }
                } else {
                    List(Blocks.HOTBAR.size) { 0 }
                }
            ).map { item ->
                // Old prefill with nothing owned is empty.
                if (!meta.creative && item > 0 &&
                    state.inventory.count(item) <= 0
                ) {
                    0
                } else {
                    item
                }
            }
            state.bagLayout =
                BagSlots.decodeLayout(meta.bagLayout)
            craftGrid.fill(0)
            state.vx = 0f; state.vy = 0f; state.vz = 0f
            state.health = meta.health.coerceIn(1, Survival.MAX_HEALTH)
            state.air = 1f
            state.hurtFlash = 0f
            state.durability.decode(meta.durability.ifEmpty { null })
            state.hasRespawn = meta.hasRespawn
            state.respawnXD = if (meta.respawnXD.isFinite()) {
                meta.respawnXD
            } else {
                meta.respawnX.toDouble()
            }
            state.respawnY = meta.respawnY
            state.respawnZD = if (meta.respawnZD.isFinite()) {
                meta.respawnZD
            } else {
                meta.respawnZ.toDouble()
            }
            state.hasMapMarker = meta.hasMapMarker
            state.mapMarkerXD = if (meta.mapMarkerXD.isFinite()) {
                meta.mapMarkerXD
            } else {
                meta.mapMarkerX.toDouble()
            }
            state.mapMarkerZD = if (meta.mapMarkerZD.isFinite()) {
                meta.mapMarkerZD
            } else {
                meta.mapMarkerZ.toDouble()
            }
            state.hunger = meta.hunger.coerceIn(0f, Hunger.MAX)
            state.sleepFade = 0f
            state.villagerBook.decode(meta.villagers.ifEmpty { null })
            state.experience.decode(meta.experience.ifEmpty { null })
            state.wearCounter.reset()
            state.fortuneCounter.reset()
            state.smeltCounter.reset()
            if (!state.px.isFinite() || !state.py.isFinite() ||
                !state.pz.isFinite() || state.py > World.HEIGHT + 32f
            ) {
                state.px = state.world.spawnX()
                state.pz = state.world.spawnZ()
                state.py = state.world.spawnY()
            }
            // This save's own explored map, nobody else's.
            setExplored(ExploredMap.decode(meta.explored))
            synchronized(state.mansionLock) {
                state.mansionEntries.clear()
                state.mansionEntries.putAll(
                    MansionState.decode(meta.mansionState)
                )
            }
            synchronized(state.chestLock) {
                state.chestStore.decode(meta.chests)
            }
            renderer.requestLoadCarts(meta.carts)
            renderer.markAllDirty()
            true
        } catch (e: Throwable) {
            false
        }
    }

    /**
     * Crash log (v1.13.0): uncaught exceptions are written to
     * filesDir/crash.log so a flash-crash can be reported with a
     * stack trace instead of a guess. The previous handler still runs.
     */
    private fun crashLogFile(): File = File(filesDir, "crash.log")

    private lateinit var rootLayout: FrameLayout

    /**
     * Attach a child that may already have a parent
     * (v5.5.0 chest hotfix): pooled chest/inventory
     * cells and rebuilt overlays are detached from
     * their old parent first, so addView can never
     * throw "child already has a parent".
     */
    private fun attachView(
        parent: android.view.ViewGroup,
        child: View,
        lp: android.view.ViewGroup.LayoutParams? = null
    ) {
        (child.parent as? android.view.ViewGroup)
            ?.removeView(child)
        if (lp != null) parent.addView(child, lp)
        else parent.addView(child)
    }

    /** One overlay failing to build must not block startup. */
    private fun buildOverlayGuarded(
        name: String,
        build: () -> FrameLayout
    ): FrameLayout {
        return try {
            build()
        } catch (e: Throwable) {
            Breadcrumbs.add("界面构建失败:" + name)
            writeCrashEntry(Thread.currentThread(), e)
            FrameLayout(this)
        }
    }

    private fun appVersionName(): String {
        return try {
            packageManager.getPackageInfo(packageName, 0).versionName
                ?: "未知"
        } catch (e: Throwable) {
            "未知"
        }
    }

    /**
     * Crash log tail read (v6.201.0): writes cap at
     * CrashLog.MAX_BYTES, but reads took the whole
     * file; an oversized log could OOM the crash
     * path itself. Keep the newest tail, matching
     * appendCapped semantics.
     */
    private fun readCrashLogTail(): String {
        val log = crashLogFile()
        if (!log.exists()) return ""
        val len = log.length()
        if (len <= CrashLog.MAX_BYTES) return log.readText()
        java.io.RandomAccessFile(log, "r").use { raf ->
            raf.seek(len - CrashLog.MAX_BYTES)
            val buf = ByteArray(CrashLog.MAX_BYTES)
            raf.readFully(buf)
            return String(buf, Charsets.UTF_8)
        }
    }

    /** Append one formatted crash entry; never throws. */
    private fun writeCrashEntry(thread: Thread, error: Throwable) {
        if (!DiagLog.enabled) return
        try {
            val log = crashLogFile()
            val existing = readCrashLogTail()
            log.writeText(
                CrashLog.appendCapped(
                    existing,
                    CrashLog.formatEntry(
                        dateText = java.util.Date().toString(),
                        versionName = appVersionName(),
                        device = android.os.Build.MANUFACTURER + " " +
                            android.os.Build.MODEL,
                        system = "Android " +
                            android.os.Build.VERSION.RELEASE +
                            " (SDK " + android.os.Build.VERSION.SDK_INT + ")",
                        threadName = thread.name,
                        breadcrumbs = Breadcrumbs.snapshot(),
                        stack = error.stackTraceToString()
                    )
                )
            )
        } catch (e: Throwable) {
            // Logging must never mask the original problem.
        }
    }

    /** Copy [text] to the clipboard on the main thread; never throws. */
    private fun copyToClipboard(text: String): Boolean {
        return try {
            val manager = getSystemService(
                Context.CLIPBOARD_SERVICE
            ) as android.content.ClipboardManager
            manager.setPrimaryClip(
                android.content.ClipData.newPlainText(
                    "TuxunWorld 崩溃日志", text
                )
            )
            true
        } catch (e: Throwable) {
            false
        }
    }

    /**
     * New crash since last launch: auto-copy the log tail so it can
     * be pasted straight into a report. Each log state copies once.
     */
    private fun maybeAutoCopyCrashLog() {
        try {
            val log = crashLogFile()
            if (!log.exists()) return
            val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
            val seen = prefs.getLong("crashLogSeenBytes", 0L)
            val current = log.length()
            if (!DiagLog.crashCopyAllowed(
                    DiagLog.enabled, DiagLog.crashAutoCopy,
                    seen, current
                )
            ) return
            val text = CrashLog.viewText(readCrashLogTail())
            if (copyToClipboard(text)) {
                prefs.edit().putLong("crashLogSeenBytes", current).apply()
                handler.postDelayed({
                    showPickupToast("崩溃日志已复制，可粘贴发送")
                }, 600)
            }
        } catch (e: Throwable) {
            // Auto-copy must never become a new crash source.
        }
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            writeCrashEntry(thread, error)
            previous?.uncaughtException(thread, error)
        }
    }

    /** Settings -> crash log: view (scrollable), share/export, clear. */
    private fun showCrashLogDialog() {
        Breadcrumbs.add("查看崩溃日志")
        val log = crashLogFile()
        val text = try {
            readCrashLogTail()
        } catch (e: Throwable) {
            ""
        }
        val view = TextView(this)
        view.text = CrashLog.viewText(text)
        view.textSize = fs(12f)
        view.typeface = android.graphics.Typeface.MONOSPACE
        view.setTextIsSelectable(true)
        view.setPadding(dp(18), dp(12), dp(18), dp(12))
        val scroll = ScrollView(this)
        scroll.addView(view)
        scroll.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        val hasLog = text.isNotBlank()
        // View / copy / share / clear / close in one row (v1.19.0);
        // the C++ settings panel and the Kotlin fallback both open
        // this same dialog, so the two stay in sync by construction.
        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.addView(scroll)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(8), dp(4), dp(8), dp(8))
        container.addView(row)
        val dialog = AlertDialog.Builder(this)
            .setTitle(
                "崩溃日志（" + CrashLog.summary(
                    if (log.exists()) log.length() else 0L
                ) + "）"
            )
            .setView(container)
            .create()
        fun actionButton(label: String, action: () -> Unit) {
            val b = Button(this)
            b.text = label
            b.textSize = fs(14f)
            b.isAllCaps = false
            // Pixel face (v6.111.0), was system default.
            b.setTextColor(Color.WHITE)
            b.stateListAnimator = null
            b.background = pixelState(
                0xCC1E3A4A.toInt(), 0xCC142A38.toInt()
            )
            b.layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                leftMargin = dp(3)
                rightMargin = dp(3)
            }
            b.setOnClickListener { action() }
            row.addView(b)
        }
        if (hasLog) {
            actionButton("复制") {
                if (copyToClipboard(text)) {
                    showPickupToast("崩溃日志已复制，可粘贴发送")
                } else {
                    showPickupToast("复制失败，可用分享/导出")
                }
            }
            actionButton("分享/导出") {
                try {
                    val send = Intent(Intent.ACTION_SEND)
                    send.type = "text/plain"
                    send.putExtra(
                        Intent.EXTRA_SUBJECT, "TuxunWorld 崩溃日志"
                    )
                    send.putExtra(Intent.EXTRA_TEXT, text)
                    startActivity(
                        Intent.createChooser(send, "分享崩溃日志")
                    )
                } catch (e: Throwable) {
                    showPickupToast("没有可用的分享应用")
                }
            }
            actionButton("清空") {
                AlertDialog.Builder(this)
                    .setTitle("清空崩溃日志？")
                    .setMessage("清空后无法恢复。")
                    .setPositiveButton("清空") { _, _ ->
                        try {
                            crashLogFile().delete()
                            getSharedPreferences(
                                "settings", Context.MODE_PRIVATE
                            ).edit().putLong("crashLogSeenBytes", 0L).apply()
                        } catch (e: Throwable) {
                            // Best effort.
                        }
                        showPickupToast("崩溃日志已清空")
                        dialog.dismiss()
                    }
                    .setNegativeButton("取消", null)
                    .showPixel()
            }
        }
        actionButton("关闭") { dialog.dismiss() }
        dialog.showPixel()
    }

    /** Combined log text for copy/share/capture (v1.73.0). */
    private fun combinedLogText(): String {
        val crash = try {
            val log = crashLogFile()
            readCrashLogTail()
        } catch (e: Throwable) {
            ""
        }
        return "TuxunWorld 日志 版本 " + appVersionName() + "\n" +
            "== 渲染诊断日志 ==\n" + DiagLog.snapshot() + "\n" +
            "== 崩溃日志 ==\n" +
            if (crash.isBlank()) "暂无崩溃日志。" else crash
    }

    /** Settings -> Log -> render diagnostic log viewer. */
    private fun showDiagLogDialog() {
        Breadcrumbs.add("查看渲染诊断日志")
        val view = TextView(this)
        view.text = DiagLog.snapshot()
        view.textSize = fs(12f)
        view.typeface = android.graphics.Typeface.MONOSPACE
        view.setTextIsSelectable(true)
        view.setPadding(dp(18), dp(12), dp(18), dp(12))
        val scroll = ScrollView(this)
        scroll.addView(view)
        scroll.layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.addView(scroll)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(8), dp(4), dp(8), dp(8))
        container.addView(row)
        val dialog = AlertDialog.Builder(this)
            .setTitle("渲染诊断日志（" + DiagLog.lineCount() + " 行）")
            .setView(container)
            .create()
        fun actionButton(label: String, action: () -> Unit) {
            val b = Button(this)
            b.text = label
            b.textSize = fs(14f)
            b.isAllCaps = false
            // Pixel face (v6.111.0), was system default.
            b.setTextColor(Color.WHITE)
            b.stateListAnimator = null
            b.background = pixelState(
                0xCC1E3A4A.toInt(), 0xCC142A38.toInt()
            )
            b.layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
                .apply {
                    leftMargin = dp(3)
                    rightMargin = dp(3)
                }
            b.setOnClickListener { action() }
            row.addView(b)
        }
        actionButton("刷新") { view.text = DiagLog.snapshot() }
        actionButton("复制") {
            if (copyToClipboard(combinedLogText())) {
                showPickupToast("日志已复制，可粘贴发送")
            } else {
                showPickupToast("复制失败，可用分享")
            }
        }
        actionButton("分享") { shareLog() }
        actionButton("清空") {
            DiagLog.clear()
            view.text = DiagLog.snapshot()
            showPickupToast("渲染诊断日志已清空")
        }
        actionButton("关闭") { dialog.dismiss() }
        dialog.showPixel()
    }

    private fun shareLog() {
        try {
            val send = Intent(Intent.ACTION_SEND)
            send.type = "text/plain"
            send.putExtra(Intent.EXTRA_SUBJECT, "TuxunWorld 日志")
            send.putExtra(Intent.EXTRA_TEXT, combinedLogText())
            startActivity(Intent.createChooser(send, "分享日志"))
        } catch (e: Throwable) {
            showPickupToast("没有可用的分享应用")
        }
    }

    private var logCaptureLastMs = -1L
    private val logCaptureTicker = object : Runnable {
        override fun run() {
            val nowMs = System.currentTimeMillis()
            if (DiagLog.captureDue(
                    DiagLog.enabled && DiagLog.capture,
                    state.playing, logCaptureLastMs, nowMs
                )
            ) {
                logCaptureLastMs = nowMs
                copyToClipboard(combinedLogText())
            }
            handler.postDelayed(this, 1000L)
        }
    }

    /** Migrate the old single save (world_save.bin + player prefs) once. */
    private fun migrateLegacySave() {
        try {
            val legacyBin = File(filesDir, "world_save.bin")
            if (!legacyBin.exists()) return
            // Size cap (v6.198.0): same 64MB bound as
            // the world-bin read (v6.195.0); migration
            // runs on the startup path.
            if (legacyBin.length() >
                SaveStore.MAX_WORLD_FILE_BYTES
            ) {
                return
            }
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
        // The list reads disk state; a queued save must land
        // first or the menu shows stale time/size (v1.50.0).
        saveWriter.flush()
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

    /**
     * EGL config with MSAA sample buffers (v1.24.0). Picks the
     * smallest sample count that meets the request with RGBA8 and
     * a depth buffer; falls back to any RGBA8+depth config so an
     * unsupported device still starts (no anti-aliasing then).
     */
    private class MsaaConfigChooser(
        private val samples: Int
    ) : GLSurfaceView.EGLConfigChooser {
        override fun chooseConfig(
            egl: javax.microedition.khronos.egl.EGL10,
            display: javax.microedition.khronos.egl.EGLDisplay
        ): javax.microedition.khronos.egl.EGLConfig {
            val attribs = intArrayOf(
                javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, 8,
                javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE, 8,
                javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, 8,
                javax.microedition.khronos.egl.EGL10.EGL_ALPHA_SIZE, 8,
                javax.microedition.khronos.egl.EGL10.EGL_DEPTH_SIZE, 16,
                javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, 4,
                javax.microedition.khronos.egl.EGL10.EGL_NONE
            )
            val count = IntArray(1)
            egl.eglChooseConfig(display, attribs, null, 0, count)
            val configs = arrayOfNulls<
                javax.microedition.khronos.egl.EGLConfig>(count[0])
            egl.eglChooseConfig(display, attribs, configs, count[0], count)
            var best: javax.microedition.khronos.egl.EGLConfig? = null
            var bestSamples = Int.MAX_VALUE
            var fallback: javax.microedition.khronos.egl.EGLConfig? = null
            val value = IntArray(1)
            for (config in configs) {
                if (config == null) continue
                if (fallback == null) fallback = config
                egl.eglGetConfigAttrib(
                    display, config, 0x3032, value // EGL_SAMPLES
                )
                val s = value[0]
                if (s >= samples && s < bestSamples) {
                    bestSamples = s
                    best = config
                }
            }
            return best ?: fallback ?: configs[0]!!
        }
    }

    // ---- settings -----------------------------------------------------------

    private fun loadSettings() {
        // Bad or half-written settings must never block startup.
        try {
            loadSettingsInner()
        } catch (e: Throwable) {
            Breadcrumbs.add("设置加载失败已兜底")
            writeCrashEntry(Thread.currentThread(), e)
        }
    }

    private fun loadSettingsInner() {
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        state.viewChunks = prefs.getInt(
            "viewChunks", ChunkPipeline.DEFAULT_VIEW_CHUNKS
        ).coerceIn(
            ChunkPipeline.MIN_VIEW_CHUNKS, ChunkPipeline.MAX_VIEW_CHUNKS
        )
        // Render distance (v1.27.0): absent on old installs ->
        // the old fixed behaviour, so nothing regresses.
        state.renderChunks = RenderDistance.clampRender(
            prefs.getInt(
                "renderChunks",
                RenderDistance.defaultFor(state.viewChunks)
            ),
            state.viewChunks
        )
        state.nativeMeshing = prefs.getBoolean("nativeMeshing", true)
        state.autoSimplify = prefs.getBoolean("autoSimplify", true)
        state.fontScaleIndex = prefs.getInt(
            "fontScaleIndex", Perf.DEFAULT_FONT_SCALE_INDEX
        ).coerceIn(0, Perf.FONT_SCALES.size - 1)
        NativeUi.setFontScale(Perf.fontScale(state.fontScaleIndex))
        state.sensitivity = Perf.finiteClamp(
            prefs.getFloat("sensitivity", 1f), 1f, 0.4f, 2.2f
        )
        settingVolume = Perf.finiteClamp(
            prefs.getFloat("volume", 0.9f), 0.9f, 0f, 1f
        )
        settingMuted = prefs.getBoolean("muted", false)
        settingMusic = prefs.getBoolean("musicOn", true)
        settingAmbience = prefs.getBoolean("ambienceOn", true)
        settingExaggerated = prefs.getBoolean("exaggeratedTerrain", false)
        settingAbstract = prefs.getBoolean("abstractTerrain", false)
        settingAbstractProb = Perf.finiteClamp(
            prefs.getFloat("abstractProb", 0.75f),
            0.75f, 0f, 1f
        )
        settingAbstractArea = Perf.finiteClamp(
            prefs.getFloat("abstractArea", 1f),
            1f, 0.4f, 3f
        )
        settingAbstractLayers = prefs.getInt(
            "abstractLayers", 3
        ).coerceIn(1, 6)
        settingAbstractLayerHeight = prefs.getInt(
            "abstractLayerHeight", 18
        ).coerceIn(6, 48)
        settingStyle = prefs.getInt("artStyle", 0).coerceIn(0, 1)
        settingMsaaIndex = prefs.getInt(
            "msaaIndex", Perf.DEFAULT_MSAA_INDEX
        ).coerceIn(0, Perf.MSAA_SAMPLES.size - 1)
        state.lightingIndex = prefs.getInt(
            "lightingIndex", Perf.DEFAULT_LIGHTING_INDEX
        ).coerceIn(0, Perf.LIGHTING_LABELS.size - 1)
        ChunkMesher.aoStrength = Perf.lightingAo(state.lightingIndex)
        ChunkMesher.lightingIndex = state.lightingIndex
        state.brightnessIndex = prefs.getInt(
            "brightnessIndex", Perf.DEFAULT_BRIGHTNESS_INDEX
        ).coerceIn(0, Perf.BRIGHTNESS_LABELS.size - 1)
        state.digSpeedIndex = prefs.getInt(
            "digSpeedIndex", Perf.DEFAULT_DIG_SPEED_INDEX
        ).coerceIn(0, Perf.DIG_SPEED_LABELS.size - 1)
        settingExaggeratedLevel = TerrainScale.clampLevel(
            prefs.getFloat(
                "exaggeratedLevel", TerrainScale.DEFAULT_LEVEL
            )
        )
        Textures.setStyle(settingStyle)
        state.showFps = prefs.getBoolean("showFps", true)
        state.showMinimap = prefs.getBoolean("showMinimap", true)
        state.showRegionLabel =
            prefs.getBoolean("showRegionLabel", true)
        state.weatherEnabled = prefs.getBoolean("weatherEnabled", true)
        DiagLog.enabled = prefs.getBoolean("logEnabled", true)
        DiagLog.crashAutoCopy =
            prefs.getBoolean("logCrashCopy", true)
        DiagLog.capture = prefs.getBoolean("logCapture", false)
        DiagLog.detailed = prefs.getBoolean("logDetailed", false)
        state.buttonScale = HudLayout.clampButtonScale(
            prefs.getFloat("buttonScale", 1f)
        )
        state.hudLayout = HudLayout.decodeLayout(prefs.getString("hudLayout", null))
        state.fpsCap = prefs.getInt("fpsCap", 144)
        if (!Perf.isFpsCap(state.fpsCap)) state.fpsCap = 144
        state.renderScaleIndex = prefs.getInt("renderScaleIndex", 1)
            .coerceIn(0, Perf.RENDER_SCALES.size - 1)
        if (::hudView.isInitialized) {
            hudView.joyScale = Perf.finiteClamp(
                prefs.getFloat("joyScale", 1f), 1f, 0.7f, 1.4f
            )
            hudView.joyAlpha = Perf.finiteClamp(
                prefs.getFloat("joyAlpha", 0.85f),
                0.85f, 0.3f, 1f
            )
        }
        applyVolume()
    }

    private fun persistSettings() {
        getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putInt("viewChunks", state.viewChunks)
            .putInt("renderChunks", state.renderChunks)
            .putBoolean("nativeMeshing", state.nativeMeshing)
            .putBoolean("autoSimplify", state.autoSimplify)
            .putInt("fontScaleIndex", state.fontScaleIndex)
            .putFloat("sensitivity", state.sensitivity)
            .putFloat("volume", settingVolume)
            .putBoolean("muted", settingMuted)
            .putBoolean("musicOn", settingMusic)
            .putBoolean("ambienceOn", settingAmbience)
            .putBoolean("exaggeratedTerrain", settingExaggerated)
            .putBoolean("abstractTerrain", settingAbstract)
            .putFloat("abstractProb", settingAbstractProb)
            .putFloat("abstractArea", settingAbstractArea)
            .putInt("abstractLayers", settingAbstractLayers)
            .putInt(
                "abstractLayerHeight",
                settingAbstractLayerHeight
            )
            .putInt("artStyle", settingStyle)
            .putInt("msaaIndex", settingMsaaIndex)
            .putInt("lightingIndex", state.lightingIndex)
            .putInt("brightnessIndex", state.brightnessIndex)
            .putInt("digSpeedIndex", state.digSpeedIndex)
            .putFloat("exaggeratedLevel", settingExaggeratedLevel)
            .putBoolean("showFps", state.showFps)
            .putBoolean("showMinimap", state.showMinimap)
            .putBoolean("showRegionLabel", state.showRegionLabel)
            .putBoolean("weatherEnabled", state.weatherEnabled)
            .putBoolean("logEnabled", DiagLog.enabled)
            .putBoolean("logCrashCopy", DiagLog.crashAutoCopy)
            .putBoolean("logCapture", DiagLog.capture)
            .putBoolean("logDetailed", DiagLog.detailed)
            .putFloat("buttonScale", state.buttonScale)
            .putString("hudLayout", HudLayout.encodeLayout(state.hudLayout))
            .putFloat("joyScale", hudView.joyScale)
            .putFloat("joyAlpha", hudView.joyAlpha)
            .putInt("fpsCap", state.fpsCap)
            .putInt("renderScaleIndex", state.renderScaleIndex)
            .apply()
    }

    /** Lighting tier change: AO + light field + remesh. */
    private fun applyLighting() {
        ChunkMesher.aoStrength = Perf.lightingAo(state.lightingIndex)
        ChunkMesher.lightingIndex = state.lightingIndex
        if (::renderer.isInitialized) renderer.markAllDirty()
    }

    private fun applyVolume() {
        SoundFx.volume = if (settingMuted) 0f else settingVolume
        SoundFx.musicOn = settingMusic
        SoundFx.ambienceOn = settingAmbience
        SoundFx.refreshLoops()
    }

    private fun settingRow(
        parent: LinearLayout, title: String,
        valueText: () -> String, max: Int, progress: Int,
        capFraction: () -> Float = { -1f },
        progressNow: (() -> Int)? = null,
        onChange: (Int) -> Unit
    ): GuardedSeekBar {
        val label = TextView(this)
        label.textSize = fs(17f)
        label.setTextColor(Color.WHITE)
        label.text = title + "：" + valueText()
        val labelLp = LinearLayout.LayoutParams(-1, -2)
        labelLp.topMargin = dp(16)
        label.layoutParams = labelLp
        parent.addView(label)
        val seek = GuardedSeekBar(this)
        pixelizeSeek(seek)
        seek.max = max
        seek.progress = progress
        seek.capFraction = capFraction()
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                if (!fromUser) return
                onChange(value)
                // Snap back when the change was clamped (grey zone).
                progressNow?.let { seek.progress = it() }
                seek.capFraction = capFraction()
                label.text = title + "：" + valueText()
                persistSettings()
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) {
                SoundFx.playClick()
            }
        })
        parent.addView(seek, LinearLayout.LayoutParams(-1, dp(56)))
        return seek
    }

    private fun buildSettings(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x99000000.toInt())
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(28), dp(20), dp(28), dp(22))
        panel.background = rounded(0xF01C2B22.toInt(), 24, 0x44FFFFFF, 1)
        val title = TextView(this)
        title.text = "设置"
        title.textSize = fs(28f)
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        // Bottom padding (v1.87.0): last row scrolls fully
        // into view instead of hugging the panel edge.
        content.setPadding(0, 0, 0, dp(48))
        fun groupHeader(text: String) {
            val header = TextView(this)
            header.text = text
            header.textSize = fs(19f)
            header.setTextColor(0xFF9FE8B0.toInt())
            header.typeface = android.graphics.Typeface.DEFAULT_BOLD
            header.tag = "settingGroup:" + text
            header.layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(16)
            }
            content.addView(header)
        }
        groupHeader("画面")
        var renderSeek: GuardedSeekBar? = null
        settingRow(
            content, "能看多远（区块）", { state.viewChunks.toString() },
            ChunkPipeline.MAX_VIEW_CHUNKS - ChunkPipeline.MIN_VIEW_CHUNKS,
            state.viewChunks - ChunkPipeline.MIN_VIEW_CHUNKS
        ) {
            state.viewChunks = it + ChunkPipeline.MIN_VIEW_CHUNKS
            state.renderChunks = RenderDistance.clampRender(
                state.renderChunks, state.viewChunks
            )
            renderSeek?.let { seek ->
                seek.progress =
                    state.renderChunks - RenderDistance.MIN_RENDER_CHUNKS
                seek.capFraction =
                    RenderDistance.capFraction(state.viewChunks)
                seek.invalidate()
            }
        }
        renderSeek = settingRow(
            content, "方块看多远（区块）",
            { state.renderChunks.toString() },
            RenderDistance.MAX_RENDER_CHUNKS -
                RenderDistance.MIN_RENDER_CHUNKS,
            state.renderChunks - RenderDistance.MIN_RENDER_CHUNKS,
            capFraction = {
                RenderDistance.capFraction(state.viewChunks)
            },
            progressNow = {
                state.renderChunks - RenderDistance.MIN_RENDER_CHUNKS
            }
        ) {
            val requested = it + RenderDistance.MIN_RENDER_CHUNKS
            if (RenderDistance.isBlocked(requested, state.viewChunks)) {
                showRenderCapHint()
            }
            state.renderChunks = RenderDistance.clampRender(
                requested, state.viewChunks
            )
        }
        val viewNote = TextView(this)
        viewNote.text = renderDistanceNote()
        viewNote.textSize = fs(14f)
        viewNote.setTextColor(0xFFBFE3F2.toInt())
        content.addView(viewNote)
        groupHeader("操作")
        settingRow(content, "视角灵敏度",
            { String.format("%.1f", state.sensitivity) }, 18,
            ((state.sensitivity - 0.4f) * 10).toInt()) {
            state.sensitivity = 0.4f + it / 10f
        }
        groupHeader("声音")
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
        settingRow(content, "按钮大小",
            { (state.buttonScale * 100).toInt().toString() + "%" }, 60,
            ((state.buttonScale - 0.7f) * 100).toInt()) {
            state.buttonScale = 0.7f + it / 100f
            hudView.invalidate()
        }
        val fpsCapButton = menuButton(
            "帧率上限：" + Perf.fpsCapLabel(state.fpsCap)
        )
        fpsCapButton.layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(12)
        }
        fpsCapButton.setOnClickListener {
            state.fpsCap = Perf.nextFpsCap(state.fpsCap)
            fpsCapButton.text = "帧率上限：" + Perf.fpsCapLabel(state.fpsCap)
            persistSettings()
            applyDisplayMode()
            SoundFx.playClick()
        }
        content.addView(fpsCapButton)
        val scaleButton = menuButton(
            "画面清晰度：" + Perf.RENDER_SCALE_LABELS[state.renderScaleIndex]
        )
        scaleButton.layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(10)
        }
        scaleButton.setOnClickListener {
            state.renderScaleIndex = Perf.nextRenderScaleIndex(state.renderScaleIndex)
            scaleButton.text =
                "画面清晰度：" + Perf.RENDER_SCALE_LABELS[state.renderScaleIndex]
            persistSettings()
            applyRenderScale()
            SoundFx.playClick()
        }
        content.addView(scaleButton)
        val fontButton = menuButton(
            "字体大小：" + Perf.FONT_SCALE_LABELS[state.fontScaleIndex]
        )
        fontButton.layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(10)
        }
        fontButton.setOnClickListener {
            state.fontScaleIndex = Perf.nextFontScaleIndex(state.fontScaleIndex)
            fontButton.text =
                "字体大小：" + Perf.FONT_SCALE_LABELS[state.fontScaleIndex]
            NativeUi.setFontScale(Perf.fontScale(state.fontScaleIndex))
            persistSettings()
            SoundFx.playClick()
        }
        content.addView(fontButton)
        val msaaButton = menuButton(
            "边缘平滑：" + Perf.MSAA_LABELS[settingMsaaIndex]
        )
        msaaButton.layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(10)
        }
        msaaButton.setOnClickListener {
            settingMsaaIndex = Perf.nextMsaaIndex(settingMsaaIndex)
            msaaButton.text =
                "边缘平滑：" + Perf.MSAA_LABELS[settingMsaaIndex]
            persistSettings()
            showPickupToast("边缘平滑重启游戏后生效，吃性能")
            SoundFx.playClick()
        }
        content.addView(msaaButton)
        val lightingButton = menuButton(
            "光影效果：" + Perf.LIGHTING_LABELS[state.lightingIndex]
        )
        lightingButton.layoutParams =
            LinearLayout.LayoutParams(-1, dp(52)).apply {
                topMargin = dp(10)
            }
        lightingButton.setOnClickListener {
            state.lightingIndex = Perf.nextLightingIndex(state.lightingIndex)
            lightingButton.text =
                "光影效果：" + Perf.LIGHTING_LABELS[state.lightingIndex]
            applyLighting()
            persistSettings()
            SoundFx.playClick()
        }
        content.addView(lightingButton)
        val brightnessButton = menuButton(
            "亮度：" + Perf.BRIGHTNESS_LABELS[state.brightnessIndex]
        )
        brightnessButton.layoutParams =
            LinearLayout.LayoutParams(-1, dp(52)).apply {
                topMargin = dp(10)
            }
        brightnessButton.setOnClickListener {
            state.brightnessIndex =
                Perf.nextBrightnessIndex(state.brightnessIndex)
            brightnessButton.text =
                "亮度：" + Perf.BRIGHTNESS_LABELS[state.brightnessIndex]
            persistSettings()
            SoundFx.playClick()
        }
        content.addView(brightnessButton)
        groupHeader("操作 · 挖掘")
        val digSpeedButton = menuButton(
            "挖掘速度（创造）：" +
                Perf.DIG_SPEED_LABELS[state.digSpeedIndex]
        )
        digSpeedButton.layoutParams =
            LinearLayout.LayoutParams(-1, dp(52)).apply {
                topMargin = dp(10)
            }
        digSpeedButton.setOnClickListener {
            state.digSpeedIndex =
                Perf.nextDigSpeedIndex(state.digSpeedIndex)
            digSpeedButton.text = "挖掘速度（创造）：" +
                Perf.DIG_SPEED_LABELS[state.digSpeedIndex]
            persistSettings()
            SoundFx.playClick()
        }
        content.addView(digSpeedButton)
        groupHeader("游戏")
        val fpsNote = TextView(this)
        fpsNote.text = ""
        fpsNote.textSize = fs(14f)
        fpsNote.setTextColor(0xFFBFE3F2.toInt())
        fpsNote.layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
        }
        content.addView(fpsNote)
        val muteSwitch = Switch(this)
        pixelizeSwitch(muteSwitch)
        muteSwitch.text = "静音"
        muteSwitch.textSize = fs(17f)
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
        val musicSwitch = Switch(this)
        pixelizeSwitch(musicSwitch)
        musicSwitch.text = "背景音乐"
        musicSwitch.textSize = fs(17f)
        musicSwitch.setTextColor(Color.WHITE)
        musicSwitch.isChecked = settingMusic
        musicSwitch.setOnCheckedChangeListener { _, checked ->
            settingMusic = checked
            applyVolume()
            persistSettings()
        }
        musicSwitch.layoutParams =
            LinearLayout.LayoutParams(-1, dp(52))
        content.addView(musicSwitch)
        val ambienceSwitch = Switch(this)
        pixelizeSwitch(ambienceSwitch)
        ambienceSwitch.text = "环境声"
        ambienceSwitch.textSize = fs(17f)
        ambienceSwitch.setTextColor(Color.WHITE)
        ambienceSwitch.isChecked = settingAmbience
        ambienceSwitch.setOnCheckedChangeListener { _, checked ->
            settingAmbience = checked
            applyVolume()
            persistSettings()
        }
        ambienceSwitch.layoutParams =
            LinearLayout.LayoutParams(-1, dp(52))
        content.addView(ambienceSwitch)
        val fpsSwitch = Switch(this)
        pixelizeSwitch(fpsSwitch)
        fpsSwitch.text = "显示帧率"
        fpsSwitch.textSize = fs(17f)
        fpsSwitch.setTextColor(Color.WHITE)
        fpsSwitch.isChecked = state.showFps
        fpsSwitch.setOnCheckedChangeListener { _, checked ->
            state.showFps = checked
            persistSettings()
        }
        fpsSwitch.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
        content.addView(fpsSwitch)
        val minimapSwitch = Switch(this)
        pixelizeSwitch(minimapSwitch)
        minimapSwitch.text = "小地图"
        minimapSwitch.textSize = fs(17f)
        minimapSwitch.setTextColor(Color.WHITE)
        minimapSwitch.isChecked = state.showMinimap
        minimapSwitch.setOnCheckedChangeListener { _, checked ->
            state.showMinimap = checked
            persistSettings()
        }
        minimapSwitch.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
        content.addView(minimapSwitch)
        val regionSwitch = Switch(this)
        pixelizeSwitch(regionSwitch)
        regionSwitch.text = "区域名称"
        regionSwitch.textSize = fs(17f)
        regionSwitch.setTextColor(Color.WHITE)
        regionSwitch.isChecked = state.showRegionLabel
        regionSwitch.setOnCheckedChangeListener { _, checked ->
            state.showRegionLabel = checked
            persistSettings()
        }
        regionSwitch.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
        content.addView(regionSwitch)
        val weatherSwitch = Switch(this)
        pixelizeSwitch(weatherSwitch)
        weatherSwitch.text = "天气"
        weatherSwitch.textSize = fs(17f)
        weatherSwitch.setTextColor(Color.WHITE)
        weatherSwitch.isChecked = state.weatherEnabled
        weatherSwitch.setOnCheckedChangeListener { _, checked ->
            state.weatherEnabled = checked
            if (!checked) SoundFx.setRain(0f)
            persistSettings()
        }
        weatherSwitch.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
        content.addView(weatherSwitch)
        val exaggeratedSwitch = Switch(this)
        pixelizeSwitch(exaggeratedSwitch)
        exaggeratedSwitch.text = "夸张的地形生成器"
        exaggeratedSwitch.textSize = fs(17f)
        exaggeratedSwitch.setTextColor(Color.WHITE)
        exaggeratedSwitch.isChecked = settingExaggerated
        exaggeratedSwitch.setOnCheckedChangeListener { _, checked ->
            settingExaggerated = checked
            persistSettings()
        }
        exaggeratedSwitch.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
        content.addView(exaggeratedSwitch)
        val styleSwitch = Switch(this)
        pixelizeSwitch(styleSwitch)
        styleSwitch.text = "写实风贴图"
        styleSwitch.textSize = fs(17f)
        styleSwitch.setTextColor(Color.WHITE)
        styleSwitch.isChecked = settingStyle == 1
        styleSwitch.setOnCheckedChangeListener { _, checked ->
            settingStyle = if (checked) 1 else 0
            Textures.setStyle(settingStyle)
            clearIconCache()
            rebuildHotbar()
            persistSettings()
        }
        styleSwitch.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
        content.addView(styleSwitch)
        val nativeSwitch = Switch(this)
        pixelizeSwitch(nativeSwitch)
        nativeSwitch.text = "快速生成地形"
        nativeSwitch.textSize = fs(17f)
        nativeSwitch.setTextColor(Color.WHITE)
        nativeSwitch.isChecked = state.nativeMeshing
        nativeSwitch.setOnCheckedChangeListener { _, checked ->
            state.nativeMeshing = checked
            if (checked) ChunkMesher.resetNativeFailure()
            persistSettings()
        }
        nativeSwitch.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
        content.addView(nativeSwitch)
        val simplifySwitch = Switch(this)
        pixelizeSwitch(simplifySwitch)
        simplifySwitch.text = "远处地形省电简化"
        simplifySwitch.textSize = fs(17f)
        simplifySwitch.setTextColor(Color.WHITE)
        simplifySwitch.isChecked = state.autoSimplify
        simplifySwitch.setOnCheckedChangeListener { _, checked ->
            state.autoSimplify = checked
            persistSettings()
        }
        simplifySwitch.layoutParams =
            LinearLayout.LayoutParams(-1, dp(60))
        content.addView(simplifySwitch)
        val layoutButton = menuButton("按钮布局")
        layoutButton.layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(10)
        }
        layoutButton.setOnClickListener { openLayoutEditor() }
        content.addView(layoutButton)
        groupHeader("日志")
        val logButton = menuButton("日志设置")
        logButton.layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(10)
        }
        logButton.setOnClickListener { showLogSettingsDialog() }
        content.addView(logButton)

        // Settings search (v6.7.0): filter rows by title
        // or group; clearing restores everything.
        val settingSearch = EditText(this)
        pixelizeInput(settingSearch)
        settingSearch.hint = "搜索设置"
        settingSearch.textSize = fs(16f)
        settingSearch.setTextColor(Color.WHITE)
        settingSearch.setHintTextColor(0x99FFFFFF.toInt())
        settingSearch.background =
            rounded(0xCC16262E.toInt(), 10, 0x44FFFFFF, 1)
        settingSearch.setPadding(dp(14), dp(8), dp(14), dp(8))
        settingSearch.isSingleLine = true
        settingSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                c: CharSequence?, a: Int, b: Int, d: Int
            ) = Unit
            override fun onTextChanged(
                c: CharSequence?, a: Int, b: Int, d: Int
            ) {
                val q = c?.toString() ?: ""
                var group = ""
                var lastVisible = true
                for (i in 0 until content.childCount) {
                    val child = content.getChildAt(i)
                    val tag = child.tag as? String
                    if (tag != null &&
                        tag.startsWith("settingGroup:")
                    ) {
                        group = tag.removePrefix("settingGroup:")
                        // Header shows when the group itself
                        // matches or any row below does; the
                        // simple rule: show on empty query or
                        // group match, rows decide the rest.
                        child.visibility = if (
                            UiLogic.settingVisible(q, group, group)
                        ) View.VISIBLE else View.GONE
                        lastVisible = child.visibility == View.VISIBLE
                    } else if (child is TextView) {
                        val vis = UiLogic.settingVisible(
                            q, group, child.text.toString()
                        )
                        child.visibility =
                            if (vis) View.VISIBLE else View.GONE
                        lastVisible = vis
                    } else {
                        child.visibility =
                            if (lastVisible) View.VISIBLE
                            else View.GONE
                    }
                }
            }
            override fun afterTextChanged(e: Editable?) = Unit
        })
        panel.addView(
            settingSearch,
            LinearLayout.LayoutParams(-1, dp(48)).apply {
                topMargin = dp(8)
                bottomMargin = dp(4)
            }
        )

        val scrollContent = ScrollView(this)
        scrollContent.isFillViewport = false
        scrollContent.addView(content)
        // v3.8.0: one scrolling region sized to the screen
        // (was fixed 520x360 inside a second outer scroller:
        // the two fought and the bottom was clipped on
        // short landscape screens).
        val dm = resources.displayMetrics
        val panelW = minOf(dp(560), dm.widthPixels - dp(28))
        val contentH = (dm.heightPixels - dp(190))
            .coerceIn(dp(180), dp(520))
        val contentLp = LinearLayout.LayoutParams(panelW, contentH)
        panel.addView(scrollContent, contentLp)

        val close = menuButton("关闭", primary = true)
        close.setOnClickListener { closeSettings() }
        val closeLp = LinearLayout.LayoutParams(dp(300), dp(54))
        closeLp.topMargin = dp(14)
        closeLp.gravity = Gravity.CENTER_HORIZONTAL
        close.layoutParams = closeLp
        panel.addView(close)

        val lp = FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)
        lp.leftMargin = dp(14)
        lp.rightMargin = dp(14)
        lp.topMargin = dp(10)
        lp.bottomMargin = dp(10)
        overlay.addView(panel, lp)
        return overlay
    }

    /** Fallback log submenu (v1.73.0): same switches as native. */
    private fun showLogSettingsDialog() {
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(20), dp(8), dp(20), dp(8))
        fun logSwitch(
            label: String, checked: Boolean,
            onChange: (Boolean) -> Unit
        ) {
            val sw = Switch(this)
        pixelizeSwitch(sw)
            sw.text = label
            sw.textSize = fs(16f)
            sw.isChecked = checked
            sw.setOnCheckedChangeListener { _, value ->
                onChange(value)
                persistSettings()
            }
            sw.layoutParams = LinearLayout.LayoutParams(-1, dp(60))
            content.addView(sw)
        }
        logSwitch("开启日志", DiagLog.enabled) {
            DiagLog.enabled = it
        }
        logSwitch("闪退自动复制日志到剪贴板", DiagLog.crashAutoCopy) {
            DiagLog.crashAutoCopy = it
        }
        logSwitch(
            "日志捕捉（游戏内每 5 秒复制到剪贴板）",
            DiagLog.capture
        ) {
            DiagLog.capture = it
            logCaptureLastMs = -1L
        }
        logSwitch("详细日志（可能影响帧率）", DiagLog.detailed) {
            DiagLog.detailed = it
            if (it) {
                showPickupToast("详细日志已开，可能影响帧率")
            }
        }
        fun logButton(label: String, action: () -> Unit) {
            val b = menuButton(label)
            b.layoutParams = LinearLayout.LayoutParams(-1, dp(52))
                .apply { topMargin = dp(8) }
            b.setOnClickListener { action() }
            content.addView(b)
        }
        logButton("查看渲染诊断日志") { showDiagLogDialog() }
        logButton("查看崩溃日志") { showCrashLogDialog() }
        logButton("复制日志") {
            if (copyToClipboard(combinedLogText())) {
                showPickupToast("日志已复制，可粘贴发送")
            }
        }
        logButton("分享日志") { shareLog() }
        val scroll = ScrollView(this)
        scroll.addView(content)
        AlertDialog.Builder(this)
            .setTitle("日志")
            .setView(scroll)
            .setPositiveButton("关闭", null)
            .showPixel()
    }

    private fun openSettings() {
        settingsPage = 0
        if (state.playing) state.frozen = true
        settingsReturnToPause = state.panelKind == NativeUi.PANEL_PAUSE ||
            pauseOverlay.visibility == View.VISIBLE
        if (openNativePanel(NativeUi.PANEL_SETTINGS)) return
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
        panel.background = rounded(0xF01C2B22.toInt(), 24, 0x44FFFFFF, 1)
        val title = TextView(this)
        title.text = "存档列表"
        title.textSize = fs(28f)
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        panel.addView(title)

        saveTotalText = TextView(this)
        saveTotalText.textSize = fs(15f)
        saveTotalText.setTextColor(0xFFBFE3F2.toInt())
        saveTotalText.gravity = Gravity.CENTER
        panel.addView(saveTotalText)

        val tabRow = LinearLayout(this)
        tabRow.orientation = LinearLayout.HORIZONTAL
        tabRow.gravity = Gravity.CENTER
        savesTabMain = menuButton("图寻世界", primary = true)
        savesTabTemplate = menuButton("模板库")
        fun paintTabs() {
            savesTabMain.alpha = if (savesTemplateTab) 0.55f else 1f
            savesTabTemplate.alpha = if (savesTemplateTab) 1f else 0.55f
        }
        savesTabMain.setOnClickListener {
            savesTemplateTab = false; paintTabs(); applySaveFilter()
        }
        savesTabTemplate.setOnClickListener {
            savesTemplateTab = true; paintTabs(); applySaveFilter()
        }
        paintTabs()
        tabRow.addView(
            savesTabMain,
            LinearLayout.LayoutParams(dp(260), dp(54)).apply {
                topMargin = dp(12)
            }
        )
        tabRow.addView(
            savesTabTemplate,
            LinearLayout.LayoutParams(dp(260), dp(54)).apply {
                topMargin = dp(12); leftMargin = dp(14)
            }
        )
        panel.addView(tabRow)

        saveSearch = EditText(this)
        pixelizeInput(saveSearch)
        saveSearch.hint = "搜索存档"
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
            showSaveDetail(entry) {
                savesOverlay.visibility = View.GONE
                menuOverlay.visibility = View.GONE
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
                    .showPixel()
            } else {
                savesOverlay.visibility = View.GONE
                showNewGameDialog()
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
                    setTextColor(Color.WHITE)
                    stateListAnimator = null
                    background = pixelState(
                        0xCC1E3A4A.toInt(), 0xCC142A38.toInt()
                    )
                }, LinearLayout.LayoutParams(dp(96), dp(52)))
                addView(Button(this@MainActivity).apply {
                    text = "删除"
                    tag = "delete"
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    stateListAnimator = null
                    background = pixelState(
                        0xCC8A3324.toInt(), 0xCC6E281C.toInt()
                    )
                }, LinearLayout.LayoutParams(dp(96), dp(52)).apply { leftMargin = dp(8) })
            }
            val entry = filteredSaves[position]
            // Current save row green face (v6.99.0).
            row.background = rounded(
                if (entry.id == currentSaveId) {
                    0xCC2E5A3E.toInt()
                } else {
                    0x33FFFFFF
                }, 0
            )
            val texts = row.findViewWithTag<LinearLayout>("texts")
            val nameView = texts.findViewWithTag<TextView>("name")
            nameView.text = entry.name +
                if (entry.id == currentSaveId) "（当前）" else ""
            nameView.textSize = fs(19f)
            nameView.setTextColor(Color.WHITE)
            nameView.typeface = android.graphics.Typeface.DEFAULT_BOLD
            val detailView = texts.findViewWithTag<TextView>("detail")
            val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
                .format(Date(entry.updatedAt))
            detailView.text = date
            detailView.textSize = fs(14f)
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
        val tabbed = TemplateLibrary.tabSaves(
            saveEntries, savesTemplateTab
        )
        filteredSaves = if (query.isEmpty()) tabbed
        else tabbed.filter { it.name.contains(query, ignoreCase = true) }
        saveAdapter.notifyDataSetChanged()
        val total = saveStore.totalSize(saveEntries)
        saveTotalText.text = ""
        if (state.panelKind == NativeUi.PANEL_SAVES) {
            savesWindowStart = PanelLogic.windowStart(
                filteredSaves.size,
                savesWindowStart.coerceAtMost(maxOf(0, filteredSaves.size - 1))
            )
            queueNativePanel(NativeUi.PANEL_SAVES)
        }
    }

    /**
     * Save detail confirm (v6.118.0): the list shows
     * name + date only; seed / exaggerated / depth /
     * size live here, entering needs a confirm tap.
     */
    private fun showSaveDetail(
        entry: SaveEntry, onEnter: () -> Unit
    ) {
        val date = SimpleDateFormat(
            "yyyy-MM-dd HH:mm", Locale.CHINA
        ).format(Date(entry.updatedAt))
        val detail = "种子 " + entry.seed +
            (if (entry.exaggerated) {
                "\n夸张地形 ×" +
                    TerrainScale.label(entry.exaggeratedLevel)
            } else {
                ""
            }) +
            "\n地下深 " + entry.undergroundDepth + " 格" +
            "\n大小 " + SaveStore.formatSize(entry.sizeBytes) +
            "\n上次游玩 " + date
        AlertDialog.Builder(this)
            .setTitle(entry.name)
            .setMessage(detail)
            .setPositiveButton("进入") { _, _ ->
                if (loadSave(entry)) {
                    onEnter()
                    startPlaying()
                }
            }
            .setNegativeButton("取消", null)
            .showPixel()
    }

    private fun renameSaveDialog(entry: SaveEntry) {
        val input = EditText(this)
        pixelizeInput(input)
        input.setText(entry.name)
        input.setSelection(entry.name.length)
        AlertDialog.Builder(this)
            .setTitle("给存档改名")
            .setView(input)
            .setPositiveButton("保存") { _, _ ->
                val newName = SaveStore.sanitizeName(input.text.toString())
                saveWriter.flush()
                if (saveStore.rename(entry.id, newName)) {
                    if (entry.id == currentSaveId) currentSaveName = newName
                    refreshSaveEntries()
                }
            }
            .setNegativeButton("取消", null)
            .showPixel()
    }

    private fun deleteSaveDialog(entry: SaveEntry) {
        AlertDialog.Builder(this)
            .setTitle("删除存档？")
            .setMessage(
                "「${entry.name}」占 " + SaveStore.formatSize(entry.sizeBytes) +
                    "，删掉就找不回来了。确定删除吗？"
            )
            .setPositiveButton("确定删除") { _, _ ->
                saveWriter.flush()
                if (saveStore.delete(entry.id)) {
                    if (entry.id == currentSaveId) currentSaveId = null
                    refreshSaveEntries()
                }
            }
            .setNegativeButton("取消", null)
            .showPixel()
    }


    // ---- template library (v6.10.0) -------------------------
    // Modern full-screen page, new layout: gradient-dark
    // backdrop, big title, filter chips (continent /
    // region / city), long capsule cards, detail page
    // with preview + scale slider, template saves below.
    private var templateFilter = "全部"
    private var templateQuery = ""
    private lateinit var templateCards: LinearLayout
    private lateinit var templateSavesBox: LinearLayout

    private fun openTemplateLibrary() {
        refreshSaveEntries()
        refreshTemplateLibrary()
        templateOverlay.visibility = View.VISIBLE
        templateOverlay.alpha = 0f
        templateOverlay.translationY = dp(24).toFloat()
        templateOverlay.animate().alpha(1f).translationY(0f)
            .setDuration(220).start()
    }

    private fun buildTemplateLibrary(): FrameLayout {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0xF20B1620.toInt())
        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(dp(28), dp(22), dp(28), dp(28))
        val title = TextView(this)
        title.text = "模板库"
        title.textSize = fs(34f)
        title.setTextColor(Color.WHITE)
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        column.addView(title)
        val sub = TextView(this)
        sub.text = ""
        sub.textSize = fs(15f)
        sub.setTextColor(0xFF9FC6D8.toInt())
        column.addView(sub)
        // Search box (v6.16.0): instant filter, stacked
        // on the chips; typing never rebuilds the page.
        val search = EditText(this)
        pixelizeInput(search)
        search.hint = "搜索想要的地区"
        search.setText(templateQuery)
        search.setSelection(templateQuery.length)
        search.textSize = fs(16f)
        search.setTextColor(Color.WHITE)
        search.setHintTextColor(0xFF7FA8BC.toInt())
        search.background = rounded(0xFF16303F.toInt(), 999)
        search.setPadding(dp(22), dp(14), dp(22), dp(14))
        search.addTextChangedListener(
            object : android.text.TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?, a: Int, b: Int, c: Int
                ) {}
                override fun onTextChanged(
                    s: CharSequence?, a: Int, b: Int, c: Int
                ) {
                    templateQuery = s?.toString() ?: ""
                    refreshTemplateLibrary()
                }
                override fun afterTextChanged(
                    s: android.text.Editable?
                ) {}
            }
        )
        column.addView(
            search,
            LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(16)
            }
        )
        // Filter chips, horizontally scrollable.
        val chipScroll = android.widget.HorizontalScrollView(this)
        chipScroll.isHorizontalScrollBarEnabled = false
        val chipRow = LinearLayout(this)
        chipRow.orientation = LinearLayout.HORIZONTAL
        for (chip in TemplateLibrary.filters()) {
            val b = Button(this)
            b.text = chip
            b.isAllCaps = false
            b.textSize = fs(15f)
            b.setTextColor(Color.WHITE)
            // Pixel chip with pressed state (v6.113.0).
            b.stateListAnimator = null
            b.background = if (chip == templateFilter) {
                pixelState(
                    0xFF2E7DA8.toInt(), 0xFF1E5A7A.toInt()
                )
            } else {
                pixelState(0x33FFFFFF, 0x55FFFFFF)
            }
            b.setOnClickListener {
                templateFilter = chip
                SoundFx.playClick()
                rebuildTemplateOverlay()
            }
            chipRow.addView(
                b, LinearLayout.LayoutParams(-2, dp(48)).apply {
                    rightMargin = dp(10); topMargin = dp(14)
                }
            )
        }
        chipScroll.addView(chipRow)
        column.addView(chipScroll)
        templateCards = LinearLayout(this)
        templateCards.orientation = LinearLayout.VERTICAL
        column.addView(templateCards)
        val savesTitle = TextView(this)
        savesTitle.text = "我的模板存档"
        savesTitle.textSize = fs(20f)
        savesTitle.setTextColor(Color.WHITE)
        savesTitle.typeface = android.graphics.Typeface.DEFAULT_BOLD
        savesTitle.setPadding(0, dp(20), 0, dp(8))
        column.addView(savesTitle)
        templateSavesBox = LinearLayout(this)
        templateSavesBox.orientation = LinearLayout.VERTICAL
        column.addView(templateSavesBox)
        val close = menuButton("返回")
        close.setOnClickListener {
            templateOverlay.visibility = View.GONE
        }
        column.addView(
            close, LinearLayout.LayoutParams(dp(220), dp(54)).apply {
                topMargin = dp(18)
            }
        )
        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = true
        scroll.isScrollbarFadingEnabled = false
        scroll.addView(column)
        overlay.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        return overlay
    }

    private fun rebuildTemplateOverlay() {
        val parent = templateOverlay.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(templateOverlay)
        parent.removeView(templateOverlay)
        templateOverlay = buildTemplateLibrary()
        parent.addView(
            templateOverlay, index,
            FrameLayout.LayoutParams(-1, -1)
        )
        refreshTemplateLibrary()
    }

    private fun refreshTemplateLibrary() {
        if (!::templateCards.isInitialized) return
        templateCards.removeAllViews()
        val entries = TemplateLibrary.search(
            templateQuery, templateFilter
        )
        if (entries.isEmpty()) {
            val empty = TextView(this)
            empty.text = "没有模板"
            empty.textSize = fs(15f)
            empty.setTextColor(0xFF9FC6D8.toInt())
            empty.setPadding(0, dp(18), 0, dp(6))
            templateCards.addView(empty)
        }
        for (entry in entries) {
            val card = LinearLayout(this)
            card.orientation = LinearLayout.HORIZONTAL
            card.gravity = Gravity.CENTER_VERTICAL
            card.setPadding(dp(22), dp(18), dp(22), dp(18))
            card.background = rounded(0xFF16303F.toInt(), 0)
            // Gold pixel accent strip (v6.99.0).
            val accent = View(this)
            accent.background = rounded(0xFFE3B84A.toInt(), 0)
            card.addView(
                accent,
                LinearLayout.LayoutParams(dp(10), dp(64)).apply {
                    rightMargin = dp(16)
                }
            )
            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            val name = TextView(this)
            name.text = entry.name
            name.textSize = fs(24f)
            name.setTextColor(Color.WHITE)
            name.typeface = android.graphics.Typeface.DEFAULT_BOLD
            texts.addView(name)
            val meta = TextView(this)
            meta.text = entry.continent
            meta.textSize = fs(14f)
            meta.setTextColor(0xFFBFE3F2.toInt())
            texts.addView(meta)
            card.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            val arrow = TextView(this)
            arrow.text = "›"
            arrow.textSize = fs(34f)
            arrow.gravity = Gravity.CENTER
            arrow.setTextColor(0xFFFFD98A.toInt())
            arrow.background = rounded(0xCC0A1620.toInt(), 0)
            card.addView(
                arrow, LinearLayout.LayoutParams(dp(48), dp(64))
            )
            card.isClickable = true
            card.setOnClickListener {
                SoundFx.playClick()
                // Synchronous open: animation end-actions can
                // be dropped when the overlay is rebuilt,
                // which read as "tap does nothing" (earth
                // entry, 2026-12-21). Never gate navigation
                // on an animation callback.
                try {
                    showTemplateDetail(entry)
                } catch (e: Throwable) {
                    showPickupToast(
                        "打开失败：" + (e.message ?: "未知错误")
                    )
                }
            }
            templateCards.addView(
                card, LinearLayout.LayoutParams(-1, -2).apply {
                    topMargin = dp(14)
                }
            )
        }
        if (!::templateSavesBox.isInitialized) return
        templateSavesBox.removeAllViews()
        val mine = TemplateLibrary.tabSaves(saveEntries, true)
        if (mine.isEmpty()) {
            val empty = TextView(this)
            empty.text = "还没有模板存档"
            empty.textSize = fs(14f)
            empty.setTextColor(0xFF9FC6D8.toInt())
            templateSavesBox.addView(empty)
        }
        for (entry in mine) {
            val row = Button(this)
            row.text = entry.name
            row.isAllCaps = false
            row.textSize = fs(16f)
            row.setTextColor(Color.WHITE)
            row.stateListAnimator = null
            row.background = pixelState(
                0xFF1D4257.toInt(), 0xFF16303F.toInt()
            )
            row.setOnClickListener {
                showSaveDetail(entry) {
                    templateOverlay.visibility = View.GONE
                    menuOverlay.visibility = View.GONE
                }
            }
            templateSavesBox.addView(
                row, LinearLayout.LayoutParams(-1, dp(56)).apply {
                    topMargin = dp(10)
                }
            )
        }
    }

    private fun showTemplateDetail(
        entry: TemplateLibrary.Entry
    ) {
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(dp(24), dp(8), dp(24), dp(4))
        val preview = android.widget.ImageView(this)
        preview.adjustViewBounds = true
        try {
            assets.open(entry.previewAsset).use {
                preview.setImageBitmap(
                    android.graphics.BitmapFactory.decodeStream(it)
                )
            }
        } catch (e: Throwable) {
            // Preview is decoration; creation still works.
        }
        if (entry.id == Earth1to1.TEMPLATE_ID) {
            val bmp = try {
                assets.open(entry.previewAsset).use {
                    android.graphics.BitmapFactory
                        .decodeStream(it)
                }
            } catch (e: Throwable) {
                null
            }
            if (bmp != null) {
                val globe = EarthGlobeView(this, bmp)
                val pickLabel = TextView(this)
                pickLabel.textSize = fs(15f)
                pickLabel.text =
                    "拖动旋转地球，点选出生点（默认梅州）"
                globe.onPick = { lon, lat ->
                    pickLabel.text = "出生点 经度" +
                        String.format("%.2f", lon) +
                        " 纬度" + String.format("%.2f", lat)
                }
                layout.addView(
                    globe,
                    LinearLayout.LayoutParams(-1, dp(340))
                )
                layout.addView(pickLabel)
            } else {
                layout.addView(
                    preview,
                    LinearLayout.LayoutParams(-1, dp(220))
                )
            }
        } else {
            layout.addView(
                preview,
                LinearLayout.LayoutParams(-1, dp(220))
            )
        }
        val tags = TextView(this)
        tags.text = entry.continent +
            if (entry.attribution.isNotEmpty()) {
                "\n" + entry.attribution
            } else {
                ""
            }
        tags.textSize = fs(15f)
        layout.addView(tags)
        val nameInput = EditText(this)
        nameInput.hint = "世界名字"
        nameInput.setText(entry.name + "之旅")
        pixelizeInput(nameInput)
        layout.addView(nameInput)
        val modeGroup = android.widget.RadioGroup(this)
        modeGroup.orientation = LinearLayout.HORIZONTAL
        val survivalRadio = android.widget.RadioButton(this)
        survivalRadio.text = "生存"
        survivalRadio.buttonDrawable = pixelCheckDrawable()
        survivalRadio.id = View.generateViewId()
        val creativeRadio = android.widget.RadioButton(this)
        creativeRadio.text = "创造"
        creativeRadio.buttonDrawable = pixelCheckDrawable()
        creativeRadio.id = View.generateViewId()
        modeGroup.addView(survivalRadio)
        modeGroup.addView(creativeRadio)
        modeGroup.check(creativeRadio.id)
        layout.addView(modeGroup)
        var scale = 1f
        val scaleLabel = TextView(this)
        scaleLabel.text = TemplateLibrary.scaleLabel(entry, scale)
        scaleLabel.textSize = fs(15f)
        layout.addView(scaleLabel)
        val scaleSeek = GuardedSeekBar(this)
        pixelizeSeek(scaleSeek)
        scaleSeek.max = 100
        scaleSeek.progress = 33
        scaleSeek.layoutParams = LinearLayout.LayoutParams(-1, dp(56))
        scaleSeek.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    bar: SeekBar?, value: Int, fromUser: Boolean
                ) {
                    scale = TemplateLibrary.scaleFromSlider(value)
                    scaleLabel.text =
                        TemplateLibrary.scaleLabel(entry, scale)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            }
        )
        layout.addView(scaleSeek)
        if (entry.id == EarthTemplate.BEIJING5) {
            val packLabel = TextView(this)
            packLabel.textSize = fs(15f)
            val packButton = Button(this)
            // Pixel pack button (v6.115.0).
            packButton.stateListAnimator = null
            packButton.isAllCaps = false
            packButton.setTextColor(Color.WHITE)
            packButton.background = pixelState(
                0xE63E8E41.toInt(), 0xE62E6E31.toInt()
            )
            fun refreshPack() {
                if (footwayPackFile().isFile) {
                    packLabel.text =
                        "步道补充包已下载，进世界自动加载" +
                            "（公园园路/胡同步道）"
                    packButton.visibility = View.GONE
                } else {
                    packLabel.text =
                        "步道补充包：公园园路、胡同步道、" +
                            "校园小径（约 0.5MB，按需下载）"
                    packButton.text = "下载步道包"
                    packButton.visibility = View.VISIBLE
                }
            }
            packButton.setOnClickListener {
                packButton.isEnabled = false
                packLabel.text = "正在下载步道包…"
                downloadFootwayPack { pct ->
                    when {
                        pct < 0 -> {
                            packButton.isEnabled = true
                            packLabel.text =
                                "下载失败，检查网络后重试"
                        }
                        pct >= 100 -> refreshPack()
                        else -> packLabel.text =
                            "正在下载步道包… " + pct + "%"
                    }
                }
            }
            refreshPack()
            layout.addView(packLabel)
            layout.addView(packButton)
        }
        if (entry.id == EarthTemplate.SHANGHAI) {
            val packLabel = TextView(this)
            packLabel.textSize = fs(15f)
            val packButton = Button(this)
            // Pixel pack button (v6.115.0).
            packButton.stateListAnimator = null
            packButton.isAllCaps = false
            packButton.setTextColor(Color.WHITE)
            packButton.background = pixelState(
                0xE63E8E41.toInt(), 0xE62E6E31.toInt()
            )
            fun refreshShanghaiPack() {
                if (shanghaiPackFile().isFile) {
                    packLabel.text =
                        "上海数据包已下载，进世界自动加载" +
                            "（内环建筑/道路/地名）"
                    packButton.visibility = View.GONE
                } else {
                    packLabel.text =
                        "上海数据包：内环建筑、道路、地名" +
                            "（约 1.1MB，按需下载，不占安装包）"
                    packButton.text = "下载上海数据包"
                    packButton.visibility = View.VISIBLE
                }
            }
            packButton.setOnClickListener {
                packButton.isEnabled = false
                packLabel.text = "正在下载上海数据包…"
                downloadShanghaiPack { pct ->
                    when {
                        pct < 0 -> {
                            packButton.isEnabled = true
                            packLabel.text =
                                "下载失败，检查网络后重试"
                        }
                        pct >= 100 -> refreshShanghaiPack()
                        else -> packLabel.text =
                            "正在下载上海数据包… " + pct + "%"
                    }
                }
            }
            refreshShanghaiPack()
            layout.addView(packLabel)
            layout.addView(packButton)
        }
        if (entry.id == Earth1to1.TEMPLATE_ID) {
            loadEarthPlacesPack()
            loadEarthCityPack()
            val infoLabel = TextView(this)
            infoLabel.textSize = fs(15f)
            infoLabel.text =
                "全球地名 " + Earth1to1.packPlaces.size +
                " 个城镇村庄随包（GeoNames）；" +
                "全球主干道路/铁路骨架随包" +
                "（Natural Earth）；去任何城市村镇" +
                "传送落地会自动下载当地真实道路" +
                "建筑（OpenStreetMap，缓存后离线）。" +
                "数据来源：© OpenStreetMap " +
                "contributors (ODbL)、GeoNames " +
                "(CC BY)、Natural Earth（公有领域）"
            layout.addView(infoLabel)
            // Pre-baked real city packs (v6.513.0).
            for (pack in EarthPacks.CITY_PACKS) {
                val cityLabel = TextView(this)
                cityLabel.textSize = fs(15f)
                val cityButton = Button(this)
                cityButton.stateListAnimator = null
                cityButton.isAllCaps = false
                cityButton.setTextColor(Color.WHITE)
                cityButton.background = pixelState(
                    0xE63E8E41.toInt(),
                    0xE62E6E31.toInt()
                )
                fun refreshCityPack() {
                    val d = EarthCity.packs.firstOrNull {
                        it.name == pack.id
                    }
                    if (cityPackFile(pack).isFile &&
                        d != null
                    ) {
                        cityLabel.text = pack.label +
                            "已下载（道路 " +
                            d.roads.size + " 条、建筑 " +
                            d.buildings.size +
                            " 栋，OpenStreetMap 真实形状）"
                        cityButton.visibility = View.GONE
                    } else {
                        cityLabel.text = pack.detail
                        cityButton.text =
                            "下载" + pack.label
                        cityButton.visibility =
                            View.VISIBLE
                    }
                }
                cityButton.setOnClickListener {
                    cityButton.isEnabled = false
                    cityLabel.text =
                        "正在下载" + pack.label + "…"
                    downloadCityPack(pack) { pct ->
                        when {
                            pct < 0 -> {
                                cityButton.isEnabled =
                                    true
                                cityLabel.text =
                                    "下载失败，检查" +
                                    "网络后重试"
                            }
                            pct >= 100 -> {
                                loadEarthCityPack()
                                refreshCityPack()
                            }
                            else -> cityLabel.text =
                                "正在下载" + pack.label +
                                "… " + pct + "%"
                        }
                    }
                }
                refreshCityPack()
                layout.addView(cityLabel)
                layout.addView(cityButton)
            }
        }
        if (entry.id == Earth1to1.TEMPLATE_ID) {
            loadEarthElevPack()
            val elevLabel = TextView(this)
            elevLabel.textSize = fs(15f)
            val elevButton = Button(this)
            elevButton.stateListAnimator = null
            elevButton.isAllCaps = false
            elevButton.setTextColor(Color.WHITE)
            elevButton.background = pixelState(
                0xE63E8E41.toInt(), 0xE62E6E31.toInt()
            )
            fun refreshElevPack() {
                val n = EarthTiles.TilePack.count()
                if (earthElevPackFile().isFile && n > 0) {
                    elevLabel.text = "梅州细高程包已下载" +
                        "（" + n + " 片真实高程瓦片，" +
                        "覆盖梅州周边约78×78公里，" +
                        "约30米级）"
                    elevButton.visibility = View.GONE
                } else {
                    elevLabel.text =
                        EarthPacks.MEIZHOU_ELEV.detail +
                            "，约4.5MB"
                    elevButton.text = "下载梅州细高程包"
                    elevButton.visibility = View.VISIBLE
                }
            }
            elevButton.setOnClickListener {
                elevButton.isEnabled = false
                elevLabel.text = "正在下载梅州细高程包…"
                downloadEarthElevPack { pct ->
                    when {
                        pct < 0 -> {
                            elevButton.isEnabled = true
                            elevLabel.text =
                                "下载失败，检查网络后重试"
                        }
                        pct >= 100 -> {
                            loadEarthElevPack()
                            refreshElevPack()
                        }
                        else -> elevLabel.text =
                            "正在下载梅州细高程包… " +
                                pct + "%"
                    }
                }
            }
            refreshElevPack()
            layout.addView(elevLabel)
            layout.addView(elevButton)
        }
        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = true
        scroll.isScrollbarFadingEnabled = false
        scroll.addView(layout)
        AlertDialog.Builder(this)
            .setTitle(entry.name)
            .setView(scroll)
            .setPositiveButton("创建并进入") { _, _ ->
                if (false) {
                } else if (entry.id == EarthTemplate.SHANGHAI &&
                    !shanghaiPackFile().isFile
                ) {
                    showPickupToast(
                        "先下载上海数据包，再创建上海世界"
                    )
                } else {
                    ensureEarthLoaded(entry.id)
                    templateOverlay.visibility = View.GONE
                    newGame(
                        nameInput.text.toString(), "",
                        exaggerated = false,
                        creative = creativeRadio.isChecked,
                        earthTemplate = entry.id,
                        earthScale = scale
                    )
                }
            }
            .setNegativeButton("返回", null)
            .showPixel()
    }

    private fun openSaves() {
        refreshSaveEntries()
        savesWindowStart = 0
        // Dual-tab saves (v6.10.0) are Kotlin-drawn.
        savesOverlay.visibility = View.VISIBLE
        savesOverlay.alpha = 0f
        savesOverlay.animate().alpha(1f).setDuration(160).start()
    }

    private fun closeSaves() {
        savesOverlay.visibility = View.GONE
    }

    // ---- native (C++) panels ------------------------------------------------
    // Settings / save list / inventory / crafting / pause are drawn and
    // hit-tested in C++ when the native UI is ready; the Kotlin overlays
    // above remain as the fallback. Only the save search box and the
    // rename/delete dialogs stay Kotlin (text input / confirmation).

    private fun buildPanelLayer(): FrameLayout {
        val layer = FrameLayout(this)
        val touch = View(this)
        touch.setOnTouchListener { _, event ->
            val action = when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> 0
                MotionEvent.ACTION_MOVE -> 1
                MotionEvent.ACTION_UP -> 2
                MotionEvent.ACTION_CANCEL -> 3
                else -> -1
            }
            when (action) {
                0 -> {
                    panelTouchDown = true
                    panelTouchStartX = event.x
                    panelTouchStartY = event.y
                }
                1 -> {
                    if (kotlin.math.abs(event.x - panelTouchStartX) >
                        dp(24) ||
                        kotlin.math.abs(event.y - panelTouchStartY) >
                        dp(24)
                    ) {
                        panelTouchDown = false
                    }
                }
                2, 3 -> panelTouchDown = false
            }
            if (action >= 0 && state.panelKind != 0) {
                try {
                    val code = NativeUi.nativePanelTouch(action, event.x, event.y)
                    if (code != 0) onNativePanelEvent(code)
                } catch (e: Throwable) {
                    // Native panel died: fall back to Kotlin panels.
                    // Capture the kind first: hideNativePanel
                    // clears panelKind, so switching on it after
                    // the hide never matched and no fallback
                    // overlay ever showed (v3.5.0 audit fix).
                    val deadKind = state.panelKind
                    hideNativePanel()
                    when (deadKind) {
                        NativeUi.PANEL_SETTINGS -> settingsOverlay.visibility = View.VISIBLE
                        NativeUi.PANEL_SAVES -> savesOverlay.visibility = View.VISIBLE
                        NativeUi.PANEL_INVENTORY -> inventoryOverlay.visibility = View.VISIBLE
                        NativeUi.PANEL_CRAFT -> craftOverlay.visibility = View.VISIBLE
                        NativeUi.PANEL_PAUSE -> pauseOverlay.visibility = View.VISIBLE
                        NativeUi.PANEL_ENCHANT -> {
                            refreshEnchant()
                            enchantOverlay.visibility = View.VISIBLE
                        }
                        else -> state.frozen = false
                    }
                }
            }
            true
        }
        layer.addView(touch, FrameLayout.LayoutParams(-1, -1))
        panelSearch = EditText(this)
        pixelizeInput(panelSearch)
        panelSearch.hint = "搜索存档"
        panelSearch.setTextColor(Color.WHITE)
        panelSearch.setHintTextColor(0xAAFFFFFF.toInt())
        panelSearch.background = rounded(0xE61E3A4A.toInt(), 14, 0x55FFFFFF, 1)
        panelSearch.setPadding(dp(18), dp(10), dp(18), dp(10))
        panelSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(text: Editable?) {
                if (state.panelKind == NativeUi.PANEL_SAVES) {
                    savesWindowStart = 0
                    val query = text?.toString()?.trim().orEmpty()
                    filteredSaves = if (query.isEmpty()) saveEntries
                    else saveEntries.filter {
                        it.name.contains(query, ignoreCase = true)
                    }
                    queueNativePanel(NativeUi.PANEL_SAVES, restoreScroll = 0f)
                }
            }

            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        })
        val searchLp = FrameLayout.LayoutParams(
            -1, dp(52), Gravity.TOP or Gravity.CENTER_HORIZONTAL
        )
        searchLp.leftMargin = dp(14)
        searchLp.rightMargin = dp(14)
        searchLp.topMargin = dp(6)
        layer.addView(panelSearch, searchLp)
        panelSearch.visibility = View.GONE
        return layer
    }

    private fun openNativePanel(kind: Int): Boolean {
        if (!NativeUi.ready) return false
        state.panelKind = kind
        panelLayer.visibility = View.VISIBLE
        panelSearch.visibility =
            if (kind == NativeUi.PANEL_SAVES) View.VISIBLE else View.GONE
        queueNativePanel(kind)
        return true
    }

    private fun hideNativePanel() {
        state.panelKind = 0
        if (::panelLayer.isInitialized) panelLayer.visibility = View.GONE
        NativeUi.clearPendingPanel()
        if (NativeUi.loaded && ::glView.isInitialized) {
            glView.queueEvent {
                try {
                    NativeUi.nativePanelClose()
                } catch (e: Throwable) {
                    // Closing must never crash.
                }
            }
        }
    }

    private fun closeNativePanel() {
        when (state.panelKind) {
            NativeUi.PANEL_SETTINGS -> {
                persistSettings()
                if (settingsReturnToPause && state.playing) {
                    settingsReturnToPause = false
                    openNativePanel(NativeUi.PANEL_PAUSE)
                } else {
                    hideNativePanel()
                    if (state.playing) state.frozen = false
                }
            }
            NativeUi.PANEL_INVENTORY, NativeUi.PANEL_CRAFT,
            NativeUi.PANEL_ENCHANT -> {
                hideNativePanel()
                state.frozen = false
                updateHotbar()
                saveGame()
            }
            NativeUi.PANEL_PAUSE -> resumeGame()
            else -> hideNativePanel()
        }
    }

    private class DynTexts {
        val texts = ArrayList<String>()
        fun add(text: String): Int {
            texts.add(text)
            return texts.size - 1
        }
    }

    private fun queueNativePanel(kind: Int, restoreScroll: Float = -1f) {
        if (!NativeUi.ready) return
        val dyn = DynTexts()
        val rows = ArrayList<NativeUi.PanelRow>()
        var title = -1
        var subtitle = -1
        var totalRows = 0
        var windowStart = 0
        var footer0 = -1
        var footer1 = -1
        when (kind) {
            NativeUi.PANEL_SETTINGS -> {
                // Two-level grouped settings (v1.25.0): page 0 is
                // the group list, pages 1-4 are picture / controls /
                // sound / game. Footer returns one level.
                title = NativeUi.L_SETTINGS
                footer0 = if (settingsPage == 0) {
                    NativeUi.L_CLOSE
                } else {
                    NativeUi.L_BACK
                }
                subtitle = dyn.add(
                    when (settingsPage) {
                        1 -> "画面 · 上下滑动看更多"
                        2 -> "操作"
                        3 -> "声音"
                        4 -> "游戏"
                        5 -> "日志"
                        else -> "点一组进去调"
                    }
                )
                fun slider(
                    labelText: String, min: Float, max: Float,
                    value: Float, flags: Int,
                    capFraction: Float = -1f
                ) {
                    // capFraction >= 0: grey zone past the cap
                    // (render distance vs view distance, v1.27.0);
                    // flag 32 + dyn2 = cap permille for C++.
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_SLIDER,
                            item = (min * 10).toInt(),
                            count = (max * 10).toInt(),
                            dyn1 = dyn.add(labelText),
                            dyn2 = if (capFraction >= 0f) {
                                (capFraction * 1000f).toInt()
                            } else {
                                -1
                            },
                            value = PanelLogic.valueToSlider(
                                value, min, max
                            ),
                            flags = NativeUi.FLAG_ENABLED or flags or
                                if (capFraction >= 0f) 32 else 0
                        )
                    )
                }
                fun cycle(labelText: String, valueText: String) {
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_CYCLE,
                            dyn1 = dyn.add(labelText),
                            dyn2 = dyn.add(valueText)
                        )
                    )
                }
                fun toggle(labelText: String, on: Boolean) {
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_TOGGLE,
                            dyn1 = dyn.add(labelText),
                            flags = NativeUi.FLAG_ENABLED or
                                if (on) NativeUi.FLAG_ON else 0
                        )
                    )
                }
                fun button(labelText: String, detail: String = "") {
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_BUTTON,
                            dyn1 = dyn.add(labelText),
                            dyn2 = if (detail.isEmpty()) {
                                -1
                            } else {
                                dyn.add(detail)
                            }
                        )
                    )
                }
                when (settingsPage) {
                    1 -> {
                        slider(
                            "能看多远（区块）",
                            ChunkPipeline.MIN_VIEW_CHUNKS.toFloat(),
                            ChunkPipeline.MAX_VIEW_CHUNKS.toFloat(),
                            state.viewChunks.toFloat(), 0
                        )
                        slider(
                            "方块看多远（区块）",
                            RenderDistance.MIN_RENDER_CHUNKS.toFloat(),
                            RenderDistance.MAX_RENDER_CHUNKS.toFloat(),
                            state.renderChunks.toFloat(), 0,
                            capFraction = RenderDistance.capFraction(
                                state.viewChunks
                            )
                        )
                        cycle("帧率上限", Perf.fpsCapLabel(state.fpsCap))
                        cycle(
                            "画面清晰度",
                            Perf.RENDER_SCALE_LABELS[state.renderScaleIndex]
                        )
                        cycle(
                            "边缘平滑（重启生效）",
                            Perf.MSAA_LABELS[settingMsaaIndex]
                        )
                        cycle(
                            "光影效果",
                            Perf.LIGHTING_LABELS[state.lightingIndex]
                        )
                        cycle(
                            "亮度",
                            Perf.BRIGHTNESS_LABELS[state.brightnessIndex]
                        )
                        cycle(
                            "画风",
                            if (settingStyle == 1) "写实风" else "像素风"
                        )
                        toggle("显示帧率", state.showFps)
                        toggle("小地图", state.showMinimap)
                        toggle("区域名称", state.showRegionLabel)
                        toggle("快速生成地形（关掉更慢但更稳）", state.nativeMeshing)
                        toggle("远处地形省电简化", state.autoSimplify)
                        rows.add(
                            NativeUi.PanelRow(
                                type = NativeUi.ROW_TEXT,
                                dyn1 = dyn.add(renderDistanceNote())
                            )
                        )
                    }
                    2 -> {
                        slider("视角灵敏度", 0.4f, 2.2f, state.sensitivity, 16)
                        slider("摇杆大小", 0.7f, 1.4f, state.joyScale, 16)
                        slider(
                            "摇杆透明度", 30f, 100f,
                            state.joyAlpha * 100f, 8
                        )
                        slider(
                            "按钮大小", 70f, 130f,
                            state.buttonScale * 100f, 8
                        )
                        cycle(
                            "挖掘速度（创造）",
                            Perf.DIG_SPEED_LABELS[state.digSpeedIndex]
                        )
                        button("按钮布局")
                    }
                    3 -> {
                        slider("音量", 0f, 100f, settingVolume * 100f, 8)
                        toggle("静音", settingMuted)
                        toggle("背景音乐", settingMusic)
                        toggle("环境声（鸟鸣虫鸣风声浪声）", settingAmbience)
                    }
                    4 -> {
                        toggle("天气（雨雪雷雾）", state.weatherEnabled)
                        toggle(
                            "夸张的地形生成器",
                            settingExaggerated
                        )
                        cycle(
                            "字体大小",
                            Perf.FONT_SCALE_LABELS[state.fontScaleIndex]
                        )
                    }
                    5 -> {
                        toggle("开启日志", DiagLog.enabled)
                        toggle(
                            "闪退自动复制日志到剪贴板",
                            DiagLog.crashAutoCopy
                        )
                        toggle(
                            "日志捕捉（游戏内每 5 秒复制到剪贴板）",
                            DiagLog.capture
                        )
                        toggle(
                            "详细日志（可能影响帧率）",
                            DiagLog.detailed
                        )
                        button(
                            "查看渲染诊断日志（" +
                                DiagLog.lineCount() + " 行）"
                        )
                        button(
                            "查看崩溃日志（" + CrashLog.summary(
                                crashLogFile().let {
                                    if (it.exists()) it.length() else 0L
                                }
                            ) + "）"
                        )
                        button("复制日志")
                        button("分享日志")
                    }
                    else -> {
                        button("画面", "看多远 · 帧率 · 边缘平滑 · 光影 · 亮度")
                        button("操作", "灵敏度 · 摇杆 · 按钮 · 挖掘速度")
                        button("声音", "音量 · 音乐 · 环境声")
                        button("游戏", "天气 · 字体")
                        button("日志", "诊断 · 崩溃 · 捕捉 · 详细")
                    }
                }
                totalRows = rows.size
            }
            NativeUi.PANEL_SAVES -> {
                title = 36 // 存档列表
                footer0 = NativeUi.L_NEW_SAVE
                footer1 = NativeUi.L_CLOSE
                val total = saveStore.totalSize(saveEntries)
                subtitle = -1
                totalRows = filteredSaves.size
                windowStart = savesWindowStart.coerceIn(
                    0, maxOf(0, totalRows - 1)
                )
                val end = min(totalRows, windowStart + PanelLogic.WINDOW_ROWS)
                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
                for (i in windowStart until end) {
                    val entry = filteredSaves[i]
                    val name = entry.name +
                        if (entry.id == currentSaveId) "（当前）" else ""
                    val detail =
                        dateFormat.format(Date(entry.updatedAt))
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_SAVE,
                            dyn1 = dyn.add(name),
                            dyn2 = dyn.add(detail)
                        )
                    )
                }
                if (totalRows == 0) {
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_TEXT,
                            dyn1 = dyn.add("还没有存档")
                        )
                    )
                    totalRows = 1
                }
            }
            NativeUi.PANEL_INVENTORY -> {
                title = NativeUi.L_BAG_FULL
                footer0 = NativeUi.L_CLOSE
                subtitle = -1
                rows.add(
                    NativeUi.PanelRow(
                        type = NativeUi.ROW_BUTTON,
                        dyn1 = dyn.add(modeLabel()),
                        flags = NativeUi.FLAG_ENABLED or NativeUi.FLAG_PRIMARY
                    )
                )
                // Category tabs (v1.17.0): four consecutive texts.
                val tabBase = dyn.add(Items.CATEGORY_NAMES[0])
                dyn.add(Items.CATEGORY_NAMES[1])
                dyn.add(Items.CATEGORY_NAMES[2])
                dyn.add(Items.CATEGORY_NAMES[3])
                rows.add(
                    NativeUi.PanelRow(
                        type = NativeUi.ROW_TABS,
                        item = inventoryCategory,
                        dyn1 = tabBase,
                        flags = NativeUi.FLAG_ENABLED
                    )
                )
                val items = bagItems()
                for (item in items) {
                    val have = bagCellCount(item)
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_ITEM,
                            item = item,
                            count = have,
                            dyn1 = if (Enchants.isVariant(item)) {
                                dyn.add(itemName(item))
                            } else {
                                -1
                            },
                            value = state.durability.fraction(item),
                            flags = NativeUi.FLAG_ENABLED or
                                if (item == bagSel.selected) {
                                    NativeUi.FLAG_ON
                                } else {
                                    0
                                }
                        )
                    )
                }
                rows.add(
                    NativeUi.PanelRow(
                        type = NativeUi.ROW_TEXT,
                        dyn1 = dyn.add(bagInfoText())
                    )
                )
                for ((slot, item) in state.hotbar.withIndex()) {
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_HOTBAR,
                            item = item,
                            // Per-slot name (v1.73.0): always this
                            // slot's item, never a shared label.
                            dyn1 = dyn.add(itemName(item)),
                            count = bagHotbarCount(slot, item),
                            value = state.durability.fraction(item),
                            flags = NativeUi.FLAG_ENABLED or
                                if (slot == state.selected) {
                                    NativeUi.FLAG_ON
                                } else {
                                    0
                                }
                        )
                    )
                }
                totalRows = rows.size
            }
            NativeUi.PANEL_CRAFT -> {
                title = NativeUi.L_CRAFT_FULL
                footer0 = NativeUi.L_CLOSE
                subtitle = -1
                for (recipe in Crafting.RECIPES) {
                    val canCraft = Crafting.canCraft(state.inventory, recipe)
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_RECIPE,
                            item = recipe.result,
                            dyn1 = dyn.add(
                                itemName(recipe.result) +
                                    " ×" + recipe.resultCount
                            ),
                            dyn2 = dyn.add("材料：" + recipe.costText()),
                            flags = if (canCraft) NativeUi.FLAG_ENABLED else 0
                        )
                    )
                }
                totalRows = rows.size
            }
            NativeUi.PANEL_ENCHANT -> {
                title = NativeUi.L_ENCHANT
                footer0 = NativeUi.L_CLOSE
                // Cap rows so dynamic texts stay inside the
                // 128-string atlas (2 texts per row + subtitle).
                // optionsFor orders owned enchanted tools first, so
                // the cap cuts creative unowned kinds (v1.34.0).
                val allOptions = Enchants.optionsFor(state.inventory)
                val options = allOptions.take(60)
                subtitle = dyn.add(
                    enchantSubtitle() + if (allOptions.size > 60) {
                        "（只显示前60行）"
                    } else {
                        ""
                    }
                )
                if (options.isEmpty()) {
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_TEXT,
                            dyn1 = dyn.add(
                                "背包里还没有工具，先合成镐、斧、锄或钓鱼竿"
                            )
                        )
                    )
                }
                for (option in options) {
                    val can = Enchants.canAfford(
                        state.inventory, state.experience, option
                    )
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_RECIPE,
                            item = option.result,
                            dyn1 = dyn.add(enchantRowTitle(option)),
                            dyn2 = dyn.add(enchantRowCost(option)),
                            flags = if (can) {
                                NativeUi.FLAG_ENABLED
                            } else {
                                0
                            }
                        )
                    )
                }
                totalRows = rows.size
            }
            NativeUi.PANEL_PAUSE -> {
                title = NativeUi.L_PAUSED
                val labels = listOf(
                    "继续游戏", "设置", modeLabel(), "回到出生点",
                    "模板库", "局域网联机", "保存并回主菜单"
                )
                for ((index, text) in labels.withIndex()) {
                    rows.add(
                        NativeUi.PanelRow(
                            type = NativeUi.ROW_BUTTON,
                            dyn1 = dyn.add(text),
                            flags = NativeUi.FLAG_ENABLED or
                                if (index == 0) NativeUi.FLAG_PRIMARY else 0
                        )
                    )
                }
                totalRows = rows.size
            }
        }
        NativeUi.queuePanel(
            NativeUi.PanelData(
                kind = kind,
                titleLabel = title,
                subtitleDyn = subtitle,
                totalRows = totalRows,
                windowStart = windowStart,
                footer0 = footer0,
                footer1 = footer1,
                rows = rows,
                dynTexts = dyn.texts,
                restoreScroll = restoreScroll
            )
        )
    }

    private fun panelScroll(): Float {
        return try {
            NativeUi.nativePanelState(panelStateScratch)
            panelStateScratch[0]
        } catch (e: Throwable) {
            0f
        }
    }

    private fun armBagLongPress(row: Int) {
        val items = bagItems()
        val item = items.getOrNull(row - 2) ?: return
        if (item <= 0) return
        val startX = panelTouchStartX
        val startY = panelTouchStartY
        window.decorView.postDelayed({
            if (!panelTouchDown) return@postDelayed
            if (kotlin.math.abs(panelTouchStartX - startX) > dp(24) ||
                kotlin.math.abs(panelTouchStartY - startY) > dp(24)
            ) {
                return@postDelayed
            }
            if (state.panelKind != NativeUi.PANEL_INVENTORY) {
                return@postDelayed
            }
            ignoreNextPanelClick = true
            bagSel.showInfo(item)
            dropBagStack(item)
            queueNativePanel(NativeUi.PANEL_INVENTORY)
        }, 550L)
    }

    private fun onNativePanelEvent(code: Int) {
        val kind = state.panelKind
        when {
            code == 6000 -> {
                // Scrolled: refill the save window near its edges.
                if (kind == NativeUi.PANEL_SAVES) {
                    try {
                        NativeUi.nativePanelState(panelStateScratch)
                        val scroll = panelStateScratch[0]
                        val rowH = panelStateScratch[2]
                        val viewport = panelStateScratch[4]
                        val firstVisible = if (rowH > 0f) {
                            (scroll / rowH).toInt()
                        } else {
                            0
                        }
                        val visible = PanelLogic.visibleRowCount(viewport, rowH)
                        if (PanelLogic.needsRefill(
                                filteredSaves.size, savesWindowStart,
                                firstVisible, visible
                            )
                        ) {
                            savesWindowStart = PanelLogic.windowStart(
                                filteredSaves.size, firstVisible
                            )
                            queueNativePanel(kind, restoreScroll = scroll)
                        }
                    } catch (e: Throwable) {
                        // Refill is best-effort.
                    }
                }
            }
            // Bounds hoist (v6.350.0): direct comparisons.
            (code >= 4000 && code <= 4999) -> applyNativeSlider(code - 4000, persist = false)
            (code >= 5000 && code <= 5999) -> {
                applyNativeSlider(code - 5000, persist = true)
                SoundFx.playClick()
            }
            (code >= 2000 && code <= 2999) -> {
                val entry = filteredSaves.getOrNull(code - 2000) ?: return
                renameSaveDialog(entry)
            }
            (code >= 3000 && code <= 3999) -> {
                val entry = filteredSaves.getOrNull(code - 3000) ?: return
                deleteSaveDialog(entry)
            }
            (code >= 7000 && code <= 7003) -> {
                inventoryCategory = code - 7000
                bagSel.categoryChanged()
                SoundFx.playClick()
                queueNativePanel(kind, restoreScroll = 0f)
            }
            (code >= 8000 && code <= 8999) -> armBagLongPress(code - 8000)
            code == 900 || code == 901 -> onNativePanelFooter(kind, code - 900)
            code >= 1000 -> {
                if (ignoreNextPanelClick) {
                    ignoreNextPanelClick = false
                } else {
                    onNativePanelRow(kind, code - 1000)
                }
            }
        }
    }

    private var renderCapHintAtMs = 0L

    /** Throttled hint when the render slider hits the grey zone. */
    private fun showRenderCapHint() {
        val now = System.currentTimeMillis()
        if (now - renderCapHintAtMs < 1500L) return
        renderCapHintAtMs = now
        SoundFx.playDenied()
        showPickupToast("方块看多远不能超过能看多远，先调高能看多远")
    }

    /**
     * Settings note (v1.80.0 semantics): the render
     * distance is the radius of real blocks; show the
     * setting, the target (always equal) and honest
     * loaded progress instead of any silent shrink.
     */
    private fun renderDistanceNote(): String {
        val base = RenderDistance.effectiveBase(
            state.viewChunks, state.renderChunks
        )
        val loaded = if (::renderer.isInitialized) {
            renderer.detailLoadedNow
        } else {
            0
        }
        val total = if (::renderer.isInitialized) {
            renderer.detailTotalNow
        } else {
            0
        }
        val progress = if (total > 0) {
            "，已加载 $loaded/$total" +
                "（${ChunkPipeline.loadPercent(loaded, total)}%）"
        } else {
            ""
        }
        return "方块看多远 $base 区块内是具体方块" +
            progress +
            "；能看多远 ${state.viewChunks} 内更远处是光滑地平线" +
            "。越大越吃性能越发热"
    }

    private fun applyNativeSlider(row: Int, persist: Boolean) {
        if (state.panelKind != NativeUi.PANEL_SETTINGS) return
        val fraction = try {
            NativeUi.nativePanelState(panelStateScratch)
            panelStateScratch[1]
        } catch (e: Throwable) {
            return
        }
        when (settingsPage to row) {
            1 to 0 -> {
                state.viewChunks = (
                    PanelLogic.sliderToValue(
                        fraction,
                        ChunkPipeline.MIN_VIEW_CHUNKS.toFloat(),
                        ChunkPipeline.MAX_VIEW_CHUNKS.toFloat()
                    ) + 0.5f
                    ).toInt().coerceIn(
                        ChunkPipeline.MIN_VIEW_CHUNKS,
                        ChunkPipeline.MAX_VIEW_CHUNKS
                    )
                // Render distance may not pass the view distance.
                state.renderChunks = RenderDistance.clampRender(
                    state.renderChunks, state.viewChunks
                )
                if (persist) {
                    queueNativePanel(
                        NativeUi.PANEL_SETTINGS,
                        restoreScroll = panelScroll()
                    )
                }
            }
            1 to 1 -> {
                val requested = (
                    PanelLogic.sliderToValue(
                        fraction,
                        RenderDistance.MIN_RENDER_CHUNKS.toFloat(),
                        RenderDistance.MAX_RENDER_CHUNKS.toFloat()
                    ) + 0.5f
                    ).toInt()
                if (RenderDistance.isBlocked(
                        requested, state.viewChunks
                    )
                ) {
                    showRenderCapHint()
                }
                state.renderChunks = RenderDistance.clampRender(
                    requested, state.viewChunks
                )
                if (persist) {
                    queueNativePanel(
                        NativeUi.PANEL_SETTINGS,
                        restoreScroll = panelScroll()
                    )
                }
            }
            2 to 0 -> state.sensitivity =
                PanelLogic.snapStepped(
                    PanelLogic.sliderToValue(fraction, 0.4f, 2.2f),
                    0.4f, 2.2f, 18
                )
            2 to 1 -> state.joyScale =
                PanelLogic.snapStepped(
                    PanelLogic.sliderToValue(fraction, 0.7f, 1.4f),
                    0.7f, 1.4f, 7
                )
            2 to 2 -> state.joyAlpha =
                PanelLogic.sliderToValue(fraction, 0.3f, 1f)
            2 to 3 -> state.buttonScale = HudLayout.clampButtonScale(
                PanelLogic.sliderToValue(fraction, 0.7f, 1.3f)
            )
            3 to 0 -> {
                settingVolume =
                    PanelLogic.sliderToValue(fraction, 0f, 1f)
                applyVolume()
            }
        }
        if (persist) persistSettings()
    }

    private fun onNativePanelFooter(kind: Int, index: Int) {
        SoundFx.playClick()
        if (kind == NativeUi.PANEL_SETTINGS && settingsPage != 0) {
            settingsPage = 0
            queueNativePanel(kind)
            return
        }
        when (kind) {
            NativeUi.PANEL_SAVES -> {
                if (index == 0) {
                    if (saveEntries.size >= SaveStore.MAX_SAVES) {
                        AlertDialog.Builder(this)
                            .setTitle("存档已满")
                            .setMessage(
                                "存档最多 ${SaveStore.MAX_SAVES} 个，" +
                                    "先删掉一些旧存档再新建。"
                            )
                            .setPositiveButton("知道了", null)
                            .showPixel()
                    } else {
                        hideNativePanel()
                        showNewGameDialog()
                    }
                } else {
                    closeNativePanel()
                }
            }
            else -> closeNativePanel()
        }
    }

    private fun onNativePanelRow(kind: Int, row: Int) {
        when (kind) {
            NativeUi.PANEL_PAUSE -> {
                SoundFx.playClick()
                when (row) {
                    0 -> resumeGame()
                    1 -> openSettings()
                    2 -> {
                        toggleMode()
                        queueNativePanel(kind)
                    }
                    3 -> {
                        state.px = state.world.spawnX()
                        state.pz = state.world.spawnZ()
                        state.py = state.world.spawnY()
                        state.vx = 0f; state.vy = 0f; state.vz = 0f
                        saveGame()
                        resumeGame()
                    }
                    4 -> openTemplateLibrary()
                    5 -> showLanDialog()
                    6 -> {
                        saveGame()
                        state.playing = false
                        state.frozen = false
                        hideNativePanel()
                        hudOverlay.visibility = View.GONE
                        showMenu()
                        refreshSaveEntries()
                    }
                }
            }
            NativeUi.PANEL_SETTINGS -> {
                SoundFx.playClick()
                fun refresh() =
                    queueNativePanel(kind, restoreScroll = panelScroll())
                when (settingsPage) {
                    0 -> if ((row >= 0 && row <= 4)) {
                        settingsPage = row + 1
                        queueNativePanel(kind)
                    }
                    1 -> when (row) {
                        2 -> {
                            state.fpsCap = Perf.nextFpsCap(state.fpsCap)
                            persistSettings(); applyDisplayMode(); refresh()
                        }
                        3 -> {
                            state.renderScaleIndex =
                                Perf.nextRenderScaleIndex(
                                    state.renderScaleIndex
                                )
                            persistSettings(); applyRenderScale(); refresh()
                        }
                        4 -> {
                            settingMsaaIndex =
                                Perf.nextMsaaIndex(settingMsaaIndex)
                            persistSettings()
                            showPickupToast("边缘平滑重启游戏后生效，吃性能")
                            refresh()
                        }
                        5 -> {
                            state.lightingIndex =
                                Perf.nextLightingIndex(state.lightingIndex)
                            applyLighting(); persistSettings(); refresh()
                        }
                        6 -> {
                            state.brightnessIndex =
                                Perf.nextBrightnessIndex(
                                    state.brightnessIndex
                                )
                            persistSettings(); refresh()
                        }
                        7 -> {
                            settingStyle = if (settingStyle == 1) 0 else 1
                            Textures.setStyle(settingStyle)
                            clearIconCache()
                            rebuildHotbar(); persistSettings(); refresh()
                        }
                        8 -> {
                            state.showFps = !state.showFps
                            persistSettings(); refresh()
                        }
                        9 -> {
                            state.showMinimap = !state.showMinimap
                            persistSettings(); refresh()
                        }
                        10 -> {
                            state.showRegionLabel =
                                !state.showRegionLabel
                            persistSettings(); refresh()
                        }
                        11 -> {
                            state.nativeMeshing = !state.nativeMeshing
                            if (state.nativeMeshing) {
                                ChunkMesher.resetNativeFailure()
                            }
                            persistSettings(); refresh()
                        }
                        12 -> {
                            state.autoSimplify = !state.autoSimplify
                            persistSettings(); refresh()
                            showPickupToast(
                                if (state.autoSimplify) {
                                    "远处地形省电简化：开，只简化方块范围外的光滑地平线"
                                } else {
                                    "远处地形省电简化：关，光滑地平线更细"
                                }
                            )
                        }
                    }
                    2 -> when (row) {
                        4 -> {
                            state.digSpeedIndex =
                                Perf.nextDigSpeedIndex(state.digSpeedIndex)
                            persistSettings(); refresh()
                        }
                        5 -> openLayoutEditor()
                    }
                    3 -> when (row) {
                        1 -> {
                            settingMuted = !settingMuted
                            applyVolume(); persistSettings(); refresh()
                        }
                        2 -> {
                            settingMusic = !settingMusic
                            applyVolume(); persistSettings(); refresh()
                        }
                        3 -> {
                            settingAmbience = !settingAmbience
                            applyVolume(); persistSettings(); refresh()
                        }
                    }
                    4 -> when (row) {
                        0 -> {
                            state.weatherEnabled = !state.weatherEnabled
                            if (!state.weatherEnabled) {
                                SoundFx.setRain(0f)
                            }
                            persistSettings(); refresh()
                        }
                        1 -> {
                            settingExaggerated = !settingExaggerated
                            persistSettings(); refresh()
                        }
                        2 -> {
                            state.fontScaleIndex =
                                Perf.nextFontScaleIndex(
                                    state.fontScaleIndex
                                )
                            NativeUi.setFontScale(
                                Perf.fontScale(state.fontScaleIndex)
                            )
                            persistSettings()
                            showPickupToast(
                                "字体大小：" +
                                    Perf.FONT_SCALE_LABELS[
                                        state.fontScaleIndex
                                    ] + "（菜单文字重启后全生效）"
                            )
                            refresh()
                        }
                    }
                    5 -> when (row) {
                        0 -> {
                            DiagLog.enabled = !DiagLog.enabled
                            persistSettings(); refresh()
                        }
                        1 -> {
                            DiagLog.crashAutoCopy =
                                !DiagLog.crashAutoCopy
                            persistSettings(); refresh()
                        }
                        2 -> {
                            DiagLog.capture = !DiagLog.capture
                            logCaptureLastMs = -1L
                            persistSettings(); refresh()
                            showPickupToast(
                                if (DiagLog.capture) {
                                    "日志捕捉已开：游戏内每 5 秒" +
                                        "自动复制日志到剪贴板"
                                } else {
                                    "日志捕捉已关"
                                }
                            )
                        }
                        3 -> {
                            DiagLog.detailed = !DiagLog.detailed
                            persistSettings(); refresh()
                            if (DiagLog.detailed) {
                                showPickupToast(
                                    "详细日志已开，可能影响帧率"
                                )
                            }
                        }
                        4 -> showDiagLogDialog()
                        5 -> showCrashLogDialog()
                        6 -> {
                            if (copyToClipboard(combinedLogText())) {
                                showPickupToast(
                                    "日志已复制，可粘贴发送"
                                )
                            } else {
                                showPickupToast("复制失败，可用分享")
                            }
                        }
                        7 -> shareLog()
                    }
                }
            }
            NativeUi.PANEL_INVENTORY -> {
                val items = bagItems()
                when {
                    row == 0 -> {
                        toggleMode()
                        queueNativePanel(kind)
                    }
                    (row >= 2 && row < 2 + items.size) -> {
                        val item = items[row - 2]
                        applyBagHotbar(
                            bagSel.clickStorage(
                                item, state.hotbar
                            )
                        )
                        SoundFx.playClick()
                        queueNativePanel(kind)
                    }
                    row > 2 + items.size -> {
                        val slot = row - (3 + items.size)
                        if (slot >= 0 &&
                            slot < state.hotbar.size) {
                            val wasHeld =
                                bagSel.selected > 0
                            applyBagHotbar(
                                bagSel.clickHotbarCell(
                                    slot, state.hotbar
                                )
                            )
                            if (!wasHeld) {
                                state.selected = slot
                            }
                            SoundFx.playClick()
                            updateHotbar()
                            queueNativePanel(kind)
                        }
                    }
                }
            }
            NativeUi.PANEL_CRAFT -> {
                val recipe = Crafting.RECIPES.getOrNull(row) ?: return
                if (Crafting.craft(state.inventory, recipe)) {
                    SoundFx.playCraft()
                    showPickupToast(
                        "合成 " + itemName(recipe.result) + " ×" + recipe.resultCount
                    )
                    updateHotbar()
                    scheduleSave()
                    queueNativePanel(kind, restoreScroll = panelScroll())
                } else {
                    SoundFx.playDenied()
                    showPickupToast(
                        Crafting.missingText(state.inventory, recipe) ?: "材料不够"
                    )
                }
            }
            NativeUi.PANEL_ENCHANT -> {
                val option = Enchants.optionsFor(state.inventory)
                    .getOrNull(row) ?: return
                if (applyEnchantOption(option)) {
                    queueNativePanel(kind, restoreScroll = panelScroll())
                }
            }
            NativeUi.PANEL_SAVES -> {
                val entry = filteredSaves.getOrNull(row) ?: return
                SoundFx.playClick()
                showSaveDetail(entry) {
                    hideNativePanel()
                    hideMenu()
                }
            }
        }
    }

    // ---- button layout editor (v1.1.0) ------------------------------------

    private var layoutEditorOverlay: FrameLayout? = null
    private var layoutSnapshot: FloatArray? = null

    private fun openLayoutEditor() {
        if (layoutEditorOverlay != null) return
        layoutSnapshot = state.hudLayout.copyOf()
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x99000000.toInt())
        val editor = LayoutEditorView(this, state)
        overlay.addView(editor, FrameLayout.LayoutParams(-1, -1))
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER
        val hint = TextView(this)
        hint.text = ""
        hint.textSize = fs(16f)
        hint.setTextColor(Color.WHITE)
        hint.setShadowLayer(3f, 0f, 1f, Color.BLACK)
        bar.addView(hint)
        fun barButton(text: String, action: () -> Unit): Button {
            val b = menuButton(text)
            b.layoutParams = LinearLayout.LayoutParams(dp(150), dp(52)).apply {
                leftMargin = dp(12)
            }
            b.setOnClickListener { action() }
            return b
        }
        bar.addView(barButton("恢复默认") {
            state.hudLayout = HudLayout.defaultLayout()
            editor.invalidate()
            SoundFx.playClick()
        })
        bar.addView(barButton("取消") {
            layoutSnapshot?.let { state.hudLayout = it }
            closeLayoutEditor()
        })
        bar.addView(barButton("保存") {
            persistSettings()
            SoundFx.playClick()
            showPickupToast("按钮布局已保存")
            closeLayoutEditor()
        })
        val barLp = FrameLayout.LayoutParams(-1, dp(64), Gravity.TOP)
        barLp.topMargin = dp(6)
        overlay.addView(bar, barLp)
        (window.decorView as? FrameLayout)?.addView(
            overlay, FrameLayout.LayoutParams(-1, -1)
        ) ?: run {
            // Fallback: attach to the content root.
            val root = findViewById<FrameLayout>(android.R.id.content)
            root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        }
        layoutEditorOverlay = overlay
        editor.bringToFront()
        bar.bringToFront()
    }

    private fun closeLayoutEditor() {
        layoutEditorOverlay?.let { overlay ->
            (overlay.parent as? android.view.ViewGroup)?.removeView(overlay)
        }
        layoutEditorOverlay = null
        layoutSnapshot = null
        hudView.invalidate()
    }

    companion object {
        private const val DEFAULT_SEED = 20261213L
    }
}

/**
 * Drag placeholders for the custom HUD layout. Offsets are stored in dp
 * relative to default positions and clamped inside the safe area.
 */
class LayoutEditorView(
    context: Context,
    private val state: GameState
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setShadowLayer(3f, 0f, 1f, Color.BLACK)
    }
    private var dragging = -1
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var startDx = 0f
    private var startDy = 0f

    private fun dpF(v: Float): Float = v * resources.displayMetrics.density
    private fun widthDp(): Float = width / resources.displayMetrics.density
    private fun heightDp(): Float = height / resources.displayMetrics.density

    private fun rectOf(index: Int): RectF {
        val r = HudLayout.defaultRect(
            index, widthDp(), heightDp(), state.buttonScale, state.joyScale
        )
        val dx = state.hudLayout[index * 2]
        val dy = state.hudLayout[index * 2 + 1]
        return RectF(
            dpF(r[0] + dx), dpF(r[1] + dy),
            dpF(r[0] + dx + r[2]), dpF(r[1] + dy + r[3])
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (i in 0 until HudLayout.LAYOUT_COUNT) {
            val rect = rectOf(i)
            paint.style = Paint.Style.FILL
            paint.color = if (i == dragging) {
                0x8857B84A.toInt()
            } else {
                0x662E5A3E.toInt()
            }
            // Pixel square preview (v6.93.0): matches HUD.
            canvas.drawRect(rect, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dpF(2f)
            paint.color = 0xCCFFFFFF.toInt()
            canvas.drawRect(rect, paint)
            textPaint.textSize = dpF(15f)
            canvas.drawText(
                HudLayout.LAYOUT_NAMES[i], rect.centerX(),
                rect.centerY() + dpF(5f), textPaint
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = -1
                // Topmost (last drawn) wins.
                for (i in HudLayout.LAYOUT_COUNT - 1 downTo 0) {
                    if (rectOf(i).contains(event.x, event.y)) {
                        dragging = i
                        break
                    }
                }
                if (dragging >= 0) {
                    dragStartX = event.x
                    dragStartY = event.y
                    startDx = state.hudLayout[dragging * 2]
                    startDy = state.hudLayout[dragging * 2 + 1]
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging >= 0) {
                    val density = resources.displayMetrics.density
                    val rect = HudLayout.defaultRect(
                        dragging, widthDp(), heightDp(),
                        state.buttonScale, state.joyScale
                    )
                    val clamped = HudLayout.clampOffset(
                        rect,
                        startDx + (event.x - dragStartX) / density,
                        startDy + (event.y - dragStartY) / density,
                        widthDp(), heightDp()
                    )
                    val layout = state.hudLayout.copyOf()
                    layout[dragging * 2] = clamped[0]
                    layout[dragging * 2 + 1] = clamped[1]
                    state.hudLayout = layout
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = -1
                invalidate()
            }
        }
        return true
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
        if (Enchants.isVariant(item)) {
            // Gold diamond(s): one per enchantment (v1.34.0 dual).
            val r = width * 0.10f
            paint.color = 0xFFF2C230.toInt()
            val marks = if (Enchants.isDual(item)) 2 else 1
            for (i in 0 until marks) {
                val mx = width * 0.16f + i * r * 2.4f
                val my = height * 0.16f
                val path = android.graphics.Path()
                path.moveTo(mx, my - r)
                path.lineTo(mx + r, my)
                path.lineTo(mx, my + r)
                path.lineTo(mx - r, my)
                path.close()
                canvas.drawPath(path, paint)
            }
        }
    }
}


/**
 * SeekBar that does not steal vertical scrolls (v1.16.0): the down
 * event is buffered and nothing changes until the gesture direction
 * is known. Horizontal-dominant movement replays into the SeekBar
 * and locks the parent out; vertical-dominant movement is left for
 * the enclosing ScrollView to intercept, value untouched; a tap
 * still sets the value. Same rule as the native panel.
 */
private class GuardedSeekBar(context: Context) : SeekBar(context) {
    /** Grey zone start fraction (render cap); -1 = none. */
    var capFraction: Float = -1f
    private var downEvent: MotionEvent? = null
    private var decided = false
    private val slopPx =
        android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val cap = capFraction
        if ((cap >= 0f && cap <= 0.999f)) {
            // Grey out the part of the track past the cap.
            val left = paddingLeft.toFloat()
            val right = (width - paddingRight).toFloat()
            val capX = left + (right - left) * cap
            val paint = android.graphics.Paint().apply {
                color = 0xB0555555.toInt()
            }
            canvas.drawRect(
                capX, height * 0.32f, right, height * 0.68f, paint
            )
            paint.color = 0xFFAAAAAA.toInt()
            canvas.drawRect(capX - 2f, height * 0.22f, capX + 2f, height * 0.78f, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downEvent?.recycle()
                downEvent = MotionEvent.obtain(event)
                decided = false
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (decided) return super.onTouchEvent(event)
                val down = downEvent ?: return super.onTouchEvent(event)
                val intent = GestureLogic.decide(
                    event.x - down.x, event.y - down.y, slopPx
                )
                return when (intent) {
                    GestureLogic.Intent.SLIDER -> {
                        decided = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                        super.onTouchEvent(down)
                        super.onTouchEvent(event)
                    }
                    GestureLogic.Intent.SCROLL -> {
                        // Leave it to the ScrollView: do not consume
                        // as a slider drag, value stays untouched.
                        decided = true
                        parent?.requestDisallowInterceptTouchEvent(false)
                        false
                    }
                    GestureLogic.Intent.UNDECIDED -> true
                }
            }
            MotionEvent.ACTION_UP -> {
                val down = downEvent
                downEvent = null
                if (!decided && down != null) {
                    // Tap: set the value at the touched position.
                    super.onTouchEvent(down)
                    val handled = super.onTouchEvent(event)
                    down.recycle()
                    return handled
                }
                down?.recycle()
                return if (decided) super.onTouchEvent(event) else true
            }
            MotionEvent.ACTION_CANCEL -> {
                downEvent?.recycle()
                downEvent = null
                return super.onTouchEvent(event)
            }
            else -> return super.onTouchEvent(event)
        }
    }
}
