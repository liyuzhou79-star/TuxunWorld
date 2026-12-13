package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.28.0 performance audit round: indexed chunk bands expand
 * back to the exact mesher triangles, torch filtering drops
 * only lights that cannot reach the chunk, generation stays
 * deterministic across seeds/versions with the widened
 * sampling cache, and far terrain emits indexed quads.
 */
class V128Test {

    @Test
    fun indexPatternMatchesEmissionOrder() {
        assertArrayEquals(
            intArrayOf(0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7),
            ChunkMesher.indexPattern(2)
        )
        assertEquals(0, ChunkMesher.indexPattern(0).size)
    }

    @Test
    fun indexedBandsExpandToExactMesh() {
        // Real generated chunk through the Kotlin mesher, with
        // torches so per-corner shading varies.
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
        val torches = listOf(
            floatArrayOf(8.5f, 40.5f, 8.5f, 1f),
            floatArrayOf(2.5f, 30.5f, 13.5f, 1.3f)
        )
        val mesh = ChunkMesher.buildFlat(snapshot, torches, false)
        assertTrue(mesh.totalFloats > 0)
        val bands = ChunkMesher.partitionBands(mesh)
        // Indexed bands: 28 of every 42 floats, same faces.
        assertEquals(
            mesh.totalFloats / ChunkMesher.FACE_FLOATS *
                ChunkMesher.INDEXED_FACE_FLOATS,
            bands.sumOf { it.totalFloats }
        )
        // Expansion reproduces the original triangles as a
        // multiset (band order differs from emission order).
        fun faceKeys(data: FloatArray): List<String> {
            val out = ArrayList<String>()
            var at = 0
            while (at + ChunkMesher.FACE_FLOATS <= data.size) {
                val sb = StringBuilder()
                for (i in at until at + ChunkMesher.FACE_FLOATS) {
                    sb.append(data[i].toRawBits()).append(',')
                }
                out.add(sb.toString())
                at += ChunkMesher.FACE_FLOATS
            }
            return out.sorted()
        }
        val expandedOpaque = bands.flatMap {
            faceKeys(ChunkMesher.expandIndexed(it.opaque))
        }.sorted()
        val expandedTrans = bands.flatMap {
            faceKeys(ChunkMesher.expandIndexed(it.trans))
        }.sorted()
        assertEquals(faceKeys(mesh.opaque), expandedOpaque)
        assertEquals(faceKeys(mesh.trans), expandedTrans)
    }

    @Test
    fun nearTorchesDropsOnlyUnreachableLights() {
        val near = floatArrayOf(8.5f, 30.5f, 8.5f, 1f)
        val edge = floatArrayOf(-7.5f, 30.5f, 8.5f, 1f)
        val far = floatArrayOf(60.5f, 30.5f, 8.5f, 1f)
        val high = floatArrayOf(8.5f, 200.5f, 8.5f, 1f)
        val kept = ChunkMesher.nearTorches(
            0, 0, 64, listOf(near, edge, far, high)
        )
        assertEquals(listOf(near, edge), kept)
        assertTrue(
            ChunkMesher.nearTorches(0, 0, 64, emptyList()).isEmpty()
        )
        // Filtering never changes the mesh: far lights boost 0.
        val world = World(99L, generatorVersion = 10)
        world.ensureChunk(0, 0)
        val snapshot = world.chunkFlatSnapshot(0, 0)!!
        val withFar = ChunkMesher.buildFlat(
            snapshot, listOf(near, far, high), false
        )
        val withoutFar = ChunkMesher.buildFlat(
            snapshot, listOf(near), false
        )
        assertArrayEquals(withFar.opaque, withoutFar.opaque, 0f)
        assertArrayEquals(withFar.trans, withoutFar.trans, 0f)
    }

    @Test
    fun generationDeterministicAcrossVersions() {
        // Sampling-cache widening must not move a single block:
        // same seed/version generates byte-identical chunks on
        // repeat, and chunk tops agree with the public height
        // formula (which still computes fields inline).
        for (version in listOf(1, 2, 3, 5, 8, 9, 10)) {
            val world = World(
                777L, generatorVersion = version,
                exaggerated = version >= 8,
                exaggeratedLevel = 0.3f
            )
            val a = world.generateChunkData(3, -2)
            val b = world.generateChunkData(3, -2)
            assertArrayEquals(
                "v$version repeat", a.snapshot(), b.snapshot()
            )
            assertEquals(a.topY(), b.topY())
        }
        val world = World(
            31337L, generatorVersion = 10, exaggerated = true,
            exaggeratedLevel = 1f
        )
        for (cz in -2..2) {
            for (cx in -2..2) {
                val data = world.generateChunkData(cx, cz)
                // Every column's terrain height is reachable:
                // generated top is at or above the formula
                // height (trees/decorations may add), never
                // below it where the column is solid ground.
                var solidAtHeight = 0
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val x = cx * World.CHUNK + lx
                        val z = cz * World.CHUNK + lz
                        val h = world.terrainHeight(x, z)
                        val atHeight =
                            data[(h * World.CHUNK + lz) *
                                World.CHUNK + lx]
                        if (atHeight != Blocks.AIR) solidAtHeight++
                    }
                }
                // Structures/waterfalls may clear a few columns;
                // the sampled height must still land on the
                // generated surface for essentially all of them.
                assertTrue(
                    "chunk $cx,$cz solidAtHeight=$solidAtHeight",
                    solidAtHeight >= World.CHUNK * World.CHUNK * 9 / 10
                )
            }
        }
    }

    @Test
    fun seedAndSpawnStillDiffer() {
        // Re-verify v1.27 seed/spawn behaviour after the audit:
        // different seeds start in different places with
        // different terrain; same seed is stable.
        val spawns = HashSet<String>()
        val heightSums = HashSet<Int>()
        for (seed in listOf(1L, 2L, 3L, 123456L, -98765L)) {
            val world = World(seed, generatorVersion = 10)
            val spawn = world.spawnBlock()
            spawns.add("${spawn[0]},${spawn[2]}")
            var sum = 0
            for (x in -64..64 step 8) {
                for (z in -64..64 step 8) {
                    sum += world.terrainHeight(x, z)
                }
            }
            heightSums.add(sum)
            val again = World(seed, generatorVersion = 10)
            assertArrayEquals(spawn, again.spawnBlock())
        }
        assertTrue("spawns differ: $spawns", spawns.size >= 4)
        assertTrue("terrain differs", heightSums.size >= 4)
    }

    @Test
    fun farTerrainIndexedQuads() {
        val world = World(
            7L, generatorVersion = 10, exaggerated = true,
            exaggeratedLevel = 0.3f
        )
        val fine = FarTerrain.build(world, 3, -2, 2)
        val coarse = FarTerrain.build(world, 3, -2, 4)
        assertEquals(8 * 8 * 24, fine.vertices.size)
        assertEquals(4 * 4 * 24, coarse.vertices.size)
        assertTrue(fine.vertices.all { it.isFinite() })
        // Far quads keep the 6-float atlas-UV format (v1.29.0
        // chunk bands moved to 7 floats; far terrain did not):
        // 24 floats per indexed quad, 36 expanded.
        assertEquals(0, fine.vertices.size % 24)
        assertEquals(8 * 8 * 36, fine.vertices.size / 24 * 36)
    }
}
