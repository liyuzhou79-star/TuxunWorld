package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.1.0 roadmap stage 6 quality-asset batch: true-colour
 * realistic atlas (same size, CC0 ambientCG bases),
 * per-cell shader variation, biome/night/underground
 * ambience loops and rotating original music, streamed
 * so the Java heap does not grow.
 */
class V410Test {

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
    fun everyBiomePicksAKnownLoop() {
        var checked = 0
        for (biome in Survival.Biome.entries) {
            for (night in listOf(false, true)) {
                val choice = Ambience.choose(
                    biome, night, underground = false,
                    inWater = false, dimension = false,
                    weatherKind = 0
                )
                assertTrue(choice.loop, choice.loop in Ambience.LOOPS)
                assertTrue(choice.gain in 0.1f..1f)
                checked++
            }
        }
        assertEquals(Survival.Biome.entries.size * 2, checked)
        assertEquals(32, Survival.Biome.entries.size)
    }

    @Test
    fun biomeGroupsAndNightSwap() {
        fun loop(b: Survival.Biome, night: Boolean = false) =
            Ambience.choose(b, night, false, false, false, 0).loop
        assertEquals(Ambience.FOREST_DAY, loop(Survival.Biome.PLAINS))
        assertEquals(
            Ambience.FOREST_NIGHT,
            loop(Survival.Biome.PLAINS, night = true)
        )
        assertEquals(
            Ambience.FOREST_NIGHT,
            loop(Survival.Biome.OAK_FOREST, night = true)
        )
        assertEquals(Ambience.JUNGLE, loop(Survival.Biome.RAINFOREST))
        assertEquals(Ambience.JUNGLE, loop(Survival.Biome.BAMBOO))
        assertEquals(Ambience.DESERT, loop(Survival.Biome.DESERT))
        assertEquals(Ambience.DESERT, loop(Survival.Biome.GOBI))
        assertEquals(Ambience.DESERT, loop(Survival.Biome.SALT_FLAT))
        assertEquals(Ambience.SNOW, loop(Survival.Biome.GLACIER))
        assertEquals(Ambience.SNOW, loop(Survival.Biome.TUNDRA))
        assertEquals(Ambience.OCEAN, loop(Survival.Biome.REEF))
        assertEquals(Ambience.SWAMP, loop(Survival.Biome.SWAMP))
        assertEquals(Ambience.SWAMP, loop(Survival.Biome.WETLAND))
        assertEquals(Ambience.CAVE, loop(Survival.Biome.CRYSTAL_CAVE))
        assertEquals(
            Ambience.CAVE, loop(Survival.Biome.STALACTITE)
        )
    }

    @Test
    fun contextPriorityAndWeatherDucking() {
        // Underground and dimension beat the biome.
        assertEquals(
            Ambience.CAVE,
            Ambience.choose(
                Survival.Biome.PLAINS, false, underground = true,
                inWater = false, dimension = false, weatherKind = 0
            ).loop
        )
        assertEquals(
            Ambience.CAVE,
            Ambience.choose(
                Survival.Biome.DESERT, false, underground = false,
                inWater = true, dimension = true, weatherKind = 1
            ).loop
        )
        // In water hears muffled ocean.
        val wet = Ambience.choose(
            Survival.Biome.PLAINS, false, underground = false,
            inWater = true, dimension = false, weatherKind = 0
        )
        assertEquals(Ambience.OCEAN, wet.loop)
        assertTrue(wet.gain < 0.7f)
        // Rain ducks ambience, fog only slightly, cave immune.
        val dry = Ambience.choose(
            Survival.Biome.PLAINS, false, false, false, false, 0
        ).gain
        val rain = Ambience.choose(
            Survival.Biome.PLAINS, false, false, false, false, 1
        ).gain
        val fog = Ambience.choose(
            Survival.Biome.PLAINS, false, false, false, false, 4
        ).gain
        assertTrue(rain < fog && fog < dry)
        val caveRain = Ambience.choose(
            Survival.Biome.CAVE, false, false, false, false, 1
        ).gain
        val caveDry = Ambience.choose(
            Survival.Biome.CAVE, false, false, false, false, 0
        ).gain
        assertEquals(caveDry, caveRain, 0.0001f)
    }

    @Test
    fun musicSelectionAndDucking() {
        assertEquals(
            Ambience.MUSIC_MENU,
            Ambience.musicFor(false, false, false, false).loop
        )
        assertEquals(
            Ambience.MUSIC_DAY,
            Ambience.musicFor(true, false, false, false).loop
        )
        assertEquals(
            Ambience.MUSIC_NIGHT,
            Ambience.musicFor(true, true, false, false).loop
        )
        val surface = Ambience.musicFor(true, false, false, false)
        val cave = Ambience.musicFor(true, false, true, false)
        val dim = Ambience.musicFor(true, false, false, true)
        assertTrue(dim.gain < cave.gain && cave.gain < surface.gain)
        assertTrue(Ambience.MUSIC_GAP_SECONDS in 10..60)
    }

    @Test
    fun audioAssetsShippedWithinBudget() {
        var total = 0L
        for (name in Ambience.LOOPS + Ambience.MUSIC) {
            val f = repoFile("app/src/main/assets/sounds/$name.ogg")
            assertTrue(name, f.length() in 200_000L..1_600_000L)
            // OggS capture pattern.
            val head = f.inputStream().use { it.readNBytes(4) }
            assertEquals(name, "OggS", String(head))
            total += f.length()
        }
        // Whole audio batch stays well inside the ~20 MB
        // package budget (assets only, before dex/native).
        assertTrue("audio total $total", total < 9_000_000L)
    }

    @Test
    fun atlasTrueColourSameSize() {
        val f = repoFile("app/src/main/assets/textures/atlas.png")
        val bytes = f.readBytes()
        // PNG IHDR: width/height big-endian at 16/20,
        // bit depth 24, colour type 25 (6 = RGBA true
        // colour, 3 = palette — the old banded atlas).
        fun be32(off: Int): Int =
            (bytes[off].toInt() and 0xFF shl 24) or
                (bytes[off + 1].toInt() and 0xFF shl 16) or
                (bytes[off + 2].toInt() and 0xFF shl 8) or
                (bytes[off + 3].toInt() and 0xFF)
        assertEquals(1024, be32(16))
        assertEquals(3200, be32(20))
        assertEquals(6, bytes[25].toInt())
        assertTrue(f.length() in 800_000L..3_000_000L)
        // Pixel style atlas untouched in size class.
        val pixel = repoFile(
            "app/src/main/assets/textures/atlas_pixel.png"
        )
        assertTrue(pixel.length() < 700_000L)
    }

    @Test
    fun wiringGuards() {
        val renderer = src("Renderer.kt")
        // Both chunk fragment variants carry the per-cell
        // variation with the origin-safe period.
        assertEquals(
            2,
            renderer.split("Per-cell variation").size - 1
        )
        assertTrue(renderer.contains("mod(floor(vWorld"))
        assertTrue(renderer.contains("64.0"))
        assertTrue(renderer.contains("onAmbience"))
        val sound = src("SoundFx.kt")
        assertTrue(sound.contains("fun setAmbience"))
        assertTrue(sound.contains("fun setMusic"))
        assertTrue(sound.contains("fun pauseLoops"))
        assertTrue(sound.contains("fun resumeLoops"))
        assertTrue(sound.contains("MUSIC_GAP_SECONDS"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("背景音乐"))
        assertTrue(main.contains("环境声"))
        assertTrue(main.contains("musicOn"))
        assertTrue(main.contains("ambienceOn"))
        assertTrue(main.contains("Ambience.choose"))
        val credits = repoFile("CREDITS.md").readText()
        assertTrue(credits.contains("v4.1.0"))
        assertTrue(credits.contains("amb_forest_day"))
        assertTrue(credits.contains("music_day"))
        assertTrue(credits.contains("Grass004"))
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 540"))
        assertTrue(gradle.contains("versionName = \"6.389.0\""))
    }
}
