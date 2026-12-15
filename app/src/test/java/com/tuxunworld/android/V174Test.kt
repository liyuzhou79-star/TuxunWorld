package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v1.74.0: inventory array rebuild (four fixed zones, only
 * the array scrolls), selection display follows the tapped
 * cell, map pinch zoom anchored at the fingers with finer
 * detail, creative/survival switching in game, and creative
 * map teleport with confirmation. Chunk goldens prove the
 * terrain formulas stayed frozen.
 */
class V174Test {

    private fun overlaps(a: FloatArray, b: FloatArray): Boolean =
        a[0] < b[0] + b[2] && b[0] < a[0] + a[2] &&
            a[1] < b[1] + b[3] && b[1] < a[1] + a[3]

    @Test
    fun bagCellsAlignedAndNeverOverlap() {
        for (screenW in listOf(640f, 800f, 920f, 1200f)) {
            for (font in Perf.FONT_SCALES) {
                val panelW = BagLayout.panelW(screenW)
                val contentW = BagLayout.contentW(panelW)
                val cols = BagLayout.cols(contentW)
                assertTrue(cols in 8..16)
                val pitch = BagLayout.cellPitch(contentW)
                // Square cells, icon large inside the cell.
                val first = BagLayout.cellRect(0, 0f, contentW, font)
                assertEquals(first[2], first[3], 0.01f)
                assertTrue(
                    BagLayout.iconSize(first[2]) >= first[2] * 0.85f
                )
                val rects = (0 until 132).map {
                    BagLayout.cellRect(it, 0f, contentW, font)
                }
                for (i in rects.indices) {
                    // Row/column alignment on the pitch grid.
                    val col = i % cols
                    val row = i / cols
                    assertEquals(
                        BagLayout.SIDE_PAD + col * pitch + 3f,
                        rects[i][0], 0.01f
                    )
                    assertEquals(
                        BagLayout.gridY(font) + row * pitch + 3f,
                        rects[i][1], 0.01f
                    )
                    for (j in i + 1 until rects.size) {
                        assertFalse(
                            "cells $i/$j overlap w=$screenW",
                            overlaps(rects[i], rects[j])
                        )
                    }
                }
            }
        }
    }

    @Test
    fun bagZonesSeparatedAtEveryFont() {
        for (screenH in listOf(320f, 360f, 412f, 640f, 900f)) {
            for (font in Perf.FONT_SCALES) {
                val panelH = BagLayout.panelH(screenH)
                // Title band ends before the mode zone.
                assertTrue(BagLayout.modeY() >= BagLayout.TITLE_H)
                val modeBottom = BagLayout.modeY() +
                    BagLayout.modeH(font, panelH)
                assertTrue(modeBottom <= BagLayout.tabsY(font, panelH))
                val tabsBottom = BagLayout.tabsY(font, panelH) +
                    BagLayout.tabsH(font, panelH)
                assertTrue(tabsBottom <= BagLayout.gridY(font, panelH))
                val gridBottom = BagLayout.gridY(font, panelH) +
                    BagLayout.gridH(panelH, font)
                assertTrue(
                    "grid/info overlap h=$screenH font=$font",
                    gridBottom <= BagLayout.infoY(panelH, font)
                )
                val infoBottom = BagLayout.infoY(panelH, font) +
                    BagLayout.infoH(font, panelH)
                assertTrue(
                    infoBottom <= BagLayout.hotbarY(panelH, font)
                )
                val hotbarBottom = BagLayout.hotbarY(panelH, font) +
                    BagLayout.hotbarH(font, panelH)
                assertTrue(hotbarBottom <= BagLayout.footerY(panelH))
                assertTrue(
                    BagLayout.footerY(panelH) +
                        BagLayout.FOOTER_H <= panelH + 0.01f
                )
                // Array viewport stays usable even when short.
                assertTrue(BagLayout.gridH(panelH, font) >= 48f)
            }
        }
    }

    @Test
    fun bagScrollClampedAndHotbarFixed() {
        val contentW = BagLayout.contentW(BagLayout.panelW(800f))
        val panelH = BagLayout.panelH(360f)
        for (font in Perf.FONT_SCALES) {
            val max = BagLayout.maxScroll(132, contentW, panelH, font)
            assertTrue(max > 0f)
            assertEquals(
                0f,
                BagLayout.clampScroll(-50f, 132, contentW, panelH, font),
                0.01f
            )
            assertEquals(
                max,
                BagLayout.clampScroll(99999f, 132, contentW, panelH, font),
                0.01f
            )
            // Small categories fit without scrolling.
            assertEquals(
                0f, BagLayout.maxScroll(10, contentW, panelH, font), 0.01f
            )
            // Hotbar slots never overlap and fit the content.
            val slots = (0 until 12).map {
                BagLayout.hotbarRect(it, contentW, panelH, font)
            }
            for (i in slots.indices) {
                assertTrue(slots[i][0] >= BagLayout.SIDE_PAD)
                assertTrue(
                    slots[i][0] + slots[i][2] <=
                        BagLayout.SIDE_PAD + contentW + 0.01f
                )
                for (j in i + 1 until slots.size) {
                    assertFalse(overlaps(slots[i], slots[j]))
                }
            }
            // Name/tab text fits its slot/tab at this font.
            assertTrue(
                BagLayout.hotbarNameH(contentW, font) <=
                    contentW / 12f * 0.24f + 0.01f
            )
            assertTrue(
                BagLayout.tabTextH(contentW, font) <=
                    contentW / 4f * 0.16f + 0.01f
            )
        }
    }

    @Test
    fun selectionFollowsTappedCell() {
        val sel = BagSelection()
        // Holding stone (3): opening shows stone, no pick.
        sel.open(Blocks.STONE)
        assertEquals(Blocks.STONE, sel.info)
        assertEquals(-1, sel.selected)
        // Tapping other cells moves info + pick immediately;
        // it never sticks on the held stone.
        sel.clickItem(Blocks.PLANKS)
        assertEquals(Blocks.PLANKS, sel.info)
        assertEquals(Blocks.PLANKS, sel.selected)
        sel.clickItem(Items.WOOD_PICK)
        assertEquals(Items.WOOD_PICK, sel.info)
        assertEquals(Items.WOOD_PICK, sel.selected)
        // Tapping the same cell again unpicks, info stays.
        sel.clickItem(Items.WOOD_PICK)
        assertEquals(Items.WOOD_PICK, sel.info)
        assertEquals(-1, sel.selected)
        // Category switch clears the pick, info stays truthful.
        sel.clickItem(Blocks.GLASS)
        sel.categoryChanged()
        assertEquals(-1, sel.selected)
        assertEquals(Blocks.GLASS, sel.info)
        // Reopening resets to the newly held item.
        sel.open(Blocks.DIRT)
        assertEquals(Blocks.DIRT, sel.info)
        assertEquals(-1, sel.selected)
    }

    @Test
    fun hotbarSwapDisplayConsistent() {
        val sel = BagSelection()
        val hotbar = Blocks.HOTBAR.map { it.toInt() }
        sel.open(hotbar[2]) // holding stone
        sel.clickItem(Blocks.GLASS)
        val next = sel.clickHotbar(2, hotbar)!!
        // Only the tapped slot changed; info shows glass.
        assertEquals(Blocks.GLASS, next[2])
        for (i in hotbar.indices) {
            if (i != 2) assertEquals(hotbar[i], next[i])
        }
        assertEquals(Blocks.GLASS, sel.info)
        assertEquals(-1, sel.selected)
        // Every slot name resolves to its own item (no shared
        // stone/stick fallback in the display data).
        for (item in next) {
            assertTrue(Items.name(item).isNotEmpty())
            assertFalse(Items.name(item) == "物品")
        }
        assertEquals("玻璃", Items.name(next[2]))
        assertEquals("草方块", Items.name(next[0]))
        // No pick: tapping a slot shows that slot's item.
        assertNull(sel.clickHotbar(0, next))
        assertEquals(next[0], sel.info)
        assertNull(sel.clickHotbar(99, next))
    }

    @Test
    fun mapZoomAnchorInvariant() {
        val cases = listOf(
            floatArrayOf(100f, -50f, 0.55f, 1.4f, 300f, 200f),
            floatArrayOf(4146f, -5099f, 0.1f, 0.045f, 700f, 60f),
            floatArrayOf(-20f, 30f, 3.2f, 0.8f, 0f, 360f),
            floatArrayOf(0f, 0f, 0.5f, 0.5f, 400f, 180f)
        )
        for (c in cases) {
            val before = MapZoom.worldAt(
                c[0], c[1], c[2], c[4], c[5], 800f, 360f
            )
            val centre = MapZoom.anchoredCenter(
                c[0], c[1], c[2], c[3], c[4], c[5], 800f, 360f
            )
            val after = MapZoom.worldAt(
                centre[0], centre[1], c[3], c[4], c[5], 800f, 360f
            )
            assertEquals(before[0], after[0], 0.01f)
            assertEquals(before[1], after[1], 0.01f)
        }
        // Finer detail cells, still bounded.
        assertEquals(2, MapView.cellBlocks(3.2f))
        assertTrue(MapView.cellBlocks(0.55f) <= 16)
        // Reachable floor scales (v5.6.0): span is
        // capped at MAX_SPAN_BLOCKS per width.
        assertTrue(
            MapView.gridCells(
                2400, 2400f / MapView.MAX_SPAN_BLOCKS
            ) <= MapView.MAX_GRID + 2
        )
        assertTrue(
            MapView.gridCells(1080, MapView.MIN_SCALE) <=
                MapView.MAX_GRID + 2
        )
        // Shading bounded and monotone in height.
        assertTrue(MapZoom.shade(15, 0, 15) in 0.72f..1.28f)
        assertTrue(
            MapZoom.shade(90, 10, 15) > MapZoom.shade(16, 0, 15)
        )
        assertTrue(
            MapZoom.shade(0, 0, 15) < MapZoom.shade(15, 0, 15)
        )
    }

    @Test
    fun modeSwitchRules() {
        assertTrue(ModeSwitch.canSwitch(lanGuest = false))
        assertFalse(ModeSwitch.canSwitch(lanGuest = true))
        // Creative -> survival while flying: flight off,
        // fall protection granted.
        val toSurvival = ModeSwitch.toggle(creative = true, fly = true)
        assertFalse(toSurvival.creative)
        assertFalse(toSurvival.fly)
        assertTrue(toSurvival.fallProtect)
        // Survival -> creative: immediate, flight state kept.
        val toCreative = ModeSwitch.toggle(creative = false, fly = false)
        assertTrue(toCreative.creative)
        assertFalse(toCreative.fly)
        assertFalse(toCreative.fallProtect)
        assertTrue(
            ModeSwitch.label(true, false).contains("创造")
        )
        assertTrue(
            ModeSwitch.label(false, true).contains("不能切换")
        )
        // Mode survives a save-meta round trip (existing field).
        val meta = SaveMeta(creative = true)
        assertTrue(meta.creative)
    }

    @Test
    fun teleportRulesAndLanding() {
        assertTrue(MapTeleport.canTeleport(creative = true))
        assertFalse(MapTeleport.canTeleport(creative = false))
        // Dry land: one above terrain.
        assertEquals(
            41.01f, MapTeleport.landingY(40, -1, World.SEA), 0.01f
        )
        // Building top higher than terrain wins.
        assertEquals(
            61.01f, MapTeleport.landingY(40, 60, World.SEA), 0.01f
        )
        // Ocean: never below the water surface.
        assertEquals(
            World.SEA + 1.01f,
            MapTeleport.landingY(4, -1, World.SEA), 0.01f
        )
        // High peak landing stays above the peak.
        assertTrue(
            MapTeleport.landingY(300, -1, World.SEA) > 300f
        )
    }

    @Test
    fun nativeAndMapSourceGuards() {
        val root = listOf(
            File("app/src/main/cpp/tuxunui.cpp"),
            File("repo/app/src/main/cpp/tuxunui.cpp")
        ).firstOrNull { it.exists() } ?: return
        val cpp = root.readText()
        // Four-zone bag: array clipped to its viewport, icon
        // enlarged, no stone fallback tile.
        assertTrue(cpp.contains("bagGridY()"))
        assertTrue(cpp.contains("ROW_ITEM) continue"))
        assertTrue(cpp.contains("0.88f"))
        assertFalse(cpp.contains("default: return 3;"))
        val main = File(
            root.parentFile.parentFile,
            "java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        // Hotbar names are per-slot dynamic text; selection
        // resets on open; teleport needs confirmation.
        assertTrue(main.contains("dyn1 = dyn.add(itemName(item))"))
        assertTrue(main.contains("bagSel.open("))
        assertTrue(main.contains("confirmMapTeleport"))
        assertTrue(main.contains("toggleMode()"))
        val map = File(
            root.parentFile.parentFile,
            "java/com/tuxunworld/android/MapView.kt"
        ).readText()
        assertTrue(map.contains("MapZoom.anchoredCenter"))
        assertTrue(map.contains("ACTION_POINTER_UP"))
        assertTrue(map.contains("onTeleportRequest"))
        assertTrue(abs(MapView.MAX_SCALE - 3.2f) < 0.01f)
    }

    @Test
    fun detailShrinkStepsRingByRing() {
        // v1.80.0 semantic change: no shrink stepping;
        // the setting applies immediately at any height.
        val c = DetailRadiusController()
        assertEquals(8, c.update(8, 8, 0f, 80f, true, 0L))
        assertEquals(8, c.update(8, 8, 200f, 80f, true, 100L))
        assertEquals(8, c.update(8, 8, 200f, 10f, true, 300L))
        // Far pace: budget up, priority behind near work
        // (100+dist) but no longer last in the queue.
        assertEquals(4, ChunkPipeline.FAR_PER_FRAME)
        assertTrue(
            ChunkPipeline.farPriority(2) >
                ChunkPipeline.priority(9, urgent = false)
        )
        assertTrue(ChunkPipeline.farPriority(32) < 500)
        // Compact bag zones: full height at 640, shrunk short.
        assertEquals(1f, BagLayout.compact(640f), 0.001f)
        assertTrue(BagLayout.compact(312f) < 0.6f)
        assertTrue(
            BagLayout.gridH(312f, 1.3f) >= 48f
        )
    }

    @Test
    fun glWorldStateAndCameraSanitize() {
        // State contract re-asserted before world draws.
        assertTrue(GlWorldState.DEPTH_TEST)
        assertTrue(GlWorldState.DEPTH_WRITE)
        assertFalse(GlWorldState.BLEND)
        assertFalse(GlWorldState.SCISSOR)
        assertFalse(GlWorldState.CULL_FACE)
        assertTrue(GlWorldState.COLOR_WRITE)
        assertEquals(0, GlWorldState.FRAMEBUFFER)
        // Enter / re-enter / new world: bad saved angles
        // can never make the MVP non-finite.
        assertEquals(0.6f, GlWorldState.sanitizeYaw(Float.NaN), 0.001f)
        assertEquals(
            0.6f,
            GlWorldState.sanitizeYaw(Float.POSITIVE_INFINITY),
            0.001f
        )
        assertTrue(
            abs(GlWorldState.sanitizeYaw(20f)) <= Math.PI.toFloat()
        )
        assertEquals(
            -0.08f, GlWorldState.sanitizePitch(Float.NaN), 0.001f
        )
        assertEquals(
            1.55f, GlWorldState.sanitizePitch(9f), 0.001f
        )
        assertEquals(
            -1.55f, GlWorldState.sanitizePitch(-9f), 0.001f
        )
        assertEquals(
            1.78f, GlWorldState.sanitizeAspect(0, 0), 0.001f
        )
        assertEquals(
            2f, GlWorldState.sanitizeAspect(2400, 1200), 0.001f
        )
        assertEquals(
            72f,
            GlWorldState.sanitizeFov(true, Float.NaN), 0.001f
        )
        // Renderer applies the reset + sanitize verbatim.
        val root = listOf(
            File("app/src/main/java/com/tuxunworld/android/Renderer.kt"),
            File("repo/app/src/main/java/com/tuxunworld/android/Renderer.kt")
        ).firstOrNull { it.exists() } ?: return
        val r = root.readText()
        assertTrue(r.contains("resetGlWorldState()"))
        assertTrue(r.contains("GL_SCISSOR_TEST"))
        assertTrue(r.contains("GL_CULL_FACE"))
        assertTrue(r.contains("glBindFramebuffer"))
        assertTrue(r.contains("sanitizePitch(state.pitch)"))
        assertTrue(r.contains("markMeshedNeighboursDirty"))
        // Diag line carries camera/fog fields.
        val line = DiagLog.renderLine(
            "19:28:25", 61f, 4603f, 36f, 1882f,
            16, 16, 16, 899, 899, 0, 0, 305, 437, 282387,
            95, 523, 0, 12, 0, 0, false,
            0.6f, -0.08f, 2.22f, 250f, 0
        )
        assertTrue(line.contains("yaw=0.60"))
        assertTrue(line.contains("fogEnd=250"))
        assertTrue(line.contains("faces=282387"))
    }

        @Test
    fun largeRadiusFpsLod() {
    // v1.80.0 semantic change: render distance is the
    // promised full-detail radius; altitude/fps/legacy
    // auto-simplify no longer shrink it. Assertions
    // below replace the old cap expectations.
        assertEquals(
            16, DetailScale.targetRadius(16, 16, 0f, 142f, true)
        )
        assertEquals(
            16, DetailScale.targetRadius(16, 16, 0f, 61f, true)
        )
        assertEquals(
            16, DetailScale.targetRadius(16, 16, 0f, 40f, true)
        )
        assertEquals(
            8, DetailScale.targetRadius(8, 8, 0f, 40f, true)
        )
        assertEquals(
            16, DetailScale.targetRadius(16, 16, 0f, 40f, false)
        )
        assertEquals(
            16, DetailScale.targetRadius(16, 16, 0f, 0f, true)
        )
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var h = 1469598103934665603L
            for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = d[(y * World.CHUNK + lz) *
                            World.CHUNK + lx].toLong()
                        h = (h xor b) * 1099511628211L
                    }
                }
            }
            return h
        }
        data class Gold(
            val seed: Long, val ver: Int, val ex: Boolean,
            val cx: Int, val cz: Int, val hash: Long
        )
        val gold = listOf(
            Gold(12345L, 10, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 10, true, 3, -2, 1618150181438637459L),
            Gold(999L, 10, true, 12, 9, -6828419324046044977L),
            Gold(777L, 9, true, 0, 0, -6783223925238550732L),
            Gold(42L, 7, false, 0, 0, 1497240471024225427L),
            Gold(42L, 4, false, -5, 4, -7346010730458898776L),
            Gold(42L, 1, false, 0, 0, 2091421538862123017L)
        )
        for (g in gold) {
            val w = World(g.seed, g.ver, g.ex, 0.3f)
            assertEquals(
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }
}
