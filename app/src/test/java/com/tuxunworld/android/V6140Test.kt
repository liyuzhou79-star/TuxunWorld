package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.14.0 Beijing ring-5 template. */
class V6140Test {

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

    private fun src(name: String): String = repoFile(
        "app/src/main/java/com/tuxunworld/android/$name"
    ).readText()

    @Test
    fun catalogRing5() {
        val bj5 = TemplateLibrary.CATALOG.first {
            it.id == EarthTemplate.BEIJING5
        }
        assertEquals("北京 · 五环", bj5.name)
        assertEquals(0.5f, bj5.baseMetersPerCell)
        assertTrue(bj5.attribution.contains("ODbL"))
        assertEquals(4, EarthTemplate.migrate(4))
        assertEquals(2, TemplateLibrary.search("北京", "全部").size)
    }

    @Test
    fun assetsBounded() {
        val asset = repoFile(
            "app/src/main/assets/earth/beijing_ring5"
        )
        assertTrue(asset.exists())
        // Whole APK stays inside the 20 MB budget:
        // ring-5 asset must stay under 2.2 MB.
        assertTrue(
            "ring5 ${asset.length()}",
            asset.length() in 800_000..2_200_000
        )
        val preview = repoFile(
            "app/src/main/assets/earth/" +
                "beijing_preview_ring5.png"
        )
        assertTrue(preview.exists())
        assertTrue(preview.length() < 700_000)
    }

    @Test
    fun ring5WorldIsolated() {
        BeijingTemplate.injectForTest()
        try {
            val w = World(
                7L, generatorVersion = 37,
                earthTemplate = EarthTemplate.BEIJING5
            )
            assertTrue(w.isEarth)
            assertTrue(w.isBeijing)
            assertFalse(TemplateIsolation.entities(w))
            assertFalse(TemplateIsolation.mainWorldContent(w))
            assertEquals(
                w.terrainHeight(0, 0),
                w.terrainHeight(20000, -20000)
            )
        } finally {
            BeijingTemplate.clearForTest()
        }
    }

    @Test
    fun wiringAndVersion() {
        assertTrue(src("MainActivity.kt").contains("beijing_ring5"))
        assertTrue(src("BeijingTemplate.kt").contains("loadedId"))
        assertTrue(src("World.kt").contains("BEIJING5"))
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 350"))
        assertTrue(gradle.contains("versionName = \"6.199.0\""))
    }
}
