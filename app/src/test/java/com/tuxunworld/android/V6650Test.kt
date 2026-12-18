package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.65.0 Edible mushrooms. */
class V6650Test {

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
    fun mushroomFood() {
        assertEquals(
            3f, Items.foodValue(Blocks.MUSHROOM_BROWN), 0.001f
        )
        assertEquals(
            2f, Items.foodValue(Blocks.MUSHROOM_RED), 0.001f
        )
        assertTrue(Items.isFood(Blocks.MUSHROOM_BROWN))
        assertEquals(4f, Items.foodValue(Items.BERRY), 0.001f)
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 459"))
        assertTrue(gradle.contains("versionName = \"6.308.0\""))
    }
}
