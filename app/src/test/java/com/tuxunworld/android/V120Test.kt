package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.20.0: star gate + star-sand dimension. Generator split (main
 * formulas untouched), dimension terrain/materials, arrival platform,
 * gate block rules and dimension save fields.
 */
class V120Test {

    private fun dimWorld(seed: Long = 424242L) = World(
        World.StarDimension.seedFor(seed),
        generatorVersion = 1, exaggerated = false, dimension = 1
    )

    @Test
    fun dimensionSeedDerivedAndStable() {
        assertEquals(
            World.StarDimension.seedFor(123L),
            World.StarDimension.seedFor(123L)
        )
        assertNotEquals(123L, World.StarDimension.seedFor(123L))
        assertTrue(dimWorld().isDimension)
        assertFalse(World(1L).isDimension)
    }

    @Test
    fun mainWorldTerrainUnchangedByDimensionCode() {
        // Golden heights for a legacy world: dimension branching must
        // not perturb the main formulas.
        val main = World(987654321L, generatorVersion = 1)
        val before = (0 until 40).map { main.terrainHeight(it * 37 - 500, it * 53 - 700) }
        val dim = dimWorld(987654321L)
        val dimHeights = (0 until 40).map { dim.terrainHeight(it * 37 - 500, it * 53 - 700) }
        val after = (0 until 40).map { main.terrainHeight(it * 37 - 500, it * 53 - 700) }
        assertEquals(before, after)
        assertNotEquals(before, dimHeights)
        // Generator v7 main world also differs from the dimension.
        val main7 = World(987654321L, generatorVersion = 7)
        assertNotEquals(
            (0 until 20).map { main7.terrainHeight(it * 61, it * 47) },
            (0 until 20).map { dim.terrainHeight(it * 61, it * 47) }
        )
    }

    @Test
    fun dimensionTerrainMaterialsAndLavaPools() {
        val dim = dimWorld()
        var lava = 0
        var starSand = 0
        var emberRock = 0
        var emberOre = 0
        val allowedSurface = setOf(
            Blocks.STAR_SAND, Blocks.EMBER_ROCK, Blocks.EMBER_ORE,
            Blocks.LAVA, Blocks.DEAD_BUSH, Blocks.GRASS_TUFT,
            Blocks.EMBER_BLOCK, Blocks.STAR_GATE, Blocks.STAR_GATE_TOP,
            Blocks.AIR
        )
        for (cz in -14..14) for (cx in -14..14) {
            val chunk = dim.generateChunkData(cx, cz)
            for (lz in 0 until 16) for (lx in 0 until 16) {
                var top = Blocks.AIR
                for (y in 80 downTo 0) {
                    val b = chunk[(y * 16 + lz) * 16 + lx]
                    if (b == Blocks.EMBER_ORE) emberOre++
                    if (top == Blocks.AIR && b != Blocks.AIR) top = b
                }
                assertTrue(
                    "surface $top at $cx,$cz $lx,$lz",
                    top in allowedSurface
                )
                when (top) {
                    Blocks.LAVA -> lava++
                    Blocks.STAR_SAND -> starSand++
                    Blocks.EMBER_ROCK -> emberRock++
                }
            }
        }
        assertTrue("lava pools exist: $lava", lava > 20)
        assertTrue("star sand plains exist: $starSand", starSand > 500)
        assertTrue("ember hills exist: $emberRock", emberRock > 100)
        assertTrue("ember ore exists: $emberOre", emberOre > 20)
    }

    @Test
    fun arrivalPlatformDeterministicWithGate() {
        val dim = dimWorld()
        val spawn = dim.spawnBlock()
        assertTrue(spawn[1] > World.SEA + 1)
        // Install chunks around spawn and read the platform back.
        for (dz in -1..1) for (dx in -1..1) {
            dim.ensureChunk(
                dim.chunkXOf(spawn[0]) + dx, dim.chunkZOf(spawn[2]) + dz
            )
        }
        assertEquals(
            Blocks.EMBER_ROCK,
            dim.get(spawn[0], spawn[1], spawn[2])
        )
        assertEquals(
            Blocks.STAR_GATE,
            dim.get(spawn[0], spawn[1] + 1, spawn[2] - 2)
        )
        assertEquals(
            Blocks.STAR_GATE_TOP,
            dim.get(spawn[0], spawn[1] + 2, spawn[2] - 2)
        )
        assertEquals(
            Blocks.EMBER_BLOCK,
            dim.get(spawn[0] - 3, spawn[1] + 1, spawn[2] - 3)
        )
        // No lava on the platform.
        for (dz in -3..3) for (dx in -3..3) {
            assertNotEquals(
                Blocks.LAVA,
                dim.get(spawn[0] + dx, spawn[1] + 1, spawn[2] + dz)
            )
        }
        // Same seed, same platform.
        val dim2 = dimWorld()
        assertEquals(spawn.toList(), dim2.spawnBlock().toList())
    }

    @Test
    fun dimensionHasNoVillagesOrWaterfalls() {
        val dim = dimWorld()
        for (rz in -3..3) for (rx in -3..3) {
            assertNull(dim.villageCenter(rx, rz))
        }
        assertTrue(dim.waterfallSitesNear(0f, 0f, 200f).isEmpty())
        assertEquals(Survival.Biome.DESERT, dim.biomeAt(10, 10))
    }

    @Test
    fun starGateBlockRulesAndRecipes() {
        assertTrue(Blocks.isStarGate(Blocks.STAR_GATE))
        assertTrue(Blocks.isStarGate(Blocks.STAR_GATE_TOP))
        assertFalse(Blocks.isSolid(Blocks.STAR_GATE))
        assertTrue(Blocks.isTransparent(Blocks.STAR_GATE))
        assertTrue(Blocks.isShape(Blocks.STAR_GATE))
        assertEquals(0f, Blocks.collisionHeight(Blocks.STAR_GATE))
        assertFalse(Blocks.isSolid(Blocks.LAVA))
        assertEquals(
            Blocks.STAR_GATE.toInt(),
            Blocks.baseItem(Blocks.STAR_GATE_TOP)
        )
        assertEquals(
            Blocks.STAR_GATE.toInt(), Drops.yieldFor(Blocks.STAR_GATE_TOP)
        )
        assertNull(Drops.yieldFor(Blocks.LAVA))
        assertEquals(
            Items.EMBER_CRYSTAL, Drops.yieldFor(Blocks.EMBER_ORE)
        )
        assertTrue(Blocks.STAR_GATE.toInt() in Blocks.PLACEABLE)
        assertFalse(Blocks.STAR_GATE_TOP.toInt() in Blocks.PLACEABLE)
        assertFalse(Blocks.LAVA.toInt() in Blocks.PLACEABLE)
        assertTrue(Blocks.EMBER_BLOCK.toInt() in Blocks.PLACEABLE)
        val gate = Crafting.RECIPES.first {
            it.result == Blocks.STAR_GATE.toInt()
        }
        assertEquals(2, gate.cost[Blocks.CRYSTAL.toInt()])
        assertEquals(4, gate.cost[Blocks.STONE_BRICK.toInt()])
        assertEquals(2, gate.cost[Blocks.GOLD.toInt()])
        val ember = Crafting.RECIPES.first {
            it.result == Blocks.EMBER_BLOCK.toInt()
        }
        assertEquals(4, ember.cost[Items.EMBER_CRYSTAL])
        assertEquals("星门", Items.name(Blocks.STAR_GATE.toInt()))
        assertEquals("熔晶", Items.name(Items.EMBER_CRYSTAL))
        assertEquals(10, Experience.xpForBlock(Blocks.EMBER_ORE))
    }

    @Test
    fun emberBeastNumbers() {
        assertEquals(18, Survival.EMBER_BEAST_MAX_HEALTH)
        assertEquals(4, Survival.EMBER_BEAST_DAMAGE)
        assertTrue(
            Survival.EMBER_BEAST_SPEED < Survival.MONSTER_SPEED
        )
        assertEquals(8, Experience.XP_EMBER_BEAST)
        assertTrue(Survival.LAVA_DAMAGE > 0)
    }

    @Test
    fun dimensionSaveFieldsRoundTripAndOldDefault() {
        val meta = SaveMeta(
            name = "维度世界", seed = 777L, dimension = 1,
            hasMainPos = true, mainX = 10.5f, mainY = 22f, mainZ = -3.5f,
            hasDimPos = true, dimX = 1.5f, dimY = 20f, dimZ = 8.5f
        )
        val decoded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(1, decoded.dimension)
        assertTrue(decoded.hasMainPos)
        assertEquals(10.5f, decoded.mainX)
        assertEquals(22f, decoded.mainY)
        assertEquals(-3.5f, decoded.mainZ)
        assertTrue(decoded.hasDimPos)
        assertEquals(1.5f, decoded.dimX)
        assertEquals(20f, decoded.dimY)
        assertEquals(8.5f, decoded.dimZ)
        // Old save without the fields: main world, no saved positions.
        val old = SaveStore.decodeMeta("name=老世界\nseed=5\npx=1\npy=20\npz=2\n")
        assertEquals(0, old.dimension)
        assertFalse(old.hasMainPos)
        assertFalse(old.hasDimPos)
        // Corrupt dimension value clamps into range.
        val bad = SaveStore.decodeMeta("name=x\nseed=5\ndimension=99\n")
        assertEquals(1, bad.dimension)
    }

    @Test
    fun dimensionEditsEncodeRoundTripSeparateFromMain() {
        val main = World(555L, generatorVersion = 7)
        main.set(3, 30, 4, Blocks.PLANKS)
        val dim = dimWorld(555L)
        dim.set(3, 30, 4, Blocks.EMBER_BLOCK)
        dim.set(-20, 25, 40, Blocks.STAR_GATE)
        val dimBytes = dim.encodeEdits()
        val dim2 = dimWorld(555L)
        assertTrue(dim2.applyEncoded(dimBytes))
        dim2.ensureChunk(0, 0)
        dim2.ensureChunk(dim2.chunkXOf(-20), dim2.chunkZOf(40))
        assertEquals(Blocks.EMBER_BLOCK, dim2.get(3, 30, 4))
        assertEquals(Blocks.STAR_GATE, dim2.get(-20, 25, 40))
        // Main world edits untouched by dimension data.
        val main2 = World(555L, generatorVersion = 7)
        assertTrue(main2.applyEncoded(main.encodeEdits()))
        main2.ensureChunk(0, 0)
        assertEquals(Blocks.PLANKS, main2.get(3, 30, 4))
    }

    @Test
    fun surfaceEstimateDimensionMaterials() {
        val dim = dimWorld()
        var sawLava = false
        var sawSand = false
        for (z in -300..300 step 7) for (x in -300..300 step 7) {
            val est = dim.surfaceEstimate(x, z)
            assertTrue(
                est[1].toByte() in setOf(
                    Blocks.LAVA, Blocks.EMBER_ROCK, Blocks.STAR_SAND
                )
            )
            if (est[1].toByte() == Blocks.LAVA) sawLava = true
            if (est[1].toByte() == Blocks.STAR_SAND) sawSand = true
        }
        assertTrue(sawLava)
        assertTrue(sawSand)
    }
}
