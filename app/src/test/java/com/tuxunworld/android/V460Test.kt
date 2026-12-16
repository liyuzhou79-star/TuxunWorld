package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.6.0 stage 9 loop, natural harmony part two
 * (generator v19, new saves only): slope aspect grades
 * snow, moisture and planting; ground cover follows
 * moisture/riverbank/aspect; reed fringe on low banks.
 * Biome identity stays the v17/v18 field. Plus the
 * far-surface climate-once audit (exact values).
 */
class V460Test {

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

    @Test
    fun aspectMonotoneAndFlatExact() {
        // Flat ground is exactly neutral everywhere.
        assertEquals(0.5f, Nature19.sunlit(0, 0), 0f)
        assertEquals(1f, Nature19.snowFactor(0.5f), 0f)
        assertEquals(0f, Nature19.moistureDelta(0.5f), 0f)
        assertEquals(
            0.42f, Nature19.adjustedMoisture(0.42f, 0.5f), 0f
        )
        // South-facing (height falls toward +Z) is
        // sunlit; north-facing is shaded; monotone.
        var prev = -1f
        for (drop in -6..6) {
            val s = Nature19.sunlit(0, drop)
            assertTrue("drop $drop", s > prev)
            assertTrue(s in 0f..1f)
            prev = s
        }
        assertTrue(Nature19.sunlit(0, 4) > 0.7f)
        assertTrue(Nature19.sunlit(0, -4) < 0.3f)
        // East/west is the smaller term.
        assertTrue(
            Nature19.sunlit(6, 0) - 0.5f <
                Nature19.sunlit(0, 6) - 0.5f
        )
        // Shaded slopes keep snow and moisture; sunlit
        // slopes shed both. Monotone in sunlit.
        var prevSnow = Float.MAX_VALUE
        var prevMoist = Float.MAX_VALUE
        for (i in 0..10) {
            val s = i / 10f
            assertTrue(Nature19.snowFactor(s) < prevSnow)
            assertTrue(Nature19.moistureDelta(s) < prevMoist)
            prevSnow = Nature19.snowFactor(s)
            prevMoist = Nature19.moistureDelta(s)
        }
        assertEquals(1.4f, Nature19.snowFactor(0f), 0.001f)
        assertEquals(0.6f, Nature19.snowFactor(1f), 0.001f)
        // Adjusted moisture stays capped.
        assertEquals(
            1f, Nature19.adjustedMoisture(0.99f, 0f), 0f
        )
        assertEquals(
            0f, Nature19.adjustedMoisture(0.01f, 1f), 0f
        )
    }

    @Test
    fun groundBonusBoundedAndOrdered() {
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        for (mi in 0..10) for (si in 0..10) for (ri in 0..4) {
            val b = Nature19.groundBonus(
                mi / 10f, si / 10f, ri / 4f
            )
            assertTrue(b in -0.05f..0.09f)
            if (b < lo) lo = b
            if (b > hi) hi = b
        }
        // Wet shaded riverbank grows denser cover than
        // dry sunlit inland, by a visible margin.
        val wetBank = Nature19.groundBonus(0.9f, 0.1f, 1f)
        val drySlope = Nature19.groundBonus(0.1f, 0.9f, 0f)
        assertTrue(wetBank > drySlope + 0.08f)
        assertTrue(hi > 0.05f && lo < -0.02f)
    }

    @Test
    fun reedFringeOnlyOnLowBanks() {
        val sea = World.SEA
        // In the band: positive, wetter is stronger.
        val dry = Nature19.reedFringe(0.36f, sea + 1, sea, 0.2f)
        val wet = Nature19.reedFringe(0.36f, sea + 1, sea, 0.9f)
        assertTrue(dry > 0f && wet > dry)
        // Outside height or river band: exactly zero.
        assertEquals(
            0f, Nature19.reedFringe(0.36f, sea + 3, sea, 0.9f), 0f
        )
        assertEquals(
            0f, Nature19.reedFringe(0.36f, sea - 1, sea, 0.9f), 0f
        )
        assertEquals(
            0f, Nature19.reedFringe(0.05f, sea + 1, sea, 0.9f), 0f
        )
        assertEquals(
            0f, Nature19.reedFringe(0.8f, sea + 1, sea, 0.9f), 0f
        )
    }

    @Test
    fun samplingBiomeFieldUnchangedSurfaceGraded() {
        val old = World(
            460460L, generatorVersion = 18, exaggerated = true
        )
        val fresh = World(
            460460L, generatorVersion = 19, exaggerated = true
        )
        var land = 0
        var surfaceDiff = 0
        val step = 32
        val n = 192
        for (gz in 0 until n) {
            for (gx in 0 until n) {
                val x = gx * step - 2560
                val z = gz * step - 2560
                val h = fresh.terrainHeight(x, z)
                if (h < fresh.seaLevel) continue
                // Biome field identical to v18.
                assertEquals(
                    old.displayBiomeAt(x, z),
                    fresh.displayBiomeAt(x, z)
                )
                land++
                if (fresh.surfaceBlockAt(x, z, h) !=
                    old.surfaceBlockAt(x, z, h)
                ) {
                    surfaceDiff++
                }
            }
        }
        println("V460 land=$land surfaceDiff=$surfaceDiff")
        assertTrue("land=$land", land > 8000)
        // Aspect grading is real but not a repaint.
        assertTrue("surfaceDiff=$surfaceDiff", surfaceDiff > 10)
        assertTrue(surfaceDiff < land / 3)
    }

    @Test
    fun chunkDeterministicAndWiring() {
        val a = World(460461L, generatorVersion = 19)
        val b = World(460461L, generatorVersion = 19)
        val spawn = a.spawnBlock()
        val cx = a.chunkXOf(spawn[0])
        val cz = a.chunkZOf(spawn[2])
        a.ensureChunk(cx, cz)
        b.ensureChunk(cx, cz)
        var checked = 0
        for (lx in 0 until 16 step 3) {
            for (lz in 0 until 16 step 3) {
                val x = cx * 16 + lx
                val z = cz * 16 + lz
                val h = a.terrainHeight(x, z)
                for (y in listOf(h - 2, h, h + 1, h + 4)) {
                    if (y in 0 until World.HEIGHT) {
                        assertEquals(
                            a.get(x, y, z), b.get(x, y, z)
                        )
                        checked++
                    }
                }
            }
        }
        assertTrue(checked > 50)
        // Generator v19 wiring: new saves, save clamp,
        // LAN clamp; old generator values preserved.
        assertTrue(
            src("MainActivity.kt")
                .contains("generatorVersion = 37")
        )
        assertTrue(
            src("SaveStore.kt").contains("coerceIn(1, 37)")
        )
        assertTrue(src("Lan.kt").contains("coerceIn(1, 37)"))
        assertTrue(src("World.kt").contains("Nature19."))
        assertTrue(
            src("Survival.kt").contains("object Nature19")
        )
        assertEquals(
            18,
            SaveStore.decodeMeta("generatorVersion=18\n")
                .generatorVersion
        )
        assertEquals(
            37,
            SaveStore.decodeMeta("generatorVersion=99\n")
                .generatorVersion
        )
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 280"))
        assertTrue(gradle.contains("versionName = \"6.129.0\""))
    }
}
