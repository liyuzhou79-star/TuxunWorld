package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.48.0 performance round: mesh snapshots stop at the actual
 * highest block instead of the section-rounded top (up to 15
 * air layers per snapshot), border columns copy one layer past
 * it for AO occlusion, and cave/cavern noise compares against
 * its high threshold with exact early rejection. Native-side
 * word-parallel validation is pinned by the host test. Every
 * change is an equivalence transform: terrain goldens, mesh
 * output and save bytes must not move.
 */
class V148Test {

    @Test
    fun actualTopYTracksColumnTops() {
        val col = ChunkColumn()
        assertEquals(-1, col.actualTopY())
        assertEquals(-1, col.topY())
        col.setLocal(3, 40, 5, Blocks.STONE)
        assertEquals(40, col.actualTopY())
        assertEquals(47, col.topY()) // section-rounded, unchanged
        col.setLocal(3, 41, 5, Blocks.STONE)
        col.setLocal(9, 100, 2, Blocks.GLASS)
        assertEquals(100, col.actualTopY())
        // Digging the top cell falls back to the next column.
        col.setLocal(9, 100, 2, Blocks.AIR)
        assertEquals(41, col.actualTopY())
        col.fillColumn(1, 1, 10, 63, Blocks.STONE)
        assertEquals(63, col.actualTopY())
        col.fillColumn(1, 1, 10, 63, Blocks.AIR)
        assertEquals(41, col.actualTopY())
        // Wide ids count as blocks like any other.
        col.setLocal(0, 300, 0, 256)
        assertEquals(300, col.actualTopY())
        assertEquals(300, col.copy().actualTopY())
    }

    @Test
    fun flatSnapshotStopsAtActualTopAndKeepsBorderAbove() {
        val w = World(4242L, 11, true, 0.3f)
        w.ensureChunk(0, 0)
        w.ensureChunk(1, 0)
        w.ensureChunk(-1, 0)
        w.ensureChunk(0, 1)
        w.ensureChunk(0, -1)
        // Centre top at 200 (section top would be 207); a
        // neighbour block one above it still occludes AO.
        w.set(0, 200, 0, Blocks.STONE)
        w.set(-1, 201, 5, Blocks.STONE)
        w.set(16, 201, 5, Blocks.GLASS)
        val flat = w.chunkFlatSnapshot(0, 0)!!
        assertEquals(200, flat.topY)
        assertEquals(18 * (200 + 3) * 18, flat.blocks.size)
        assertEquals(Blocks.STONE, flat.getLocal(0, 200, 0))
        assertEquals(Blocks.STONE, flat.getLocal(-1, 201, 5))
        assertEquals(Blocks.GLASS, flat.getLocal(16, 201, 5))
        assertEquals(Blocks.AIR, flat.getLocal(0, 201, 0))
        assertEquals(Blocks.AIR, flat.getLocal(0, 202, 0))
        // The old snapshot path exports the identical array.
        val old = w.chunkSnapshot(0, 0)!!
        assertEquals(200, old.topY)
        assertTrue(old.exportFlat().contentEquals(flat.blocks))
    }

    @Test
    fun meshAtActualTopEqualsMeshAtSectionTop() {
        val w = World(99L, 11, true, 0.3f)
        for (dz in -1..1) {
            for (dx in -1..1) w.ensureChunk(dx, dz)
        }
        w.set(0, 200, 0, Blocks.STONE)
        w.set(-1, 201, 5, Blocks.STONE)
        val flat = w.chunkFlatSnapshot(0, 0)!!
        val torches = floatArrayOf(0.5f, 205.5f, 0.5f, 1f)
        val atActual = ChunkMesher.buildFlat(flat, torches, false)
        // Reference: scan up to the old section-rounded top
        // through the same snapshot data.
        val sectionTop = flat.topY / 16 * 16 + 15
        val atSection = ChunkMesher.build(
            0, 0, sectionTop,
            { x, y, z -> flat.getLocal(x, y, z) }, torches
        )
        assertTrue(atActual.opaque.contentEquals(atSection.opaque))
        assertTrue(atActual.trans.contentEquals(atSection.trans))
        assertFalse(atActual.isEmpty)
    }

    @Test
    fun valueNoiseAboveMatchesDirectCompare() {
        val thresholds = floatArrayOf(0.5f, 0.73f, 0.8f, 0.86f, 0.9f)
        for (ver in intArrayOf(11, 9, 4, 1)) {
            val w = World(4242L, ver, true, 0.3f)
            var checked = 0
            var above = 0
            for (iz in -40..40) {
                for (ix in -40..40) {
                    // Cave-like arguments, negatives included.
                    val x = ix * 0.37f + iz * 0.11f
                    val z = iz * 0.23f - ix * 0.045f
                    val value = w.valueNoise(x, z)
                    for (t in thresholds) {
                        assertEquals(
                            "ver=$ver x=$x z=$z t=$t value=$value",
                            value > t,
                            w.valueNoiseAbove(x, z, t)
                        )
                        checked++
                        if (value > t) above++
                    }
                }
            }
            assertTrue(checked > 30000)
            assertTrue(above > 0)
        }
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
        // Same goldens as v1.47.0: cave early rejection and
        // snapshot trimming must not move one generated block.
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

    @Test
    fun saveFormatsUnchanged() {
        // No wide edits: TW2, old versions still read it.
        val w = World(4242L, 11, true, 0.3f)
        w.set(1, 20, 2, Blocks.GRASS)
        val enc = w.encodeEdits()
        assertEquals('2'.code.toByte(), enc[2])
        assertFalse(World.hasWideMagic(enc))
        // Wide edit: TW3 round trip keeps the block.
        w.set(3, 22, 3, 256)
        val wide = w.encodeEdits()
        assertEquals('3'.code.toByte(), wide[2])
        assertTrue(World.hasWideMagic(wide))
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(wide))
        restored.ensureChunk(0, 0)
        assertEquals(256, restored.get(3, 22, 3))
        assertEquals(Blocks.GRASS, restored.get(1, 20, 2))
    }
}
