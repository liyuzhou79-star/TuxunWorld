package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.83.0 crosshair name only + mining progress bar. */
class V6830Test {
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
    fun nameOnly() {
        assertEquals(
            "石头",
            UiLogic.crosshairCard(
                "石头", Blocks.STONE, Blocks.hardness(Blocks.STONE)
            )
        )
        assertEquals("", UiLogic.crosshairCard("", Blocks.STONE, 1f))
    }

    @Test
    fun progressBarOnlyWired() {
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        assertTrue(main.contains("digBar.progress"))
        assertTrue(main.contains("UiLogic.crosshairCard"))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 493"))
        assertTrue(gradle.contains("versionName = \"6.342.0\""))
    }
}
