package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.35.0 Old-town shikumen roofs. */
class V6350Test {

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
    fun shikumenShapeAndGating() {
        val ridge = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_SHIKUMEN, 0.5f, 0.5f
        )!!
        val eave = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_SHIKUMEN, 0.98f, 0.5f
        )!!
        assertEquals(1f, ridge.heightFrac, 0.001f)
        assertTrue(eave.heightFrac in 0.60f..0.72f)
        assertEquals(19, ridge.shell)
        assertEquals(
            1100f, BeijingTemplate.OLDTOWN_RADIUS_U, 0.001f
        )
        // Not Shanghai loaded: no shikumen recipe.
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkAt(
                "", 0, 6,
                BeijingTemplate.YUYUAN_CX + 600f,
                BeijingTemplate.YUYUAN_CZ
            )
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 19"))
        val tpl = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "BeijingTemplate.kt"
        ).readText()
        assertTrue(tpl.contains("LM_SHIKUMEN"))
        assertTrue(tpl.contains("OLDTOWN_RADIUS_U"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 297"))
        assertTrue(gradle.contains("versionName = \"6.146.0\""))
    }
}
