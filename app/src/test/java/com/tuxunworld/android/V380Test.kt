package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v3.8.0 roadmap stage 4: device-feedback clear-out.
 * Settings fling + bottom padding + plain wording,
 * chest touch sizes, map no bitmap swap mid-gesture,
 * Double teleport/capsule at far coordinates, ice
 * contrast, mansion/pattern acceptance guards.
 */
class V380Test {

    private fun src(path: String): String {
        val roots = listOf(
            File("app/src/main/java/com/tuxunworld/android"),
            File("repo/app/src/main/java/com/tuxunworld/android"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" +
                    "app/src/main/java/com/tuxunworld/android"
            )
        )
        for (r in roots) {
            val f = File(r, path)
            if (f.exists()) return f.readText()
        }
        // CI runs from the repo root module dir.
        return File(
            "src/main/java/com/tuxunworld/android/$path"
        ).readText()
    }

    private fun cpp(): String {
        val home = System.getProperty("user.home")
        val candidates = listOf(
            File("app/src/main/cpp/tuxunui.cpp"),
            File("repo/app/src/main/cpp/tuxunui.cpp"),
            File("src/main/cpp/tuxunui.cpp"),
            File(
                "$home/workspace/tuxunworld-project/repo/" +
                    "app/src/main/cpp/tuxunui.cpp"
            )
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun flingVelocityAndDecay() {
        // Slow release: no glide. Fast flick up: capped.
        assertEquals(0f, PanelFling.releaseVelocity(-5f, 100), 0f)
        assertEquals(0f, PanelFling.releaseVelocity(-100f, 0), 0f)
        val v = PanelFling.releaseVelocity(-120f, 60)
        assertEquals(2000f, v, 1f)
        assertEquals(
            PanelFling.MAX_VELOCITY,
            PanelFling.releaseVelocity(-900f, 50), 0f
        )
        // Glide decays and stops; ends clamp hard.
        var scroll = 0f
        var vel = 2000f
        repeat(240) {
            val r = PanelFling.step(scroll, vel, 1f / 60f, 5000f)
            scroll = r[0]; vel = r[1]
        }
        assertEquals(0f, vel, 0f)
        assertTrue(scroll in 300f..900f)
        val atEnd = PanelFling.step(990f, 2000f, 0.1f, 1000f)
        assertEquals(1000f, atEnd[0], 0f)
        assertEquals(0f, atEnd[1], 0f)
        val atTop = PanelFling.step(10f, -2000f, 0.1f, 1000f)
        assertEquals(0f, atTop[0], 0f)
        assertEquals(0f, atTop[1], 0f)
    }

    @Test
    fun settingsFlingWiringAndBottomPad() {
        val ui = cpp()
        assertTrue(ui.contains("gPanelFlingVel"))
        assertTrue(ui.contains("std::exp(-3.2f * dt)"))
        assertTrue(ui.contains("return h + dp(44);"))
        assertTrue(ui.contains("dp(58)};"))
        assertEquals(44f, SettingsLayout.BOTTOM_PAD, 0f)
        // Last row fully visible above the footer at max
        // scroll on a short viewport.
        val rows = List(14) { 62f }
        val content = SettingsLayout.contentHeight(rows)
        val viewport = 300f
        val maxScroll = SettingsLayout.maxScroll(content, viewport)
        val lastBottom = content - SettingsLayout.BOTTOM_PAD
        assertTrue(
            SettingsLayout.rowFullyVisible(
                lastBottom, maxScroll, viewport
            )
        )
    }

    @Test
    fun settingsPlainWording() {
        val main = src("MainActivity.kt")
        for (label in listOf(
            "能看多远（区块）", "方块看多远（区块）",
            "画面清晰度", "边缘平滑（重启生效）",
            "光影效果", "快速生成地形（关掉更慢但更稳）",
            "远处地形省电简化", "上下滑动看更多"
        )) {
            assertTrue(label, main.contains(label))
        }
        // Old jargon labels are gone from settings rows.
        assertFalse(main.contains("\"视距（区块）\""))
        assertFalse(main.contains("\"渲染距离（区块）\""))
        assertFalse(main.contains("\"渲染分辨率"))
        assertFalse(main.contains("\"抗锯齿"))
        // Fallback page: single scroller, screen-sized.
        assertTrue(main.contains("dm.heightPixels - dp(190)"))
        assertFalse(main.contains("dp(520), dp(360)"))
    }

    @Test
    fun chestTouchSizesAndHighlight() {
        val main = src("MainActivity.kt")
        assertTrue(main.contains("dp(88), dp(48)"))
        assertTrue(main.contains("dp(100), dp(48)"))
        assertTrue(main.contains(".coerceAtLeast(48)"))
        assertFalse(
            main.contains("selected = t.cursor?.item == stack.item")
        )
        // Left bag / right chest and swap semantics stay.
        val inv = Inventory()
        inv.add(Blocks.STONE, 64)
        val chest = MutableList(ChestStore.SLOTS) {
            SlotStack.EMPTY
        }
        chest[0] = SlotStack(Blocks.DIRT, 10)
        val t = ChestTransfer(inv, chest)
        assertTrue(t.clickChest(0))          // pick dirt
        assertTrue(t.clickBag(Blocks.STONE)) // swap into bag
        assertEquals(Blocks.STONE, t.cursor?.item)
        assertTrue(t.clickChest(1))          // put stone down
        assertEquals(
            SlotStack(Blocks.STONE, 64), chest[1]
        )
        assertEquals(10, inv.count(Blocks.DIRT))
    }

    @Test
    fun mapNoRenderMidGesture() {
        val map = src("MapView.kt")
        assertTrue(map.contains("if (!scaling) scheduleRender()"))
        assertTrue(map.contains("if (wasDragging) scheduleRender()"))
        // Drag move no longer schedules per frame.
        val moveBlock = map.substringAfter("ACTION_MOVE")
            .substringBefore("ACTION_POINTER_UP")
        assertFalse(moveBlock.contains("scheduleRender()"))
    }

    @Test
    fun farCoordinateDoublePaths() {
        val main = src("MainActivity.kt")
        assertTrue(main.contains("state.pxD = tx + 0.5"))
        assertTrue(main.contains("tx - state.pxD"))
        assertTrue(main.contains("state.pxD, state.py, state.pzD"))
        // Capsule coordinates exact near ten million.
        val text = InfoCapsule.text(
            9999999.6, 62f, -9999999.6, 60f, true,
            "上午", 0, true, false
        )
        assertTrue(text.startsWith("9999999, 62, -9999999"))
        // Floating origin stays precise at the same range.
        val rel = ChunkPipeline.relativeCoord(9999999.6)
        assertTrue(rel in 0f..512f)
    }

    @Test
    fun modeSwitchAndTeleportRulesStay() {
        assertTrue(MapTeleport.canTeleport(true))
        assertFalse(MapTeleport.canTeleport(false))
        val toSurvival = ModeSwitch.toggle(true, fly = true)
        assertFalse(toSurvival.creative)
        assertFalse(toSurvival.fly)
        assertTrue(toSurvival.fallProtect)
        assertFalse(ModeSwitch.canSwitch(lanGuest = true))
    }

    @Test
    fun iceBlueLowContrast() {
        val tex = src("Textures.kt")
        assertTrue(tex.contains("c.noisy(148, 204, 242, 6, r)"))
        assertTrue(tex.contains("argb(188, 224, 248)"))
        assertFalse(tex.contains("argb(208, 236, 252)"))
        // Map/minimap ice colour stays recognisably blue.
        val c = Blocks.color(Blocks.ICE)
        val r = (c shr 16) and 0xFF
        val b = c and 0xFF
        assertTrue(b > r + 40)
    }

    @Test
    fun mansionAndPatternAcceptanceGuards() {
        for (variant in 0..2) {
            val plan = Mansion.plan(variant)
            assertTrue(plan.rooms.size >= 40)
            assertTrue(plan.chests.size in 18..26)
            assertTrue(plan.chests.all { it.tier in 0..3 })
        }
        assertEquals(73, Mansion.W)
        assertEquals(53, Mansion.D)
        assertEquals(34, Mansion.MAIN_HEIGHT)
        assertEquals(46, Mansion.TOWER_HEIGHT)
        // Ring line width 165, bars at +/-165 meeting ring.
        assertEquals(165, GiantPattern.OUTER_R -
            GiantPattern.INNER_R)
        assertTrue(GiantPattern.inBand(0, 165))
        assertTrue(GiantPattern.inBand(0, -165))
        assertTrue(GiantPattern.inBand(GiantPattern.OUTER_R, 0))
        assertFalse(GiantPattern.inBand(0, 0))
        assertFalse(GiantPattern.inBand(0, 500))
        // Spawn-region centre lands in the annulus.
        val c = GiantPattern.center(0, 0, 0.5f, 0.5f, 0, 0)
        val d = kotlin.math.hypot(
            c[0].toDouble(), c[1].toDouble()
        )
        assertTrue(
            d in GiantPattern.SPAWN_MIN_DIST.toDouble()..
                GiantPattern.SPAWN_MAX_DIST.toDouble()
        )
        // Recognisable at minimum map zoom cell.
        assertTrue(
            GiantPattern.mapCoverage(
                c[0] + GiantPattern.OUTER_R, c[1], 128, c[0], c[1]
            )
        )
    }

    @Test
    fun versionGuard() {
        val home = System.getProperty("user.home")
        val candidates = listOf(
            File("app/build.gradle.kts"),
            File("repo/app/build.gradle.kts"),
            File("build.gradle.kts"),
            File(
                "$home/workspace/tuxunworld-project/repo/" +
                    "app/build.gradle.kts"
            )
        )
        val gradle = candidates.first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 291"))
        assertTrue(gradle.contains("versionName = \"6.140.0\""))
    }
}
