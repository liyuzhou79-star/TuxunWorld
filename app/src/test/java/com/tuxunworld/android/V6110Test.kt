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
        assertEquals(1, TemplateLibrary.CATALOG.size)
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
    fun placeLabelsTieredByZoom() {
        assertTrue(TemplateMap.ICELAND_PLACES.size >= 12)
        assertTrue(TemplateMap.labelVisible(1, 0.03f))
        assertFalse(TemplateMap.labelVisible(3, 0.03f))
        assertTrue(TemplateMap.labelVisible(3, 0.2f))
        assertEquals(
            "雷克雅未克",
            TemplateMap.nearestPlace(1, -2251, 1482, 100)
        )
        assertNull(TemplateMap.nearestPlace(1, 0, 0, 50))
        assertNull(TemplateMap.nearestPlace(0, -2251, 1482, 500))
    }

    @Test
    fun wiringGuards() {
        val mapView = src("MapView.kt")
        assertTrue(mapView.contains("drawPlaceLabels"))
        assertTrue(mapView.contains("地表图例"))
        assertTrue(mapView.contains("!w.isEarth && key !in explored"))
        val engine = src("MapEngine.kt")
        assertTrue(engine.contains("templateSample"))
        assertTrue(engine.contains("if (w.isEarth)"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("migratedRemovedTemplate"))
        assertFalse(main.contains("shuizhai"))
        assertFalse(src("World.kt").contains("stampShuizhai"))
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 162"))
        assertTrue(gradle.contains("versionName = \"6.11.0\""))
    }
}
