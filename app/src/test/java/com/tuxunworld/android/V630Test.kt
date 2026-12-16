package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v6.3.0 ore/sound/backpack/leaf batch (generator
 * v35, new saves only): five depth-layered ores,
 * crystal cut hard, material digging sounds,
 * creative catalog audit, de-yellowed leaves.
 */
class V630Test {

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
    fun oreLayersDepthLayeredV35() {
        val layers = Underground.layers(128, 35)
        assertEquals(4, layers.size)
        val lava = layers[0]
        val deep = layers[1]
        val cavern = layers[2]
        val shallow = layers[3]
        // Shallow: coal + copper lead.
        assertTrue(shallow.copper > 0f)
        assertTrue(shallow.coal > shallow.copper)
        assertEquals(0f, shallow.crystal, 0f)
        assertEquals(0f, shallow.yaoDiamond, 0f)
        // Mid: iron/gold/azure.
        assertTrue(cavern.azure > 0f)
        assertTrue(deep.azure > 0f)
        assertTrue(deep.gold > cavern.gold)
        // Deep: starlight/jade appear.
        assertTrue(deep.starlight > 0f)
        assertTrue(deep.jade > 0f)
        // Yao diamond: lava layer only, rarest.
        assertTrue(lava.yaoDiamond > 0f)
        assertTrue(lava.yaoDiamond < lava.jade)
        assertEquals(0f, deep.yaoDiamond, 0f)
        // Crystal cut hard everywhere (was everywhere).
        assertTrue(deep.crystal <= 0.003f)
        assertTrue(lava.crystal <= 0.004f)
        assertTrue(cavern.crystal <= 0.001f)
    }

    @Test
    fun oldGeneratorOreTableUnchanged() {
        for (v in intArrayOf(0, 12, 28, 34)) {
            val layers = Underground.layers(128, v)
            for (layer in layers) {
                assertEquals(0f, layer.copper, 0f)
                assertEquals(0f, layer.azure, 0f)
                assertEquals(0f, layer.starlight, 0f)
                assertEquals(0f, layer.jade, 0f)
                assertEquals(0f, layer.yaoDiamond, 0f)
            }
            assertEquals(0.008f, layers[0].crystal, 0f)
            assertEquals(0.007f, layers[1].crystal, 0f)
            assertEquals(0.020f, layers[3].coal, 0f)
        }
    }

    @Test
    fun crystalClusterRareInV35() {
        val world = src("World.kt")
        assertTrue(world.contains("generatorVersion >= 35) 0.98f"))
        assertTrue(world.contains("generatorVersion >= 35) 0.80f"))
    }

    @Test
    fun newOresNamedTiledHard() {
        val ores = listOf(
            Blocks.COPPER_ORE, Blocks.AZURE_ORE,
            Blocks.STARLIGHT_ORE, Blocks.JADE_ORE,
            Blocks.YAO_DIAMOND_ORE
        )
        val tiles = ores.map { Textures.tileFor(it, 0) }
        assertEquals(5, tiles.toSet().size)
        for (ore in ores) {
            assertTrue(Blocks.NAMES[ore]!!.endsWith("矿石"))
            assertTrue(ore in Blocks.PLACEABLE)
            assertTrue(Blocks.hardness(ore) >= 3.6f)
            assertTrue(Items.isStoneLike(ore))
            assertTrue(Blocks.color(ore) != 0xFFFFFFFF.toInt())
        }
        assertEquals(24, Textures.ROWS)
        assertTrue(
            Blocks.hardness(Blocks.YAO_DIAMOND_ORE) >
                Blocks.hardness(Blocks.CRYSTAL)
        )
    }

    @Test
    fun copperAndYaoChainWired() {
        val outputs = Crafting.RECIPES.map { it.result }
        assertTrue(Items.COPPER_INGOT in outputs)
        assertTrue(Items.YAO_DIAMOND in outputs)
        assertTrue(Items.YAO_PICK in outputs)
        assertTrue(Items.isTool(Items.YAO_PICK))
        assertTrue(Items.maxDurability(Items.YAO_PICK) > 320)
        assertTrue(
            Items.digMultiplier(Items.YAO_PICK, Blocks.STONE) >
                Items.digMultiplier(Items.IRON_PICK, Blocks.STONE)
        )
    }

    @Test
    fun materialSoundsDistinct() {
        assertEquals(
            SoundFx.MAT_WOOD, SoundFx.materialOf(Blocks.LOG)
        )
        assertEquals(
            SoundFx.MAT_SOIL, SoundFx.materialOf(Blocks.DIRT)
        )
        assertEquals(
            SoundFx.MAT_SAND, SoundFx.materialOf(Blocks.SAND)
        )
        assertEquals(
            SoundFx.MAT_SNOW, SoundFx.materialOf(Blocks.SNOW)
        )
        assertEquals(
            SoundFx.MAT_GLASS, SoundFx.materialOf(Blocks.GLASS)
        )
        assertEquals(
            SoundFx.MAT_ORE,
            SoundFx.materialOf(Blocks.YAO_DIAMOND_ORE)
        )
        assertEquals(
            SoundFx.MAT_LEAF, SoundFx.materialOf(Blocks.LEAVES)
        )
        assertEquals(
            SoundFx.MAT_STONE, SoundFx.materialOf(Blocks.STONE)
        )
        val rates = (0..7).map { SoundFx.materialRate(it) }
        assertEquals(8, rates.toSet().size)
        val main = src("MainActivity.kt")
        assertTrue(main.contains("playBreakBlock(block)"))
        assertTrue(main.contains("playPlaceBlock(block)"))
        assertTrue(main.contains("playDigTick(block)"))
    }

    @Test
    fun creativeCatalogComplete() {
        // Every placeable block and every item is in
        // the creative catalog with a real name and
        // description; nothing falls back to "物品".
        for (item in Blocks.PLACEABLE + Items.ALL) {
            val name = Items.name(item)
            assertTrue("name $item", name.isNotBlank())
            assertTrue("name $item=$name", name != "物品")
            assertTrue(
                "describe $item",
                Items.describe(item).isNotBlank()
            )
        }
        // Obsidian / cobblestone icon colour fallback
        // fixed (was plain white).
        assertTrue(
            Blocks.color(Blocks.OBSIDIAN) != 0xFFFFFFFF.toInt()
        )
        assertTrue(
            Blocks.color(Blocks.COBBLESTONE) !=
                0xFFFFFFFF.toInt()
        )
        // Infinity badge no longer a black slab.
        val main = src("MainActivity.kt")
        assertTrue(main.contains("0x590A1620"))
    }

    @Test
    fun leavesGreenNotYellow() {
        for (leaf in listOf(
            Blocks.LEAVES, Blocks.LEAVES_DARK,
            Blocks.LEAVES_LIGHT
        )) {
            val c = Blocks.color(leaf)
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            assertTrue("leaf $leaf r=$r g=$g", g > r)
        }
        // Dark/light leaves have their own tiles now.
        val tiles = listOf(
            Blocks.LEAVES, Blocks.LEAVES_DARK,
            Blocks.LEAVES_LIGHT
        ).map { Textures.tileFor(it, 0) }
        assertEquals(3, tiles.toSet().size)
    }

    @Test
    fun versionPins630() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 292"))
        assertTrue(gradle.contains("versionName = \"6.141.0\""))
        assertTrue(
            src("MainActivity.kt")
                .contains("generatorVersion = 40")
        )
        assertTrue(src("SaveStore.kt").contains("coerceIn(1, 40)"))
        assertTrue(src("Lan.kt").contains("coerceIn(1, 40)"))
    }
}
