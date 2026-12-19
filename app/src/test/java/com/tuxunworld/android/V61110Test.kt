package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.111.0 pixel log buttons. */
class V61110Test {
    @Test
    fun logButtonsPixel() {
        val src = listOf(
            File("app/src/main/java/com/tuxunworld/android/MainActivity.kt"),
            File("../app/src/main/java/com/tuxunworld/android/MainActivity.kt"),
            File(System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/app/src/main/" +
                "java/com/tuxunworld/android/MainActivity.kt")
        ).first { it.exists() }.readText()
        assertTrue(
            src.split("Pixel face (v6.111.0)").size - 1 >= 2
        )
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
        assertTrue(gradle.contains("versionCode = 572"))
        assertTrue(gradle.contains("versionName = \"6.421.0\""))
    }
}
