package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * v3.0.0 performance round: streaming budgets
 * precomputed (no per-frame Budget copy at large
 * radius) plus streaming/render-distance/state
 * predicates, texture lookup and farming/fishing/
 * gesture/crack predicates inlined, eighth batch.
 * Same decisions and values; terrain, ecosystem,
 * mesh faces, far vertices, block ids and
 * render-distance semantics are untouched; chunk
 * hashes are the exact pre-change goldens.
 */
class V300Test {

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
    fun budgetsMatchOldCopyFormulaAndShare() {
        val bases = listOf(
            ChunkPipeline.BUDGET_FULL,
            ChunkPipeline.BUDGET_MEDIUM,
            ChunkPipeline.BUDGET_LOW,
            ChunkPipeline.BUDGET_MIN
        )
        // fps values landing in each of the 4 tiers.
        val tierFps = listOf(144f, 100f, 70f, 40f)
        var combos = 0
        for (tier in 0..3) {
            val base = bases[tier]
            assertSame(
                base,
                ChunkPipeline.budgetFor(tierFps[tier], 144)
            )
            for (detail in listOf(1, 9, 11, 12, 16, 23, 24, 26, 32)) {
                val old = when {
                    detail >= 24 -> base.copy(
                        installs = base.installs + 4,
                        uploads = base.uploads + 4,
                        uploadFloats = base.uploadFloats * 2,
                        submits = base.submits * 2
                    )
                    detail >= 12 -> base.copy(
                        installs = base.installs + 2,
                        uploads = base.uploads + 2,
                        uploadFloats =
                            base.uploadFloats * 3 / 2,
                        submits = base.submits + 6
                    )
                    else -> base
                }
                val got = ChunkPipeline.budgetForRadius(
                    tierFps[tier], 144, detail
                )
                assertEquals(old, got)
                // Same table entry every call: the old
                // code allocated a fresh copy per frame
                // at detail >= 12.
                assertSame(
                    got,
                    ChunkPipeline.budgetForRadius(
                        tierFps[tier], 144, detail
                    )
                )
                combos++
            }
        }
        // Tier boundaries and degenerate fps/cap.
        assertSame(
            ChunkPipeline.BUDGET_FULL,
            ChunkPipeline.budgetFor(0f, 144)
        )
        assertSame(
            ChunkPipeline.BUDGET_FULL,
            ChunkPipeline.budgetFor(-5f, 0)
        )
        assertSame(
            ChunkPipeline.BUDGET_MIN,
            ChunkPipeline.budgetFor(40f, 0)
        )
        assertSame(
            ChunkPipeline.BUDGET_FULL,
            ChunkPipeline.budgetFor(60f, 60)
        )
        assertSame(
            ChunkPipeline.BUDGET_FULL,
            ChunkPipeline.budgetFor(0.85f * 144f, 144)
        )
        println("v300 budget combos=$combos")
        assertEquals(36, combos)
    }

    @Test
    fun streamingPredicatesMatchOldFormulas() {
        val rnd = Random(300)
        var checked = 0
        var culled = 0
        for (iter in 0 until 20000) {
            val bandMaxY = rnd.nextFloat() * 200f - 50f
            val surfaceMinY = rnd.nextInt(-20, 160)
            assertEquals(
                bandMaxY <= surfaceMinY - 2f,
                ChunkPipeline.isDeepBand(bandMaxY, surfaceMinY)
            )
            val deep = rnd.nextBoolean()
            val dist = rnd.nextInt(0, 40)
            val above = rnd.nextFloat() * 4f - 2f
            val oldCulled = deep && dist > 6 && above > 0.5f
            assertEquals(
                oldCulled,
                ChunkPipeline.deepBandCulled(deep, dist, above)
            )
            if (oldCulled) culled++
            val detail = rnd.nextInt(1, 33)
            val defer = max(10, detail / 2)
            assertEquals(
                defer, ChunkPipeline.deepDeferRadius(detail)
            )
            val urgent = rnd.nextBoolean()
            assertEquals(
                !urgent && dist > defer && above > 0.5f,
                ChunkPipeline.deepDeferred(
                    dist, detail, urgent, above
                )
            )
            val oldRestore = if (above > 0.5f) {
                dist <= defer - 2
            } else {
                dist <= min(detail, defer + 4)
            }
            assertEquals(
                oldRestore,
                ChunkPipeline.deepRestoreDue(dist, detail, above)
            )
            val inFlight = rnd.nextBoolean()
            assertEquals(
                dist > detail || !inFlight,
                ChunkPipeline.farPlaceholderWorthwhile(
                    dist, detail, inFlight
                )
            )
            val scanned = rnd.nextInt(0, 2000)
            assertEquals(
                scanned > 0 && scanned % 64 == 0,
                ChunkPipeline.scanDeadlineDue(scanned)
            )
            val cooldown = rnd.nextLong(0, 5000)
            assertEquals(
                min(2000L, max(500L, cooldown * 2)),
                ChunkPipeline.nextScanCooldownMs(cooldown)
            )
            val uploads = rnd.nextInt(0, 8)
            val floats = rnd.nextInt(0, 400000)
            val next = rnd.nextInt(0, 400000)
            val oldUpload = when {
                uploads <= 0 -> true
                uploads >= 4 -> false
                else -> floats + next <= 256000
            }
            assertEquals(
                oldUpload,
                ChunkPipeline.canUpload(uploads, floats, next)
            )
            val budget = ChunkPipeline.budgetForRadius(
                100f, 144, detail
            )
            val oldBudgetUpload = when {
                uploads <= 0 -> true
                uploads >= budget.uploads -> false
                else -> floats + next <= budget.uploadFloats
            }
            assertEquals(
                oldBudgetUpload,
                ChunkPipeline.canUpload(
                    budget, uploads, floats, next
                )
            )
            val coord = (rnd.nextDouble() - 0.5) * 20000000.0
            assertEquals(
                floor(coord / 512.0) * 512.0,
                ChunkPipeline.renderOrigin(coord), 0.0
            )
            assertEquals(
                (coord - floor(coord / 512.0) * 512.0)
                    .toFloat(),
                ChunkPipeline.relativeCoord(coord), 0f
            )
            val view = rnd.nextInt(1, 33)
            val oldFar = when {
                detail >= 24 -> 12
                detail >= 12 -> 8
                else -> 4
            }
            assertEquals(oldFar, ChunkPipeline.farPerFrame(detail))
            val gap = view - detail
            val byGap = when {
                gap >= 16 -> 12
                gap >= 8 -> 8
                else -> 4
            }
            assertEquals(
                max(oldFar, byGap),
                ChunkPipeline.farPerFrame(detail, view)
            )
            assertEquals(
                dist <= view + 1 && !inFlight,
                ChunkPipeline.keepFullUntilFar(dist, view, inFlight)
            )
            checked++
        }
        println("v300 stream checked=$checked culled=$culled")
        assertEquals(20000, checked)
        assertTrue(culled > 0)
    }

    @Test
    fun renderDistanceAndStateMatchOldFormulas() {
        var checked = 0
        for (view in -5..40) {
            val clampedView = view.coerceIn(3, 32)
            assertEquals(
                view.coerceIn(3, 8),
                RenderDistance.defaultFor(view)
            )
            for (req in -5..40) {
                assertEquals(
                    req.coerceIn(1, clampedView),
                    RenderDistance.clampRender(req, view)
                )
                assertEquals(
                    req > clampedView,
                    RenderDistance.isBlocked(req, view)
                )
                assertEquals(
                    req.coerceIn(1, clampedView),
                    RenderDistance.effectiveBase(view, req)
                )
                // Target radius is the setting itself,
                // whatever height/fps/auto say.
                for (above in listOf(-10f, 0f, 50f, 200f)) {
                    for (fps in listOf(0f, 20f, 144f)) {
                        assertEquals(
                            req.coerceIn(1, clampedView),
                            DetailScale.targetRadius(
                                view, req, above, fps, true
                            )
                        )
                    }
                }
                checked++
            }
            assertEquals(
                (clampedView - 1).toFloat() / 31f,
                RenderDistance.capFraction(view), 0f
            )
        }
        assertEquals(
            8.05f * 8.05f / (2f * 26f),
            Movement.jumpHeight(), 0f
        )
        for (v in listOf(0f, 4f, 8.05f, 20f)) {
            assertEquals(
                v * v / (2f * 26f),
                Movement.jumpHeight(v), 0f
            )
        }
        assertTrue(Movement.canStepUp(2.05f, 1f))
        assertTrue(!Movement.canStepUp(2.06f, 1f))
        assertTrue(DetailScale.farSimplified(true, 49f, 144f))
        assertTrue(DetailScale.farSimplified(true, 0f, 44f))
        assertTrue(!DetailScale.farSimplified(true, 0f, 45f))
        assertTrue(!DetailScale.farSimplified(false, 200f, 10f))
        assertEquals(4, DetailScale.farStep(true))
        assertEquals(2, DetailScale.farStep(false))
        // GlWorldState / AtlasTextureState.
        val rnd = Random(301)
        for (iter in 0 until 20000) {
            val yaw = (rnd.nextFloat() - 0.5f) * 40f
            val twoPi = (Math.PI * 2).toFloat()
            var oldYaw = yaw % twoPi
            if (oldYaw > Math.PI.toFloat()) oldYaw -= twoPi
            if (oldYaw < -Math.PI.toFloat()) oldYaw += twoPi
            assertEquals(
                oldYaw, GlWorldState.sanitizeYaw(yaw), 0f
            )
            val pitch = (rnd.nextFloat() - 0.5f) * 8f
            assertEquals(
                min(1.55f, max(-1.55f, pitch)),
                GlWorldState.sanitizePitch(pitch), 0f
            )
            val w = rnd.nextInt(-10, 4000)
            val h = rnd.nextInt(-10, 4000)
            val oldAspect = if (w > 0 && h > 0) {
                (w.toFloat() / h.toFloat()).coerceIn(0.25f, 4f)
            } else {
                1.78f
            }
            assertEquals(
                oldAspect,
                GlWorldState.sanitizeAspect(w, h), 0f
            )
            val speed = rnd.nextFloat() * 30f - 5f
            val riding = rnd.nextBoolean()
            val oldFov = (if (riding) {
                72f + min(12f, speed * 0.9f)
            } else {
                72f
            }).coerceIn(50f, 95f)
            assertEquals(
                oldFov,
                GlWorldState.sanitizeFov(riding, speed), 0f
            )
        }
        assertEquals(0.6f, GlWorldState.sanitizeYaw(Float.NaN), 0f)
        assertEquals(
            -0.08f,
            GlWorldState.sanitizePitch(Float.POSITIVE_INFINITY),
            0f
        )
        assertEquals(
            3f, GlWorldState.sanitizeCoord(Float.NaN, 3f), 0f
        )
        assertTrue(
            GlWorldState.matrixFinite(FloatArray(16) { 1f })
        )
        assertTrue(
            !GlWorldState.matrixFinite(
                floatArrayOf(1f, Float.NaN)
            )
        )
        assertTrue(AtlasTextureState.needsUpload(1, 1, 1, 1, 0, false))
        assertTrue(AtlasTextureState.needsUpload(1, 1, 1, 1, 5, true))
        assertTrue(AtlasTextureState.needsUpload(2, 1, 1, 1, 5, false))
        assertTrue(AtlasTextureState.needsUpload(1, 1, 2, 1, 5, false))
        assertTrue(!AtlasTextureState.needsUpload(1, 1, 1, 1, 5, false))
        assertTrue(AtlasTextureState.dropStaleHandles(1, 2))
        assertTrue(!AtlasTextureState.dropStaleHandles(2, 2))
        assertEquals(
            96f, AtlasTextureState.fogEnd(Float.NaN, 10f), 0f
        )
        assertEquals(11f, AtlasTextureState.fogEnd(10f, 5f), 0f)
        assertEquals(20f, AtlasTextureState.fogEnd(10f, 20f), 0f)
        assertEquals(
            48f, AtlasTextureState.fogStart(Float.NaN), 0f
        )
        assertEquals(1f, AtlasTextureState.fogStart(0.5f), 0f)
        for ((w, h, level) in listOf(
            Triple(1024, 2304, 11), Triple(1, 1, 0),
            Triple(2, 1, 1), Triple(8, 18, 4),
            Triple(0, 0, 0), Triple(65536, 16, 16)
        )) {
            assertEquals(
                level, AtlasTextureState.maxMipLevel(w, h)
            )
        }
        println("v300 render checked=$checked")
        assertTrue(checked > 2000)
    }

    @Test
    fun textureLookupMatchesTableAndUv() {
        var tiles = 0
        for (block in 0..Blocks.MAX_ID) {
            for (dir in 0..5) {
                val tile = Textures.tileFor(block, dir)
                assertTrue(tile in 0 until 8 * 18)
                tiles++
            }
        }
        val scratch = FloatArray(4)
        for (tile in 0 until 8 * 18) {
            Textures.uvInto(tile, scratch)
            val col = tile % 8
            val row = tile / 8
            val inset = 0.5f / (8 * 128)
            assertEquals(col.toFloat() / 8 + inset, scratch[0], 0f)
            assertEquals(
                row.toFloat() / 18 + inset * 2, scratch[1], 0f
            )
            assertEquals(
                (col + 1).toFloat() / 8 - inset, scratch[2], 0f
            )
            assertEquals(
                (row + 1).toFloat() / 18 - inset * 2,
                scratch[3], 0f
            )
            val uv = Textures.uv(tile)
            for (i in 0..3) assertEquals(scratch[i], uv[i], 0f)
        }
        println("v300 tiles=$tiles")
        assertEquals((Blocks.MAX_ID + 1) * 6, tiles)
    }

    @Test
    fun farmingFishingGestureCracksMatchOld() {
        var crops = 0
        for (block in 0..Blocks.MAX_ID) {
            val stage = when (block) {
                Blocks.BERRY_CROP_1, Blocks.WHEAT_CROP_1 -> 1
                Blocks.BERRY_CROP_2, Blocks.WHEAT_CROP_2 -> 2
                Blocks.BERRY_CROP_3, Blocks.WHEAT_CROP_3 -> 3
                else -> 0
            }
            assertEquals(stage, Farming.stageOf(block))
            assertEquals(stage == 3, Farming.isMature(block))
            if (stage > 0) crops++
            assertEquals(
                block == Blocks.GRASS ||
                    block == Blocks.JUNGLE_GRASS ||
                    block == Blocks.DIRT,
                Farming.canTill(block)
            )
            assertEquals(
                block in Blocks.BERRY_CROP_1..Blocks.BERRY_CROP_3,
                Farming.isBerryCrop(block)
            )
            assertEquals(
                block in Blocks.WHEAT_CROP_1..Blocks.WHEAT_CROP_3,
                Farming.isWheatCrop(block)
            )
        }
        assertEquals(6, crops)
        for (moist in listOf(false, true)) {
            for (raining in listOf(false, true)) {
                val chance = when {
                    moist && raining -> 0.55f
                    moist -> 0.45f
                    raining -> 0.30f
                    else -> 0.22f
                }
                assertEquals(
                    chance,
                    Farming.growthChance(moist, raining), 0f
                )
                for (roll in listOf(0f, 0.21f, 0.45f, 0.55f, 1f)) {
                    assertEquals(
                        roll < chance,
                        Farming.shouldGrow(roll, moist, raining)
                    )
                }
            }
        }
        assertEquals(
            Blocks.BERRY_CROP_2,
            Farming.nextStage(Blocks.BERRY_CROP_1)
        )
        assertEquals(
            Blocks.WHEAT_CROP_3,
            Farming.nextStage(Blocks.WHEAT_CROP_3)
        )
        assertEquals(
            Blocks.BERRY_CROP_2,
            Farming.afterHarvest(Blocks.BERRY_CROP_3)
        )
        assertEquals(
            Blocks.WHEAT_CROP_1,
            Farming.afterHarvest(Blocks.WHEAT_CROP_3)
        )
        assertEquals(
            mapOf(Items.BERRY to 2, Items.BERRY_SEEDS to 1),
            Farming.digYield(Blocks.BERRY_CROP_3)
        )
        assertEquals(
            mapOf(Items.WHEAT to 1),
            Farming.harvestYield(Blocks.WHEAT_CROP_3)
        )
        assertTrue(Farming.digYield(Blocks.STONE).isEmpty())
        // Fishing wait + session predicates.
        for (roll in listOf(-1f, 0f, 0.5f, 1f, 2f)) {
            for (raining in listOf(false, true)) {
                val base = 3f + 6f * roll.coerceIn(0f, 1f)
                assertEquals(
                    if (raining) base * 0.7f else base,
                    Fishing.waitSeconds(roll, raining), 0f
                )
            }
        }
        val session = Fishing.Session()
        assertEquals(0f, session.dip(), 0f)
        assertTrue(!session.expired())
        session.cast(1f, 2f, 3f, 0f, false)
        assertEquals(0.03f, session.dip(), 0f)
        assertTrue(session.tick(3.1f))
        assertEquals(0.16f, session.dip(), 0f)
        session.tick(2f)
        assertTrue(session.expired())
        // Gesture arbitration.
        val rnd = Random(302)
        var slider = 0
        for (iter in 0 until 20000) {
            val dx = (rnd.nextFloat() - 0.5f) * 400f
            val dy = (rnd.nextFloat() - 0.5f) * 400f
            val slop = rnd.nextFloat() * 30f
            val old = when {
                abs(dx) <= slop && abs(dy) <= slop ->
                    GestureLogic.Intent.UNDECIDED
                abs(dx) > abs(dy) * 1.4f ->
                    GestureLogic.Intent.SLIDER
                else -> GestureLogic.Intent.SCROLL
            }
            assertEquals(old, GestureLogic.decide(dx, dy, slop))
            if (old == GestureLogic.Intent.SLIDER) slider++
        }
        assertTrue(slider > 0)
        // Dig cracks monotonic, old formula.
        var prev = -1
        for (i in 0..1000) {
            val progress = i / 1000f
            val oldStage = if (progress <= 0f) {
                0
            } else {
                (progress * 10).toInt().coerceIn(0, 9)
            }
            assertEquals(oldStage, DigCracks.stage(progress))
            val oldCount = if (progress <= 0.02f) {
                0
            } else {
                ((oldStage + 1) * 24 + 9) / 10
                    .coerceIn(1, 24)
            }
            assertEquals(oldCount, DigCracks.segmentCount(progress))
            assertTrue(oldCount >= prev)
            prev = oldCount
        }
        assertEquals(24, DigCracks.segmentTotal())
        for (i in 0 until 24) {
            assertEquals(4, DigCracks.segment(i).size)
        }
        println("v300 slider=$slider")
    }

    @Test
    fun chunksMatchPreChangeGoldens() {
        val cases = listOf(
            ChunkCase(20261215L, 14, true, 128, 0, 0,
                -6084632194954749973L),
            ChunkCase(20261215L, 14, true, 128, 3, -2,
                -2212445433273919057L),
            ChunkCase(20261215L, 14, true, 128, -40, 25,
                -1636343793088492697L),
            ChunkCase(20261215L, 14, true, 312, 0, 0,
                -4675578313714568790L),
            ChunkCase(20261215L, 14, true, 312, 3, -2,
                6337891285908866739L),
            ChunkCase(424242L, 11, true, 0, 0, 0,
                -4966355258677971032L),
            ChunkCase(424242L, 5, false, 0, -40, 25,
                -3189626112210016168L),
            ChunkCase(-98765L, 14, false, 208, 500, -500,
                120740072740047987L)
        )
        for (c in cases) {
            val w = World(
                c.seed, c.version, c.exaggerated, 0.3f,
                0, c.depth
            )
            val snap = w.generateChunkData(c.cx, c.cz)
                .snapshot()
            var h = 0L
            for (v in snap) h = h * 31 + v
            assertEquals(
                "chunk v${c.version} depth${c.depth} " +
                    "${c.cx},${c.cz}",
                c.hash, h
            )
        }
    }

    private class ChunkCase(
        val seed: Long,
        val version: Int,
        val exaggerated: Boolean,
        val depth: Int,
        val cx: Int,
        val cz: Int,
        val hash: Long
    )

    @Test
    fun wiringGuards() {
        val pipeline = source("ChunkPipeline.kt")
        for (needle in listOf(
            "internal val BUDGET_TABLE",
            "internal inline fun budgetTier(",
            "inline fun budgetFor(",
            "inline fun budgetForRadius(",
            "inline fun isDeepBand(",
            "inline fun deepBandCulled(",
            "inline fun deepRestoreDue(",
            "inline fun scanDeadlineDue(",
            "inline fun nextScanCooldownMs(",
            "inline fun renderOrigin(",
            "inline fun relativeCoord(",
            "inline fun farPerFrame(",
            "inline fun keepFullUntilFar(",
            "inline fun clampRender(",
            "inline fun targetRadius(",
            "inline fun farSimplified(",
            "inline fun sanitizeYaw(",
            "internal val TWO_PI_F",
            "inline fun needsUpload(",
            "inline fun maxMipLevel("
        )) {
            assertTrue(needle, pipeline.contains(needle))
        }
        // The per-frame copy is gone from the radius
        // path; copies only build the table once.
        val radiusBody = pipeline.substringAfter(
            "inline fun budgetForRadius("
        ).substringBefore("Budget-aware upload gate")
        assertTrue(!radiusBody.contains(".copy("))
        val textures = source("Textures.kt")
        for (needle in listOf(
            "inline fun tileFor(",
            "inline fun uvInto(",
            "internal val TILE_TABLE",
            "internal fun computeTileFor("
        )) {
            assertTrue(needle, textures.contains(needle))
        }
        val farming = source("Farming.kt")
        for (needle in listOf(
            "inline fun stageOf(",
            "inline fun shouldGrow(",
            "inline fun digYield("
        )) {
            assertTrue(needle, farming.contains(needle))
        }
        val gesture = source("GestureLogic.kt")
        for (needle in listOf(
            "inline fun decide(",
            "inline fun segmentCount(",
            "internal val SEGMENTS"
        )) {
            assertTrue(needle, gesture.contains(needle))
        }
    }
}
