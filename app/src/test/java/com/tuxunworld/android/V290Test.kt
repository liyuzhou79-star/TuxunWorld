package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * v2.9.0 performance round: frustum culling,
 * weather/animal predicates, panel layout and
 * piston/rail predicates inlined, seventh
 * batch. Same decisions and values, expanded
 * at the call site instead of one more small
 * call; terrain, ecosystem, mesh faces, far
 * vertices, block ids and render-distance
 * semantics are untouched; chunk hashes are
 * the exact pre-change values carried from
 * v1.97.0's goldens.
 */
class V290Test {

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
    fun frustumMatchesOldFormulas() {
        val rnd = Random(290)
        var checked = 0
        var visible = 0
        var fully = 0
        val axes = intArrayOf(0, 0, 1, 1, 2, 2)
        val signs = floatArrayOf(1f, -1f, 1f, -1f, 1f, -1f)
        for (iter in 0 until 4000) {
            val mvp = FloatArray(16) { rnd.nextFloat() * 2f - 1f }
            val planes = FloatArray(24)
            Perf.frustumPlanes(mvp, planes)
            for (i in 0 until 6) {
                val axis = axes[i]
                val sign = signs[i]
                var a = mvp[3] + sign * mvp[axis]
                var b = mvp[7] + sign * mvp[4 + axis]
                var c = mvp[11] + sign * mvp[8 + axis]
                var d = mvp[15] + sign * mvp[12 + axis]
                val len = sqrt(a * a + b * b + c * c)
                if (len > 1e-9f) {
                    a /= len; b /= len; c /= len; d /= len
                }
                assertEquals(a, planes[i * 4], 0f)
                assertEquals(b, planes[i * 4 + 1], 0f)
                assertEquals(c, planes[i * 4 + 2], 0f)
                assertEquals(d, planes[i * 4 + 3], 0f)
            }
            repeat(5) {
                val minX = rnd.nextFloat() * 200f - 100f
                val minZ = rnd.nextFloat() * 200f - 100f
                val maxX = minX + 16f
                val maxZ = minZ + 16f
                val minY = rnd.nextFloat() * 64f
                val maxY = minY + 16f
                var oldVisible = true
                for (i in 0 until 6) {
                    val a = planes[i * 4]
                    val b = planes[i * 4 + 1]
                    val c = planes[i * 4 + 2]
                    val d = planes[i * 4 + 3]
                    val x = if (a >= 0f) maxX else minX
                    val y = if (b >= 0f) maxY else minY
                    val z = if (c >= 0f) maxZ else minZ
                    if (a * x + b * y + c * z + d < 0f) {
                        oldVisible = false
                    }
                }
                assertEquals(
                    oldVisible,
                    Perf.aabbVisible(
                        planes, minX, minY, minZ,
                        maxX, maxY, maxZ
                    )
                )
                val terms = FloatArray(12)
                Perf.frustumColumnTerms(
                    planes, minX, minZ, maxX, maxZ, terms
                )
                assertEquals(
                    oldVisible,
                    Perf.aabbColumnVisible(
                        planes, terms, minY, maxY
                    )
                )
                val near = FloatArray(12)
                Perf.frustumColumnNearTerms(
                    planes, minX, minZ, maxX, maxZ, near
                )
                val full = Perf.aabbColumnFullyInside(
                    planes, near, minY, maxY
                )
                if (full) {
                    fully++
                    assertTrue(oldVisible)
                }
                if (oldVisible) visible++
                checked++
            }
        }
        // Radius-32 column model: (2*32+1)^2 square,
        // circle columns counted the stream way.
        var circle32 = 0
        for (dx in -32..32) for (dz in -32..32) {
            if (dx * dx + dz * dz <= 33 * 33) circle32++
        }
        println(
            "v290 frustum checked=$checked " +
                "visible=$visible fully=$fully " +
                "circle32=$circle32"
        )
        assertEquals(20000, checked)
        assertTrue(visible in 1 until checked)
        assertTrue(circle32 > 3000)
        // Band mask + bucket offsets + pace + sphere.
        for (o in -1..3) for (t in -1..3) {
            assertEquals(
                (if (o > 0) 1 else 0) or
                    (if (t > 0) 2 else 0),
                Perf.bandPassMask(o, t)
            )
        }
        val dists = intArrayOf(0, 2, 2, 9, -3, 1)
        val out = IntArray(5)
        Perf.bucketOffsets(dists, dists.size, 4, out)
        assertTrue(
            out.contentEquals(intArrayOf(0, 2, 3, 5, 6))
        )
        assertEquals(0L, Perf.paceSleepMs(0, 1f))
        assertEquals(0L, Perf.paceSleepMs(60, 100f))
        assertEquals(
            (1000f / 60f - 5f - 1f).toLong(),
            Perf.paceSleepMs(60, 5f)
        )
        assertTrue(
            Perf.chunkVisible(
                0f, 0f, 0f, 0f, 0f, 1f,
                0f, 0f, 50f, 12f
            )
        )
        assertTrue(
            !Perf.chunkVisible(
                0f, 0f, 0f, 0f, 0f, 1f,
                0f, 0f, -50f, 12f
            )
        )
    }

    @Test
    fun settingsTiersMatchOldFormulas() {
        assertEquals("不限", Perf.fpsCapLabel(0))
        assertEquals("144", Perf.fpsCapLabel(144))
        var cap = 60
        val seen = mutableListOf<Int>()
        repeat(5) {
            cap = Perf.nextFpsCap(cap)
            seen.add(cap)
        }
        assertEquals(listOf(90, 120, 144, 0, 60), seen)
        for (i in -2..6) {
            assertEquals(
                Perf.FONT_SCALES[
                    i.coerceIn(0, Perf.FONT_SCALES.size - 1)
                ],
                Perf.fontScale(i), 0f
            )
            assertEquals(
                Perf.MSAA_SAMPLES[
                    i.coerceIn(0, Perf.MSAA_SAMPLES.size - 1)
                ],
                Perf.msaaSamples(i)
            )
            assertEquals(
                Perf.LIGHTING_AO[
                    i.coerceIn(0, Perf.LIGHTING_AO.size - 1)
                ],
                Perf.lightingAo(i), 0f
            )
            assertEquals(
                Perf.BRIGHTNESS_FACTORS[i.coerceIn(
                    0, Perf.BRIGHTNESS_FACTORS.size - 1
                )],
                Perf.brightnessFactor(i), 0f
            )
        }
        assertEquals(0.28f, Perf.creativeDigSeconds(0), 0f)
        assertEquals(0.03f, Perf.creativeDigSeconds(1), 0f)
        assertEquals(
            0.12f, Perf.digCooldownSeconds(1, false), 0f
        )
        assertEquals(
            0.05f, Perf.digCooldownSeconds(1, true), 0f
        )
        assertEquals(
            0.22f, Perf.digCooldownSeconds(0, true), 0f
        )
        val size = Perf.scaledSize(1000, 500, 0.7f)
        assertTrue(size.contentEquals(intArrayOf(700, 350)))
        assertEquals(60f, Perf.maxRefreshRate(emptyList()), 0f)
        assertEquals(
            144f,
            Perf.maxRefreshRate(listOf(60f, 144f, 90f)), 0f
        )
        println("v290 settings tiers checked")
    }

    @Test
    fun weatherAnimalsMatchOldTables() {
        val weather = WeatherSystem(290L)
        var biomes = 0
        for (biome in Survival.Biome.values()) {
            weather.formFor(biome)
            val thunder = weather.thunderChance(biome)
            val fog = weather.fogChance(biome)
            assertTrue(thunder in 0f..1f)
            assertTrue(fog in 0f..1f)
            assertEquals(
                biome != Survival.Biome.DESERT &&
                    biome != Survival.Biome.VOLCANO &&
                    biome != Survival.Biome.CANYON &&
                    biome != Survival.Biome.RAINFOREST &&
                    biome != Survival.Biome.JUNGLE &&
                    biome != Survival.Biome.MANGROVE &&
                    biome != Survival.Biome.REEF &&
                    biome != Survival.Biome.OASIS,
                SnowCover.canSettle(biome)
            )
            assertEquals(
                biome != Survival.Biome.CAVE &&
                    biome != Survival.Biome.STALACTITE &&
                    biome != Survival.Biome.CRYSTAL_CAVE,
                Animals.canSpawnIn(biome)
            )
            for (roll in listOf(0f, 0.25f, 0.5f, 0.75f, 0.99f)) {
                val kind = Animals.kindFor(biome, roll)
                assertTrue(kind in 0..44)
            }
            biomes++
        }
        // Fresh system is CLEAR: fog/sky/rain values.
        assertEquals(WeatherSystem.Kind.CLEAR, weather.kind)
        assertTrue(weather.label().isNotEmpty())
        weather.fogBonus(); weather.fogShrink()
        weather.skyDim(); weather.rainLevel()
        var kinds = 0
        var swimmers = 0
        var hoppers = 0
        for (kind in -2..60) {
            if (Animals.isSwimmer(kind)) swimmers++
            if (Animals.hopVy(kind) > 0f) hoppers++
            Animals.lootFor(kind)
            assertTrue(Animals.healthFor(kind) > 0)
            assertTrue(Animals.wanderSpeed(kind) > 0f)
            assertTrue(Animals.fleeSpeed(kind) > 0f)
            for (roll in listOf(0f, 0.5f, 0.99f)) {
                assertTrue(Animals.herdSize(kind, roll) >= 1)
            }
            kinds++
        }
        assertEquals(2, swimmers)
        assertTrue(hoppers > 10)
        assertEquals(
            Blocks.SNOW,
            SnowCover.settle(Blocks.SNOW_LAYER, Blocks.GRASS)
        )
        assertEquals(
            Blocks.SNOW_LAYER,
            SnowCover.settle(Blocks.AIR, Blocks.GRASS)
        )
        assertEquals(null, SnowCover.settle(Blocks.AIR, Blocks.WATER))
        assertEquals(
            Blocks.AIR,
            SnowCover.melt(Blocks.SNOW_LAYER, Blocks.GRASS)
        )
        assertTrue(
            Animals.fishWaterOk(Blocks.WATER, Blocks.WATER)
        )
        assertTrue(
            !Animals.fishWaterOk(Blocks.WATER, Blocks.AIR)
        )
        assertTrue(Animals.spawnWindow(0.5f))
        assertTrue(Animals.spawnsPerMinute(0.5f) > 0f)
        println(
            "v290 weather biomes=$biomes kinds=$kinds " +
                "hoppers=$hoppers"
        )
        assertTrue(biomes >= 20)
    }

    @Test
    fun panelLayoutMatchesOldFormulas() {
        val rnd = Random(291)
        var checked = 0
        for (i in 0 until 20000) {
            val total = rnd.nextInt(0, 500)
            val first = rnd.nextInt(0, 500)
            val oldStart = if (total <= 48) 0 else
                (first - 12).coerceIn(0, total - 48)
            assertEquals(
                oldStart, PanelLogic.windowStart(total, first)
            )
            val frac = rnd.nextFloat() * 1.4f - 0.2f
            assertEquals(
                2f + frac.coerceIn(0f, 1f) * 8f,
                PanelLogic.sliderToValue(frac, 2f, 10f), 0f
            )
            val w = 200f + rnd.nextFloat() * 900f
            val h = 200f + rnd.nextFloat() * 600f
            val font = 0.8f + rnd.nextFloat() * 0.8f
            assertEquals(min(920f, w - 12f), BagLayout.panelW(w), 0f)
            assertEquals(min(640f, h - 8f), BagLayout.panelH(h), 0f)
            val content = BagLayout.contentW(BagLayout.panelW(w))
            val cols = BagLayout.cols(content)
            assertTrue(cols in 8..16)
            val rect = BagLayout.cellRect(
                rnd.nextInt(0, 200), rnd.nextFloat() * 100f,
                content, font
            )
            assertEquals(
                BagLayout.cellPitch(content) - 6f, rect[2], 0f
            )
            val hot = BagLayout.hotbarRect(3, content, h, font)
            assertTrue(hot[2] > 0f)
            assertTrue(BagLayout.gridH(h, font) >= 48f)
            assertTrue(
                BagLayout.clampScroll(9999f, 100, content, h, font) >= 0f
            )
            val scale = rnd.nextFloat() * 2f
            assertEquals(
                scale.coerceIn(0.7f, 1.3f),
                HudLayout.clampButtonScale(scale), 0f
            )
            assertTrue(HudLayout.idleAlpha(rnd.nextFloat() * 8f) in 0.45f..1f)
            val shade = MapZoom.shade(
                rnd.nextInt(-20, 200), rnd.nextInt(0, 40), 62
            )
            assertTrue(shade in 0.72f..1.28f)
            checked++
        }
        assertEquals(20000, checked)
        assertTrue(ModeSwitch.canSwitch(false))
        assertTrue(!ModeSwitch.canSwitch(true))
        val toggled = ModeSwitch.toggle(false, true)
        assertTrue(toggled.creative && toggled.fly)
        val back = ModeSwitch.toggle(true, true)
        assertTrue(!back.creative && !back.fly && back.fallProtect)
        assertTrue(MapTeleport.canTeleport(true))
        assertEquals(
            max(70, 62) + 1.01f,
            MapTeleport.landingY(70, -1, 62), 0f
        )
        println("v290 panel checked=$checked")
    }

    @Test
    fun pistonRailMatchOldIds() {
        var pistons = 0
        for (sticky in listOf(false, true)) {
            for (extended in listOf(false, true)) {
                for (head in listOf(false, true)) {
                    for (facing in -1..7) {
                        val id = Piston.id(
                            sticky, extended, head, facing
                        )
                        assertTrue(id in 128..163)
                        pistons++
                    }
                }
            }
        }
        for (b in 0..255) {
            assertEquals(
                b == Blocks.AIR || b == Blocks.WATER ||
                    b == Blocks.WATERFALL || b == Blocks.LAVA ||
                    WaterFlow.isFlowing(b),
                Piston.isReplaceable(b)
            )
            if (Piston.isPiston(b)) {
                assertEquals(
                    Piston.id(
                        Piston.isSticky(b), true, false,
                        Piston.facingOf(b)
                    ),
                    Piston.desiredId(b, true)
                )
                assertTrue(Piston.dirOf(b).size == 3)
                assertTrue(Piston.nameOf(b).isNotEmpty())
            } else {
                assertEquals(b, Piston.desiredId(b, true))
            }
            if (Rail.isRail(b)) {
                val shape = Rail.shapeOf(b)
                assertTrue(shape in 0..9)
                assertEquals(
                    b, Rail.withShape(b, shape)
                )
                assertTrue(Rail.nameOf(b).isNotEmpty())
                for (dir in 0..3) {
                    assertEquals(
                        Rail.connections(shape).contains(dir),
                        Rail.connectsTo(shape, dir)
                    )
                }
            }
        }
        for (powered in listOf(false, true)) {
            for (on in listOf(false, true)) {
                for (shape in -1..12) {
                    assertTrue(
                        Rail.id(powered, on, shape) in 164..193
                    )
                }
            }
        }
        assertEquals(4, Piston.facingFromLook(0f, 1.5f))
        assertEquals(5, Piston.facingFromLook(0f, -1.5f))
        println("v290 piston combos=$pistons")
        assertEquals(72, pistons)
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
        val perf = source("Perf.kt")
        for (needle in listOf(
            "inline fun frustumPlanes(",
            "inline fun aabbVisible(",
            "inline fun frustumColumnTerms(",
            "inline fun aabbColumnVisible(",
            "inline fun frustumColumnNearTerms(",
            "inline fun aabbColumnFullyInside(",
            "inline fun bucketOffsets(",
            "inline fun bandPassMask(",
            "inline fun chunkVisible(",
            "inline fun paceSleepMs(",
            "@PublishedApi internal val FRUSTUM_AXES"
        )) {
            assertTrue(needle, perf.contains(needle))
        }
        val weather = source("Weather.kt")
        for (needle in listOf(
            "inline fun formFor(",
            "inline fun fogBonus(",
            "inline fun canSettle(",
            "inline fun settle(",
            "inline fun kindFor(",
            "inline fun hopVy(",
            "@PublishedApi internal val HOP_VY"
        )) {
            assertTrue(needle, weather.contains(needle))
        }
        val panel = source("PanelLogic.kt")
        for (needle in listOf(
            "inline fun windowStart(",
            "inline fun clampButtonScale(",
            "inline fun cellRect(",
            "inline fun hotbarRect(",
            "inline fun anchoredCenter(",
            "inline fun shade(",
            "inline fun toggle(",
            "inline fun landingY("
        )) {
            assertTrue(needle, panel.contains(needle))
        }
        val piston = source("Piston.kt")
        for (needle in listOf(
            "inline fun desiredId(",
            "inline fun isReplaceable(",
            "inline fun isPushable("
        )) {
            assertTrue(needle, piston.contains(needle))
        }
        val rail = source("Rail.kt")
        for (needle in listOf(
            "inline fun connections(",
            "inline fun connectsTo(",
            "inline fun withShape(",
            "@PublishedApi internal inline fun curveShape("
        )) {
            assertTrue(needle, rail.contains(needle))
        }
        assertTrue(abs(1f - 1f) == 0f)
    }
}
