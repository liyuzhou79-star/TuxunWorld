package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.43.0 Beijing classical stone facades. */
class V6430Test {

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
    fun beijingClassicalNames() {
        for (name in listOf(
            "北京展览馆", "民族文化宫", "北京饭店",
            "民族饭店", "昆仑饭店"
        )) {
            assertEquals(
                name, BeijingTemplate.LM_BUND_CLASSIC,
                BeijingTemplate.landmarkOf(name)
            )
        }
        val recipe = BeijingTemplate.landmarkRecipe(
            BeijingTemplate.LM_BUND_CLASSIC, 0.5f, 0.5f
        )!!
        assertEquals(8, recipe.shell)
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 453"))
        assertTrue(gradle.contains("versionName = \"6.302.0\""))
    }
}
