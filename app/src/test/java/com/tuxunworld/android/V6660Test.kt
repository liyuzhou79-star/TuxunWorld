package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.66.0 Pistons refuse chests. */
class V6660Test {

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
    fun chestsNotPushable() {
        assertFalse(Piston.isPushable(Blocks.CHEST))
        assertFalse(Piston.isPushable(Blocks.CHEST_EMPTY))
        assertTrue(Piston.isPushable(Blocks.STONE))
        assertTrue(Piston.isPushable(Blocks.DIRT))
        assertFalse(Piston.isPushable(Blocks.BEDROCK))
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 372"))
        assertTrue(gradle.contains("versionName = \"6.221.0\""))
    }
}
