package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.37.0 Beijing hutong grey-tile roofs. */
class V6370Test {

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
    fun hutongShapeAndGating() {
        val ridge = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_HUTONG, 0.5f, 0.5f
        )!!
        val eave = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_HUTONG, 0.98f, 0.5f
        )!!
        assertEquals(1f, ridge.heightFrac, 0.001f)
        assertTrue(eave.heightFrac in 0.60f..0.72f)
        assertEquals(20, ridge.shell)
        // Nothing loaded: no hutong recipe.
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkAt("", 0, 5, 0f, 0f)
        )
        // Named landmarks still win.
        assertEquals(
            BeijingTemplate.LM_QINIAN,
            BeijingTemplate.landmarkAt("祈年殿", 0, 38, 0f, 0f)
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 20"))
        val tpl = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "BeijingTemplate.kt"
        ).readText()
        assertTrue(tpl.contains("LM_HUTONG"))
        assertTrue(tpl.contains("EarthTemplate.BEIJING5"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 470"))
        assertTrue(gradle.contains("versionName = \"6.319.0\""))
    }
}
