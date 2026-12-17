package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.32.0 Water under bridges. */
class V6320Test {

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
    fun areaKindDefaultsGrass() {
        // Nothing loaded / no area: grass plain.
        assertEquals(
            BeijingTemplate.GRASS,
            BeijingTemplate.areaKindAt(0, 0, 1f)
        )
        BeijingTemplate.injectForTest()
        try {
            assertEquals(
                BeijingTemplate.GRASS,
                BeijingTemplate.areaKindAt(600, 500, 1f)
            )
        } finally {
            BeijingTemplate.clearForTest()
        }
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("areaKindAt"))
        val tpl = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "BeijingTemplate.kt"
        ).readText()
        assertTrue(tpl.contains("fun areaKindAt"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 365"))
        assertTrue(gradle.contains("versionName = \"6.214.0\""))
    }
}
