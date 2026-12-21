package com.tuxunworld.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/** What a single finger is doing. Each pointer gets exactly one role. */
enum class TouchRole {
    LOOK, JOYSTICK, JUMP, DIG, PLACE, DOWN, FLY, PAUSE, BAG, CRAFT, HOTBAR, MINIMAP
}

/** Pure pointer-role bookkeeping (unit tested): fingers never steal roles. */
class PointerTracker {
    @PublishedApi internal val roles = HashMap<Int, TouchRole>()
    // Role counts (v6.366.0): hasRole was values.contains
    // per HUD button per frame; counts make it O(1).
    @PublishedApi internal val roleCounts =
        IntArray(TouchRole.entries.size)
    fun assign(pointerId: Int, role: TouchRole) {
        val old = roles.put(pointerId, role)
        if (old == role) return
        if (old != null) roleCounts[old.ordinal]--
        roleCounts[role.ordinal]++
    }
    inline fun roleOf(pointerId: Int): TouchRole? = roles[pointerId]
    fun release(pointerId: Int): TouchRole? {
        val old = roles.remove(pointerId)
        if (old != null) roleCounts[old.ordinal]--
        return old
    }
    fun clear() {
        roles.clear()
        roleCounts.fill(0)
    }
    inline fun hasRole(role: TouchRole): Boolean =
        roleCounts[role.ordinal] > 0

    companion object {
        /** Joystick pushed fully forward = sprint. */
        inline fun isSprintPush(joyX: Float, joyForward: Float): Boolean {
            val magnitude = sqrt(joyX * joyX + joyForward * joyForward)
            return magnitude > 0.92f && joyForward > 0.5f
        }
    }
}

/**
 * Full-screen HUD layer: draws every control itself (pixel-bevel buttons,
 * isometric block hotbar) and tracks every finger independently, so
 * walking, looking around and pressing dig/place/jump all work at once.
 */
class HudView(
    context: Context,
    private val state: GameState,
    private val onAction: (TouchRole) -> Unit,
    private val onHotbarTap: (Int) -> Unit,
    private val onHotbarLongPress: (Int) -> Unit = {}
) : View(context) {
    // Hotbar long-press drop (v1.17.0): tap selects on release,
    // holding 500ms drops one stack instead.
    private val longPressHandler =
        android.os.Handler(android.os.Looper.getMainLooper())
    private var hotbarDownSlot = -1
    private var hotbarDownPointer = -1
    private var hotbarLongFired = false
    private val hotbarLongRunnable = Runnable {
        if (hotbarDownSlot >= 0) {
            hotbarLongFired = true
            performHapticFeedback(1)
            onHotbarLongPress(hotbarDownSlot)
        }
    }

    private fun hotbarDown(slot: Int, pointerId: Int) {
        hotbarDownSlot = slot
        hotbarDownPointer = pointerId
        hotbarLongFired = false
        longPressHandler.removeCallbacks(hotbarLongRunnable)
        longPressHandler.postDelayed(hotbarLongRunnable, 500)
    }

    private fun hotbarUp(pointerId: Int) {
        if (pointerId != hotbarDownPointer) return
        longPressHandler.removeCallbacks(hotbarLongRunnable)
        if (!hotbarLongFired && hotbarDownSlot >= 0) {
            onHotbarTap(hotbarDownSlot)
        }
        hotbarDownSlot = -1
        hotbarDownPointer = -1
        hotbarLongFired = false
    }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    // Hotbar scratch (v6.167.0): drawHotbar runs every
    // frame on the Kotlin HUD path; these rects and
    // the mark path are written and drawn immediately,
    // never retained, so one set serves every frame.
    private val hotbarFirstRect = RectF()
    private val hotbarLastRect = RectF()
    private val hotbarPanelRect = RectF()
    private val hotbarSlotRect = RectF()
    private val hotbarIconRect = RectF()
    private val hotbarBadgeRect = RectF()
    private val hotbarMarkPath = Path()
    // Button/minimap scratch (v6.170.0): same rule,
    // written and drawn immediately in sequence.
    private val buttonRectScratch = RectF()
    private val bevelShiftedRect = RectF()
    private val bevelShadowRect = RectF()
    private val buttonIconRect = RectF()
    private val hudPathScratch = Path()
    private val minimapRectScratch = RectF()
    private val minimapSampleScratch = IntArray(3)
    // Fallback HUD label caches (v6.194.0): the
    // marker distance and level strings rebuilt
    // every frame even when the value held still.
    private var markerLabelValue = Int.MIN_VALUE
    private var markerLabelCache = ""
    private var levelLabelValue = Int.MIN_VALUE
    private var levelLabelCache = ""
    // Fallback minimap colour cache (v6.185.0):
    // resample only when the centre moves a whole
    // cell (STEP blocks) or the world switches;
    // the arrow still draws every frame.
    private val minimapColorCache =
        IntArray(Minimap.SIZE * Minimap.SIZE)
    private var minimapCacheX = Int.MIN_VALUE
    private var minimapCacheZ = Int.MIN_VALUE
    private var minimapCacheWorld: World? = null
    private val labelRectScratch = RectF()
    private val hitRectScratch = RectF()

    companion object {
        private val HIT_ROLES = arrayOf(
            TouchRole.JUMP, TouchRole.DIG, TouchRole.PLACE,
            TouchRole.DOWN, TouchRole.CRAFT, TouchRole.BAG,
            TouchRole.FLY, TouchRole.PAUSE
        )
        // Pixel icon tables (v6.212.0): were rebuilt as
        // two arrayOf every onDraw frame.
        private val HEART_ROWS = arrayOf(
            ".##...##.", "#oo#.#rr#", "#ooorrrrr", "#orrrrrr#",
            ".rrrrrr#.", "..rrrr#..", "...rr#...", "....#...."
        )
        private val DRUM_ROWS = arrayOf(
            ".#####...", "#ooorrr#.", "#oorrrrr#", "#rrrrrr#.",
            ".rrrr#...", "..rr#bb..", "...#b#b..", "....#bb.."
        )
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setShadowLayer(3f, 0f, 1f, Color.BLACK)
    }
    private val tracker = PointerTracker()
    private var lookLastX = 0f
    private var lookLastY = 0f
    private val pointerLast = HashMap<Int, Pair<Float, Float>>()
    private var joyKnobX = 0f
    private var joyKnobY = 0f
    var joyScale: Float
        get() = state.joyScale
        set(value) { state.joyScale = value }
    var joyAlpha: Float
        get() = state.joyAlpha
        set(value) { state.joyAlpha = value }

    private inline fun dp(v: Float): Float = v * resources.displayMetrics.density

    // ---- layout ------------------------------------------------------------

    private inline fun joyRadius(): Float = dp(64f) * joyScale
    private inline fun layoutOff(index: Int): Pair<Float, Float> =
        layoutOffX(index) to layoutOffY(index)

    // Direct reads (v6.173.0): layoutOff built a Pair
    // per call on the per-frame draw path.
    private inline fun layoutOffX(index: Int): Float {
        val l = state.hudLayout
        return if (l.size >= (index + 1) * 2) {
            dp(l[index * 2])
        } else {
            0f
        }
    }

    private inline fun layoutOffY(index: Int): Float {
        val l = state.hudLayout
        return if (l.size >= (index + 1) * 2) {
            dp(l[index * 2 + 1])
        } else {
            0f
        }
    }

    private inline fun joyCenterX(): Float = dp(18f) + joyRadius() + layoutOffX(8)
    private inline fun joyCenterY(): Float =
        height - dp(64f) - joyRadius() + layoutOffY(8)

    private fun buttonRect(role: TouchRole): RectF =
        buttonRectInto(role, RectF())

    private fun buttonRectInto(
        role: TouchRole, rect: RectF
    ): RectF {
        // v1.1.0 minimal sizes, mirroring the C++ HUD.
        val w = width.toFloat()
        val h = height.toFloat()
        val s = HudLayout.clampButtonScale(state.buttonScale)
        fun btn(right: Float, bottom: Float, size: Float) {
            val sz = dp(size) * s
            rect.set(w - dp(right) - sz, h - dp(bottom) - sz, w - dp(right), h - dp(bottom))
        }
        fun top(right: Float, size: Float) {
            val sz = dp(size) * s
            rect.set(w - dp(right) - sz, dp(8f), w - dp(right), dp(8f) + sz)
        }
        val index = when (role) {
            TouchRole.JUMP -> { btn(14f, 14f, 68f); 0 }
            TouchRole.DIG -> { btn(92f, 96f, 60f); 1 }
            TouchRole.PLACE -> { btn(96f, 22f, 60f); 2 }
            TouchRole.DOWN -> { btn(20f, 92f, 50f); 3 }
            TouchRole.CRAFT -> { top(168f, 48f); 4 }
            TouchRole.BAG -> { top(112f, 48f); 5 }
            TouchRole.FLY -> { top(56f, 48f); 6 }
            TouchRole.PAUSE -> { top(8f, 44f); 7 }
            else -> { rect.setEmpty(); -1 }
        }
        if (index >= 0) {
            rect.offset(layoutOffX(index), layoutOffY(index))
        }
        return rect
    }

    private inline fun hotbarSlotSize(): Float {
        // 10 usable + backpack key (v6.82.0).
        val count = (state.hotbar.size + 1).coerceAtLeast(1)
        val available = width * 0.56f
        return min(dp(42f), available / count)
    }

    private fun hotbarRect(index: Int): RectF =
        hotbarRectInto(index, RectF())

    private fun hotbarRectInto(index: Int, out: RectF): RectF {
        val size = hotbarSlotSize()
        val total = size * (state.hotbar.size + 1)
        val startX = (width - total) / 2f + layoutOffX(9)
        val top = height - dp(4f) - size * 1.08f + layoutOffY(9)
        val selected = index == state.selected
        val raise = if (selected) dp(3f) else 0f
        val grow = if (selected) size * 0.04f else 0f
        out.set(
            startX + index * size - grow, top - raise - grow,
            startX + (index + 1) * size + grow, top + size * 1.08f - raise + grow
        )
        return out
    }

    private fun minimapRect(): RectF =
        minimapRectInto(RectF())

    private fun minimapRectInto(out: RectF): RectF {
        val size = if (state.minimapMode == 2) dp(190f) else dp(108f)
        out.set(width - dp(10f) - size, dp(64f), width - dp(10f), dp(64f) + size)
        return out
    }

    private fun hitRole(x: Float, y: Float): TouchRole {
        if (state.showMinimap &&
            minimapRectInto(hitRectScratch).contains(x, y)
        ) {
            return TouchRole.MINIMAP
        }
        for (role in HIT_ROLES) {
            if (buttonRectInto(role, hitRectScratch)
                    .contains(x, y)
            ) return role
        }
        for (i in 0..state.hotbar.size) {
            if (hotbarRectInto(i, hitRectScratch)
                    .contains(x, y)
            ) return TouchRole.HOTBAR
        }
        val dx = x - joyCenterX()
        val dy = y - joyCenterY()
        if (sqrt(dx * dx + dy * dy) < joyRadius() * 1.35f) return TouchRole.JOYSTICK
        return TouchRole.LOOK
    }

    // ---- touch ---------------------------------------------------------------

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!state.playing || state.frozen) return false
        state.lastTouchMs = System.currentTimeMillis()
        if (NativeUi.ready) return onTouchNative(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                val id = event.getPointerId(i)
                val x = event.getX(i)
                val y = event.getY(i)
                val role = hitRole(x, y)
                tracker.assign(id, role)
                pointerLast[id] = x to y
                when (role) {
                    TouchRole.LOOK -> {
                        lookLastX = x
                        lookLastY = y
                    }
                    TouchRole.JOYSTICK -> updateJoystick(x, y)
                    TouchRole.JUMP -> state.jumpHeld = true
                    TouchRole.DIG -> state.digHeld = true
                    TouchRole.PLACE -> state.placeHeld = true
                    TouchRole.DOWN -> state.downHeld = true
                    TouchRole.MINIMAP -> onAction(TouchRole.MINIMAP)
                    TouchRole.HOTBAR -> {
                        for (slot in 0..state.hotbar.size) {
                            if (hotbarRect(slot).contains(x, y)) {
                                hotbarDown(slot, id)
                                break
                            }
                        }
                    }
                    else -> onAction(role)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val id = event.getPointerId(i)
                    val x = event.getX(i)
                    val y = event.getY(i)
                    when (tracker.roleOf(id)) {
                        TouchRole.LOOK -> {
                            val sens = 0.0042f * state.sensitivity
                            state.yaw += (x - lookLastX) * sens
                            state.pitch = World.clampPitch(
                                state.pitch - (y - lookLastY) * sens
                            )
                            lookLastX = x
                            lookLastY = y
                        }
                        // Hold-and-slide: action held + move = look,
                        // held state (dig/place/jump/down) untouched.
                        TouchRole.JUMP, TouchRole.DIG,
                        TouchRole.PLACE, TouchRole.DOWN -> {
                            val last = pointerLast[id]
                            if (last != null) {
                                val sens = 0.0042f * state.sensitivity
                                state.yaw += (x - last.first) * sens
                                state.pitch = World.clampPitch(
                                    state.pitch - (y - last.second) * sens
                                )
                            }
                            pointerLast[id] = x to y
                        }
                        TouchRole.JOYSTICK -> updateJoystick(x, y)
                        else -> Unit
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = event.getPointerId(event.actionIndex)
                pointerLast.remove(id)
                hotbarUp(id)
                releaseRole(tracker.release(id))
            }
            MotionEvent.ACTION_CANCEL -> {
                longPressHandler.removeCallbacks(hotbarLongRunnable)
                hotbarDownSlot = -1
                tracker.clear()
                releaseAll()
            }
        }
        invalidate()
        return true
    }

    /**
     * Touch hit-testing in C++: forward every finger, apply the returned
     * joystick / look / pressed state. Roles stay independent per finger.
     */
    private val nativeState = FloatArray(6)

    private fun onTouchNative(event: MotionEvent): Boolean {
        try {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    val i = event.actionIndex
                    val code = NativeUi.nativeTouchHud(
                        0, event.getPointerId(i), event.getX(i), event.getY(i),
                        state.selected
                    )
                    when {
                        code == 200 -> onAction(TouchRole.MINIMAP)
                        code >= 100 -> hotbarDown(code - 100, event.getPointerId(i))
                        code == 7 -> onAction(TouchRole.FLY)
                        code == 8 -> onAction(TouchRole.PAUSE)
                        code == 9 -> onAction(TouchRole.BAG)
                        code == 10 -> onAction(TouchRole.CRAFT)
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    for (i in 0 until event.pointerCount) {
                        NativeUi.nativeTouchHud(
                            1, event.getPointerId(i), event.getX(i),
                            event.getY(i), state.selected
                        )
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    val i = event.actionIndex
                    hotbarUp(event.getPointerId(i))
                    NativeUi.nativeTouchHud(
                        2, event.getPointerId(i), event.getX(i), event.getY(i),
                        state.selected
                    )
                }
                MotionEvent.ACTION_CANCEL -> {
                    longPressHandler.removeCallbacks(hotbarLongRunnable)
                    hotbarDownSlot = -1
                    NativeUi.nativeTouchHud(3, 0, 0f, 0f, state.selected)
                }
            }
            NativeUi.nativeHudState(nativeState)
            state.joyX = nativeState[0]
            state.joyForward = nativeState[1]
            val sens = 0.0042f * state.sensitivity
            if (nativeState[2] != 0f || nativeState[3] != 0f) {
                state.yaw += nativeState[2] * sens
                state.pitch = World.clampPitch(
                    state.pitch - nativeState[3] * sens
                )
            }
            val mask = nativeState[4].toInt()
            state.jumpHeld = mask and 1 != 0
            state.digHeld = mask and 2 != 0
            state.placeHeld = mask and 4 != 0
            state.downHeld = mask and 8 != 0
            state.sprintHeld = nativeState[5] != 0f
        } catch (e: Throwable) {
            // Fall through: Kotlin HUD takes over next event if native died.
        }
        return true
    }

    private fun releaseRole(role: TouchRole?) {
        when (role) {
            TouchRole.JUMP -> state.jumpHeld = false
            TouchRole.DIG -> state.digHeld = false
            TouchRole.PLACE -> state.placeHeld = false
            TouchRole.DOWN -> state.downHeld = false
            TouchRole.JOYSTICK -> {
                joyKnobX = 0f
                joyKnobY = 0f
                state.joyX = 0f
                state.joyForward = 0f
                state.sprintHeld = false
            }
            else -> Unit
        }
    }

    private fun releaseAll() {
        state.jumpHeld = false
        state.digHeld = false
        state.placeHeld = false
        state.downHeld = false
        joyKnobX = 0f
        joyKnobY = 0f
        state.joyX = 0f
        state.joyForward = 0f
        state.sprintHeld = false
    }

    private fun updateJoystick(x: Float, y: Float) {
        val r = joyRadius()
        var dx = (x - joyCenterX()) / r
        var dy = (y - joyCenterY()) / r
        val len = sqrt(dx * dx + dy * dy)
        if (len > 1f) {
            dx /= len
            dy /= len
        }
        if (abs(dx) < 0.12f) dx = 0f
        if (abs(dy) < 0.12f) dy = 0f
        joyKnobX = dx
        joyKnobY = dy
        state.joyX = dx
        state.joyForward = -dy
        state.sprintHeld = PointerTracker.isSprintPush(dx, -dy)
    }

    // ---- drawing -------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!state.playing) return
        if (NativeUi.ready) {
            // C++ draws the HUD in GL; the map-marker navigation
            // arrow is an Android overlay so both paths share it.
            drawMarkerNav(canvas)
            drawRegionLabel(canvas)
            return
        }
        drawJoystick(canvas)
        drawButton(canvas, TouchRole.JUMP, "跳", 0xCC3E8E41.toInt())
        drawButton(canvas, TouchRole.DIG, "挖", 0xCC8A5A33.toInt())
        drawButton(canvas, TouchRole.PLACE, "放", 0xCC2E6FD8.toInt())
        drawButton(canvas, TouchRole.DOWN, "降", 0xCC1E3A4A.toInt())
        drawButton(canvas, TouchRole.CRAFT, "合成", 0xCC2E7A6F.toInt())
        drawButton(canvas, TouchRole.BAG, "背包", 0xCC8A5A33.toInt())
        drawButton(
            canvas, TouchRole.FLY, if (state.fly) "飞行开" else "飞行",
            when {
                state.fly -> 0xE63E8E41.toInt()
                // Survival cannot fly: visibly dimmed (v1.17.0).
                !state.inventory.creative -> 0x551E3A4A.toInt()
                else -> 0xCC1E3A4A.toInt()
            }
        )
        drawButton(canvas, TouchRole.PAUSE, "暂停", 0xCC1E3A4A.toInt())
        drawHotbar(canvas)
        drawExperience(canvas)
        drawSurvival(canvas)
        drawMinimap(canvas)
        drawMarkerNav(canvas)
        drawRegionLabel(canvas)
    }

    // Region label cache (v1.27.0): recomputed twice a second,
    // change toast fades over ~2.4s. Shared by C++ HUD and the
    // Kotlin fallback (Android overlay, like the marker nav).
    private var regionName = ""
    private var regionToastName = ""
    private var regionToastAtMs = 0L
    private var regionCheckAtMs = 0L

    private fun drawRegionLabel(canvas: Canvas) {
        if (!state.showRegionLabel) return
        postInvalidateDelayed(500)
        val now = System.currentTimeMillis()
        if (now - regionCheckAtMs >= 500L) {
            regionCheckAtMs = now
            val w = state.world
            // Scan cell from Double (v6.156.0).
            val bx = kotlin.math.floor(state.pxD).toInt()
            val by = kotlin.math.floor(state.py).toInt()
            val bz = kotlin.math.floor(state.pzD).toInt()
            val height = w.terrainHeight(bx, bz)
            // Precise terrain (v1.71.0): water at feet or
            // head, stalactite/lava in the immediate
            // neighbourhood and the surface block refine
            // the name (cave, underwater, beach...). The
            // scan runs twice a second over 5x6x5 cells.
            fun isWaterCell(b: Int): Boolean =
                b == Blocks.WATER || WaterFlow.isFlowing(b)
            val inWater = !w.isDimension && (
                isWaterCell(w.get(bx, by, bz)) ||
                    isWaterCell(w.get(bx, by + 1, bz))
                )
            var nearStalactite = false
            var nearLava = false
            var nearCrystal = false
            if (!w.isDimension && state.py < height - 2f) {
                for (dy in -2..3) for (dz in -2..2) {
                    for (dx in -2..2) {
                        val b = w.get(bx + dx, by + dy, bz + dz)
                        if (b == Blocks.STALACTITE) {
                            nearStalactite = true
                        } else if (Fluid.isLava(b)) {
                            nearLava = true
                        } else if (b == Blocks.CRYSTAL &&
                            w.generatorVersion >= 15
                        ) {
                            nearCrystal = true
                        }
                    }
                }
            }
            // Forest mansion (v1.86.0): inside the manor
            // the region label names it; the change toast
            // fires on first entry only (visited centres
            // persist in the save).
            val mansion = if (w.generatorVersion >= 14 &&
                !w.isDimension
            ) {
                w.mansionNear(bx, bz, 56)
            } else {
                null
            }
            val inMansion = mansion != null &&
                state.py >= mansion[1] - 8f &&
                state.py <= mansion[1] + Mansion.TOWER_HEIGHT
            // Expedition site (v4.3.0): inside a site
            // the region label names it, same toast.
            val site = if (w.generatorVersion >= 17 &&
                !w.isDimension
            ) {
                w.siteNear(bx, bz, 16)
            } else {
                null
            }
            val inSite = site != null &&
                state.py >= site[1] - 20f &&
                state.py <= site[1] + 10f
            val name = if (w.isEarth1to1) {
                // Real place name first (v6.512.0):
                // inside a city just its name, outside
                // name + terrain, never bare terrain.
                EarthUrban.placeLabelAt(
                    bx, bz,
                    RegionLabel.nameAt(
                        w.displayBiomeAt(bx, bz),
                        height, w.seaLevel,
                        playerY = state.py,
                        inWater = inWater,
                        nearStalactite = nearStalactite,
                        nearLava = nearLava,
                        nearCrystal = nearCrystal,
                        surfaceBlock = w.get(bx, height, bz),
                        inDimension = w.isDimension
                    ),
                    Earth1to1.elevAtLocal(bx, bz)
                )
            } else if (w.isBeijing) {
                BeijingTemplate.nameAt(
                    bx, bz, w.earthScale
                ).ifEmpty {
                    BeijingTemplate.surfaceName(
                        BeijingTemplate.columnAt(
                            bx, bz, w.earthScale
                        ).kind
                    )
                }
            } else if (w.isEarth) {
                EarthTemplate.nameAt(
                    bx, bz, w.earthScale
                ).ifEmpty {
                    TemplateMap.surfaceName(
                        EarthTemplate.codeAt(
                            bx, bz, w.earthScale
                        )
                    )
                }
            } else if (inMansion) {
                "林间大宅"
            } else if (inSite && site != null) {
                ExpeditionSites.name(site[4])
            } else {
                RegionLabel.nameAt(
                w.displayBiomeAt(bx, bz), height, w.seaLevel,
                playerY = state.py,
                inWater = inWater,
                nearStalactite = nearStalactite,
                nearLava = nearLava,
                nearCrystal = nearCrystal,
                surfaceBlock = w.get(bx, height, bz),
                inDimension = w.isDimension
                )
            }
            if (name != regionName) {
                var toast = regionName.isNotEmpty()
                if (inMansion && mansion != null) {
                    val key = MansionState.key(
                        mansion[0], mansion[2]
                    )
                    synchronized(state.mansionLock) {
                        val known =
                            state.mansionEntries[key]
                        // Revisit refreshes recency
                        // (v6.121.0), mask kept.
                        MansionState.touch(
                            state.mansionEntries, key,
                            known ?: 0
                        )
                        if (known != null) toast = false
                    }
                }
                if (toast) {
                    regionToastName = name
                    regionToastAtMs = now
                }
                regionName = name
            }
        }
        if (regionName.isEmpty()) return
        val fontScale = Perf.fontScale(state.fontScaleIndex)
        // Resident small label on its own row below the
        // status capsule (v1.71.0): both used to draw at
        // the same top-left corner and overlapped.
        // Below the hunger row (v6.84.0): the ecology
        // name used to sit on top of the hearts.
        val labelTop = dp(
            maxOf(RegionLabel.labelTopDp(fontScale), 98f)
        )
        val labelLeft = dp(RegionLabel.LABEL_LEFT_DP)
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.textSize = dp(15f) * fontScale
        textPaint.color = 0xE6FFFFFF.toInt()
        val tw = textPaint.measureText(regionName)
        paint.style = Paint.Style.FILL
        paint.color = 0x66000000
        labelRectScratch.set(
            labelLeft, labelTop,
            labelLeft + tw + dp(18f),
            labelTop + dp(30f) * fontScale
        )
        canvas.drawRoundRect(
            labelRectScratch, 0f, 0f, paint
        )
        canvas.drawText(
            regionName, labelLeft + dp(9f),
            labelTop + dp(21f) * fontScale, textPaint
        )
        // Region-change toast: bigger, centred top, fades out.
        val age = now - regionToastAtMs
        if (regionToastName.isNotEmpty() && age < 2400L) {
            val alpha = when {
                age < 300L -> age / 300f
                age > 1800L -> 1f - (age - 1800L) / 600f
                else -> 1f
            }.coerceIn(0f, 1f)
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.textSize = dp(26f) * fontScale
            textPaint.color = android.graphics.Color.argb(
                (alpha * 255).toInt(), 255, 240, 200
            )
            canvas.drawText(
                regionToastName, width / 2f, dp(64f), textPaint
            )
        }
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.WHITE
    }

    /**
     * Map marker navigation (v1.25.0): pin inside the minimap when
     * in range, otherwise an edge arrow pointing at it with the
     * distance in blocks. Repaints twice a second while marked.
     */
    private fun drawMarkerNav(canvas: Canvas) {
        if (!state.hasMapMarker || !state.showMinimap) return
        postInvalidateDelayed(500)
        val rect = minimapRectInto(minimapRectScratch)
        val dx = (state.mapMarkerXD - state.pxD).toFloat()
        val dz = (state.mapMarkerZD - state.pzD).toFloat()
        val dist = kotlin.math.hypot(dx, dz)
        val range = Minimap.RADIUS * Minimap.STEP
        val cx = rect.centerX()
        val cy = rect.centerY()
        val half = rect.width() / 2f
        paint.style = Paint.Style.FILL
        if (dist <= range) {
            val x = cx + dx / range * half
            val y = cy + dz / range * half
            paint.color = 0xFFE63A3A.toInt()
            canvas.drawCircle(x, y - dp(6f), dp(5f), paint)
            val path = hudPathScratch
            path.reset()
            path.moveTo(x, y + dp(4f))
            path.lineTo(x - dp(4f), y - dp(4f))
            path.lineTo(x + dp(4f), y - dp(4f))
            path.close()
            canvas.drawPath(path, paint)
        } else {
            // Unit vector directly (v6.214.0): atan2 then
            // cos/sin round-tripped to dx/dist, dz/dist;
            // the perpendicular is (-uy, ux).
            val ux = dx / dist
            val uy = dz / dist
            val ex = cx + ux * (half - dp(12f))
            val ey = cy + uy * (half - dp(12f))
            paint.color = 0xFFE63A3A.toInt()
            val path = hudPathScratch
            path.reset()
            val tipX = cx + ux * (half - dp(3f))
            val tipY = cy + uy * (half - dp(3f))
            path.moveTo(tipX, tipY)
            path.lineTo(
                ex - uy * dp(7f),
                ey + ux * dp(7f)
            )
            path.lineTo(
                ex + uy * dp(7f),
                ey - ux * dp(7f)
            )
            path.close()
            canvas.drawPath(path, paint)
        }
        val distInt = dist.toInt()
        if (distInt != markerLabelValue) {
            markerLabelValue = distInt
            markerLabelCache = distInt.toString() + "格"
        }
        val label = markerLabelCache
        textPaint.textSize = dp(12f)
        textPaint.color = 0xFFFFD9D9.toInt()
        val tw = textPaint.measureText(label)
        paint.color = 0xAA101820.toInt()
        labelRectScratch.set(
            rect.right - tw - dp(12f), rect.bottom + dp(6f),
            rect.right, rect.bottom + dp(26f)
        )
        canvas.drawRoundRect(
            labelRectScratch, 0f, 0f, paint
        )
        canvas.drawText(
            label, rect.right - tw - dp(6f),
            rect.bottom + dp(20f), textPaint
        )
        textPaint.color = Color.WHITE
    }

    /** Fallback minimap (native HUD has its own): sampled colours are
     *  approximated from terrain here since the cache lives in Renderer. */
    private fun drawMinimap(canvas: Canvas) {
        if (!state.showMinimap) return
        val rect = minimapRectInto(minimapRectScratch)
        paint.style = Paint.Style.FILL
        paint.color = 0xCC10222E.toInt()
        canvas.drawRect(
            rect.left - dp(4f), rect.top - dp(4f),
            rect.right + dp(4f), rect.bottom + dp(4f), paint
        )
        val w = state.world
        // Centre cell from Double (v6.156.0).
        val bx = kotlin.math.floor(state.pxD).toInt()
        val bz = kotlin.math.floor(state.pzD).toInt()
        val cell = rect.width() / Minimap.SIZE
        // Unified sampler (v6.4.0): minimap colours come
        // from the same pipeline as the fullscreen map
        // (hillshade, water depth, contrast, actual
        // surface), so the same place is the same colour
        // on both maps.
        val scratch = minimapSampleScratch
        if (minimapCacheWorld !== w ||
            kotlin.math.abs(bx - minimapCacheX) >=
                Minimap.STEP ||
            kotlin.math.abs(bz - minimapCacheZ) >=
                Minimap.STEP
        ) {
            minimapCacheWorld = w
            minimapCacheX = bx
            minimapCacheZ = bz
            for (dz in -Minimap.RADIUS..Minimap.RADIUS) {
                for (dx in -Minimap.RADIUS..Minimap.RADIUS) {
                    val x = bx + dx * Minimap.STEP
                    val z = bz + dz * Minimap.STEP
                    minimapColorCache[
                        (dz + Minimap.RADIUS) *
                            Minimap.SIZE +
                            (dx + Minimap.RADIUS)
                    ] = MapEngine.colorAt(
                        w, x, z, Minimap.STEP, scratch
                    )
                }
            }
        }
        for (dz in -Minimap.RADIUS..Minimap.RADIUS) {
            for (dx in -Minimap.RADIUS..Minimap.RADIUS) {
                paint.color = minimapColorCache[
                    (dz + Minimap.RADIUS) * Minimap.SIZE +
                        (dx + Minimap.RADIUS)
                ]
                val left = rect.left + (dx + Minimap.RADIUS) * cell
                val top = rect.top + (dz + Minimap.RADIUS) * cell
                canvas.drawRect(left, top, left + cell + 0.6f, top + cell + 0.6f, paint)
            }
        }
        // Player arrow.
        val cx = rect.centerX()
        val cy = rect.centerY()
        val s = kotlin.math.sin(state.yaw)
        val c = kotlin.math.cos(state.yaw)
        fun px(lx: Float, ly: Float) = cx + lx * c + ly * s
        fun py(lx: Float, ly: Float) = cy + lx * s - ly * c
        val path = hudPathScratch
        path.reset()
        path.moveTo(px(0f, dp(11f)), py(0f, dp(11f)))
        path.lineTo(px(-dp(7f), -dp(8f)), py(-dp(7f), -dp(8f)))
        path.lineTo(cx, cy)
        path.lineTo(px(dp(7f), -dp(8f)), py(dp(7f), -dp(8f)))
        path.close()
        paint.color = Color.WHITE
        canvas.drawPath(path, paint)
        textPaint.textSize = dp((12f) * Perf.fontScale(state.fontScaleIndex))
        canvas.drawText("北", rect.left + dp(11f), rect.top + dp(15f), textPaint)
    }

    /** Fallback hearts / air bubbles / hurt flash (native HUD has its own). */
    private fun drawSurvival(canvas: Canvas) {
        if (state.sleepFade > 0.01f) {
            paint.style = Paint.Style.FILL
            paint.color = android.graphics.Color.argb(
                (state.sleepFade.coerceAtMost(1f) * 255).toInt(), 0, 0, 0
            )
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        if (state.hurtFlash > 0.01f) {
            paint.style = Paint.Style.FILL
            paint.color = android.graphics.Color.argb(
                (state.hurtFlash * 82).toInt(), 200, 30, 30
            )
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        }
        if (state.inventory.creative) return
        // Original pixel icons (v6.80.0), same 185dp
        // compact rows as the native HUD.
        val nowMs = System.currentTimeMillis()
        fun pixelIcon(
            x: Float, y: Float, px: Float,
            rows: Array<String>, points: Int,
            fill: Int, light: Int
        ) {
            paint.style = Paint.Style.FILL
            // HUD pixel scan hoist (v6.270.0):
            // counts once, no indices ranges.
            val rowCount = rows.size
            var r = -1
            while (++r < rowCount) {
                val row = rows[r]
                val colCount = row.length
                var c = -1
                while (++c < colCount) {
                    val ch = row[c]
                    if (ch == '.') continue
                    paint.color = when {
                        ch == '#' -> 0xFF141419.toInt()
                        points >= 2 || (points == 1 && (c < 5 || ch == 'b')) ->
                            when (ch) { 'o' -> light; 'b' -> 0xFFF2EDE0.toInt(); else -> fill }
                        else -> 0xFF23232B.toInt()
                    }
                    canvas.drawRect(
                        x + c * px, y + r * px,
                        x + (c + 1) * px + 0.6f,
                        y + (r + 1) * px + 0.6f, paint
                    )
                }
            }
        }
        val heartRows = HEART_ROWS
        val drumRows = DRUM_ROWS
        val baseX = dp(10f)
        val pitch = dp(17.5f)
        val px = dp(1.8f)
        val pulse = if (state.health <= 6) {
            1f + 0.10f * kotlin.math.sin(nowMs / 1000.0 * 6.0).toFloat()
        } else 1f
        val shake = if (state.hurtFlash > 0.01f) {
            kotlin.math.sin(nowMs / 1000.0 * 42.0).toFloat() *
                dp(2.5f) * state.hurtFlash
        } else 0f
        for (i in 0 until 10) {
            val s = px * pulse
            pixelIcon(
                baseX + i * pitch + shake - (s - px) * 4.5f,
                dp(52f) - (s - px) * 4f, s, heartRows,
                state.health - i * 2,
                0xFFE63A3A.toInt(), 0xFFFFB3B3.toInt()
            )
        }
        val hungerPoints = Hunger.displayPoints(state.hunger)
        // Jitter phase rotation (v6.214.0): step 1.7 rad
        // per icon via angle addition, one sin+cos per
        // frame instead of ten sins.
        var jSin = 0.0
        var jCos = 1.0
        if (hungerPoints <= 6) {
            val phase = nowMs / 1000.0 * 9.0
            jSin = kotlin.math.sin(phase)
            jCos = kotlin.math.cos(phase)
        }
        for (i in 0 until 10) {
            val jitter = if (hungerPoints <= 6) {
                (jSin * dp(1.6f)).toFloat()
            } else 0f
            val nSin = jSin * -0.12884449429552464 + jCos * 0.99166481045246857
            jCos = jCos * -0.12884449429552464 - jSin * 0.99166481045246857
            jSin = nSin
            pixelIcon(
                baseX + i * pitch, dp(74f) + jitter, px,
                drumRows, hungerPoints - i * 2,
                0xFFB5651D.toInt(), 0xFFE0A458.toInt()
            )
        }
        val startX = baseX
        val cy = dp(64f)
        if (state.air < 0.999f) {
            val bubbles = kotlin.math.ceil(state.air * 10f).toInt()
            for (i in 0 until 10) {
                val cx = startX + i * pitch + dp(8f)
                val by = dp(40f)
                paint.style = Paint.Style.FILL
                paint.color = if (i < bubbles) {
                    0xCC7FD4F2.toInt()
                } else {
                    0x667FD4F2
                }
                canvas.drawCircle(cx, by, dp(8f), paint)
            }
        }
    }

    /** Pixel-bevel panel: dark translucent fill, light top edge, dark bottom edge. */
    private fun bevelPanel(canvas: Canvas, rect: RectF, fill: Int, pressed: Boolean) {
        val r = 0f // pixel square (v6.92.0)
        val shifted = bevelShiftedRect
        shifted.set(rect)
        if (pressed) shifted.offset(0f, dp(3f))
        paint.style = Paint.Style.FILL
        paint.color = 0x66000000
        bevelShadowRect.set(
            shifted.left, shifted.top + dp(4f),
            shifted.right, shifted.bottom + dp(4f)
        )
        canvas.drawRoundRect(
            bevelShadowRect, r, r, paint
        )
        paint.color = fill
        canvas.drawRoundRect(shifted, r, r, paint)
        // Top highlight + bottom shade, stepped like pixel art.
        paint.color = 0x66FFFFFF
        canvas.drawRect(shifted.left + r * 0.5f, shifted.top, shifted.right - r * 0.5f, shifted.top + dp(4f), paint)
        paint.color = 0x55000000
        canvas.drawRect(shifted.left + r * 0.5f, shifted.bottom - dp(5f), shifted.right - r * 0.5f, shifted.bottom, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2f)
        paint.color = 0xAA101820.toInt()
        canvas.drawRoundRect(shifted, r, r, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawButton(canvas: Canvas, role: TouchRole, label: String, fill: Int) {
        val rect = buttonRectInto(role, buttonRectScratch)
        val pressed = tracker.hasRole(role)
        // Pixel square button (v6.93.0, mirrors C++ HUD).
        bevelPanel(canvas, rect, fill, pressed)
        paint.alpha = 255
        val cx = rect.centerX()
        val iconCy = rect.top + rect.height() * 0.40f + if (pressed) dp(3f) else 0f
        val s = min(rect.width(), rect.height()) * 0.20f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(3f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.WHITE
        val path = hudPathScratch
        path.reset()
        when (role) {
            TouchRole.JUMP -> {
                path.moveTo(cx - s, iconCy + s * 0.5f)
                path.lineTo(cx, iconCy - s * 0.7f)
                path.lineTo(cx + s, iconCy + s * 0.5f)
            }
            TouchRole.DOWN -> {
                path.moveTo(cx - s, iconCy - s * 0.5f)
                path.lineTo(cx, iconCy + s * 0.7f)
                path.lineTo(cx + s, iconCy - s * 0.5f)
            }
            TouchRole.DIG -> { // pickaxe: arc head + handle
                path.moveTo(cx - s * 1.1f, iconCy - s * 0.2f)
                path.quadTo(cx, iconCy - s * 1.25f, cx + s * 1.1f, iconCy - s * 0.2f)
                path.moveTo(cx, iconCy - s * 0.55f)
                path.lineTo(cx - s * 0.35f, iconCy + s * 1.05f)
            }
            TouchRole.PLACE -> { // cube outline
                path.moveTo(cx, iconCy - s)
                path.lineTo(cx + s, iconCy - s * 0.45f)
                path.lineTo(cx + s, iconCy + s * 0.55f)
                path.lineTo(cx, iconCy + s * 1.05f)
                path.lineTo(cx - s, iconCy + s * 0.55f)
                path.lineTo(cx - s, iconCy - s * 0.45f)
                path.close()
                path.moveTo(cx - s, iconCy - s * 0.45f)
                path.lineTo(cx, iconCy + s * 0.05f)
                path.lineTo(cx + s, iconCy - s * 0.45f)
                path.moveTo(cx, iconCy + s * 0.05f)
                path.lineTo(cx, iconCy + s * 1.05f)
            }
            TouchRole.FLY -> { // wings
                path.moveTo(cx, iconCy - s * 0.8f)
                path.lineTo(cx, iconCy + s * 0.9f)
                path.moveTo(cx, iconCy - s * 0.3f)
                path.quadTo(cx - s * 1.3f, iconCy - s * 0.9f, cx - s * 1.25f, iconCy + s * 0.25f)
                path.moveTo(cx, iconCy - s * 0.3f)
                path.quadTo(cx + s * 1.3f, iconCy - s * 0.9f, cx + s * 1.25f, iconCy + s * 0.25f)
            }
            TouchRole.PAUSE -> {
                paint.style = Paint.Style.FILL
                canvas.drawRect(cx - s * 0.75f, iconCy - s * 0.8f, cx - s * 0.2f, iconCy + s * 0.8f, paint)
                canvas.drawRect(cx + s * 0.2f, iconCy - s * 0.8f, cx + s * 0.75f, iconCy + s * 0.8f, paint)
            }
            TouchRole.BAG -> { // backpack
                buttonIconRect.set(
                    cx - s * 0.8f, iconCy - s * 0.55f,
                    cx + s * 0.8f, iconCy + s * 0.95f
                )
                path.addRect(
                    buttonIconRect, Path.Direction.CW
                )
                path.moveTo(cx - s * 0.4f, iconCy - s * 0.55f)
                path.quadTo(cx, iconCy - s * 1.15f, cx + s * 0.4f, iconCy - s * 0.55f)
            }
            TouchRole.CRAFT -> { // hammer
                path.moveTo(cx - s * 0.9f, iconCy - s * 0.55f)
                path.lineTo(cx + s * 0.35f, iconCy - s * 0.95f)
                path.lineTo(cx + s * 0.8f, iconCy - s * 0.3f)
                path.lineTo(cx - s * 0.45f, iconCy + s * 0.1f)
                path.close()
                path.moveTo(cx - s * 0.1f, iconCy - s * 0.1f)
                path.lineTo(cx - s * 0.75f, iconCy + s * 1.0f)
            }
            else -> Unit
        }
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        textPaint.textSize = dp((if (label.length > 1) 11f else 13f) * Perf.fontScale(state.fontScaleIndex))
        canvas.drawText(
            label, cx,
            rect.bottom - dp(9f) + if (pressed) dp(3f) else 0f,
            textPaint
        )
    }

    private fun drawJoystick(canvas: Canvas) {
        // Minimal: thin ring + small round knob, no decoration.
        val cx = joyCenterX()
        val cy = joyCenterY()
        val r = joyRadius()
        val sprinting = state.sprintHeld
        paint.style = Paint.Style.FILL
        paint.color = Color.argb((joyAlpha * 31).toInt(), 16, 34, 46)
        canvas.drawCircle(cx, cy, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2f)
        paint.color = if (sprinting) {
            Color.argb((joyAlpha * 204).toInt(), 255, 138, 60)
        } else {
            Color.argb((joyAlpha * 89).toInt(), 255, 255, 255)
        }
        canvas.drawCircle(cx, cy, r, paint)
        val knobR = r * 0.30f
        val kx = cx + joyKnobX * r * 0.62f
        val ky = cy + joyKnobY * r * 0.62f
        paint.style = Paint.Style.FILL
        paint.color = if (sprinting) {
            Color.argb((joyAlpha * 140).toInt(), 255, 138, 60)
        } else {
            Color.argb((joyAlpha * 115).toInt(), 255, 255, 255)
        }
        canvas.drawCircle(kx, ky, knobR, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1.5f)
        paint.color = Color.argb((joyAlpha * 89).toInt(), 255, 255, 255)
        canvas.drawCircle(kx, ky, knobR, paint)
        paint.style = Paint.Style.FILL
        if (sprinting) {
            textPaint.textSize = dp((13f) * Perf.fontScale(state.fontScaleIndex))
            textPaint.color = 0xFFFFC46B.toInt()
            canvas.drawText("疾跑", cx, cy - r - dp(8f), textPaint)
            textPaint.color = Color.WHITE
        }
    }

    /** Experience bar above the hotbar (v1.19.0, fallback HUD). */
    private fun drawExperience(canvas: Canvas) {
        if (state.inventory.creative) return
        val first = hotbarRect(0)
        val last = hotbarRect(state.hotbar.size)
        val barH = dp(7f)
        val barY = first.top - dp(23f)
        paint.style = Paint.Style.FILL
        paint.color = 0xCC101820.toInt()
        canvas.drawRect(first.left, barY, last.right, barY + barH, paint)
        val frac = state.experience.fraction()
        if (frac > 0f) {
            paint.color = 0xFF57E84A.toInt()
            canvas.drawRect(
                first.left + dp(1f), barY + dp(1f),
                first.left + dp(1f) +
                    (last.right - first.left - dp(2f)) * frac,
                barY + barH - dp(1f), paint
            )
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1f)
        paint.color = 0xAAFFFFFF.toInt()
        canvas.drawRect(first.left, barY, last.right, barY + barH, paint)
        paint.style = Paint.Style.FILL
        textPaint.textSize =
            dp(15f * Perf.fontScale(state.fontScaleIndex))
        textPaint.color = 0xFF9FE8A8.toInt()
        if (state.experience.level != levelLabelValue) {
            levelLabelValue = state.experience.level
            levelLabelCache =
                state.experience.level.toString()
        }
        canvas.drawText(
            levelLabelCache,
            (first.left + last.right) / 2f, barY - dp(4f), textPaint
        )
        textPaint.color = Color.WHITE
    }

    private fun drawHotbar(canvas: Canvas) {
        val size = hotbarSlotSize()
        // Backing panel.
        val first = hotbarRectInto(0, hotbarFirstRect)
        val last = hotbarRectInto(
            state.hotbar.size, hotbarLastRect
        )
        val panel = hotbarPanelRect
        panel.set(
            first.left - dp(4f), height - dp(4f) - size * 1.08f - dp(4f),
            last.right + dp(4f), height.toFloat()
        )
        val idle = HudLayout.idleAlpha(
            (System.currentTimeMillis() - state.lastTouchMs) / 1000f
        )
        paint.style = Paint.Style.FILL
        paint.color = Color.argb((64 * idle).toInt(), 10, 22, 32)
        canvas.drawRect(panel, paint)
        // Index loop (v6.167.0): the last slot is the
        // backpack key (item -2), same as the old
        // appended list, without building it per frame.
        for (index in 0..state.hotbar.size) {
            val item = if (index < state.hotbar.size) {
                state.hotbar[index]
            } else {
                -2
            }
            val rect = hotbarRectInto(index, hotbarSlotRect)
            val selected = index == state.selected
            val rawHave = if (item > 0) {
                BagSlots.slotCount(
                    state.hotbar, index, state.inventory.count(item)
                )
            } else 0
            val have = rawHave
            val dimmed = item > 0 && !state.inventory.creative && have == 0
            // Classic slot (v6.117.0), classic slot (v6.118.0):
            // dark top/left, white bottom/right,
            // dark grey face. Same as every bag cell.
            paint.style = Paint.Style.FILL
            val slotA = (255 * idle).toInt()
            paint.color = Color.argb(slotA, 55, 55, 55)
            canvas.drawRect(rect, paint)
            paint.color = Color.argb(slotA, 255, 255, 255)
            canvas.drawRect(
                rect.left + dp(2f), rect.top + dp(2f),
                rect.right - dp(2f), rect.bottom - dp(2f), paint
            )
            paint.color = Color.argb(slotA, 139, 139, 139)
            canvas.drawRect(
                rect.left + dp(4f), rect.top + dp(4f),
                rect.right - dp(4f), rect.bottom - dp(4f), paint
            )
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2f)
            paint.color = if (selected) {
                Color.argb(slotA, 255, 255, 255)
            } else {
                Color.argb(slotA, 139, 139, 139)
            }
            canvas.drawRect(
                rect.left + dp(6f), rect.top + dp(6f),
                rect.right - dp(6f), rect.bottom - dp(6f), paint
            )
            paint.style = Paint.Style.FILL
            val iconRect = hotbarIconRect
            iconRect.set(
                rect.left + rect.width() * 0.10f,
                rect.top + rect.height() * 0.04f,
                rect.right - rect.width() * 0.10f,
                rect.top + rect.height() * 0.78f
            )
            val alpha = ((if (dimmed) 110 else 255) * idle).toInt()
            paint.alpha = alpha
            if (item == -2) {
                // Backpack key (v6.82.0), original icon.
                paint.color = 0xFF8A5A33.toInt()
                canvas.drawRoundRect(
                    iconRect.left + iconRect.width() * 0.14f,
                    iconRect.top + iconRect.height() * 0.18f,
                    iconRect.right - iconRect.width() * 0.14f,
                    iconRect.bottom,
                    0f, 0f, paint
                )
                paint.color = 0xFF6E4525.toInt()
                canvas.drawRect(
                    iconRect.left + iconRect.width() * 0.28f,
                    iconRect.top + iconRect.height() * 0.48f,
                    iconRect.right - iconRect.width() * 0.28f,
                    iconRect.bottom - iconRect.height() * 0.14f,
                    paint
                )
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(2.5f)
                paint.color = 0xFFE3B84A.toInt()
                canvas.drawRect(
                    iconRect.left + iconRect.width() * 0.28f,
                    iconRect.top + iconRect.height() * 0.48f,
                    iconRect.right - iconRect.width() * 0.28f,
                    iconRect.bottom - iconRect.height() * 0.14f,
                    paint
                )
                paint.style = Paint.Style.FILL
            } else if (item > 0 && have > 0) {
                Textures.drawBlockIcon(canvas, iconRect, item, paint)
            }
            paint.alpha = 255
            if (Enchants.isVariant(item)) {
                // Gold diamond(s): one per enchantment (v1.34.0).
                paint.color = 0xFFF2C230.toInt()
                val marks = if (Enchants.isDual(item)) 2 else 1
                for (i in 0 until marks) {
                    val mx = rect.left + dp(11f) + i * dp(14.4f)
                    val my = rect.top + dp(11f)
                    val path = hotbarMarkPath
                    path.reset()
                    path.moveTo(mx, my - dp(6f))
                    path.lineTo(mx + dp(6f), my)
                    path.lineTo(mx, my + dp(6f))
                    path.lineTo(mx - dp(6f), my)
                    path.close()
                    canvas.drawPath(path, paint)
                }
            }
            // Name under the icon.
            textPaint.textSize = dp((10f) * Perf.fontScale(state.fontScaleIndex))
            textPaint.color = Color.WHITE
            textPaint.alpha = alpha
            canvas.drawText(
                if (item == -2) "背包" else if (item > 0 && have > 0) {
                    Items.name(item)
                } else "",
                rect.centerX(), rect.bottom - dp(4f), textPaint
            )
            textPaint.alpha = 255
            // Count badge, top-right corner, clear of the block.
            val countText = if (item <= 0 || have <= 0) "" else Inventory.countLabel(have, state.inventory.creative).removePrefix("×")
            textPaint.textSize = dp((13f) * Perf.fontScale(state.fontScaleIndex))
            val badgeW = textPaint.measureText(countText) + dp(9f)
            val badge = hotbarBadgeRect
            badge.set(
                rect.right - badgeW + dp(3f), rect.top - dp(3f),
                rect.right + dp(3f), rect.top + dp(17f)
            )
            paint.color = 0xCC101820.toInt()
            canvas.drawRoundRect(badge, 0f, 0f, paint)
            textPaint.color = if (dimmed) 0xFFFF9A8A.toInt() else 0xFFFFD98A.toInt()
            canvas.drawText(countText, badge.centerX(), badge.bottom - dp(4.5f), textPaint)
            textPaint.color = Color.WHITE
            // Durability bar for tools.
            val frac = state.durability.fraction(item)
            if (frac >= 0f && !state.inventory.creative) {
                paint.color = 0xAA0A1620.toInt()
                canvas.drawRect(
                    rect.left + dp(4f), rect.bottom - dp(6f),
                    rect.right - dp(4f), rect.bottom - dp(2f), paint
                )
                paint.color = when {
                    frac > 0.45f -> 0xFF57B84A.toInt()
                    frac > 0.18f -> 0xFFF2C230.toInt()
                    else -> 0xFFE63A3A.toInt()
                }
                canvas.drawRect(
                    rect.left + dp(4.5f), rect.bottom - dp(5.5f),
                    rect.left + dp(4.5f) + (rect.width() - dp(9f)) * frac,
                    rect.bottom - dp(2.5f), paint
                )
            }
        }
    }
}
