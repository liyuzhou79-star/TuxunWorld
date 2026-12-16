package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.9.0 stage 9 loop, natural harmony part four
 * (generator v21, new saves only): forest-floor
 * litter, pebble strand and heath patches. Biome
 * identity stays the v17-v20 field. Plus the
 * riparian-once audit, editLag window reset and
 * two-thread edit lane.
 */
class V490Test {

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
    fun litterFlatMoistShaded() {
        assertEquals(
            0f, Nature21.litterChance(2, 1f, 0f), 0f
        )
        assertTrue(
            Nature21.litterChance(0, 1f, 0f) > 0.25f
        )
        assertTrue(
            Nature21.litterChance(1, 1f, 0f) >
                Nature21.litterChance(1, 0f, 1f)
        )
        assertTrue(
            Nature21.litterChance(0, 1f, 0f) <= 0.28f
        )
    }

    @Test
    fun pebbleStrandLowDryOnly() {
        val sea = 15
        assertEquals(
            0f, Nature21.pebbleChance(sea, sea, 0f), 0f
        )
        assertEquals(
            0f, Nature21.pebbleChance(sea + 3, sea, 0f), 0f
        )
        assertTrue(
            Nature21.pebbleChance(sea + 1, sea, 0f) >
                Nature21.pebbleChance(sea + 1, sea, 1f)
        )
        assertTrue(
            Nature21.pebbleChance(sea + 1, sea, 0f) >
                Nature21.pebbleChance(sea + 2, sea, 0f)
        )
        assertTrue(
            Nature21.pebbleChance(sea + 1, sea, 0f) <= 0.22f
        )
    }

    @Test
    fun heathHighCoolWetOnly() {
        val sea = 15
        assertEquals(
            0f,
            Nature21.heathChance(sea + 10, sea, 0.2f, 1f),
            0f
        )
        assertEquals(
            0f,
            Nature21.heathChance(sea + 30, sea, 0.55f, 1f),
            0f
        )
        assertTrue(
            Nature21.heathChance(sea + 30, sea, 0.2f, 1f) >
                Nature21.heathChance(sea + 14, sea, 0.2f, 1f)
        )
        assertTrue(
            Nature21.heathChance(sea + 30, sea, 0.2f, 1f) >
                Nature21.heathChance(sea + 30, sea, 0.2f, 0f)
        )
        assertTrue(
            Nature21.heathChance(sea + 60, sea, 0f, 1f) <=
                0.20f
        )
    }

    @Test
    fun samplingBiomeFieldUnchangedSurfaceGraded() {
        val old = World(
            490490L, generatorVersion = 20, exaggerated = true
        )
        val fresh = World(
            490490L, generatorVersion = 21, exaggerated = true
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
        println("V490 land=$land surfaceDiff=$surfaceDiff")
        assertTrue("land=$land", land > 8000)
        assertTrue("surfaceDiff=$surfaceDiff", surfaceDiff > 5)
        assertTrue(surfaceDiff < land / 3)
    }

    @Test
    fun chunkDeterministicAndWiring() {
        val a = World(490491L, generatorVersion = 21)
        val b = World(490491L, generatorVersion = 21)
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
        assertTrue(src("World.kt").contains("Nature21."))
        assertTrue(src("World.kt").contains("riparianV"))
        assertTrue(
            src("Survival.kt").contains("object Nature21")
        )
        // Edit lane: two threads, per-window lag max.
        val renderer = src("Renderer.kt")
        assertTrue(renderer.contains("newFixedThreadPool(2)"))
        assertTrue(renderer.contains("editLagMaxMs = 0L"))
        assertEquals(
            20,
            SaveStore.decodeMeta("generatorVersion=20\n")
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
        assertTrue(gradle.contains("versionCode = 276"))
        assertTrue(gradle.contains("versionName = \"6.125.0\""))
    }
}
