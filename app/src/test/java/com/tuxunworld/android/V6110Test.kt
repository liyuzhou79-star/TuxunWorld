package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v6.11.0: Shuizhai delisted (save migration) +
 * template map real cartographic rendering.
 */
class V6110Test {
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
    fun removedTemplateMigrates() {
        assertEquals(0, EarthTemplate.migrate(2))
        assertEquals(1, EarthTemplate.migrate(1))
        assertEquals(0, EarthTemplate.migrate(0))
        assertEquals(0, EarthTemplate.migrate(99))
        assertTrue(EarthTemplate.isRemoved(2))
        assertFalse(EarthTemplate.isRemoved(1))
        // Old Shuizhai save: opens as main world, flagged
        // so the loader respawns the player safely.
        val meta = SaveStore.decodeMeta(
            "name=水寨旧档\nearthTemplate=2\nearthScale=1.0\n"
        )
        assertEquals(0, meta.earthTemplate)
        assertTrue(meta.migratedRemovedTemplate)
        assertEquals("水寨旧档", meta.name)
        // Iceland save untouched.
        val ice = SaveStore.decodeMeta("earthTemplate=1\n")
        assertEquals(1, ice.earthTemplate)
        assertFalse(ice.migratedRemovedTemplate)
        // Migrated save lists under the main-world tab.
        val entry = SaveEntry(
            "x", "旧档", 1L, 1L,
            earthTemplate = meta.earthTemplate
        )
        assertEquals(
            listOf(entry),
            TemplateLibrary.tabSaves(listOf(entry), false)
        )
        // A world built with the removed id is procedural,
        // never earth, never crashes.
        val w = World(42L, earthTemplate = 2)
        assertFalse(w.isEarth)
    }

    @Test
    fun catalogDelistedAndAssetsGone() {
        assertEquals(5, TemplateLibrary.CATALOG.size) // v6.500 earth entry
        assertEquals("冰岛", TemplateLibrary.CATALOG[0].name)
        assertTrue(
            TemplateLibrary.CATALOG.none {
                it.previewAsset.contains("shuizhai")
            }
        )
        for (asset in listOf(
            "shuizhai_surface", "shuizhai_height",
            "shuizhai_labels.json", "shuizhai_preview.png"
        )) {
            assertFalse(
                asset,
                repoFile(
                    "app/src/main/assets/earth/$asset"
                ).exists()
            )
        }
        assertFalse(
            repoFile(
                "app/src/main/java/com/tuxunworld/android/" +
                    "ShuizhaiTemplate.kt"
            ).exists()
        )
        // Model blocks stay for old-edit rendering only,
        // still isolated from the catalog.
        assertEquals(357, Blocks.MODEL_LAST)
        for (b in Blocks.MODEL_FIRST..Blocks.MODEL_LAST) {
            assertFalse(Blocks.PLACEABLE.contains(b))
        }
    }

    @Test
    fun realPaletteDistinguishesSurfaces() {
        fun lum(c: Int): Float =
            (0.30f * ((c shr 16) and 0xFF) +
                0.59f * ((c shr 8) and 0xFF) +
                0.11f * (c and 0xFF)) / 255f
        fun blue(c: Int): Int = c and 0xFF
        fun red(c: Int): Int = (c shr 16) and 0xFF
        val glacier = TemplateMap.baseColor(5, 1200f)
        val ocean = TemplateMap.baseColor(0, -200f)
        val blackSand = TemplateMap.baseColor(1, 10f)
        val river = TemplateMap.baseColor(10, 100f)
        val grass = TemplateMap.baseColor(2, 100f)
        // Glacier near-white, black sand near-black.
        assertTrue(lum(glacier) > 0.9f)
        assertTrue(lum(blackSand) < 0.3f)
        // Ocean and river read blue, grass reads green.
        assertTrue(blue(ocean) > red(ocean) + 40)
        assertTrue(blue(river) > red(river) + 60)
        assertTrue(((grass shr 8) and 0xFF) > red(grass))
        // Deep ocean darker than shallow.
        assertTrue(
            lum(TemplateMap.baseColor(0, -400f)) <
                lum(TemplateMap.baseColor(0, -20f))
        )
        assertEquals("冰川", TemplateMap.surfaceName(5))
        assertEquals("黑沙滩", TemplateMap.surfaceName(1))
        assertEquals("河流", TemplateMap.surfaceName(10))
        assertTrue(TemplateMap.LEGEND.size >= 8)
    }

    @Test
    fun contourAndCoastRules() {
        assertTrue(TemplateMap.isContour(190f, 210f))
        assertFalse(TemplateMap.isContour(210f, 260f))
        assertFalse(TemplateMap.isContour(-50f, 50f))
        val plain = TemplateMap.colorFor(2, 100f, 1f, false, false)
        val contour = TemplateMap.colorFor(2, 100f, 1f, true, false)
        val coast = TemplateMap.colorFor(2, 100f, 1f, false, true)
        assertTrue(contour != plain)
        assertTrue(coast != plain)
        // Glacier keeps its white on contour bands.
        assertEquals(
            TemplateMap.colorFor(5, 1200f, 1f, false, false),
            TemplateMap.colorFor(5, 1200f, 1f, true, false)
        )
    }

    @Test
    fun isolationTableThreeCategories() {
        val table = TemplateIsolation.TABLE
        assertTrue(table.size >= 70)
        for (cat in listOf("A", "B", "C")) {
            assertTrue(
                cat,
                table.count { it.category == cat } >= 5
            )
        }
        val items = table.map { it.item }
        // Retained shared systems must stay listed (B).
        for (must in listOf(
            "飞行权限", "世界命名", "删除存档", "光照/发光",
            "传送标点", "背景音乐", "环境音", "天气",
            "大地图", "挖掘放置"
        )) {
            val row = table.first { it.item == must }
            assertEquals(must, "B", row.category)
        }
        for (must in listOf("树木/巨树/倒木", "矿石", "村庄")) {
            assertEquals(
                must, "A",
                table.first { it.item == must }.category
            )
        }
        assertEquals(
            "C",
            table.first { it.item == "模型方块" }.category
        )
        assertTrue(items.distinct().size == items.size)
    }

    @Test
    fun templateChunkHasNoMainWorldContent() {
        val size = EarthTemplate.WIDTH * EarthTemplate.HEIGHT
        val heights = ByteArray(size) { 90 }
        val biomes = ByteArray(size) { 2 }
        EarthTemplate.injectForTest(heights, biomes)
        try {
            val w = World(
                7L, generatorVersion = 37,
                earthTemplate = EarthTemplate.ICELAND
            )
            assertTrue(w.isEarth)
            assertFalse(TemplateIsolation.entities(w))
            assertFalse(TemplateIsolation.mainWorldContent(w))
            val data = w.generateChunkData(0, 0)
            val allowed = setOf(
                Blocks.AIR, Blocks.BEDROCK, Blocks.STONE,
                Blocks.DIRT, Blocks.GRASS, Blocks.WATER,
                Blocks.SAND, Blocks.GRAVEL, Blocks.BASALT,
                Blocks.ICE, Blocks.SNOW
            )
            for (y in 0 until World.HEIGHT) {
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = data.getLocal(lx, y, lz)
                        assertTrue(
                            "block $b at $lx,$y,$lz",
                            b in allowed
                        )
                    }
                }
            }
            // Main world: content allowed, no model blocks
            // in the catalog.
            val main = World(7L, generatorVersion = 37)
            assertTrue(TemplateIsolation.entities(main))
            assertTrue(TemplateIsolation.mainWorldContent(main))
        } finally {
            EarthTemplate.clearForTest()
        }
    }

    @Test
    fun wiringGuards() {
        val mapView = src("MapView.kt")
        assertTrue(mapView.contains("drawLegend(canvas)")) // main only v6.85.0
        assertFalse(mapView.contains("drawPlaceLabels(canvas"))
        assertFalse(mapView.contains("drawTapPopup(canvas"))
        assertTrue(mapView.contains("Template maps: no legend"))
        assertTrue(mapView.contains("!w.isEarth && !w.isEarth1to1 && key !in explored")) // v6.505
        val engine = src("MapEngine.kt")
        assertTrue(engine.contains("templateSample"))
        assertTrue(engine.contains("if (w.isEarth)"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("migratedRemovedTemplate"))
        val renderer = src("Renderer.kt")
        assertTrue(renderer.contains("TemplateIsolation.entities"))
        assertTrue(src("World.kt").contains("generateTemplateChunk"))
        assertFalse(main.contains("shuizhai"))
        assertFalse(src("World.kt").contains("stampShuizhai"))
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 660"))
        assertTrue(gradle.contains("versionName = \"6.509.0\""))
    }
}
