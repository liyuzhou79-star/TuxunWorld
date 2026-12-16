package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v5.0.0 stage 9 loop, natural harmony part five
 * (generator v22, new saves only): conifer moss,
 * savanna dry-season soil and tundra stone
 * polygons. Biome identity stays the v17-v21
 * field. Plus the hash-gate audit (cheap gates
 * before patch hashes, values unchanged).
 */
class V500Test {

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
    fun mossFlatMoistShaded() {
        assertEquals(
            0f, Nature22.mossChance(2, 1f, 0f), 0f
        )
        assertTrue(
            Nature22.mossChance(0, 1f, 0f) > 0.27f
        )
        assertTrue(
            Nature22.mossChance(1, 1f, 0f) >
                Nature22.mossChance(1, 0f, 1f)
        )
        assertTrue(
            Nature22.mossChance(0, 1f, 0f) <= 0.30f
        )
    }

    @Test
    fun steppeSoilHotFlatMidMoisture() {
        assertEquals(
            0f,
            Nature22.steppeSoilChance(2, 0.9f, 0.35f), 0f
        )
        assertEquals(
            0f,
            Nature22.steppeSoilChance(0, 0.54f, 0.35f), 0f
        )
        assertTrue(
            Nature22.steppeSoilChance(0, 0.9f, 0.35f) >
                Nature22.steppeSoilChance(0, 0.9f, 1f)
        )
        assertTrue(
            Nature22.steppeSoilChance(0, 0.9f, 0.35f) >
                Nature22.steppeSoilChance(0, 0.6f, 0.35f)
        )
        assertTrue(
            Nature22.steppeSoilChance(0, 1f, 0.35f) <=
                0.24f
        )
    }

    @Test
    fun tundraPolygonHighCoolDry() {
        val sea = 15
        assertEquals(
            0f,
            Nature22.tundraPolygonChance(
                sea + 4, sea, 0.1f, 0f
            ),
            0f
        )
        assertEquals(
            0f,
            Nature22.tundraPolygonChance(
                sea + 30, sea, 0.45f, 0f
            ),
            0f
        )
        assertTrue(
            Nature22.tundraPolygonChance(
                sea + 30, sea, 0.1f, 0f
            ) > Nature22.tundraPolygonChance(
                sea + 8, sea, 0.1f, 0f
            )
        )
        assertTrue(
            Nature22.tundraPolygonChance(
                sea + 30, sea, 0.1f, 0f
            ) > Nature22.tundraPolygonChance(
                sea + 30, sea, 0.1f, 1f
            )
        )
        assertTrue(
            Nature22.tundraPolygonChance(
                sea + 60, sea, 0f, 0f
            ) <= 0.26f
        )
    }

    @Test
    fun samplingBiomeFieldUnchangedSurfaceGraded() {
        // Target biomes form large patches, so one
        // seed's window may hold none of them: sample
        // several seeds and stop once the graded
        // surface difference is proven.
        var land = 0
        var surfaceDiff = 0
        val step = 16
        val n = 128
        for (seed in longArrayOf(
            490490L, 500501L, 12345L, 777L,
            20261215L, 31415926L, 42L, 987654L
        )) {
            val old = World(
                seed, generatorVersion = 21,
                exaggerated = true
            )
            val fresh = World(
                seed, generatorVersion = 22,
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
        println("V500 land=$land surfaceDiff=$surfaceDiff")
        assertTrue("land=$land", land > 4000)
        assertTrue("surfaceDiff=$surfaceDiff", surfaceDiff > 5)
        assertTrue(surfaceDiff < land / 3)
    }

    @Test
    fun chunkDeterministicAndWiring() {
        val a = World(500501L, generatorVersion = 22)
        val b = World(500501L, generatorVersion = 22)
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
        assertTrue(src("World.kt").contains("Nature22."))
        assertTrue(
            src("Survival.kt").contains("object Nature22")
        )
        assertEquals(
            21,
            SaveStore.decodeMeta("generatorVersion=21\n")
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
        assertTrue(gradle.contains("versionCode = 271"))
        assertTrue(gradle.contains("versionName = \"6.120.0\""))
    }
}
