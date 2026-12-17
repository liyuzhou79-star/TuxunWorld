package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.42.0 Wukang and Broadway Mansions. */
class V6420Test {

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
    fun namesAndShapes() {
        assertEquals(
            BeijingTemplate.LM_WUKANG,
            BeijingTemplate.landmarkOf("武康大楼")
        )
        assertEquals(
            BeijingTemplate.LM_BROADWAY,
            BeijingTemplate.landmarkOf("上海大厦")
        )
        assertEquals(
            BeijingTemplate.LM_BUND_CLASSIC,
            BeijingTemplate.landmarkOf("河滨大楼")
        )
        val prow = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_WUKANG, 0.05f, 0.5f
        )!!
        val stern = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_WUKANG, 0.95f, 0.5f
        )!!
        assertTrue(stern.heightFrac > prow.heightFrac + 0.2f)
        val core = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_BROADWAY, 0.5f, 0.5f
        )!!
        val edge = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_BROADWAY, 0.98f, 0.5f
        )!!
        assertEquals(1f, core.heightFrac, 0.001f)
        assertTrue(edge.heightFrac < 0.75f)
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("recipe.shell == 24"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 356"))
        assertTrue(gradle.contains("versionName = \"6.205.0\""))
    }
}
