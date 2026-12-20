package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.52.0 Beijing pagodas. */
class V6520Test {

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
    fun pagodaNamesAndTaper() {
        for (name in listOf("白塔", "天宁寺塔", "博雅塔")) {
            assertEquals(
                name, BeijingTemplate.LM_PAGODA,
                BeijingTemplate.landmarkOf(name)
            )
        }
        val core = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_PAGODA, 0.5f, 0.5f
        )!!
        val rim = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_PAGODA, 0.98f, 0.5f
        )!!
        assertEquals(1f, core.heightFrac, 0.001f)
        assertTrue(rim.heightFrac in 0.68f..0.80f)
        assertEquals(25, core.shell)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 25"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 652"))
        assertTrue(gradle.contains("versionName = \"6.501.0\""))
    }
}
