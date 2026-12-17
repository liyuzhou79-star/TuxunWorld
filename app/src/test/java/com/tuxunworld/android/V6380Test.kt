package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.38.0 Railway station vault roofs. */
class V6380Test {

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
    fun stationNamesAndVault() {
        for (name in listOf("上海站", "北京南站", "北京北站")) {
            assertEquals(
                name, BeijingTemplate.LM_STATION,
                BeijingTemplate.landmarkOf(name)
            )
        }
        val crown = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_STATION, 0.5f, 0.5f
        )!!
        val eave = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_STATION, 0.5f, 0.98f
        )!!
        assertEquals(1f, crown.heightFrac, 0.001f)
        assertTrue(eave.heightFrac in 0.58f..0.72f)
        assertEquals(21, crown.shell)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 21"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 426"))
        assertTrue(gradle.contains("versionName = \"6.275.0\""))
    }
}
