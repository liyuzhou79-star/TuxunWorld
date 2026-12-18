package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.113.0 pixel template filter chips. */
class V61130Test {
    @Test
    fun chipsPixelNoCircle() {
        val src = listOf(
            File("app/src/main/java/com/tuxunworld/android/MainActivity.kt"),
            File("../app/src/main/java/com/tuxunworld/android/MainActivity.kt"),
            File(System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/app/src/main/" +
                "java/com/tuxunworld/android/MainActivity.kt")
        ).first { it.exists() }.readText()
        assertTrue(src.contains("Pixel chip with pressed state (v6.113.0)"))
        assertFalse(src.contains("private fun circle("))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = listOf(
            File("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
            File(System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/" +
                "app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 455"))
        assertTrue(gradle.contains("versionName = \"6.304.0\""))
    }
}
