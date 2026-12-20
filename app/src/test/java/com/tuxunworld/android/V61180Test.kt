package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.118.0 classic slot + narration sweep. */
class V61180Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun classicSlotAndContinents() {
        val ma = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt").readText()
        assertTrue(ma.contains("0xFF8B8B8B"))
        assertTrue(ma.contains("0xFF373737"))
        assertTrue(ma.contains("0xFFC6C6C6"))
        assertFalse(ma.contains("slot_grey.png"))
        assertTrue(ma.contains("搜索想要的地区"))
        assertTrue(ma.contains("showSaveDetail"))
        assertFalse(ma.contains("冰川 · 峡湾"))
        assertEquals(
            listOf("全部", "欧洲", "亚洲", "全球"), // v6.500
            TemplateLibrary.filters()
        )
        assertEquals(
            1, TemplateLibrary.filter("欧洲").size
        )
        assertEquals(
            3, TemplateLibrary.filter("亚洲").size
        )
        val map = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MapView.kt").readText()
        assertFalse(map.contains("中心 "))
        assertFalse(map.contains("当前视口分布"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 660"))
        assertTrue(gradle.contains("versionName = \"6.509.0\""))
    }
}
