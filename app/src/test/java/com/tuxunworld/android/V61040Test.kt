package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.104.0 pixel fallback settings + inputs. */
class V61040Test {
    private fun src(path: String): String = listOf(
        File(path), File("../$path"),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + path)
    ).first { it.exists() }.readText()

    @Test
    fun fallbackControlsPixel() {
        val main = src("app/src/main/java/com/tuxunworld/android/MainActivity.kt")
        assertTrue(main.contains("Pixel switch: square track + knob (v6.104.0)"))
        assertTrue(main.split("pixelizeSwitch(").size - 1 >= 12)
        assertTrue(main.split("pixelizeInput(").size - 1 >= 11)
        assertTrue(main.split("pixelizeSeek(").size - 1 >= 5)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = src("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 602"))
        assertTrue(gradle.contains("versionName = \"6.451.0\""))
    }
}
