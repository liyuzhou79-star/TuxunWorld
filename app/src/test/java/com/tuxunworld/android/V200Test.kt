package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * v2.0.0 performance round: mesher water top
 * height hoisted out of the face loop (native
 * core + Kotlin mirror), ecosystem noise
 * frequencies precomputed at construction,
 * sampling-grid cursors and far-terrain corner
 * cursors. Terrain, ecosystem, mesh faces, far
 * vertices and render-distance semantics are
 * untouched; chunk hashes are the exact
 * pre-change values carried from v1.97.0's
 * goldens.
 */
class V200Test {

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
    fun ecoNoisesMatchOldFormulas() {
        val cases = listOf(
            Triple(20261215L, 14, 128),
            Triple(424242L, 11, 0),
            Triple(424242L, 10, 0),
            Triple(424242L, 9, 0),
            Triple(-98765L, 5, 0),
            Triple(777L, 3, 0)
        )
        var checked = 0
        for ((seed, version, depth) in cases) {
            val w = World(seed, version, true, 0.3f, 0, depth)
            for (x in -2000..2000 step 137) {
                for (z in -2000..2000 step 149) {
                    val oldEco = if (version >= 10) {
                        w.valueNoise(
                            x * 0.0026f + 21000f,
                            z * 0.0026f + 21000f
                        )
                    } else {
                        w.valueNoise(
                            x * 0.0045f + 21000f,
                            z * 0.0045f + 21000f
                        )
                    }
                    val oldEco2 = if (version >= 10) {
                        w.valueNoise(
                            x * 0.006f + 23000f,
                            z * 0.006f + 23000f
                        )
                    } else {
                        w.valueNoise(
                            x * 0.011f + 23000f,
                            z * 0.011f + 23000f
                        )
                    }
                    val oldRare = if (version >= 10) {
                        w.valueNoise(
                            x * 0.0016f + 25000f,
                            z * 0.0016f + 25000f
                        )
                    } else {
                        w.valueNoise(
                            x * 0.0024f + 25000f,
                            z * 0.0024f + 25000f
                        )
                    }
                    assertEquals(
                        oldEco.toRawBits(),
                        w.ecoNoise(x, z).toRawBits()
                    )
                    assertEquals(
                        oldEco2.toRawBits(),
                        w.ecoNoise2(x, z).toRawBits()
                    )
                    assertEquals(
                        oldRare.toRawBits(),
                        w.ecoRare(x, z).toRawBits()
                    )
                    checked++
                }
            }
        }
        println("v200 eco checked=$checked x3")
        assertTrue(checked > 4000)
    }

    @Test
    fun waterTopHeightHoisted() {
        val savedAo = ChunkMesher.aoStrength
        ChunkMesher.aoStrength = 0f
        try {
            // Isolated source water: surface at
            // y + 0.88, exactly the old per-face
            // topH. Flow level 1: y + 0.11.
            for ((block, top) in listOf(
                Blocks.WATER to 10.88f,
                Blocks.FLOW_WATER_1 to 10.11f,
                Blocks.STONE to 11f
            )) {
                val get = { x: Int, y: Int, z: Int ->
                    if (x == 8 && y == 10 && z == 8) {
                        block
                    } else {
                        Blocks.AIR
                    }
                }
                val mesh = ChunkMesher.build(
                    0, 0, 20, get, FloatArray(0), true
                )
                val data = mesh.opaque + mesh.trans
                var maxY = -Float.MAX_VALUE
                var at = 1
                while (at < data.size) {
                    if (data[at] > maxY) maxY = data[at]
                    at += ChunkMesher.VERTEX_FLOATS
                }
                assertEquals("block $block top", top, maxY, 0.001f)
            }
            // Counting: a 16x16 water plane emits two
            // visible faces per block (top and bottom;
            // sides face water). The old shape judged
            // topH once per visible face, the hoisted
            // shape once per block.
            val plane = { _: Int, y: Int, _: Int ->
                if (y == 10) Blocks.WATER else Blocks.AIR
            }
            val mesh = ChunkMesher.build(
                0, 0, 20, plane, FloatArray(0), true
            )
            val faces = (mesh.opaque.size + mesh.trans.size) /
                ChunkMesher.FACE_FLOATS
            println(
                "v200 water plane faces=$faces " +
                    "blocks=256 oldTopH=$faces newTopH=256"
            )
            assertEquals(512, faces)
        } finally {
            ChunkMesher.aoStrength = savedAo
        }
    }

    @Test
    fun farVerticesMatchOldFormula() {
        val worlds = listOf(
            World(20261215L, 14, true, 0.3f, 0, 128),
            World(424242L, 11, true, 0.3f),
            World(-98765L, 5, false, 0.3f),
            World(20261215L, 14, true, 0.3f, 1, 128)
        )
        for (w in worlds) {
            for (step in intArrayOf(1, 2, 4, 8, 16)) {
                for ((cx, cz) in listOf(
                    0 to 0, 3 to -2, -40 to 25
                )) {
                    val got = FarTerrain.build(w, cx, cz, step)
                    val want = oldFar(w, cx, cz, step)
                    assertArrayEquals(
                        "step=$step $cx,$cz",
                        want, got.vertices, 0f
                    )
                }
            }
        }
    }

    private fun oldFar(
        world: World, cx: Int, cz: Int, step: Int
    ): FloatArray {
        val quadStep = step.coerceIn(1, World.CHUNK)
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        val cells = World.CHUNK / quadStep
        val heights = FloatArray((cells + 1) * (cells + 1))
        for (gz in 0..cells) {
            for (gx in 0..cells) {
                val h = world.terrainHeight(
                    x0 + gx * quadStep, z0 + gz * quadStep
                )
                heights[gz * (cells + 1) + gx] =
                    if (h < world.seaLevel) {
                        world.seaLevel + 0.88f
                    } else {
                        h + 1f
                    }
            }
        }
        val out = FloatArray(cells * cells * 4 * 6)
        var at = 0
        val uv = FloatArray(4)
        var lastBlock = Int.MIN_VALUE
        for (gz in 0 until cells) {
            for (gx in 0 until cells) {
                val ccx = x0 + gx * quadStep + quadStep / 2
                val ccz = z0 + gz * quadStep + quadStep / 2
                val block = world.farSurfaceBlock(ccx, ccz)
                if (block != lastBlock) {
                    lastBlock = block
                    Textures.uvInto(Textures.tileFor(block, 2), uv)
                }
                val y00 = heights[gz * (cells + 1) + gx]
                val y10 = heights[gz * (cells + 1) + gx + 1]
                val y01 = heights[(gz + 1) * (cells + 1) + gx]
                val y11 = heights[(gz + 1) * (cells + 1) + gx + 1]
                val slope = max(
                    abs(y10 - y00), abs(y01 - y00)
                ) + max(abs(y11 - y10), abs(y11 - y01))
                val shade = (1f - min(0.38f, slope * 0.035f))
                    .coerceIn(0.55f, 1f)
                val px = (gx * quadStep).toFloat()
                val pz = (gz * quadStep).toFloat()
                val s = quadStep.toFloat()
                out[at++] = px; out[at++] = y00; out[at++] = pz
                out[at++] = uv[0]; out[at++] = uv[3]
                out[at++] = shade
                out[at++] = px; out[at++] = y01; out[at++] = pz + s
                out[at++] = uv[0]; out[at++] = uv[1]
                out[at++] = shade
                out[at++] = px + s; out[at++] = y11
                out[at++] = pz + s
                out[at++] = uv[2]; out[at++] = uv[1]
                out[at++] = shade
                out[at++] = px + s; out[at++] = y10; out[at++] = pz
                out[at++] = uv[2]; out[at++] = uv[3]
                out[at++] = shade
            }
        }
        return out
    }

    @Test
    fun chunksMatchPreChangeGoldens() {
        val cases = listOf(
            ChunkCase(20261215L, 14, true, 128, 0, 0,
                -6084632194954749973L),
            ChunkCase(20261215L, 14, true, 128, 3, -2,
                -2212445433273919057L),
            ChunkCase(20261215L, 14, true, 128, -40, 25,
                -1636343793088492697L),
            ChunkCase(20261215L, 14, true, 312, 0, 0,
                -4675578313714568790L),
            ChunkCase(20261215L, 14, true, 312, 3, -2,
                6337891285908866739L),
            ChunkCase(424242L, 11, true, 0, 0, 0,
                -4966355258677971032L),
            ChunkCase(424242L, 5, false, 0, -40, 25,
                -3189626112210016168L),
            ChunkCase(-98765L, 14, false, 208, 500, -500,
                120740072740047987L)
        )
        for (c in cases) {
            val w = World(
                c.seed, c.version, c.exaggerated, 0.3f,
                0, c.depth
            )
            val snap = w.generateChunkData(c.cx, c.cz)
                .snapshot()
            var h = 0L
            for (v in snap) h = h * 31 + v
            assertEquals(
                "chunk v${c.version} depth${c.depth} " +
                    "${c.cx},${c.cz}",
                c.hash, h
            )
        }
    }

    private class ChunkCase(
        val seed: Long,
        val version: Int,
        val exaggerated: Boolean,
        val depth: Int,
        val cx: Int,
        val cz: Int,
        val hash: Long
    )

    @Test
    fun wiringGuards() {
        val world = source("World.kt")
        assertTrue(world.contains("internal val ecoFreq"))
        assertTrue(world.contains("internal val eco2Freq"))
        assertTrue(world.contains("internal val ecoRareFreq"))
        assertTrue(
            world.contains("valueNoise(x * ecoFreq + 21000f")
        )
        assertTrue(world.contains("var cell = gz * gridSize"))
        assertTrue(
            !world.contains("val cell = gz * gridSize + gx")
        )
        assertTrue(
            world.contains("smoothstep(60f, 280f, dist)")
        )
        assertTrue(world.contains("val snowCoverLo"))
        assertTrue(
            !world.contains("(snowLineLocal - 9).toFloat(), " +
                "(snowLineLocal + 3).toFloat()")
        )
        val mesher = source("ChunkMesher.kt")
        assertTrue(
            mesher.contains("Water top height and local coords")
        )
        assertTrue(
            mesher.indexOf("val topH = if (") <
                mesher.indexOf("for (dir in 0..5)", 
                    mesher.indexOf("val topH = if ("))
        )
        assertEquals(
            1, mesher.split("WaterFlow.surfaceHeight(b)").size - 1
        )
        val cpp = cppSource()
        assertTrue(
            cpp.contains("Water top height once per block")
        )
        // One per-block declaration plus the
        // emitFace default parameter.
        assertEquals(
            2, cpp.split("float topH = 1.0f;").size - 1 +
                cpp.split("float topH = 1.0f,").size - 1
        )
        val far = source("FarTerrain.kt")
        assertTrue(far.contains("val cornerStride = cells + 1"))
        assertTrue(far.contains("val seaY = seaLevel + 0.88f"))
        assertTrue(far.contains("px += s"))
        assertTrue(
            !far.contains("heights[gz * (cells + 1) + gx] = y")
        )
        assertTrue(
            !far.contains("val px = (gx * quadStep).toFloat()")
        )
    }
}
