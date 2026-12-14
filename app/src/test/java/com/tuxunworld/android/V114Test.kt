package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.14.0 stability/performance audit: adaptive budgets, bounded
 * long-session structures, section freeing, crash-log caps, and a
 * fast-flight chunk-pipeline pressure simulation.
 */
class V114Test {

    @Test
    fun budgetScalesWithMeasuredFps() {
        // No data yet / healthy frame rate: full budget, 144 kept.
        assertEquals(
            ChunkPipeline.BUDGET_FULL, ChunkPipeline.budgetFor(0f, 144)
        )
        assertEquals(
            ChunkPipeline.BUDGET_FULL, ChunkPipeline.budgetFor(144f, 144)
        )
        assertEquals(
            ChunkPipeline.BUDGET_FULL, ChunkPipeline.budgetFor(130f, 144)
        )
        // Falling frame rate shrinks streaming work step by step.
        assertEquals(
            ChunkPipeline.BUDGET_MEDIUM, ChunkPipeline.budgetFor(100f, 144)
        )
        assertEquals(
            ChunkPipeline.BUDGET_LOW, ChunkPipeline.budgetFor(70f, 144)
        )
        assertEquals(
            ChunkPipeline.BUDGET_MIN, ChunkPipeline.budgetFor(40f, 144)
        )
        // A 60 cap is judged against 60, not 144.
        assertEquals(
            ChunkPipeline.BUDGET_FULL, ChunkPipeline.budgetFor(60f, 60)
        )
        // Unlimited is judged against the 144 target.
        assertEquals(
            ChunkPipeline.BUDGET_MIN, ChunkPipeline.budgetFor(40f, 0)
        )
        // Every tier still makes progress (never zero).
        for (budget in listOf(
            ChunkPipeline.BUDGET_FULL, ChunkPipeline.BUDGET_MEDIUM,
            ChunkPipeline.BUDGET_LOW, ChunkPipeline.BUDGET_MIN
        )) {
            assertTrue(budget.installs >= 1)
            assertTrue(budget.uploads >= 1)
            assertTrue(budget.submits >= 1)
            assertTrue(budget.uploadFloats > 0)
        }
    }

    @Test
    fun budgetUploadGate() {
        val low = ChunkPipeline.BUDGET_LOW
        // First upload always goes through, even a huge mesh.
        assertTrue(ChunkPipeline.canUpload(low, 0, 0, 10_000_000))
        // Low tier caps uploads and floats (v1.16.0 counts; the
        // hard limiter is the time slice, checked in the renderer).
        assertTrue(!ChunkPipeline.canUpload(low, low.uploads, 100, 100))
        assertTrue(
            !ChunkPipeline.canUpload(low, 1, low.uploadFloats, 100)
        )
        val full = ChunkPipeline.BUDGET_FULL
        assertTrue(ChunkPipeline.canUpload(full, 1, 100_000, 50_000))
        assertTrue(
            !ChunkPipeline.canUpload(full, 1, full.uploadFloats, 50_000)
        )
    }

    @Test
    fun retryTableIsBounded() {
        val gate = ChunkTaskGate(12)
        // A long session of failures across the world must not grow
        // the retry table without bound (v1.14.0 audit).
        for (i in 0 until 5000) {
            gate.fail(i.toLong(), 1_000L)
        }
        assertTrue(
            "retry table ${gate.retryCount()}",
            gate.retryCount() <= ChunkTaskGate.MAX_RETRY_ENTRIES
        )
        // Expired entries are pruned on later activity.
        val gate2 = ChunkTaskGate(12)
        for (i in 0 until 200) gate2.fail(i.toLong(), 0L)
        assertTrue(gate2.retryCount() > 0)
        gate2.pruneRetries(10_000L)
        assertEquals(0, gate2.retryCount())
        // Retry delay still honoured, then acquire succeeds.
        val gate3 = ChunkTaskGate(2)
        gate3.fail(7L, 1_000L)
        assertTrue(!gate3.tryAcquire(7L, 1_100L))
        assertTrue(gate3.tryAcquire(7L, 2_000L))
        assertEquals(1, gate3.inFlightCount())
    }

    @Test
    fun emptySectionsAreFreed() {
        val column = ChunkColumn()
        fun idx(x: Int, y: Int, z: Int) = (y * 16 + z) * 16 + x
        // Writing air into empty space allocates nothing.
        column[idx(1, 100, 1)] = Blocks.AIR
        assertEquals(0, column.sectionCount())
        assertEquals(-1, column.topY())
        // One block allocates one section; digging it out frees it.
        column[idx(1, 100, 1)] = Blocks.STONE
        assertEquals(1, column.sectionCount())
        assertTrue(column.topY() >= 100)
        column[idx(1, 100, 1)] = Blocks.AIR
        assertEquals(0, column.sectionCount())
        assertEquals(-1, column.topY())
        // Overwriting the same cell keeps the count honest.
        column[idx(2, 40, 2)] = Blocks.DIRT
        column[idx(2, 40, 2)] = Blocks.STONE
        column[idx(2, 40, 2)] = Blocks.AIR
        assertEquals(0, column.sectionCount())
        // Copy preserves counts: freeing in the copy works too.
        column[idx(3, 40, 3)] = Blocks.DIRT
        val copy = column.copy()
        copy[idx(3, 40, 3)] = Blocks.AIR
        assertEquals(0, copy.sectionCount())
        assertEquals(1, column.sectionCount())
    }

    @Test
    fun crashLogIsCappedAndViewable() {
        var log = ""
        repeat(200) { i ->
            log = CrashLog.appendCapped(
                log, "\n=== entry $i ===\n" + "x".repeat(4096) + "\n"
            )
        }
        assertTrue(log.length <= CrashLog.MAX_BYTES)
        // Newest entry survives; truncation starts at an entry.
        assertTrue(log.contains("entry 199"))
        assertTrue(log.startsWith("=== entry"))
        assertEquals("暂无崩溃日志。", CrashLog.viewText(""))
        val view = CrashLog.viewText("y".repeat(200_000))
        assertTrue(view.length <= CrashLog.MAX_VIEW_CHARS + 64)
        assertEquals("暂无记录", CrashLog.summary(0L))
        assertEquals("512 B", CrashLog.summary(512L))
    }

    /**
     * Pressure simulation: fly east across 40 chunk centres with a
     * radius-2 view, really generating/installing/unloading chunks
     * and building meshes for the centre chunk. Loaded data, gate
     * slots and queues must stay bounded and the player's edit at
     * the start must survive unload + regeneration.
     */
    @Test
    fun fastFlightPipelineStaysBoundedAndKeepsEdits() {
        val world = World(20261213L, generatorVersion = 4)
        val radius = 2
        val genGate = ChunkTaskGate(ChunkPipeline.MAX_GENERATING)
        val meshGate = ChunkTaskGate(ChunkPipeline.MAX_MESHING)
        var nowMs = 0L
        var maxLoaded = 0
        var meshesBuilt = 0

        // Player edit at the start, high above terrain.
        world.ensureChunk(0, 0)
        world.set(8, 120, 8, Blocks.BRICK)
        assertEquals(Blocks.BRICK, world.get(8, 120, 8))

        for (step in 0..40) {
            val ccx = step
            val ccz = 0
            nowMs += 16L
            // Unload beyond radius+2, like the renderer.
            val loaded = world.loadedChunkKeys()
            for (k in loaded) {
                val cx = (k shr 32).toInt()
                val cz = k.toInt()
                if (ChunkPipeline.shouldUnload(
                        ChunkPipeline.distance(cx, cz, ccx, ccz), radius
                    )
                ) {
                    world.unloadChunk(cx, cz)
                }
            }
            // Generate everything missing in radius through the gate,
            // respecting the in-flight cap; drain each "frame".
            var guard = 0
            while (guard++ < 200) {
                var submitted = false
                for (cz in ccz - radius..ccz + radius) {
                    for (cx in ccx - radius..ccx + radius) {
                        if (world.isChunkLoaded(cx, cz)) continue
                        val key = world.chunkKey(cx, cz)
                        if (!genGate.tryAcquire(key, nowMs)) continue
                        submitted = true
                        val data = world.generateChunkData(cx, cz)
                        world.installChunk(cx, cz, data)
                        genGate.release(key)
                    }
                }
                if (!submitted) break
            }
            // Mesh the centre chunk through its gate (snapshot path).
            val centreKey = world.chunkKey(ccx, ccz)
            if (meshGate.tryAcquire(centreKey, nowMs)) {
                val snapshot = world.chunkSnapshot(ccx, ccz)
                assertTrue(snapshot != null)
                val mesh = ChunkMesher.build(
                    ccx, ccz, snapshot!!.topY,
                    { x, y, z -> snapshot.get(x, y, z) },
                    ChunkMesher.EMPTY_TORCHES
                )
                assertTrue(mesh.totalFloats >= 0)
                meshesBuilt++
                meshGate.release(centreKey)
            }
            maxLoaded = maxOf(maxLoaded, world.loadedChunkCount())
            // Bounds every step: loaded square, gate slots, retries.
            val bound = (2 * (radius + 2) + 1) * (2 * (radius + 2) + 1)
            assertTrue(
                "step $step loaded ${world.loadedChunkCount()} > $bound",
                world.loadedChunkCount() <= bound
            )
            assertTrue(genGate.inFlightCount() <= ChunkPipeline.MAX_GENERATING)
            assertTrue(meshGate.inFlightCount() <= ChunkPipeline.MAX_MESHING)
            assertTrue(genGate.retryCount() <= ChunkTaskGate.MAX_RETRY_ENTRIES)
        }
        assertTrue("meshes $meshesBuilt", meshesBuilt >= 40)
        assertTrue("maxLoaded $maxLoaded", maxLoaded > 0)

        // Fly back: the edit chunk was unloaded long ago; regenerating
        // must reapply the player's edit exactly.
        assertTrue(!world.isChunkLoaded(0, 0))
        world.ensureChunk(0, 0)
        assertEquals(Blocks.BRICK, world.get(8, 120, 8))
    }

    @Test
    fun longSessionCapsAreSane() {
        assertTrue(ChunkPipeline.MAX_DROPS in 64..1024)
        assertTrue(ChunkPipeline.MAX_FLOW_QUEUE in 128..8192)
        assertTrue(ChunkPipeline.MAX_PARTICLES in 64..2048)
        assertTrue(ChunkPipeline.DROP_DESPAWN_DIST > 32f)
    }
}
