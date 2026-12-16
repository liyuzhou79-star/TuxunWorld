package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.80.0 survival HUD pixel redraw. */
class V6800Test {
    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path), File("../$path"), File("repo/$path"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" + path
            )
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun pixelIconsBothPaths() {
        val cpp = repoFile("app/src/main/cpp/tuxunui.cpp").readText()
        assertTrue(cpp.contains("drawPixelHeart"))
        assertTrue(cpp.contains("drawPixelDrumstick"))
        assertTrue(cpp.contains("185dp"))
        assertTrue(cpp.contains("health <= 6"))
        assertTrue(cpp.contains("hunger <= 6"))
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/HudView.kt"
        ).readText()
        assertTrue(hud.contains("heartRows"))
        assertTrue(hud.contains("drumRows"))
        assertTrue(hud.contains("dp(17.5f)"))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 256"))
        assertTrue(gradle.contains("versionName = \"6.105.0\""))
    }
}
