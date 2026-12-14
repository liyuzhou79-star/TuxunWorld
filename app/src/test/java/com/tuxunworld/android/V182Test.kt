package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v1.82.0 frame-rate round: deep-band (underground
 * invisible face) culling, stream spike caps, heap
 * backpressure, and the minecart/entity Double
 * finish. Local counts only; never a device fps
 * claim. Deep-face share measured on generated
 * chunks: depth 128 normal 77% of faces in deep
 * bands, depth 312 94%, legacy shallow world 0%.
 */
class V182Test {

    @Test
    fun deepBandVerdictTruthTable() {
        // Band wholly below lowest surface column.
        assertTrue(ChunkPipeline.isDeepBand(127f, 130))
        assertTrue(ChunkPipeline.isDeepBand(128f, 130))
        assertFalse(ChunkPipeline.isDeepBand(129f, 130))
        // Cave mouth / pit / ocean floor pull the
        // minimum down: same band no longer deep.
        assertFalse(ChunkPipeline.isDeepBand(127f, 90))
        assertFalse(ChunkPipeline.isDeepBand(121f, 120))
        // Cull only beyond near radius, above ground.
        assertTrue(
            ChunkPipeline.deepBandCulled(true, 7, 1.6f)
        )
        assertTrue(
            ChunkPipeline.deepBandCulled(true, 26, 200f)
        )
        assertFalse(
            ChunkPipeline.deepBandCulled(true, 6, 1.6f)
        )
        assertFalse(
            ChunkPipeline.deepBandCulled(true, 2, 1.6f)
        )
        // Underground / ravine bottom: draw all.
        assertFalse(
            ChunkPipeline.deepBandCulled(true, 26, 0f)
        )
        assertFalse(
            ChunkPipeline.deepBandCulled(true, 26, 0.5f)
        )
        // Surface bands never culled.
        assertFalse(
            ChunkPipeline.deepBandCulled(false, 26, 200f)
        )
    }

    private fun face(y0: Float, y1: Float): FloatArray {
        val out = FloatArray(ChunkMesher.FACE_FLOATS)
        val ys = floatArrayOf(y0, y0, y1, y0, y1, y1)
        for (v in 0..5) {
            out[v * ChunkMesher.VERTEX_FLOATS + 1] = ys[v]
        }
        return out
    }

    @Test
    fun partitionMarksDeepAndConservesFaces() {
        val mesh = ChunkMesher.MeshData(
            face(10f, 40f) + face(100f, 127f) +
                face(130f, 141f),
            face(20f, 30f)
        )
        val bands = ChunkMesher.partitionBands(mesh, 140)
        assertEquals(2, bands.size)
        assertTrue(bands[0].deep)
        assertFalse(bands[1].deep)
        val faces = bands.sumOf {
            it.totalFloats / ChunkMesher.INDEXED_FACE_FLOATS
        }
        assertEquals(4, faces)
        // No surface minimum: old behaviour, none deep.
        val plain = ChunkMesher.partitionBands(mesh)
        assertTrue(plain.none { it.deep })
        // Low surface minimum (cave mouth chunk):
        // faces topping above surfaceMinY-2 stay
        // rest; since v1.84.0 the buried faces in
        // the same band split into a deep sub-band
        // instead of forcing the whole band rest.
        val mouth = ChunkMesher.partitionBands(mesh, 90)
        assertEquals(3, mouth.size)
        assertTrue(mouth[0].deep)
        assertFalse(mouth[1].deep)
        assertFalse(mouth[2].deep)
    }

    @Test
    fun surfaceMinYFromSnapshot() {
        val topY = 150
        val blocks = ShortArray(18 * (topY + 3) * 18)
        fun set(lx: Int, y: Int, lz: Int, b: Int) {
            blocks[((y + 1) * 18 + (lz + 1)) * 18 + (lx + 1)] =
                b.toShort()
        }
        for (lz in 0..15) for (lx in 0..15) {
            for (y in 0..140) set(lx, y, lz, Blocks.STONE)
        }
        val snap = FlatChunkSnapshot(0, 0, topY, blocks)
        assertEquals(140, ChunkMesher.surfaceMinY(snap))
        // One cave-mouth column: surface drops to the
        // cave floor, minimum follows it down.
        for (y in 61..140) set(3, y, 3, Blocks.AIR)
        assertEquals(60, ChunkMesher.surfaceMinY(snap))
        // Water above stone does not raise the surface.
        for (y in 61..140) set(3, y, 3, Blocks.STONE)
        for (y in 141..145) set(3, y, 3, Blocks.WATER)
        assertEquals(140, ChunkMesher.surfaceMinY(snap))
    }

    @Test
    fun scanDeadlineAndUnloadCaps() {
        assertFalse(ChunkPipeline.scanDeadlineDue(0))
        assertFalse(ChunkPipeline.scanDeadlineDue(63))
        assertTrue(ChunkPipeline.scanDeadlineDue(64))
        assertTrue(ChunkPipeline.scanDeadlineDue(128))
        assertFalse(ChunkPipeline.scanDeadlineDue(129))
        assertEquals(16, ChunkPipeline.MAX_UNLOADS_PER_FRAME)
        assertEquals(6, ChunkPipeline.DEEP_NEAR_RADIUS)
    }

    @Test
    fun heapBackpressureHalvesCap() {
        assertEquals(32, ChunkPipeline.pendingMeshCap(32, 0.5f))
        assertEquals(32, ChunkPipeline.pendingMeshCap(32, 0.85f))
        assertEquals(16, ChunkPipeline.pendingMeshCap(32, 0.9f))
        assertEquals(12, ChunkPipeline.pendingMeshCap(16, 0.99f))
        assertEquals(8, ChunkPipeline.pendingMeshCap(8, 0.99f))
        assertTrue(
            ChunkPipeline.canSubmitMesh(15, 0, false, 32, 0.9f)
        )
        assertFalse(
            ChunkPipeline.canSubmitMesh(16, 0, false, 32, 0.9f)
        )
        // Urgent edits bypass heap pressure too.
        assertTrue(
            ChunkPipeline.canSubmitMesh(999, 999, true, 32, 0.99f)
        )
        // Target radius promise untouched.
        assertEquals(
            26, DetailScale.targetRadius(28, 26, 500f, 10f, true)
        )
        assertEquals(
            32, DetailScale.targetRadius(32, 32, 1000f, 1f, true)
        )
    }

    @Test
    fun perfLineCarriesMaxAndDeepCull() {
        val stats = FrameStats()
        stats.recordPhases(
            17_000_000L, 30_000_000L, 8_000_000L, 1_000_000L
        )
        stats.recordPhases(
            1_000_000L, 2_000_000L, 3_000_000L, 1_000_000L
        )
        val line = stats.perfLine(
            908, 2241, 900, 1_800_000, 12, 12, 24,
            240, 256, workers = 4, pendingUploads = 9,
            deepCullFaces = 5_280_000, pendingFloatsK = 1800
        )
        for (field in listOf(
            "updMax=17.00", "streamMax=30.00",
            "drawMax=8.00", "deepCull=5280000",
            "pendingFloatsK=1800", "loaded=908/2241"
        )) {
            assertTrue(field + " in " + line, line.contains(field))
        }
        // Maxima drain: next window starts clean.
        val next = stats.perfLine(
            2241, 2241, 900, 1_800_000, 0, 0, 0, 200, 256
        )
        assertTrue(next.contains("updMax=0.00"))
    }

    @Test
    fun cartDoubleAt10MQuadrants() {
        for (sx in listOf(1, -1)) for (sz in listOf(1, -1)) {
            val baseX = sx * 10_000_000
            val baseZ = sz * 10_000_000
            val get = { x: Int, y: Int, z: Int ->
                if (y == 140 && z == baseZ &&
                    x in baseX..baseX + 40
                ) {
                    Rail.id(false, false, Rail.SHAPE_EW)
                } else {
                    Blocks.AIR
                }
            }
            val cart = Rail.Minecart(
                1, (baseX + 0.5).toFloat(), 140.1f,
                (baseZ + 0.5).toFloat(), vx = 4f
            )
            cart.xD = baseX + 0.5
            cart.zD = baseZ + 0.5
            var t = 0f
            while (t < 1f) {
                Rail.stepCart(get, cart, 1f / 60f)
                t += 1f / 60f
            }
            // Moved smoothly in Double, stayed centred.
            assertTrue(
                "xD=${cart.xD}",
                cart.xD > baseX + 3.0 && cart.xD < baseX + 5.0
            )
            assertEquals(baseZ + 0.5, cart.zD, 0.01)
            // Sub-block position survives encode/decode.
            val text = Rail.encodeCarts(listOf(cart))
            val back = Rail.decodeCarts(text)
            assertEquals(1, back.size)
            assertEquals(cart.xD, back[0].xD, 0.001)
            assertEquals(cart.zD, back[0].zD, 0.001)
        }
        // Legacy text parses identically near origin.
        val legacy = Rail.decodeCarts("0,10.500,20.100,-3.500,2.000,0.000")
        assertEquals(1, legacy.size)
        assertEquals(10.5, legacy[0].xD, 0.0001)
        assertEquals(-3.5, legacy[0].zD, 0.0001)
        assertTrue(abs(legacy[0].x - 10.5f) < 0.001f)
    }

    @Test
    fun rendererWiringGuards() {
        val renderer = listOf(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt",
            "src/main/java/com/tuxunworld/android/Renderer.kt"
        ).map { File(it) }.firstOrNull { it.exists() }
            ?.readText() ?: return
        for (needle in listOf(
            "deepBandCulled",
            "diagDeepCullFaces",
            "surfaceMinY(snapshot)",
            "MAX_UNLOADS_PER_FRAME",
            "scanDeadlineDue",
            "relative = true",
            "cart.xD",
            "state.pxD = rideCart.xD"
        )) {
            assertTrue(needle, renderer.contains(needle))
        }
    }
}
