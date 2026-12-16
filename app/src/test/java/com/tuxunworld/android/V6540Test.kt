package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.54.0 Beijing bell and drum towers. */
class V6540Test {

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
    fun bellDrumNames() {
        assertEquals(
            BeijingTemplate.LM_GATE,
            BeijingTemplate.landmarkOf("钟楼")
        )
        assertEquals(
            BeijingTemplate.LM_GATE,
            BeijingTemplate.landmarkOf("鼓楼")
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 283"))
        assertTrue(gradle.contains("versionName = \"6.132.0\""))
    }
}
