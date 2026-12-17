package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v4.0.0 roadmap stage 6, lighting first: dual-channel
 * (sky/block 0..15) flood-fill propagation, smooth
 * corner lighting over AO, day/night colour, fine-tier
 * sun shadow map with PCF, water reflection/caustics
 * and atmosphere fog. Off/basic/fine tiers.
 */
class V400Test {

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
        return File(
            "src/main/java/com/tuxunworld/android/$path"
        ).readText()
    }

    /** Scene getter over chunk-local coords (x0 = z0 = 0). */
    private fun field(
        topY: Int = 20,
        external: FloatArray = FloatArray(0),
        block: (Int, Int, Int) -> Int
    ): Lighting.Field = Lighting.compute(
        block, 0, 0, topY, external
    )

    @Test
    fun opacityAndEmissionTables() {
        assertEquals(1, Lighting.opacity(Blocks.AIR))
        assertEquals(1, Lighting.opacity(Blocks.GLASS))
        assertEquals(1, Lighting.opacity(Blocks.ICE))
        assertEquals(1, Lighting.opacity(Blocks.TORCH))
        assertEquals(2, Lighting.opacity(Blocks.LEAVES))
        assertEquals(2, Lighting.opacity(Blocks.WATER))
        assertEquals(2, Lighting.opacity(Blocks.LAVA))
        assertEquals(15, Lighting.opacity(Blocks.STONE))
        assertEquals(15, Lighting.opacity(Blocks.PLANKS))
        assertTrue(Lighting.isOpaque(Blocks.STONE))
        assertEquals(14, Lighting.emission(Blocks.TORCH))
        assertEquals(15, Lighting.emission(Blocks.CAMPFIRE))
        assertEquals(15, Lighting.emission(Blocks.LAVA))
        assertEquals(13, Lighting.emission(Blocks.EMBER_BLOCK))
        assertEquals(0, Lighting.emission(Blocks.STONE))
        assertEquals(0, Lighting.emission(Blocks.AIR))
    }

    @Test
    fun skySeedingRoofAndLeaves() {
        // Ground at y=10, roof slab y=14 over x/z 4..11,
        // leaf canopy y=14 over x 13..15.
        val f = field { x, y, z ->
            when {
                y <= 10 -> Blocks.STONE
                y == 14 && x in 4..11 && z in 4..11 ->
                    Blocks.PLANKS
                y == 14 && x in 13..15 -> Blocks.LEAVES
                else -> Blocks.AIR
            }
        }
        // Open sky is full strength above the ground.
        assertEquals(15, f.skyAt(0, 11, 0))
        assertEquals(15, f.skyAt(8, 18, 8))
        // Under the roof centre: flooded in from the
        // edges, clearly dimmer than open sky, not void.
        val under = f.skyAt(8, 11, 8)
        assertTrue("under roof sky=$under", under in 8..13)
        // Just inside the roof edge is brighter than centre.
        assertTrue(f.skyAt(5, 11, 8) > under)
        // Under leaves: shaved, not cut.
        assertEquals(14, f.skyAt(14, 11, 8))
    }

    @Test
    fun caveIsDarkAndTorchLightsIt() {
        // Solid stone with a sealed room x/z 6..9, y 7..9.
        fun scene(torch: Boolean): Lighting.Field = field(
            topY = 16
        ) { x, y, z ->
            when {
                torch && x == 7 && y == 7 && z == 7 ->
                    Blocks.TORCH
                x in 6..9 && y in 7..9 && z in 6..9 ->
                    Blocks.AIR
                y <= 12 -> Blocks.STONE
                else -> Blocks.AIR
            }
        }
        val dark = scene(false)
        assertEquals(0, dark.skyAt(8, 8, 8))
        assertEquals(0, dark.blockLightAt(8, 8, 8))
        // Surface above the cave stays full sky.
        assertEquals(15, dark.skyAt(8, 13, 8))
        val lit = scene(true)
        assertEquals(14, lit.blockLightAt(7, 7, 7))
        assertTrue(lit.blockLightAt(8, 7, 7) >= 12)
        assertTrue(lit.blockLightAt(9, 9, 9) in 6..11)
        // Removing the torch (recompute) restores dark.
        val removed = scene(false)
        assertEquals(0, removed.blockLightAt(8, 7, 7))
    }

    @Test
    fun blockLightDecaysAndWallBlocks() {
        // Torch at (4,11,8), full-height wall plane x=8.
        val f = field(topY = 24) { x, y, z ->
            when {
                x == 4 && y == 11 && z == 8 -> Blocks.TORCH
                x == 8 && y in 11..23 -> Blocks.STONE
                y <= 10 -> Blocks.STONE
                else -> Blocks.AIR
            }
        }
        assertEquals(14, f.blockLightAt(4, 11, 8))
        assertEquals(13, f.blockLightAt(5, 11, 8))
        assertEquals(11, f.blockLightAt(7, 11, 8))
        // Behind the wall the only path is over the top,
        // so it is far dimmer than the mirror point on
        // the open side: no glow through walls.
        val behind = f.blockLightAt(10, 11, 8)
        val open = f.blockLightAt(0, 11, 8)
        assertTrue(
            "behind=$behind open=$open", behind < open - 3
        )
    }

    @Test
    fun externalSourceCrossesBorder() {
        // Torch five cells west of the region border.
        val f = field(
            external = floatArrayOf(-5.5f, 11.5f, 8.5f, 1f)
        ) { _, y, _ -> if (y <= 10) Blocks.STONE else Blocks.AIR }
        // Border cell keeps 14 - 5 outside steps.
        assertEquals(9, f.blockLightAt(-1, 11, 8))
        assertEquals(8, f.blockLightAt(0, 11, 8))
        assertTrue(f.blockLightAt(4, 11, 8) in 3..5)
    }

    @Test
    fun factorTiersAndCurves() {
        assertEquals(1f, Lighting.factor(0f, 0f, 0), 0f)
        assertEquals(1f, Lighting.factor(15f, 0f, 1), 0.001f)
        assertEquals(
            Lighting.ambient(1),
            Lighting.factor(0f, 0f, 1), 0.001f
        )
        assertTrue(Lighting.ambient(2) < Lighting.ambient(1))
        // Torch-adjacent block light nearly matches day.
        assertTrue(Lighting.factor(0f, 13f, 1) > 0.8f)
        // Mid sky is pulled below linear.
        val mid = Lighting.factor(7.5f, 0f, 1)
        assertTrue(mid < 0.55f && mid > 0.25f)
        // Monotonic in both channels.
        var prev = -1f
        for (l in 0..15) {
            val v = Lighting.factor(l.toFloat(), 0f, 1)
            assertTrue(v >= prev)
            prev = v
        }
    }

    @Test
    fun shadowStrengthCurve() {
        assertEquals(
            0.55f, Lighting.shadowStrength(1f, 1f), 0.001f
        )
        assertEquals(
            0f, Lighting.shadowStrength(-0.5f, 1f), 0.001f
        )
        assertEquals(
            0f, Lighting.shadowStrength(1f, 0.4f), 0.001f
        )
        val dawn = Lighting.shadowStrength(0.15f, 1f)
        assertTrue(dawn > 0f && dawn < 0.55f)
        assertEquals(1024, Lighting.SHADOW_MAP_SIZE)
        assertEquals(9, Lighting.SHADOW_PCF_TAPS)
    }

    @Test
    fun applyDarkensCaveFloorNotSurface() {
        val get = { x: Int, y: Int, z: Int ->
            when {
                x in 6..9 && y in 7..9 && z in 6..9 ->
                    Blocks.AIR
                y <= 10 -> Blocks.STONE
                else -> Blocks.AIR
            }
        }
        val savedAo = ChunkMesher.aoStrength
        try {
            ChunkMesher.aoStrength = 0f
            val mesh = ChunkMesher.build(
                0, 0, 12, get, ChunkMesher.EMPTY_TORCHES
            )
            val f = Lighting.compute(
                get, 0, 0, 12, FloatArray(0)
            )
            Lighting.apply(mesh, f, Lighting.TIER_BASIC)
            var surfaceShade = -1f
            var caveShade = -1f
            var face = 0
            val ff = ChunkMesher.FACE_FLOATS
            val vf = ChunkMesher.VERTEX_FLOATS
            while (face + ff <= mesh.opaque.size) {
                val y0 = mesh.opaque[face + 1]
                val flat = (0..5).all {
                    mesh.opaque[face + it * vf + 1] == y0
                }
                if (flat && y0 == 11f) {
                    surfaceShade = mesh.opaque[face + 5]
                }
                if (flat && y0 == 7f) {
                    caveShade = mesh.opaque[face + 5]
                }
                face += ff
            }
            assertTrue("surface shade $surfaceShade",
                surfaceShade > 0.9f)
            assertTrue("cave shade $caveShade",
                caveShade in 0.05f..0.35f)
        } finally {
            ChunkMesher.aoStrength = savedAo
        }
    }

    @Test
    fun generatedChunkLightingBench() {
        val w = World(424242L, 11, false)
        w.ensureChunk(3, 3)
        val snap = w.chunkFlatSnapshot(3, 3)!!
        val savedTier = ChunkMesher.lightingIndex
        try {
            ChunkMesher.lightingIndex = Lighting.TIER_OFF
            val off = ChunkMesher.buildFlat(
                snap, ChunkMesher.EMPTY_TORCHES, false
            )
            ChunkMesher.lightingIndex = Lighting.TIER_BASIC
            val lit = ChunkMesher.buildFlat(
                snap, ChunkMesher.EMPTY_TORCHES, false
            )
            assertEquals(off.opaque.size, lit.opaque.size)
            var changed = 0
            var i = 5
            while (i < off.opaque.size) {
                if (abs(off.opaque[i] - lit.opaque[i]) > 0.01f) {
                    changed++
                }
                i += ChunkMesher.VERTEX_FLOATS
            }
            // Underground/under-canopy vertices darken;
            // the mesh as a whole is really relit.
            assertTrue("changed vertices $changed", changed > 50)
            // Cost model: full buildFlat with lighting on
            // this generated chunk, warm, averaged.
            repeat(5) {
                ChunkMesher.buildFlat(
                    snap, ChunkMesher.EMPTY_TORCHES, false
                )
            }
            // Interleaved rounds: this VM throttles hard
            // enough that sequential blocks measure the
            // throttle, not the code.
            var litNs = 0L
            var offNs = 0L
            repeat(10) {
                ChunkMesher.lightingIndex = Lighting.TIER_BASIC
                val a = System.nanoTime()
                repeat(10) {
                    ChunkMesher.buildFlat(
                        snap, ChunkMesher.EMPTY_TORCHES, false
                    )
                }
                litNs += System.nanoTime() - a
                ChunkMesher.lightingIndex = Lighting.TIER_OFF
                val b = System.nanoTime()
                repeat(10) {
                    ChunkMesher.buildFlat(
                        snap, ChunkMesher.EMPTY_TORCHES, false
                    )
                }
                offNs += System.nanoTime() - b
            }
            val litMs = litNs / 1e6 / 100
            val offMs = offNs / 1e6 / 100
            println(
                "lighting bench buildFlat lit=" + litMs +
                    "ms off=" + offMs + "ms topY=" + snap.topY
            )
            assertTrue("lit build ${litMs}ms off ${offMs}ms",
                litMs < offMs * 3 + 10.0)
        } finally {
            ChunkMesher.lightingIndex = savedTier
            snap.release()
        }
    }

    @Test
    fun wiringGuards() {
        val renderer = src("Renderer.kt")
        assertTrue(renderer.contains("renderShadowMap"))
        assertTrue(renderer.contains("uShadowMap"))
        assertTrue(renderer.contains("shadow /= 9.0"))
        assertTrue(renderer.contains("isWater"))
        assertTrue(renderer.contains("caustic"))
        assertTrue(renderer.contains("Lighting.shadowStrength"))
        val mesher = src("ChunkMesher.kt")
        assertTrue(mesher.contains("lightingIndex"))
        assertTrue(mesher.contains("applyLighting"))
        val main = src("MainActivity.kt")
        assertTrue(
            main.contains("ChunkMesher.lightingIndex =")
        )
        val lighting = src("Lighting.kt")
        assertTrue(lighting.contains("seedSky"))
        assertTrue(lighting.contains("seedBlock"))
        assertTrue(lighting.contains("propagate"))
    }

    @Test
    fun versionGuard() {
        val candidates = listOf(
            File("app/build.gradle.kts"),
            File("repo/app/build.gradle.kts"),
            File("build.gradle.kts"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" +
                    "app/build.gradle.kts"
            )
        )
        val gradle = candidates.first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 384"))
        assertTrue(gradle.contains("versionName = \"6.233.0\""))
    }
}
