package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v6.4.0 map redo: one sampler for big map, minimap,
 * legend and highlight; overlay highlight; legend
 * counted from the grid; parallel rows; decluttered
 * markers; scale bar; directional hillshade.
 */
class V640Test {

    private fun repoFile(path: String): File {
        val candidates = listOf(
            File(path),
            File("../$path"),
            File("repo/$path"),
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

    private fun grid(): MapEngine.Grid {
        // 4x3 grid: plains, fused canyon-in-meadow,
        // sea, snow.
        val plains = (Survival.Biome.PLAINS.ordinal + 1).toByte()
        val canyon = (Survival.Biome.CANYON.ordinal + 1).toByte()
        val meadow = (Survival.Biome.MEADOW.ordinal + 1).toByte()
        val snow = (Survival.Biome.SNOW.ordinal + 1).toByte()
        val biome = byteArrayOf(
            plains, canyon, MapEngine.SEA_ID, snow,
            plains, canyon, MapEngine.SEA_ID, snow,
            meadow, meadow, plains, plains
        )
        val parent = byteArrayOf(
            plains, meadow, MapEngine.SEA_ID, snow,
            plains, meadow, MapEngine.SEA_ID, snow,
            meadow, meadow, plains, plains
        )
        return MapEngine.Grid(
            0, 0, 10, 4, 3,
            IntArray(12) { 0xFF408040.toInt() },
            biome, parent
        )
    }

    @Test
    fun highlightMaskLightsDerivedWithParent() {
        val mask = MapEngine.highlightMask(
            grid(), Survival.Biome.MEADOW
        )
        // Fused canyon cells (1, 5) light with the
        // meadow parent; true meadow (8, 9) lights;
        // plains/sea/snow stay transparent.
        val lit = mask.indices.filter { mask[it] != 0 }
        assertEquals(listOf(1, 5, 8, 9), lit)
        // Solid translucent fill, not an outline and
        // not fully opaque.
        val alpha = (mask[1] ushr 24) and 0xFF
        assertTrue(alpha in 0x80..0xE0)
        // Tapping canyon lights only canyon cells.
        val canyonMask = MapEngine.highlightMask(
            grid(), Survival.Biome.CANYON
        )
        assertEquals(
            listOf(1, 5),
            canyonMask.indices.filter { canyonMask[it] != 0 }
        )
    }

    @Test
    fun distributionCountsVisibleCropByParent() {
        val (counts, sea) = MapEngine.distribution(
            grid(), 0.0, 0.0, 39.0, 29.0
        )
        assertEquals(2, sea)
        assertEquals(4, counts[Survival.Biome.PLAINS])
        // Canyon counts as its meadow parent.
        assertEquals(4, counts[Survival.Biome.MEADOW])
        assertEquals(2, counts[Survival.Biome.SNOW])
        assertEquals(null, counts[Survival.Biome.CANYON])
        // Crop to the left half only.
        val (half, halfSea) = MapEngine.distribution(
            grid(), 0.0, 0.0, 15.0, 29.0
        )
        assertEquals(0, halfSea)
        assertEquals(2, half[Survival.Biome.PLAINS])
        assertEquals(4, half[Survival.Biome.MEADOW])
    }

    @Test
    fun hillshadeIsDirectional() {
        // Rising toward SE faces NW light: brighter.
        val seRise = MapEngine.hillshade(50, 54, 54, 20, 2)
        // Rising toward NW turns away: darker.
        val nwRise = MapEngine.hillshade(54, 50, 50, 20, 2)
        val flat = MapEngine.hillshade(50, 50, 50, 20, 2)
        assertTrue(seRise > flat)
        assertTrue(nwRise < flat)
        assertTrue(seRise <= 1.45f && nwRise >= 0.55f) // v6.141 wider
    }

    @Test
    fun waterDepthAndVividContrast() {
        val shallow = MapEngine.waterColor(19, 20)
        val deep = MapEngine.waterColor(-20, 20)
        fun lum(c: Int) = 0.30f * ((c shr 16) and 0xFF) +
            0.59f * ((c shr 8) and 0xFF) +
            0.11f * (c and 0xFF)
        assertTrue(lum(shallow) > lum(deep) + 30f)
        // Vivid pushes a muted green further from grey.
        val muted = 0xFF6E8A5E.toInt()
        val vivid = MapEngine.vivid(muted)
        fun spread(c: Int): Int {
            val ch = listOf(
                (c shr 16) and 0xFF, (c shr 8) and 0xFF,
                c and 0xFF
            )
            return ch.max() - ch.min()
        }
        assertTrue(spread(vivid) > spread(muted))
        // Unexplored keeps hue order, darker not grey.
        val un = MapEngine.unexplored(0xFFEDC978.toInt())
        assertTrue(((un shr 16) and 0xFF) >
            ((un shr 8) and 0xFF))
        assertTrue(((un shr 8) and 0xFF) > (un and 0xFF))
    }

    @Test
    fun scaleBarNiceLengths() {
        // 0.55 px/block, 120px target -> fits 200 blocks.
        val (blocks, px) = MapEngine.scaleBar(0.55f, 120f)
        assertEquals(200, blocks)
        assertTrue(px <= 120f)
        // 20k span on 1080px: scale 0.054 -> 2000 blocks.
        assertEquals(
            2000, MapEngine.scaleBar(0.054f, 120f).first
        )
        // 200k span: scale 0.0054 -> 20000 blocks.
        assertEquals(
            20000, MapEngine.scaleBar(0.0054f, 120f).first
        )
        assertEquals(0, MapEngine.scaleBar(0f, 120f).first)
    }

    @Test
    fun markerDeclutterBudgets() {
        assertEquals(0, MapEngine.nameBudget(0.02f))
        assertEquals(0, MapEngine.infoBudget(0.02f))
        assertTrue(MapEngine.nameBudget(0.55f) in 12..20)
        assertTrue(
            MapEngine.infoBudget(0.55f) <
                MapEngine.nameBudget(0.55f)
        )
        // 30k legend rule and 200k span unchanged.
        assertTrue(MapMarkers.buildingsVisible(30000f))
        assertTrue(!MapMarkers.buildingsVisible(30001f))
        assertEquals(200000f, MapView.MAX_SPAN_BLOCKS, 0f)
    }

    @Test
    fun unifiedSamplerWiring() {
        val map = src("MapView.kt")
        // Base render through the engine, overlay mask,
        // legend from grid, no legend thread, no baked
        // highlight, parallel bands.
        assertTrue(map.contains("MapEngine.sample("))
        assertFalse(map.contains("rebuildHighlightMask()"))
        assertFalse(map.contains("MapEngine.distribution("))
        assertTrue(map.contains("newFixedThreadPool(4)"))
        assertTrue(!map.contains("legendExecutor"))
        assertTrue(!map.contains("cacheHighlight"))
        assertTrue(!map.contains("highlightOverlay"))
        // Minimap shares the same pipeline.
        val hud = src("HudView.kt")
        assertTrue(hud.contains("MapEngine.colorAt("))
        // Parent from known display, no double decision.
        assertTrue(
            src("World.kt").contains("fun parentBiomeOf(")
        )
    }

    @Test
    fun versionPins640() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 440"))
        assertTrue(gradle.contains("versionName = \"6.289.0\""))
    }
}
