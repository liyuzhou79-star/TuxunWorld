package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * v1.83.0 frame-rate round: pending-mesh heap
 * (raw mesh no longer rides beside its bands),
 * distance-ordered band drawing with a
 * fully-inside frustum fast path, and stream /
 * update spike caps. Local counts only; never a
 * device fps claim. Measured on generated chunks:
 * depth-128 pending mesh resident 1823KB ->
 * 729KB, depth-312 saves ~2.58MB per pending
 * mesh; unload table walks at radius 27 fall
 * 10372 -> 2593 entry visits per border cross.
 */
class V183Test {

    private fun face(y0: Float, y1: Float): FloatArray {
        val out = FloatArray(ChunkMesher.FACE_FLOATS)
        val ys = floatArrayOf(y0, y0, y1, y0, y1, y1)
        for (v in 0..5) {
            out[v * ChunkMesher.VERTEX_FLOATS + 1] = ys[v]
        }
        return out
    }

    @Test
    fun bandFaceCountsReplaceRawMesh() {
        // The counts MeshResult now carries must
        // equal what upload completion used to read
        // from the raw mesh, and bands must conserve
        // faces so dropping the raw mesh loses
        // nothing but heap.
        val mesh = ChunkMesher.MeshData(
            face(10f, 40f) + face(100f, 127f) +
                face(130f, 141f),
            face(20f, 30f) + face(200f, 210f)
        )
        val bands = ChunkMesher.partitionBands(mesh, 140)
        val opaqueFaces = bands.sumOf {
            it.opaque.size / ChunkMesher.INDEXED_FACE_FLOATS
        }
        val transFaces = bands.sumOf {
            it.trans.size / ChunkMesher.INDEXED_FACE_FLOATS
        }
        assertEquals(
            mesh.opaque.size / ChunkMesher.FACE_FLOATS,
            opaqueFaces
        )
        assertEquals(
            mesh.trans.size / ChunkMesher.FACE_FLOATS,
            transFaces
        )
        // Resident floats per face: 70 -> 28.
        val residentBefore = mesh.totalFloats +
            bands.sumOf { it.totalFloats }
        val residentAfter = bands.sumOf { it.totalFloats }
        assertEquals(5 * 70, residentBefore)
        assertEquals(5 * 28, residentAfter)
        // Empty mesh partitions empty (meshedEmpty
        // verdict source after the drop).
        val empty = ChunkMesher.MeshData(
            FloatArray(0), FloatArray(0)
        )
        assertTrue(
            ChunkMesher.partitionBands(empty).isEmpty()
        )
    }

    @Test
    fun fullyInsideImpliesVisible() {
        // Synthetic frustum: camera at origin looking
        // -z, 35 degree half-angles, near 0.1 far 600.
        val t = tan(Math.toRadians(35.0)).toFloat()
        val inv = 1f / sqrt(1f + t * t)
        val planes = floatArrayOf(
            inv, 0f, -t * inv, 0f,
            -inv, 0f, -t * inv, 0f,
            0f, inv, -t * inv, 0f,
            0f, -inv, -t * inv, 0f,
            0f, 0f, -1f, -0.1f,
            0f, 0f, 1f, 600f
        )
        val terms = FloatArray(12)
        val near = FloatArray(12)
        var visible = 0
        var fully = 0
        for (cz in -26..26) for (cx in -26..26) {
            if (!ChunkPipeline.inStreamCircle(cx, cz, 26)) {
                continue
            }
            val minX = cx * 16f
            val minZ = cz * 16f - 8f
            Perf.frustumColumnTerms(
                planes, minX, minZ, minX + 16f, minZ + 16f,
                terms
            )
            Perf.frustumColumnNearTerms(
                planes, minX, minZ, minX + 16f, minZ + 16f,
                near
            )
            val vis = Perf.aabbColumnVisible(
                planes, terms, 0f, 160f
            )
            val full = Perf.aabbColumnFullyInside(
                planes, near, 0f, 160f
            )
            // Fully inside must never claim a column
            // the visible test rejects.
            if (full) assertTrue(vis)
            if (vis) visible++
            if (full) fully++
            // Every y-slice of a fully-inside column
            // is visible (the fast path's premise).
            if (full) {
                for (band in 0..1) {
                    assertTrue(
                        Perf.aabbColumnVisible(
                            planes, terms,
                            band * 128f, (band + 1) * 128f
                        )
                    )
                }
            }
        }
        // Local model counts (bench183): the fast
        // path covers most visible columns.
        assertEquals(475, visible)
        assertEquals(276, fully)
        // Behind the camera: neither verdict.
        Perf.frustumColumnTerms(
            planes, -8f, 100f, 8f, 116f, terms
        )
        Perf.frustumColumnNearTerms(
            planes, -8f, 100f, 8f, 116f, near
        )
        assertFalse(
            Perf.aabbColumnVisible(planes, terms, 0f, 160f)
        )
        assertFalse(
            Perf.aabbColumnFullyInside(
                planes, near, 0f, 160f
            )
        )
    }

    @Test
    fun bucketOffsetsOrderAndClamp() {
        val dists = intArrayOf(3, 0, 3, 1, 99, 0, 2)
        val out = IntArray(65)
        Perf.bucketOffsets(dists, dists.size, 64, out)
        assertEquals(0, out[0])
        assertEquals(2, out[1]) // two at distance 0
        assertEquals(3, out[2]) // one at distance 1
        assertEquals(4, out[3]) // one at distance 2
        assertEquals(6, out[4]) // two at distance 3
        assertEquals(6, out[63])
        assertEquals(7, out[64]) // 99 clamped to 63
        // Empty input: all offsets zero.
        Perf.bucketOffsets(dists, 0, 64, out)
        assertTrue(out.all { it == 0 })
        // Stable scatter model: equal distances keep
        // input order (same-chunk bands stay adjacent
        // for uniform caching).
        val order = intArrayOf(5, 1, 5, 1, 5)
        Perf.bucketOffsets(order, order.size, 64, out)
        val cursor = IntArray(64) { out[it] }
        val placed = IntArray(order.size)
        for (i in order.indices) {
            placed[cursor[order[i]]++] = i
        }
        assertEquals(
            listOf(1, 3, 0, 2, 4), placed.toList()
        )
    }

    @Test
    fun spikeCapsAndSliceCounts() {
        assertEquals(64, ChunkPipeline.MAX_DIRTY_PER_FRAME)
        assertEquals(512, ChunkPipeline.MAX_FARM_PER_TICK)
        assertEquals(0, ChunkPipeline.sliceCount(0, 512))
        assertEquals(10, ChunkPipeline.sliceCount(10, 512))
        assertEquals(
            512, ChunkPipeline.sliceCount(5000, 512)
        )
        // Dirty churn model: capped take visits each
        // key once; the old drain/re-queue visited
        // the shrinking remainder every frame.
        var left = 512
        var visits = 0
        while (left > 0) {
            visits += left
            left -= minOf(24, left)
        }
        assertEquals(5720, visits)
        // Target radius promise untouched.
        assertEquals(
            26, DetailScale.targetRadius(28, 26, 500f, 10f, true)
        )
        assertEquals(
            32, DetailScale.targetRadius(32, 32, 1000f, 1f, true)
        )
    }

    @Test
    fun unloadQueueWalkModel() {
        // Border cross by one chunk at radius 27:
        // resident table size, deletions, and the
        // entry visits before/after the queue.
        val radius = 27
        var resident = 0
        var unload = 0
        for (dz in -40..40) for (dx in -40..40) {
            if (!ChunkPipeline.shouldUnloadCircle(
                    dx, dz, radius
                )
            ) {
                resident++
                if (ChunkPipeline.shouldUnloadCircle(
                        dx - 1, dz, radius
                    )
                ) {
                    unload++
                }
            }
        }
        assertEquals(2593, resident)
        assertEquals(57, unload)
        val frames = (unload +
            ChunkPipeline.MAX_UNLOADS_PER_FRAME - 1) /
            ChunkPipeline.MAX_UNLOADS_PER_FRAME
        assertEquals(4, frames)
        assertEquals(10372, resident * frames)
    }

    @Test
    fun perfLineCarriesBacklogsAndEntityMax() {
        val stats = FrameStats()
        stats.recordPhases(
            1_000_000L, 2_000_000L, 3_000_000L, 9_000_000L
        )
        val line = stats.perfLine(
            908, 2241, 900, 1_800_000, 12, 12, 24,
            240, 256, workers = 4, pendingUploads = 9,
            dirtyBacklog = 37, neighbourDue = 120,
            unloadQueued = 41, visibleBands = 812
        )
        for (field in listOf(
            "entityUiMax=9.00", "dirty=37", "due=120",
            "unloadQ=41", "visBands=812"
        )) {
            assertTrue(field + " in " + line, line.contains(field))
        }
    }

    @Test
    fun rendererWiringGuards() {
        val renderer = listOf(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt",
            "src/main/java/com/tuxunworld/android/Renderer.kt"
        ).map { File(it) }.firstOrNull { it.exists() }
            ?.readText() ?: return
        for (needle in listOf(
            "opaqueFaces",
            "aabbColumnFullyInside",
            "sortVisibleBands",
            "MAX_DIRTY_PER_FRAME",
            "neighbourEarliestDueMs",
            "unloadQueue",
            "farUnloadQueue",
            "MAX_FARM_PER_TICK",
            "DiagLog.detailOn"
        )) {
            assertTrue(needle, renderer.contains(needle))
        }
        // The raw mesh must not ride in the result.
        assertFalse(renderer.contains("result.mesh"))
    }
}
