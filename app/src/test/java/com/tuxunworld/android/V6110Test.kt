package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.11.0: Shuizhai densify + facing + arcade. */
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
    fun facingPrefersBestRoad() {
        // +x minor road vs -x main road: main wins.
        assertEquals(1, ShuizhaiTemplate.facingDir(2, 13, 0, 0))
        // Motorway beats minor, bridge loses to minor.
        assertEquals(2, ShuizhaiTemplate.facingDir(2, 0, 12, 0))
        assertEquals(0, ShuizhaiTemplate.facingDir(2, 0, 10, 0))
        // No road: first open side; enclosed: -1.
        assertEquals(1, ShuizhaiTemplate.facingDir(3, 0, 3, 3))
        assertEquals(-1, ShuizhaiTemplate.facingDir(3, 4, 5, 7))
        assertEquals(4, ShuizhaiTemplate.roadPriority(13))
        assertEquals(0, ShuizhaiTemplate.roadPriority(0))
    }

    @Test
    fun arcadeColumnSpacingAndSignSegments() {
        val cols = (-8..8).filter {
            ShuizhaiTemplate.arcadeColumn(it)
        }
        assertEquals(listOf(-8, -4, 0, 4, 8), cols)
        assertTrue(ShuizhaiTemplate.signSegment(0))
        assertFalse(ShuizhaiTemplate.signSegment(4))
        assertTrue(ShuizhaiTemplate.signSegment(8))
        assertTrue(ShuizhaiTemplate.signSegment(-8))
        assertFalse(ShuizhaiTemplate.signSegment(-4))
    }

    /** Synthetic town: home blocks + main/minor roads. */
    private fun townCode(x: Int, z: Int): Int = when {
        z == 0 -> 13
        z == 40 -> 2
        x in -60..60 && z in 4..12 -> 3
        x in -60..60 && z in 44..52 -> 3
        else -> 0
    }

    @Test
    fun densifyFillsTownNotFields() {
        var filled = 0
        var lots = 0
        var shops = 0
        var homes = 0
        for (lotZ in -20..70 step ShuizhaiTemplate.LOT_D) {
            for (lotX in -64..64 step ShuizhaiTemplate.LOT_W) {
                lots++
                val f = ShuizhaiTemplate.infillForLot(
                    lotX, lotZ, ::townCode
                ) ?: continue
                filled++
                if (f.code == 4) shops++ else homes++
                assertTrue(f.height in 6..18)
                assertEquals(0, f.height % 3)
            }
        }
        // Built-up band fills a solid share of lots,
        // with both shops and alley homes present.
        assertTrue("filled $filled/$lots", filled >= 12)
        assertTrue("shops $shops", shops >= 3)
        assertTrue("homes $homes", homes >= 3)
        // Farmland / empty field: never fills.
        assertNull(
            ShuizhaiTemplate.infillForLot(0, 0) { _, _ -> 8 }
        )
        assertNull(
            ShuizhaiTemplate.infillForLot(0, 0) { _, _ -> 0 }
        )
        // Water or road inside the footprint blocks it.
        assertNull(
            ShuizhaiTemplate.infillForLot(0, 10) { x, z ->
                if (x == 3 && z == 13) 1 else townCode(x, z)
            }
        )
        // Alley gap cells never get a building.
        assertNull(
            ShuizhaiTemplate.infillAt(0, 15, ::townCode)
        )
        assertNull(
            ShuizhaiTemplate.infillAt(8, 15, ::townCode)
        )
    }

    @Test
    fun mainRoadLotsBecomeShops() {
        var sawShop = false
        for (lotX in -64..64 step ShuizhaiTemplate.LOT_W) {
            val f = ShuizhaiTemplate.infillForLot(
                lotX, -10, ::townCode
            ) ?: continue
            // Lot row touching the main road (z=0).
            assertEquals(4, f.code)
            assertTrue(f.height in 9..15)
            sawShop = true
        }
        assertTrue(sawShop)
    }

    @Test
    fun newModelBlocksIsolated() {
        assertEquals(358, Blocks.ARCADE_COLUMN)
        assertEquals(361, Blocks.MODEL_LAST)
        for (b in Blocks.ARCADE_COLUMN..Blocks.WATER_TANK) {
            assertFalse(Blocks.PLACEABLE.contains(b))
            assertTrue(Blocks.NAMES.containsKey(b))
            assertTrue(Blocks.isSolid(b))
            assertTrue(TemplateLibrary.isModelBlock(b))
        }
        // Tiles 186..189 inside the 8x24 atlas.
        for (b in Blocks.ARCADE_COLUMN..Blocks.WATER_TANK) {
            val tile = Textures.tileFor(b, 0)
            assertTrue(tile in 186..189)
            assertTrue(tile < 8 * Textures.ROWS)
        }
    }

    @Test
    fun wiringGuards() {
        val world = src("World.kt")
        assertTrue(world.contains("infillForLot"))
        assertTrue(world.contains("facingDir"))
        assertTrue(world.contains("ARCADE_COLUMN"))
        assertTrue(world.contains("behindArcade"))
        assertTrue(world.contains("ROOF_HOUSE"))
        // Stamp stays template-only.
        assertTrue(world.contains("if (isShuizhai) stampShuizhai"))
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 162"))
        assertTrue(gradle.contains("versionName = \"6.11.0\""))
    }
}
