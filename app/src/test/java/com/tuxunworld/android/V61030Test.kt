package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.103.0 pixel new-world controls. */
class V61030Test {
    private fun src(path: String): String = listOf(
        File(path), File("../$path"),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + path)
    ).first { it.exists() }.readText()

    @Test
    fun newWorldControlsPixel() {
        val main = src("app/src/main/java/com/tuxunworld/android/MainActivity.kt")
        assertTrue(main.contains("Pixel compound-button box (v6.103.0)"))
        assertTrue(main.contains("Pixel seek bar: square thumb, green fill (v6.103.0)"))
        assertTrue(main.contains("pixelizeInput(nameInput)"))
        assertTrue(main.contains("pixelizeSeek(levelSeek)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = src("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 525"))
        assertTrue(gradle.contains("versionName = \"6.374.0\""))
    }
}
