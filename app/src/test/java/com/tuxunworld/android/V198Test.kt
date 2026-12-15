package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v1.98.0 performance round: single-read mesher
 * neighbours (native core + Kotlin mirror),
 * second batch of height/river world constants,
 * fbm first-octave unit multiply dropped and
 * tree survivors reading the centre biome cache.
 * Terrain, decorations, mesh faces and
 * render-distance semantics are untouched; chunk
 * hashes are the exact pre-change values carried
 * from v1.97.0's goldens.
 */
class V198Test {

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
    fun neighboursReadOncePerBlock() {
        // Quantified counting: one isolated block in
        // air. The scan reads every cell once; the
        // block itself must read its six neighbours
        // exactly once in total (buried check, face
        // loop and water top share the reads), where
        // the old shape read them again per face.
        val savedAo = ChunkMesher.aoStrength
        ChunkMesher.aoStrength = 0f
        try {
            val topY = 20
            val cells = 16 * 16 * (topY + 1)
            for (block in intArrayOf(
                Blocks.STONE, Blocks.WATER, Blocks.GLASS
            )) {
                var gets = 0
                val get = { x: Int, y: Int, z: Int ->
                    gets++
                    if (x == 8 && y == 10 && z == 8) {
                        block
                    } else {
                        Blocks.AIR
                    }
                }
                val mesh = ChunkMesher.build(
                    0, 0, topY, get, FloatArray(0), true
                )
                println(
                    "v198 block=$block gets=$gets " +
                        "cells=$cells extra=${gets - cells}"
                )
                // v3.7.0: a surface fluid block also
                // reads its 3x3 corner-height grid
                // (9 cells + own/above re-reads = 11).
                assertEquals(
                    "block $block neighbour reads",
                    cells + 6 +
                        if (block == Blocks.WATER) 11 else 0,
                    gets
                )
                val faces = (mesh.opaque.size +
                    mesh.trans.size) /
                    ChunkMesher.FACE_FLOATS
                assertEquals("block $block faces", 6, faces)
            }
            // Buried block: a solid 16x16 slab three
            // layers thick; interior blocks of the
            // middle layer emit nothing and the whole
            // build stays deterministic.
            var gets = 0
            val slab = { x: Int, y: Int, z: Int ->
                gets++
                if (y in 9..11) Blocks.STONE else Blocks.AIR
            }
            val a = ChunkMesher.build(
                0, 0, topY, slab, FloatArray(0), true
            )
            val b = ChunkMesher.build(
                0, 0, topY, slab, FloatArray(0), true
            )
            assertArrayEquals(a.opaque, b.opaque, 0f)
            assertArrayEquals(a.trans, b.trans, 0f)
            assertTrue(a.opaque.isNotEmpty())
            println("v198 slab gets=$gets cells=$cells")
        } finally {
            ChunkMesher.aoStrength = savedAo
        }
    }

    @Test
    fun fbmMatchesOldFormula() {
        // The dropped unit multiply: fbm must equal
        // the old four-octave sum with x * 1f written
        // out, bit for bit, across versions.
        val worlds = listOf(
            World(20261215L, 14, true, 0.3f, 0, 128),
            World(424242L, 11, true, 0.3f),
            World(-98765L, 5, false, 0.3f),
            World(777L, 3, true, 1f)
        )
        for (w in worlds) {
            var checked = 0
            for (x in -300..300 step 17) {
                for (z in -300..300 step 23) {
                    val fx = x * 0.013f + 5f
                    val fz = z * 0.017f - 9f
                    var old = 0f
                    old += 0.55f * w.valueNoise(fx * 1f, fz * 1f)
                    old += 0.275f *
                        w.valueNoise(fx * 2.1f, fz * 2.1f)
                    old += 0.1375f * w.valueNoise(
                        fx * (2.1f * 2.1f),
                        fz * (2.1f * 2.1f)
                    )
                    old += 0.06875f * w.valueNoise(
                        fx * (2.1f * 2.1f * 2.1f),
                        fz * (2.1f * 2.1f * 2.1f)
                    )
                    assertEquals(
                        old.toRawBits(),
                        w.fbm(fx, fz).toRawBits()
                    )
                    checked++
                }
            }
            assertTrue(checked > 500)
        }
    }

    @Test
    fun heightsAndRiverUnchangedShape() {
        // World-constant amplitudes/bounds are the
        // old per-cell expressions: heights and the
        // river mask stay deterministic and in range
        // across versions and exaggeration levels
        // (chunk goldens below pin the exact cells).
        for (version in intArrayOf(3, 4, 5, 9, 11, 14)) {
            for (level in floatArrayOf(0.1f, 0.3f, 1f, 3f)) {
                val w = World(
                    20261215L, version, true, level, 0, 128
                )
                var acc = 0L
                var riverAcc = 0L
                for (x in -400..400 step 13) {
                    for (z in -400..400 step 17) {
                        acc = acc * 31 + w.terrainHeight(x, z)
                        val r = w.riverMask(x, z)
                        assertTrue(r in 0f..1f)
                        riverAcc = riverAcc * 31 +
                            r.toRawBits()
                    }
                }
                println(
                    "v198 heights v$version level$level=" +
                        "$acc river=$riverAcc"
                )
                assertTrue(acc != 0L)
            }
        }
    }

    @Test
    fun treeCentreSurvivorCount() {
        // Quantified counting: tree candidates in the
        // centre 16x16 that pass the hash cap are the
        // ones whose biome decision now reads the
        // centre cache instead of re-running the
        // whole chain.
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        val cut = w.hashRawCutoffAbove(0.075f)
        var centre = 0
        var margin = 0
        for (gz in -2 until 18) {
            for (gx in -2 until 18) {
                val baseX = 80
                val baseZ = -112
                val x = baseX + gx
                val z = baseZ + gz
                if (w.hash2Raw(x * 13 + 5, z * 13 + 9) >
                    cut
                ) {
                    continue
                }
                if (gx in 0 until 16 && gz in 0 until 16) {
                    centre++
                } else {
                    margin++
                }
            }
        }
        println(
            "v198 tree survivors centre=$centre " +
                "margin=$margin"
        )
        assertTrue(centre > 0)
    }

    @Test
    fun chunksMatchPreChangeGoldens() {
        // Same snapshot hashes as v1.97.0 pinned:
        // constants, fbm and the tree biome cache
        // change no generated cell.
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
        assertTrue(world.contains("private val v3ContinentAmp"))
        assertTrue(world.contains("private val v3HillsAmp"))
        assertTrue(world.contains("private val riverWarpAmp"))
        assertTrue(world.contains("private val riverHalfWidth"))
        assertTrue(world.contains("riverEarlyBound"))
        assertTrue(world.contains("private val spawnFadeHi"))
        assertTrue(world.contains("val biome = gridBiome(gx, gz)"))
        assertTrue(
            !world.contains("valueNoise(x * 1f, z * 1f)")
        )
        assertTrue(
            !world.contains("continent * (24f + 6f * k)")
        )
        assertTrue(
            !world.contains("halfWidth * 0.0098f")
        )
        val mesher = source("ChunkMesher.kt")
        assertTrue(mesher.contains("val nb0 = get(x + 1, y, z)"))
        assertTrue(mesher.contains("val blockGlow = faceGlow(b)"))
        assertTrue(
            !mesher.contains("get(x + n[0], y + n[1], z + n[2])")
        )
        val cpp = cppSource()
        assertTrue(cpp.contains("uint16_t nb[6]"))
        assertTrue(cpp.contains("uint8_t nbFlags[6]"))
        assertTrue(cpp.contains("nbFlags[dir]"))
        assertTrue(cpp.contains("const int32_t tileBase = b * 6"))
        assertTrue(
            !cpp.contains("cell[kNeighborOffset[dir]];\n" +
                "                    if (!faceVisible")
        )
    }
}
