package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.80.0 render-distance semantics (device feedback
 * after v1.79.0 fixed the transparent world):
 * the setting is a promise. Render distance is the
 * radius of real full-detail blocks, clamped only by
 * the view distance; altitude, fps and a legacy
 * saved autoSimplify=true must never shrink the
 * target. Incomplete loading shows as progress.
 * Old cap assertions in V126/V127/V172/V174/V176
 * were updated to this semantics.
 */
class V180Test {

    @Test
    fun extremeCombinationKeepsSetting() {
        // Render maxed + high altitude + low fps +
        // legacy auto-simplify on: target == setting.
        assertEquals(
            16, DetailScale.targetRadius(
                16, 16, 300f, 10f, true
            )
        )
        assertEquals(
            32, DetailScale.targetRadius(
                32, 32, 300f, 10f, true
            )
        )
        assertEquals(
            32, DetailScale.targetRadius(
                32, 32, 1000f, 1f, true
            )
        )
        // Every height/fps/switch combination, both
        // radii the player asked about.
        for (radius in listOf(16, 32)) {
            for (height in listOf(0f, 24f, 48f, 96f, 500f)) {
                for (fps in listOf(0f, 5f, 25f, 45f, 75f, 144f)) {
                    for (auto in listOf(true, false)) {
                        assertEquals(
                            "r=$radius h=$height fps=$fps " +
                                "auto=$auto",
                            radius,
                            DetailScale.targetRadius(
                                radius, radius, height, fps,
                                auto
                            )
                        )
                    }
                }
            }
        }
        // Only promised clamp: render <= view.
        assertEquals(
            16, DetailScale.targetRadius(16, 32, 300f, 10f, true)
        )
        assertEquals(
            8, DetailScale.targetRadius(32, 8, 300f, 10f, true)
        )
        // Controller applies immediately, no hysteresis.
        val c = DetailRadiusController()
        assertEquals(32, c.update(32, 32, 300f, 10f, true, 0L))
        assertEquals(32, c.update(32, 32, 0f, 144f, true, 16L))
        assertEquals(16, c.update(16, 16, 300f, 10f, true, 32L))
    }

    @Test
    fun autoSimplifyOnlyCoarsensFarHorizon() {
        // On + high or low fps: coarser far step.
        assertTrue(DetailScale.farSimplified(true, 100f, 144f))
        assertTrue(DetailScale.farSimplified(true, 0f, 30f))
        assertEquals(
            4, DetailScale.farStep(
                DetailScale.farSimplified(true, 100f, 144f)
            )
        )
        // On + low + smooth: fine step. Off: never.
        assertFalse(DetailScale.farSimplified(true, 0f, 144f))
        assertFalse(DetailScale.farSimplified(false, 500f, 5f))
        assertEquals(2, DetailScale.farStep(false))
        // And it cannot move the target either way.
        assertEquals(
            DetailScale.targetRadius(32, 32, 500f, 5f, false),
            DetailScale.targetRadius(32, 32, 500f, 5f, true)
        )
    }

    @Test
    fun farOnlyOutsideOrPlaceholder() {
        // Beyond render radius: horizon always draws.
        assertTrue(ChunkPipeline.farDrawn(17, 16, true))
        assertTrue(ChunkPipeline.farDrawn(17, 16, false))
        assertTrue(ChunkPipeline.farDrawn(33, 32, false))
        // Inside, not loaded yet: placeholder draws.
        assertTrue(ChunkPipeline.farDrawn(16, 16, false))
        assertTrue(ChunkPipeline.farDrawn(0, 16, false))
        // Inside and loaded: never covered by far.
        assertFalse(ChunkPipeline.farDrawn(16, 16, true))
        assertFalse(ChunkPipeline.farDrawn(0, 32, true))
        // Resident ring beyond detail still yields to
        // a usable far mesh (no double draw).
        assertTrue(ChunkPipeline.fullDrawSkipped(17, 16, true))
        assertFalse(ChunkPipeline.fullDrawSkipped(16, 16, true))
        assertFalse(ChunkPipeline.fullDrawSkipped(17, 16, false))
    }

    @Test
    fun budgetScalesWithRadiusSliceUnchanged() {
        val classic = ChunkPipeline.budgetForRadius(144f, 144, 8)
        val mid = ChunkPipeline.budgetForRadius(144f, 144, 16)
        val max = ChunkPipeline.budgetForRadius(144f, 144, 32)
        assertEquals(
            ChunkPipeline.budgetFor(144f, 144), classic
        )
        assertTrue(mid.submits > classic.submits)
        assertTrue(max.submits > mid.submits)
        assertTrue(max.installs > classic.installs)
        assertTrue(max.uploads > classic.uploads)
        // Frame protection is the unchanged time slice,
        // at every radius and fps tier.
        for (fps in listOf(10f, 40f, 70f, 100f, 144f)) {
            val slice = ChunkPipeline.budgetFor(fps, 144).sliceMs
            for (radius in listOf(4, 16, 32)) {
                assertEquals(
                    slice,
                    ChunkPipeline.budgetForRadius(
                        fps, 144, radius
                    ).sliceMs,
                    0f
                )
            }
        }
    }

    @Test
    fun headingPriorityAndProgress() {
        // Ahead beats behind at the same distance;
        // near still beats far; urgent beats all.
        assertTrue(
            ChunkPipeline.priority(10, false, 1f) <
                ChunkPipeline.priority(10, false, -1f)
        )
        assertTrue(
            ChunkPipeline.priority(4, false, -1f) <
                ChunkPipeline.priority(30, false, 1f)
        )
        assertTrue(
            ChunkPipeline.priority(3, true, -1f) <
                ChunkPipeline.priority(20, false, 1f)
        )
        assertEquals(
            ChunkPipeline.priority(10, false),
            ChunkPipeline.priority(10, false, 0f)
        )
        // Progress is honest, never faked complete.
        assertEquals(0, ChunkPipeline.loadPercent(0, 100))
        assertEquals(50, ChunkPipeline.loadPercent(50, 100))
        assertEquals(100, ChunkPipeline.loadPercent(100, 100))
        assertEquals(100, ChunkPipeline.loadPercent(120, 100))
        // Circle totals grow with radius and match the
        // stream candidate count the filler walks.
        for (radius in listOf(1, 4, 8, 16, 32)) {
            assertEquals(
                ChunkPipeline.streamCandidates(radius).size,
                ChunkPipeline.circleChunkCount(radius)
            )
        }
        assertTrue(
            ChunkPipeline.circleChunkCount(32) >
                ChunkPipeline.circleChunkCount(16) * 3
        )
    }

    @Test
    fun diagLineShowsSettingTargetLoaded() {
        val line = DiagLog.renderLine(
            "12:00:00", 60f, 0f, 100f, 0f,
            viewChunks = 32, renderChunks = 32,
            detailRadius = 32,
            nearMeshes = 900, nearDrawable = 850,
            farMeshes = 100, farUsable = 100,
            visibleBands = 500, drawCalls = 600,
            drawnFaces = 100000, fogCulled = 0,
            frustumCulled = 0, genInFlight = 1,
            meshInFlight = 1, farInFlight = 0,
            watchdogResets = 0, anomaly = false,
            loadedInTarget = 850, targetTotal = 3200
        )
        assertTrue(line.contains("render=32"))
        assertTrue(line.contains("detail=32"))
        assertTrue(line.contains("loaded=850/3200"))
    }

    @Test
    fun wiringGuards() {
        fun read(name: String): String = listOf(
            "app/src/main/java/com/tuxunworld/android/$name",
            "src/main/java/com/tuxunworld/android/$name",
            "repo/app/src/main/java/com/tuxunworld/android/$name"
        ).map { java.io.File(it) }
            .first { it.exists() }.readText()
        val pipeline = read("ChunkPipeline.kt")
        // No altitude/fps cap may re-enter targetRadius.
        val targetBody = pipeline.substring(
            pipeline.indexOf("fun targetRadius("),
            pipeline.indexOf("fun farSimplified(")
        )
        assertFalse(targetBody.contains("cap"))
        assertFalse(targetBody.contains("coerceIn(1, base)"))
        assertTrue(
            pipeline.contains("RenderDistance.effectiveBase(")
        )
        val renderer = read("Renderer.kt")
        assertTrue(renderer.contains("ChunkPipeline.farDrawn("))
        assertTrue(
            renderer.contains("ChunkPipeline.budgetForRadius(")
        )
        assertTrue(renderer.contains("detailLoadedNow"))
        assertTrue(renderer.contains("visibleTransList"))
        assertTrue(renderer.contains("frameStats.perfLine("))
        assertTrue(renderer.contains("detailTotalNow"))
        assertFalse(renderer.contains("if (viewRadius <= detail)"))
        // EBO path untouched by this round.
        assertTrue(renderer.contains("retiredIbos"))
        assertTrue(renderer.contains("val newId = ids[0]"))
        val main = read("MainActivity.kt")
        assertTrue(main.contains("远处地形省电简化"))
        assertFalse(main.contains("高空自动简化"))
        assertFalse(main.contains("简化保护中"))
        assertTrue(main.contains("已加载"))
    }

    @Test
    fun farPlaceholderPaceAndPriority() {
        // Cover time model: radius 32 placeholder set
        // ~3365 chunks at 4/frame = ~841 frames; the
        // radius-scaled pace cuts it to ~280.
        assertEquals(4, ChunkPipeline.farPerFrame(8))
        assertEquals(8, ChunkPipeline.farPerFrame(16))
        assertEquals(12, ChunkPipeline.farPerFrame(32))
        val total32 = ChunkPipeline.circleChunkCount(32)
        assertTrue(total32 / ChunkPipeline.farPerFrame(32) <
            total32 / ChunkPipeline.FAR_PER_FRAME / 2)
        // Placeholders queue ahead of the horizon ring
        // but behind near full-detail work.
        assertTrue(
            ChunkPipeline.farPriority(16, 32) <
                ChunkPipeline.farPriority(33, 32)
        )
        assertTrue(
            ChunkPipeline.farPriority(0, 32) >
                ChunkPipeline.priority(9, urgent = false)
        )
        assertEquals(
            ChunkPipeline.farPriority(40),
            ChunkPipeline.farPriority(40, 32)
        )
    }

    @Test
    fun frameStatsProfile() {
        val stats = FrameStats()
        for (i in 1..100) stats.recordFrame(i.toFloat())
        assertEquals(95f, stats.percentile(0.95f), 0.01f)
        assertEquals(99f, stats.percentile(0.99f), 0.01f)
        stats.recordFrame(Float.NaN)
        stats.recordFrame(-5f)
        assertEquals(99f, stats.percentile(0.99f), 0.01f)
        // Phase means drain and reset.
        stats.recordPhases(2_000_000L, 4_000_000L, 6_000_000L, 0L)
        stats.recordPhases(4_000_000L, 4_000_000L, 6_000_000L, 2_000_000L)
        val means = stats.drainPhaseMeansMs()
        assertEquals(3f, means[0], 0.01f)
        assertEquals(4f, means[1], 0.01f)
        assertEquals(6f, means[2], 0.01f)
        assertEquals(1f, means[3], 0.01f)
        assertEquals(0f, stats.drainPhaseMeansMs()[0], 0.01f)
        // Loading vs steady labelling.
        stats.recordPhases(1_000_000L, 1_000_000L, 1_000_000L, 1_000_000L)
        val loading = stats.perfLine(10, 100, 5, 600, 1, 2, 3, 50, 512)
        assertTrue(loading.startsWith("perf loading"))
        assertTrue(loading.contains("loaded=10/100"))
        assertTrue(loading.contains("queue=1/2/3"))
        assertTrue(loading.contains("heapMb=50/512"))
        val steady = stats.perfLine(100, 100, 5, 600, 0, 0, 0, 50, 512)
        assertTrue(steady.startsWith("perf steady"))
    }

    @Test
    fun floatingOriginAndDoublePlayer() {
        // Origin is 512-aligned and the relative eye
        // stays small at extreme coordinates, all
        // four quadrants, +/-1.9M / 10M / 30M.
        for (c in listOf(
            -30_000_000.25, -10_000_000.5, -1_900_976.75,
            -126_765.5, 0.5, 1_900_976.25,
            10_000_000.75, 30_000_000.5
        )) {
            val origin = ChunkPipeline.renderOrigin(c)
            assertEquals(0.0, origin % 512.0, 0.0)
            val rel = ChunkPipeline.relativeCoord(c)
            assertTrue(rel >= 0f && rel < 512f)
            assertEquals(c, origin + rel.toDouble(), 0.001)
        }
        // Double player position: sub-block steps at
        // 10M survive (Float spacing there is 1.0).
        val world = World(12345L)
        val state = GameState(world)
        // (A Float assignment at 10M cannot even hold
        // the .5 — that is the bug being fixed.)
        state.pxD = 10_000_000.5
        assertEquals(10_000_000.5, state.pxD, 0.0)
        state.pxD += 0.05
        assertEquals(10_000_000.55, state.pxD, 1e-9)
        state.pzD = -1_900_976.25
        state.pzD += 0.02
        assertEquals(-1_900_976.23, state.pzD, 1e-9)
        // Legacy Float assignment syncs the Double.
        state.px = 100.5f
        assertEquals(100.5, state.pxD, 0.0)
        // Crosshair raycast from a Double origin far
        // from spawn hits the exact cell ahead.
        val w2 = World(777L)
        val bx = 9_999_990
        val bz = -9_999_990
        w2.set(bx + 3, 200, bz, Blocks.STONE)
        val hit = w2.raycastD(
            bx + 0.5, 200.5, bz + 0.5,
            1f, 0f, 0f, 7f
        )
        assertTrue(hit != null)
        assertEquals(bx + 3, hit!!.x)
        assertEquals(bz, hit.z)
    }

    @Test
    fun iceAndOriginWiring() {
        fun read(name: String): String = listOf(
            "app/src/main/java/com/tuxunworld/android/$name",
            "src/main/java/com/tuxunworld/android/$name",
            "repo/app/src/main/java/com/tuxunworld/android/$name"
        ).map { java.io.File(it) }
            .first { it.exists() }.readText()
        val renderer = read("Renderer.kt")
        assertTrue(renderer.contains("uOrigin"))
        assertTrue(renderer.contains("renderOrigin("))
        assertTrue(renderer.contains("state.pxD +="))
        assertTrue(
            renderer.contains("GL_NEAREST_MIPMAP_LINEAR")
        )
        assertFalse(
            renderer.contains("GL_NEAREST_MIPMAP_NEAREST")
        )
        val textures = read("Textures.kt")
        assertTrue(textures.contains("168, 220, 248"))
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var hash = 1469598103934665603L
            for (y in 0 until 512) {
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = d[(y * World.CHUNK + lz) *
                            World.CHUNK + lx].toLong()
                        hash = (hash xor b) * 1099511628211L
                    }
                }
            }
            return hash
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
