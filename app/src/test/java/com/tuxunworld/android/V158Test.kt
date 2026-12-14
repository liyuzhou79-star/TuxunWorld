package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.58.0 performance round: incremental save snapshots
 * (only chunks edited since the last snapshot are recopied
 * on the main thread), entity-box corner pre-rotation,
 * precipitation frame constants, and generator duplicate
 * work removed (cave-noise column bases, slope-gravel hash
 * cached per column, decoration slope/roll2 gated, giant
 * trees reusing the known height). All exact equivalents;
 * chunk goldens prove terrain froze.
 */
class V158Test {

    private fun buildWorld(): World {
        val w = World(777L, 11, false, 0.3f)
        for (cz in 0 until 4) for (cx in 0 until 4) {
            for (i in 0 until 100) {
                w.set(
                    cx * 16 + (i and 15), 40 + (i shr 4),
                    cz * 16 + ((i shr 2) and 15), Blocks.STONE
                )
            }
        }
        return w
    }

    @Test
    fun incrementalSnapshotCopiesOnlyDirtyChunks() {
        val w = buildWorld()
        val first = w.editsSnapshot()
        // First snapshot copies everything (16 chunks x 100).
        assertEquals(1600, w.lastSnapshotCopiedEntries)
        assertArrayEquals(
            w.encodeEdits(),
            World.encodeEditsFrom(w.seed, first)
        )
        // No change: nothing recopied, bytes identical.
        val second = w.editsSnapshot()
        assertEquals(0, w.lastSnapshotCopiedEntries)
        assertArrayEquals(
            World.encodeEditsFrom(w.seed, first),
            World.encodeEditsFrom(w.seed, second)
        )
        // One cell in one chunk: only that chunk recopies.
        w.set(3, 90, 3, Blocks.DIRT)
        val third = w.editsSnapshot()
        assertEquals(101, w.lastSnapshotCopiedEntries)
        assertArrayEquals(
            w.encodeEdits(),
            World.encodeEditsFrom(w.seed, third)
        )
        // A brand-new chunk copies only itself.
        w.set(16 * 9 + 1, 60, 16 * 9 + 1, Blocks.PLANKS)
        val fourth = w.editsSnapshot()
        assertEquals(1, w.lastSnapshotCopiedEntries)
        assertArrayEquals(
            w.encodeEdits(),
            World.encodeEditsFrom(w.seed, fourth)
        )
    }

    @Test
    fun incrementalSnapshotStaysDetached() {
        val w = buildWorld()
        val snap = w.editsSnapshot()
        val before = World.encodeEditsFrom(w.seed, snap)
        // Later edits replace cache entries; the handed-out
        // snapshot must not move (save worker encodes it
        // while play continues).
        w.set(3, 40, 0, Blocks.BRICK)
        w.set(16 * 20, 70, 16 * 20, Blocks.PLANKS)
        w.editsSnapshot()
        assertArrayEquals(
            before, World.encodeEditsFrom(w.seed, snap)
        )
    }

    @Test
    fun snapshotAfterLoadRecopiesLoadedChunks() {
        val src = buildWorld()
        // Wide id forces TW3; round-trip through applyEncoded.
        src.set(1, 100, 1, 273)
        val bytes = src.encodeEdits()
        val dst = World(777L, 11, false, 0.3f)
        dst.set(16 * 30, 50, 16 * 30, Blocks.DIRT)
        val preLoad = dst.editsSnapshot()
        assertEquals(1, dst.lastSnapshotCopiedEntries)
        assertTrue(dst.applyEncoded(bytes))
        val snap = dst.editsSnapshot()
        // Loaded chunks (1601 entries) recopy; the untouched
        // pre-load chunk does not.
        assertEquals(1601, dst.lastSnapshotCopiedEntries)
        assertArrayEquals(
            dst.encodeEdits(),
            World.encodeEditsFrom(dst.seed, snap)
        )
        // And the pre-load snapshot is still detached.
        assertEquals(
            1,
            preLoad.values.sumOf { it.size }
        )
        // Second snapshot after load copies nothing.
        dst.editsSnapshot()
        assertEquals(0, dst.lastSnapshotCopiedEntries)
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
