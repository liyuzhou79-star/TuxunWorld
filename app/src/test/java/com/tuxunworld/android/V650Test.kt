package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v6.5.0 generator scale rebalance (generator v36,
 * new saves only): patches shrink so survival can
 * walk out of snow/desert country, extreme and high
 * biomes yield, rare biomes gain.
 */
class V650Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path),
            File("../$path"),
            File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    private fun src(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    private class Sample(
        val medianRun: Float,
        val meanRun: Float,
        val p90Run: Float,
        val extremeShare: Float,
        val present: Int,
        val badEdges: Int,
        val land: Int
    )

    private fun sample(gen: Int): Sample {
        val counts = HashMap<Survival.Biome, Int>()
        var land = 0
        var badEdges = 0
        val runs = ArrayList<Int>()
        val incompat = Ecology32.INCOMPATIBLE.toSet()
        for (seed in longArrayOf(650650L, 1234567L, 20261216L)) {
            val w = World(
                seed, generatorVersion = gen,
                exaggerated = true
            )
            val step = 32
            val n = 160
            var prevRow = arrayOfNulls<Survival.Biome>(n)
            for (gz in 0 until n) {
                val row = arrayOfNulls<Survival.Biome>(n)
                var runBiome: Survival.Biome? = null
                var runLen = 0
                for (gx in 0 until n) {
                    val x = gx * step - 2560
                    val z = gz * step - 2560
                    if (w.terrainHeight(x, z) < w.seaLevel) {
                        if (runLen > 0) runs.add(runLen * step)
                        runBiome = null; runLen = 0
                        continue
                    }
                    val b = w.biomeAt(x, z)
                    row[gx] = b
                    counts[b] = (counts[b] ?: 0) + 1
                    land++
                    if (b == runBiome) {
                        runLen++
                    } else {
                        if (runLen > 0) runs.add(runLen * step)
                        runBiome = b; runLen = 1
                    }
                    val left = if (gx > 0) row[gx - 1] else null
                    if (left != null && left != b &&
                        (left to b) in incompat
                    ) {
                        badEdges++
                    }
                    val up = prevRow[gx]
                    if (up != null && up != b &&
                        (up to b) in incompat
                    ) {
                        badEdges++
                    }
                }
                if (runLen > 0) runs.add(runLen * step)
                prevRow = row
            }
        }
        runs.sort()
        val extreme = listOf(
            Survival.Biome.SNOW, Survival.Biome.GLACIER,
            Survival.Biome.DESERT
        ).sumOf { counts[it] ?: 0 }
        return Sample(
            medianRun = if (runs.isEmpty()) 0f
            else runs[runs.size / 2].toFloat(),
            meanRun = if (runs.isEmpty()) 0f
            else runs.average().toFloat(),
            p90Run = if (runs.isEmpty()) 0f
            else runs[(runs.size * 9) / 10].toFloat(),
            extremeShare = extreme * 100f / maxOf(1, land),
            present = counts.count { it.value > 20 },
            badEdges = badEdges,
            land = land
        )
    }

    @Test
    fun patchesShrinkAndExtremesYield() {
        val old = sample(35)
        val new = sample(36)
        println(
            "V650 old run=${old.medianRun} " +
                "extreme=${old.extremeShare} " +
                "present=${old.present} land=${old.land}"
        )
        println(
            "V650 new run=${new.medianRun} " +
                "extreme=${new.extremeShare} " +
                "present=${new.present} land=${new.land}"
        )
        assertTrue("land=${new.land}", new.land > 20000)
        // Survival can walk out: median same-biome run
        // shrinks materially vs v35.
        assertTrue(
            "meanRun ${old.meanRun} -> ${new.meanRun}",
            new.meanRun < old.meanRun * 0.85f
        )
        assertTrue(
            "p90Run ${old.p90Run} -> ${new.p90Run}",
            new.p90Run <= old.p90Run
        )
        // Snow/glacier/desert yield land.
        assertTrue(
            "extreme ${old.extremeShare} -> " +
                "${new.extremeShare}",
            new.extremeShare < old.extremeShare
        )
        // Diversity does not collapse, borders stay clean.
        assertTrue(
            "present ${old.present} -> ${new.present}",
            new.present >= old.present - 2
        )
        assertEquals(0, new.badEdges)
    }

    @Test
    fun v36AdjustDirection() {
        assertTrue(
            Ecology32.v36Adjust(Survival.Biome.SNOW) > 0f
        )
        assertTrue(
            Ecology32.v36Adjust(Survival.Biome.DESERT) > 0f
        )
        assertTrue(
            Ecology32.v36Adjust(Survival.Biome.MEADOW) > 0f
        )
        assertTrue(
            Ecology32.v36Adjust(Survival.Biome.CHERRY) < 0f
        )
        assertTrue(
            Ecology32.v36Adjust(
                Survival.Biome.FLOWER_PLAINS
            ) < 0f
        )
        assertEquals(
            0f, Ecology32.v36Adjust(Survival.Biome.PLAINS), 0f
        )
    }

    @Test
    fun versionPins650() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 613"))
        assertTrue(gradle.contains("versionName = \"6.462.0\""))
        assertTrue(
            src("MainActivity.kt")
                .contains("generatorVersion = 65")
        )
        assertTrue(src("SaveStore.kt").contains("coerceIn(1, 65)"))
        assertTrue(src("Lan.kt").contains("coerceIn(1, 65)"))
        val world = src("World.kt")
        assertTrue(world.contains("generatorVersion >= 36 -> 0.00030f"))
        assertTrue(world.contains("generatorVersion >= 36 -> 512"))
    }
}
