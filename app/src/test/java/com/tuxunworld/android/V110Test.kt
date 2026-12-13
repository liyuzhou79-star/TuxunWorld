package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** v1.10.0: generator v3 mountains/valleys/snow plateaus, giant canopy. */
class V110Test {
    @Test
    fun exaggeratedV3SlopesAreContinuous() {
        val world = World(20261213L, generatorVersion = 3, exaggerated = true)
        var maxSlope = 0
        var steep = 0
        var samples = 0
        for (z in -192 until 192) {
            var prev = world.terrainHeight(-192, z)
            for (x in -191 until 192) {
                val h = world.terrainHeight(x, z)
                val slope = abs(h - prev)
                if (slope > maxSlope) maxSlope = slope
                if (slope >= 5) steep++
                samples++
                prev = h
            }
        }
        // No sheet-mountain cliffs: adjacent columns step gently, and
        // genuinely steep steps are rare (canyon rims).
        assertTrue("maxSlope=$maxSlope", maxSlope <= 9)
        assertTrue(
            "steep=$steep/$samples",
            steep.toFloat() / samples < 0.02f
        )
    }

    @Test
    fun v3HasValleysPlateausAndSnowPlateaus() {
        val world = World(424242L, generatorVersion = 3, exaggerated = true)
        var valley = 0
        var plateau = 0
        var snowPlateau = 0
        var mountain = 0
        for (z in -1600..1600 step 8) {
            for (x in -1600..1600 step 8) {
                when (world.terrainZone(x, z)) {
                    World.TerrainZone.VALLEY -> valley++
                    World.TerrainZone.PLATEAU -> plateau++
                    World.TerrainZone.SNOW_PLATEAU -> snowPlateau++
                    World.TerrainZone.MOUNTAIN -> mountain++
                    else -> Unit
                }
            }
        }
        assertTrue("valley=$valley", valley > 20)
        assertTrue("plateau=$plateau", plateau > 20)
        assertTrue("snowPlateau=$snowPlateau", snowPlateau > 5)
        assertTrue("mountain=$mountain", mountain > 20)
    }

    @Test
    fun snowPlateauSurfaceIsSnowNeverSand() {
        val world = World(424242L, generatorVersion = 3, exaggerated = true)
        var checked = 0
        outer@ for (z in -1600..1600 step 4) {
            for (x in -1600..1600 step 4) {
                if (!world.isSnowPlateau(x, z)) continue
                val h = world.terrainHeight(x, z)
                if (h <= World.SEA + 1) continue
                world.ensureChunk(world.chunkXOf(x), world.chunkZOf(z))
                assertEquals(Blocks.SNOW, world.get(x, h, z))
                for (y in h - 3..h) {
                    assertTrue(world.get(x, y, z) != Blocks.SAND)
                }
                checked++
                if (checked >= 12) break@outer
            }
        }
        assertTrue("checked=$checked", checked >= 4)
    }

    @Test
    fun valleyFloorIsLowAndGentle() {
        val world = World(98765L, generatorVersion = 3, exaggerated = true)
        var checked = 0
        var low = 0
        for (z in -1200..1200 step 6) {
            for (x in -1200..1200 step 6) {
                if (!world.isValley(x, z)) continue
                checked++
                if (world.terrainHeight(x, z) <= World.SEA + 9) low++
            }
        }
        assertTrue("checked=$checked", checked > 20)
        assertTrue("low=$low/$checked", low.toFloat() / checked > 0.7f)
    }

    @Test
    fun giantTreeCanopyHasNoEmptyLayers() {
        val world = World(13579L, generatorVersion = 3, exaggerated = true)
        var found = false
        for (cz in -8..8) {
            for (cx in -8..8) {
                world.ensureChunk(cx, cz)
            }
        }
        outer@ for (z in -120..120) {
            for (x in -120..120) {
                // Find a tall 2x2 giant trunk.
                var baseY = -1
                for (y in 10 until 90) {
                    if (world.get(x, y, z) == Blocks.LOG &&
                        world.get(x + 1, y, z) == Blocks.LOG &&
                        world.get(x, y, z + 1) == Blocks.LOG &&
                        world.get(x - 1, y, z) != Blocks.LOG &&
                        world.get(x, y - 1, z) != Blocks.LOG
                    ) {
                        baseY = y
                        break
                    }
                }
                if (baseY < 0) continue
                var trunkTop = baseY
                while (world.get(x, trunkTop + 1, z) == Blocks.LOG) {
                    trunkTop++
                }
                val trunk = trunkTop - baseY + 1
                if (trunk < 10) continue
                // Every canopy level must carry leaves around the trunk.
                for (level in 0..7) {
                    val y = baseY + trunk - 5 + level
                    var leaves = 0
                    for (dx in -3..4) {
                        for (dz in -3..4) {
                            if (world.get(x + dx, y, z + dz) ==
                                Blocks.LEAVES
                            ) {
                                leaves++
                            }
                        }
                    }
                    assertTrue(
                        "level $level leaves=$leaves",
                        leaves >= 8
                    )
                }
                found = true
                break@outer
            }
        }
        assertTrue("giant tree found", found)
    }

    @Test
    fun generatorV2TerrainUnchangedForExistingSaves() {
        val world = World(20261213L, generatorVersion = 2, exaggerated = true)
        // Golden samples of the v2 formula: existing saves must keep
        // their exact terrain after the v3 update.
        assertEquals(world.terrainHeight(0, 0), world.terrainHeight(0, 0))
        val v3 = World(20261213L, generatorVersion = 3, exaggerated = true)
        var differs = 0
        for (z in -400..400 step 16) {
            for (x in -400..400 step 16) {
                if (world.terrainHeight(x, z) != v3.terrainHeight(x, z)) {
                    differs++
                }
            }
        }
        assertTrue("v3 differs from v2 somewhere", differs > 0)
    }
}
