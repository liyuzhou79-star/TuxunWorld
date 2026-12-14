package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * v1.90.0 performance round: incremental bit-cursor
 * packed encode/decode, band-cached snapshot side
 * columns, far arbitration after fog/frustum culls.
 * Cell values, snapshot bytes, draw verdicts, terrain
 * formulas, save bytes and render-distance semantics
 * are untouched.
 */
class V190Test {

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

    /** Hand-packed section with [kinds] palette entries
     *  (bits 1..6) filled by the addressed formula, so
     *  the cursor paths are checked against an
     *  independent encoder, not against themselves. */
    private fun handPacked(kinds: Int): Pair<PackedSection, ShortArray> {
        val bits = PackedSection.bitsFor(kinds)
        assertTrue(bits in 1..6)
        val palette = ShortArray(kinds) { (it * 7 + 1).toShort() }
        val cells = ShortArray(4096)
        val random = Random(190 + kinds)
        val data = LongArray((4096 * bits + 63) / 64 + 1)
        for (local in 0 until 4096) {
            val index = random.nextInt(kinds)
            cells[local] = palette[index]
            val bitPos = local * bits
            val word = bitPos ushr 6
            val shift = bitPos and 63
            data[word] = data[word] or (index.toLong() shl shift)
            if (shift + bits > 64) {
                data[word + 1] = data[word + 1] or
                    (index.toLong() ushr (64 - shift))
            }
        }
        return PackedSection(palette, bits, data) to cells
    }

    @Test
    fun cursorDecodeMatchesAddressedGetAllBits() {
        for (kinds in listOf(1, 2, 3, 4, 5, 8, 9, 16, 17, 32, 33, 64)) {
            val (packed, cells) = handPacked(kinds)
            // Whole-section cursor decode at an offset.
            val out = ShortArray(4096 + 37) { -1 }
            packed.decodeInto(out, 37)
            assertArrayEquals(
                "kinds=$kinds decodeInto",
                cells, out.copyOfRange(37, 37 + 4096)
            )
            // Row cursor decode at every row start,
            // including rows straddling word edges.
            val row = ShortArray(16)
            for (src in 0 until 4096 step 16) {
                packed.decodeRow(src, row, 0)
                assertArrayEquals(
                    "kinds=$kinds row src=$src",
                    cells.copyOfRange(src, src + 16), row
                )
            }
            // Addressed get still agrees everywhere.
            for (local in 0 until 4096) {
                assertEquals(
                    cells[local].toInt(), packed.get(local)
                )
            }
        }
    }

    @Test
    fun packEncodeCursorRoundTripsGeneratedChunks() {
        val world = World(20261215L, 14, true, 0.3f)
        for (cz in -2..2) {
            for (cx in -2..2) {
                val column = world.generateChunkData(cx, cz)
                assertTrue(column.packedSectionCount() > 0)
                val packedSnapshot = column.snapshot()
                // Unpack everything by writing a cell in
                // each section, then re-pack: the cursor
                // encoder must reproduce the same cells.
                val top = column.actualTopY()
                var y = 0
                while (y <= top) {
                    val old = column.getLocal(0, y, 0)
                    column.setLocal(0, y, 0, Blocks.BRICK)
                    column.setLocal(0, y, 0, old)
                    y += 16
                }
                column.compact()
                assertArrayEquals(
                    "chunk $cx,$cz",
                    packedSnapshot, column.snapshot()
                )
            }
        }
    }

    @Test
    fun copyColumnToMatchesPerCellReads() {
        // Mixed column: packed lower sections, an empty
        // gap section, an unpacked top section.
        val column = ChunkColumn()
        val random = Random(190)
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
        // Top section stays unpacked (written after
        // compact); section 2 (y 32..47) stays empty.
        for (lz in 0 until 16) {
            for (lx in 0 until 16) {
                column.setLocal(lx, 50, lz, Blocks.BRICK)
            }
        }
        for (lx in listOf(0, 5, 15)) {
            for (lz in listOf(0, 9, 15)) {
                val maxY = 55
                val out = ShortArray((maxY + 1) * 3) { -1 }
                column.copyColumnTo(lx, lz, maxY, out, 1, 3)
                for (y in 0..maxY) {
                    assertEquals(
                        "lx=$lx lz=$lz y=$y",
                        column.getLocal(lx, y, lz),
                        out[1 + y * 3].toInt()
                    )
                }
            }
        }
    }

    @Test
    fun flatSnapshotStillMatchesExport() {
        val world = World(777L, 14, true, 0.3f)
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
    }

    @Test
    fun arbitrationRunsAfterFogAndFrustumCulls() {
        val renderer = source("Renderer.kt")
        val cullLoop = renderer.substringAfter(
            "for (mi in 0 until chunkSnapshotCount)"
        )
        val fogAt = cullLoop.indexOf("diagFogCulled++")
        val frustumAt = cullLoop.indexOf("diagFrustumCulled++")
        val arbitrationAt = cullLoop.indexOf(
            "ChunkPipeline.fullDrawSkipped("
        )
        assertTrue(fogAt >= 0 && frustumAt > fogAt)
        assertTrue(arbitrationAt > frustumAt)
        // Saved-lookup counter is wired into heapParts
        // and reset with the other per-second counters.
        assertTrue(renderer.contains("\" cullFarSkip=\""))
        assertTrue(renderer.contains("cntCullFarSkip = 0"))
        assertTrue(
            renderer.contains("if (meshDist > detailRadius) cntCullFarSkip++")
        )
    }

    @Test
    fun cursorPathsAreWired() {
        val world = source("World.kt")
        assertTrue(world.contains("fun decodeInto("))
        assertTrue(world.contains("fun decodeRow("))
        assertTrue(world.contains("p.decodeRow(src, out, dst)"))
        assertTrue(world.contains("p.decodeInto(out, 0)"))
        assertTrue(world.contains("fun copyColumnTo("))
        assertTrue(world.contains("column.copyColumnTo("))
    }
}
