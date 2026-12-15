package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.10.0: template library + Shuizhai model blocks. */
class V6100Test {
    private fun repoFile(path: String): File {
        var dir = File(System.getProperty("user.dir"))
        repeat(6) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile ?: return f
        }
        return File(path)
    }

    private fun src(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    @Test
    fun catalogAndFilters() {
        assertEquals(2, TemplateLibrary.CATALOG.size)
        assertTrue(
            TemplateLibrary.filter("全部").size == 2
        )
        assertEquals(
            "冰岛", TemplateLibrary.filter("欧洲")[0].name
        )
        assertEquals(
            "水寨镇", TemplateLibrary.filter("五华县")[0].name
        )
        assertTrue(TemplateLibrary.filters().contains("亚洲"))
    }

    @Test
    fun scaleSlider() {
        assertEquals(0.5f, TemplateLibrary.scaleFromSlider(0))
        assertEquals(2f, TemplateLibrary.scaleFromSlider(100))
        assertTrue(
            TemplateLibrary.scaleLabel(
                TemplateLibrary.CATALOG[1], 1f
            ).contains("6105")
        )
    }

    @Test
    fun modelBlocksIsolatedFromCatalog() {
        for (b in Blocks.MODEL_FIRST..Blocks.MODEL_LAST) {
            assertFalse(
                "model block $b in creative catalog",
                Blocks.PLACEABLE.contains(b)
            )
            assertTrue(Blocks.NAMES.containsKey(b))
            assertTrue(Blocks.isSolid(b))
        }
        assertTrue(TemplateLibrary.isModelBlock(Blocks.ASPHALT))
        assertTrue(TemplateLibrary.isModelBlock(Blocks.CENTER_YELLOW))
        assertFalse(TemplateLibrary.isModelBlock(Blocks.GRASS))
    }

    @Test
    fun saveTabsSplitBySource() {
        val main = SaveEntry("a", "主世界", 1L, 1L)
        val tpl = SaveEntry(
            "b", "水寨", 2L, 2L,
            earthTemplate = EarthTemplate.SHUIZHAI
        )
        assertEquals(
            listOf(main),
            TemplateLibrary.tabSaves(listOf(main, tpl), false)
        )
        assertEquals(
            listOf(tpl),
            TemplateLibrary.tabSaves(listOf(main, tpl), true)
        )
        val meta = SaveStore.decodeMeta(
            "earthTemplate=2\nearthScale=1.5\n"
        )
        assertEquals(2, meta.earthTemplate)
        assertEquals(1.5f, meta.earthScale)
        assertEquals(
            0, SaveStore.decodeMeta("name=x\n").earthTemplate
        )
    }

    @Test
    fun shuizhaiCodesAndLabels() {
        val s = ByteArray(
            ShuizhaiTemplate.WIDTH * ShuizhaiTemplate.HEIGHT
        )
        val h = ByteArray(s.size)
        val centre = (ShuizhaiTemplate.HEIGHT / 2) *
            ShuizhaiTemplate.WIDTH + ShuizhaiTemplate.WIDTH / 2
        s[centre] = 13
        h[centre] = 15
        ShuizhaiTemplate.injectForTest(s, h)
        try {
            assertEquals(13, ShuizhaiTemplate.codeAt(0, 0, 1f))
            assertEquals(
                15, ShuizhaiTemplate.buildingHeightAt(0, 0, 1f)
            )
            assertTrue(ShuizhaiTemplate.isRoad(12))
            assertTrue(ShuizhaiTemplate.isBuilding(5))
        } finally {
            ShuizhaiTemplate.clearForTest()
        }
        val labels = ShuizhaiTemplate.parseLabels(
            "[{\"name\": \"水寨大桥\", \"x\": 10, \"z\": -20, " +
                "\"kind\": \"road\"}]"
        )
        assertEquals("水寨大桥", labels[0].name)
    }

    @Test
    fun wiringGuards() {
        val main = src("MainActivity.kt")
        assertFalse(main.contains("玩法说明"))
        assertFalse(main.contains("showHelp"))
        assertTrue(main.contains("openTemplateLibrary"))
        assertTrue(main.contains("newScroll"))
        assertTrue(main.contains("savesTemplateTab"))
        assertFalse(src("NativeUi.kt").contains("玩法说明"))
        assertTrue(src("HudView.kt").contains("placeNameAt"))
        assertTrue(src("World.kt").contains("stampShuizhai"))
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 161"))
        assertTrue(gradle.contains("versionName = \"6.10.0\""))
    }
}
