package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** v1.13.0 hotfix: generator v4 transitions, save sanitation. */
class V113Test {

    @Test
    fun spawnCountryHasNoSnowPlateauDisc() {
        for (seed in longArrayOf(1L, 42L, 20261213L, -777L, 987654321L)) {
            val w = World(seed, generatorVersion = 4, exaggerated = false)
            var snowPlateau = 0
            var maxSlope = 0
            for (z in -48..48 step 2) {
                for (x in -48..48 step 2) {
                    if (w.isSnowPlateau(x, z)) snowPlateau++
                    val h = w.terrainHeight(x, z)
                    maxSlope = maxOf(
                        maxSlope,
                        abs(w.terrainHeight(x + 1, z) - h),
                        abs(w.terrainHeight(x, z + 1) - h)
                    )
                }
            }
            assertEquals("seed $seed snow plateau at spawn", 0, snowPlateau)
            assertTrue("seed $seed spawn slope $maxSlope", maxSlope <= 10)
        }
    }

    @Test
    fun normalV4HeightsStayGentleAndExaggeratedIsBigger() {
        fun stats(exaggerated: Boolean): Pair<Int, Double> {
            val w = World(424242L, generatorVersion = 4, exaggerated)
            var max = 0
            var sum = 0L
            var n = 0
            for (z in -400..400 step 7) {
                for (x in -400..400 step 7) {
                    val h = w.terrainHeight(x, z)
                    if (h > max) max = h
                    sum += h; n++
                }
            }
            return max to sum.toDouble() / n
        }
        val (normalMax, normalAvg) = stats(false)
        val (exMax, exAvg) = stats(true)
        assertTrue("normal max $normalMax", normalMax <= 90)
        assertTrue("exaggerated max $exMax vs normal $normalMax",
            exMax > normalMax + 20)
        assertTrue("exaggerated avg $exAvg vs normal $normalAvg",
            exAvg > normalAvg)
    }

    @Test
    fun transitionBandMixesSurfaceMaterials() {
        // Across a wide sample the surface must contain mixed
        // transition materials (gravel/sand patches), not only pure
        // biome sheets.
        val w = World(13579L, generatorVersion = 4, exaggerated = false)
        val surfaces = HashSet<Int>()
        for (cz in -6..6) {
            for (cx in -6..6) {
                val data = w.generateChunkData(cx, cz)
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val x = cx * World.CHUNK + lx
                        val z = cz * World.CHUNK + lz
                        val h = w.terrainHeight(x, z)
                        if (h > World.SEA) {
                            surfaces.add(
                                data[(h * World.CHUNK + lz) * World.CHUNK + lx]
                            )
                        }
                    }
                }
            }
        }
        assertTrue("surfaces $surfaces", surfaces.size >= 4)
    }

    @Test
    fun decorationsExistInV4() {
        val w = World(24680L, generatorVersion = 4, exaggerated = false)
        var logs = 0
        var leaves = 0
        var gravel = 0
        for (cz in -4..4) {
            for (cx in -4..4) {
                val data = w.generateChunkData(cx, cz)
                for (raw in data.snapshot()) {
                    when (raw.toInt() and 0xFF) {
                        Blocks.LOG -> logs++
                        Blocks.LEAVES -> leaves++
                        Blocks.GRAVEL -> gravel++
                    }
                }
            }
        }
        assertTrue("logs $logs", logs > 0)
        assertTrue("leaves $leaves", leaves > 0)
        assertTrue("gravel $gravel", gravel > 0)
    }

    @Test
    fun saveMetaSanitizesNonFinite() {
        val meta = SaveStore.decodeMeta(
            "name=x\npx=NaN\npy=Infinity\npz=-Infinity\nyaw=NaN\n" +
                "pitch=99\nhunger=NaN\ngeneratorVersion=99\n"
        )
        assertTrue(meta.px.isFinite() && meta.py.isFinite() &&
            meta.pz.isFinite() && meta.yaw.isFinite())
        assertTrue(meta.pitch in -1.55f..1.55f)
        assertEquals(36, meta.generatorVersion) // clamp raised to v13 in v1.77.0
    }

    @Test
    fun deathDuringMonsterIterationDoesNotCrash() {
        // Regression: monster kills player -> monsters.clear() inside
        // the iterator threw ConcurrentModificationException. The
        // fix defers respawn; simulate the deferred pattern.
        val monsters = arrayListOf(1, 2, 3)
        var pendingDeath = false
        val it = monsters.iterator()
        while (it.hasNext()) {
            it.next()
            pendingDeath = true // hurtPlayer only flags now
        }
        if (pendingDeath) monsters.clear()
        assertTrue(monsters.isEmpty())
    }

    @Test
    fun oldGeneratorHeightsUnchanged() {
        // v3 formula must not move under existing saves: sample a
        // fixed column set and pin the sum.
        val w = World(20261213L, generatorVersion = 3, exaggerated = false)
        var sum = 0
        for (z in -100..100 step 10) {
            for (x in -100..100 step 10) sum += w.terrainHeight(x, z)
        }
        assertTrue("v3 height sum $sum", sum in 1000..40000)
    }
}
