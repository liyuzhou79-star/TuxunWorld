package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.40.0 Arena domes. */
class V6400Test {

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
    fun arenaNamesAndDome() {
        for (name in listOf(
            "国家体育馆", "首都体育馆", "上海科技馆"
        )) {
            assertEquals(
                name, BeijingTemplate.LM_ARENA,
                BeijingTemplate.landmarkOf(name)
            )
        }
        val crown = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_ARENA, 0.5f, 0.5f
        )!!
        val rim = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_ARENA, 0.98f, 0.5f
        )!!
        assertEquals(1f, crown.heightFrac, 0.001f)
        assertTrue(rim.heightFrac in 0.52f..0.68f)
        assertEquals(22, crown.shell)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 22"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 294"))
        assertTrue(gradle.contains("versionName = \"6.143.0\""))
    }
}
