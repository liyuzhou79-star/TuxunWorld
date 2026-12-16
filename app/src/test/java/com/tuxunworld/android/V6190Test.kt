package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.19.0 Iceland rivers, lakes and waterfalls. */
class V6190Test {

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

    @Test
    fun riverBedFollowsTerrain() {
        // Mouth meets the sea, highland river rides
        // the terrain instead of a sea-level trench.
        assertEquals(
            World.SEA - 2, EarthTemplate.riverBedHeight(0f)
        )
        assertEquals(
            World.SEA - 2, EarthTemplate.riverBedHeight(-50f)
        )
        val low = EarthTemplate.riverBedHeight(50f)
        val high = EarthTemplate.riverBedHeight(600f)
        assertTrue(low > World.SEA)
        assertTrue(high > low + 40)
        // Carved below the surrounding land formula.
        assertEquals(
            EarthTemplate.landHeight(600f) - 3, high
        )
        // Monotonic in elevation.
        var prev = Int.MIN_VALUE
        for (m in listOf(0f, 20f, 100f, 300f, 800f, 1500f)) {
            val h = EarthTemplate.riverBedHeight(m)
            assertTrue(h >= prev)
            prev = h
        }
    }

    @Test
    fun lakeBedDeeperThanRiver() {
        assertEquals(
            EarthTemplate.riverBedHeight(300f) - 2,
            EarthTemplate.lakeBedHeight(300f)
        )
        assertEquals(
            World.SEA - 2, EarthTemplate.lakeBedHeight(0f)
        )
        assertTrue(
            EarthTemplate.lakeBedHeight(277f) > World.SEA + 20
        )
    }

    @Test
    fun waterfallCurtainRule() {
        assertEquals(
            40,
            EarthTemplate.waterfallTop(
                20, intArrayOf(40, 21, 20, 19)
            )
        )
        // Gentle slope: no curtain.
        assertEquals(
            20,
            EarthTemplate.waterfallTop(
                20, intArrayOf(27, 21, 20, 19)
            )
        )
        assertEquals(
            28,
            EarthTemplate.waterfallTop(
                20, intArrayOf(28, 20, 20, 20)
            )
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("waterfallTop"))
        assertTrue(world.contains("code == 9 || code == 10"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 285"))
        assertTrue(gradle.contains("versionName = \"6.134.0\""))
    }
}
