package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.7.0 stage 9 loop, natural harmony part three
 * (generator v20, new saves only): scree aprons, frost
 * hollows, floodplain silt and alpine bloom. Biome
 * identity stays the v17-v19 field. Plus the column
 * natureSnow gating audit (exact values).
 */
class V470Test {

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
    fun screeMonotoneAndGated() {
        val sea = 15
        // Flat and low ground never grow scree.
        assertEquals(
            0f, Nature20.screeChance(0, sea + 40, sea, 0f), 0f
        )
        assertEquals(
            0f, Nature20.screeChance(4, sea + 6, sea, 0f), 0f
        )
        // Steeper, higher, drier: more scree. Monotone.
        var prev = -1f
        for (slope in 1..4) {
            val c = Nature20.screeChance(
                slope, sea + 30, sea, 0.4f
            )
            assertTrue("slope $slope", c > prev)
            assertTrue(c in 0f..0.45f)
            prev = c
        }
        assertTrue(
            Nature20.screeChance(3, sea + 30, sea, 0.4f) >
                Nature20.screeChance(3, sea + 8, sea, 0.4f)
        )
        assertTrue(
            Nature20.screeChance(3, sea + 30, sea, 0f) >
                Nature20.screeChance(3, sea + 30, sea, 1f)
        )
    }

    @Test
    fun frostHollowColdLowOnly() {
        val sea = 15
        assertTrue(
            Nature20.frostHollow(0.2f, sea + 3, sea) > 0.2f
        )
        // Warm, shoreline and high ground: exactly 0.
        assertEquals(
            0f, Nature20.frostHollow(0.42f, sea + 3, sea), 0f
        )
        assertEquals(
            0f, Nature20.frostHollow(0.6f, sea + 3, sea), 0f
        )
        assertEquals(
            0f, Nature20.frostHollow(0.2f, sea + 1, sea), 0f
        )
        assertEquals(
            0f, Nature20.frostHollow(0.2f, sea + 10, sea), 0f
        )
        // Colder pools more frost; bounded.
        assertTrue(
            Nature20.frostHollow(0.1f, sea + 3, sea) >
                Nature20.frostHollow(0.35f, sea + 3, sea)
        )
        assertTrue(
            Nature20.frostHollow(0f, sea + 3, sea) <= 0.5f
        )
    }

    @Test
    fun siltAndBloom() {
        // Flat floodplain is silt-rich; steep banks keep
        // the v18 mix exactly.
        assertEquals(0.45f, Nature20.siltChance(3, 1f), 0f)
        assertEquals(0.45f, Nature20.siltChance(0, 0f), 0f)
        assertTrue(Nature20.siltChance(1, 1f) > 0.75f)
        assertTrue(Nature20.siltChance(0, 1f) <= 0.8f)
        // Alpine bloom: low meadows 0, high wet meadows
        // up to the +0.05 bound.
        val sea = 15
        assertEquals(
            0f, Nature20.alpineBloom(sea + 14, sea, 1f), 0f
        )
        assertTrue(
            Nature20.alpineBloom(sea + 30, sea, 1f) > 0.04f
        )
        assertTrue(
            Nature20.alpineBloom(sea + 60, sea, 1f) <= 0.05f
        )
        assertTrue(
            Nature20.alpineBloom(sea + 30, sea, 1f) >
                Nature20.alpineBloom(sea + 30, sea, 0f)
        )
    }

    @Test
    fun samplingBiomeFieldUnchangedSurfaceGraded() {
        val old = World(
            470470L, generatorVersion = 19, exaggerated = true
        )
        val fresh = World(
            470470L, generatorVersion = 20, exaggerated = true
        )
        var land = 0
        var surfaceDiff = 0
        val step = 16
        val n = 256
        for (gz in 0 until n) {
            for (gx in 0 until n) {
                val x = gx * step - 2048
                val z = gz * step - 2048
                val h = fresh.terrainHeight(x, z)
                if (h < fresh.seaLevel) continue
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
        println("V470 land=$land surfaceDiff=$surfaceDiff")
        assertTrue("land=$land", land > 8000)
        assertTrue("surfaceDiff=$surfaceDiff", surfaceDiff > 5)
        assertTrue(surfaceDiff < land / 3)
    }

    @Test
    fun chunkDeterministicAndWiring() {
        val a = World(470471L, generatorVersion = 20)
        val b = World(470471L, generatorVersion = 20)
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
        assertTrue(
            src("MainActivity.kt")
                .contains("generatorVersion = 37")
        )
        assertTrue(
            src("SaveStore.kt").contains("coerceIn(1, 37)")
        )
        assertTrue(src("Lan.kt").contains("coerceIn(1, 37)"))
        assertTrue(src("World.kt").contains("Nature20."))
        assertTrue(
            src("Survival.kt").contains("object Nature20")
        )
        assertEquals(
            19,
            SaveStore.decodeMeta("generatorVersion=19\n")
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
        assertTrue(gradle.contains("versionCode = 267"))
        assertTrue(gradle.contains("versionName = \"6.116.0\""))
    }
}
