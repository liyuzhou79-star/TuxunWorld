package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.22.0 Shanghai inner-ring on-demand template. */
class V6220Test {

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
    fun catalogAndSearch() {
        assertEquals(5, TemplateLibrary.CATALOG.size) // v6.500 earth entry
        val sh = TemplateLibrary.CATALOG.first {
            it.id == EarthTemplate.SHANGHAI
        }
        assertEquals("上海 · 内环", sh.name)
        assertEquals("华东", sh.region)
        assertEquals("上海", sh.city)
        assertTrue(sh.tags.contains("东方明珠"))
        assertTrue(sh.kind.contains("按需下载"))
        assertTrue(sh.attribution.contains("ODbL"))
        assertEquals(
            1, TemplateLibrary.search("上海", "全部").size
        )
        assertEquals(
            1, TemplateLibrary.filter("欧洲").size
        )
        assertEquals(
            3, TemplateLibrary.filter("亚洲").size
        )
        assertTrue(
            TemplateLibrary.filters().contains("欧洲")
        )
        // Preview ships in-app, data pack does not.
        assertTrue(
            repoFile(
                "app/src/main/assets/earth/" +
                    "shanghai_preview.png"
            ).length() > 50_000
        )
        assertFalse(
            File(
                repoFile("app/src/main/assets/earth"),
                "shanghai_inner"
            ).exists()
        )
    }

    @Test
    fun migrateAndCityRouting() {
        assertEquals(5, EarthTemplate.SHANGHAI)
        assertEquals(5, EarthTemplate.migrate(5))
        assertEquals(0, EarthTemplate.migrate(2))
        assertEquals(0, EarthTemplate.migrate(99))
        BeijingTemplate.injectForTest()
        try {
            val w = World(
                7L, generatorVersion = 37,
                earthTemplate = EarthTemplate.SHANGHAI
            )
            assertTrue(w.isEarth)
            assertTrue(w.isBeijing)
            assertFalse(TemplateIsolation.entities(w))
            assertFalse(TemplateIsolation.mainWorldContent(w))
            // Superflat city plain, same ground as Beijing.
            assertEquals(
                BeijingTemplate.GROUND + w.yOffset,
                w.terrainHeight(0, 0)
            )
            assertEquals(
                w.terrainHeight(0, 0),
                w.terrainHeight(9000, -9000)
            )
            // Spawn is the Bund promenade constants.
            assertEquals(250, BeijingTemplate.SPAWN_SH_X)
            assertEquals(-3263, BeijingTemplate.SPAWN_SH_Z)
            assertEquals(
                BeijingTemplate.SPAWN_SH_X,
                w.spawnCenterCache[0]
            )
            assertEquals(
                BeijingTemplate.SPAWN_SH_Z,
                w.spawnCenterCache[1]
            )
        } finally {
            BeijingTemplate.clearForTest()
        }
        // Main world stays out of the city routing.
        val main = World(7L, generatorVersion = 37)
        assertFalse(main.isEarth)
        assertFalse(main.isBeijing)
    }

    @Test
    fun packConstantsAndWiring() {
        assertEquals(
            "shanghai_inner",
            BeijingTemplate.SHANGHAI_PACK_FILE
        )
        assertTrue(
            BeijingTemplate.SHANGHAI_PACK_URL.endsWith(
                "/v6.22.0/shanghai_inner"
            )
        )
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        assertTrue(main.contains("downloadShanghaiPack"))
        assertTrue(main.contains("shanghaiPackFile"))
        assertTrue(main.contains("下载上海数据包"))
        assertTrue(
            main.contains("先下载上海数据包，再创建上海世界")
        )
        assertTrue(main.contains("EarthTemplate.SHANGHAI"))
        val bake = repoFile("tools/bake_shanghai.py")
            .readText()
        assertTrue(bake.contains("东方明珠电视塔"))
        assertTrue(bake.contains("121.485"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 652"))
        assertTrue(gradle.contains("versionName = \"6.501.0\""))
    }
}
