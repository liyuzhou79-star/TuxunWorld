package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.31.0 performance round: circular streaming + fog-end draw
 * culling, exact two-pass band partitioning, cached exK/snow
 * line, array-backed chunk sections, scratch UVs and the
 * surface-block split. Every change is an equivalent transform
 * or a pure cull; generation output must not move.
 */
class V131Test {

    @Test
    fun streamCircleKeepsEdgesDropsCorners() {
        for (r in intArrayOf(1, 4, 5, 8, 9, 16, 32)) {
            assertTrue(ChunkPipeline.inStreamCircle(r, 0, r))
            assertTrue(ChunkPipeline.inStreamCircle(0, -r, r))
            assertTrue(ChunkPipeline.inStreamCircle(r, 1, r))
            // Corners drop once the radius is past toy sizes;
            // at r=1 the corner centre is still inside the
            // circle and correctly kept.
            if (r >= 4) {
                assertFalse(ChunkPipeline.inStreamCircle(r, r, r))
                assertFalse(ChunkPipeline.inStreamCircle(-r, -r, r))
            }
            assertTrue(ChunkPipeline.inStreamCircle(0, 0, r))
        }
        // Candidate counts: square -> circle.
        fun count(r: Int): Int {
            var n = 0
            for (dz in -r..r) for (dx in -r..r) {
                if (ChunkPipeline.inStreamCircle(dx, dz, r)) n++
            }
            return n
        }
        assertEquals(101, count(5))
        assertEquals(293, count(9))
        assertEquals(3365, count(32))
    }

    @Test
    fun unloadCircleHasHysteresis() {
        // Everything inside the stream circle is kept, and the
        // unload ring sits well outside it.
        for (r in intArrayOf(4, 8, 32)) {
            for (dz in -r..r) for (dx in -r..r) {
                if (ChunkPipeline.inStreamCircle(dx, dz, r)) {
                    assertFalse(
                        ChunkPipeline.shouldUnloadCircle(dx, dz, r)
                    )
                }
            }
            // v1.76.0: margin tightened +2.75 -> +1.75
            // (one hysteresis ring past the stream edge).
            assertTrue(
                ChunkPipeline.shouldUnloadCircle(r + 2, 0, r)
            )
            assertFalse(
                ChunkPipeline.shouldUnloadCircle(r + 1, 0, r)
            )
        }
    }

    @Test
    fun fogCullingIsExactAtTheFogEnd() {
        assertFalse(ChunkPipeline.fogCulled(0f, 100f))
        assertFalse(ChunkPipeline.fogCulled(100f * 100f, 100f))
        assertTrue(ChunkPipeline.fogCulled(101f * 101f, 100f))
        assertFalse(ChunkPipeline.fogCulled(1e9f, 0f))
    }

    @Test
    fun partitionBandsMatchesReferenceSplit() {
        // Synthetic mesh: faces at several band heights, both
        // passes, checked against a straightforward reference
        // split (group by band, indexed corners 0,1,2,5).
        fun face(y: Float, tag: Float): FloatArray {
            val out = FloatArray(ChunkMesher.FACE_FLOATS)
            // Mesher corner order 0,1,2,0,2,3: duplicated
            // slots carry identical vertices.
            val corners = intArrayOf(0, 1, 2, 0, 2, 3)
            for (v in 0 until 6) {
                val c = corners[v]
                val base = v * ChunkMesher.VERTEX_FLOATS
                out[base] = tag + c
                out[base + 1] = y + (c % 2)
                out[base + 2] = tag
                out[base + 3] = 0.5f
                out[base + 4] = 0.25f
                out[base + 5] = 0.75f
                out[base + 6] = 3f
            }
            return out
        }
        val opaque = face(0f, 1f) + face(40f, 2f) +
            face(5f, 3f) + face(500f, 4f) + face(33f, 5f)
        val trans = face(70f, 6f) + face(2f, 7f)
        val bands = ChunkMesher.partitionBands(
            ChunkMesher.MeshData(opaque, trans)
        )
        // v1.81.0: 128-block bands (was 32).
        assertEquals(
            listOf(0f, 384f), bands.map { it.minY }
        )
        // Face conservation and indexed expansion identity.
        var opaqueFaces = 0
        var transFaces = 0
        for (band in bands) {
            opaqueFaces +=
                band.opaque.size / ChunkMesher.INDEXED_FACE_FLOATS
            transFaces +=
                band.trans.size / ChunkMesher.INDEXED_FACE_FLOATS
            assertEquals(band.minY + 128f, band.maxY)
        }
        assertEquals(5, opaqueFaces)
        assertEquals(2, transFaces)
        // Band 0 holds tags 1,2,3,5 in original order
        // (128-block band, v1.81.0).
        val band0 = bands[0]
        assertEquals(
            4 * ChunkMesher.INDEXED_FACE_FLOATS, band0.opaque.size
        )
        assertEquals(1f, band0.opaque[2])
        assertEquals(
            2f,
            band0.opaque[ChunkMesher.INDEXED_FACE_FLOATS + 2]
        )
        // Expansion reproduces the original faces exactly.
        val expanded = ChunkMesher.expandIndexed(band0.opaque)
        assertArrayEquals(
            face(0f, 1f) + face(40f, 2f) + face(5f, 3f) +
                face(33f, 5f), expanded, 0f
        )
        // Empty mesh stays empty.
        assertTrue(
            ChunkMesher.partitionBands(
                ChunkMesher.MeshData(FloatArray(0), FloatArray(0))
            ).isEmpty()
        )
    }

    @Test
    fun exKAndSnowLineCacheMatchFormulas() {
        for (level in floatArrayOf(0.1f, 0.3f, 1f, 3f, 10f)) {
            val w10 = World(
                42L, generatorVersion = 10, exaggerated = true,
                exaggeratedLevel = level
            )
            assertEquals(
                TerrainScale.factorV9(level), w10.exK(), 0f
            )
            assertEquals(
                (42f + 46f * w10.exK()).toInt().coerceAtMost(190),
                w10.snowLine()
            )
            val w8 = World(
                42L, generatorVersion = 8, exaggerated = true,
                exaggeratedLevel = level
            )
            assertEquals(TerrainScale.factor(level), w8.exK(), 0f)
        }
        val plain = World(42L, generatorVersion = 10)
        assertEquals(0f, plain.exK(), 0f)
        val legacy = World(42L, generatorVersion = 1)
        assertEquals(30, legacy.snowLine())
    }

    @Test
    fun chunkColumnArrayStorageRoundTrips() {
        val column = ChunkColumn()
        assertEquals(0, column.sectionCount())
        assertEquals(-1, column.topY())
        fun idx(x: Int, y: Int, z: Int) = (y * 16 + z) * 16 + x
        column[idx(1, 0, 2)] = Blocks.STONE
        column[idx(3, 100, 4)] = Blocks.DIRT
        column[idx(5, 511, 6)] = Blocks.GRASS
        assertEquals(3, column.sectionCount())
        assertEquals(511, column.topY())
        assertEquals(Blocks.STONE, column[idx(1, 0, 2)])
        assertEquals(Blocks.DIRT, column[idx(3, 100, 4)])
        assertEquals(Blocks.GRASS, column[idx(5, 511, 6)])
        assertEquals(Blocks.AIR, column[idx(0, 200, 0)])
        // Writing air into empty space allocates nothing.
        column[idx(0, 200, 0)] = Blocks.AIR
        assertEquals(3, column.sectionCount())
        // Clearing the only block frees the section.
        column[idx(3, 100, 4)] = Blocks.AIR
        assertEquals(2, column.sectionCount())
        // Copy is deep and independent.
        val copy = column.copy()
        assertEquals(2, copy.sectionCount())
        copy[idx(1, 0, 2)] = Blocks.SAND
        assertEquals(Blocks.STONE, column[idx(1, 0, 2)])
        assertEquals(
            column.snapshot().size, copy.snapshot().size
        )
    }

    @Test
    fun uvIntoMatchesUv() {
        val scratch = FloatArray(4)
        for (tile in 0 until Textures.COLS * Textures.ROWS) {
            Textures.uvInto(tile, scratch)
            assertArrayEquals(Textures.uv(tile), scratch, 0f)
        }
    }

    @Test
    fun surfaceBlockMatchesEstimate() {
        val worlds = listOf(
            World(7L, generatorVersion = 10, exaggerated = true),
            World(7L, generatorVersion = 9, exaggerated = true),
            World(7L, generatorVersion = 1),
            World(7L, generatorVersion = 10, dimension = 1)
        )
        for (w in worlds) {
            for (x in -160..160 step 17) {
                for (z in -160..160 step 19) {
                    val est = w.surfaceEstimate(x, z)
                    assertEquals(
                        est[1],
                        w.surfaceBlockAt(x, z, est[0])
                    )
                }
            }
        }
    }

    @Test
    fun generationDeterministicAfterOptimisations() {
        // Same seed, same chunk bytes, across generator
        // versions: the caches and array storage must not move
        // a single block.
        for (version in intArrayOf(1, 3, 7, 9, 10)) {
            val a = World(
                123456L, generatorVersion = version,
                exaggerated = version >= 9,
                exaggeratedLevel = 0.3f
            )
            val b = World(
                123456L, generatorVersion = version,
                exaggerated = version >= 9,
                exaggeratedLevel = 0.3f
            )
            val ca = a.generateChunkData(2, -3)
            val cb = b.generateChunkData(2, -3)
            assertArrayEquals(ca.snapshot(), cb.snapshot())
            assertEquals(ca.topY(), cb.topY())
            assertEquals(ca.sectionCount(), cb.sectionCount())
        }
    }
}
