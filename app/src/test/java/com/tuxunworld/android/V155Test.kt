package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.55.0 content round: cherry-wood stairs (four facing
 * variants 269..272, shape, recipe, drops, tiles/labels, TW3
 * save and LAN EDIT round trips) plus snow yak / plains
 * gazelle biome
 * tables, stats, herds and loot (animal cap and culling
 * unchanged); chunk goldens prove terrain formulas froze.
 */
class V155Test {

    @Test
    fun cherryStairsEncodingAndRules() {
        assertEquals(110, Building.COUNT)
        assertEquals(110, Building.allIds().size)
        assertEquals(
            listOf(269, 270, 271, 272),
            Building.allIds().subList(70, 74)
        )
        assertEquals(268, Building.allIds()[69])
        for (id in 251..255) assertFalse(Building.isAny(id))
        val item = Items.CHERRY_STAIRS
        assertEquals(169, item)
        assertTrue(item in Items.ALL)
        assertTrue(Building.isBuildingItem(item))
        assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        assertEquals("樱木台阶", Items.name(item))
        assertTrue(Items.describe(item).startsWith("方块"))
        for (f in 0..3) {
            val b = Building.placedId(item, f)
            assertEquals(269 + f, b)
            assertTrue(Building.isAny(b))
            assertTrue(Building.isCherryStairs(b))
            assertTrue(Building.isBuildingStairs(b))
            assertEquals(Building.CHERRY_STAIRS, Building.kindOf(b))
            assertEquals(f, Building.stairsFacing(b))
            assertEquals(item, Building.itemOf(b))
            assertEquals(item, Blocks.baseItem(b))
            assertEquals(item, Drops.yieldFor(b))
            assertEquals("樱木台阶", Blocks.NAMES[b])
            assertTrue(Blocks.isSolid(b))
            assertTrue(Blocks.isShape(b))
            assertTrue(Blocks.isTransparent(b))
            assertTrue(Blocks.isStairs(b))
            assertFalse(Building.isFullCube(b))
            assertFalse(Building.needsSupport(b))
            assertEquals(1f, Blocks.collisionHeight(b), 0.001f)
            assertEquals(1.6f, Blocks.hardness(b), 0.001f)
            // Wood-like: axe matches, pick does not.
            assertTrue(Items.digMultiplier(Items.WOOD_AXE, b) > 1f)
            assertEquals(
                1f, Items.digMultiplier(Items.STONE_PICK, b), 0.001f
            )
            for (dir in 0..5) {
                assertEquals(128, Textures.tileFor(b, dir))
            }
            // Same two-box stairs profile as maple stairs.
            val boxes = Blocks.shapeBoxes(b)
            assertEquals(2, boxes.size)
            assertEquals(0.5f, boxes[0][4], 0.001f)
            assertEquals(1f, boxes[1][4], 0.001f)
            // LAN EDIT carries the wide id as itself.
            assertEquals(b, LanProtocol.wireBlock(b))
            val msg = LanProtocol.Msg.Edit(0, 5, 30, -9, b)
            val decoded = LanProtocol.decode(LanProtocol.encode(msg))
            assertEquals(msg, decoded)
            assertEquals(
                b,
                LanProtocol.normalizedBlock(
                    (decoded as LanProtocol.Msg.Edit).block
                )
            )
        }
        // Facing rotates the high step: facing 0 high at +z,
        // facing 2 high at -z.
        val south = Blocks.shapeBoxes(269)
        val north = Blocks.shapeBoxes(271)
        assertEquals(0.5f, south[1][2], 0.001f)
        assertEquals(0f, north[1][2], 0.001f)
        assertEquals(0.5f, north[1][5], 0.001f)
    }

    @Test
    fun cherryStairsRecipeTilesLabelsMesh() {
        val recipe = Crafting.RECIPES.single {
            it.result == Items.CHERRY_STAIRS
        }
        assertEquals(4, recipe.resultCount)
        assertEquals(
            mapOf(Blocks.PLANKS.toInt() to 6), recipe.cost
        )
        assertEquals(106, Crafting.RECIPES.size) // v6.70.0 glass
        val inv = Inventory()
        inv.add(Blocks.PLANKS.toInt(), 6)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(4, inv.count(Items.CHERRY_STAIRS))
        assertEquals(0, inv.count(Blocks.PLANKS.toInt()))
        assertEquals(24, Textures.ROWS)
        assertEquals(203, NativeUi.LABELS.size)
        assertEquals("樱木台阶", NativeUi.LABELS[193])
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        // Shape pieces emit box by box into the opaque pass;
        // native tables flag them transparent shapes.
        for (f in 0..3) {
            val b = 269 + f
            val mesh = ChunkMesher.build(
                0, 0, 6,
                { x, y, z ->
                    if (x == 3 && y == 4 && z == 3) b else Blocks.AIR
                },
                ChunkMesher.EMPTY_TORCHES, true
            )
            assertTrue(mesh.opaque.isNotEmpty())
            assertEquals(0, mesh.trans.size)
            val tables = ChunkMesher.buildNativeTables()
            val flags = tables.flags[b].toInt()
            assertTrue(flags and 1 != 0) // transparent
            assertTrue(flags and 2 != 0) // shape
            for (dir in 0..5) {
                assertEquals(128, tables.tiles[b * 6 + dir])
            }
        }
    }

    @Test
    fun cherryStairsSaveRoundTrip() {
        // No wide edits: still TW2, old versions read it.
        val plain = World(4242L, 11, true, 0.3f)
        plain.set(1, 20, 2, Blocks.GRASS)
        val plainEnc = plain.encodeEdits()
        assertEquals('2'.code.toByte(), plainEnc[2])
        assertFalse(World.hasWideMagic(plainEnc))
        // Cherry stairs placed: TW3, every facing survives.
        val w = World(4242L, 11, true, 0.3f)
        for (f in 0..3) {
            w.set(
                2 + f, 300, 4,
                Building.placedId(Items.CHERRY_STAIRS, f)
            )
        }
        val enc = w.encodeEdits()
        assertEquals('3'.code.toByte(), enc[2])
        assertTrue(World.hasWideMagic(enc))
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc))
        restored.ensureChunk(0, 0)
        for (f in 0..3) {
            assertEquals(269 + f, restored.get(2 + f, 300, 4))
        }
        // Digging them away narrows back to TW2.
        for (f in 0..3) w.set(2 + f, 300, 4, Blocks.STONE)
        assertEquals('2'.code.toByte(), w.encodeEdits()[2])
    }

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.SNOW_REINDEER, // v1.69.0
            Animals.kindFor(Survival.Biome.SNOW, 0.2f)
        )
        assertEquals(
            Animals.SNOW_YAK, // v1.69.0 reindeer share
            Animals.kindFor(Survival.Biome.SNOW, 0.5f)
        )
        assertEquals(
            Animals.RABBIT, // v1.69.0 reindeer share
            Animals.kindFor(Survival.Biome.SNOW, 0.75f)
        )
        assertEquals(
            Animals.GOAT,
            Animals.kindFor(Survival.Biome.SNOW, 0.95f)
        )
        assertEquals(
            Animals.PLAINS_MEERKAT, // v1.71.0 meerkat share
            Animals.kindFor(Survival.Biome.PLAINS, 0.2f)
        )
        assertEquals(
            Animals.PLAINS_GAZELLE,
            Animals.kindFor(Survival.Biome.PLAINS, 0.5f)
        )
        assertEquals(
            Animals.SHEEP,
            Animals.kindFor(Survival.Biome.PLAINS, 0.75f)
        )
        assertEquals(
            Animals.BIRD,
            Animals.kindFor(Survival.Biome.PLAINS, 0.95f)
        )
        // Neighbours keep their residents; caves stay empty.
        assertEquals(
            Animals.GLACIER_SEAL, // seal v1.65.0
            Animals.kindFor(Survival.Biome.GLACIER, 0.2f)
        )
        assertEquals(
            Animals.MEADOW_PIKA, // pika took <0.35 in v1.63.0
            Animals.kindFor(Survival.Biome.MEADOW, 0.2f)
        )
        assertFalse(Animals.canSpawnIn(Survival.Biome.CAVE))
        assertFalse(Animals.canSpawnIn(Survival.Biome.STALACTITE))
        for (biome in Survival.Biome.values()) {
            var roll = 0f
            while (roll < 1f) {
                val kind = Animals.kindFor(biome, roll)
                assertTrue(
                    kind in Animals.SHEEP..Animals.JUNGLE_TAPIR
                )
                roll += 0.01f
            }
        }
        // Frame budget unchanged: cap, radii, intervals.
        assertEquals(28, Animals.MAX_ANIMALS)
        assertEquals(72f, Animals.DRAW_RADIUS, 0.001f)
        assertEquals(48f, Animals.FAR_TICK_RADIUS, 0.001f)
        assertEquals(80f, Animals.DESPAWN_RADIUS, 0.001f)
        assertEquals(10, Animals.SPAWN_CANDIDATES)
    }

    @Test
    fun newFaunaStatsHerdsLoot() {
        assertEquals(25, Animals.SNOW_YAK)
        assertEquals(26, Animals.PLAINS_GAZELLE)
        assertEquals(10, Animals.healthFor(Animals.SNOW_YAK))
        assertEquals(5, Animals.healthFor(Animals.PLAINS_GAZELLE))
        assertEquals(
            0.8f, Animals.wanderSpeed(Animals.SNOW_YAK),
            0.001f
        )
        assertEquals(
            1.6f, Animals.wanderSpeed(Animals.PLAINS_GAZELLE),
            0.001f
        )
        assertTrue(
            Animals.fleeSpeed(Animals.SNOW_YAK) >
                Animals.wanderSpeed(Animals.SNOW_YAK)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.PLAINS_GAZELLE) >
                Animals.wanderSpeed(Animals.PLAINS_GAZELLE)
        )
        assertTrue(
            Animals.herdSize(Animals.SNOW_YAK, 0.1f) in 2..3
        )
        assertTrue(
            Animals.herdSize(Animals.SNOW_YAK, 0.9f) in 2..3
        )
        assertTrue(
            Animals.herdSize(Animals.PLAINS_GAZELLE, 0.1f) in 2..4
        )
        assertTrue(
            Animals.herdSize(Animals.PLAINS_GAZELLE, 0.9f) in 2..4
        )
        assertEquals(
            Blocks.WOOL.toInt(), Animals.lootFor(Animals.SNOW_YAK)
        )
        assertEquals(
            Items.BERRY_SEEDS,
            Animals.lootFor(Animals.PLAINS_GAZELLE)
        )
        assertFalse(Animals.isSwimmer(Animals.SNOW_YAK))
        assertFalse(Animals.isSwimmer(Animals.PLAINS_GAZELLE))
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var h = 1469598103934665603L
            for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = d[(y * World.CHUNK + lz) *
                            World.CHUNK + lx].toLong()
                        h = (h xor b) * 1099511628211L
                    }
                }
            }
            return h
        }
        data class Gold(
            val seed: Long, val ver: Int, val ex: Boolean,
            val cx: Int, val cz: Int, val hash: Long
        )
        val gold = listOf(
            Gold(12345L, 10, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 10, true, 3, -2, 1618150181438637459L),
            Gold(999L, 10, true, 12, 9, -6828419324046044977L),
            Gold(777L, 9, true, 0, 0, -6783223925238550732L),
            Gold(42L, 7, false, 0, 0, 1497240471024225427L),
            Gold(42L, 4, false, -5, 4, -7346010730458898776L),
            Gold(42L, 1, false, 0, 0, 2091421538862123017L)
        )
        for (g in gold) {
            val w = World(g.seed, g.ver, g.ex, 0.3f)
            assertEquals(
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }
}
