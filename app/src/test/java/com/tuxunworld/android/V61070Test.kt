package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.107.0 pixel dig bar + template create controls. */
class V61070Test {
    private fun mainSrc(): String = listOf(
        File("app/src/main/java/com/tuxunworld/android/MainActivity.kt"),
        File("../app/src/main/java/com/tuxunworld/android/MainActivity.kt"),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/app/src/main/" +
            "java/com/tuxunworld/android/MainActivity.kt")
    ).first { it.exists() }.readText()

    @Test
    fun pixelDigAndTemplate() {
        val src = mainSrc()
        assertTrue(src.contains("Pixel dig progress bar (v6.107.0)"))
        assertTrue(src.contains("pixelDigBar(digBar)"))
        assertTrue(
            src.split("buttonDrawable = pixelCheckDrawable()")
                .size - 1 >= 6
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
        assertTrue(gradle.contains("versionCode = 495"))
        assertTrue(gradle.contains("versionName = \"6.344.0\""))
    }
}
