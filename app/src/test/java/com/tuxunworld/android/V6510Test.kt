package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.51.0 Forbidden City hall eaves. */
class V6510Test {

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
    fun palaceHallNames() {
        assertEquals(10, BeijingTemplate.PALACE_HALL_NAMES.size)
        for (name in BeijingTemplate.PALACE_HALL_NAMES) {
            assertEquals(
                name, BeijingTemplate.LM_EAVES,
                BeijingTemplate.landmarkOf(name)
            )
        }
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 602"))
        assertTrue(gradle.contains("versionName = \"6.451.0\""))
    }
}
