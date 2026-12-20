package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.95.0 pixel dialogs + about version. */
class V6950Test {
    private fun src(path: String): String = listOf(
        File(path), File("../$path"),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + path)
    ).first { it.exists() }.readText()

    @Test
    fun dialogsPixelAndAboutVersionReal() {
        val main = src("app/src/main/java/com/tuxunworld/android/MainActivity.kt")
        assertTrue(main.contains("Pixel dialog (v6.95.0)"))
        assertTrue(main.split(".showPixel()").size - 1 >= 15)
        assertFalse(main.contains("图寻世界）v1.27.0"))
        assertTrue(main.contains("appVersionName()"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = src("app/build.gradle.kts")
        assertTrue(gradle.contains("versionCode = 634"))
        assertTrue(gradle.contains("versionName = \"6.483.0\""))
    }
}
