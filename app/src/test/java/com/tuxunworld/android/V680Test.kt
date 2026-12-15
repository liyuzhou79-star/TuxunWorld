package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.8.0 Iceland real-Earth template mode. */
class V680Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path), File("../$path"), File("repo/$path"),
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
    fun templateSamplingAndMapping() {
        val w = EarthTemplate.WIDTH
        val h = EarthTemplate.HEIGHT
        val heights = ByteArray(w * h)
        val biomes = ByteArray(w * h)
        fun set(x: Int, z: Int, hv: Int, code: Int) {
            val i = (z + h / 2) * w + (x + w / 2)
            heights[i] = hv.toByte()
            biomes[i] = code.toByte()
        }
        // South-coast grassland spawn, glacier, lake.
        set(EarthTemplate.SPAWN_X, EarthTemplate.SPAWN_Z, 40, 2)
        set(0, 0, 200, 5)
        set(100, 100, 30, 9)
        EarthTemplate.injectForTest(heights, biomes)
        try {
            assertEquals(
                Survival.Biome.GRASSLAND,
                EarthTemplate.biomeAt(
                    EarthTemplate.SPAWN_X, EarthTemplate.SPAWN_Z
                )
            )
            assertTrue(
                EarthTemplate.heightAt(
                    EarthTemplate.SPAWN_X, EarthTemplate.SPAWN_Z
                ) > World.SEA
            )
            assertEquals(
                Survival.Biome.GLACIER,
                EarthTemplate.biomeAt(0, 0)
            )
            assertTrue(EarthTemplate.heightAt(0, 0) > 150)
            assertEquals(
                World.SEA - 2, EarthTemplate.heightAt(100, 100)
            )
            // Outside the template: ocean forever.
            assertEquals(0, EarthTemplate.codeAt(99999, 99999))
            assertTrue(
                EarthTemplate.heightAt(99999, 99999) < World.SEA
            )
            assertEquals(
                Survival.Biome.BLACK_SAND,
                EarthTemplate.biomeForCode(1)
            )
            assertEquals(
                Survival.Biome.OAK_FOREST,
                EarthTemplate.biomeForCode(11)
            )
        } finally {
            EarthTemplate.clearForTest()
        }
    }

    @Test
    fun worldEarthWiringAndAssets() {
        val world = src("World.kt")
        assertTrue(world.contains("EarthTemplate.heightAt"))
        assertTrue(world.contains("EarthTemplate.biomeAt"))
        assertTrue(world.contains("!isEarth"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("模板库"))
        assertTrue(src("TemplateLibrary.kt").contains("iceland_preview.png"))
        assertTrue(main.contains("ensureEarthLoaded"))
        val save = src("SaveStore.kt")
        assertTrue(save.contains("earthTemplate"))
        val credits = repoFile("CREDITS.md").readText()
        assertTrue(credits.contains("Natural Earth"))
        assertTrue(credits.contains("Terrarium"))
        val heightAsset = repoFile(
            "app/src/main/assets/earth/iceland_height"
        )
        val biomeAsset = repoFile(
            "app/src/main/assets/earth/iceland_biome"
        )
        assertTrue(heightAsset.length() > 1_000_000)
        assertTrue(biomeAsset.length() > 100_000)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 167"))
        assertTrue(gradle.contains("versionName = \"6.16.0\""))
    }
}
