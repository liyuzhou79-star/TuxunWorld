package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.33.0 City road markings. */
class V6330Test {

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
    fun laneDashRules() {
        // Major road, on the lane line, dash segment.
        assertTrue(
            BeijingTemplate.laneDashAt(0, 0, 1, 8f, 16f)
        )
        // Gap segment of the dash rhythm.
        assertFalse(
            BeijingTemplate.laneDashAt(8, 0, 1, 8f, 16f)
        )
        // Off the lane line.
        assertFalse(
            BeijingTemplate.laneDashAt(0, 0, 1, 3f, 16f)
        )
        // Minor road / narrow carriageway: no dashes.
        assertFalse(
            BeijingTemplate.laneDashAt(0, 0, 5, 8f, 16f)
        )
        assertFalse(
            BeijingTemplate.laneDashAt(0, 0, 1, 4f, 8f)
        )
    }

    @Test
    fun wiringIsolationAndVersion() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("Blocks.LANE_WHITE"))
        assertTrue(world.contains("Blocks.MEDIAN"))
        assertTrue(world.contains("Blocks.GUARDRAIL"))
        assertTrue(world.contains("laneDashAt"))
        // Model blocks stay out of the bag.
        assertTrue(Blocks.LANE_WHITE !in Blocks.PLACEABLE)
        assertTrue(Blocks.MEDIAN !in Blocks.PLACEABLE)
        assertTrue(Blocks.GUARDRAIL !in Blocks.PLACEABLE)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 423"))
        assertTrue(gradle.contains("versionName = \"6.272.0\""))
    }
}
