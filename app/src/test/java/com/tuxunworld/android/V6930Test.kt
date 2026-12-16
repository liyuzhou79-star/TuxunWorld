package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.93.0 pixel HUD buttons. */
class V6930Test {
    private fun src(path: String): String = listOf(
        File(path), File("../$path"),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + path)
    ).first { it.exists() }.readText()

    @Test
    fun hudButtonsSquareNativeAndFallback() {
        val cpp = src("app/src/main/cpp/tuxunui.cpp")
        assertTrue(cpp.contains("Pixel square button (v6.93.0)"))
        assertFalse(cpp.contains("Minimal round translucent button"))
        val hud = src("app/src/main/java/com/tuxunworld/android/HudView.kt")
        assertTrue(hud.contains("Pixel square button (v6.93.0"))
        assertFalse(hud.contains("Minimal round translucent button"))
        val main = src("app/src/main/java/com/tuxunworld/android/MainActivity.kt")
        assertTrue(main.contains("Pixel square preview (v6.93.0)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = src("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 258"))
        assertTrue(gradle.contains("versionName = \"6.107.0\""))
    }
}
