package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * v4.2.0 roadmap stage 7 content batch one: watchtowers
 * (generator v16, new saves only), the watcher monster
 * with orbit/dash/retreat AI plus pack separation,
 * villager tower rumours, the cobblestone crafting
 * chain, and the LAN world-message fixes (generator
 * version clamp + abstract stacking tail fields).
 */
class V420Test {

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
    fun towerGeometryDoorWindowsPlatformChest() {
        for (variant in 0..2) {
            // Door opening two high on the +v side.
            assertEquals(
                Blocks.AIR,
                Watchtower.blockAt(0, 4, 1, variant)
            )
            assertEquals(
                Blocks.AIR,
                Watchtower.blockAt(0, 4, 2, variant)
            )
            // Window slits on side centres.
            for (dy in listOf(5, 11, 17)) {
                assertEquals(
                    Blocks.GLASS,
                    Watchtower.blockAt(0, -4, dy, variant)
                )
                assertEquals(
                    Blocks.GLASS,
                    Watchtower.blockAt(4, 0, dy, variant)
                )
            }
            // Floor, platform, parapet, chest, lamp, torches.
            assertTrue(
                Blocks.isSolid(Watchtower.blockAt(0, 0, 0, variant))
            )
            assertTrue(
                Blocks.isSolid(
                    Watchtower.blockAt(0, 0, 19, variant)
                )
            )
            assertEquals(
                Blocks.STONE_WALL,
                Watchtower.blockAt(0, 4, 20, variant)
            )
            assertEquals(
                Blocks.CHEST,
                Watchtower.blockAt(
                    Watchtower.CHEST_U, Watchtower.CHEST_V,
                    Watchtower.CHEST_DY, variant
                )
            )
            assertEquals(
                Blocks.SIGNAL_LAMP_ON,
                Watchtower.blockAt(0, 0, 20, variant)
            )
            assertEquals(
                Blocks.TORCH,
                Watchtower.blockAt(4, 4, 21, variant)
            )
            // Outside the footprint is not claimed.
            assertEquals(
                Mansion.LEAVE,
                Watchtower.blockAt(7, 0, 5, variant)
            )
            assertEquals(
                Mansion.LEAVE,
                Watchtower.blockAt(0, 0, 22, variant)
            )
        }
        // Variants change the wall material.
        assertEquals(
            Blocks.STONE_BRICK, Watchtower.blockAt(2, 4, 3, 0)
        )
        assertEquals(Blocks.BRICK, Watchtower.blockAt(2, 4, 3, 1))
        assertEquals(
            Blocks.SANDSTONE, Watchtower.blockAt(2, 4, 3, 2)
        )
    }

    @Test
    fun spiralStairClimbsToPlatform() {
        assertEquals(24, Watchtower.STAIR_RING.size)
        // Every step is solid with two air cells above it
        // (headroom), and consecutive steps are adjacent.
        for (i in 0..17) {
            val cell = Watchtower.STAIR_RING[i]
            val dy = 1 + i
            assertTrue(
                "step $i solid",
                Blocks.isSolid(
                    Watchtower.blockAt(cell[0], cell[1], dy, 0)
                )
            )
            assertEquals(
                "step $i headroom 1",
                Blocks.AIR,
                Watchtower.blockAt(cell[0], cell[1], dy + 1, 0)
            )
            assertEquals(
                "step $i headroom 2",
                Blocks.AIR,
                Watchtower.blockAt(cell[0], cell[1], dy + 2, 0)
            )
            if (i > 0) {
                val prev = Watchtower.STAIR_RING[i - 1]
                val step = abs(cell[0] - prev[0]) +
                    abs(cell[1] - prev[1])
                assertEquals("step $i adjacent", 1, step)
            }
        }
        // Top step (dy 18, stand on 19) reaches the
        // platform (dy 19, stand on 20) one block inward.
        val top = Watchtower.STAIR_RING[17]
        assertTrue(
            Blocks.isSolid(
                Watchtower.blockAt(top[0] + 1, top[1], 19, 0)
            )
        )
        // Guard anchors stand on solid ground.
        for (guard in Watchtower.GUARDS) {
            assertTrue(
                Blocks.isSolid(
                    Watchtower.blockAt(
                        guard[0], guard[1], guard[2] - 1, 0
                    )
                )
            )
        }
    }

    @Test
    fun towerRotationRoundTrips() {
        for (facing in 0..3) {
            for (u in -6..6) for (v in -6..6) {
                val off = Watchtower.localToOffset(u, v, facing)
                val back = Watchtower.offsetToLocal(
                    off[0], off[1], facing
                )
                assertEquals(u, back[0])
                assertEquals(v, back[1])
            }
        }
    }

    @Test
    fun towersOnlyInGenerator16AndDeterministic() {
        val old = World(420420L, generatorVersion = 15)
        val fresh = World(420420L, generatorVersion = 16)
        var found = 0
        var regions = 0
        for (rz in -6..6) for (rx in -6..6) {
            assertNull(old.towerCenterRaw(rx, rz))
            val a = fresh.towerCenterRaw(rx, rz)
            val b = World(420420L, generatorVersion = 16)
                .towerCenterRaw(rx, rz)
            if (a == null) {
                assertNull(b)
            } else {
                assertNotNull(b)
                assertTrue(a.contentEquals(b!!))
                found++
            }
            regions++
        }
        // Roughly a tower every other region or so; the
        // band is wide because land/slope gates vary.
        assertTrue(
            "towers $found/$regions",
            found in 10..regions
        )
        println("V420 towers $found/$regions regions")
    }

    @Test
    fun stampedTowerChestAndLoot() {
        val w = World(420421L, generatorVersion = 16)
        var tower: IntArray? = null
        outer@ for (rz in -8..8) for (rx in -8..8) {
            val c = w.towerCenter(rx, rz)
            if (c != null) {
                tower = c
                break@outer
            }
        }
        assertNotNull("a tower exists near spawn regions", tower)
        val t = tower!!
        val off = Watchtower.localToOffset(
            Watchtower.CHEST_U, Watchtower.CHEST_V, t[3]
        )
        val cx = t[0] + off[0]
        val cz = t[2] + off[1]
        val cy = t[1] + Watchtower.CHEST_DY
        assertTrue(w.isTowerChest(cx, cy, cz))
        val loot = w.lootFor(cx, cy, cz)
        assertTrue(loot.size >= 5)
        assertTrue(loot.all { it.second > 0 })
        assertTrue(
            loot.any { it.first == Items.IRON_INGOT }
        )
        // Deterministic loot.
        assertEquals(loot, w.lootFor(cx, cy, cz))
        // Platform lamp is stamped in the generated chunk.
        w.ensureChunk(w.chunkXOf(t[0]), w.chunkZOf(t[2]))
        w.ensureChunk(w.chunkXOf(cx), w.chunkZOf(cz))
        println(
            "V420 tower=" + t.contentToString() +
                " yOffset=" + w.yOffset +
                " centre19=" + w.get(t[0], t[1] + 19, t[2]) +
                " centre20=" + w.get(t[0], t[1] + 20, t[2]) +
                " chest=" + w.get(cx, cy, cz)
        )
        assertEquals(
            Blocks.SIGNAL_LAMP_ON,
            w.get(t[0], t[1] + 20, t[2])
        )
        assertEquals(Blocks.CHEST, w.get(cx, cy, cz))
    }

    @Test
    fun watcherAiModes() {
        fun mode(
            dist: Float, hp: Float = 1f,
            cd: Float = 0f, retreat: Float = 0f
        ) = CombatAi.watcherMode(dist, hp, cd, retreat)
        assertEquals(CombatAi.Mode.CHASE, mode(14f))
        assertEquals(CombatAi.Mode.CHASE, mode(2f))
        assertEquals(CombatAi.Mode.ORBIT, mode(4f))
        assertEquals(CombatAi.Mode.ORBIT, mode(2.6f))
        assertEquals(CombatAi.Mode.DASH, mode(8f))
        assertEquals(CombatAi.Mode.DASH, mode(10f))
        // Dash on cooldown falls back to chase.
        assertEquals(CombatAi.Mode.CHASE, mode(8f, cd = 1f))
        // Badly hurt at close range retreats; the timer
        // keeps it retreating even at dash range.
        assertEquals(CombatAi.Mode.RETREAT, mode(4f, hp = 0.2f))
        assertEquals(
            CombatAi.Mode.RETREAT, mode(8f, retreat = 0.5f)
        )
        // Hurt but far away still dashes in.
        assertEquals(CombatAi.Mode.DASH, mode(8f, hp = 0.2f))
        assertEquals(1f, CombatAi.orbitSign(2))
        assertEquals(-1f, CombatAi.orbitSign(3))
        assertEquals(20, Survival.WATCHER_MAX_HEALTH)
        assertEquals(4, Survival.WATCHER_DAMAGE)
        assertEquals(10, Experience.XP_WATCHER)
    }

    @Test
    fun separationPushesApartOnlyWhenClose() {
        val far = CombatAi.separation(2f, 0f)
        assertEquals(0f, far[0])
        assertEquals(0f, far[1])
        val near = CombatAi.separation(0.45f, 0f)
        assertTrue(near[0] > 0.5f)
        assertEquals(0f, near[1])
        val diag = CombatAi.separation(-0.3f, -0.3f)
        assertTrue(diag[0] < 0f && diag[1] < 0f)
        // Same spot: no NaN, no push.
        val same = CombatAi.separation(0f, 0f)
        assertEquals(0f, same[0])
        assertEquals(0f, same[1])
    }

    @Test
    fun cobblestoneCraftingChain() {
        assertEquals(107, Crafting.RECIPES.size) // v6.70.0 glass
        val inv = Inventory()
        inv.add(Blocks.COBBLESTONE, 12)
        inv.add(Blocks.COAL.toInt(), 1)
        val brick = Crafting.RECIPES.first {
            it.result == Blocks.STONE_BRICK.toInt() &&
                Blocks.COBBLESTONE in it.cost
        }
        assertTrue(Crafting.craft(inv, brick))
        assertEquals(2, inv.count(Blocks.STONE_BRICK.toInt()))
        assertEquals(8, inv.count(Blocks.COBBLESTONE))
        val stone = Crafting.RECIPES.first {
            it.result == Blocks.STONE.toInt()
        }
        assertTrue(Crafting.craft(inv, stone))
        assertEquals(2, inv.count(Blocks.STONE.toInt()))
        // Short on materials: nothing changes.
        val poor = Inventory()
        poor.add(Blocks.COBBLESTONE, 3)
        assertTrue(!Crafting.craft(poor, brick))
        assertEquals(3, poor.count(Blocks.COBBLESTONE))
    }

    @Test
    fun villagerRumoursMentionWatchtower() {
        for (profession in 0..3) {
            val lines = (0 until 8).map {
                Villagers.lineFor(profession, 0.25f, it)
            }
            assertTrue(
                "profession $profession rumour",
                lines.any { it.contains("瞭望塔") }
            )
        }
    }

    @Test
    fun lanWorldRoundTripsGenerator16AndAbstract() {
        val msg = LanProtocol.Msg.WorldMsg(
            seed = 420420L,
            generatorVersion = 16,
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
        assertEquals(16, decoded.generatorVersion)
        assertEquals(0.75f, decoded.abstractProb)
        assertEquals(1.5f, decoded.abstractArea)
        assertEquals(4, decoded.abstractLayers)
        assertEquals(24, decoded.abstractLayerHeight)
        assertEquals(1234567.5, decoded.pxD, 0.0)
        // Old-format line (no tail fields) still decodes
        // with abstract off, and v15 is no longer clamped
        // down to 14.
        val oldLine = "TW1 WORLD 99 15 1 0 1.0 40.0 2.0 - - " +
            "1.0 128"
        val old = LanProtocol.decode(oldLine)
            as LanProtocol.Msg.WorldMsg
        assertEquals(15, old.generatorVersion)
        assertEquals(0f, old.abstractProb)
        assertTrue(old.pxD.isNaN())
        // Hostile tail values are clamped, never trusted.
        val hostile = LanProtocol.decode(
            "TW1 WORLD 99 99 1 0 1.0 40.0 2.0 - - 1.0 128 " +
                "0 0 9.0 99.0 99 9999"
        ) as LanProtocol.Msg.WorldMsg
        assertEquals(65, hostile.generatorVersion)
        assertEquals(1f, hostile.abstractProb)
        assertEquals(4f, hostile.abstractArea)
        assertEquals(8, hostile.abstractLayers)
        assertEquals(64, hostile.abstractLayerHeight)
    }

    @Test
    fun wiringGuards() {
        val renderer = src("Renderer.kt")
        assertTrue(renderer.contains("tickTowerGuards"))
        assertTrue(renderer.contains("CombatAi.watcherMode"))
        assertTrue(renderer.contains("separationInto"))
        assertTrue(renderer.contains("WATCHER_DAMAGE"))
        val main = src("MainActivity.kt")
        assertTrue(main.contains("generatorVersion = 65"))
        assertTrue(main.contains("abstractProb = main.abstractProb"))
        assertTrue(
            main.contains("abstractProb = world.abstractProb")
        )
        val world = src("World.kt")
        assertTrue(world.contains("stampWatchtowers"))
        assertTrue(world.contains("generatorVersion >= 16"))
        val save = src("SaveStore.kt")
        assertTrue(save.contains("coerceIn(1, 65)"))
    }

    @Test
    fun versionGuard() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 374"))
        assertTrue(gradle.contains("versionName = \"6.223.0\""))
    }
}
