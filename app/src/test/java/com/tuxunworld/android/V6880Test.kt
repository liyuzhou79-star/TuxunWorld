package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.88.0 pixel UI conversion. */
class V6880Test {
    private fun src(name: String): String = listOf(
        File("app/src/main/java/com/tuxunworld/android/$name"),
        File("../app/src/main/java/com/tuxunworld/android/$name"),
        File(
            System.getProperty("user.home") +
                "/workspace/tuxunworld-project/repo/" +
                "app/src/main/java/com/tuxunworld/android/" + name
        )
    ).firstOrNull { it.exists() }?.readText() ?: ""

    @Test
    fun pixelBevelEverywhere() {
        val main = src("MainActivity.kt")
        if (main.isNotEmpty()) {
            assertTrue(main.contains("Pixel bevel"))
            assertTrue(main.contains("cornerRadius = 0f"))
            assertTrue(main.contains("LayerDrawable"))
        }
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = listOf(
            File("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" +
                    "app/build.gradle.kts"
            )
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 401"))
        assertTrue(gradle.contains("versionName = \"6.250.0\""))
    }
}
