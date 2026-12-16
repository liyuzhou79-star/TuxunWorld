package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v5.1.0 stage 9 loop, natural harmony part six
 * (generator v23, new saves only): bamboo humus,
 * flower-plain loam and stone-forest crevice soil.
 * Biome identity stays the v17-v22 field. Plus the
 * hash-gate audit (frost hollow and far scree cheap
 * gates before patch hashes, values unchanged).
 */
class V510Test {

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
    fun bambooFlatMoistShaded() {
        assertEquals(
            0f, Nature23.bambooHumusChance(2, 1f, 0f), 0f
        )
        assertTrue(
            Nature23.bambooHumusChance(0, 1f, 0f) > 0.25f
        )
        assertTrue(
            Nature23.bambooHumusChance(1, 1f, 0f) >
                Nature23.bambooHumusChance(1, 0f, 1f)
        )
        assertTrue(
            Nature23.bambooHumusChance(0, 1f, 0f) <= 0.28f
        )
    }

    @Test
    fun flowerLoamFlatMildMoist() {
        assertEquals(
            0f,
            Nature23.flowerLoamChance(2, 0.55f, 1f), 0f
        )
        assertEquals(
            0f,
            Nature23.flowerLoamChance(0, 0.34f, 1f), 0f
        )
        assertEquals(
            0f,
            Nature23.flowerLoamChance(0, 0.76f, 1f), 0f
        )
        assertTrue(
            Nature23.flowerLoamChance(0, 0.55f, 1f) >
                Nature23.flowerLoamChance(0, 0.55f, 0f)
        )
        assertTrue(
            Nature23.flowerLoamChance(0, 0.55f, 1f) >
                Nature23.flowerLoamChance(0, 0.40f, 1f)
        )
        assertTrue(
            Nature23.flowerLoamChance(0, 0.55f, 1f) <=
                0.24f
        )
    }

    @Test
    fun stoneCreviceGentleMoist() {
        assertEquals(
            0f, Nature23.stoneCreviceChance(3, 1f), 0f
        )
        assertEquals(
            0f, Nature23.stoneCreviceChance(0, 0.2f), 0f
        )
        assertTrue(
            Nature23.stoneCreviceChance(0, 1f) >
                Nature23.stoneCreviceChance(2, 1f)
        )
        assertTrue(
            Nature23.stoneCreviceChance(1, 1f) >
                Nature23.stoneCreviceChance(1, 0.5f)
        )
        assertTrue(
            Nature23.stoneCreviceChance(0, 1f) <= 0.22f
        )
    }

    @Test
    fun samplingBiomeFieldUnchangedSurfaceGraded() {
        var land = 0
        var surfaceDiff = 0
        val step = 16
        val n = 128
        for (seed in longArrayOf(
            510510L, 500501L, 12345L, 777L,
            20261215L, 31415926L, 42L, 987654L,
            2026L, 555L, 8888L, 271828L
        )) {
            val old = World(
                seed, generatorVersion = 22,
                exaggerated = true
            )
            val fresh = World(
                seed, generatorVersion = 23,
                exaggerated = true
            )
            for (gz in 0 until n) {
                for (gx in 0 until n) {
                    val x = gx * step - 1024
                    val z = gz * step - 1024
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
            if (surfaceDiff > 20) break
        }
        println("V510 land=$land surfaceDiff=$surfaceDiff")
        assertTrue("land=$land", land > 4000)
        assertTrue("surfaceDiff=$surfaceDiff", surfaceDiff > 5)
        assertTrue(surfaceDiff < land / 3)
    }

    @Test
    fun chunkDeterministicAndWiring() {
        val a = World(510510L, generatorVersion = 23)
        val b = World(510510L, generatorVersion = 23)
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
        assertTrue(src("World.kt").contains("Nature23."))
        assertTrue(
            src("Survival.kt").contains("object Nature23")
        )
        assertEquals(
            22,
            SaveStore.decodeMeta("generatorVersion=22\n")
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
        assertTrue(gradle.contains("versionCode = 278"))
        assertTrue(gradle.contains("versionName = \"6.127.0\""))
    }
}
