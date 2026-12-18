package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.29.0 Nanpu Bridge twin pylons. */
class V6290Test {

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
    fun pylonPositionsPinned() {
        assertEquals(2, BeijingTemplate.NANPU_PYLONS.size)
        assertEquals(
            2624f, BeijingTemplate.NANPU_PYLONS[0][0], 0.001f
        )
        assertEquals(
            3721f, BeijingTemplate.NANPU_PYLONS[0][1], 0.001f
        )
        assertEquals(
            3452f, BeijingTemplate.NANPU_PYLONS[1][0], 0.001f
        )
        assertEquals(
            4074f, BeijingTemplate.NANPU_PYLONS[1][1], 0.001f
        )
        // Not Shanghai loaded: no pylons anywhere
        // (Beijing / main world stay clean).
        assertFalse(
            BeijingTemplate.nanpuPylonAt(2624, 3721, 1f)
        )
        assertFalse(
            BeijingTemplate.nanpuPylonAt(0, 0, 1f)
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("nanpuPylonAt"))
        assertTrue(world.contains("南浦大桥"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 463"))
        assertTrue(gradle.contains("versionName = \"6.312.0\""))
    }
}
