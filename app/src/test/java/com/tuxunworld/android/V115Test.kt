package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.15.0: rivers (generator v5), ecology decorations, villagers.
 * Rivers only exist in new saves; older generators are untouched.
 */
class V115Test {

    @Test
    fun riversExistAndConnect() {
        val w = World(20261213L, generatorVersion = 5)
        val channel = HashSet<Long>()
        for (z in -300..300) {
            for (x in -300..300) {
                if (w.riverMask(x, z) > 0.55f) {
                    channel.add((x.toLong() shl 32) or (z.toLong() and 0xFFFFFFFFL))
                }
            }
        }
        assertTrue("river columns ${channel.size}", channel.size > 1500)
        // Largest 4-connected component: a river is one long winding
        // channel, not scattered ponds.
        val seen = HashSet<Long>()
        var largest = 0
        for (start in channel) {
            if (start in seen) continue
            var count = 0
            val stack = ArrayDeque<Long>()
            stack.add(start)
            seen.add(start)
            while (stack.isNotEmpty()) {
                val cur = stack.removeLast()
                count++
                val cx = (cur shr 32).toInt()
                val cz = cur.toInt()
                for ((dx, dz) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val key = ((cx + dx).toLong() shl 32) or
                        ((cz + dz).toLong() and 0xFFFFFFFFL)
                    if (key in channel && key !in seen) {
                        seen.add(key)
                        stack.add(key)
                    }
                }
            }
            if (count > largest) largest = count
        }
        assertTrue("largest river component $largest", largest > 1200)
    }

    @Test
    fun carvedChannelHoldsWaterAtSeaLevel() {
        val w = World(20261213L, generatorVersion = 5)
        var wet = 0
        var dryHigh = 0
        for (z in -250..250 step 2) {
            for (x in -250..250 step 2) {
                if (w.riverMask(x, z) <= 0.8f) continue
                val h = w.terrainHeight(x, z)
                if (h < World.SEA) wet++ else dryHigh++
            }
        }
        // Most of the strong channel is carved below sea level so
        // water fills it and joins lakes/sea; the rest is where the
        // river rises into high ground (normal mode source).
        assertTrue("wet $wet dryHigh $dryHigh", wet > 200)
        assertTrue("wet $wet dryHigh $dryHigh", wet > dryHigh)
    }

    @Test
    fun exaggeratedRiversAreWider() {
        fun strong(exaggerated: Boolean): Int {
            val w = World(777L, generatorVersion = 5, exaggerated)
            var n = 0
            for (z in -300..300 step 2) {
                for (x in -300..300 step 2) {
                    if (w.riverMask(x, z) > 0.55f) n++
                }
            }
            return n
        }
        val normal = strong(false)
        val exaggerated = strong(true)
        assertTrue(
            "normal $normal exaggerated $exaggerated",
            exaggerated > normal * 1.25
        )
    }

    @Test
    fun oldGeneratorsHaveNoRiversAndKeepTerrain() {
        for (gen in 1..4) {
            val w = World(20261213L, generatorVersion = gen)
            for (z in -100..100 step 5) {
                for (x in -100..100 step 5) {
                    assertEquals(0f, w.riverMask(x, z), 0f)
                }
            }
        }
        // v5 really does carve somewhere v4 does not.
        val v4 = World(20261213L, generatorVersion = 4)
        val v5 = World(20261213L, generatorVersion = 5)
        var carved = 0
        for (z in -200..200 step 2) {
            for (x in -200..200 step 2) {
                if (v5.terrainHeight(x, z) < v4.terrainHeight(x, z) - 2) {
                    carved++
                }
            }
        }
        assertTrue("carved columns $carved", carved > 50)
    }

    @Test
    fun spawnAvoidsRiverCentre() {
        for (seed in longArrayOf(1L, 42L, 20261213L, -777L, 987654321L, 555L)) {
            val w = World(seed, generatorVersion = 5)
            val spawn = w.spawnBlock()
            assertTrue(
                "seed $seed spawn river ${w.riverMask(spawn[0], spawn[2])}",
                w.riverMask(spawn[0], spawn[2]) <= 0.30f
            )
            assertTrue(spawn[1] > World.SEA + 1)
        }
    }

    @Test
    fun riverBedAndBankMaterials() {
        val w = World(20261213L, generatorVersion = 5)
        var bedSandGravel = 0
        var waterOverBed = 0
        var reeds = 0
        var mushrooms = 0
        var flowers = 0
        for (cz in -8..8) {
            for (cx in -8..8) {
                val data = w.generateChunkData(cx, cz)
                for (raw in data.snapshot()) {
                    when (raw.toInt() and 0xFF) {
                        Blocks.REED -> reeds++
                        Blocks.MUSHROOM_RED, Blocks.MUSHROOM_BROWN ->
                            mushrooms++
                        Blocks.FLOWER_YELLOW, Blocks.FLOWER_BLUE ->
                            flowers++
                    }
                }
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val x = cx * World.CHUNK + lx
                        val z = cz * World.CHUNK + lz
                        if (w.riverMask(x, z) <= 0.55f) continue
                        val h = w.terrainHeight(x, z)
                        if (h >= World.SEA) continue
                        val bed = data[
                            (h * World.CHUNK + lz) * World.CHUNK + lx
                        ]
                        if (bed == Blocks.SAND || bed == Blocks.GRAVEL ||
                            bed == Blocks.SANDSTONE
                        ) {
                            bedSandGravel++
                        }
                        val above = data[
                            ((h + 1) * World.CHUNK + lz) * World.CHUNK + lx
                        ]
                        if (above == Blocks.WATER || above == Blocks.ICE) {
                            waterOverBed++
                        }
                    }
                }
            }
        }
        assertTrue("bed $bedSandGravel", bedSandGravel > 20)
        assertTrue("water $waterOverBed", waterOverBed > 20)
        assertTrue("reeds $reeds", reeds > 0)
        assertTrue("mushrooms $mushrooms", mushrooms > 0)
        assertTrue("flowers $flowers", flowers > 0)
    }

    @Test
    fun desertRiverRunsDryAndSnowRiverFreezes() {
        var dryChecked = false
        var iceChecked = false
        for (seed in longArrayOf(20261213L, 42L, 777L, 12345L, 98765L)) {
            val w = World(seed, generatorVersion = 5)
            var x = -600
            while (x <= 600 && !(dryChecked && iceChecked)) {
                var z = -600
                while (z <= 600 && !(dryChecked && iceChecked)) {
                    if (w.riverMask(x, z) > 0.8f &&
                        w.terrainHeight(x, z) < World.SEA
                    ) {
                        val desert = w.temperatureAt(x, z) > 0.68f &&
                            w.humidityAt(x, z) <= 0.56f
                        val cold = w.temperatureAt(x, z) < 0.34f
                        if ((desert && !dryChecked) ||
                            (cold && !iceChecked)
                        ) {
                            val cx = w.chunkXOf(x)
                            val cz = w.chunkZOf(z)
                            val data = w.generateChunkData(cx, cz)
                            val lx = Math.floorMod(x, World.CHUNK)
                            val lz = Math.floorMod(z, World.CHUNK)
                            val surface = data[
                                (World.SEA * World.CHUNK + lz) *
                                    World.CHUNK + lx
                            ]
                            if (desert) {
                                assertTrue(
                                    "desert river surface $surface",
                                    surface == Blocks.AIR
                                )
                                dryChecked = true
                            } else {
                                assertEquals(
                                    "snow river surface",
                                    Blocks.ICE, surface
                                )
                                iceChecked = true
                            }
                        }
                    }
                    z += 3
                }
                x += 3
            }
            if (dryChecked && iceChecked) break
        }
        assertTrue("dry desert river found", dryChecked)
        assertTrue("frozen snow river found", iceChecked)
    }

    @Test
    fun decorationsMatchBiomes() {
        val w = World(424242L, generatorVersion = 5)
        var deadBush = 0
        var reedNearWater = 0
        var reedTotal = 0
        for (cz in -10..10) {
            for (cx in -10..10) {
                val data = w.generateChunkData(cx, cz)
                for (lz in 0 until World.CHUNK) {
                    for (lx in 0 until World.CHUNK) {
                        val x = cx * World.CHUNK + lx
                        val z = cz * World.CHUNK + lz
                        val top = w.terrainHeight(x, z)
                        for (y in top + 1..top + 3) {
                            when (data[
                                (y * World.CHUNK + lz) * World.CHUNK + lx
                            ]) {
                                Blocks.DEAD_BUSH -> {
                                    deadBush++
                                    assertEquals(
                                        "dead bush biome at $x,$z",
                                        Survival.Biome.DESERT,
                                        w.biomeAt(x, z)
                                    )
                                }
                                Blocks.REED -> {
                                    reedTotal++
                                    val nearWater =
                                        w.riverMask(x, z) > 0.10f ||
                                            w.terrainHeight(x + 1, z) <
                                            World.SEA ||
                                            w.terrainHeight(x - 1, z) <
                                            World.SEA ||
                                            w.terrainHeight(x, z + 1) <
                                            World.SEA ||
                                            w.terrainHeight(x, z - 1) <
                                            World.SEA
                                    if (nearWater) reedNearWater++
                                }
                                Blocks.MUSHROOM_RED,
                                Blocks.MUSHROOM_BROWN -> {
                                    val biome = w.biomeAt(x, z)
                                    assertTrue(
                                        "mushroom biome $biome at $x,$z",
                                        biome == Survival.Biome.PLAINS ||
                                            biome == Survival.Biome.JUNGLE
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        assertTrue("deadBush $deadBush", deadBush > 0)
        assertTrue("reeds $reedTotal", reedTotal > 0)
        assertEquals(reedTotal, reedNearWater)
    }

    @Test
    fun villagerSchedule() {
        assertEquals(
            Villagers.Phase.WANDER, Villagers.phaseAt(0.10f)
        )
        assertEquals(
            Villagers.Phase.WANDER, Villagers.phaseAt(0.30f)
        )
        assertEquals(
            Villagers.Phase.HEAD_HOME, Villagers.phaseAt(0.50f)
        )
        assertEquals(
            Villagers.Phase.AT_HOME, Villagers.phaseAt(0.75f)
        )
        assertEquals(
            Villagers.Phase.AT_HOME, Villagers.phaseAt(0.99f)
        )
    }

    @Test
    fun villagerIdentityDeterministic() {
        val professions = (0 until Villagers.PER_VILLAGE).map {
            Villagers.professionFor(320, -160, it)
        }
        assertEquals(setOf(0, 1, 2, 3), professions.toSet())
        assertEquals(
            Villagers.nameFor(320, -160, 1),
            Villagers.nameFor(320, -160, 1)
        )
        assertTrue(Villagers.nameFor(320, -160, 1).isNotEmpty())
    }

    @Test
    fun villagerTrades() {
        val inv = Inventory()
        // Farmer: 3 wheat -> 1 bread; short payment changes nothing.
        inv.add(Items.WHEAT, 2)
        assertFalse(Villagers.canTrade(inv, Villagers.FARMER))
        assertFalse(Villagers.applyTrade(inv, Villagers.FARMER))
        assertEquals(2, inv.count(Items.WHEAT))
        assertEquals(0, inv.count(Items.BREAD))
        inv.add(Items.WHEAT, 1)
        assertTrue(Villagers.applyTrade(inv, Villagers.FARMER))
        assertEquals(0, inv.count(Items.WHEAT))
        assertEquals(1, inv.count(Items.BREAD))
        // Woodcutter: 4 logs -> 8 sticks.
        inv.add(Blocks.LOG.toInt(), 4)
        assertTrue(Villagers.applyTrade(inv, Villagers.WOODCUTTER))
        assertEquals(8, inv.count(Items.STICK))
        // Fisher: 2 raw fish -> 1 cooked fish.
        inv.add(Items.RAW_FISH, 2)
        assertTrue(Villagers.applyTrade(inv, Villagers.FISHER))
        assertEquals(1, inv.count(Items.COOKED_FISH))
        // Creative trades free.
        inv.creative = true
        assertTrue(Villagers.applyTrade(inv, Villagers.FARMER))
        assertEquals(2, inv.count(Items.BREAD))
    }

    @Test
    fun villagerLinesRotateAndWarnAtNight() {
        val lines = (0..2).map {
            Villagers.lineFor(Villagers.FARMER, 0.2f, it)
        }
        assertEquals(3, lines.toSet().size)
        assertTrue(lines.all { it.isNotEmpty() })
        val night = Villagers.lineFor(Villagers.FISHER, 0.75f, 0)
        assertTrue(night.contains("天黑"))
    }

    @Test
    fun newBlockTilesAndAtlasShape() {
        assertEquals(8, Textures.COLS)
        assertEquals(24, Textures.ROWS) // rows 8-9 added v1.24.0
        assertEquals(40, Textures.tileFor(Blocks.MUSHROOM_RED, 4))
        assertEquals(41, Textures.tileFor(Blocks.MUSHROOM_BROWN, 4))
        assertEquals(42, Textures.tileFor(Blocks.FLOWER_YELLOW, 4))
        assertEquals(43, Textures.tileFor(Blocks.FLOWER_BLUE, 4))
        assertEquals(44, Textures.tileFor(Blocks.DEAD_BUSH, 4))
        assertEquals(45, Textures.tileFor(Blocks.REED, 4))
        for (tile in 40..45) {
            val uv = Textures.uv(tile)
            assertTrue(uv[0] >= 0f && uv[2] <= 1f)
            assertTrue(uv[1] >= 0f && uv[3] <= 1f)
            assertTrue(uv[2] > uv[0] && uv[3] > uv[1])
        }
        // Ground cover: not solid, digs fast, drops itself.
        for (b in listOf(
            Blocks.MUSHROOM_RED, Blocks.FLOWER_YELLOW,
            Blocks.DEAD_BUSH, Blocks.REED
        )) {
            assertFalse(Blocks.isSolid(b))
            assertTrue(Blocks.isGroundCover(b))
            assertEquals(b.toInt(), Blocks.baseItem(b))
            assertTrue(Blocks.NAMES.containsKey(b))
        }
    }

    @Test
    fun generatorVersionFiveRoundTrips() {
        val meta = SaveStore.decodeMeta("generatorVersion=5\n")
        assertEquals(5, meta.generatorVersion)
        val clamped = SaveStore.decodeMeta("generatorVersion=99\n")
        assertEquals(42, clamped.generatorVersion) // clamp raised v1.77.0
        val old = SaveStore.decodeMeta("name=x\n")
        assertEquals(1, old.generatorVersion)
    }
}
