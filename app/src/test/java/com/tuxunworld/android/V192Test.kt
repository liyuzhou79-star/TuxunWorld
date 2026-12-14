package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * v1.92.0 performance round: partition slot cache,
 * bulk pack buffers, direct-stride surfaceMinY and
 * cached packed upload segment table. Mesh bytes,
 * band assignment, draw/upload verdicts, terrain
 * formulas, save bytes and render-distance
 * semantics are untouched.
 */
class V192Test {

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

    /** Synthetic mesher faces: x carries the face
     *  index marker, y spans bands and deep/rest. */
    private fun faces(count: Int, seed: Int): FloatArray {
        val random = Random(seed)
        val out = FloatArray(count * ChunkMesher.FACE_FLOATS)
        for (f in 0 until count) {
            val baseY = random.nextInt(-10, 420).toFloat()
            for (v in 0 until 6) {
                val at = f * ChunkMesher.FACE_FLOATS +
                    v * ChunkMesher.VERTEX_FLOATS
                out[at] = f.toFloat()
                out[at + 1] = baseY +
                    if (v < 2) 0f else random.nextInt(0, 3).toFloat()
                out[at + 2] = v.toFloat()
                out[at + 3] = 0f
                out[at + 4] = 1f
                out[at + 5] = 0.9f
                out[at + 6] = 7f
            }
        }
        return out
    }

    /** Independent slot formula (the pre-v1.92 shape). */
    private fun expectedSlot(
        data: FloatArray, face: Int, surfaceMinY: Int
    ): Int {
        val at = face * ChunkMesher.FACE_FLOATS
        val y0 = data[at + 1]
        val y1 = data[at + ChunkMesher.VERTEX_FLOATS + 1]
        val minY = if (y0 < y1) y0 else y1
        val maxBands = World.HEIGHT / ChunkMesher.BAND_HEIGHT + 1
        val band = (minY / ChunkMesher.BAND_HEIGHT).toInt()
            .coerceAtLeast(0).coerceAtMost(maxBands - 1)
        var top = data[at + 1]
        for (v in 1..5) {
            val y = data[at + v * ChunkMesher.VERTEX_FLOATS + 1]
            if (y > top) top = y
        }
        val deep = surfaceMinY != Int.MIN_VALUE &&
            top <= surfaceMinY - 2f
        return band * 2 + if (deep) 0 else 1
    }

    private fun checkPartition(
        opaqueCount: Int, transCount: Int,
        seed: Int, surfaceMinY: Int
    ) {
        val opaque = faces(opaqueCount, seed)
        val trans = faces(transCount, seed + 1)
        val bands = ChunkMesher.partitionBands(
            ChunkMesher.MeshData(opaque, trans), surfaceMinY
        )
        // Face conservation and per-slot membership:
        // expand each band back and check every face
        // sits in the slot the old formula assigns,
        // in emission order within the slot.
        var total = 0
        val seenOpaque = ArrayList<Int>()
        val seenTrans = ArrayList<Int>()
        for (band in bands) {
            total += band.opaqueFaces + band.transFaces
            val bandIdx = (band.minY /
                ChunkMesher.BAND_HEIGHT).toInt()
            val slot = bandIdx * 2 + if (band.deep) 0 else 1
            for ((data, seen) in listOf(
                band.opaque to seenOpaque,
                band.trans to seenTrans
            )) {
                var at = 0
                while (at < data.size) {
                    val face = data[at].toInt()
                    seen.add(face)
                    // Rebuild the source face y values
                    // from the indexed corners to judge
                    // the slot independently.
                    val src = if (data === band.opaque) {
                        opaque
                    } else {
                        trans
                    }
                    assertEquals(
                        slot,
                        expectedSlot(src, face, surfaceMinY)
                    )
                    at += ChunkMesher.INDEXED_FACE_FLOATS
                }
            }
        }
        assertEquals(opaqueCount + transCount, total)
        assertEquals(
            (0 until opaqueCount).toSet(), seenOpaque.toSet()
        )
        assertEquals(
            (0 until transCount).toSet(), seenTrans.toSet()
        )
        // Emission order within each slot: faces of one
        // slot appear in ascending source order.
        for (band in bands) {
            for (data in listOf(band.opaque, band.trans)) {
                var last = -1
                var at = 0
                while (at < data.size) {
                    val face = data[at].toInt()
                    assertTrue(face > last)
                    last = face
                    at += ChunkMesher.INDEXED_FACE_FLOATS
                }
            }
        }
    }

    @Test
    fun partitionSlotCacheMatchesOldFormula() {
        checkPartition(3000, 400, 192, 64)
        // Scratch reuse across shrinking/growing sizes
        // must not leak stale slots.
        checkPartition(37, 5, 193, 200)
        checkPartition(5000, 900, 194, 64)
        checkPartition(120, 0, 195, Int.MIN_VALUE)
        checkPartition(0, 250, 196, 10)
    }

    private fun bandData(
        minY: Float, opaqueFaces: Int, transFaces: Int,
        seed: Int
    ): ChunkMesher.BandData {
        val random = Random(seed)
        fun pass(faces: Int): FloatArray {
            val out = FloatArray(
                faces * ChunkMesher.INDEXED_FACE_FLOATS
            )
            for (v in 0 until faces * 4) {
                val at = v * ChunkMesher.VERTEX_FLOATS
                out[at] = random.nextInt(0, 17).toFloat()
                out[at + 1] = minY +
                    random.nextInt(0, 120).toFloat()
                out[at + 2] = random.nextInt(0, 17).toFloat()
                out[at + 3] = random.nextInt(0, 17).toFloat()
                out[at + 4] = random.nextInt(0, 17).toFloat()
                out[at + 5] = random.nextFloat()
                out[at + 6] = random.nextInt(0, 140).toFloat()
            }
            return out
        }
        return ChunkMesher.BandData(
            minY, minY + 128f,
            pass(opaqueFaces), pass(transFaces)
        )
    }

    private fun checkPacked(
        bands: List<ChunkMesher.BandData>
    ) {
        // Expected words/indices from the pure
        // per-vertex formula and the index pattern,
        // captured before packBands releases floats.
        val expectedWords = bands.map { band ->
            listOf(band.opaque, band.trans).map { data ->
                val words = IntArray(
                    data.size / ChunkMesher.VERTEX_FLOATS * 2
                )
                var at = 0
                var wordAt = 0
                while (at < data.size) {
                    ChunkMesher.packVertex(
                        words, wordAt, band.minY,
                        data[at], data[at + 1], data[at + 2],
                        data[at + 3], data[at + 4],
                        data[at + 5], data[at + 6]
                    )
                    wordAt += 2
                    at += ChunkMesher.VERTEX_FLOATS
                }
                words
            }
        }
        val plan = ChunkMesher.packBands(bands)
        assertTrue(plan != null)
        for ((bi, band) in bands.withIndex()) {
            for ((pass, buf) in listOf(
                band.packedOpaque, band.packedTrans
            ).withIndex()) {
                val expected = expectedWords[bi][pass]
                if (expected.isEmpty()) {
                    assertTrue(buf == null)
                } else {
                    val got = IntArray(expected.size)
                    buf!!.duplicate()
                        .order(java.nio.ByteOrder.nativeOrder())
                        .asIntBuffer().get(got)
                    assertArrayEquals(expected, got)
                }
            }
        }
        // Index buffers: segment bases in band order.
        val groupBase = IntArray(plan!!.groups.size)
        val expectedIndex = plan.groups.map {
            ShortArray(it.faces * 6)
        }
        val groupAt = IntArray(plan.groups.size)
        for (band in bands) {
            for (faces in listOf(
                band.opaqueFaces, band.transFaces
            )) {
                val g = band.group
                var at = groupAt[g]
                for (f in 0 until faces) {
                    val b = groupBase[g] + f * 4
                    expectedIndex[g][at++] = b.toShort()
                    expectedIndex[g][at++] = (b + 1).toShort()
                    expectedIndex[g][at++] = (b + 2).toShort()
                    expectedIndex[g][at++] = b.toShort()
                    expectedIndex[g][at++] = (b + 2).toShort()
                    expectedIndex[g][at++] = (b + 3).toShort()
                }
                groupAt[g] = at
                groupBase[g] += faces * 4
            }
        }
        for ((g, group) in plan.groups.withIndex()) {
            val got = ShortArray(expectedIndex[g].size)
            group.indexData.duplicate()
                .order(java.nio.ByteOrder.nativeOrder())
                .asShortBuffer().get(got)
            assertArrayEquals(expectedIndex[g], got)
        }
    }

    @Test
    fun bulkPackMatchesPerVertexFormula() {
        checkPacked(
            listOf(
                bandData(0f, 3000, 200, 201),
                bandData(128f, 1500, 0, 202)
            )
        )
        // Scratch reuse: small after large, then large.
        checkPacked(listOf(bandData(0f, 10, 3, 203)))
        checkPacked(
            listOf(
                bandData(0f, 9000, 500, 204),
                bandData(128f, 9000, 0, 205)
            )
        )
    }

    @Test
    fun surfaceMinYMatchesPerCellFormula() {
        fun snapshot(
            topY: Int, fill: (Int, Int, Int) -> Int
        ): FlatChunkSnapshot {
            val blocks = ShortArray(18 * (topY + 3) * 18)
            for (y in -1..topY + 1) {
                for (lz in -1..16) {
                    for (lx in -1..16) {
                        blocks[((y + 1) * 18 + (lz + 1)) * 18 +
                            (lx + 1)] =
                            fill(lx, y, lz).toShort()
                    }
                }
            }
            return FlatChunkSnapshot(0, 0, topY, blocks)
        }
        fun oldFormula(snap: FlatChunkSnapshot): Int {
            var min = Int.MAX_VALUE
            for (lz in 0..15) {
                for (lx in 0..15) {
                    var top = 0
                    var y = snap.topY
                    while (y >= 0) {
                        val b = snap.getLocal(lx, y, lz)
                        if (Blocks.isSolid(b) &&
                            !Blocks.isTransparent(b)
                        ) {
                            top = y
                            break
                        }
                        y--
                    }
                    if (top < min) min = top
                }
            }
            return if (min == Int.MAX_VALUE) 0 else min
        }
        val cases = listOf(
            // Flat stone surface at 64, air above.
            snapshot(90) { _, y, _ ->
                if (y <= 64) Blocks.STONE else Blocks.AIR
            },
            // One deep pit column pulls the minimum down.
            snapshot(90) { lx, y, lz ->
                val surface = if (lx == 3 && lz == 5) 20 else 64
                if (y <= surface) Blocks.STONE else Blocks.AIR
            },
            // Water/glass above stone do not count.
            snapshot(90) { _, y, _ ->
                when {
                    y <= 50 -> Blocks.STONE
                    y <= 58 -> Blocks.WATER
                    y <= 62 -> Blocks.GLASS
                    else -> Blocks.AIR
                }
            },
            // All air: minimum 0.
            snapshot(40) { _, _, _ -> Blocks.AIR },
            // Solid to the top.
            snapshot(30) { _, _, _ -> Blocks.STONE },
            // Empty column among high columns: 0 early.
            snapshot(90) { lx, y, _ ->
                if (lx == 0) Blocks.AIR
                else if (y <= 80) Blocks.STONE
                else Blocks.AIR
            }
        )
        for (snap in cases) {
            assertEquals(
                oldFormula(snap),
                ChunkMesher.surfaceMinY(snap)
            )
        }
    }

    @Test
    fun packedSegmentTableMatchesOldRebuild() {
        val bands = listOf(
            bandData(0f, 100, 20, 211),
            bandData(128f, 0, 30, 212),
            bandData(256f, 50, 0, 213)
        )
        val plan = ChunkMesher.packBands(bands)!!
        // Old rebuild formula.
        val expected = ArrayList<Int>()
        val groupDst = IntArray(plan.groups.size)
        for (bi in bands.indices) {
            val band = bands[bi]
            if (band.opaqueFaces > 0) {
                expected.addAll(
                    listOf(
                        0, band.group, bi, 0,
                        groupDst[band.group],
                        band.opaqueFaces * 32
                    )
                )
                groupDst[band.group] += band.opaqueFaces * 32
            }
            if (band.transFaces > 0) {
                expected.addAll(
                    listOf(
                        0, band.group, bi, 1,
                        groupDst[band.group],
                        band.transFaces * 32
                    )
                )
                groupDst[band.group] += band.transFaces * 32
            }
        }
        for (g in plan.groups.indices) {
            expected.addAll(
                listOf(1, g, -1, 0, 0, plan.groups[g].indexBytes)
            )
        }
        assertArrayEquals(
            expected.toIntArray(),
            ChunkMesher.packedSegmentTable(bands, plan)
        )
        // Multi-group: vertex segments keep per-group
        // destination offsets.
        val big = listOf(
            bandData(0f, 9000, 0, 214),
            bandData(128f, 9000, 10, 215)
        )
        val bigPlan = ChunkMesher.packBands(big)!!
        assertTrue(bigPlan.groups.size >= 2)
        val table = ChunkMesher.packedSegmentTable(big, bigPlan)
        assertEquals(
            (3 + bigPlan.groups.size) * ChunkMesher.SEG_STRIDE,
            table.size
        )
        var vertexBytes = 0
        var indexBytes = 0
        var at = 0
        while (at < table.size) {
            if (table[at] == 0) {
                vertexBytes += table[at + 5]
            } else {
                indexBytes += table[at + 5]
            }
            at += ChunkMesher.SEG_STRIDE
        }
        assertEquals(
            bigPlan.groups.sumOf { it.vertexBytes },
            vertexBytes
        )
        assertEquals(
            bigPlan.groups.sumOf { it.indexBytes },
            indexBytes
        )
    }

    @Test
    fun wiringGuards() {
        val mesher = source("ChunkMesher.kt")
        assertTrue(mesher.contains("partitionScratch"))
        assertTrue(mesher.contains("slots[face++] = slot"))
        assertTrue(mesher.contains("val slot = slots[face++]"))
        assertTrue(mesher.contains("packScratch"))
        assertTrue(
            mesher.contains("buf.asIntBuffer().put(words, 0, need)")
        )
        assertTrue(mesher.contains("shorts.put(arr, 0, need)"))
        assertTrue(mesher.contains("idx -= 324"))
        assertTrue(mesher.contains("fun packedSegmentTable("))
        val renderer = source("Renderer.kt")
        assertTrue(renderer.contains("result.packedSegments"))
        assertTrue(
            renderer.contains("ChunkMesher.packedSegmentTable(")
        )
        assertTrue(!renderer.contains("segKind"))
    }
}
