package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v1.88.0 performance round: deep-band delayed upload
 * (far above-ground meshes strip the underground bands
 * that draw culling already skips, restoring them near
 * or underground), far horizon pace by view/detail gap,
 * save-capture copies trimmed to what the encoder
 * writes, heap-composition counters, pending-upload
 * key set and visible-band sort swap. Render distance
 * semantics are untouched: surface bands always upload
 * whole on the same schedule.
 */
class V188Test {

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

    @Test
    fun deepDeferRadiusTable() {
        // Radius 9 fluent baseline defers nothing.
        assertEquals(10, ChunkPipeline.deepDeferRadius(9))
        assertEquals(10, ChunkPipeline.deepDeferRadius(12))
        assertEquals(10, ChunkPipeline.deepDeferRadius(16))
        assertEquals(13, ChunkPipeline.deepDeferRadius(26))
        assertEquals(16, ChunkPipeline.deepDeferRadius(32))
        assertEquals(10, ChunkPipeline.deepDeferRadius(1))
    }

    @Test
    fun deepDeferredTruthTable() {
        // Far, above ground, non-urgent: defer.
        assertTrue(
            ChunkPipeline.deepDeferred(26, 26, false, 1.6f)
        )
        assertTrue(
            ChunkPipeline.deepDeferred(14, 26, false, 200f)
        )
        // At/inside the defer radius: full upload.
        assertFalse(
            ChunkPipeline.deepDeferred(13, 26, false, 1.6f)
        )
        assertFalse(
            ChunkPipeline.deepDeferred(9, 9, false, 1.6f)
        )
        // Urgent edits never defer.
        assertFalse(
            ChunkPipeline.deepDeferred(26, 26, true, 1.6f)
        )
        // Underground builds never defer (cave walls).
        assertFalse(
            ChunkPipeline.deepDeferred(26, 26, false, 0f)
        )
        assertFalse(
            ChunkPipeline.deepDeferred(26, 26, false, 0.5f)
        )
    }

    @Test
    fun deepRestoreHysteresisAndUndergroundCap() {
        // Above ground: restore 2 rings inside defer
        // radius 13, so boundary walking cannot thrash:
        // defer starts past 13, restore at 11 or nearer,
        // 12-13 keeps whichever state it already has.
        assertTrue(
            ChunkPipeline.deepRestoreDue(11, 26, 1.6f)
        )
        assertFalse(
            ChunkPipeline.deepRestoreDue(12, 26, 1.6f)
        )
        assertFalse(
            ChunkPipeline.deepRestoreDue(13, 26, 1.6f)
        )
        // No overlap: a chunk is never both deferred
        // by a fresh build and due for restore.
        for (dist in 0..32) {
            for (detail in listOf(9, 16, 26, 32)) {
                assertFalse(
                    "dist=$dist detail=$detail",
                    ChunkPipeline.deepDeferred(
                        dist, detail, false, 1.6f
                    ) && ChunkPipeline.deepRestoreDue(
                        dist, detail, 1.6f
                    )
                )
            }
        }
        // Underground: restore reaches defer+4 but
        // never the whole detail circle at once.
        assertTrue(
            ChunkPipeline.deepRestoreDue(17, 26, 0f)
        )
        assertFalse(
            ChunkPipeline.deepRestoreDue(18, 26, 0f)
        )
        assertFalse(
            ChunkPipeline.deepRestoreDue(26, 26, 0f)
        )
        // Small radius underground restores everything
        // resident (cap is the detail radius itself).
        assertTrue(
            ChunkPipeline.deepRestoreDue(9, 9, 0f)
        )
        assertTrue(
            ChunkPipeline.deepRestoreDue(12, 12, 0f)
        )
    }

    @Test
    fun deepDeferModelCounts() {
        // Stream-circle chunk counts and deferred
        // share per radius (design-card model).
        fun deferred(detail: Int): Pair<Int, Int> {
            var total = 0
            var defer = 0
            for (dz in -detail..detail) {
                for (dx in -detail..detail) {
                    if (!ChunkPipeline.inStreamCircle(
                            dx, dz, detail
                        )
                    ) {
                        continue
                    }
                    total++
                    val dist = maxOf(
                        kotlin.math.abs(dx),
                        kotlin.math.abs(dz)
                    )
                    if (ChunkPipeline.deepDeferred(
                            dist, detail, false, 1.6f
                        )
                    ) {
                        defer++
                    }
                }
            }
            return total to defer
        }
        assertEquals(293 to 0, deferred(9))
        assertEquals(877 to 436, deferred(16))
        assertEquals(2241 to 1512, deferred(26))
        assertEquals(3365 to 2276, deferred(32))
        // GPU residency model: 6669 faces/chunk, 77%
        // deep, 44B/face. Radius 32 must land back
        // under the 768MB upload guard.
        val faces = 6669.0
        val deepShare = 0.77
        for ((detail, beforeMb) in listOf(
            26 to 627.0, 32 to 942.0
        )) {
            val (total, defer) = deferred(detail)
            val before = total * faces * 44 / 1048576.0
            val after = ((total - defer) * faces +
                defer * faces * (1 - deepShare)) *
                44 / 1048576.0
            assertEquals(beforeMb, before, 2.0)
            assertTrue(
                "detail=$detail after=$after",
                after < before * 0.55
            )
            assertTrue(
                after * 1048576 <
                    ChunkPipeline.GPU_MESH_CAP_BYTES
            )
        }
    }

    private fun band(
        deep: Boolean, opaqueFaces: Int, transFaces: Int
    ): ChunkMesher.BandData = ChunkMesher.BandData(
        minY = 0f, maxY = 128f,
        opaque = FloatArray(
            opaqueFaces *
                ChunkMesher.INDEXED_FACE_FLOATS
        ),
        trans = FloatArray(
            transFaces *
                ChunkMesher.INDEXED_FACE_FLOATS
        ),
        deep = deep
    )

    @Test
    fun stripDeepBandsConservesFaces() {
        val bands = listOf(
            band(deep = true, opaqueFaces = 100, transFaces = 5),
            band(deep = false, opaqueFaces = 40, transFaces = 2),
            band(deep = true, opaqueFaces = 50, transFaces = 0),
            band(deep = false, opaqueFaces = 10, transFaces = 1)
        )
        val stripped = ChunkMesher.stripDeepBands(bands)
        assertEquals(155, stripped.deferredFaces)
        assertEquals(2, stripped.bands.size)
        val surface = stripped.bands.sumOf {
            it.opaqueFaces + it.transFaces
        }
        assertEquals(53, surface)
        assertEquals(208, surface + stripped.deferredFaces)
        assertTrue(stripped.bands.none { it.deep })
        // Order of surface bands preserved.
        assertEquals(40, stripped.bands[0].opaqueFaces)
        assertEquals(10, stripped.bands[1].opaqueFaces)
        // No deep bands: input returned untouched.
        val plain = listOf(
            band(deep = false, opaqueFaces = 3, transFaces = 0)
        )
        val untouched = ChunkMesher.stripDeepBands(plain)
        assertEquals(0, untouched.deferredFaces)
        assertSame(plain, untouched.bands)
        // All deep: empty surface, everything deferred.
        val allDeep = ChunkMesher.stripDeepBands(
            listOf(
                band(deep = true, opaqueFaces = 7, transFaces = 1)
            )
        )
        assertEquals(8, allDeep.deferredFaces)
        assertTrue(allDeep.bands.isEmpty())
        // Empty input stays empty.
        val empty = ChunkMesher.stripDeepBands(emptyList())
        assertEquals(0, empty.deferredFaces)
        assertTrue(empty.bands.isEmpty())
    }

    @Test
    fun farPaceByGap() {
        // Old detail-only pace unchanged when the gap
        // is small (view == render included).
        assertEquals(4, ChunkPipeline.farPerFrame(9, 9))
        assertEquals(4, ChunkPipeline.farPerFrame(9, 16))
        assertEquals(8, ChunkPipeline.farPerFrame(16, 16))
        assertEquals(12, ChunkPipeline.farPerFrame(26, 26))
        assertEquals(12, ChunkPipeline.farPerFrame(32, 32))
        // Wide horizon gap paces up.
        assertEquals(8, ChunkPipeline.farPerFrame(9, 17))
        assertEquals(12, ChunkPipeline.farPerFrame(9, 32))
        assertEquals(12, ChunkPipeline.farPerFrame(16, 32))
        assertEquals(8, ChunkPipeline.farPerFrame(16, 24))
        // Coverage frames for the 3365-candidate ring.
        val ring = ChunkPipeline.circleChunkCount(32)
        assertEquals(3365, ring)
        assertTrue(
            ring / ChunkPipeline.farPerFrame(9, 32) < 300
        )
        assertTrue(
            ring / ChunkPipeline.farPerFrame(9) > 800
        )
    }

    @Test
    fun farPlaceholderSkipOnlyWhenMeshBuilding() {
        // Inside detail with mesh building: skip.
        assertFalse(
            ChunkPipeline.farPlaceholderWorthwhile(5, 26, true)
        )
        assertFalse(
            ChunkPipeline.farPlaceholderWorthwhile(26, 26, true)
        )
        // Inside detail, nothing building: placeholder.
        assertTrue(
            ChunkPipeline.farPlaceholderWorthwhile(5, 26, false)
        )
        // Horizon always builds, mesh state irrelevant.
        assertTrue(
            ChunkPipeline.farPlaceholderWorthwhile(27, 26, true)
        )
        assertTrue(
            ChunkPipeline.farPlaceholderWorthwhile(32, 9, true)
        )
    }

    @Test
    fun exploredSnapshotTruncatesToEncodedPrefix() {
        val keys = LinkedHashSet<Long>()
        for (i in 0 until 40000) {
            keys.add(ExploredMap.key(i, -i))
        }
        val snap = ExploredMap.snapshotForSave(keys)
        assertEquals(ExploredMap.MAX_ENTRIES, snap.size)
        // Byte-identical encoding to the full copy.
        assertEquals(
            ExploredMap.encode(ArrayList(keys)),
            ExploredMap.encode(snap)
        )
        // Small sets copy whole, order preserved.
        val small = linkedSetOf(3L, 1L, 2L)
        assertEquals(
            listOf(3L, 1L, 2L),
            ExploredMap.snapshotForSave(small)
        )
        assertTrue(
            ExploredMap.snapshotForSave(emptySet()).isEmpty()
        )
    }

    @Test
    fun editsSnapshotOuterReuseStaysDetached() {
        val w = World(777L, 11, false, 0.3f)
        for (i in 0 until 50) {
            w.set(i and 15, 40 + (i shr 4), i shr 2, Blocks.STONE)
        }
        val first = w.editsSnapshot()
        val second = w.editsSnapshot()
        // Clean snapshot reuses the outer map whole.
        assertSame(first, second)
        assertEquals(0, w.lastSnapshotCopiedEntries)
        assertArrayEquals(
            w.encodeEdits(),
            World.encodeEditsFrom(w.seed, second)
        )
        // An edit rebuilds; the earlier snapshot stays
        // detached and still encodes the old bytes.
        val beforeBytes = World.encodeEditsFrom(w.seed, first)
        w.set(3, 90, 3, Blocks.DIRT)
        val third = w.editsSnapshot()
        assertTrue(first !== third)
        assertArrayEquals(
            beforeBytes,
            World.encodeEditsFrom(w.seed, first)
        )
        assertArrayEquals(
            w.encodeEdits(),
            World.encodeEditsFrom(w.seed, third)
        )
        // Clean again after the rebuild.
        assertSame(third, w.editsSnapshot())
    }

    @Test
    fun snapshotPoolCapsAndBytes() {
        assertEquals(4, SnapshotPool.MAX_PER_BUCKET)
        assertEquals(24, SnapshotPool.MAX_TOTAL)
        val before = SnapshotPool.pooledBytes()
        val arr = SnapshotPool.borrow(37)
        SnapshotPool.giveBack(arr)
        val after = SnapshotPool.pooledBytes()
        // Either retained (exact byte size) or dropped
        // at a cap; never a partial/wrong account.
        assertTrue(
            after == before ||
                after == before + 37L * 18 * 18 * 2
        )
        assertTrue(
            SnapshotPool.pooledCount() <=
                SnapshotPool.MAX_TOTAL
        )
    }

    @Test
    fun wiringGuards() {
        val r = source("Renderer.kt")
        // Deep deferral judged at submit, stripped on
        // the worker, restored from the missing scan.
        assertTrue(r.contains("ChunkPipeline.deepDeferred("))
        assertTrue(r.contains("ChunkMesher.stripDeepBands("))
        assertTrue(r.contains("ChunkPipeline.deepRestoreDue("))
        assertTrue(r.contains("deepDeferredFaces"))
        assertTrue(r.contains("setDeepDeferred(mesh,"))
        // All-deep chunks keep their far placeholder.
        assertTrue(
            r.contains("result.deepDeferredFaces == 0")
        )
        // Far pace sees the view radius; placeholder
        // skip consults the mesh gate.
        assertTrue(
            r.contains(
                "ChunkPipeline.farPerFrame(detail, viewRadius)"
            )
        )
        assertTrue(
            r.contains("ChunkPipeline.farPlaceholderWorthwhile(")
        )
        // Pending key set maintained beside the list.
        assertTrue(r.contains("pendingMeshKeys.add("))
        assertTrue(r.contains("pendingMeshKeys.remove("))
        assertTrue(r.contains("k in pendingMeshKeys"))
        // Sort swaps references instead of copying back.
        assertTrue(r.contains("visibleBandMeshes = sortBandMeshes"))
        assertFalse(
            r.contains("visibleBandMeshes[i] = sortBandMeshes[i]")
        )
        // Heap composition detail fields.
        assertTrue(r.contains("deepDefChunks="))
        assertTrue(r.contains("farGpuMB="))
        assertTrue(r.contains("snapPoolKB="))
        val main = source("MainActivity.kt")
        assertTrue(
            main.contains("ExploredMap.snapshotForSave(")
        )
    }
}
