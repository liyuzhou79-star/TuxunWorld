package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v3.4.0 heap hemostasis: pressure tiers queue
 * non-urgent work, resident caches shrink, hot
 * paths stop allocating. Radius and quality are
 * never touched; urgent work always bypasses.
 */
class V340Test {

    @Test
    fun heapTiersQueueNonUrgentWork() {
        assertEquals(12, ChunkPipeline.genCap(0.5f))
        assertEquals(6, ChunkPipeline.genCap(0.85f))
        assertEquals(3, ChunkPipeline.genCap(0.95f))
        assertEquals(12, ChunkPipeline.meshCap(0.5f))
        assertEquals(6, ChunkPipeline.meshCap(0.85f))
        assertEquals(3, ChunkPipeline.meshCap(0.95f))
        // Pending cap: normal / high half / critical
        // quarter with floor.
        assertEquals(
            32, ChunkPipeline.pendingMeshCap(26, 0.5f)
        )
        assertEquals(
            16, ChunkPipeline.pendingMeshCap(26, 0.87f)
        )
        assertEquals(
            8, ChunkPipeline.pendingMeshCap(26, 0.95f)
        )
        assertEquals(
            6, ChunkPipeline.pendingMeshCap(9, 0.95f)
        )
        // Urgent always bypasses every tier.
        assertTrue(
            ChunkPipeline.canSubmitMesh(
                999, 999, true, 26, 0.99f
            )
        )
        // Detail never stalls: nearest generation
        // still passes the guard at critical heap.
        assertTrue(
            !ChunkPipeline.heapGuardBlocks(0.99f, 1, 99)
        )
    }

    @Test
    fun gateLimitQueuesAndRecovers() {
        val gate = ChunkTaskGate(12)
        gate.limit = 3
        assertTrue(gate.tryAcquire(1L, 0L))
        assertTrue(gate.tryAcquire(2L, 0L))
        assertTrue(gate.tryAcquire(3L, 0L))
        assertTrue(!gate.tryAcquire(4L, 0L))
        assertTrue(gate.isFull())
        gate.release(1L)
        assertTrue(gate.tryAcquire(4L, 0L))
        // Limit clamps to hard max and at least 1.
        gate.limit = 99
        assertEquals(12, gate.limit)
        gate.limit = 0
        assertEquals(1, gate.limit)
    }

    @Test
    fun residentCachesShrink() {
        assertEquals(12, SnapshotPool.MAX_TOTAL)
        assertEquals(2, SnapshotPool.MAX_PER_BUCKET)
        // Drain frees pooled arrays.
        val a = SnapshotPool.borrow(160)
        SnapshotPool.giveBack(a)
        assertTrue(SnapshotPool.pooledCount() >= 1)
        val freed = SnapshotPool.drain()
        assertEquals(0, SnapshotPool.pooledCount())
        assertTrue(freed > 0L)
        assertEquals(24000, ChunkPipeline.EXPLORED_CAP)
        assertEquals(1200, DiagLog.MAX_LINES_DETAILED)
        assertEquals(1024, DiagLog.MAX_LINE_CHARS)
        // Icon cache: 96 x ~50KB instead of 256.
        val icons = IconCacheModel()
        var evicted = 0
        for (item in 0 until 200) {
            if (icons.put(item, 0) >= 0) evicted++
        }
        assertTrue(evicted >= 200 - 96)
    }

    @Test
    fun heapCurveModelDrops() {
        // Local large-radius model (basis: depth-128
        // local counts, avg packed mesh ~180KB,
        // voxel column ~90KB resident while
        // generating). Before: 12 gen + 12 mesh +
        // 32 pending. Critical tier: 3 + 3 + 8.
        val voxel = 90L * 1024
        val mesh = 180L * 1024
        val before = ChunkPipeline.inFlightResidentBytes(
            0.5f, 26, voxel, mesh
        )
        val high = ChunkPipeline.inFlightResidentBytes(
            0.87f, 26, voxel, mesh
        )
        val critical =
            ChunkPipeline.inFlightResidentBytes(
                0.95f, 26, voxel, mesh
            )
        println(
            "V340 heapCurve beforeMB=" +
                before / 1048576L + " highMB=" +
                high / 1048576L + " criticalMB=" +
                critical / 1048576L
        )
        assertTrue(high < before * 2 / 3)
        assertTrue(critical < before / 3)
    }

    @Test
    fun patternCenterScratchMatches() {
        val w = World(42L, generatorVersion = 14)
        val out = IntArray(3)
        for ((rx, rz) in listOf(0 to 0, 1 to -1, -3 to 2)) {
            val direct = w.patternCenter(rx, rz)
            val scratch = w.patternCenterInto(rx, rz, out)
            assertTrue(scratch === out)
            assertEquals(direct[0], out[0])
            assertEquals(direct[1], out[1])
            assertEquals(direct[2], out[2])
        }
    }

    @Test
    fun wiringGuards() {
        val root = listOf(
            File("app/src/main/java/com/tuxunworld/android"),
            File(
                "repo/app/src/main/java/" +
                    "com/tuxunworld/android"
            ),
            File("src/main/java/com/tuxunworld/android")
        ).first { it.exists() }
        val renderer = File(root, "Renderer.kt").readText()
        assertTrue(renderer.contains("genGate.limit"))
        assertTrue(renderer.contains("meshGate.limit"))
        assertTrue(renderer.contains("SnapshotPool.drain()"))
        assertTrue(renderer.contains("heapTier="))
        assertTrue(renderer.contains("logLines="))
        // CME guards stay: due keys snapshot before
        // submit; dirty taken inside the lock,
        // submitted outside it.
        assertTrue(
            renderer.contains("neighbourDueScratch")
        )
        assertTrue(renderer.contains("dirtyScratch"))
        // v6.4.0: pattern sampling lives in the
        // unified engine, scratch is per-band.
        val map = File(root, "MapEngine.kt").readText()
        assertTrue(map.contains("patternCenterInto"))
        assertTrue(
            File(root, "MapView.kt").readText()
                .contains("val scratch = IntArray(3)")
        )
        val sound = File(root, "SoundFx.kt").readText()
        assertTrue(sound.contains("setMaxStreams(6)"))
        assertTrue(sound.contains("lastPlayMs"))
        val gradle = listOf(
            File("app/build.gradle.kts"),
            File("repo/app/build.gradle.kts"),
            File("build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 348"))
        assertTrue(gradle.contains("versionName = \"6.197.0\""))
        val manifest = listOf(
            File("app/src/main/AndroidManifest.xml"),
            File("repo/app/src/main/AndroidManifest.xml"),
            File("src/main/AndroidManifest.xml")
        ).first { it.exists() }.readText()
        assertTrue(
            manifest.contains(
                "android:largeHeap=\"true\""
            )
        )
        assertTrue(renderer.contains("heapMaxMB="))
    }
}
