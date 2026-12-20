package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.115.0 pixel template pack buttons. */
class V61150Test {
    @Test
    fun packButtonsPixel() {
        val src = listOf(
            File("app/src/main/java/com/tuxunworld/android/MainActivity.kt"),
            File("../app/src/main/java/com/tuxunworld/android/MainActivity.kt"),
            File(System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/app/src/main/" +
                "java/com/tuxunworld/android/MainActivity.kt")
        ).first { it.exists() }.readText()
        assertEquals(
            2,
            src.split("Pixel pack button (v6.115.0)").size - 1
        )
        assertTrue(src.contains("Pixel close with pressed state"))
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
        assertTrue(gradle.contains("versionCode = 644"))
        assertTrue(gradle.contains("versionName = \"6.493.0\""))
    }
}
