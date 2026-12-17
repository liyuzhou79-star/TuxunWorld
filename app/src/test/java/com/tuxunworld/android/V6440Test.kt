package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.44.0 Beijing city gate towers. */
class V6440Test {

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
    fun gateTowerNames() {
        for (name in listOf(
            "正阳门", "正阳门箭楼", "德胜门箭楼",
            "永定门", "北京城东南角楼", "左安门角楼"
        )) {
            assertEquals(
                name, BeijingTemplate.LM_GATE,
                BeijingTemplate.landmarkOf(name)
            )
        }
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("永定门饭店")
        )
        assertEquals(
            BeijingTemplate.LM_NONE,
            BeijingTemplate.landmarkOf("永定门外")
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 446"))
        assertTrue(gradle.contains("versionName = \"6.295.0\""))
    }
}
