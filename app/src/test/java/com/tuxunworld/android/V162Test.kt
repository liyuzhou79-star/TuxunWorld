package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.62.0 performance round: native mesher neighbour
 * reads through constant snapshot offsets (centre row
 * pointer, AO/water reads likewise), block flags passed
 * to face visibility instead of re-read per face, shape
 * box origin/size and no-AO shade computed once, torch
 * finite check word-parallel, greedy bucket derived
 * once per record; Kotlin mesher mirrors the class /
 * shade / box / bucket hoists; drop shadow and mini-cube
 * vertices bulk-written; tree candidates read the
 * sampling grid by advancing cell index and decoration
 * branches share one snow-line read. All exact
 * equivalents; chunk goldens prove terrain froze.
 */
class V162Test {

    @Test
    fun faceVisibleMatchesReferenceDecision() {
        // Reference form of the pre-v1.62.0 decision.
        fun reference(block: Int, neighbor: Int): Boolean {
            if (neighbor == Blocks.AIR) return true
            // v3.7.0: same fluid hides, opposite keeps.
            if (WaterFlow.isWater(block)) {
                return !WaterFlow.isWater(neighbor) &&
                    Blocks.isTransparent(neighbor)
            }
            if (Fluid.isLava(block)) {
                return !Fluid.isLava(neighbor) &&
                    Blocks.isTransparent(neighbor)
            }
            if (block == Blocks.GLASS ||
                Building.isColoredGlass(block)
            ) {
                return neighbor != Blocks.GLASS &&
                    !Building.isColoredGlass(neighbor) &&
                    Blocks.isTransparent(neighbor)
            }
            return Blocks.isTransparent(neighbor)
        }
        val ids = ArrayList<Int>()
        for (id in 0..Blocks.MAX_ID) ids.add(id)
        for (block in ids) {
            for (neighbor in ids) {
                assertEquals(
                    "faceVisible($block, $neighbor)",
                    reference(block, neighbor),
                    ChunkMesher.faceVisible(block, neighbor)
                )
            }
        }
    }

    @Test
    fun meshSceneDeterministicAndTransExact() {
        val savedAo = ChunkMesher.aoStrength
        try {
            for (ao in floatArrayOf(0f, 0.55f, 0.8f)) {
                ChunkMesher.aoStrength = ao
                val topY = 24
                val cells = HashMap<Long, Int>()
                fun key(x: Int, y: Int, z: Int): Long =
                    ((y.toLong() + 1) shl 16) or
                        ((z.toLong() + 1) shl 8) or (x.toLong() + 1)
                for (z in 0 until 16) {
                    for (x in 0 until 16) {
                        val h = 6 + (x * 3 + z * 5) % 7
                        for (y in 0 until h) {
                            cells[key(x, y, z)] = Blocks.STONE
                        }
                        cells[key(x, h, z)] = Blocks.GRASS
                    }
                }
                // Shape, water, lava, glass, leaves, torch
                // and a wide-id row over the heightfield.
                cells[key(2, 14, 2)] = 281
                cells[key(3, 14, 2)] = 282
                cells[key(4, 14, 2)] = Blocks.TORCH
                cells[key(6, 14, 6)] = Blocks.WATER
                cells[key(7, 14, 6)] = Blocks.WATER
                cells[key(6, 15, 6)] = Blocks.WATER
                cells[key(9, 14, 9)] = Blocks.LAVA
                cells[key(11, 14, 11)] = Blocks.GLASS
                cells[key(12, 14, 11)] = Blocks.GLASS
                cells[key(13, 14, 13)] = Blocks.LEAVES
                for (x in 0 until 16) {
                    cells[key(x, 18, 4)] = 256
                    cells[key(x, 19, 4)] = 256
                }
                val get = { x: Int, y: Int, z: Int ->
                    if (x in -1..16 && z in -1..16 &&
                        y in -1..topY + 1
                    ) {
                        cells[key(x, y, z)] ?: Blocks.AIR
                    } else {
                        Blocks.AIR
                    }
                }
                val torches = floatArrayOf(
                    4.5f, 14.5f, 2.5f, 1f,
                    12.5f, 15.5f, 12.5f, 1.3f
                )
                val greedy = ChunkMesher.build(
                    0, 0, topY, get, torches, greedy = true
                )
                val again = ChunkMesher.build(
                    0, 0, topY, get, torches, greedy = true
                )
                val reference = ChunkMesher.build(
                    0, 0, topY, get, torches, greedy = false
                )
                // Deterministic, byte for byte.
                assertArrayEquals(greedy.opaque, again.opaque, 0f)
                assertArrayEquals(greedy.trans, again.trans, 0f)
                // Transparent pass never merges: identical
                // arrays in both modes (water/lava/glass
                // faces, order included).
                assertArrayEquals(reference.trans, greedy.trans, 0f)
                assertTrue(greedy.trans.isNotEmpty())
                // Greedy opaque never exceeds the reference
                // and the wide row really merges.
                assertTrue(
                    greedy.opaque.size <= reference.opaque.size
                )
                assertTrue(
                    greedy.opaque.size < reference.opaque.size
                )
                assertEquals(
                    0, greedy.opaque.size % ChunkMesher.FACE_FLOATS
                )
                // Band partition conserves faces.
                val bands = ChunkMesher.partitionBands(greedy)
                var faces = 0
                for (band in bands) {
                    faces += band.opaque.size /
                        ChunkMesher.INDEXED_FACE_FLOATS
                    faces += band.trans.size /
                        ChunkMesher.INDEXED_FACE_FLOATS
                }
                assertEquals(
                    (greedy.opaque.size + greedy.trans.size) /
                        ChunkMesher.FACE_FLOATS,
                    faces
                )
            }
        } finally {
            ChunkMesher.aoStrength = savedAo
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
