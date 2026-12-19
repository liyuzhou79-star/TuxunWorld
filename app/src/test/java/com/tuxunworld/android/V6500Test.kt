package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.50.0 Map colour cache. */
class V6500Test {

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
    fun cacheMatchesDirectEverywhere() {
        for (h in 0..255) {
            for (style in listOf(0, 7)) {
                for (lm in listOf(
                    BeijingTemplate.LM_NONE,
                    BeijingTemplate.LM_PEARL
                )) {
                    assertEquals(
                        "h=$h style=$style lm=$lm",
                        BeijingTemplate
                            .buildingMapColorDirect(h, style, lm),
                        BeijingTemplate
                            .buildingMapColor(h, style, lm)
                    )
                }
            }
        }
        // Out-of-range heights clamp like before.
        assertEquals(
            BeijingTemplate.buildingMapColor(255, 0, 0),
            BeijingTemplate.buildingMapColor(999, 0, 0)
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 580"))
        assertTrue(gradle.contains("versionName = \"6.429.0\""))
    }
}
