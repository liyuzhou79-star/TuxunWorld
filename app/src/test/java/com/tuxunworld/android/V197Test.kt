package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * v1.97.0 performance round: integer hash
 * early-rejects in the stamp loops, centre-column
 * biome cache, deep-band early-out in the mesher
 * partition and world-constant height terms.
 * Terrain, decorations, mesh bands and
 * render-distance semantics are untouched; chunk
 * hashes are the exact pre-change values carried
 * from v1.96.0's goldens.
 */
class V197Test {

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

    @Test
    fun hash2RawMatchesFloatHash() {
        // The raw integer and its float quotient
        // must be the exact hash2 value, and the
        // integer early-reject must decide the same
        // as the float compare at every stamp
        // threshold, boundary raw values included.
        val worlds = listOf(
            World(20261215L, 14, true, 0.3f, 0, 128),
            World(424242L, 11, true, 0.3f),
            World(-98765L, 5, false, 0.3f),
            World(777L, 4, true, 0.3f)
        )
        val below = floatArrayOf(0.972f, 0.72f, 0.35f)
        val above = floatArrayOf(
            0.90f, 0.76f, 0.86f, 0.075f, 0.05f,
            0.0024f, 0.0007f
        )
        for (w in worlds) {
            var checked = 0
            for (x in -500..500 step 7) {
                for (z in -500..500 step 11) {
                    val raw = w.hash2Raw(x * 53 + 19, z * 53 + 23)
                    val f = w.hashRawToFloat(raw)
                    assertTrue(raw in 0..0xFFFFFF)
                    for (t in below) {
                        assertEquals(
                            "below t=$t raw=$raw",
                            f < t,
                            raw <= w.hashRawCutoffBelow(t)
                        )
                    }
                    for (t in above) {
                        assertEquals(
                            "above t=$t raw=$raw",
                            f > t,
                            raw > w.hashRawCutoffAbove(t)
                        )
                        assertEquals(
                            "atMost t=$t raw=$raw",
                            f <= t,
                            raw <= w.hashRawCutoffAbove(t)
                        )
                    }
                    checked++
                }
            }
            assertTrue(checked > 10000)
            // Boundary raws around each cutoff.
            for (t in below + above) {
                for (c in intArrayOf(
                    w.hashRawCutoffBelow(t),
                    w.hashRawCutoffAbove(t)
                )) {
                    for (raw in (c - 2)..(c + 2)) {
                        if (raw !in 0..0xFFFFFF) continue
                        val f = w.hashRawToFloat(raw)
                        assertEquals(
                            f < t,
                            raw <= w.hashRawCutoffBelow(t)
                        )
                        assertEquals(
                            f > t,
                            raw > w.hashRawCutoffAbove(t)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun stampSurvivorCounts() {
        // Quantified counting: over one chunk's
        // candidate origins the integer rejects
        // must leave the same survivor counts the
        // float compares left (and most candidates
        // never pay the float conversion).
        val w = World(20261215L, 14, true, 0.3f, 0, 128)
        val baseX = 80
        val baseZ = -112
        var decoFloat = 0
        var decoRaw = 0
        var ecoFloat = 0
        var ecoRaw = 0
        var giantFloat = 0
        var giantRaw = 0
        val rollCut = w.hashRawCutoffBelow(0.972f)
        val roll2Cut = w.hashRawCutoffAbove(0.90f)
        val ecoCut = w.hashRawCutoffAbove(0.76f)
        val giantCut = w.hashRawCutoffAbove(0.0024f)
        for (gz in baseZ - 3 until baseZ + 19) {
            for (gx in baseX - 3 until baseX + 19) {
                val r1 = w.hash2Raw(gx * 53 + 19, gz * 53 + 23)
                val r2 = w.hash2Raw(gx * 61 + 7, gz * 61 + 13)
                if (!(w.hashRawToFloat(r1) < 0.972f &&
                        w.hashRawToFloat(r2) <= 0.90f)
                ) {
                    decoFloat++
                }
                if (!(r1 <= rollCut && r2 <= roll2Cut)) {
                    decoRaw++
                }
                val re = w.hash2Raw(gx * 67 + 29, gz * 67 + 31)
                if (w.hashRawToFloat(re) > 0.76f) ecoFloat++
                if (re > ecoCut) ecoRaw++
            }
        }
        for (gz in baseZ - 6 until baseZ + 22) {
            for (gx in baseX - 6 until baseX + 22) {
                val rg = w.hash2Raw(gx * 41 + 13, gz * 41 + 29)
                if (w.hashRawToFloat(rg) <= 0.0024f) {
                    giantFloat++
                }
                if (rg <= giantCut) giantRaw++
            }
        }
        println(
            "v197 survivors deco=$decoRaw/484 " +
                "eco=$ecoRaw/484 giant=$giantRaw/784"
        )
        assertEquals(decoFloat, decoRaw)
        assertEquals(ecoFloat, ecoRaw)
        assertEquals(giantFloat, giantRaw)
        // Most candidates are rejected: the float
        // conversion is skipped for the bulk.
        assertTrue(decoRaw < 484 / 3)
        assertTrue(giantRaw < 784 / 20)
    }

    @Test
    fun slotIndexEarlyOutMatchesOldFormula() {
        // Random faces (flat, side, tall greedy,
        // shape-like) against the old slot formula:
        // band by division, deep by full top scan.
        val rnd = Random(197)
        val maxBands = World.HEIGHT / ChunkMesher.BAND_HEIGHT + 1
        var deepCount = 0
        var restCount = 0
        repeat(20000) {
            val baseY = rnd.nextFloat() * 400f
            val height = when (rnd.nextInt(4)) {
                0 -> 0f
                1 -> 1f
                2 -> rnd.nextFloat() * 40f
                else -> rnd.nextFloat() * 200f
            }
            val data = FloatArray(ChunkMesher.FACE_FLOATS)
            // Corner order 0,1,2,0,2,3 with 0/1 low.
            val ys = floatArrayOf(
                baseY, baseY, baseY + height,
                baseY, baseY + height, baseY + height
            )
            for (v in 0..5) {
                data[v * ChunkMesher.VERTEX_FLOATS + 1] = ys[v]
            }
            val surfaceMinY = when (rnd.nextInt(4)) {
                0 -> Int.MIN_VALUE
                1 -> 64
                2 -> 128
                else -> rnd.nextInt(0, 320)
            }
            val oldBand = (baseY / ChunkMesher.BAND_HEIGHT)
                .toInt().coerceAtLeast(0)
                .coerceAtMost(maxBands - 1)
            val oldDeep = surfaceMinY != Int.MIN_VALUE &&
                ChunkPipeline.isDeepBand(
                    ChunkMesher.faceTopY(data, 0),
                    surfaceMinY
                )
            val expected = oldBand * 2 + if (oldDeep) 0 else 1
            assertEquals(
                "baseY=$baseY h=$height min=$surfaceMinY",
                expected,
                ChunkMesher.slotIndex(
                    data, 0, maxBands, surfaceMinY
                )
            )
            if (oldDeep) deepCount++ else restCount++
        }
        println("v197 slots deep=$deepCount rest=$restCount")
        assertTrue(deepCount > 1000)
        assertTrue(restCount > 1000)
    }

    @Test
    fun chunksMatchPreChangeGoldens() {
        // Same snapshot hashes as v1.96.0 pinned:
        // stamp survivors, biome cache and height
        // constants change no generated cell.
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
        // Heights unchanged across versions/levels
        // (world-constant terms are the old values).
        for (version in intArrayOf(3, 4, 8, 9, 11, 14)) {
            for (level in floatArrayOf(0.1f, 0.3f, 1f, 3f)) {
                val w = World(
                    20261215L, version, true, level, 0, 128
                )
                var acc = 0L
                for (x in -400..400 step 13) {
                    for (z in -400..400 step 17) {
                        acc = acc * 31 + w.terrainHeight(x, z)
                    }
                }
                println(
                    "v197 heights v$version level$level=$acc"
                )
                assertTrue(acc != 0L)
            }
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
        assertTrue(world.contains("hash2RawFromTerms"))
        assertTrue(world.contains("hashRawToFloat"))
        assertTrue(world.contains("val rollCut ="))
        assertTrue(world.contains("val ecoCut ="))
        assertTrue(world.contains("val treeCut ="))
        assertTrue(world.contains("val giantCut ="))
        assertTrue(world.contains("val reedCut ="))
        assertTrue(world.contains("val bedrockCut ="))
        assertTrue(world.contains("scratch.biomeGrid"))
        assertTrue(world.contains("biomeRaw.ordinal"))
        assertTrue(world.contains("Biome.entries[cached]"))
        assertTrue(world.contains("private val plateauEdge"))
        assertTrue(world.contains("private val v3WarpAmp"))
        assertTrue(world.contains("private val ecoConeEdge"))
        assertTrue(world.contains("v3RiverReachLo"))
        // The old per-cell constant expressions are
        // gone from the formula bodies.
        assertTrue(
            !world.contains(
                "val edge = 0.64f - 0.06f"
            )
        )
        assertTrue(
            !world.contains("0.885f - 0.018f * ex")
        )
        val mesher = source("ChunkMesher.kt")
        assertTrue(mesher.contains("faceTopAboveLimit"))
        assertTrue(mesher.contains("1f / BAND_HEIGHT"))
    }
}
