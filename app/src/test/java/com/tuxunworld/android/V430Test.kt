package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.3.0 roadmap stage 7 content batch two: seven
 * expedition sites (generator v17, new saves only) --
 * abandoned mine, underwater ruins, crystal cave,
 * underground river, hot spring, salt lake and flower
 * terraces -- with themed chest loot, villager
 * rumours, hot-spring healing and LAN/save clamps
 * raised to generator v17.
 */
class V430Test {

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

    private fun at(
        kind: Int, u: Int, v: Int, dy: Int, facing: Int = 0
    ): Int = ExpeditionSites.blockAt(kind, u, v, dy, facing)

    @Test
    fun mineGeometryTunnelRailsOresChest() {
        val k = ExpeditionSites.MINE
        // Timber frame over the entrance, apron clear of
        // the stair shaft headroom.
        assertEquals(Blocks.LOG, at(k, -2, 12, 2))
        assertEquals(Blocks.LOG, at(k, 0, 12, 4))
        assertEquals(Blocks.GRAVEL, at(k, 0, 14, 0))
        assertEquals(Blocks.AIR, at(k, 0, 11, 0))
        // Cross tunnels: floor, rails both ways, chest.
        assertTrue(Blocks.isSolid(at(k, 0, -5, -14)))
        assertTrue(Rail.isRail(at(k, 0, -5, -13)))
        assertTrue(Rail.isRail(at(k, 5, -8, -13)))
        assertEquals(Blocks.CHEST, at(k, 0, -11, -13))
        assertEquals(Blocks.TORCH, at(k, -2, -6, -12))
        assertEquals(Blocks.AIR, at(k, 1, -5, -12))
        // Ore veins embedded in the tunnel walls.
        var ores = 0
        for (v in -12..-2) for (dy in -13..-11) {
            for (u in intArrayOf(-3, 3)) {
                val b = at(k, u, v, dy)
                if (b == Blocks.COAL || b == Blocks.IRON_ORE ||
                    b == Blocks.GOLD || b == Blocks.CRYSTAL
                ) {
                    ores++
                }
            }
        }
        assertTrue("mine ores $ores", ores >= 8)
        // Rails rotate with facing.
        assertEquals(
            Rail.SHAPE_NS,
            Rail.shapeOf(at(k, 0, -5, -13, facing = 0))
        )
        assertEquals(
            Rail.SHAPE_EW,
            Rail.shapeOf(at(k, 0, -5, -13, facing = 1))
        )
    }

    @Test
    fun stairsDescendContinuously() {
        // Mine stair: v 12..-2, floor dy 0..-14.
        for (v in 12 downTo -2) {
            val floor = v - 12
            assertTrue(
                "mine step v=$v",
                Blocks.isSolid(
                    at(ExpeditionSites.MINE, 0, v, floor)
                )
            )
            assertEquals(
                Blocks.AIR,
                at(ExpeditionSites.MINE, 0, v, floor + 1)
            )
        }
        // Crystal stair reaches the chamber floor level.
        for (v in 12 downTo -6) {
            val floor = v - 12
            assertTrue(
                "crystal step v=$v",
                Blocks.isSolid(
                    at(ExpeditionSites.CRYSTAL, 0, v, floor)
                )
            )
        }
        // River stair lands on the east bank.
        for (v in 12 downTo -4) {
            val floor = v - 12
            assertTrue(
                "river step v=$v",
                Blocks.isSolid(
                    at(ExpeditionSites.RIVER, 8, v, floor)
                )
            )
        }
    }

    @Test
    fun ruinsCrystalRiverGeometry() {
        val ruins = ExpeditionSites.RUINS
        assertEquals(Blocks.STONE_BRICK, at(ruins, 0, 0, 0))
        assertEquals(Blocks.CHEST, at(ruins, 0, 0, 1))
        assertEquals(
            Blocks.SIGNAL_LAMP_ON, at(ruins, 0, -4, 3)
        )
        assertEquals(Blocks.STONE_BRICK, at(ruins, 0, -9, 6))
        // Interior stays water (unclaimed), no air pocket.
        assertEquals(Mansion.LEAVE, at(ruins, 2, 2, 2))

        val crystal = ExpeditionSites.CRYSTAL
        assertTrue(Blocks.isSolid(at(crystal, 0, -4, -18)))
        assertEquals(Blocks.CHEST, at(crystal, 3, -6, -17))
        assertEquals(
            Blocks.SIGNAL_LAMP_ON, at(crystal, 0, -4, -13)
        )
        assertEquals(Blocks.CRYSTAL, at(crystal, 3, 12, 1))
        var clusters = 0
        for (u in -8..8) for (v in -12..4) {
            if (at(crystal, u, v, -17) == Blocks.CRYSTAL) {
                clusters++
            }
        }
        assertTrue("crystal clusters $clusters", clusters >= 4)

        val river = ExpeditionSites.RIVER
        assertEquals(
            Blocks.WATER,
            at(river, ExpeditionSites.riverCentre(0), 0, -16)
        )
        assertEquals(
            Blocks.PLANKS,
            at(river, ExpeditionSites.riverCentre(0), 0, -15)
        )
        assertEquals(Blocks.CHEST, at(river, 8, -6, -15))
        assertEquals(Blocks.TORCH, at(river, -6, -8, -13))
        // The channel meanders but stays in the hall.
        for (v in -13..13) {
            val c = ExpeditionSites.riverCentre(v)
            assertTrue(c in -3..3)
            assertEquals(Blocks.WATER, at(river, c, v, -16))
        }
    }

    @Test
    fun springSaltTerraceGeometry() {
        val spring = ExpeditionSites.SPRING
        assertEquals(Blocks.WATER, at(spring, 0, 0, 0))
        assertEquals(Blocks.SAND, at(spring, 0, 0, -1))
        assertTrue(Blocks.isSolid(at(spring, 6, 0, 0)))
        assertEquals(Blocks.PLANKS, at(spring, 0, 7, 1))
        assertEquals(Blocks.CHEST, at(spring, 7, 5, 1))
        assertEquals(Blocks.AIR, at(spring, 0, 0, 1))

        val salt = ExpeditionSites.SALT
        assertEquals(Blocks.WATER, at(salt, 0, 0, 0))
        assertEquals(Blocks.SNOW, at(salt, 5, 0, 0))
        assertEquals(Blocks.SNOW, at(salt, -8, 3, 0))
        assertEquals(Blocks.CHEST, at(salt, 9, 6, 1))

        val terrace = ExpeditionSites.TERRACE
        // Steps rise toward -v; bottom channel is water.
        assertEquals(Blocks.WATER, at(terrace, 0, 12, 0))
        assertTrue(Blocks.isSolid(at(terrace, 0, 9, 0)))
        assertTrue(Blocks.isSolid(at(terrace, 0, -10, 5)))
        assertEquals(Blocks.FARMLAND_WET, at(terrace, 1, 7, 1))
        val crop = at(terrace, 0, 7, 2)
        assertTrue(
            crop == Blocks.WHEAT_CROP_3 ||
                crop == Blocks.BERRY_CROP_3
        )
        var flowers = 0
        for (u in -12..12) for (v in -12..10) {
            for (dy in 0..7) {
                val b = at(terrace, u, v, dy)
                if (b == Blocks.FLOWER_YELLOW ||
                    b == Blocks.FLOWER_BLUE ||
                    b == Blocks.RAIN_FLOWER
                ) {
                    flowers++
                }
            }
        }
        assertTrue("terrace flowers $flowers", flowers >= 40)
        assertEquals(Blocks.CHEST, at(terrace, -8, 10, 1))
    }

    @Test
    fun chestAndLightCellsMatchGeometry() {
        for (kind in 0 until ExpeditionSites.KIND_COUNT) {
            val chest = ExpeditionSites.CHESTS[kind]
            assertEquals(
                "chest kind $kind",
                Blocks.CHEST,
                at(kind, chest[0], chest[1], chest[2])
            )
            for (light in ExpeditionSites.LIGHTS[kind]) {
                val b = at(kind, light[0], light[1], light[2])
                assertTrue(
                    "light kind $kind at " +
                        light.contentToString() + " = $b",
                    b == Blocks.TORCH ||
                        b == Blocks.SIGNAL_LAMP_ON ||
                        b == Blocks.CAMPFIRE ||
                        Building.isLantern(b)
                )
            }
            // Outside the footprint is not claimed.
            assertEquals(
                Mansion.LEAVE, at(kind, 20, 0, 0)
            )
        }
    }

    @Test
    fun rotationRoundTrips() {
        for (facing in 0..3) {
            for (u in -14..14) for (v in -14..14) {
                val off = ExpeditionSites.localToOffset(
                    u, v, facing
                )
                val back = ExpeditionSites.offsetToLocal(
                    off[0], off[1], facing
                )
                assertEquals(u, back[0])
                assertEquals(v, back[1])
            }
        }
    }

    @Test
    fun sitesOnlyInGenerator17AndDeterministic() {
        val old = World(430430L, generatorVersion = 16)
        val fresh = World(430430L, generatorVersion = 17)
        var found = 0
        var regions = 0
        val kinds = HashSet<Int>()
        for (rz in -6..6) for (rx in -6..6) {
            assertNull(old.siteCenterRaw(rx, rz))
            val a = fresh.siteCenterRaw(rx, rz)
            val b = World(430430L, generatorVersion = 17)
                .siteCenterRaw(rx, rz)
            if (a == null) {
                assertNull(b)
            } else {
                assertNotNull(b)
                assertTrue(a.contentEquals(b!!))
                assertTrue(
                    a[4] in 0 until ExpeditionSites.KIND_COUNT
                )
                kinds.add(a[4])
                found++
            }
            regions++
        }
        println(
            "V430 sites $found/$regions kinds=" + kinds.size
        )
        assertTrue("sites $found/$regions", found >= 30)
        assertTrue("kinds present ${kinds.size}", kinds.size >= 4)
    }

    @Test
    fun stampedSiteChestAndThemedLoot() {
        val w = World(430431L, generatorVersion = 17)
        var site: IntArray? = null
        outer@ for (rz in -8..8) for (rx in -8..8) {
            val c = w.siteCenter(rx, rz)
            if (c != null) {
                site = c
                break@outer
            }
        }
        assertNotNull("a site exists near spawn regions", site)
        val s = site!!
        val chest = ExpeditionSites.CHESTS[s[4]]
        val off = ExpeditionSites.localToOffset(
            chest[0], chest[1], s[3]
        )
        val cx = s[0] + off[0]
        val cz = s[2] + off[1]
        val cy = s[1] + chest[2]
        assertEquals(s[4], w.siteChestKind(cx, cy, cz))
        val loot = w.lootFor(cx, cy, cz)
        assertTrue("loot ${loot.size}", loot.size >= 4)
        assertTrue(loot.all { it.second > 0 })
        assertEquals(loot, w.lootFor(cx, cy, cz))
        w.ensureChunk(w.chunkXOf(cx), w.chunkZOf(cz))
        println(
            "V430 site=" + s.contentToString() +
                " chestY=" + cy +
                " chestBlock=" + w.get(cx, cy, cz)
        )
        assertEquals(Blocks.CHEST, w.get(cx, cy, cz))
        // Every kind's loot is themed and non-empty.
        for (kind in 0 until ExpeditionSites.KIND_COUNT) {
            val themed = w.siteLoot(kind, 100, 40, -100)
            assertTrue(themed.size >= 4)
            assertTrue(themed.all { it.second > 0 })
        }
        assertTrue(
            w.siteLoot(ExpeditionSites.MINE, 1, 2, 3)
                .any { it.first == Items.RAIL }
        )
        assertTrue(
            w.siteLoot(ExpeditionSites.CRYSTAL, 1, 2, 3)
                .any { it.first == Blocks.CRYSTAL.toInt() }
        )
    }

    @Test
    fun springHealingRules() {
        assertEquals(2f, Survival.SPRING_HEAL_INTERVAL_SECONDS)
        assertEquals(11, Survival.springHealedHealth(10))
        assertEquals(20, Survival.springHealedHealth(19))
        assertEquals(20, Survival.springHealedHealth(20))
        assertEquals(0, Survival.springHealedHealth(0))
    }

    @Test
    fun villagerRumoursMentionSites() {
        val all = (0..3).flatMap { profession ->
            (0 until 8).map {
                Villagers.lineFor(profession, 0.25f, it)
            }
        }
        for (word in listOf("矿洞", "遗迹", "温泉", "梯田")) {
            assertTrue(word, all.any { it.contains(word) })
        }
        // Watchtower rumours still rotate in.
        assertTrue(all.any { it.contains("瞭望塔") })
    }

    @Test
    fun lanWorldRoundTripsGenerator17() {
        val msg = LanProtocol.Msg.WorldMsg(
            seed = 430430L,
            generatorVersion = 17,
            exaggerated = true,
            dimension = 0,
            px = 10f, py = 40f, pz = -20f,
            editsB64 = "QUJD",
            dimEditsB64 = "",
            exaggeratedLevel = 2.5f,
            undergroundDepth = 208,
            pxD = 1234567.5, pzD = -7654321.25,
            abstractProb = 0.75f,
            abstractArea = 1.5f,
            abstractLayers = 4,
            abstractLayerHeight = 24
        )
        val decoded = LanProtocol.decode(
            LanProtocol.encode(msg)
        ) as LanProtocol.Msg.WorldMsg
        assertEquals(17, decoded.generatorVersion)
        val hostile = LanProtocol.decode(
            "TW1 WORLD 99 99 1 0 1.0 40.0 2.0 - - 1.0 128 " +
                "0 0 9.0 99.0 99 9999"
        ) as LanProtocol.Msg.WorldMsg
        assertEquals(37, hostile.generatorVersion)
        // Save clamp raised to v17, old saves keep theirs.
        assertEquals(
            37,
            SaveStore.decodeMeta("generatorVersion=99\n")
                .generatorVersion
        )
        assertEquals(
            16,
            SaveStore.decodeMeta("generatorVersion=16\n")
                .generatorVersion
        )
    }

    @Test
    fun wiringGuards() {
        val world = src("World.kt")
        assertTrue(world.contains("stampExpeditionSites"))
        assertTrue(world.contains("generatorVersion >= 17"))
        assertTrue(world.contains("siteChestKind"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("generatorVersion = 37"))
        val save = src("SaveStore.kt")
        assertTrue(save.contains("coerceIn(1, 37)"))
        val renderer = src("Renderer.kt")
        assertTrue(renderer.contains("springHealedHealth"))
        assertTrue(renderer.contains("ExpeditionSites.SPRING"))
        val hud = src("HudView.kt")
        assertTrue(hud.contains("ExpeditionSites.name"))
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 285"))
        assertTrue(gradle.contains("versionName = \"6.134.0\""))
    }

    // ---- v4.3.0 defect batch: plants + water ----

    @Test
    fun plantTilesAlphaCutoutBothAtlases() {
        for (name in listOf("atlas.png", "atlas_pixel.png")) {
            val alpha = pngAlpha(
                repoFile("app/src/main/assets/textures/$name")
            )
            for (tile in Textures.CUTOUT_TILES) {
                val col = tile % 8
                val row = tile / 8
                var transparent = 0
                var total = 0
                for (y in 0 until 128) {
                    for (x in 0 until 128) {
                        val a = alpha[
                            (row * 128 + y) * 1024 + col * 128 + x
                        ].toInt() and 0xFF
                        if (a < 128) transparent++
                        total++
                    }
                }
                val frac = transparent.toFloat() / total
                assertTrue(
                    "$name tile $tile transparent=$frac",
                    frac in 0.35f..0.95f
                )
            }
        }
        // Every fragment variant discards cutout alpha.
        val renderer = src("Renderer.kt")
        assertEquals(
            5,
            renderer.split("cutout && c.a < 0.5").size - 1
        )
    }

    @Test
    fun airborneWaterDoesNotSpreadSideways() {
        // Falling column in mid-air: no sideways change
        // at any height, only the bottom cell falls.
        val cells = HashMap<Triple<Int, Int, Int>, Int>()
        for (y in 20..26) {
            cells[Triple(0, y, 0)] = Blocks.WATERFALL
        }
        val get = { x: Int, y: Int, z: Int ->
            cells[Triple(x, y, z)] ?: Blocks.AIR
        }
        for (y in 21..26) {
            val changes = Fluid.step(0, y, 0, get)
            assertTrue(
                "y=$y changes=${changes.size}",
                changes.all { it[0] == 0 && it[2] == 0 }
            )
        }
        assertTrue(!Fluid.supported(Fluid.Kind.WATER, 0, 26, 0, get))
        // Supported pool still spreads sideways.
        val pool = HashMap<Triple<Int, Int, Int>, Int>()
        for (x in -3..3) for (z in -3..3) {
            pool[Triple(x, 19, z)] = Blocks.STONE
        }
        pool[Triple(0, 20, 0)] = Blocks.WATER
        val getPool = { x: Int, y: Int, z: Int ->
            pool[Triple(x, y, z)] ?: Blocks.AIR
        }
        assertTrue(
            Fluid.supported(Fluid.Kind.WATER, 0, 20, 0, getPool)
        )
        val spread = Fluid.step(0, 20, 0, getPool)
        assertTrue(spread.any { it[0] != 0 || it[2] != 0 })
        assertTrue(spread.all { it[1] == 20 })
    }

    @Test
    fun crosshairIgnoresAllFluids() {
        val w = World(430430L, generatorVersion = 17)
        val y = 220
        w.set(3, y, 0, Blocks.FLOW_WATER_1 + 3)
        w.set(4, y, 0, Blocks.WATERFALL)
        w.set(5, y, 0, Blocks.LAVA)
        w.set(6, y, 0, Blocks.STONE)
        val hit = w.raycastD(0.5, y + 0.5, 0.5, 1f, 0f, 0f, 10f)
        assertNotNull(hit)
        assertEquals(6, hit!!.x)
        assertEquals(Blocks.STONE, hit.block)
        // Fluid alone: no hit, digging it is invalid.
        w.set(6, y, 0, Blocks.AIR)
        assertNull(w.raycastD(0.5, y + 0.5, 0.5, 1f, 0f, 0f, 10f))
    }

    @Test
    fun diveControlBeatsAutoFloat() {
        assertTrue(Swim.DIVE_SPEED <= -3.5f)
        assertTrue(Swim.DRIFT_UP_SPEED <= 1.5f)
        assertEquals(
            Swim.DIVE_SPEED,
            Fluid.buoyancyVy(Fluid.Kind.WATER, true, false, true),
            0.001f
        )
        assertTrue(
            Fluid.buoyancyVy(Fluid.Kind.WATER, false, true, true) > 3f
        )
        val renderer = src("Renderer.kt")
        assertTrue(renderer.contains("waistBlock"))
        assertTrue(renderer.contains("eyeBlock"))
    }

    @Test
    fun waterSurfaceSharedCornersAgree() {
        val cells = HashMap<Triple<Int, Int, Int>, Int>()
        val levels = intArrayOf(8, 5, 3, 7, 2, 6, 4, 8, 1)
        var i = 0
        for (z in -1..1) for (x in -1..1) {
            cells[Triple(x, 20, z)] =
                Fluid.blockForLevel(Fluid.Kind.WATER, levels[i++])
            cells[Triple(x, 19, z)] = Blocks.STONE
        }
        val get = { x: Int, y: Int, z: Int ->
            cells[Triple(x, y, z)] ?: Blocks.AIR
        }
        val a = FloatArray(4)
        val b = FloatArray(4)
        val c = FloatArray(4)
        Fluid.cornerHeights(0, 20, 0, get, a)
        Fluid.cornerHeights(1, 20, 0, get, b)
        Fluid.cornerHeights(0, 20, 1, get, c)
        // Shared vertical edge corners: a[1]==b[0], a[2]==b[3].
        assertEquals(a[1], b[0], 0.000001f)
        assertEquals(a[2], b[3], 0.000001f)
        // Shared horizontal edge: a[3]==c[0], a[2]==c[1].
        assertEquals(a[3], c[0], 0.000001f)
        assertEquals(a[2], c[1], 0.000001f)
        // Slope: high side corner above low side corner.
        assertTrue(a[0] != a[2])
    }

    @Test
    fun mansionMarkerFilterAndDiscovery() {
        assertTrue(
            MapMarkers.mansionVisible(true, 17, false, 200.0, false)
        )
        assertTrue(
            MapMarkers.mansionVisible(true, 17, false, 900.0, true)
        )
        assertTrue(
            !MapMarkers.mansionVisible(false, 17, false, 10.0, true)
        )
        // v5.6.0: far/unexplored mansions show too
        // (triple hiding removed).
        assertTrue(
            MapMarkers.mansionVisible(true, 17, false, 900.0, false)
        )
        assertTrue(
            !MapMarkers.mansionVisible(true, 13, false, 10.0, true)
        )
        assertTrue(
            MapMarkers.MANSION_COLOR != MapMarkers.VILLAGE_COLOR
        )
        assertTrue(MapMarkers.villageVisible(true, false))
        assertTrue(!MapMarkers.villageVisible(false, false))
    }

    @Test
    fun rainforestShareTrimmedInV17() {
        fun share(gen: Int): Float {
            val w = World(430431L, generatorVersion = gen)
            var land = 0
            var rain = 0
            var x = -3000
            while (x <= 3000) {
                var z = -3000
                while (z <= 3000) {
                    val h = w.terrainHeight(x, z)
                    if (h >= World.SEA) {
                        land++
                        if (w.biomeAtHeight(x, z, h) ==
                            Survival.Biome.RAINFOREST
                        ) {
                            rain++
                        }
                    }
                    z += 40
                }
                x += 40
            }
            return if (land == 0) 0f else rain * 100f / land
        }
        val v16 = share(16)
        val v17 = share(17)
        println("V430 rainforest share v16=$v16 v17=$v17")
        assertTrue("v16=$v16 v17=$v17", v17 < v16)
        assertTrue("v17=$v17", v17 < 9f)
        // Actual vs target for every ecology (v17).
        val w = World(430431L, generatorVersion = 17)
        val counts = HashMap<Survival.Biome, Int>()
        var land = 0
        var x = -4000
        while (x <= 4000) {
            var z = -4000
            while (z <= 4000) {
                val h = w.terrainHeight(x, z)
                if (h >= World.SEA) {
                    land++
                    val b = w.displayBiomeAtHeight(x, z, h)
                    counts[b] = (counts[b] ?: 0) + 1
                }
                z += 40
            }
            x += 40
        }
        for ((biome, target) in Ecology32.TARGETS) {
            val actual = (counts[biome] ?: 0) * 100f /
                maxOf(land, 1)
            println(
                "V430 share $biome actual=" +
                    String.format("%.2f", actual) +
                    " target=$target"
            )
        }
        val rainActual = (counts[Survival.Biome.RAINFOREST]
            ?: 0) * 100f / maxOf(land, 1)
        assertTrue("rain actual=$rainActual", rainActual < 9f)
    }

    @Test
    fun biomeDecisionSingleSource() {
        // Map, minimap, region label, legend and
        // generation all read displayBiomeAt: the two
        // entry points agree at random points, and
        // plateau country never displays as rainforest.
        for (gen in listOf(15, 16, 17)) {
            val w = World(430432L, generatorVersion = gen)
            var plateauRain = 0
            var checked = 0
            var x = -2600
            while (x <= 2600) {
                var z = -2600
                while (z <= 2600) {
                    val h = w.terrainHeight(x, z)
                    assertEquals(
                        w.displayBiomeAt(x, z),
                        w.displayBiomeAtHeight(x, z, h)
                    )
                    if (w.isPlateau(x, z) &&
                        w.displayBiomeAt(x, z) ==
                        Survival.Biome.RAINFOREST
                    ) {
                        plateauRain++
                    }
                    checked++
                    z += 53
                }
                x += 53
            }
            assertTrue(checked > 5000)
            assertEquals("gen=$gen plateauRain", 0, plateauRain)
        }
        // Wiring: every display surface uses the one
        // decision, none reads raw biomeAt for colour
        // or naming.
        assertTrue(src("MapEngine.kt").contains("displayBiomeAt"))
        assertTrue(src("HudView.kt").contains("displayBiomeAt"))
        assertTrue(
            src("Renderer.kt").contains("displayBiomeAtHeight")
        )
    }

    @Test
    fun patchRunsAreWideInV17() {
        // Transect run lengths of land biomes: v17
        // patches should run far wider than v16.
        fun medianRun(gen: Int): Int {
            val w = World(430433L, generatorVersion = gen)
            val runs = ArrayList<Int>()
            for (z in -3000..3000 step 500) {
                var prev: Survival.Biome? = null
                var run = 0
                var x = -4000
                while (x <= 4000) {
                    val h = w.terrainHeight(x, z)
                    val b = if (h >= World.SEA) {
                        w.displayBiomeAtHeight(x, z, h)
                    } else {
                        null
                    }
                    if (b == prev && b != null) {
                        run += 20
                    } else {
                        if (prev != null && run > 0) runs.add(run)
                        prev = b
                        run = 20
                    }
                    x += 20
                }
                if (prev != null && run > 0) runs.add(run)
            }
            runs.sort()
            // Area-weighted mean run: long patches cover
            // most land; median chord understates the
            // patch diameter the design targets (600+).
            val total = runs.sum().toLong()
            val weighted = if (total == 0L) {
                0
            } else {
                (runs.sumOf { it.toLong() * it } / total).toInt()
            }
            println(
                "V430 runs gen=$gen median=" +
                    (if (runs.isEmpty()) 0
                     else runs[runs.size / 2]) +
                    " weighted=$weighted count=" + runs.size
            )
            return weighted
        }
        val v16 = medianRun(16)
        val v17 = medianRun(17)
        println("V430 patch median run v16=$v16 v17=$v17")
        assertTrue("v16=$v16 v17=$v17", v17 > v16)
        assertTrue("v17=$v17", v17 >= 300)
    }

    @Test
    fun musicKeptOnlyGapMicroTuned() {
        assertEquals(
            listOf("music_day", "music_night", "music_menu"),
            Ambience.MUSIC
        )
        assertEquals(18, Ambience.MUSIC_GAP_SECONDS)
    }

    /** Minimal RGBA8 PNG alpha decoder (no ImageIO on
     *  the Android unit-test classpath). */
    private fun pngAlpha(file: File): ByteArray {
        val bytes = file.readBytes()
        var pos = 8
        var width = 0
        var height = 0
        val idat = java.io.ByteArrayOutputStream()
        while (pos + 8 <= bytes.size) {
            val len = ((bytes[pos].toInt() and 0xFF) shl 24) or
                ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                (bytes[pos + 3].toInt() and 0xFF)
            val type = String(bytes, pos + 4, 4)
            when (type) {
                "IHDR" -> {
                    width = ((bytes[pos + 8].toInt() and 0xFF)
                        shl 24) or
                        ((bytes[pos + 9].toInt() and 0xFF)
                            shl 16) or
                        ((bytes[pos + 10].toInt() and 0xFF)
                            shl 8) or
                        (bytes[pos + 11].toInt() and 0xFF)
                    height = ((bytes[pos + 12].toInt() and 0xFF)
                        shl 24) or
                        ((bytes[pos + 13].toInt() and 0xFF)
                            shl 16) or
                        ((bytes[pos + 14].toInt() and 0xFF)
                            shl 8) or
                        (bytes[pos + 15].toInt() and 0xFF)
                    // 8-bit RGBA, non-interlaced only.
                    assertEquals(8, bytes[pos + 16].toInt())
                    assertEquals(6, bytes[pos + 17].toInt())
                    assertEquals(0, bytes[pos + 20].toInt())
                }
                "IDAT" -> idat.write(bytes, pos + 8, len)
                "IEND" -> break
            }
            pos += 12 + len
        }
        val raw = ByteArray(height * (1 + width * 4))
        val inflater = java.util.zip.Inflater()
        inflater.setInput(idat.toByteArray())
        var off = 0
        while (!inflater.finished() && off < raw.size) {
            val n = inflater.inflate(raw, off, raw.size - off)
            if (n <= 0) break
            off += n
        }
        inflater.end()
        val alpha = ByteArray(width * height)
        val stride = width * 4
        var prev = ByteArray(stride)
        for (y in 0 until height) {
            val rowStart = y * (1 + stride)
            val filter = raw[rowStart].toInt()
            val row = ByteArray(stride)
            for (i in 0 until stride) {
                val v = raw[rowStart + 1 + i].toInt() and 0xFF
                val left = if (i >= 4) {
                    row[i - 4].toInt() and 0xFF
                } else {
                    0
                }
                val up = prev[i].toInt() and 0xFF
                val upLeft = if (i >= 4) {
                    prev[i - 4].toInt() and 0xFF
                } else {
                    0
                }
                val recon = when (filter) {
                    0 -> v
                    1 -> v + left
                    2 -> v + up
                    3 -> v + (left + up) / 2
                    4 -> {
                        val p = left + up - upLeft
                        val pa = kotlin.math.abs(p - left)
                        val pb = kotlin.math.abs(p - up)
                        val pc = kotlin.math.abs(p - upLeft)
                        val pred = when {
                            pa <= pb && pa <= pc -> left
                            pb <= pc -> up
                            else -> upLeft
                        }
                        v + pred
                    }
                    else -> v
                }
                row[i] = (recon and 0xFF).toByte()
            }
            for (x in 0 until width) {
                alpha[y * width + x] = row[x * 4 + 3]
            }
            prev = row
        }
        return alpha
    }
}
