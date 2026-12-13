package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * v1.29.0 greedy coplanar merging: expanding every merged
 * rectangle back to unit faces must reproduce the unmerged
 * reference mesh exactly (coverage, tile and corner shades),
 * in plain/hill/peak/cave scenes and around torches, AO
 * corners, shape boxes, water and glass. Face counts print
 * for the CI log; they are host self-test numbers, never a
 * device frame-rate claim.
 */
class V129Test {

    /** Expand a mesh to sorted unit-face / raw-face keys. */
    private fun expandKeys(data: FloatArray): List<String> {
        val out = ArrayList<String>()
        var at = 0
        while (at + ChunkMesher.FACE_FLOATS <= data.size) {
            // Unique corners are vertices 0, 1, 2, 5.
            val cornerIdx = intArrayOf(0, 1, 2, 5)
            val pos = Array(4) { c ->
                val base = at + cornerIdx[c] * ChunkMesher.VERTEX_FLOATS
                floatArrayOf(data[base], data[base + 1], data[base + 2])
            }
            val shades = IntArray(4) { c ->
                data[at + cornerIdx[c] * ChunkMesher.VERTEX_FLOATS + 5]
                    .toRawBits()
            }
            val tile = data[at + 6].roundToInt()
            val integer = pos.all { p ->
                p.all { abs(it - it.roundToInt()) < 0.001f }
            }
            var planeAxis = -1
            if (integer) {
                for (axis in 0..2) {
                    if (pos.all { it[axis] == pos[0][axis] }) {
                        planeAxis = axis
                    }
                }
            }
            if (!integer || planeAxis < 0) {
                // Shape box / water surface face: raw key, must
                // appear verbatim in both meshes.
                val sb = StringBuilder("raw:")
                for (i in at until at + ChunkMesher.FACE_FLOATS) {
                    sb.append(data[i].toRawBits()).append(',')
                }
                out.add(sb.toString())
                at += ChunkMesher.FACE_FLOATS
                continue
            }
            val others = (0..2).filter { it != planeAxis }
            val aAxis = others[0]
            val bAxis = others[1]
            val aMin = pos.minOf { it[aAxis] }.roundToInt()
            val aMax = pos.maxOf { it[aAxis] }.roundToInt()
            val bMin = pos.minOf { it[bAxis] }.roundToInt()
            val bMax = pos.maxOf { it[bAxis] }.roundToInt()
            // Winding normal sign on the plane axis.
            val e1 = FloatArray(3) { pos[1][it] - pos[0][it] }
            val e2 = FloatArray(3) { pos[2][it] - pos[0][it] }
            val normal = floatArrayOf(
                e1[1] * e2[2] - e1[2] * e2[1],
                e1[2] * e2[0] - e1[0] * e2[2],
                e1[0] * e2[1] - e1[1] * e2[0]
            )
            val dirCode = planeAxis * 2 +
                if (normal[planeAxis] > 0f) 0 else 1
            // Tile-local UV extent must match the cell extent:
            // no stretched texture on merged faces.
            var uMax = 0f
            var vMax = 0f
            for (c in cornerIdx) {
                val base = at + c * ChunkMesher.VERTEX_FLOATS
                if (data[base + 3] > uMax) uMax = data[base + 3]
                if (data[base + 4] > vMax) vMax = data[base + 4]
            }
            val wCells = aMax - aMin
            val hCells = bMax - bMin
            val uvExtents = listOf(
                uMax + ChunkMesher.UV_EPS,
                vMax + ChunkMesher.UV_EPS
            ).sorted()
            val cellExtents = listOf(
                wCells.toFloat(), hCells.toFloat()
            ).sorted()
            assertTrue(
                "uv extent $uMax x $vMax vs cells $wCells x $hCells",
                abs(uvExtents[0] - cellExtents[0]) < 0.01f &&
                    abs(uvExtents[1] - cellExtents[1]) < 0.01f
            )
            assertTrue(tile in 0 until Textures.COLS * Textures.ROWS)
            for (a in aMin until aMax) {
                for (b in bMin until bMax) {
                    out.add(
                        "unit:$dirCode:${pos[0][planeAxis].roundToInt()}" +
                            ":$a:$b:$tile:" +
                            shades.joinToString(",")
                    )
                }
            }
            at += ChunkMesher.FACE_FLOATS
        }
        return out.sorted()
    }

    private fun scene(
        topY: Int,
        torches: List<FloatArray> = emptyList(),
        fill: (Int, Int, Int) -> Byte
    ): Pair<ChunkMesher.MeshData, ChunkMesher.MeshData> {
        val get = { x: Int, y: Int, z: Int ->
            if (x in -1..16 && z in -1..16 && y in -1..topY + 1) {
                fill(x, y, z)
            } else {
                Blocks.AIR
            }
        }
        val merged = ChunkMesher.build(0, 0, topY, get, torches, true)
        val reference = ChunkMesher.build(0, 0, topY, get, torches, false)
        return merged to reference
    }

    private fun assertEquivalent(
        name: String,
        pair: Pair<ChunkMesher.MeshData, ChunkMesher.MeshData>
    ) {
        val (merged, reference) = pair
        assertEquals(
            "$name opaque coverage",
            expandKeys(reference.opaque), expandKeys(merged.opaque)
        )
        assertEquals(
            "$name trans coverage",
            expandKeys(reference.trans), expandKeys(merged.trans)
        )
        // Transparent pass is never merged: byte-identical.
        assertArrayEquals(reference.trans, merged.trans, 0f)
        val mergedFaces = merged.totalFloats / ChunkMesher.FACE_FLOATS
        val refFaces = reference.totalFloats / ChunkMesher.FACE_FLOATS
        println(
            "GREEDY $name faces $refFaces -> $mergedFaces"
        )
        assertTrue("$name must not gain faces", mergedFaces <= refFaces)
    }

    @Test
    fun plainMergesToHandfulOfFaces() {
        ChunkMesher.aoStrength = 0.55f
        val pair = scene(2) { _, y, _ ->
            when (y) {
                0 -> Blocks.STONE
                1 -> Blocks.GRASS
                else -> Blocks.AIR
            }
        }
        assertEquivalent("plain", pair)
        val faces = pair.first.opaque.size / ChunkMesher.FACE_FLOATS
        // Top, bottom and four sides, split only by block/tile.
        assertTrue("plain faces $faces", faces <= 12)
    }

    @Test
    fun hillsPeakCaveEquivalent() {
        ChunkMesher.aoStrength = 0.55f
        val hills = scene(31) { x, y, z ->
            val h = 10 + ((x * 3 + z * 5) % 7) + ((x + z) % 3)
            when {
                y < h - 2 -> Blocks.STONE
                y < h -> Blocks.DIRT
                y == h -> Blocks.GRASS
                else -> Blocks.AIR
            }
        }
        assertEquivalent("hills", hills)
        assertTrue(
            hills.first.opaque.size < hills.second.opaque.size
        )
        val peak = scene(79) { x, y, z ->
            val d = abs(x - 8) + abs(z - 8)
            val h = 72 - d * 6
            when {
                y < h - 3 -> Blocks.STONE
                y < h -> Blocks.GRAVEL
                y == h -> Blocks.SNOW
                else -> Blocks.AIR
            }
        }
        assertEquivalent("peak", peak)
        assertTrue(peak.first.opaque.size < peak.second.opaque.size)
        val cave = scene(31) { x, y, z ->
            val tunnel = abs(y - (12 + (x * 2 + z) % 9)) <= 1 &&
                (z in 4..11)
            val shaft = x == 8 && z == 8 && y in 8..31
            when {
                tunnel || shaft -> Blocks.AIR
                (x + y + z) % 23 == 0 -> Blocks.GOLD
                y > 28 -> Blocks.DIRT
                else -> Blocks.STONE
            }
        }
        assertEquivalent("cave", cave)
    }

    @Test
    fun torchAoShapeWaterGlassEquivalent() {
        ChunkMesher.aoStrength = 0.8f
        val torches = listOf(
            floatArrayOf(4.5f, 6.5f, 4.5f, 1f),
            floatArrayOf(12.5f, 3.5f, 12.5f, 1.3f)
        )
        val pair = scene(15, torches) { x, y, z ->
            when {
                y == 0 -> Blocks.STONE
                // Corner walls: AO gradients on the inner faces.
                (x == 0 || z == 0) && y in 1..6 -> Blocks.BRICK
                x == 4 && z == 4 && y == 5 -> Blocks.TORCH
                x in 10..11 && z in 10..11 && y == 1 -> Blocks.WATER
                x == 12 && z == 12 && y == 1 -> Blocks.GLASS
                x == 13 && z == 13 && y == 1 -> Blocks.ICE
                x == 6 && z == 10 && y == 1 -> Blocks.STAIRS
                x == 7 && z == 10 && y == 1 -> Blocks.FENCE
                x in 8..9 && z == 6 && y in 1..2 -> Blocks.LEAVES_DARK
                x == 2 && z == 12 && y in 1..3 -> Blocks.LOG
                else -> Blocks.AIR
            }
        }
        assertEquivalent("mixed", pair)
    }

    @Test
    fun mergedRectanglesStayInsideBands() {
        ChunkMesher.aoStrength = 0f
        // A 70-tall cliff wall: side rectangles must split at
        // the 32-block band boundaries (32 and 64).
        val pair = scene(79) { x, y, _ ->
            if (x < 8 && y <= 70) Blocks.STONE else Blocks.AIR
        }
        assertEquivalent("cliff", pair)
        val data = pair.first.opaque
        var at = 0
        var sawMergedSide = false
        while (at + ChunkMesher.FACE_FLOATS <= data.size) {
            var minY = Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            var vMax = 0f
            for (v in 0 until 6) {
                val base = at + v * ChunkMesher.VERTEX_FLOATS
                if (data[base + 1] < minY) minY = data[base + 1]
                if (data[base + 1] > maxY) maxY = data[base + 1]
                if (data[base + 4] > vMax) vMax = data[base + 4]
            }
            if (maxY - minY > 1f) {
                sawMergedSide = true
                assertEquals(
                    "rect y $minY..$maxY crosses a band",
                    (minY / ChunkMesher.BAND_HEIGHT).toInt(),
                    ((maxY - 0.5f) / ChunkMesher.BAND_HEIGHT).toInt()
                )
            }
            at += ChunkMesher.FACE_FLOATS
        }
        assertTrue(sawMergedSide)
        // Bands still partition the merged mesh losslessly.
        val bands = ChunkMesher.partitionBands(pair.first)
        assertEquals(
            pair.first.totalFloats / ChunkMesher.FACE_FLOATS *
                ChunkMesher.INDEXED_FACE_FLOATS,
            bands.sumOf { it.totalFloats }
        )
    }

    @Test
    fun realChunkEquivalentAndDeterministic() {
        ChunkMesher.aoStrength = 0.55f
        val world = World(
            4242L, generatorVersion = 10, exaggerated = true,
            exaggeratedLevel = 0.3f
        )
        world.ensureChunk(0, 0)
        world.ensureChunk(1, 0)
        world.ensureChunk(-1, 0)
        world.ensureChunk(0, 1)
        world.ensureChunk(0, -1)
        val snapshot = world.chunkFlatSnapshot(0, 0)!!
        val torches = listOf(floatArrayOf(8.5f, 40.5f, 8.5f, 1f))
        val get = { x: Int, y: Int, z: Int ->
            snapshot.getLocal(x, y, z)
        }
        val merged = ChunkMesher.build(
            0, 0, snapshot.topY, get, torches, true
        )
        val again = ChunkMesher.build(
            0, 0, snapshot.topY, get, torches, true
        )
        assertArrayEquals(merged.opaque, again.opaque, 0f)
        val reference = ChunkMesher.build(
            0, 0, snapshot.topY, get, torches, false
        )
        assertEquivalent("real", merged to reference)
    }
}
