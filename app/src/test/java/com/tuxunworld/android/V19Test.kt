package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.9.0: chunk pipeline budgets, jump height, creative infinity. */
class V19Test {
    @Test
    fun uploadBudgetCapsFrameWork() {
        // First upload always progresses, even a huge mountain mesh.
        assertTrue(ChunkPipeline.canUpload(0, 0, 500_000))
        // Second upload must fit the float budget.
        assertTrue(ChunkPipeline.canUpload(1, 100_000, 50_000))
        assertFalse(
            ChunkPipeline.canUpload(
                1, ChunkPipeline.MAX_UPLOAD_FLOATS_PER_FRAME, 50_000
            )
        )
        // Uploads past the per-frame cap never happen.
        assertFalse(
            ChunkPipeline.canUpload(
                ChunkPipeline.MAX_UPLOADS_PER_FRAME, 0, 1
            )
        )
    }

    @Test
    fun nearChunksNeverUnloadAndFogCoversTheRing() {
        for (radius in 2..7) {
            assertFalse(ChunkPipeline.shouldUnload(radius + 1, radius))
            assertFalse(ChunkPipeline.shouldUnload(radius + 2, radius))
            assertTrue(ChunkPipeline.shouldUnload(radius + 3, radius))
            assertTrue(ChunkPipeline.isNear(radius + 1, radius))
            // Fog reaches full opacity just past the loaded ring.
            assertTrue(
                ChunkPipeline.fogEnd(radius) <= (radius + 1) * 16f
            )
            assertTrue(
                ChunkPipeline.fogStart(radius) < ChunkPipeline.fogEnd(radius)
            )
        }
    }

    @Test
    fun taskGateDedupesAndRetriesAfterFailure() {
        val gate = ChunkTaskGate(maxInFlight = 2)
        assertTrue(gate.tryAcquire(1L, 0L))
        // Same chunk twice at once: refused (no duplicate generation).
        assertFalse(gate.tryAcquire(1L, 0L))
        assertTrue(gate.tryAcquire(2L, 0L))
        // Gate full.
        assertFalse(gate.tryAcquire(3L, 0L))
        gate.release(2L)
        assertTrue(gate.tryAcquire(3L, 0L))
        // Failure frees the slot but arms a retry delay.
        gate.fail(1L, 1_000L)
        assertFalse(gate.tryAcquire(1L, 1_100L))
        assertTrue(
            gate.tryAcquire(1L, 1_000L + ChunkPipeline.RETRY_DELAY_MS)
        )
    }

    @Test
    fun urgentWorkRunsBeforeDistantWork() {
        assertTrue(
            ChunkPipeline.priority(3, urgent = true) <
                ChunkPipeline.priority(5, urgent = false)
        )
        assertTrue(
            ChunkPipeline.priority(1, urgent = false) <
                ChunkPipeline.priority(5, urgent = false)
        )
    }

    @Test
    fun jumpApexIsOneBlockAndAQuarter() {
        val apex = Movement.jumpHeight()
        assertTrue("apex $apex", apex in 1.15f..1.35f)
        // Step-up assist reaches one block above the jump start only.
        assertTrue(Movement.canStepUp(11.01f, 10f))
        assertFalse(Movement.canStepUp(12.01f, 10f))
    }

    @Test
    fun creativeInventoryIsInfinite() {
        val inventory = Inventory()
        inventory.creative = true
        assertTrue(inventory.canPlace(Blocks.STONE.toInt()))
        assertTrue(inventory.consumeForPlace(Blocks.STONE.toInt()))
        assertEquals(0, inventory.count(Blocks.STONE.toInt()))
        val cost = mapOf(Blocks.PLANKS.toInt() to 99)
        assertTrue(inventory.canAfford(cost))
        assertTrue(inventory.pay(cost))
        assertEquals(0, inventory.count(Blocks.PLANKS.toInt()))
    }

    @Test
    fun snapshotIsIsolatedFromLaterEdits() {
        val world = World(12345L, generatorVersion = 2)
        world.ensureChunk(0, 0)
        val snapshot = world.chunkSnapshot(0, 0)!!
        val before = snapshot.get(0, 20, 0)
        world.set(0, 20, 0, Blocks.BRICK)
        assertEquals(before, snapshot.get(0, 20, 0))
        assertEquals(Blocks.BRICK, world.get(0, 20, 0))
        // Missing neighbours read as stone so interior
        // faces are culled (v4.8.0 x-ray fix).
        assertEquals(Blocks.STONE, snapshot.get(-1, 20, 0))
    }

    @Test
    fun mesherEmitsBorderFacesAgainstMissingNeighbour() {
        val world = World(777L, generatorVersion = 2)
        world.ensureChunk(0, 0)
        val snapshot = world.chunkSnapshot(0, 0)!!
        val mesh = ChunkMesher.build(
            0, 0, snapshot.topY,
            { x, y, z -> snapshot.get(x, y, z) },
            ChunkMesher.EMPTY_TORCHES
        )
        assertFalse(mesh.isEmpty)
        assertEquals(0, mesh.opaque.size % ChunkMesher.FACE_FLOATS)
    }

    @Test
    fun monsterWindupIsTelegraphed() {
        assertTrue(Survival.MONSTER_WINDUP_SECONDS in 0.3f..0.7f)
    }
}
