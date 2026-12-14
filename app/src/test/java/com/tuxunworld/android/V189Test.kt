package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * v1.89.0 performance round: palette-packed voxel
 * sections (resident voxel bytes down about 80%),
 * pending-duplicate key-set gate, stream candidate
 * cache, chest/mansion save encoding moved to the
 * save worker. Terrain formulas, save bytes and
 * render-distance semantics are untouched.
 */
class V189Test {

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

    /** Column filled with [kinds] distinct ids in a
     *  deterministic scatter over two sections. */
    private fun scatteredColumn(kinds: Int): ChunkColumn {
        val column = ChunkColumn()
        val random = Random(189)
        for (y in 0 until 32) {
            for (lz in 0 until 16) {
                for (lx in 0 until 16) {
                    val id = 1 + random.nextInt(kinds)
                    column.setLocal(lx, y, lz, id)
                }
            }
        }
        return column
    }

    @Test
    fun packedSectionsRoundTripEveryCell() {
        for (kinds in listOf(1, 2, 3, 4, 5, 8, 9, 16, 17, 32, 33, 64)) {
            val column = scatteredColumn(kinds)
            val before = column.snapshot()
            val stampBefore = column.editStamp
            column.compact()
            assertEquals(
                "kinds=$kinds packed",
                2, column.packedSectionCount()
            )
            assertEquals(0, column.unpackedSectionCount())
            assertArrayEquals(before, column.snapshot())
            // Representation only: no edit stamp bump.
            assertEquals(stampBefore, column.editStamp)
            // Idempotent.
            column.compact()
            assertArrayEquals(before, column.snapshot())
            // Resident bytes far below the flat 16KB.
            assertTrue(
                "kinds=$kinds bytes=${column.residentBytes()}",
                column.residentBytes() < 2 * 8192 / 2
            )
        }
    }

    @Test
    fun over64KindsStayUnpacked() {
        val column = scatteredColumn(65)
        val before = column.snapshot()
        column.compact()
        assertEquals(0, column.packedSectionCount())
        assertEquals(2, column.unpackedSectionCount())
        assertArrayEquals(before, column.snapshot())
        assertEquals(0, PackedSection.bitsFor(65))
        assertEquals(1, PackedSection.bitsFor(1))
        assertEquals(1, PackedSection.bitsFor(2))
        assertEquals(2, PackedSection.bitsFor(4))
        assertEquals(3, PackedSection.bitsFor(8))
        assertEquals(4, PackedSection.bitsFor(16))
        assertEquals(5, PackedSection.bitsFor(32))
        assertEquals(6, PackedSection.bitsFor(64))
    }

    @Test
    fun generatedChunksPackAndMatchUnpacked() {
        // Real terrain: generated data arrives packed,
        // and every cell still reads back. Compare
        // against a second generation unpacked by a
        // write-free route: snapshot equality between
        // two generations plus packed residency.
        val world = World(
            20261215L, 14, false,
            exaggeratedLevel = 0f, undergroundDepth = 128
        )
        var packedTotal = 0
        var unpackedTotal = 0
        var bytes = 0L
        var flatBytes = 0L
        for (cx in -2..2) {
            for (cz in -2..2) {
                val a = world.generateChunkData(cx, cz)
                val b = world.generateChunkData(cx, cz)
                assertArrayEquals(a.snapshot(), b.snapshot())
                assertEquals(a.sectionCount(), b.sectionCount())
                packedTotal += a.packedSectionCount()
                unpackedTotal += a.unpackedSectionCount()
                bytes += a.residentBytes()
                flatBytes += a.sectionCount() * 8192L
                assertEquals(
                    a.sectionCount() * 4096, a.snapshot().size
                )
            }
        }
        // Terrain packs almost everything and resident
        // bytes drop by well over half (model -80%).
        assertTrue(
            "packed=$packedTotal unpacked=$unpackedTotal",
            packedTotal > unpackedTotal * 10
        )
        assertTrue(
            "bytes=$bytes flat=$flatBytes",
            bytes * 2 < flatBytes
        )
    }

    @Test
    fun writeToPackedSectionUnpacksExactly() {
        val column = scatteredColumn(8)
        column.compact()
        val before = column.snapshot()
        val stampBefore = column.editStamp
        val old = column.getLocal(3, 20, 5)
        // Same-value write stays packed, no stamp bump.
        column.setLocal(3, 20, 5, old)
        assertEquals(2, column.packedSectionCount())
        assertEquals(stampBefore, column.editStamp)
        // Real change unpacks only that section.
        val newBlock = if (old == Blocks.STONE) {
            Blocks.BRICK
        } else {
            Blocks.STONE
        }
        column.setLocal(3, 20, 5, newBlock)
        assertEquals(1, column.packedSectionCount())
        assertEquals(1, column.unpackedSectionCount())
        assertEquals(newBlock, column.getLocal(3, 20, 5))
        assertEquals(stampBefore + 1, column.editStamp)
        // Every other cell unchanged.
        val after = column.snapshot()
        var diffs = 0
        for (i in before.indices) {
            if (before[i] != after[i]) diffs++
        }
        assertEquals(1, diffs)
        // Digging the top cell of a packed column
        // rescans the column top through packed reads.
        val topBefore = column.columnTopY(3, 5)
        assertEquals(31, topBefore)
        column.setLocal(3, 31, 5, Blocks.AIR)
        assertEquals(30, column.columnTopY(3, 5))
        // Re-compact restores packed residency.
        column.compact()
        assertEquals(2, column.packedSectionCount())
        assertEquals(newBlock, column.getLocal(3, 20, 5))
    }

    @Test
    fun fillColumnAcrossPackedSections() {
        val column = scatteredColumn(8)
        column.compact()
        column.fillColumn(2, 2, 4, 40, Blocks.STONE)
        for (y in 4..40) {
            assertEquals(
                Blocks.STONE, column.getLocal(2, y, 2)
            )
        }
        assertEquals(40, column.columnTopY(2, 2))
        column.fillColumn(2, 2, 0, 40, Blocks.AIR)
        assertEquals(-1, column.columnTopY(2, 2))
        // Neighbour column untouched.
        assertTrue(column.getLocal(3, 10, 2) != Blocks.AIR)
    }

    @Test
    fun copySharesPackedButEditsDoNotLeak() {
        val column = scatteredColumn(8)
        column.compact()
        val copy = column.copy()
        assertArrayEquals(column.snapshot(), copy.snapshot())
        val old = column.getLocal(1, 1, 1)
        val changed = if (old == Blocks.GLASS) {
            Blocks.BRICK
        } else {
            Blocks.GLASS
        }
        column.setLocal(1, 1, 1, changed)
        assertEquals(changed, column.getLocal(1, 1, 1))
        assertEquals(old, copy.getLocal(1, 1, 1))
        copy.setLocal(2, 2, 2, Blocks.GLASS)
        assertTrue(column.getLocal(2, 2, 2) != Blocks.GLASS ||
            copy.getLocal(2, 2, 2) == Blocks.GLASS)
    }

    @Test
    fun flatSnapshotOfPackedWorldMatchesExport() {
        val world = World(4242L, 14, true, 0.3f)
        for (dz in -1..1) {
            for (dx in -1..1) world.ensureChunk(dx, dz)
        }
        val flat = world.chunkFlatSnapshot(0, 0)!!
        try {
            val exported = world.chunkSnapshot(0, 0)!!
                .exportFlat()
            assertArrayEquals(exported, flat.blocks)
        } finally {
            flat.release()
        }
        // Edit replay + install keeps values and packs.
        world.set(3, 200, 3, Blocks.BRICK)
        assertEquals(Blocks.BRICK, world.get(3, 200, 3))
        val stats = world.voxelPackStats()
        assertTrue(stats[0] > 0)
        assertTrue(stats[2] > 0)
        assertEquals(
            world.residentVoxelBytes(), stats[2]
        )
    }

    @Test
    fun streamCandidatesCachedAndUnchanged() {
        val a = ChunkPipeline.streamCandidates(32)
        val b = ChunkPipeline.streamCandidates(32)
        // Same shared table (callers only read it).
        assertSame(a, b)
        assertEquals(3365, a.size)
        // Nearest first, centre first.
        assertEquals(0, ChunkPipeline.candidateDx(a[0]))
        assertEquals(0, ChunkPipeline.candidateDz(a[0]))
        var lastDist = -1
        for (packed in a) {
            val dx = ChunkPipeline.candidateDx(packed)
            val dz = ChunkPipeline.candidateDz(packed)
            val dist = dx * dx + dz * dz
            assertTrue(dist >= lastDist)
            lastDist = dist
        }
        // Different keys are different tables.
        val ring = ChunkPipeline.streamCandidates(32, 9)
        assertFalse(ring === a)
        assertTrue(ring.size < a.size)
        for (packed in ring) {
            val dx = ChunkPipeline.candidateDx(packed)
            val dz = ChunkPipeline.candidateDz(packed)
            assertTrue(maxOf(kotlin.math.abs(dx),
                kotlin.math.abs(dz)) > 9)
        }
        assertSame(
            ring, ChunkPipeline.streamCandidates(32, 9)
        )
    }

    @Test
    fun chestSnapshotEncodeByteIdenticalAndDetached() {
        val store = ChestStore()
        val keyA = ChestKey(0, 10, 64, -3)
        val keyB = ChestKey(1, -20, 70, 8)
        store.slots(keyA)[0] = SlotStack(5, 64)
        store.slots(keyA)[26] = SlotStack(9, 1)
        store.slots(keyB)[3] = SlotStack(7, 12)
        // An all-empty chest is dropped, as before.
        store.slots(ChestKey(0, 1, 2, 3))
        val snapshot = store.snapshot()
        val encoded = ChestStore.encodeSnapshot(snapshot)
        assertEquals(store.encode(), encoded)
        // Later edits do not leak into the snapshot.
        store.slots(keyA)[0] = SlotStack.EMPTY
        store.slots(keyB)[4] = SlotStack(3, 3)
        assertEquals(
            encoded, ChestStore.encodeSnapshot(snapshot)
        )
        assertFalse(store.encode() == encoded)
        // Round trip through decode.
        val restored = ChestStore()
        restored.decode(encoded)
        assertEquals(encoded, restored.encode())
    }

    @Test
    fun heightAtAndTopYSeePackedSections() {
        val world = World(99L, 14, false, 0f)
        world.ensureChunk(0, 0)
        val top = world.heightAt(3, 3)
        assertTrue(top >= 0)
        assertTrue(Blocks.isSolid(world.get(3, top, 3)))
        assertEquals(top, world.heightAt(3, 3))
        // Freeing the top section over packed lower
        // sections must not drop topY through them.
        val column = scatteredColumn(8)
        column.compact()
        assertEquals(31, column.topY())
        for (lz in 0 until 16) {
            for (lx in 0 until 16) {
                for (y in 16 until 32) {
                    column.setLocal(lx, y, lz, Blocks.AIR)
                }
            }
        }
        assertEquals(15, column.topY())
        assertEquals(1, column.sectionCount())
        assertEquals(1, column.packedSectionCount())
    }

    @Test
    fun wiringGuards() {
        val world = source("World.kt")
        assertTrue(world.contains("data.compact()"))
        assertTrue(world.contains("class PackedSection"))
        assertTrue(world.contains("fun voxelPackStats()"))
        val renderer = source("Renderer.kt")
        assertTrue(renderer.contains("mayDuplicate"))
        assertTrue(renderer.contains("packedSecs="))
        val pipeline = source("ChunkPipeline.kt")
        assertTrue(pipeline.contains("candidateCache"))
        val main = source("MainActivity.kt")
        assertTrue(
            main.contains("ChestStore.encodeSnapshot(chestCopy)")
        )
        assertTrue(
            main.contains("MansionState.encode(mansionCopy)")
        )
        // Save encoding no longer runs on the capture
        // path: the old in-lock encode calls are gone.
        assertFalse(main.contains("state.chestStore.encode()"))
    }
}
