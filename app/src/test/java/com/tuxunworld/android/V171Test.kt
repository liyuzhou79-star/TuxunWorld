package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.71.0: stone balustrade (301..304) + plains meerkat /
 * lava salamander, plus the device-feedback round: far
 * fallback anti-void coverage, slim status capsule,
 * precise terrain names and non-overlapping top-left
 * layout. Chunk goldens prove terrain formulas froze.
 */
class V171Test {

    @Test
    fun balustradeEncodingAndRules() {
        assertEquals(110, Building.COUNT)
        assertEquals(110, Building.allIds().size)
        assertEquals(
            listOf(301, 302, 303, 304),
            Building.allIds().subList(102, 106)
        )
        assertEquals(300, Building.allIds()[101])
        val item = Items.BALUSTRADE
        assertEquals(177, item)
        assertTrue(item in Items.ALL)
        assertTrue(Building.isBuildingItem(item))
        assertEquals(Items.CAT_BLOCKS, Items.categoryOf(item))
        assertEquals("石栏杆", Items.name(item))
        assertTrue(Items.describe(item).startsWith("方块"))
        for (f in 0..3) {
            val b = Building.placedId(item, f)
            assertEquals(301 + f, b)
            assertTrue(Building.isAny(b))
            assertTrue(Building.isBalustrade(b))
            assertFalse(Building.isBuildingStairs(b))
            assertEquals(Building.BALUSTRADE, Building.kindOf(b))
            assertEquals(f, Building.balustradeFacing(b))
            assertEquals(item, Building.itemOf(b))
            assertEquals(item, Blocks.baseItem(b))
            assertEquals(item, Drops.yieldFor(b))
            assertEquals("石栏杆", Blocks.NAMES[b])
            assertTrue(Blocks.isSolid(b))
            assertTrue(Blocks.isShape(b))
            assertTrue(Blocks.isTransparent(b))
            assertFalse(Building.isFullCube(b))
            assertFalse(Building.needsSupport(b))
            // Jump-proof like the stone wall.
            assertTrue(Blocks.isTallBarrier(b))
            assertEquals(1.5f, Blocks.collisionHeight(b), 0.001f)
            assertEquals(2.6f, Blocks.hardness(b), 0.001f)
            assertTrue(Items.digMultiplier(Items.STONE_PICK, b) > 1f)
            assertEquals(
                1f, Items.digMultiplier(Items.WOOD_AXE, b), 0.001f
            )
            for (dir in 0..5) {
                assertEquals(136, Textures.tileFor(b, dir))
            }
            // Nine boxes: posts, caps, rails, balusters.
            val boxes = Blocks.shapeBoxes(b)
            assertEquals(9, boxes.size)
            for (box in boxes) {
                assertTrue(box[0] >= 0f && box[3] <= 1f)
                assertTrue(box[1] >= 0f && box[4] <= 1f)
                assertTrue(box[2] >= 0f && box[5] <= 1f)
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
        // Facing 0: panel runs along x (thin in z);
        // facing 1: rotated, panel runs along z (thin in x).
        val south = Blocks.shapeBoxes(301)
        val post = south[0]
        assertTrue(post[3] - post[0] < post[5] - post[2] + 0.1f)
        assertTrue(south[4][3] - south[4][0] > 0.7f) // top rail along x
        val east = Blocks.shapeBoxes(302)
        assertTrue(east[4][5] - east[4][2] > 0.7f) // top rail along z
        assertTrue(east[4][3] - east[4][0] < 0.3f)
    }

    @Test
    fun balustradeRecipeTilesLabelsMesh() {
        val recipe = Crafting.RECIPES.single {
            it.result == Items.BALUSTRADE
        }
        assertEquals(2, recipe.resultCount)
        assertEquals(
            mapOf(Blocks.STONE_BRICK to 3, Items.STICK to 2),
            recipe.cost
        )
        assertEquals(100, Crafting.RECIPES.size) // v6.70.0 glass
        val inv = Inventory()
        inv.add(Blocks.STONE_BRICK, 3)
        inv.add(Items.STICK, 2)
        assertTrue(Crafting.craft(inv, recipe))
        assertEquals(2, inv.count(Items.BALUSTRADE))
        assertEquals(0, inv.count(Blocks.STONE_BRICK))
        assertEquals(0, inv.count(Items.STICK))
        // Atlas grew to 8x18 for tile 136; labels 202.
        assertEquals(24, Textures.ROWS)
        assertEquals(203, NativeUi.LABELS.size)
        assertEquals("木遮阳篷", NativeUi.LABELS[200])
        assertEquals("石栏杆", NativeUi.LABELS[201])
        for (name in Building.KIND_NAMES) {
            assertTrue(name in NativeUi.LABELS)
        }
        for (f in 0..3) {
            val b = 301 + f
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
                assertEquals(136, tables.tiles[b * 6 + dir])
            }
        }
    }

    @Test
    fun balustradeSaveRoundTrip() {
        val plain = World(4242L, 11, true, 0.3f)
        plain.set(1, 20, 2, Blocks.GRASS)
        val plainEnc = plain.encodeEdits()
        assertEquals('2'.code.toByte(), plainEnc[2])
        assertFalse(World.hasWideMagic(plainEnc))
        val w = World(4242L, 11, true, 0.3f)
        for (f in 0..3) {
            w.set(2 + f, 300, 4, Building.placedId(Items.BALUSTRADE, f))
        }
        val enc = w.encodeEdits()
        assertEquals('3'.code.toByte(), enc[2])
        assertTrue(World.hasWideMagic(enc))
        val restored = World(4242L, 11, true, 0.3f)
        assertTrue(restored.applyEncoded(enc))
        restored.ensureChunk(0, 0)
        for (f in 0..3) {
            assertEquals(301 + f, restored.get(2 + f, 300, 4))
        }
        for (f in 0..3) w.set(2 + f, 300, 4, Blocks.STONE)
        assertEquals('2'.code.toByte(), w.encodeEdits()[2])
    }

    @Test
    fun newFaunaBiomesAndTables() {
        assertEquals(
            Animals.PLAINS_MEERKAT,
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
            Animals.CHICKEN,
            Animals.kindFor(Survival.Biome.PLAINS, 0.9f)
        )
        assertEquals(
            Animals.BIRD,
            Animals.kindFor(Survival.Biome.PLAINS, 0.97f)
        )
        assertEquals(
            Animals.LAVA_SALAMANDER,
            Animals.kindFor(Survival.Biome.VOLCANO, 0.2f)
        )
        assertEquals(
            Animals.LAVA_BEAST,
            Animals.kindFor(Survival.Biome.VOLCANO, 0.5f)
        )
        assertEquals(
            Animals.REEF_TURTLE, // v1.78.0 turtle took <0.35
            Animals.kindFor(Survival.Biome.REEF, 0.2f)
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
        assertEquals(28, Animals.MAX_ANIMALS)
        assertEquals(72f, Animals.DRAW_RADIUS, 0.001f)
        assertEquals(48f, Animals.FAR_TICK_RADIUS, 0.001f)
        assertEquals(80f, Animals.DESPAWN_RADIUS, 0.001f)
        assertEquals(10, Animals.SPAWN_CANDIDATES)
    }

    @Test
    fun newFaunaStatsHerdsLoot() {
        assertEquals(41, Animals.PLAINS_MEERKAT)
        assertEquals(42, Animals.LAVA_SALAMANDER)
        assertEquals(4, Animals.healthFor(Animals.PLAINS_MEERKAT))
        assertEquals(7, Animals.healthFor(Animals.LAVA_SALAMANDER))
        assertEquals(
            1.4f, Animals.wanderSpeed(Animals.PLAINS_MEERKAT),
            0.001f
        )
        assertEquals(
            0.7f, Animals.wanderSpeed(Animals.LAVA_SALAMANDER),
            0.001f
        )
        assertTrue(
            Animals.fleeSpeed(Animals.PLAINS_MEERKAT) >
                Animals.wanderSpeed(Animals.PLAINS_MEERKAT)
        )
        assertTrue(
            Animals.fleeSpeed(Animals.LAVA_SALAMANDER) >
                Animals.wanderSpeed(Animals.LAVA_SALAMANDER)
        )
        assertTrue(
            Animals.herdSize(Animals.PLAINS_MEERKAT, 0.1f) in 2..4
        )
        assertTrue(
            Animals.herdSize(Animals.PLAINS_MEERKAT, 0.9f) in 2..4
        )
        assertTrue(
            Animals.herdSize(Animals.LAVA_SALAMANDER, 0.1f) in 1..2
        )
        assertTrue(
            Animals.herdSize(Animals.LAVA_SALAMANDER, 0.9f) in 1..2
        )
        assertEquals(
            Items.BERRY_SEEDS,
            Animals.lootFor(Animals.PLAINS_MEERKAT)
        )
        assertEquals(
            Blocks.COAL.toInt(),
            Animals.lootFor(Animals.LAVA_SALAMANDER)
        )
        assertFalse(Animals.isSwimmer(Animals.PLAINS_MEERKAT))
        assertFalse(Animals.isSwimmer(Animals.LAVA_SALAMANDER))
        assertEquals(
            5.2f, Animals.hopVy(Animals.PLAINS_MEERKAT), 0.001f
        )
        assertEquals(
            0f, Animals.hopVy(Animals.LAVA_SALAMANDER), 0.001f
        )
    }

    @Test
    fun farFallbackCoversWholeViewCircle() {
        // Every offset in the view circle has a far
        // candidate, including inside the detail radius:
        // a generating full chunk never shows as void.
        for (view in listOf(3, 4, 8, 16, 32)) {
            val candidates = ChunkPipeline.streamCandidates(view)
            val offsets = candidates.map {
                ChunkPipeline.candidateDx(it) to
                    ChunkPipeline.candidateDz(it)
            }.toSet()
            for (dz in -view..view) for (dx in -view..view) {
                if (ChunkPipeline.inStreamCircle(dx, dz, view)) {
                    assertTrue(
                        "view=$view missing $dx,$dz",
                        (dx to dz) in offsets
                    )
                }
            }
            // Nearest first: the centre chunk leads.
            assertEquals(0, ChunkPipeline.candidateDx(candidates[0]))
            assertEquals(0, ChunkPipeline.candidateDz(candidates[0]))
        }
        // Draw arbitration: far only where full is absent.
        assertTrue(ChunkPipeline.farDrawn(false, false))
        assertTrue(ChunkPipeline.farDrawn(false, true))
        assertTrue(ChunkPipeline.farDrawn(true, true))
        assertFalse(ChunkPipeline.farDrawn(true, false))
        // Shrink guard: keep full inside view until far
        // exists; far behind the view unloads as before.
        assertTrue(ChunkPipeline.keepFullUntilFar(3, 8, false))
        assertFalse(ChunkPipeline.keepFullUntilFar(3, 8, true))
        assertFalse(ChunkPipeline.keepFullUntilFar(20, 8, false))
        assertTrue(ChunkPipeline.keepFullUntilFar(9, 8, false))
        assertFalse(ChunkPipeline.keepFullUntilFar(10, 8, false))
    }

    @Test
    fun farMeshAtFeedbackCoordsIsSolid() {
        // Screenshot spot 985,62,-360: the far heightfield
        // for its chunk and neighbours is finite, covers
        // the chunk and tracks the terrain formula, so the
        // fallback never renders as ocean/void there.
        for (ex in listOf(false, true)) {
            for (level in listOf(0.3f, 3f)) {
                val w = World(10L, 11, ex, level)
                val ccx = Math.floorDiv(985, World.CHUNK)
                val ccz = Math.floorDiv(-360, World.CHUNK)
                for (dz in -1..1) for (dx in -1..1) {
                    val far = FarTerrain.build(w, ccx + dx, ccz + dz)
                    assertTrue(far.vertices.isNotEmpty())
                    assertTrue(far.minY.isFinite())
                    assertTrue(far.maxY.isFinite())
                    assertTrue(far.maxY >= far.minY)
                    for (v in far.vertices) {
                        assertTrue(v.isFinite())
                    }
                }
                // Height formula itself is continuous at
                // chunk borders here (no generator cliff):
                // adjacent columns never jump by a whole
                // chunk height.
                var maxJump = 0
                for (z in -368..-352) {
                    var prev = w.terrainHeight(976, z)
                    for (x in 977..1008) {
                        val h = w.terrainHeight(x, z)
                        maxJump = maxOf(maxJump, kotlin.math.abs(h - prev))
                        prev = h
                    }
                }
                assertTrue("maxJump=$maxJump", maxJump < 64)
            }
        }
    }

    @Test
    fun slimCapsuleText() {
        assertEquals(
            "985, 62, -360 · 138帧 · 下午",
            InfoCapsule.text(
                985.4, 62.9f, -360.2, 138.7f, true,
                "下午", 0, true, false
            )
        )
        assertEquals(
            "985, 62, -360 · 138帧 · 下午 · 雨天",
            InfoCapsule.text(
                985.0, 62f, -360.0, 138f, true,
                "下午", 1, true, false
            )
        )
        assertEquals(
            "0, 30, 0 · 夜晚 · 雪天",
            InfoCapsule.text(
                0.0, 30f, 0.0, 60f, false,
                "夜晚", 2, true, false
            )
        )
        // No flying note, no save name, no headcount, and
        // clear weather stays unspelled: short at any fps.
        val t = InfoCapsule.text(
            -12345.0, 300f, 6789.0, 144f, true,
            "清晨", 0, true, false
        )
        assertFalse(t.contains("飞行"))
        assertFalse(t.contains("晴天"))
        assertTrue(t.length <= 32)
    }

    @Test
    fun preciseTerrainNames() {
        val sea = World.SEA
        // Surface names unchanged.
        assertEquals(
            "平原",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 10, sea, sea + 11f
            )
        )
        assertEquals(
            "樱花林",
            RegionLabel.nameAt(
                Survival.Biome.CHERRY, sea + 10, sea, sea + 11f
            )
        )
        // Underground ladder.
        assertEquals(
            "山洞",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 40, sea, sea + 28f
            )
        )
        assertEquals(
            "地下溶洞",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 60, sea, sea + 20f
            )
        )
        assertEquals(
            "深层地下",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 90, sea, sea + 10f
            )
        )
        assertEquals(
            "钟乳石洞",
            RegionLabel.nameAt(
                Survival.Biome.STALACTITE, sea + 40, sea,
                sea + 20f
            )
        )
        assertEquals(
            "钟乳石洞",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 40, sea, sea + 20f,
                nearStalactite = true
            )
        )
        assertEquals(
            "熔岩洞",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 40, sea, sea + 20f,
                nearLava = true, nearStalactite = true
            )
        )
        assertEquals(
            "地下溶洞",
            RegionLabel.nameAt(
                Survival.Biome.CAVE, sea + 40, sea, sea + 30f
            )
        )
        // Underwater ladder.
        assertEquals(
            "水下",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 2, sea, sea - 1f,
                inWater = true
            )
        )
        assertEquals(
            "浅海水下",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea - 2, sea, sea - 1f,
                inWater = true
            )
        )
        assertEquals(
            "深海水下",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea - 10, sea, sea - 1f,
                inWater = true
            )
        )
        assertEquals(
            "珊瑚礁水下",
            RegionLabel.nameAt(
                Survival.Biome.REEF, sea - 6, sea, sea - 1f,
                inWater = true
            )
        )
        // Beach and ice refine the surface.
        assertEquals(
            "沙滩",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 1, sea, sea + 2f,
                surfaceBlock = Blocks.SAND
            )
        )
        assertEquals(
            "冰面",
            RegionLabel.nameAt(
                Survival.Biome.SNOW, sea + 5, sea, sea + 6f,
                surfaceBlock = Blocks.ICE
            )
        )
        assertEquals(
            "星砂原野",
            RegionLabel.nameAt(
                Survival.Biome.PLAINS, sea + 10, sea, sea + 11f,
                inDimension = true
            )
        )
    }

    @Test
    fun topLeftLayoutDoesNotOverlap() {
        // Label row starts below the capsule bottom at
        // every font scale, with a positive gap.
        for (scale in listOf(0.85f, 1f, 1.15f, 1.3f)) {
            val capsuleBottom = RegionLabel.CAPSULE_TOP_DP +
                RegionLabel.CAPSULE_HEIGHT_DP * scale
            assertTrue(
                RegionLabel.labelTopDp(scale) > capsuleBottom
            )
            assertEquals(
                RegionLabel.LABEL_GAP_DP,
                RegionLabel.labelTopDp(scale) - capsuleBottom,
                0.001f
            )
        }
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

    @Test
    fun bagIconAndNameAudit() {
        // Every bag item has a real name (never the generic
        // fallback) and building items map to in-atlas tiles
        // in both art styles (same tile table).
        val bag = Blocks.PLACEABLE + Items.ALL
        assertEquals(bag.size, bag.toSet().size)
        for (item in bag) {
            val name = Items.name(item)
            assertTrue("item $item name", name.isNotEmpty())
            assertFalse("item $item generic name", name == "物品")
            assertTrue(
                "item $item describe",
                Items.describe(item).isNotEmpty()
            )
        }
        // Building items 133..177: their placed block ids all
        // sample tiles inside the 8 x ROWS atlas.
        for (item in 133..Items.BALUSTRADE) {
            assertTrue("item $item in ALL", item in Items.ALL)
            val block = Building.iconBlock(item)
            assertTrue("item $item block", block > 0)
            for (dir in 0..5) {
                val tile = Textures.tileFor(block, dir)
                assertTrue(
                    "item $item dir $dir tile $tile",
                    tile in 0 until Textures.ROWS * 8
                )
            }
        }
        // Source guard: the native tool-icon branch must not
        // swallow building items again (the grey-square bug).
        val cpp = listOf(
            "src/main/cpp/tuxunui.cpp",
            "app/src/main/cpp/tuxunui.cpp"
        ).map { java.io.File(it) }.firstOrNull { it.exists() }
        if (cpp != null) {
            val src = cpp.readText()
            assertTrue(src.contains("item >= 101 && item <= 120"))
            assertFalse(src.contains("if (item > 100 &&"))
        }
    }
}
