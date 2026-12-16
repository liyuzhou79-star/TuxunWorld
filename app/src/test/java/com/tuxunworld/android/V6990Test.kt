package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.99.0 pixel save/template cards. */
class V6990Test {
    private fun src(path: String): String = listOf(
        File(path), File("../$path"),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + path)
    ).first { it.exists() }.readText()

    @Test
    fun cardsPixel() {
        val main = src("app/src/main/java/com/tuxunworld/android/MainActivity.kt")
        assertTrue(main.contains("Pixel button background with pressed state (v6.99.0)"))
        assertTrue(main.contains("Current save row green face (v6.99.0)"))
        assertTrue(main.contains("Gold pixel accent strip (v6.99.0)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = src("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 266"))
        assertTrue(gradle.contains("versionName = \"6.115.0\""))
    }
}
