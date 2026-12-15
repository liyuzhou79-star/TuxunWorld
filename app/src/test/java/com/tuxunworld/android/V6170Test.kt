package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.17.0 Iceland place names + zebra/piers. */
class V6170Test {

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
    fun icelandPlaceNames() {
        assertEquals(
            "雷克雅未克", EarthTemplate.nameAt(-2251, 1082)
        )
        assertEquals(
            "瓦特纳冰川", EarthTemplate.nameAt(700, 760)
        )
        assertEquals("", EarthTemplate.nameAt(0, 2500))
        assertTrue(EarthTemplate.PLACES.size >= 12)
    }

    @Test
    fun zebraAndPierRules() {
        assertTrue(
            BeijingTemplate.zebraAt(0, 100, 2, 5f, 26f)
        )
        assertFalse(
            BeijingTemplate.zebraAt(80, 100, 2, 5f, 26f)
        )
        assertFalse(
            BeijingTemplate.zebraAt(0, 100, 8, 5f, 26f)
        )
        assertTrue(BeijingTemplate.pierAt(48, 96))
        assertFalse(BeijingTemplate.pierAt(49, 96))
    }

    @Test
    fun wiringAndVersion() {
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        assertTrue(main.contains("EarthTemplate.nameAt"))
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("Blocks.ZEBRA"))
        assertTrue(world.contains("pierAt"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 168"))
        assertTrue(gradle.contains("versionName = \"6.17.0\""))
    }
}
