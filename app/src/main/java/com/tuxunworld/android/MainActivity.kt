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
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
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
    private lateinit var hudOverlay: FrameLayout
    private lateinit var pauseOverlay: FrameLayout
    private lateinit var infoText: TextView
    private lateinit var targetText: TextView
    private lateinit var digBar: ProgressBar
    private lateinit var flyButton: TextView
    private lateinit var continueButton: Button
    private val hotbarSlots = ArrayList<FrameLayout>()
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

        val world = World(DEFAULT_SEED).apply { generate() }
        state = GameState(world)
        renderer = Renderer(state)
        renderer.onEdit = { scheduleSave() }
        renderer.onBreak = { SoundFx.playBreak(); runOnUiThread { glView.performHapticFeedback(1) } }
        renderer.onPlace = { SoundFx.playPlace(); runOnUiThread { glView.performHapticFeedback(1) } }

        glView = GLSurfaceView(this)
        glView.setEGLContextClientVersion(3)
        glView.preserveEGLContextOnPause = true
        glView.setRenderer(renderer)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        setupLookTouch()

        val root = FrameLayout(this)
        root.addView(glView, FrameLayout.LayoutParams(-1, -1))
        hudOverlay = buildHud()
        root.addView(hudOverlay, FrameLayout.LayoutParams(-1, -1))
        menuOverlay = buildMenu()
        root.addView(menuOverlay, FrameLayout.LayoutParams(-1, -1))
        pauseOverlay = buildPause()
        root.addView(pauseOverlay, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        hasSave = saveFile().exists()
        continueButton.isEnabled = hasSave
        continueButton.alpha = if (hasSave) 1f else 0.45f
        hudOverlay.visibility = View.GONE
        pauseOverlay.visibility = View.GONE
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
            pauseOverlay.visibility == View.VISIBLE -> resumeGame()
            state.playing -> pauseGame()
            else -> super.onBackPressed()
        }
    }

    // ---- look-around touch ------------------------------------------------

    private fun setupLookTouch() {
        var pointerId = -1
        var lastX = 0f
        var lastY = 0f
        glView.setOnTouchListener { _, event ->
            if (!state.playing) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    val i = event.actionIndex
                    pointerId = event.getPointerId(i)
                    lastX = event.getX(i)
                    lastY = event.getY(i)
                }
                MotionEvent.ACTION_MOVE -> {
                    val i = event.findPointerIndex(pointerId)
                    if (i >= 0) {
                        val x = event.getX(i)
                        val y = event.getY(i)
                        state.yaw += (x - lastX) * 0.0042f
                        state.pitch = World.clampPitch(state.pitch - (y - lastY) * 0.0042f)
                        lastX = x
                        lastY = y
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                    if (event.getPointerId(event.actionIndex) == pointerId) pointerId = -1
                }
            }
            true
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
        continueButton.setOnClickListener { if (loadGame()) startPlaying() }
        panel.addView(continueButton)

        val newButton = menuButton("开始新世界")
        newButton.setOnClickListener {
            if (hasSave) {
                AlertDialog.Builder(this)
                    .setTitle("开始新世界？")
                    .setMessage("现在的世界存档会被新世界替换，盖好的房子就没了。确定要重新开始吗？")
                    .setPositiveButton("确定，重新开始") { _, _ -> newGame() }
                    .setNegativeButton("取消", null)
                    .show()
            } else {
                newGame()
            }
        }
        panel.addView(newButton)

        val helpButton = menuButton("玩法说明")
        helpButton.setOnClickListener { showHelp() }
        panel.addView(helpButton)

        val aboutButton = menuButton("关于")
        aboutButton.setOnClickListener { showAbout() }
        panel.addView(aboutButton)

        val version = TextView(this)
        version.text = "v0.2.0 · 免费开源"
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

        val help = menuButton("玩法说明")
        help.setOnClickListener { showHelp() }
        panel.addView(help)

        val home = menuButton("保存并回主菜单")
        home.setOnClickListener {
            saveGame()
            state.playing = false
            pauseOverlay.visibility = View.GONE
            hudOverlay.visibility = View.GONE
            menuOverlay.visibility = View.VISIBLE
            hasSave = true
            continueButton.isEnabled = true
            continueButton.alpha = 1f
        }
        panel.addView(home)

        val scroll = ScrollView(this)
        scroll.addView(panel)
        overlay.addView(scroll, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        return overlay
    }

    private fun showHelp() {
        val text = """
            左下摇杆移动，拖动屏幕转动视角。
            「跳」跳跃，在水里按住可以往上游；开飞行后「跳」是上升、「降」是下降。
            准星对准方块，按住「挖」把它挖掉（石头类要按久一点，看准星下面的进度条）。
            点「放」在准星对准的面上放一个方块，按住可以连放。
            底部一排是方块栏，点一下换要放的方块；按住「跑」可以疾跑，飞行时按住跑得更快。
            右上角「飞行」开关飞行模式，「暂停」里可以保存回主菜单。
            世界会自动保存：挖掉和放上的方块、你的位置都会留着，退出重进还在。
            地下有煤、金和水晶矿石，往下挖的时候记得留条路回来；夜里很暗，可以开飞行找方向。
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
                "TuxunWorld（图寻世界）v0.2.0\n\n" +
                    "一款方块沙盒游戏：程序生成的海岛世界，挖矿、盖房子、看日出日落。\n\n" +
                    "代码与贴图全部原创，贴图由程序现场生成。\n" +
                    "免费开源，协议 GPLv3，源码见 GitHub 仓库 TuxunWorld。"
            )
            .setPositiveButton("好", null)
            .show()
    }

    // ---- HUD ------------------------------------------------------------------

    private fun holdButton(
        text: String, sizeDp: Int, color: Int, onPress: (Boolean) -> Unit
    ): TextView {
        val b = TextView(this)
        b.text = text
        b.textSize = if (sizeDp >= 72) 19f else 15f
        b.setTextColor(Color.WHITE)
        b.gravity = Gravity.CENTER
        b.typeface = android.graphics.Typeface.DEFAULT_BOLD
        b.background = circle(color)
        b.layoutParams = FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        b.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.alpha = 0.65f
                    v.scaleX = 0.92f
                    v.scaleY = 0.92f
                    onPress(true)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.alpha = 1f
                    v.scaleX = 1f
                    v.scaleY = 1f
                    onPress(false)
                }
            }
            true
        }
        return b
    }

    private fun buildHud(): FrameLayout {
        val hud = FrameLayout(this)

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

        // Top-right: fly + pause.
        val topRight = LinearLayout(this)
        topRight.orientation = LinearLayout.HORIZONTAL
        flyButton = holdButton("飞行", 56, 0x993E8E41.toInt()) { pressed ->
            if (pressed) {
                state.fly = !state.fly
                updateFlyButton()
            }
        }
        topRight.addView(flyButton)
        val pause = holdButton("暂停", 56, 0x991E3A4A.toInt()) { pressed ->
            if (pressed) pauseGame()
        }
        val pauseLp = FrameLayout.LayoutParams(dp(56), dp(56))
        pauseLp.leftMargin = dp(10)
        pause.layoutParams = pauseLp
        topRight.addView(pause)
        val trLp = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END)
        trLp.rightMargin = dp(12)
        trLp.topMargin = dp(10)
        hud.addView(topRight, trLp)

        // Joystick bottom-left.
        val joystick = JoystickView(this) { x, forward ->
            state.joyX = x
            state.joyForward = forward
        }
        val joyLp = FrameLayout.LayoutParams(dp(150), dp(150), Gravity.BOTTOM or Gravity.START)
        joyLp.leftMargin = dp(18)
        joyLp.bottomMargin = dp(64)
        hud.addView(joystick, joyLp)

        // Action buttons bottom-right.
        val jump = holdButton("跳", 80, 0xAA3E8E41.toInt()) { state.jumpHeld = it }
        val jumpLp = FrameLayout.LayoutParams(dp(80), dp(80), Gravity.BOTTOM or Gravity.END)
        jumpLp.rightMargin = dp(24)
        jumpLp.bottomMargin = dp(64)
        hud.addView(jump, jumpLp)

        val dig = holdButton("挖", 72, 0xAA8A5A33.toInt()) { state.digHeld = it }
        val digLp = FrameLayout.LayoutParams(dp(72), dp(72), Gravity.BOTTOM or Gravity.END)
        digLp.rightMargin = dp(118)
        digLp.bottomMargin = dp(120)
        hud.addView(dig, digLp)

        val place = holdButton("放", 72, 0xAA2E6FD8.toInt()) { state.placeHeld = it }
        val placeLp = FrameLayout.LayoutParams(dp(72), dp(72), Gravity.BOTTOM or Gravity.END)
        placeLp.rightMargin = dp(128)
        placeLp.bottomMargin = dp(36)
        hud.addView(place, placeLp)

        val down = holdButton("降", 56, 0x991E3A4A.toInt()) { state.downHeld = it }
        val downLp = FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.END)
        downLp.rightMargin = dp(36)
        downLp.bottomMargin = dp(158)
        hud.addView(down, downLp)

        val sprint = holdButton("跑", 56, 0xAAE08A2E.toInt()) { state.sprintHeld = it }
        val sprintLp = FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.START)
        sprintLp.leftMargin = dp(178)
        sprintLp.bottomMargin = dp(84)
        hud.addView(sprint, sprintLp)

        // Hotbar bottom-center.
        val hotbar = LinearLayout(this)
        hotbar.orientation = LinearLayout.HORIZONTAL
        hotbar.background = rounded(0x80000000.toInt(), 14)
        hotbar.setPadding(dp(6), dp(6), dp(6), dp(6))
        for ((index, block) in Blocks.HOTBAR.withIndex()) {
            val slot = FrameLayout(this)
            val swatch = View(this)
            swatch.background = rounded(Blocks.color(block), 8)
            val swLp = FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER)
            swLp.bottomMargin = dp(12)
            slot.addView(swatch, swLp)
            val label = TextView(this)
            label.text = Blocks.NAMES[block] ?: ""
            label.textSize = 10f
            label.setTextColor(Color.WHITE)
            label.gravity = Gravity.CENTER
            slot.addView(label, FrameLayout.LayoutParams(-1, dp(16), Gravity.BOTTOM))
            slot.setOnClickListener {
                state.selected = index
                updateHotbar()
                it.performHapticFeedback(1)
            }
            val slotLp = LinearLayout.LayoutParams(dp(46), dp(56))
            if (index > 0) slotLp.leftMargin = dp(4)
            slot.layoutParams = slotLp
            hotbar.addView(slot)
            hotbarSlots.add(slot)
        }
        val hbLp = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        hbLp.bottomMargin = dp(10)
        hud.addView(hotbar, hbLp)
        updateHotbar()
        updateFlyButton()
        return hud
    }

    private fun updateHotbar() {
        for ((index, slot) in hotbarSlots.withIndex()) {
            slot.background = if (index == state.selected) {
                rounded(0x33FFFFFF, 10, Color.WHITE, 2)
            } else {
                rounded(0x00000000, 10)
            }
        }
    }

    private fun updateFlyButton() {
        flyButton.text = if (state.fly) "飞行开" else "飞行"
        flyButton.background = circle(if (state.fly) 0xCC3E8E41.toInt() else 0x993E8E41.toInt())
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
                infoText.text = "坐标 ${state.px.toInt()}, ${state.py.toInt()}, ${state.pz.toInt()}" +
                    " · ${state.fps.toInt()} 帧 · $phase" +
                    if (state.fly) " · 飞行中" else ""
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
        menuOverlay.visibility = View.GONE
        pauseOverlay.visibility = View.GONE
        hudOverlay.visibility = View.VISIBLE
        updateHotbar()
        updateFlyButton()
        state.playing = true
    }

    private fun pauseGame() {
        if (!state.playing) return
        saveGame()
        state.playing = false
        state.joyX = 0f
        state.joyForward = 0f
        state.digHeld = false
        state.placeHeld = false
        state.jumpHeld = false
        state.sprintHeld = false
        pauseOverlay.visibility = View.VISIBLE
    }

    private fun resumeGame() {
        pauseOverlay.visibility = View.GONE
        state.playing = true
    }

    private fun newGame() {
        val seed = Random.nextLong()
        val world = World(seed).apply { generate() }
        state.world = world
        state.resetPlayerToSpawn()
        state.fly = false
        state.selected = 0
        state.timeOfDay = 0.08f
        renderer.markAllDirty()
        saveGame()
        hasSave = true
        startPlaying()
    }

    private fun saveFile(): File = File(filesDir, "world_save.bin")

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
            saveFile().writeBytes(state.world.encodeEdits())
            val prefs = getSharedPreferences("player", Context.MODE_PRIVATE)
            prefs.edit()
                .putFloat("px", state.px)
                .putFloat("py", state.py)
                .putFloat("pz", state.pz)
                .putFloat("yaw", state.yaw)
                .putFloat("pitch", state.pitch)
                .putFloat("time", state.timeOfDay)
                .putBoolean("fly", state.fly)
                .putInt("selected", state.selected)
                .apply()
            hasSave = true
        } catch (e: Exception) {
            // Saving must never crash the game.
        }
    }

    private fun loadGame(): Boolean {
        return try {
            val bytes = saveFile().readBytes()
            val seed = World.seedFromEncoded(bytes) ?: return false
            val world = World(seed).apply { generate() }
            if (!world.applyEncoded(bytes)) return false
            state.world = world
            val prefs = getSharedPreferences("player", Context.MODE_PRIVATE)
            state.px = prefs.getFloat("px", world.spawnX())
            state.py = prefs.getFloat("py", world.spawnY())
            state.pz = prefs.getFloat("pz", world.spawnZ())
            state.yaw = prefs.getFloat("yaw", 0.6f)
            state.pitch = prefs.getFloat("pitch", -0.08f)
            state.timeOfDay = prefs.getFloat("time", 0.08f)
            state.fly = prefs.getBoolean("fly", false)
            state.selected = prefs.getInt("selected", 0).coerceIn(0, Blocks.HOTBAR.size - 1)
            state.vx = 0f; state.vy = 0f; state.vz = 0f
            renderer.markAllDirty()
            true
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        private const val DEFAULT_SEED = 20261213L
    }
}

/** Virtual joystick: reports x (right +) and forward (up +), each -1..1. */
class JoystickView(
    context: Context,
    private val onMove: (Float, Float) -> Unit
) : View(context) {
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x55000000
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x88FFFFFF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt()
        style = Paint.Style.FILL
    }
    private var knobX = 0f
    private var knobY = 0f
    private var active = false

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f - 6f
        canvas.drawCircle(cx, cy, r, basePaint)
        canvas.drawCircle(cx, cy, r, ringPaint)
        canvas.drawCircle(cx + knobX * r * 0.62f, cy + knobY * r * 0.62f, r * 0.38f, knobPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                active = true
                var dx = (event.x - cx) / r
                var dy = (event.y - cy) / r
                val len = sqrt(dx * dx + dy * dy)
                if (len > 1f) { dx /= len; dy /= len }
                if (abs(dx) < 0.12f) dx = 0f
                if (abs(dy) < 0.12f) dy = 0f
                knobX = dx
                knobY = dy
                onMove(dx, -dy)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                active = false
                knobX = 0f
                knobY = 0f
                onMove(0f, 0f)
                invalidate()
            }
        }
        return true
    }
}
