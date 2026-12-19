package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.53.0 Shanghai church spires. */
class V6530Test {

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
    fun churchNamesAndSpire() {
        assertEquals(5, BeijingTemplate.CHURCH_NAMES.size)
        for (name in BeijingTemplate.CHURCH_NAMES) {
            assertEquals(
                name, BeijingTemplate.LM_CHURCH,
                BeijingTemplate.landmarkOf(name)
            )
        }
        val spire = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_CHURCH, 0.5f, 0.5f
        )!!
        val nave = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_CHURCH, 0.95f, 0.5f
        )!!
        assertEquals(1f, spire.heightFrac, 0.001f)
        assertTrue(nave.heightFrac < 0.55f)
        assertEquals(26, spire.shell)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 26"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 580"))
        assertTrue(gradle.contains("versionName = \"6.429.0\""))
    }
}
