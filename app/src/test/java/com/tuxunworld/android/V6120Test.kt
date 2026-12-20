package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v6.12.0 Beijing ring-2 template: real outlines on a
 * superflat grass plain, 1 block = 0.5 m default,
 * pin name preview before teleport, high-detail city
 * map with no labels, isolation three categories.
 */
class V6120Test {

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

    @Test
    fun catalogBeijingAndMigration() {
        val bj = TemplateLibrary.CATALOG.first {
            it.id == EarthTemplate.BEIJING
        }
        assertEquals("北京 · 二环", bj.name)
        assertEquals(0.5f, bj.baseMetersPerCell)
        assertEquals(
            "北京", TemplateLibrary.filter("亚洲")[0].city
        )
        assertEquals(3, EarthTemplate.migrate(3))
        assertEquals(0, EarthTemplate.migrate(2))
        // Scale label: default 0.5 m per block.
        assertTrue(
            TemplateLibrary.scaleLabel(bj, 1f)
                .contains("1.00x")
        )
    }

    @Test
    fun assetsBakedAndBounded() {
        val asset = repoFile(
            "app/src/main/assets/earth/beijing_ring2"
        )
        assertTrue(asset.exists())
        // Ring-2 full vector asset stays near 0.5 MB.
        assertTrue(asset.length() in 300_000..900_000)
        val preview = repoFile(
            "app/src/main/assets/earth/beijing_preview.png"
        )
        assertTrue(preview.exists())
        assertTrue(preview.length() < 600_000)
        val credits = repoFile("CREDITS.md").readText()
        assertTrue(credits.contains("OpenStreetMap"))
        assertTrue(credits.contains("ODbL"))
    }

    @Test
    fun syntheticColumnNameAndMap() {
        BeijingTemplate.injectForTest()
        try {
            val b = BeijingTemplate.columnAt(0, 0)
            assertEquals(BeijingTemplate.BUILDING, b.kind)
            assertEquals(34, b.heightM)
            assertEquals("天安门", b.name)
            val road = BeijingTemplate.columnAt(0, 60)
            assertEquals(BeijingTemplate.ROAD, road.kind)
            assertEquals("长安街", road.name)
            val plain = BeijingTemplate.columnAt(500, 500)
            assertEquals(BeijingTemplate.GRASS, plain.kind)
            // Pin preview names the place before teleport.
            assertEquals(
                "天安门", BeijingTemplate.nameAt(0, 0)
            )
            assertEquals(
                "长安街", BeijingTemplate.nameAt(30, 58)
            )
            assertEquals(
                "", BeijingTemplate.nameAt(4000, 4000)
            )
            // Map colours: building/road/grass differ.
            val cb = BeijingTemplate.mapColor(b)
            val cr = BeijingTemplate.mapColor(road)
            val cg = BeijingTemplate.mapColor(plain)
            assertTrue(cb != cr && cr != cg && cb != cg)
        } finally {
            BeijingTemplate.clearForTest()
        }
    }

    @Test
    fun beijingChunkSuperflatIsolated() {
        BeijingTemplate.injectForTest()
        try {
            val w = World(
                7L, generatorVersion = 37,
                earthTemplate = EarthTemplate.BEIJING
            )
            assertTrue(w.isEarth)
            assertTrue(w.isBeijing)
            assertFalse(TemplateIsolation.entities(w))
            assertFalse(TemplateIsolation.mainWorldContent(w))
            // Superflat: same ground everywhere.
            assertEquals(
                w.terrainHeight(0, 0),
                w.terrainHeight(5000, -5000)
            )
            val data = w.generateChunkData(0, 0)
            val allowed = setOf(
                Blocks.AIR, Blocks.BEDROCK, Blocks.STONE,
                Blocks.DIRT, Blocks.GRASS, Blocks.WATER,
                Blocks.GRAVEL
            ) + (Blocks.MODEL_FIRST..Blocks.MODEL_LAST)
            var topBuilding = -1
            for (y in 0 until World.HEIGHT) {
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = data.getLocal(lx, y, lz)
                        assertTrue(
                            "block $b at $lx,$y,$lz",
                            b in allowed
                        )
                        if (b == Blocks.GOV_FACADE ||
                            b == Blocks.ROOF_FLAT
                        ) {
                            topBuilding = maxOf(topBuilding, y)
                        }
                    }
                }
            }
            // 34 m at 0.5 m/block = 68 blocks of building.
            val ground = BeijingTemplate.GROUND + w.yOffset
            assertEquals(ground + 68, topBuilding)
            // Grass plain away from the building
            // (chunk 0,0 is inside its footprint).
            val plain = w.generateChunkData(20, 20)
            assertEquals(
                Blocks.GRASS,
                plain.getLocal(0, ground, 0)
            )
        } finally {
            BeijingTemplate.clearForTest()
        }
    }

    @Test
    fun wiringGuards() {
        val world = src("World.kt")
        assertTrue(world.contains("generateBeijingChunk"))
        assertTrue(world.contains("isBeijing"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("beijing_ring2"))
        assertTrue(main.contains("BeijingTemplate.nameAt"))
        assertTrue(main.contains("传送到\$placeName"))
        val map = src("MapEngine.kt")
        assertTrue(map.contains("BeijingTemplate.mapColor"))
        val mapView = src("MapView.kt")
        // Map surface stays label-free.
        assertTrue(mapView.contains("if (!w.isEarth && !w.isEarth1to1)")) // v6.505 earth isolation
        val hud = src("HudView.kt")
        assertTrue(hud.contains("BeijingTemplate.nameAt"))
    }

    @Test
    fun versionPins612() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 659"))
        assertTrue(gradle.contains("versionName = \"6.508.0\""))
    }
}
