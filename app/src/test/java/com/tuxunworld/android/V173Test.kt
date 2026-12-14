package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v1.73.0 emergency: world still invisible on device in
 * v1.72.0 (sometimes a small patch, sometimes nothing).
 * The v1.71.0 far-terrain rework is reverted wholesale to
 * the last device-visible v1.70.0 behaviour; a watchdog
 * resets wedged streaming and a per-second render
 * diagnostic log (Settings -> Log) records the counters
 * needed to see the next failure. Chunk goldens prove
 * terrain froze.
 */
class V173Test {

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
    fun visibilityCoverageTruthTable() {
        for (view in listOf(3, 4, 8, 16, 32)) {
            for (render in listOf(1, 4, 8, 16, 32)) {
                for (height in listOf(0f, 30f, 60f, 200f)) {
                    val detail = DetailScale.targetRadius(
                        view, render, height, 144f, true
                    )
                    assertTrue(detail in 1..view)
                    val near = ChunkPipeline.streamCandidates(
                        detail + 1
                    ).map {
                        ChunkPipeline.candidateDx(it) to
                            ChunkPipeline.candidateDz(it)
                    }.toSet()
                    // v1.80.0: far candidates cover the
                    // whole view circle (horizon ring +
                    // placeholders inside the radius).
                    val far = ChunkPipeline.streamCandidates(
                        view
                    ).map {
                        ChunkPipeline.candidateDx(it) to
                            ChunkPipeline.candidateDz(it)
                    }.toSet()
                    for (dz in -view..view) {
                        for (dx in -view..view) {
                            if (!ChunkPipeline.inStreamCircle(
                                    dx, dz, view
                                )
                            ) {
                                continue
                            }
                            val dist = ChunkPipeline.distance(
                                dx, dz, 0, 0
                            )
                            // Near stream is a circle of
                            // detail+1; Chebyshev corners of
                            // the detail square outside that
                            // circle are the v1.70 fog-disc
                            // corners, not a coverage source.
                            if (dist <= detail &&
                                ChunkPipeline.inStreamCircle(
                                    dx, dz, detail + 1
                                )
                            ) {
                                assertTrue(
                                    "near covers $dx,$dz " +
                                        "view=$view " +
                                        "render=$render " +
                                        "h=$height",
                                    (dx to dz) in near
                                )
                            } else if (dist > detail) {
                                assertTrue(
                                    "far covers $dx,$dz " +
                                        "view=$view " +
                                        "render=$render " +
                                        "h=$height",
                                    (dx to dz) in far
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun rendererRevertedToV170FarBehaviour() {
        val r = source("Renderer.kt")
        // v1.80.0: whole-view far candidates with
        // placeholder arbitration replace the old
        // ring-only distance rule.
        assertTrue(r.contains("ChunkPipeline.farDrawn("))
        // v1.74.0: far build pace up (budget/priority),
        // draw arbitration still the v1.70.0 distance rule.
        assertTrue(
            r.contains("ChunkPipeline.farPriority(dist, detail)")
        )
        // v1.88.0: pace also sees the view radius (gap).
        assertTrue(
            r.contains(
                "ChunkPipeline.farPerFrame(detail, viewRadius)"
            )
        )
        assertFalse(r.contains("if (viewRadius <= detail)"))
        assertFalse(r.contains("farDrawnLive("))
        assertFalse(r.contains("keepFullUntilFar("))
        assertFalse(r.contains("coveredByFull"))
        assertTrue(r.contains("resetStreamingState()"))
        assertTrue(r.contains("DiagLog.renderLine("))
        assertTrue(r.contains("diagDrawnFaces"))
    }

    @Test
    fun diagLogRingAndSwitches() {
        val oldEnabled = DiagLog.enabled
        val oldDetailed = DiagLog.detailed
        try {
            DiagLog.enabled = true
            DiagLog.detailed = false
            DiagLog.clear()
            for (i in 0 until DiagLog.MAX_LINES + 50) {
                DiagLog.add("line $i")
            }
            assertEquals(DiagLog.MAX_LINES, DiagLog.lineCount())
            assertTrue(
                DiagLog.snapshot().startsWith("line 50")
            )
            DiagLog.detail("gen", "1,2")
            assertEquals(DiagLog.MAX_LINES, DiagLog.lineCount())
            DiagLog.detailed = true
            DiagLog.detail("gen", "1,2")
            assertTrue(
                DiagLog.snapshot().contains("detail gen 1,2")
            )
            DiagLog.enabled = false
            val before = DiagLog.lineCount()
            DiagLog.add("nope")
            DiagLog.detail("gen", "3,4")
            assertEquals(before, DiagLog.lineCount())
        } finally {
            DiagLog.clear()
            DiagLog.enabled = oldEnabled
            DiagLog.detailed = oldDetailed
        }
    }

    @Test
    fun anomalyWatchdogCaptureTruthTables() {
        assertFalse(DiagLog.isAnomaly(true, -1L, 100000L))
        assertFalse(DiagLog.isAnomaly(true, 1000L, 2999L))
        assertTrue(DiagLog.isAnomaly(true, 1000L, 3000L))
        assertFalse(DiagLog.isAnomaly(false, 1000L, 99999L))
        assertTrue(DiagLog.watchdogReady(-1L, 0L))
        assertFalse(DiagLog.watchdogReady(1000L, 5999L))
        assertTrue(DiagLog.watchdogReady(1000L, 6000L))
        assertTrue(DiagLog.captureDue(true, true, -1L, 0L))
        assertFalse(DiagLog.captureDue(true, true, 0L, 4999L))
        assertTrue(DiagLog.captureDue(true, true, 0L, 5000L))
        assertFalse(DiagLog.captureDue(false, true, -1L, 0L))
        assertFalse(DiagLog.captureDue(true, false, -1L, 0L))
        assertTrue(DiagLog.crashCopyAllowed(true, true, 0L, 10L))
        assertFalse(
            DiagLog.crashCopyAllowed(false, true, 0L, 10L)
        )
        assertFalse(
            DiagLog.crashCopyAllowed(true, false, 0L, 10L)
        )
        assertFalse(
            DiagLog.crashCopyAllowed(true, true, 10L, 10L)
        )
    }

    @Test
    fun renderLineCarriesCounters() {
        val line = DiagLog.renderLine(
            "12:00:00", 144f, 4146f, 31f, -5099f,
            8, 8, 8, 81, 80, 40, 39, 120, 130, 5000,
            3, 9, 1, 2, 0, 1, true
        )
        assertTrue(line.startsWith("ANOMALY "))
        assertTrue(line.contains("fps=144"))
        assertTrue(line.contains("cam=4146,31,-5099"))
        assertTrue(line.contains("view=8"))
        assertTrue(line.contains("detail=8"))
        assertTrue(line.contains("near=80/81"))
        assertTrue(line.contains("far=39/40"))
        assertTrue(line.contains("faces=5000"))
        assertTrue(line.contains("watchdog=1"))
    }

    @Test
    fun logSettingsWired() {
        val m = source("MainActivity.kt")
        assertTrue(m.contains("\"logEnabled\", true"))
        assertTrue(m.contains("\"logCrashCopy\", true"))
        assertTrue(m.contains("\"logCapture\", false"))
        assertTrue(m.contains("\"logDetailed\", false"))
        assertTrue(m.contains("5 -> \"日志\""))
        assertTrue(m.contains("showLogSettingsDialog()"))
        assertTrue(m.contains("showDiagLogDialog()"))
        assertTrue(m.contains("combinedLogText()"))
        assertTrue(m.contains("logCaptureTicker"))
    }

    @Test
    fun reportedChunkMeshesNonEmpty() {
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
