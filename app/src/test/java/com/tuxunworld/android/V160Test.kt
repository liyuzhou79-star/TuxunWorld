package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.60.0 performance round: cave-noise corner steps
 * inlined (the capturing local fun boxed six mutable
 * locals per underground row), torch collection filled
 * exact-size through a direct-write world API (no nine
 * index snapshots, no closure, no grow/trim copies),
 * pressure-plate scan set reused with probe-before-
 * allocate, GL name scratch, far-terrain thread scratch,
 * generator exact short-circuits (raw-desert and pre-v2
 * columns skip the jittered biome, zero snow cover skips
 * its hash), and mesher closures lifted to members. All
 * exact equivalents; chunk goldens prove terrain froze.
 */
class V160Test {

    @Test
    fun valueNoiseAboveMatchesValueNoiseThreshold() {
        for (ver in intArrayOf(1, 4, 9, 10, 11)) {
            val w = World(12345L, ver, true, 0.3f)
            for (threshold in floatArrayOf(
                0.5f, 0.8f, 0.83f, 0.86f, 0.9f, 0.95f
            )) {
                var gx = -40
                while (gx < 40) {
                    var gz = -40
                    while (gz < 40) {
                        val x = gx * 0.37f + gz * 0.11f
                        val z = gz * 0.23f - gx * 0.07f
                        assertEquals(
                            "v$ver t=$threshold ($x,$z)",
                            w.valueNoise(x, z) > threshold,
                            w.valueNoiseAbove(x, z, threshold)
                        )
                        gz += 3
                    }
                    gx += 3
                }
            }
        }
    }

    @Test
    fun lightWriteMatchesIndexSnapshot() {
        val w = World(777L, 11, false, 0.3f)
        // Empty chunk: count zero, write is a no-op.
        assertEquals(0, w.lightEditCount(3, 3))
        val empty = FloatArray(4) { -1f }
        assertEquals(0, w.writeLightEdits(3, 3, 1f, empty, 0))
        assertArrayEquals(
            floatArrayOf(-1f, -1f, -1f, -1f), empty, 0f
        )
        // Lights across two chunks plus non-lights.
        w.set(1, 40, 2, Blocks.TORCH)
        w.set(15, 41, 15, Blocks.EMBER_BLOCK)
        w.set(16, 42, 0, Blocks.SIGNAL_LAMP_ON)
        w.set(3, 43, 3, Blocks.STONE)
        w.set(-1, 44, -1, Blocks.TORCH)
        for ((cx, cz) in listOf(0 to 0, 1 to 0, -1 to -1)) {
            val indices = w.lightEditIndices(cx, cz)
            assertEquals(indices.size, w.lightEditCount(cx, cz))
            val out = FloatArray(indices.size * 4 + 4) { -9f }
            val end = w.writeLightEdits(cx, cz, 1.3f, out, 4)
            assertEquals(4 + indices.size * 4, end)
            // Same set of quadruples the index decodes to.
            val expected = indices.map { index ->
                val rem = index and 255
                listOf(
                    cx * 16 + (rem and 15) + 0.5f,
                    (index shr 8) + 0.5f,
                    cz * 16 + (rem shr 4) + 0.5f,
                    1.3f
                )
            }.toSet()
            val actual = (0 until indices.size).map { i ->
                listOf(
                    out[4 + i * 4], out[4 + i * 4 + 1],
                    out[4 + i * 4 + 2], out[4 + i * 4 + 3]
                )
            }.toSet()
            assertEquals(expected, actual)
        }
        // Digging a light out removes it from both views.
        w.set(1, 40, 2, Blocks.AIR)
        assertEquals(1, w.lightEditCount(0, 0))
        // A too-small output stops at the array end.
        val tiny = FloatArray(4)
        assertEquals(4, w.writeLightEdits(0, 0, 1f, tiny, 0))
        val none = FloatArray(0)
        assertEquals(0, w.writeLightEdits(0, 0, 1f, none, 0))
    }

    @Test
    fun farTerrainScratchReuseKeepsOutput() {
        val w = World(12345L, 11, true, 0.3f)
        val first = FarTerrain.build(w, 2, -3, 2)
        val firstCopy = first.vertices.copyOf()
        // Different step and chunk reuse the same thread
        // scratch; the first result must not move, and a
        // rebuild of the first chunk must match exactly.
        FarTerrain.build(w, -5, 7, 4)
        FarTerrain.build(w, 9, 9, 1)
        assertArrayEquals(firstCopy, first.vertices, 0f)
        val again = FarTerrain.build(w, 2, -3, 2)
        assertArrayEquals(firstCopy, again.vertices, 0f)
        assertEquals(first.minY, again.minY)
        assertEquals(first.maxY, again.maxY)
        assertTrue(first.vertices !== again.vertices)
    }

    @Test
    fun nearTorchesAndPartitionBandsEquivalence() {
        val torches = FloatArray(40 * 4) { i ->
            when (i % 4) {
                0 -> (i * 3 % 96 - 32).toFloat()
                1 -> (i % 90).toFloat()
                2 -> (i * 5 % 96 - 32).toFloat()
                else -> if (i % 8 == 3) 1.3f else 1f
            }
        }
        val near = ChunkMesher.nearTorches(0, 0, 60, torches)
        // Every kept light satisfies the reach test and no
        // dropped light does; order is the input order.
        var src = 0
        var dst = 0
        while (src + 4 <= torches.size) {
            val reach = 7f * torches[src + 3] + 1f
            val kept = torches[src] >= -reach &&
                torches[src] <= 16 + reach &&
                torches[src + 2] >= -reach &&
                torches[src + 2] <= 16 + reach &&
                torches[src + 1] >= -reach &&
                torches[src + 1] <= 61 + reach
            if (kept) {
                for (k in 0..3) {
                    assertEquals(
                        torches[src + k], near[dst + k]
                    )
                }
                dst += 4
            }
            src += 4
        }
        assertEquals(dst, near.size)

        val w = World(12345L, 11, true, 0.3f)
        w.ensureChunk(0, 0)
        val snap = w.chunkFlatSnapshot(0, 0)!!
        val mesh = ChunkMesher.buildFlat(snap, near, false)
        val bands = ChunkMesher.partitionBands(mesh)
        // Face conservation and band height ranges.
        var opaqueFaces = 0
        var transFaces = 0
        for (band in bands) {
            opaqueFaces +=
                band.opaque.size / ChunkMesher.INDEXED_FACE_FLOATS
            transFaces +=
                band.trans.size / ChunkMesher.INDEXED_FACE_FLOATS
            assertEquals(
                ChunkMesher.BAND_HEIGHT.toFloat(),
                band.maxY - band.minY
            )
            // Every face's lowest corner sits in its band.
            var at = 0
            while (at + ChunkMesher.INDEXED_FACE_FLOATS <=
                band.opaque.size
            ) {
                val y0 = band.opaque[at + 1]
                val y1 = band.opaque[
                    at + ChunkMesher.VERTEX_FLOATS + 1
                ]
                val minY = minOf(y0, y1)
                assertTrue(
                    minY >= band.minY - 0.001f &&
                        minY < band.maxY + 0.001f ||
                        band.maxY >= World.HEIGHT
                )
                at += ChunkMesher.INDEXED_FACE_FLOATS
            }
        }
        assertEquals(
            mesh.opaque.size / ChunkMesher.FACE_FLOATS,
            opaqueFaces
        )
        assertEquals(
            mesh.trans.size / ChunkMesher.FACE_FLOATS,
            transFaces
        )
        snap.release()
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
                "golden seed=${g.seed} v${g.ver} (${g.cx},${g.cz})",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }
}
