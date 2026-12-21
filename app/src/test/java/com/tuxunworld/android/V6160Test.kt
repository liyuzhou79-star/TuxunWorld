package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.16.0 template search + sign/AC detail. */
class V6160Test {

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
    fun searchStacksOnChips() {
        assertEquals(5, TemplateLibrary.search("", "全部").size) // v6.500
        assertEquals(2, TemplateLibrary.search("北京", "全部").size)
        assertEquals(1, TemplateLibrary.search("冰岛", "全部").size)
        assertEquals(3, TemplateLibrary.search("城市", "亚洲").size)
        assertEquals(0, TemplateLibrary.search("北京", "欧洲").size)
        assertEquals(0, TemplateLibrary.search("不存在", "全部").size)
        assertTrue(
            TemplateLibrary.CATALOG.all { it.kind.isNotEmpty() }
        )
    }

    @Test
    fun wiringAndVersion() {
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).readText()
        assertTrue(main.contains("搜索想要的地区"))
        assertTrue(main.contains("TemplateLibrary.search"))
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/android/World.kt"
        ).readText()
        assertTrue(world.contains("Blocks.SIGN_BLOCK"))
        assertTrue(world.contains("Blocks.AC_UNIT"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 662"))
        assertTrue(gradle.contains("versionName = \"6.511.0\""))
    }
}
