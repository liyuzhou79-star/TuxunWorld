package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.random.Random

/**
 * v1.91.0 performance round: whole-section snapshot
 * cursor, stamp-keyed actualTopY cache, single-pass
 * voxel pack stats, cull/scan hoists. Snapshot bytes,
 * draw verdicts, terrain formulas, save bytes and
 * render-distance semantics are untouched.
 */
class V191Test {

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

    /** Column with packed lower sections, an empty gap
     *  section and an unpacked top section. */
    private fun mixedColumn(): ChunkColumn {
        val column = ChunkColumn()
        val random = Random(191)
        for (y in 0 until 32) {
            for (lz in 0 until 16) {
                for (lx in 0 until 16) {
                    column.setLocal(
                        lx, y, lz, 1 + random.nextInt(8)
                    )
                }
            }
        }
        column.compact()
        assertEquals(2, column.packedSectionCount())
        for (lz in 0 until 16) {
            for (lx in 0 until 16) {
                column.setLocal(lx, 50, lz, Blocks.BRICK)
                column.setLocal(lx, 55, lz, Blocks.STONE)
            }
        }
        return column
    }

    @Test
    fun sectionSnapshotCopyMatchesPerRowCopy() {
        val column = mixedColumn()
        // Sections 0/1 packed, 2 empty, 3 unpacked;
        // rows 16 and a truncated top section (rows 8,
        // y 48..55) both checked against per-row copy.
        for ((sectionIndex, rows) in listOf(
            0 to 16, 1 to 16, 2 to 16, 3 to 8, 3 to 16
        )) {
            val dstBase = 7
            val size = dstBase + rows * 324 + 64
            val out = ShortArray(size) { -1 }
            column.copySectionToSnapshot(
                sectionIndex, rows, out, dstBase
            )
            for (ly in 0 until rows) {
                for (lz in 0 until 16) {
                    val dst = dstBase + ly * 324 + lz * 18
                    val src = (ly * 16 + lz) * 16
                    val expected = ShortArray(16) { -1 }
                    if (!column.copySectionRow(
                            sectionIndex, src, expected, 0
                        )
                    ) {
                        expected.fill(0)
                    }
                    assertArrayEquals(
                        "section=$sectionIndex ly=$ly lz=$lz",
                        expected, out.copyOfRange(dst, dst + 16)
                    )
                    // Border gap cells are not written.
                    assertEquals(-1, out[dst + 16].toInt())
                    assertEquals(-1, out[dst + 17].toInt())
                }
            }
        }
    }

    @Test
    fun borderRowCopyMatchesPerLayerCopy() {
        val column = mixedColumn()
        for (srcLz in listOf(0, 7, 15)) {
            val maxY = 56
            val dstBase = 19
            val out = ShortArray(dstBase + (maxY + 1) * 324) { -1 }
            column.copyBorderRowTo(srcLz, maxY, out, dstBase)
            for (y in 0..maxY) {
                val dst = dstBase + y * 324
                val src = ((y and 15) shl 8) or (srcLz shl 4)
                val expected = ShortArray(16) { -1 }
                if (!column.copySectionRow(
                        y shr 4, src, expected, 0
                    )
                ) {
                    expected.fill(0)
                }
                assertArrayEquals(
                    "srcLz=$srcLz y=$y",
                    expected, out.copyOfRange(dst, dst + 16)
                )
            }
        }
    }

    @Test
    fun flatSnapshotStillMatchesExport() {
        val world = World(191191L, 14, true, 0.3f)
        for (dz in -1..1) {
            for (dx in -1..1) world.ensureChunk(dx, dz)
        }
        for ((cx, cz) in listOf(0 to 0, 1 to -1, -1 to 1)) {
            val flat = world.chunkFlatSnapshot(cx, cz)!!
            try {
                val exported = world.chunkSnapshot(cx, cz)!!
                    .exportFlat()
                assertArrayEquals(
                    "chunk $cx,$cz", exported, flat.blocks
                )
            } finally {
                flat.release()
            }
        }
    }

    @Test
    fun actualTopYCacheTracksEditsAndShift() {
        val column = ChunkColumn()
        assertEquals(-1, column.actualTopY())
        assertEquals(-1, column.actualTopY())
        column.setLocal(3, 40, 5, Blocks.STONE)
        assertEquals(40, column.actualTopY())
        assertEquals(40, column.actualTopY())
        column.setLocal(3, 41, 5, Blocks.STONE)
        assertEquals(41, column.actualTopY())
        // Digging the top away lowers the cached top.
        column.setLocal(3, 41, 5, Blocks.AIR)
        assertEquals(40, column.actualTopY())
        column.setLocal(3, 40, 5, Blocks.AIR)
        assertEquals(-1, column.actualTopY())
        // shiftUp moves tops without an edit stamp bump;
        // the cache must not serve the pre-shift value.
        column.setLocal(1, 30, 1, Blocks.STONE)
        assertEquals(30, column.actualTopY())
        column.shiftUp(16)
        assertEquals(46, column.actualTopY())
        // Generated columns: cache equals a fresh scan
        // of column tops through the public read.
        val world = World(20261215L, 14, true, 0.3f)
        val generated = world.generateChunkData(2, -3)
        var scanTop = -1
        for (lz in 0 until 16) {
            for (lx in 0 until 16) {
                val t = generated.columnTopY(lx, lz)
                if (t > scanTop) scanTop = t
            }
        }
        assertEquals(scanTop, generated.actualTopY())
        assertEquals(scanTop, generated.actualTopY())
    }

    @Test
    fun packStatsSinglePassMatchesThreeCounters() {
        val world = World(424242L, 14, true, 0.3f)
        val columns = ArrayList<ChunkColumn>()
        for (dz in -2..2) {
            for (dx in -2..2) {
                columns.add(world.ensureChunk(dx, dz))
            }
        }
        // One column unpacked by an edit, so both forms
        // are present in the resident set.
        world.set(0, 200, 0, Blocks.BRICK)
        val stats = world.voxelPackStats()
        var packed = 0L
        var unpacked = 0L
        var bytes = 0L
        for (column in columns) {
            packed += column.packedSectionCount()
            unpacked += column.unpackedSectionCount()
            bytes += column.residentBytes()
        }
        assertTrue(packed > 0)
        assertTrue(unpacked > 0)
        assertEquals(packed, stats[0])
        assertEquals(unpacked, stats[1])
        assertEquals(bytes, stats[2])
        assertEquals(bytes, world.residentVoxelBytes())
    }

    @Test
    fun candidateOffsetDistanceMatchesDistance() {
        for (radius in listOf(1, 9, 16, 26, 32, 33)) {
            val table = ChunkPipeline.streamCandidates(radius)
            for (candidate in table) {
                val dx = ChunkPipeline.candidateDx(candidate)
                val dz = ChunkPipeline.candidateDz(candidate)
                assertEquals(
                    ChunkPipeline.distance(
                        100 + dx, -50 + dz, 100, -50
                    ),
                    maxOf(abs(dx), abs(dz))
                )
            }
        }
    }

    @Test
    fun hoistsAndStatsUsAreWired() {
        val renderer = source("Renderer.kt")
        assertTrue(renderer.contains("val originXf = originX.toFloat()"))
        assertTrue(renderer.contains("val cullDetail = detailRadius"))
        assertTrue(renderer.contains("while (bi < mesh.bands.size)"))
        assertTrue(renderer.contains("\" statsUs=\" + statsUs"))
        assertTrue(renderer.contains("val farPace = ChunkPipeline.farPerFrame"))
        assertTrue(renderer.contains("pendingBytesMb"))
        val world = source("World.kt")
        assertTrue(world.contains("fun copySectionToSnapshot("))
        assertTrue(world.contains("fun copyBorderRowTo("))
        assertTrue(world.contains("fun packStatsInto("))
        assertTrue(world.contains("centre.copySectionToSnapshot("))
        assertTrue(world.contains("column.copyBorderRowTo("))
    }
}
