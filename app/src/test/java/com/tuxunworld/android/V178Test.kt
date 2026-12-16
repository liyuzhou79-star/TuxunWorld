package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.78.0: wooden arch bridge deck (305..308) + reef
 * turtle / jungle tapir. Chunk goldens prove terrain
 * formulas froze.
 */
class V178Test {

    @Test
    fun archDeckEncodingAndRules() {
        assertEquals(110, Building.COUNT)
        assertEquals(110, Building.allIds().size)
        assertEquals(
            listOf(305, 306, 307, 308),
            Building.allIds().subList(106, 110)
        )
        assertEquals(304, Building.allIds()[105])
        val item = Items.ARCH_DECK
        assertEquals(178, item)
        assertTrue(item in Items.ALL)
        assertTrue(Building.isBuildingItem(item))
        assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        assertEquals("木拱桥面", Items.name(item))
        assertTrue(Items.describe(item).startsWith("方块"))
        for (f in 0..3) {
            val b = Building.placedId(item, f)
            assertEquals(305 + f, b)
            assertTrue(Building.isAny(b))
            assertTrue(Building.isArchDeck(b))
            assertFalse(Building.isBuildingStairs(b))
            assertEquals(Building.ARCH_DECK, Building.kindOf(b))
            assertEquals(f, Building.archDeckFacing(b))
            assertEquals(item, Building.itemOf(b))
            assertEquals(item, Blocks.baseItem(b))
            assertEquals(item, Drops.yieldFor(b))
            assertEquals("木拱桥面", Blocks.NAMES[b])
            assertTrue(Blocks.isSolid(b))
            assertTrue(Blocks.isShape(b))
            assertTrue(Blocks.isTransparent(b))
            assertFalse(Building.isFullCube(b))
            assertFalse(Building.needsSupport(b))
            assertFalse(Blocks.isTallBarrier(b))
            assertEquals(0.58f, Blocks.collisionHeight(b), 0.001f)
            assertEquals(1.6f, Blocks.hardness(b), 0.001f)
            assertTrue(Items.digMultiplier(Items.WOOD_AXE, b) > 1f)
            assertEquals(
                1f, Items.digMultiplier(Items.STONE_PICK, b), 0.001f
            )
            for (dir in 0..5) {
                assertEquals(137, Textures.tileFor(b, dir))
            }
            // Nine boxes: five deck bands + four corner posts.
            val boxes = Blocks.shapeBoxes(b)
            assertEquals(9, boxes.size)
            for (box in boxes) {
                assertTrue(box[0] >= 0f && box[3] <= 1f)
                assertTrue(box[1] >= 0f && box[4] <= 1f)
                assertTrue(box[2] >= 0f && box[5] <= 1f)
            }
            // Deck crown is the middle band at 0.58; the
            // arch rises then falls, each step within the
            // half-step assist.
            val tops = (0 until 5).map { boxes[it][4] }
            assertEquals(0.58f, tops.max(), 0.001f)
            assertTrue(tops[0] < tops[1] && tops[1] < tops[2])
            assertTrue(tops[2] > tops[3] && tops[3] > tops[4])
            for (i in 0 until 4) {
                assertTrue(
                    kotlin.math.abs(tops[i + 1] - tops[i]) <= 0.51f
                )
            }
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
        // Facing 0: deck bands run across x, arch along z;
        // facing 1: rotated, arch along x.
        val south = Blocks.shapeBoxes(305)
        assertTrue(south[2][3] - south[2][0] > 0.9f)
        assertTrue(south[2][5] - south[2][2] < 0.3f)
        val east = Blocks.shapeBoxes(306)
        assertTrue(east[2][5] - east[2][2] > 0.9f)
        assertTrue(east[2][3] - east[2][0] < 0.3f)
    }

    @Test
    fun archDeckRecipeTilesLabelsMesh() {
        val recipe = Crafting.RECIPES.single {
            it.result == Items.ARCH_DECK
        }
        assertEquals(2, recipe.resultCount)
        assertEquals(
            mapOf(Blocks.PLANKS to 5, Items.STICK to 2),
            recipe.cost
        )
        assertEquals(107, Crafting.RECIPES.size) // v6.70.0 glass
        val inv = Inventory()
        inv.add(Blocks.PLANKS, 5)
        inv.add(Items.STICK, 2)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(2, inv.count(Items.ARCH_DECK))
        assertEquals(0, inv.count(Blocks.PLANKS))
        assertEquals(0, inv.count(Items.STICK))
        // Atlas stays 8x18 for tile 137; labels 203.
        assertEquals(24, Textures.ROWS)
        assertEquals(203, NativeUi.LABELS.size)
        assertEquals("石栏杆", NativeUi.LABELS[201])
        assertEquals("木拱桥面", NativeUi.LABELS[202])
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        for (f in 0..3) {
            val b = 305 + f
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
                assertEquals(137, tables.tiles[b * 6 + dir])
            }
        }
    }

    @Test
    fun archDeckSaveRoundTrip() {
        val plain = World(4242L, 11, true, 0.3f)
        plain.set(1, 20, 2, Blocks.GRASS)
        val plainEnc = plain.encodeEdits()
        assertEquals('2'.code.toByte(), plainEnc[2])
        assertFalse(World.hasWideMagic(plainEnc))
        val w = World(4242L, 11, true, 0.3f)
        for (f in 0..3) {
            w.set(2 + f, 300, 4, Building.placedId(Items.ARCH_DECK, f))
        }
        val enc = w.encodeEdits()
        assertEquals('3'.code.toByte(), enc[2])
        assertTrue(World.hasWideMagic(enc))
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc))
        restored.ensureChunk(0, 0)
        for (f in 0..3) {
            assertEquals(305 + f, restored.get(2 + f, 300, 4))
        }
        for (f in 0..3) w.set(2 + f, 300, 4, Blocks.STONE)
        assertEquals('2'.code.toByte(), w.encodeEdits()[2])
    }

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.REEF_TURTLE,
            Animals.kindFor(Survival.Biome.REEF, 0.2f)
        )
        assertEquals(
            Animals.REEF_FISH,
            Animals.kindFor(Survival.Biome.REEF, 0.5f)
        )
        assertEquals(
            Animals.JUNGLE_TAPIR,
            Animals.kindFor(Survival.Biome.JUNGLE, 0.2f)
        )
        assertEquals(
            Animals.MOSS_SLOTH,
            Animals.kindFor(Survival.Biome.JUNGLE, 0.5f)
        )
        assertEquals(
            Animals.PARROT,
            Animals.kindFor(Survival.Biome.JUNGLE, 0.75f)
        )
        assertEquals(
            Animals.FROG,
            Animals.kindFor(Survival.Biome.JUNGLE, 0.95f)
        )
        // Rainforest table unchanged by the jungle split.
        assertEquals(
            Animals.RAINFOREST_TOUCAN,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.2f)
        )
        assertEquals(
            Animals.MOSS_SLOTH,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.5f)
        )
        assertEquals(
            Animals.PARROT,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.8f)
        )
        assertEquals(
            Animals.FROG,
            Animals.kindFor(Survival.Biome.RAINFOREST, 0.95f)
        )
        assertFalse(Animals.canSpawnIn(Survival.Biome.CAVE))
        assertFalse(Animals.canSpawnIn(Survival.Biome.STALACTITE))
        for (biome in Survival.Biome.values()) {
            var roll = 0f
            while (roll < 1f) {
                val kind = Animals.kindFor(biome, roll)
                assertTrue(
                    kind in Animals.SHEEP..Animals.CONIFER_LYNX
                )
                roll += 0.01f
            }
        }
        // Cap and culling budgets unchanged.
        assertEquals(28, Animals.MAX_ANIMALS)
        assertEquals(72f, Animals.DRAW_RADIUS, 0.001f)
        assertEquals(48f, Animals.FAR_TICK_RADIUS, 0.001f)
        assertEquals(80f, Animals.DESPAWN_RADIUS, 0.001f)
        assertEquals(10, Animals.SPAWN_CANDIDATES)
    }

    @Test
    fun newFaunaStatsHerdsLoot() {
        assertEquals(43, Animals.REEF_TURTLE)
        assertEquals(44, Animals.JUNGLE_TAPIR)
        assertEquals(9, Animals.healthFor(Animals.REEF_TURTLE))
        assertEquals(10, Animals.healthFor(Animals.JUNGLE_TAPIR))
        assertEquals(
            0.8f, Animals.wanderSpeed(Animals.REEF_TURTLE),
            0.001f
        )
        assertEquals(
            0.8f, Animals.wanderSpeed(Animals.JUNGLE_TAPIR),
            0.001f
        )
        assertTrue(
            Animals.fleeSpeed(Animals.REEF_TURTLE) >
                Animals.wanderSpeed(Animals.REEF_TURTLE)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.JUNGLE_TAPIR) >
                Animals.wanderSpeed(Animals.JUNGLE_TAPIR)
        )
        assertTrue(
            Animals.herdSize(Animals.REEF_TURTLE, 0.1f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.REEF_TURTLE, 0.9f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.JUNGLE_TAPIR, 0.1f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.JUNGLE_TAPIR, 0.9f) in 1..2
        )
        assertEquals(
            Items.BERRY,
            Animals.lootFor(Animals.REEF_TURTLE)
        )
        assertEquals(
            Items.BERRY,
            Animals.lootFor(Animals.JUNGLE_TAPIR)
        )
        assertTrue(Animals.isSwimmer(Animals.REEF_TURTLE))
        assertTrue(Animals.isSwimmer(Animals.REEF_FISH))
        assertFalse(Animals.isSwimmer(Animals.JUNGLE_TAPIR))
        assertEquals(
            0f, Animals.hopVy(Animals.REEF_TURTLE), 0.001f
        )
        assertEquals(
            0f, Animals.hopVy(Animals.JUNGLE_TAPIR), 0.001f
        )
    }

    @Test
    fun textureDiagLineCarriesFalsifiableFields() {
        val line = DiagLog.textureLine(
            7, 7, 0, 9987, 9728, 33071, 33071,
            0, 3, 2, 2, 4, "world-entry",
            11, 1, 12, 1, 5, 6, 7, 8,
            1f, 0f,
            false, true, true, false, 15,
            false, 2400, 1080, false, 0,
            true, 0
        )
        for (field in listOf(
            "tex atlas=7", "bound=7", "unit=0",
            "minF=9987", "magF=9728", "wrap=33071/33071",
            "style=0/3", "surf=2/2", "uploads=4",
            "lastUp=world-entry", "prog=11/1",
            "chunkProg=12/1", "uTexLoc=5/6", "fbLoc=7/8",
            "fbVal=1.0/0.0", "blend=0", "depth=1/1",
            "cull=0", "colorMask=15", "scissor=0",
            "viewport=2400x1080", "rastDiscard=0",
            "glErr=0", "playing=1", "panel=0"
        )) {
            assertTrue(field + " in " + line, line.contains(field))
        }
    }

    @Test
    fun opaqueFallbackWiringGuards() {
        val renderer = listOf(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt",
            "src/main/java/com/tuxunworld/android/Renderer.kt",
            "repo/app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).map { java.io.File(it) }.first { it.exists() }.readText()
        // FRAG, FRAG_SIMPLE, FRAG_CHUNK,
        // FRAG_CHUNK_SIMPLE, FRAG_CHUNK_SAFE (v4.0.1).
        assertEquals(
            5, renderer.split("uniform float uOpaqueFallback;")
                .size - 1
        )
        assertTrue(renderer.contains("isnan(c.a)"))
        assertTrue(renderer.contains("FRAG_CHUNK_SIMPLE"))
        assertTrue(renderer.contains("GL_COMPILE_STATUS"))
        assertTrue(renderer.contains("GL_LINK_STATUS"))
        assertTrue(renderer.contains("texevent"))
        assertTrue(renderer.contains("GL_TEXTURE_BASE_LEVEL"))
        assertTrue(renderer.contains("GL_TEXTURE_MAX_LEVEL"))
        assertTrue(renderer.contains("GL_RASTERIZER_DISCARD"))
        assertTrue(renderer.contains("glDepthRangef"))
        val cpp = listOf(
            "app/src/main/cpp/tuxunui.cpp",
            "src/main/cpp/tuxunui.cpp",
            "repo/app/src/main/cpp/tuxunui.cpp"
        ).map { java.io.File(it) }.first { it.exists() }.readText()
        assertTrue(cpp.contains("gProgram = 0"))
        assertTrue(cpp.contains("glBindVertexArray(0)"))
    }

    @Test
    fun chunkTerrainBitIdenticalToGoldens() {
        fun chunkHash(w: World, cx: Int, cz: Int): Long {
            val d = w.generateChunkData(cx, cz)
            var hash = 1469598103934665603L
            for (y in 0 until 512) {
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val b = d[(y * World.CHUNK + lz) *
                            World.CHUNK + lx].toLong()
                        hash = (hash xor b) * 1099511628211L
                    }
                }
            }
            return hash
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
