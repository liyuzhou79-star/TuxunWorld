package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.56.0 performance round: 64-slot direct-mapped column
 * cache (the one-entry cache thrashed on minimap rows and
 * per-entity collision), flat torch-light arrays end to
 * end (no per-light list/array churn per mesh submission),
 * hash3 column-base hoisting in the ore/cave loops, and
 * structure stamps skipping terrainHeight for columns
 * outside the chunk being generated. All exact
 * equivalents; chunk goldens prove terrain froze.
 */
class V156Test {

    @Test
    fun columnCacheAlternatingChunksAndUnload() {
        val w = World(4242L, 11, true, 0.3f)
        for (cz in -3..3) for (cx in -3..3) w.ensureChunk(cx, cz)
        // Distinct marker per chunk, read back alternating
        // across all 49 chunks many times: every read must
        // return its own chunk's block, never a neighbour's.
        for (cz in -3..3) for (cx in -3..3) {
            w.set(cx * 16 + 8, 120, cz * 16 + 8, Blocks.PLANKS)
            w.set(cx * 16 + 9, 120, cz * 16 + 8, Blocks.BRICK)
        }
        repeat(20) {
            for (cz in -3..3) for (cx in -3..3) {
                assertEquals(
                    Blocks.PLANKS,
                    w.get(cx * 16 + 8, 120, cz * 16 + 8)
                )
                assertEquals(
                    Blocks.BRICK,
                    w.get(cx * 16 + 9, 120, cz * 16 + 8)
                )
                assertTrue(w.isChunkLoaded(cx, cz))
            }
        }
        // Unload: reads go back to air even though the slot
        // held the column, neighbours are unaffected.
        w.unloadChunk(1, -2)
        assertEquals(Blocks.AIR, w.get(1 * 16 + 8, 120, -2 * 16 + 8))
        assertEquals(-1, w.loadedTopBlock(1 * 16 + 8, -2 * 16 + 8))
        assertTrue(!w.isChunkLoaded(1, -2))
        assertEquals(Blocks.PLANKS, w.get(8, 120, 8))
        assertEquals(
            Blocks.PLANKS, w.get(2 * 16 + 8, 120, -2 * 16 + 8)
        )
        // Reinstall regenerates and reapplies edits.
        w.ensureChunk(1, -2)
        assertEquals(
            Blocks.PLANKS, w.get(1 * 16 + 8, 120, -2 * 16 + 8)
        )
        // Slot spread: neighbouring chunks mostly land in
        // different slots, all inside the table.
        val slots = HashSet<Int>()
        for (cz in -7..7) for (cx in -7..7) {
            val slot = w.columnCacheSlot(w.chunkKey(cx, cz))
            assertTrue(slot in 0 until World.COLUMN_CACHE_SLOTS)
            slots.add(slot)
        }
        assertTrue("slots used ${slots.size}", slots.size >= 48)
    }

    @Test
    fun flatTorchesFilterAndMeshEquivalence() {
        val near = floatArrayOf(8.5f, 30.5f, 8.5f, 1f)
        val edge = floatArrayOf(-7.5f, 30.5f, 8.5f, 1.3f)
        val far = floatArrayOf(60.5f, 30.5f, 8.5f, 1f)
        val high = floatArrayOf(8.5f, 200.5f, 8.5f, 1f)
        // All near: input returned as-is, no copy.
        val allNear = near + edge
        assertSame(allNear, ChunkMesher.nearTorches(0, 0, 64, allNear))
        assertSame(
            ChunkMesher.EMPTY_TORCHES,
            ChunkMesher.nearTorches(
                0, 0, 64, ChunkMesher.EMPTY_TORCHES
            )
        )
        // Mixed: exact kept quadruples in original order.
        assertArrayEquals(
            near + edge,
            ChunkMesher.nearTorches(0, 0, 64, near + far + edge + high),
            0f
        )
        assertArrayEquals(
            FloatArray(0),
            ChunkMesher.nearTorches(0, 0, 64, far + high),
            0f
        )
        // Mesh with unreachable lights equals mesh without.
        val w = World(99L, 11, true, 0.3f)
        for (dz in -1..1) for (dx in -1..1) w.ensureChunk(dx, dz)
        val snap = w.chunkFlatSnapshot(0, 0)!!
        val withFar = ChunkMesher.buildFlat(
            snap, near + far + high, false
        )
        val withoutFar = ChunkMesher.buildFlat(snap, near, false)
        assertArrayEquals(withFar.opaque, withoutFar.opaque, 0f)
        assertArrayEquals(withFar.trans, withoutFar.trans, 0f)
        // Near lights really do change shading vs no lights.
        val dark = ChunkMesher.buildFlat(
            snap, ChunkMesher.EMPTY_TORCHES, false
        )
        assertTrue(
            !withFar.opaque.contentEquals(dark.opaque) ||
                !withFar.trans.contentEquals(dark.trans)
        )
    }

    @Test
    fun hash3ColumnBaseMatchesLegacyFormula() {
        // Legacy (pre-v10) hash3 reimplemented from the old
        // formula: splitting the column base out must not
        // move a single value.
        for (ver in listOf(1, 4, 7, 9)) {
            val seed = 1234567L
            val w = World(seed, ver, false, 0.3f)
            for (x in listOf(-1000, -17, 0, 33, 999)) {
                for (z in listOf(-999, -1, 0, 64, 12345)) {
                    val base = w.hash3ColumnBase(x, z)
                    for (y in listOf(0, 2, 15, 63, 200, 511)) {
                        var h = seed * 31L +
                            x.toLong() * 374761393L +
                            y.toLong() * 2246822519L +
                            z.toLong() * 668265263L
                        h = (h xor (h shr 13)) * 1274126177L
                        h = h xor (h shr 16)
                        val expected = (h and 0xFFFFFFL).toFloat() /
                            0xFFFFFFL.toFloat()
                        assertEquals(
                            expected, w.hash3FromBase(base, y), 0f
                        )
                    }
                }
            }
        }
    }

    @Test
    fun villageAndWaterfallStampsDeterministic() {
        // Village stamps (houses, square, paths) generate
        // identical chunks from fresh worlds; the in-chunk
        // height guard must not drop or move a stamped cell.
        fun villageHash(): Long {
            val w = World(1L, 11, false, 0.3f)
            var center: IntArray? = null
            for (rz in -3..3) for (rx in -3..3) {
                val c = w.villageCenter(rx, rz)
                if (c != null) {
                    center = c
                    break
                }
            }
            val c = center!!
            var h = 1469598103934665603L
            var campfires = 0
            for (dz in -2..2) for (dx in -2..2) {
                val d = w.generateChunkData(
                    (c[0] shr 4) + dx, (c[2] shr 4) + dz
                )
                for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
                    for (lz in 0 until 16) for (lx in 0 until 16) {
                        val b = d[(y * 16 + lz) * 16 + lx]
                        if (b == Blocks.CAMPFIRE) campfires++
                        h = (h xor b.toLong()) * 1099511628211L
                    }
                }
            }
            assertTrue("campfires $campfires", campfires >= 1)
            return h
        }
        assertEquals(villageHash(), villageHash())
        // Waterfall site search: same sites from fresh
        // worlds across many regions and seeds.
        fun sites(): Long {
            var s = 0L
            for (seed in 100L..119L) {
                val w = World(seed, 11, true, 0.3f)
                for (rz in -2..2) for (rx in -2..2) {
                    val site = w.waterfallSite(rx, rz)
                    if (site != null) {
                        s = s * 31 + site[0] * 7L + site[1] +
                            site[2] * 13L + site[3] + site[5]
                    }
                }
            }
            return s
        }
        assertEquals(sites(), sites())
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
