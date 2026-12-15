package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * v1.50.0 performance round: flat snapshot arrays are pooled
 * (exact-size buckets, idempotent
 * release, capped), save encode+write runs on a serial
 * background queue (same-id replacement, different ids never
 * dropped, flush drains, failures do not wedge it), and the
 * snapshot encoder writes byte-identical TW2/TW3 saves.
 * Chunk goldens prove terrain formulas froze.
 */
class V150Test {

    @Test
    fun poolReusesSameSize() {
        // Borrow no longer zero-fills (v1.84.0): the
        // snapshot builder zeroes unwritten cells
        // explicitly; V184Test poisons the pool and
        // checks the snapshot cell for cell.
        val layers = 497
        val first = SnapshotPool.borrow(layers)
        assertEquals(18 * layers * 18, first.size)
        first.fill(7)
        SnapshotPool.giveBack(first)
        val reusesBefore = SnapshotPool.reuseCount()
        val second = SnapshotPool.borrow(layers)
        assertSame(first, second)
        assertEquals(reusesBefore + 1, SnapshotPool.reuseCount())
        SnapshotPool.giveBack(second)
    }

    @Test
    fun poolCapsAndRejectsOddSizes() {
        val pooledBefore = SnapshotPool.pooledCount()
        repeat(20) {
            SnapshotPool.giveBack(ShortArray(18 * 498 * 18))
        }
        val delta = SnapshotPool.pooledCount() - pooledBefore
        assertTrue(delta <= SnapshotPool.MAX_PER_BUCKET)
        assertTrue(
            SnapshotPool.pooledCount() <= SnapshotPool.MAX_TOTAL
        )
        val before = SnapshotPool.pooledCount()
        SnapshotPool.giveBack(ShortArray(100))
        assertEquals(before, SnapshotPool.pooledCount())
    }

    @Test
    fun snapshotReleaseIsIdempotent() {
        val snap = FlatChunkSnapshot(
            0, 0, 496, SnapshotPool.borrow(499)
        )
        val before = SnapshotPool.pooledCount()
        snap.release()
        snap.release()
        snap.release()
        assertEquals(before + 1, SnapshotPool.pooledCount())
    }

    @Test
    fun pooledSnapshotContentMatchesWorld() {
        val world = World(424242L, 11, exaggerated = true)
        for (cz in -1..1) for (cx in -1..1) {
            world.ensureChunk(cx, cz)
        }
        // Two rounds: the second reuses pooled arrays and must
        // still read cell-for-cell like the live world,
        // border columns included.
        repeat(2) {
            val snap = world.chunkFlatSnapshot(0, 0)!!
            try {
                for (y in -1..snap.topY + 1) {
                    for (lz in -1..16) {
                        for (lx in -1..16) {
                            // Border corners are air by design:
                            // only the touching edge columns are
                            // copied, the mesher never reads a
                            // diagonal corner cell.
                            if (y == -1 ||
                                (lx == -1 || lx == 16) &&
                                (lz == -1 || lz == 16)
                            ) continue
                            assertEquals(
                                "lx=$lx y=$y lz=$lz",
                                world.get(lx, y, lz),
                                snap.getLocal(lx, y, lz)
                            )
                        }
                    }
                }
            } finally {
                snap.release()
            }
        }
    }

    @Test
    fun saveQueueReplacesSameIdAndKeepsOthers() {
        val queue = SaveWriteQueue()
        val gate = CountDownLatch(1)
        val order = ArrayList<String>()
        queue.enqueue("blocker") {
            gate.await(10, TimeUnit.SECONDS)
            synchronized(order) { order.add("blocker") }
        }
        // Worker is busy (or about to be); these queue behind it.
        queue.enqueue("a") {
            synchronized(order) { order.add("a-old") }
        }
        queue.enqueue("b") {
            synchronized(order) { order.add("b") }
        }
        queue.enqueue("a") {
            synchronized(order) { order.add("a-new") }
        }
        gate.countDown()
        queue.flush()
        assertEquals(0, queue.pendingCount())
        synchronized(order) {
            assertEquals(
                listOf("blocker", "a-new", "b"), order
            )
        }
    }

    @Test
    fun saveQueueSurvivesFailingTask() {
        val queue = SaveWriteQueue()
        var ran = false
        queue.enqueue("bad") { throw RuntimeException("boom") }
        queue.enqueue("good") { ran = true }
        queue.flush()
        assertTrue(ran)
        assertEquals(0, queue.pendingCount())
    }

    @Test
    fun snapshotEncodingByteIdentical() {
        val world = World(777L, 11, exaggerated = true)
        world.ensureChunk(0, 0)
        world.ensureChunk(1, 0)
        world.set(3, 80, 3, 3)
        world.set(20, 81, 4, 5)
        // No wide blocks: TW2, bytes identical either way.
        val plain = world.encodeEdits()
        assertEquals('2'.code.toByte(), plain[2])
        assertTrue(
            plain.contentEquals(
                World.encodeEditsFrom(
                    world.seed, world.editsSnapshot()
                )
            )
        )
        // A wide block flips to TW3, still byte-identical.
        world.set(4, 82, 4, 257)
        val wide = world.encodeEdits()
        assertEquals('3'.code.toByte(), wide[2])
        assertTrue(
            wide.contentEquals(
                World.encodeEditsFrom(
                    world.seed, world.editsSnapshot()
                )
            )
        )
        // Empty edit table round-trips too.
        val empty = World(1L, 11, exaggerated = true)
        assertTrue(
            empty.encodeEdits().contentEquals(
                World.encodeEditsFrom(
                    empty.seed, empty.editsSnapshot()
                )
            )
        )
        // And the snapshot bytes load back into a fresh world.
        val loaded = World(777L, 11, exaggerated = true)
        assertTrue(
            loaded.applyEncoded(
                World.encodeEditsFrom(
                    world.seed, world.editsSnapshot()
                )
            )
        )
        loaded.ensureChunk(0, 0)
        assertEquals(257, loaded.get(4, 82, 4))
        assertEquals(3, loaded.get(3, 80, 3))
    }

    @Test
    fun editsSnapshotIsDetachedFromLaterEdits() {
        val world = World(99L, 11, exaggerated = true)
        world.ensureChunk(0, 0)
        world.set(1, 70, 1, 3)
        val snap = world.editsSnapshot()
        world.set(2, 70, 2, 5)
        world.set(1, 70, 1, 9)
        val bytes = World.encodeEditsFrom(world.seed, snap)
        val loaded = World(99L, 11, exaggerated = true)
        assertTrue(loaded.applyEncoded(bytes))
        loaded.ensureChunk(0, 0)
        assertEquals(3, loaded.get(1, 70, 1))
        assertTrue(loaded.get(2, 70, 2) != 5)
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
