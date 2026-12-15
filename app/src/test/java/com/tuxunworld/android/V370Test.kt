package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v3.7.0 roadmap stage 3: unified Fluid engine. Water
 * fast and far, lava slow short viscous; fall first,
 * BFS to the nearest drop, levelling, cut-source
 * retreat, two-source regeneration, water/lava
 * encounter, current push and buoyancy, smoothed
 * surface corners in both meshers.
 */
class V370Test {

    private class Grid {
        val map = HashMap<Triple<Int, Int, Int>, Int>()
        fun set(x: Int, y: Int, z: Int, b: Int) {
            map[Triple(x, y, z)] = b
        }
        fun get(x: Int, y: Int, z: Int): Int =
            map[Triple(x, y, z)] ?: Blocks.AIR
        fun floor(y: Int, range: IntRange = -8..8) {
            for (x in range) for (z in range) {
                set(x, y, z, Blocks.STONE)
            }
        }
        fun apply(changes: List<IntArray>) {
            for (c in changes) set(c[0], c[1], c[2], c[3])
        }
        fun fluidCells(): List<Triple<Int, Int, Int>> =
            map.entries.filter { Fluid.isFluid(it.value) }
                .map { it.key }
                .sortedWith(
                    compareBy({ it.second }, { it.first }, { it.third })
                )
        /** Renderer-like ticks: every fluid cell steps. */
        fun run(ticks: Int) {
            repeat(ticks) {
                for ((x, y, z) in fluidCells()) {
                    apply(Fluid.step(x, y, z, ::get))
                }
            }
        }
    }

    private fun source(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/tuxunworld/android/$name"),
            File("app/src/main/java/com/tuxunworld/android/$name"),
            File(
                "repo/app/src/main/java/com/tuxunworld/" +
                    "android/$name"
            )
        )
        return candidates.first { it.exists() }.readText()
    }

    private fun cppSource(): String {
        val candidates = listOf(
            File("src/main/cpp/chunk_mesher_core.h"),
            File("app/src/main/cpp/chunk_mesher_core.h"),
            File("repo/app/src/main/cpp/chunk_mesher_core.h")
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun paramsAndNewIds() {
        // Water fast/far, lava slow/short/viscous.
        assertTrue(
            Fluid.tickSeconds(Fluid.Kind.LAVA) >
                Fluid.tickSeconds(Fluid.Kind.WATER) * 3f
        )
        assertTrue(
            Fluid.tickCells(Fluid.Kind.LAVA) <
                Fluid.tickCells(Fluid.Kind.WATER)
        )
        assertTrue(
            Fluid.eventBudget(Fluid.Kind.LAVA) <
                Fluid.eventBudget(Fluid.Kind.WATER)
        )
        assertEquals(8, Fluid.sourceLevel(Fluid.Kind.WATER))
        assertEquals(4, Fluid.sourceLevel(Fluid.Kind.LAVA))
        assertEquals(3, Fluid.maxFlowLevel(Fluid.Kind.LAVA))
        assertEquals(Blocks.FLOW_LAVA_1, 310)
        assertEquals(Blocks.COBBLESTONE, 313)
        for (lvl in 1..3) {
            val b = Fluid.blockForLevel(Fluid.Kind.LAVA, lvl)
            assertEquals(lvl, Fluid.level(b))
            assertTrue(Fluid.isLava(b))
            assertFalse(b in Blocks.PLACEABLE)
            assertEquals("流动熔岩", Blocks.NAMES[b])
            assertFalse(Blocks.isSolid(b))
            assertTrue(Blocks.isTransparent(b))
            assertEquals(null, Drops.yieldFor(b))
            assertEquals(
                Textures.tileFor(Blocks.LAVA, 2),
                Textures.tileFor(b, 2)
            )
        }
        assertEquals(Blocks.LAVA, Fluid.blockForLevel(Fluid.Kind.LAVA, 4))
        assertTrue(Blocks.COBBLESTONE in Blocks.PLACEABLE)
        assertEquals("圆石", Blocks.NAMES[Blocks.COBBLESTONE])
        assertTrue(Blocks.isSolid(Blocks.COBBLESTONE))
        assertEquals(
            Blocks.COBBLESTONE, Drops.yieldFor(Blocks.COBBLESTONE)
        )
        // Old ids frozen for old saves.
        assertEquals(10, Blocks.WATER)
        assertEquals(92, Blocks.LAVA)
        assertEquals(106, Blocks.FLOW_WATER_1)
    }

    @Test
    fun breachRunsForTheGap() {
        val g = Grid()
        g.floor(9)
        // A drop three cells east: floor missing there.
        g.set(3, 9, 0, Blocks.AIR)
        g.set(0, 10, 0, Blocks.WATER)
        val changes = Fluid.step(0, 10, 0, g::get)
        // Only toward the drop, not uphill in every
        // direction (the old engine spread all four).
        assertEquals(1, changes.size)
        assertEquals(1, changes[0][0])
        assertEquals(0, changes[0][2])
        assertEquals(
            WaterFlow.blockForLevel(7), changes[0][3]
        )
        assertEquals(
            3,
            Fluid.dropDistance(
                Fluid.Kind.WATER, 0, 10, 0, 1, 0, g::get
            )
        )
        assertEquals(
            -1,
            Fluid.dropDistance(
                Fluid.Kind.WATER, 0, 10, 0, -1, 0, g::get
            )
        )
        // Lava looks only two cells for a drop.
        assertEquals(
            -1,
            Fluid.dropDistance(
                Fluid.Kind.LAVA, 0, 10, 0, 1, 0, g::get
            )
        )
    }

    @Test
    fun fallFirstAndWaterfallColumn() {
        val g = Grid()
        g.floor(9)
        g.set(0, 16, 0, Blocks.WATER)
        g.run(40)
        // Continuous column from source to the pool.
        for (y in 10..15) {
            assertTrue(
                "column y=$y",
                Fluid.isWater(g.get(0, y, 0))
            )
        }
        assertEquals(Blocks.WATER, g.get(0, 16, 0))
        // Pool spread on the floor.
        assertTrue(Fluid.isWater(g.get(2, 10, 0)))
        assertTrue(Fluid.isWater(g.get(-2, 10, 0)))
    }

    @Test
    fun cutStreamRetreatsFully() {
        val g = Grid()
        g.floor(9)
        // Gradient stream with walls, then the source
        // is dug away (dam rebuilt).
        for (x in -1..8) {
            g.set(x, 10, -1, Blocks.STONE)
            g.set(x, 10, 1, Blocks.STONE)
        }
        g.set(0, 10, 0, Blocks.WATER)
        g.run(30)
        assertTrue(Fluid.isWater(g.get(5, 10, 0)))
        g.set(0, 10, 0, Blocks.STONE)
        g.run(60)
        for (x in 1..8) {
            assertEquals(
                "retreated x=$x", Blocks.AIR, g.get(x, 10, 0)
            )
        }
    }

    @Test
    fun levellingAndGradientStable() {
        val g = Grid()
        g.floor(9)
        for (x in -1..5) {
            g.set(x, 10, -1, Blocks.STONE)
            g.set(x, 10, 1, Blocks.STONE)
        }
        g.set(0, 10, 0, Blocks.WATER)
        g.set(1, 10, 0, WaterFlow.blockForLevel(7))
        g.set(2, 10, 0, WaterFlow.blockForLevel(6))
        g.set(3, 10, 0, WaterFlow.blockForLevel(5))
        // A settled gradient does not churn.
        assertTrue(Fluid.step(2, 10, 0, g::get).isEmpty())
        // A shallow cell beside a source fills one level
        // per tick toward the surface.
        val g2 = Grid()
        g2.floor(9)
        g2.set(0, 10, 0, Blocks.WATER)
        g2.set(1, 10, 0, WaterFlow.blockForLevel(3))
        val up = Fluid.step(1, 10, 0, g2::get)
        assertEquals(1, up.size)
        assertEquals(WaterFlow.blockForLevel(4), up[0][3])
        // An over-full cell with weak supply settles down.
        val g3 = Grid()
        g3.floor(9)
        g3.set(0, 10, 0, WaterFlow.blockForLevel(4))
        g3.set(1, 10, 0, WaterFlow.blockForLevel(7))
        val down = Fluid.step(1, 10, 0, g3::get)
        assertEquals(1, down.size)
        // One level per tick toward the ideal (3).
        assertEquals(WaterFlow.blockForLevel(6), down[0][3])
    }

    @Test
    fun twoSourceRegenerationWaterOnly() {
        val g = Grid()
        g.floor(9)
        g.set(0, 10, 0, Blocks.WATER)
        g.set(1, 10, 0, WaterFlow.blockForLevel(3))
        g.set(2, 10, 0, Blocks.WATER)
        val changes = Fluid.step(1, 10, 0, g::get)
        assertEquals(1, changes.size)
        assertEquals(Blocks.WATER, changes[0][3])
        // Lava between two sources never regenerates.
        val g2 = Grid()
        g2.floor(9)
        g2.set(0, 10, 0, Blocks.LAVA)
        g2.set(1, 10, 0, Fluid.blockForLevel(Fluid.Kind.LAVA, 2))
        g2.set(2, 10, 0, Blocks.LAVA)
        val lavaChanges = Fluid.step(1, 10, 0, g2::get)
        assertTrue(lavaChanges.none { it[3] == Blocks.LAVA })
    }

    @Test
    fun lavaCreepsShortAndStops() {
        val g = Grid()
        g.floor(9)
        g.set(0, 10, 0, Blocks.LAVA)
        g.run(60)
        // Reached three blocks, never four, thinning out.
        assertEquals(
            Fluid.blockForLevel(Fluid.Kind.LAVA, 3),
            g.get(1, 10, 0)
        )
        assertEquals(
            Fluid.blockForLevel(Fluid.Kind.LAVA, 1),
            g.get(3, 10, 0)
        )
        assertEquals(Blocks.AIR, g.get(4, 10, 0))
        assertEquals(Blocks.AIR, g.get(0, 10, 4))
        // Cut the source: the tongue retreats to air.
        g.set(0, 10, 0, Blocks.STONE)
        g.run(60)
        for (x in 1..3) {
            assertEquals(Blocks.AIR, g.get(x, 10, 0))
        }
    }

    @Test
    fun encounterJudgements() {
        assertEquals(
            Blocks.OBSIDIAN,
            Fluid.encounter(Blocks.WATER, Blocks.LAVA)
        )
        assertEquals(
            Blocks.COBBLESTONE,
            Fluid.encounter(
                Blocks.WATER,
                Fluid.blockForLevel(Fluid.Kind.LAVA, 2)
            )
        )
        assertEquals(
            -1, Fluid.encounter(Blocks.WATER, Blocks.WATER)
        )
        assertEquals(
            -1, Fluid.encounter(Blocks.LAVA, Blocks.STONE)
        )
        // Lava source stepped beside water: obsidian.
        val g = Grid()
        g.floor(9)
        g.set(0, 10, 0, Blocks.LAVA)
        g.set(1, 10, 0, Blocks.WATER)
        val c1 = Fluid.step(0, 10, 0, g::get)
        assertEquals(1, c1.size)
        assertEquals(Blocks.OBSIDIAN, c1[0][3])
        // Flowing lava beside water: cobblestone.
        val g2 = Grid()
        g2.floor(9)
        g2.set(0, 10, 0, Fluid.blockForLevel(Fluid.Kind.LAVA, 2))
        g2.set(0, 10, 1, Blocks.WATER)
        val c2 = Fluid.step(0, 10, 0, g2::get)
        assertEquals(Blocks.COBBLESTONE, c2[0][3])
        // Water poured onto flowing lava sets it below.
        val g3 = Grid()
        g3.floor(9)
        g3.set(
            0, 10, 0, Fluid.blockForLevel(Fluid.Kind.LAVA, 3)
        )
        g3.set(0, 11, 0, Blocks.WATER)
        val c3 = Fluid.step(0, 11, 0, g3::get)
        assertEquals(1, c3.size)
        assertEquals(10, c3[0][1])
        assertEquals(Blocks.COBBLESTONE, c3[0][3])
        // Water spreading sideways into a lava source
        // leaves obsidian at the meeting cell.
        val g4 = Grid()
        g4.floor(9)
        g4.set(0, 10, 0, Blocks.WATER)
        g4.set(1, 10, 0, Blocks.LAVA)
        val c4 = Fluid.step(0, 10, 0, g4::get)
        assertTrue(
            c4.any {
                it[0] == 1 && it[3] == Blocks.OBSIDIAN
            }
        )
    }

    @Test
    fun pushBuoyancyDrag() {
        val g = Grid()
        g.floor(9)
        for (x in -1..5) {
            g.set(x, 10, -1, Blocks.STONE)
            g.set(x, 10, 1, Blocks.STONE)
        }
        g.set(0, 10, 0, Blocks.WATER)
        g.set(1, 10, 0, WaterFlow.blockForLevel(7))
        g.set(2, 10, 0, WaterFlow.blockForLevel(6))
        g.set(3, 10, 0, WaterFlow.blockForLevel(5))
        val out = FloatArray(3)
        Fluid.flowVector(2, 10, 0, g::get, out)
        assertTrue("push downstream ${out[0]}", out[0] > 0.1f)
        assertTrue(out[0] <= 2.6f)
        // Still lake water does not push.
        val lake = Grid()
        lake.floor(9)
        for (x in -1..1) for (z in -1..1) {
            lake.set(x, 10, z, Blocks.WATER)
        }
        Fluid.flowVector(0, 10, 0, lake::get, out)
        assertEquals(0f, out[0], 0.001f)
        assertEquals(0f, out[2], 0.001f)
        // Lava: more drag, weaker buoyancy.
        assertTrue(
            Fluid.dragFactor(Fluid.Kind.LAVA) <
                Fluid.dragFactor(Fluid.Kind.WATER)
        )
        assertTrue(
            Fluid.buoyancyVy(Fluid.Kind.LAVA, false, true, true) <
                Fluid.buoyancyVy(Fluid.Kind.WATER, false, true, true)
        )
        assertTrue(
            Fluid.buoyancyVy(Fluid.Kind.LAVA, false, false, true) > 0f
        )
        // Diving still works in both.
        assertTrue(
            Fluid.buoyancyVy(Fluid.Kind.WATER, true, false, true) < 0f
        )
    }

    @Test
    fun cornerHeightsSmooth() {
        val g = Grid()
        g.floor(9)
        g.set(0, 10, 0, WaterFlow.blockForLevel(7))
        g.set(1, 10, 0, WaterFlow.blockForLevel(4))
        val out = FloatArray(4)
        Fluid.cornerHeights(0, 10, 0, g::get, out)
        // East corners (1 and 2) slope toward the lower
        // neighbour; west corners stay at own height.
        val own = Fluid.surfaceHeight(WaterFlow.blockForLevel(7))
        val low = Fluid.surfaceHeight(WaterFlow.blockForLevel(4))
        assertTrue(out[1] < own && out[1] > low)
        assertTrue(out[2] < own && out[2] > low)
        assertEquals(own, out[0], 0.0001f)
        assertEquals(own, out[3], 0.0001f)
        // Isolated source: flat at the old surface height.
        val g2 = Grid()
        g2.set(0, 10, 0, Blocks.WATER)
        Fluid.cornerHeights(0, 10, 0, g2::get, out)
        for (h in out) assertEquals(0.88f, h, 0.0001f)
        // Mesher scene: a gradient stream's top vertices
        // take more than one height (sloped surface).
        val cells = HashMap<Triple<Int, Int, Int>, Int>()
        for (x in 0..7) for (z in 0..3) {
            cells[Triple(x, 9, z)] = Blocks.STONE
        }
        cells[Triple(2, 10, 1)] = Blocks.WATER
        cells[Triple(3, 10, 1)] = WaterFlow.blockForLevel(7)
        cells[Triple(4, 10, 1)] = WaterFlow.blockForLevel(5)
        cells[Triple(5, 10, 1)] = WaterFlow.blockForLevel(3)
        cells[Triple(2, 10, 3)] = Blocks.LAVA
        cells[Triple(3, 10, 3)] =
            Fluid.blockForLevel(Fluid.Kind.LAVA, 2)
        val mesh = ChunkMesher.build(
            0, 0, 20,
            { x, y, z -> cells[Triple(x, y, z)] ?: Blocks.AIR },
            FloatArray(0), true
        )
        val heights = HashSet<Int>()
        var at = 1
        while (at < mesh.trans.size) {
            val y = mesh.trans[at]
            if (y > 10f && y < 11f) {
                heights.add((y * 1000).toInt())
            }
            at += ChunkMesher.VERTEX_FLOATS
        }
        println("V370 surface heights=$heights")
        assertTrue(heights.size >= 4)
    }

    @Test
    fun crossChunkAndWiring() {
        // Flow crosses the x=15/16 chunk border by plain
        // coordinates; the renderer wakes six neighbours
        // and markDirtyAt remeshes both border chunks.
        val g = Grid()
        for (x in 8..24) for (z in -8..8) {
            g.set(x, 9, z, Blocks.STONE)
        }
        g.set(15, 10, 0, Blocks.WATER)
        val changes = Fluid.step(15, 10, 0, g::get)
        assertTrue(changes.any { it[0] == 16 })
        val renderer = source("Renderer.kt")
        assertTrue(renderer.contains("lavaQueue"))
        assertTrue(renderer.contains("tickFluidQueue"))
        assertTrue(
            renderer.contains(
                "Fluid.tickSeconds(Fluid.Kind.LAVA)"
            )
        )
        assertTrue(renderer.contains("Fluid.flowVector("))
        assertTrue(renderer.contains("Fluid.buoyancyVy("))
        assertTrue(renderer.contains("enqueueFlow(c[0] + 1"))
        val mesher = source("ChunkMesher.kt")
        assertTrue(mesher.contains("Fluid.cornerHeights("))
        assertTrue(mesher.contains("FLAG_LAVA"))
        val cpp = cppSource()
        assertTrue(cpp.contains("kFlagLava"))
        assertTrue(cpp.contains("cornerH"))
        // Budgets bound the active set.
        assertTrue(Fluid.tickCells(Fluid.Kind.WATER) in 16..512)
        assertTrue(Fluid.tickCells(Fluid.Kind.LAVA) in 8..128)
        assertTrue(ChunkPipeline.MAX_FLOW_QUEUE in 512..16384)
    }

    @Test
    fun stepBenchmarkForCppDecision() {
        // Small benchmark behind the C++ decision: the
        // active set steps at most 96 water + 32 lava
        // cells per tick, so per-step cost is what
        // matters. Printed for the checkpoint; the bound
        // is generous so slow CI runners do not flake.
        val g = Grid()
        g.floor(9)
        g.set(0, 10, 0, Blocks.WATER)
        for (x in 1..7) {
            g.set(x, 10, 0, WaterFlow.blockForLevel(8 - x))
        }
        g.set(0, 10, 3, Blocks.LAVA)
        g.set(1, 10, 3, Fluid.blockForLevel(Fluid.Kind.LAVA, 3))
        var sink = 0
        val steps = 20000
        val t0 = System.nanoTime()
        repeat(steps) { i ->
            val x = i % 8
            sink += Fluid.step(x, 10, 0, g::get).size
            sink += Fluid.step(0, 10, 3, g::get).size
            sink += Fluid.dropDistance(
                Fluid.Kind.WATER, 0, 10, 0, 1, 0, g::get
            )
        }
        val ms = (System.nanoTime() - t0) / 1e6
        println(
            "V370 bench steps=${steps * 3} ms=$ms " +
                "usPerStep=${ms * 1000 / (steps * 3)} sink=$sink"
        )
        assertTrue(ms < 5000)
    }
}
