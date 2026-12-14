package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.72.0 emergency fix: the whole world could go
 * invisible (sky only) when the cached far-fallback
 * arbitration flag disagreed with the full mesh's actual
 * drawable state, and an unusable far entry could evict
 * the full mesh and then never rebuild. Arbitration is
 * now live, far landing means usable, and undrawable
 * full meshes remesh. Chunk goldens prove terrain froze.
 */
class V172Test {

    @Test
    fun liveArbitrationTruthTable() {
        // Full mesh present and drawable: far stays hidden
        // (no seam z-fighting), exactly as before.
        assertFalse(ChunkPipeline.farDrawnLive(true, true))
        // The reported invisible-world state: full mesh
        // record present (counts > 0) but nothing drawable.
        // The old cached flag skipped the far fallback too;
        // live arbitration draws it.
        assertTrue(ChunkPipeline.farDrawnLive(true, false))
        // Full mesh missing (still generating): far draws.
        assertTrue(ChunkPipeline.farDrawnLive(false, false))
        // Present flag false can never claim drawable.
        assertTrue(ChunkPipeline.farDrawnLive(false, true))
        // Old pure helper unchanged for its other callers.
        assertFalse(ChunkPipeline.farDrawn(true, false))
        assertTrue(ChunkPipeline.farDrawn(true, true))
        assertTrue(ChunkPipeline.farDrawn(false, false))
    }

    @Test
    fun farUsableGate() {
        assertTrue(ChunkPipeline.farUsable(384, 7))
        // Failed upload leftovers are not landed far terrain.
        assertFalse(ChunkPipeline.farUsable(0, 7))
        assertFalse(ChunkPipeline.farUsable(384, 0))
        assertFalse(ChunkPipeline.farUsable(0, 0))
    }

    @Test
    fun unloadGuardNeedsUsableFar() {
        // Inside the view, an unusable far entry (the old
        // containsKey check) must keep the full chunk.
        assertTrue(
            ChunkPipeline.keepFullUntilFar(
                10, 32, ChunkPipeline.farUsable(0, 0)
            )
        )
        assertTrue(
            ChunkPipeline.keepFullUntilFar(
                10, 32, ChunkPipeline.farUsable(384, 0)
            )
        )
        // A usable far replacement releases the guard.
        assertFalse(
            ChunkPipeline.keepFullUntilFar(
                10, 32, ChunkPipeline.farUsable(384, 7)
            )
        )
        // Far behind the view unloads regardless.
        assertFalse(ChunkPipeline.keepFullUntilFar(40, 32, false))
    }

    @Test
    fun plainsLowAltitudeDetailAndView() {
        // Reported scene shape: plains, low altitude
        // (heightAbove ~0), 144fps. Every view/render
        // combination keeps a sane detail radius and the
        // far candidates cover the whole view circle, so
        // live arbitration always has a fallback to draw.
        for (view in listOf(3, 4, 8, 16, 32)) {
            for (render in listOf(1, 4, 8, 16, 32)) {
                val detail = DetailScale.targetRadius(
                    view, render, 0f, 144f, true
                )
                assertEquals(
                    "view=$view render=$render",
                    RenderDistance.effectiveBase(view, render),
                    detail
                )
                assertTrue(detail in 1..view)
                val candidates =
                    ChunkPipeline.streamCandidates(view)
                assertTrue(candidates.isNotEmpty())
                // Nearest candidate is the player's chunk.
                assertEquals(
                    0,
                    ChunkPipeline.candidateDx(candidates[0])
                )
                assertEquals(
                    0,
                    ChunkPipeline.candidateDz(candidates[0])
                )
            }
        }
        // v1.80.0: altitude no longer caps the target.
        assertEquals(
            32, DetailScale.targetRadius(32, 32, 200f, 144f, true)
        )
        assertEquals(
            32, DetailScale.targetRadius(32, 32, 0f, 144f, true)
        )
    }

    @Test
    fun reportedChunkMeshesNonEmpty() {
        // Chunk containing 4146,-5099 across generator
        // versions: generation + meshing produce real faces
        // and a real far heightfield, so invisibility was
        // arbitration/state, never empty terrain.
        for (ver in listOf(11, 10, 9, 7, 4, 1)) {
            val w = World(12345L, ver, false, 0.3f)
            val cx = 259
            val cz = -319
            w.installChunk(cx, cz, w.generateChunkData(cx, cz))
            val snap = w.chunkFlatSnapshot(cx, cz)!!
            val mesh = ChunkMesher.buildFlat(
                snap, FloatArray(0), false
            )
            assertTrue(
                "ver=$ver opaque=${mesh.opaque.size}",
                mesh.opaque.isNotEmpty()
            )
            assertTrue(
                FarTerrain.build(w, cx, cz, 2)
                    .vertices.isNotEmpty()
            )
            snap.release()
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
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }
}
