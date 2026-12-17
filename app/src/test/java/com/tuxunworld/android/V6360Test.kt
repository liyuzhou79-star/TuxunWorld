package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.36.0 Iceland place-name points expansion. */
class V6360Test {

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
    fun placesExpanded() {
        assertTrue(EarthTemplate.PLACES.size >= 27)
        val names = EarthTemplate.PLACES.map { it.first }
        for (name in listOf(
            "蓝湖", "辛格韦德利", "间歇泉", "塞里雅兰瀑布",
            "斯科加瀑布", "钻石沙滩", "迪霍拉里",
            "斯奈菲尔冰川", "草帽山", "雷克雅未克",
            "黄金瀑布", "瓦特纳冰川"
        )) {
            assertTrue(name, name in names)
        }
        // Pin preview hits the new points.
        assertEquals(
            "蓝湖", EarthTemplate.nameAt(-2543, 1447, 1f)
        )
        assertEquals(
            "斯科加瀑布",
            EarthTemplate.nameAt(-863, 1920, 1f)
        )
        assertEquals(
            "草帽山", EarthTemplate.nameAt(-2691, 14, 1f)
        )
    }

    @Test
    fun isolationAndVersion() {
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 386"))
        assertTrue(gradle.contains("versionName = \"6.235.0\""))
    }
}
