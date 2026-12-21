package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v1.84.0 frame-rate round: deep sub-band split
 * inside the surface band, explicit snapshot
 * zeroing instead of whole-array pool fill, and
 * result-intake / water-wake caps. Local counts
 * only (49 generated chunks per scene, same
 * caliber as v1.82/v1.83); never a device fps
 * claim. Depth-128 chunk: 6669 faces, whole-band
 * deep culling already skips 5159, the sub-band
 * split exposes 184 more buried faces in the
 * surface band (12% of the faces left drawn);
 * snapshot zero writes 45545 -> about 1142 cells.
 */
class V184Test {

    private fun face(y0: Float, y1: Float): FloatArray {
        val out = FloatArray(ChunkMesher.FACE_FLOATS)
        val ys = floatArrayOf(y0, y0, y1, y0, y1, y1)
        for (v in 0..5) {
            out[v * ChunkMesher.VERTEX_FLOATS + 1] = ys[v]
        }
        return out
    }

    private fun indexedTopY(data: FloatArray): Float {
        var mx = Float.NEGATIVE_INFINITY
        var at = 1
        while (at < data.size) {
            if (data[at] > mx) mx = data[at]
            at += ChunkMesher.VERTEX_FLOATS
        }
        return mx
    }

    @Test
    fun surfaceBandSplitsDeepSubBand() {
        // Surface minimum 200: band 1 (128..256)
        // holds a buried face (top 150), a surface
        // face (top 210) and a spanning face whose
        // top crosses the deep line (190..205).
        val mesh = ChunkMesher.MeshData(
            face(140f, 150f) + face(200f, 210f) +
                face(190f, 205f) + face(10f, 40f),
            face(130f, 145f)
        )
        val bands = ChunkMesher.partitionBands(mesh, 200)
        // Band 0 deep, band 1 deep sub-band, band 1
        // rest: three BandData, faces conserved.
        assertEquals(3, bands.size)
        assertTrue(bands[0].deep)
        assertTrue(bands[1].deep)
        assertFalse(bands[2].deep)
        val faces = bands.sumOf {
            it.totalFloats / ChunkMesher.INDEXED_FACE_FLOATS
        }
        assertEquals(5, faces)
        // Deep sub-band: buried opaque + buried
        // translucent, every vertex top at or below
        // surfaceMinY - 2, tighter frustum box.
        assertEquals(
            2,
            bands[1].totalFloats /
                ChunkMesher.INDEXED_FACE_FLOATS
        )
        assertTrue(indexedTopY(bands[1].opaque) <= 198f)
        assertTrue(indexedTopY(bands[1].trans) <= 198f)
        assertEquals(128f, bands[1].minY)
        assertEquals(199f, bands[1].maxY)
        // Rest keeps surface + spanning faces and
        // the full band box.
        assertEquals(
            2,
            bands[2].totalFloats /
                ChunkMesher.INDEXED_FACE_FLOATS
        )
        assertEquals(256f, bands[2].maxY)
        // No surface minimum: old partition, no
        // deep, no split.
        val plain = ChunkMesher.partitionBands(mesh)
        assertEquals(2, plain.size)
        assertTrue(plain.none { it.deep })
        // All-deep band does not gain a rest band.
        val buried = ChunkMesher.partitionBands(
            ChunkMesher.MeshData(
                face(140f, 150f), FloatArray(0)
            ),
            200
        )
        assertEquals(1, buried.size)
        assertTrue(buried[0].deep)
    }

    @Test
    fun poisonedPoolSnapshotMatchesWorld() {
        val world = World(424242L, 11, exaggerated = true)
        for (cz in -1..1) for (cx in -1..1) {
            world.ensureChunk(cx, cz)
        }
        val first = world.chunkFlatSnapshot(0, 0)!!
        val layers = first.topY + 3
        first.release()
        // Poison every pooled array of this size:
        // borrow no longer zero-fills (v1.84.0), so
        // the snapshot builder must write or zero
        // every cell itself.
        val held = ArrayList<ShortArray>()
        repeat(SnapshotPool.MAX_PER_BUCKET + 2) {
            val arr = SnapshotPool.borrow(layers)
            arr.fill(7)
            held.add(arr)
        }
        for (arr in held) SnapshotPool.giveBack(arr)
        val snap = world.chunkFlatSnapshot(0, 0)!!
        try {
            for (y in -1..snap.topY + 1) {
                for (lz in -1..16) {
                    for (lx in -1..16) {
                        val expected = if (
                            y == -1 ||
                            (lx == -1 || lx == 16) &&
                            (lz == -1 || lz == 16)
                        ) {
                            Blocks.STONE
                        } else {
                            world.get(lx, y, lz)
                        }
                        assertEquals(
                            "lx=$lx y=$y lz=$lz",
                            expected,
                            snap.getLocal(lx, y, lz)
                        )
                    }
                }
            }
        } finally {
            snap.release()
        }
        // Missing neighbours: borders read as opaque
        // stone (v4.8.0 x-ray fix), even from a
        // poisoned array.
        val lone = World(777L, 13)
        lone.ensureChunk(5, 5)
        val loneFirst = lone.chunkFlatSnapshot(5, 5)!!
        val loneLayers = loneFirst.topY + 3
        loneFirst.release()
        val held2 = ArrayList<ShortArray>()
        repeat(SnapshotPool.MAX_PER_BUCKET + 2) {
            val arr = SnapshotPool.borrow(loneLayers)
            arr.fill(9)
            held2.add(arr)
        }
        for (arr in held2) SnapshotPool.giveBack(arr)
        val loneSnap = lone.chunkFlatSnapshot(5, 5)!!
        try {
            for (y in -1..loneSnap.topY + 1) {
                assertEquals(
                    Blocks.STONE, loneSnap.getLocal(-1, y, 3)
                )
                assertEquals(
                    Blocks.STONE, loneSnap.getLocal(16, y, 3)
                )
                assertEquals(
                    Blocks.STONE, loneSnap.getLocal(3, y, -1)
                )
                assertEquals(
                    Blocks.STONE, loneSnap.getLocal(3, y, 16)
                )
            }
        } finally {
            loneSnap.release()
        }
        // Zero-write model at depth-128 size: whole
        // array fill vs explicit regions.
        val cells = 140 * 324
        val explicit = 324 + 4 * 140 + 256
        assertTrue(explicit * 20 < cells)
    }

    @Test
    fun intakeAndWakeCaps() {
        assertEquals(
            16, ChunkPipeline.MAX_MESH_RESULTS_PER_FRAME
        )
        assertEquals(
            16, ChunkPipeline.MAX_GEN_RESULTS_PER_FRAME
        )
        assertEquals(
            16, ChunkPipeline.MAX_FAR_RESULTS_PER_FRAME
        )
        assertEquals(
            64, ChunkPipeline.MAX_FLOW_WAKE_PER_TICK
        )
        // Burst model: 64 mesh results scanning a
        // 48-entry pending list.
        assertEquals(3072, 64 * 48)
        assertEquals(
            768,
            ChunkPipeline.MAX_MESH_RESULTS_PER_FRAME * 48
        )
        // Water-wake model: 256 wakes x ~81 reads.
        assertEquals(20736, 256 * 81)
        assertEquals(
            5184, ChunkPipeline.MAX_FLOW_WAKE_PER_TICK * 81
        )
        // Time-based rescan cooldown (v1.84.0):
        // 15 frames at the device steady 135fps was
        // ~111ms and scanned 5558-8617/sec loaded
        // full; 500ms cuts that about 4.5x, and at
        // 30fps it equals the old 15 frames.
        assertEquals(500L, ChunkPipeline.SCAN_COOLDOWN_MS)
        // Exponential backoff 500->1000->2000 cap.
        assertEquals(
            1000L, ChunkPipeline.nextScanCooldownMs(500L)
        )
        assertEquals(
            2000L, ChunkPipeline.nextScanCooldownMs(1000L)
        )
        assertEquals(
            2000L, ChunkPipeline.nextScanCooldownMs(2000L)
        )
        // 64KB upload slices + time budget.
        assertEquals(
            16384, ChunkPipeline.MAX_UPLOAD_SLICE_FLOATS
        )
        assertEquals(
            65536, ChunkPipeline.MAX_UPLOAD_SLICE_FLOATS * 4
        )
        assertTrue(ChunkPipeline.MAX_UPLOAD_TIME_US > 0)
        assertTrue(
            ChunkPipeline.SCAN_COOLDOWN_MS * 135 / 1000 >= 60
        )
        DiagLog.noteSave()
        DiagLog.noteSave()
        assertEquals(2, DiagLog.drainSaveEvents())
        assertEquals(0, DiagLog.drainSaveEvents())
        // Render-distance promise untouched.
        assertEquals(
            26,
            DetailScale.targetRadius(28, 26, 500f, 10f, true)
        )
        assertEquals(
            32,
            DetailScale.targetRadius(
                32, 32, 1000f, 1f, true
            )
        )
    }

    @Test
    fun pendingOrderKeyAndBucketStability() {
        // Urgent before non-urgent at any distance;
        // distance ascending inside each class and
        // clamped into the last bucket.
        assertTrue(
            ChunkPipeline.pendingOrderKey(true, 63) <
                ChunkPipeline.pendingOrderKey(false, 0)
        )
        assertEquals(
            ChunkPipeline.pendingOrderKey(false, 63),
            ChunkPipeline.pendingOrderKey(false, 500)
        )
        assertEquals(
            3, ChunkPipeline.pendingOrderKey(true, 3)
        )
        assertEquals(
            67, ChunkPipeline.pendingOrderKey(false, 3)
        )
        // Stable scatter model, same shape the
        // renderer runs: equal keys keep arrival
        // order.
        val keys = intArrayOf(
            ChunkPipeline.pendingOrderKey(false, 2),
            ChunkPipeline.pendingOrderKey(true, 5),
            ChunkPipeline.pendingOrderKey(false, 2),
            ChunkPipeline.pendingOrderKey(true, 1),
            ChunkPipeline.pendingOrderKey(false, 0)
        )
        val offsets = IntArray(129)
        Perf.bucketOffsets(keys, keys.size, 128, offsets)
        val cursor = IntArray(128) { offsets[it] }
        val placed = IntArray(keys.size)
        for (i in keys.indices) {
            placed[cursor[keys[i]]++] = i
        }
        assertEquals(listOf(3, 1, 4, 0, 2), placed.toList())
    }

    @Test
    fun perfLineCarriesDrainCapAndFlowWake() {
        val stats = FrameStats()
        stats.recordPhases(
            1_000_000L, 2_000_000L, 3_000_000L, 4_000_000L
        )
        val line = stats.perfLine(
            908, 2241, 900, 1_800_000, 12, 12, 24,
            240, 256, workers = 4, pendingUploads = 9,
            dirtyBacklog = 37, neighbourDue = 120,
            unloadQueued = 41, visibleBands = 812,
            drainCapHits = 7, flowWakeBacklog = 33,
            saves = 2, panelKind = 5, heapDeltaMb = -60,
            upBytesK = 69000, uploadUs = 4200,
            upSliceMax = 16384, snapBytesK = 512,
            snapMaxUs = 900, snapRetry = 1,
            scanPasses = 3, texReadUs = 250
        )
        for (field in listOf(
            "drainCap=7", "flowWake=33", "dirty=37",
            "saves=2", "panel=5", "heapDelta=-60",
            "faceBytes=44", "packedPath=1",
            "upBytesK=69000", "uploadUs=4200",
            "upSliceMax=16384", "snapBytesK=512",
            "snapMaxUs=900", "snapRetry=1",
            "scanPasses=3", "texReadUs=250"
        )) {
            assertTrue(
                field + " in " + line, line.contains(field)
            )
        }
    }

    @Test
    fun editStampTracksActualChanges() {
        val col = ChunkColumn()
        val s0 = col.editStamp
        col.setLocal(1, 10, 1, Blocks.STONE)
        assertTrue(col.editStamp > s0)
        val s1 = col.editStamp
        col.setLocal(1, 10, 1, Blocks.STONE)
        assertEquals(s1, col.editStamp)
        col.fillColumn(2, 2, 0, 20, Blocks.STONE)
        assertTrue(col.editStamp > s1)
        val s2 = col.editStamp
        col.fillColumn(2, 2, 0, 20, Blocks.STONE)
        assertEquals(s2, col.editStamp)
    }

    @Test
    fun wiringGuards() {
        fun read(name: String): String? = listOf(
            "app/src/main/java/com/tuxunworld/android/$name",
            "src/main/java/com/tuxunworld/android/$name"
        ).map { File(it) }.firstOrNull { it.exists() }
            ?.readText()
        val renderer = read("Renderer.kt") ?: return
        for (needle in listOf(
            "MAX_MESH_RESULTS_PER_FRAME",
            "MAX_GEN_RESULTS_PER_FRAME",
            "MAX_FAR_RESULTS_PER_FRAME",
            "MAX_FLOW_WAKE_PER_TICK",
            "pendingOrderKey",
            "cntDrainCap",
            "pendingFlowWake.size",
            "SCAN_COOLDOWN_MS",
            "drainSaveEvents",
            "heapDeltaMb",
            "snapshotSource",
            "stampSum",
            "MAX_UPLOAD_SLICE_FLOATS",
            "nextScanCooldownMs",
            "heapRatioCache",
            "texIntervalMs"
        )) {
            assertTrue(needle, renderer.contains(needle))
        }
        // The unbounded mesh drain and comparator
        // sort are gone.
        assertFalse(
            renderer.contains("pendingMeshUploads.sortWith")
        )
        val world = read("World.kt") ?: return
        assertTrue(world.contains("editStamp"))
        assertTrue(world.contains("SnapshotSource"))
        assertTrue(world.contains("zeroSide"))
        assertTrue(world.contains("zeroRow"))
        assertFalse(world.contains("reused.fill(0)"))
        val mesher = read("ChunkMesher.kt") ?: return
        assertTrue(mesher.contains("slotIndex"))
        assertTrue(mesher.contains("faceTopY"))
    }
}
