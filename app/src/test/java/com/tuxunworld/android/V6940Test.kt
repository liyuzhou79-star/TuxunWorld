package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.94.0 pixel settings rows. */
class V6940Test {
    private fun src(path: String): String = listOf(
        File(path), File("../$path"),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + path)
    ).first { it.exists() }.readText()

    @Test
    fun settingsRowsPixel() {
        val cpp = src("app/src/main/cpp/tuxunui.cpp")
        assertTrue(cpp.contains("Pixel toggle track + square knob (v6.94.0)"))
        assertTrue(cpp.contains("Pixel grip stripes on the slider knob (v6.94.0)"))
        assertTrue(cpp.contains("Pixel value chip behind cycle value (v6.94.0)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = src("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 505"))
        assertTrue(gradle.contains("versionName = \"6.354.0\""))
    }
}
