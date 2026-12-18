package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.41.0 Old Shanghai theatres. */
class V6410Test {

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
    fun theatreNamesAndRoof() {
        for (name in listOf(
            "上海音乐厅", "兰心大戏院", "美琪大戏院",
            "大光明电影院", "国泰电影院"
        )) {
            assertEquals(
                name, BeijingTemplate.LM_THEATRE_OLD,
                BeijingTemplate.landmarkOf(name)
            )
        }
        val low = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_THEATRE_OLD, 0.05f, 0.5f
        )!!
        val high = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_THEATRE_OLD, 0.95f, 0.5f
        )!!
        assertTrue(high.heightFrac > low.heightFrac + 0.15f)
        assertEquals(23, high.shell)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 23"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 520"))
        assertTrue(gradle.contains("versionName = \"6.369.0\""))
    }
}
