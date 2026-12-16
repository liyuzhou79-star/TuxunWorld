package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/**
 * v3.9.0 roadmap stage 5: frame-rate second stage.
 * First-mesh neighbour wait, neighbour border-plane
 * hash skip, far placeholder in-flight cap, save
 * capture off the main thread, snapshot tail
 * clearing, same-settings perf counters.
 */
class V390Test {

    private fun src(path: String): String {
        val roots = listOf(
            File("app/src/main/java/com/tuxunworld/android"),
            File("repo/app/src/main/java/com/tuxunworld/android"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" +
                    "app/src/main/java/com/tuxunworld/android"
            )
        )
        for (r in roots) {
            val f = File(r, path)
            if (f.exists()) return f.readText()
        }
        return File(
            "src/main/java/com/tuxunworld/android/$path"
        ).readText()
    }

    @Test
    fun meshWaitVerdict() {
        val allIn = 0xF
        // Near and urgent never wait.
        assertFalse(
            ChunkPipeline.meshShouldWait(2, false, 0, allIn, -1)
        )
        assertFalse(
            ChunkPipeline.meshShouldWait(9, true, 0, allIn, -1)
        )
        // Far first mesh, neighbours missing in circle.
        assertTrue(
            ChunkPipeline.meshShouldWait(9, false, 0, allIn, -1)
        )
        assertTrue(
            ChunkPipeline.meshShouldWait(
                9, false, 0b0111, allIn, 100
            )
        )
        // All in-circle neighbours present: no wait,
        // even if an out-of-circle side is missing.
        assertFalse(
            ChunkPipeline.meshShouldWait(
                9, false, 0b0111, 0b0111, -1
            )
        )
        assertFalse(
            ChunkPipeline.meshShouldWait(
                16, false, allIn, allIn, -1
            )
        )
        // Ring edge: no in-circle neighbours at all.
        assertFalse(
            ChunkPipeline.meshShouldWait(16, false, 0, 0, -1)
        )
        // Timeout always submits.
        assertFalse(
            ChunkPipeline.meshShouldWait(
                9, false, 0, allIn,
                ChunkPipeline.MESH_WAIT_MS
            )
        )
        assertTrue(
            ChunkPipeline.meshShouldWait(
                9, false, 0, allIn,
                ChunkPipeline.MESH_WAIT_MS - 1
            )
        )
    }

    @Test
    fun borderHashSnapshotMatchesLivePlane() {
        val w = World(390390L, generatorVersion = 15)
        for ((cx, cz) in listOf(
            0 to 0, -1 to 0, 1 to 0, 0 to -1, 0 to 1
        )) {
            w.installChunk(cx, cz, w.generateChunkData(cx, cz))
        }
        val snap = w.chunkFlatSnapshot(0, 0)!!
        val hashes = snap.borderHashes()
        val topY = snap.topY
        snap.release()
        // West mesh side = west neighbour's east plane.
        assertEquals(
            hashes[ChunkPipeline.SIDE_WEST],
            w.borderPlaneHash(
                -1, 0, ChunkPipeline.SIDE_EAST, topY
            )
        )
        assertEquals(
            hashes[ChunkPipeline.SIDE_EAST],
            w.borderPlaneHash(
                1, 0, ChunkPipeline.SIDE_WEST, topY
            )
        )
        assertEquals(
            hashes[ChunkPipeline.SIDE_NORTH],
            w.borderPlaneHash(
                0, -1, ChunkPipeline.SIDE_SOUTH, topY
            )
        )
        assertEquals(
            hashes[ChunkPipeline.SIDE_SOUTH],
            w.borderPlaneHash(
                0, 1, ChunkPipeline.SIDE_NORTH, topY
            )
        )
        // One changed border cell changes the hash:
        // west neighbour lx=15 is world x=-1.
        val before = w.get(-1, 40, 3)
        w.set(-1, 40, 3, if (before == Blocks.STONE) {
            Blocks.DIRT
        } else {
            Blocks.STONE
        })
        assertNotEquals(
            hashes[ChunkPipeline.SIDE_WEST],
            w.borderPlaneHash(
                -1, 0, ChunkPipeline.SIDE_EAST, topY
            )
        )
        // Missing chunk: null, caller remeshes as before.
        assertEquals(
            null,
            w.borderPlaneHash(9, 9, ChunkPipeline.SIDE_EAST, topY)
        )
        // Deterministic regeneration reproduces the
        // plane: a fresh world with the same seed
        // hashes the west plane identically (the
        // walk-back reinstall skip case). The edit
        // above is not in the fresh world, so compare
        // against the pre-edit hash.
        val fresh = World(390390L, generatorVersion = 15)
        fresh.installChunk(
            -1, 0, fresh.generateChunkData(-1, 0)
        )
        assertEquals(
            hashes[ChunkPipeline.SIDE_WEST],
            fresh.borderPlaneHash(
                -1, 0, ChunkPipeline.SIDE_EAST, topY
            )
        )
    }

    @Test
    fun borderHashMissingNeighbourIsStonePlane() {
        val w = World(390391L, generatorVersion = 15)
        w.installChunk(0, 0, w.generateChunkData(0, 0))
        val snap = w.chunkFlatSnapshot(0, 0)!!
        val hashes = snap.borderHashes()
        val topY = snap.topY
        snap.release()
        var stone = ChunkPipeline.BORDER_HASH_SEED
        for (y in 0..topY + 1) {
            for (along in 0 until World.CHUNK) {
                stone = ChunkPipeline.borderHashMix(
                    stone, Blocks.STONE
                )
            }
        }
        for (side in 0..3) {
            assertEquals(stone, hashes[side])
        }
    }

    /**
     * Loading-ring build-count model (local, not a
     * device promise): radius-16 circle, chunks
     * install ring by ring with deterministic jitter.
     * Old: first mesh at install plus one coalesced
     * remesh when any neighbour lands later. New:
     * dist>2 first meshes wait up to MESH_WAIT_MS
     * for in-circle neighbours; a neighbour landing
     * after the timeout still costs the remesh.
     */
    @Test
    fun loadingRingBuildCountModel() {
        val radius = 16
        val streamRadius = radius + 1
        fun installMs(cx: Int, cz: Int): Long {
            val dist = max(abs(cx), abs(cz))
            val jitter = ((cx * 31 + cz * 17) and 0x3F)
                .toLong()
            return dist * 90L + jitter
        }
        var chunks = 0
        var oldBuilds = 0
        var newBuilds = 0
        var waited = 0
        for (cz in -streamRadius..streamRadius) {
            for (cx in -streamRadius..streamRadius) {
                if (!ChunkPipeline.inStreamCircle(
                        cx, cz, radius
                    )
                ) {
                    continue
                }
                chunks++
                val dist = max(abs(cx), abs(cz))
                val at = installMs(cx, cz)
                var lastNeighbour = Long.MIN_VALUE
                var anyLater = false
                for ((dx, dz) in listOf(
                    -1 to 0, 1 to 0, 0 to -1, 0 to 1
                )) {
                    val nx = cx + dx
                    val nz = cz + dz
                    if (!ChunkPipeline.inStreamCircle(
                            nx, nz, streamRadius
                        )
                    ) {
                        continue
                    }
                    val nt = installMs(nx, nz)
                    if (nt > lastNeighbour) {
                        lastNeighbour = nt
                    }
                    if (nt > at) anyLater = true
                }
                oldBuilds += if (anyLater) 2 else 1
                val waits = dist > 2 && anyLater
                if (waits) waited++
                newBuilds += when {
                    !anyLater -> 1
                    waits && lastNeighbour - at <=
                        ChunkPipeline.MESH_WAIT_MS -> 1
                    else -> 2
                }
            }
        }
        println(
            "v390 ring model chunks=$chunks " +
                "oldBuilds=$oldBuilds newBuilds=$newBuilds " +
                "waited=$waited"
        )
        assertTrue(chunks > 700)
        assertTrue(waited > chunks / 2)
        // Conservative bound: at least a quarter of
        // loading builds+uploads removed in-model.
        assertTrue(newBuilds * 4 <= oldBuilds * 3)
    }

    @Test
    fun farCapTiers() {
        assertEquals(32, ChunkPipeline.farCap(0f))
        assertEquals(32, ChunkPipeline.farCap(0.85f))
        assertEquals(
            12,
            ChunkPipeline.farCap(
                ChunkPipeline.HEAP_CRITICAL_RATIO
            )
        )
        assertEquals(12, ChunkPipeline.farCap(0.99f))
    }

    @Test
    fun perfCountersAppended() {
        val line = FrameStats().perfLine(
            loaded = 800, total = 837,
            drawCalls = 900, drawnFaces = 100000,
            genInFlight = 1, meshInFlight = 2,
            farInFlight = 3,
            heapUsedMb = 200, heapMaxMb = 512,
            meshWait = 41, waitReady = 37,
            waitTimeout = 4, borderSkip = 9
        )
        assertTrue(line.contains("meshWait=41"))
        assertTrue(line.contains("waitReady=37"))
        assertTrue(line.contains("waitTimeout=4"))
        assertTrue(line.contains("borderSkip=9"))
        // Older fields keep their positions: heapMb
        // still precedes the new tail.
        assertTrue(
            line.indexOf("heapMb=") <
                line.indexOf("meshWait=")
        )
        assertTrue(line.contains("loaded=800/837"))
    }

    @Test
    fun wiringGuards() {
        val renderer = src("Renderer.kt")
        // Wait table lifecycle.
        assertTrue(renderer.contains("meshWaitDue"))
        assertTrue(renderer.contains("deferMeshWait"))
        assertTrue(renderer.contains("pullMeshWaitNeighbours"))
        assertTrue(renderer.contains("borderHashUnchanged"))
        assertTrue(renderer.contains("snapshot.borderHashes()"))
        assertTrue(renderer.contains("cntBorderSkip++"))
        assertTrue(renderer.contains("ChunkTaskGate(32)"))
        assertTrue(renderer.contains("farCap(heapRatioCache)"))
        // Snapshot/visible tail clearing.
        assertTrue(renderer.contains("chunkSnapshot[t] = null"))
        assertTrue(renderer.contains("farSnapshot[t] = null"))
        assertTrue(renderer.contains("visibleBandMeshes[t] = null"))
        // heapParts wait table size.
        assertTrue(renderer.contains("\" waitDue=\""))
        val main = src("MainActivity.kt")
        // Save capture on the worker under the locks.
        assertTrue(main.contains("exploredRef"))
        assertTrue(main.contains("synchronized(exploredRef)"))
        assertTrue(main.contains("synchronized(mansionLockRef)"))
        assertTrue(main.contains("synchronized(chestLockRef)"))
        // Flush before clearing shared tables.
        val flushAt = main.indexOf(
            "Queued saves capture explored"
        )
        val clearAt = main.indexOf(
            "New world: explored map starts blank"
        )
        assertTrue(flushAt in 0 until clearAt)
    }

    @Test
    fun versionGuard() {
        val candidates = listOf(
            File("app/build.gradle.kts"),
            File("repo/app/build.gradle.kts"),
            File("build.gradle.kts"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" +
                    "app/build.gradle.kts"
            )
        )
        val gradle = candidates.first { it.exists() }
            .readText()
        assertTrue(gradle.contains("versionCode = 260"))
        assertTrue(gradle.contains("versionName = \"6.109.0\""))
    }
}
