package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.46.0 Template library landmark search terms. */
class V6460Test {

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
    fun landmarkSearchHits() {
        fun ids(q: String) =
            TemplateLibrary.search(q, "全部").map { it.id }
        assertEquals(
            listOf(EarthTemplate.SHANGHAI), ids("武康大楼")
        )
        assertEquals(
            listOf(EarthTemplate.SHANGHAI), ids("南浦大桥")
        )
        assertEquals(
            listOf(EarthTemplate.ICELAND), ids("蓝湖")
        )
        assertEquals(
            listOf(EarthTemplate.BEIJING5), ids("水立方")
        )
        assertTrue(
            EarthTemplate.BEIJING in ids("正阳门")
        )
        assertTrue(ids("不存在的地方").isEmpty())
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 512"))
        assertTrue(gradle.contains("versionName = \"6.361.0\""))
    }
}
