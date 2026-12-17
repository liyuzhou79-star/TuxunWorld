package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/**
 * v3.1.0 performance round: minimap estimate cache,
 * chest/settings layout, villager/waterfall predicates
 * and inventory/experience/durability predicates
 * inlined, ninth batch. Same decisions and values;
 * terrain, ecosystem, mesh faces, far vertices, block
 * ids, save encoding and render-distance semantics are
 * untouched.
 */
class V310Test {

    private fun source(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/tuxunworld/android/$name"),
            File("app/src/main/java/com/tuxunworld/android/$name"),
            File(
                "repo/app/src/main/java/com/tuxunworld/" +
                    "android/$name"
            )
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun minimapCacheMatchesOldSemantics() {
        val cache = MinimapEstimateCache()
        val rnd = Random(310)
        var gets = 0
        var hits = 0
        // 65x65 minimap sweep, twice: second pass hits.
        for (pass in 0..1) {
            for (dz in -32..32) {
                for (dx in -32..32) {
                    val x = 1000 + dx * 4
                    val z = -2000 + dz * 4
                    val got = cache.get(x, z)
                    gets++
                    if (got != MinimapEstimateCache.MISS) {
                        hits++
                        assertEquals(0xFF000000.toInt() or
                            ((x * 31 + z) and 0xFFFFFF), got)
                    } else {
                        cache.put(x, z, 0xFF000000.toInt() or
                            ((x * 31 + z) and 0xFFFFFF))
                    }
                }
            }
        }
        assertEquals(2 * 4225, gets)
        assertTrue("hits=$hits", hits > 3500)
        // MISS colour never stored; clear drops everything.
        cache.put(7, 7, MinimapEstimateCache.MISS)
        assertEquals(
            MinimapEstimateCache.MISS, cache.get(7, 7)
        )
        cache.clear()
        assertEquals(
            MinimapEstimateCache.MISS, cache.get(1000, -2000)
        )
        // Random far coordinates incl. negatives round-trip
        // or miss cleanly, never a wrong colour.
        repeat(20000) {
            val x = rnd.nextInt(-10_000_000, 10_000_000)
            val z = rnd.nextInt(-10_000_000, 10_000_000)
            val color = 0xFF123456.toInt()
            cache.put(x, z, color)
            val got = cache.get(x, z)
            assertTrue(got == color ||
                got == MinimapEstimateCache.MISS)
        }
        println("V310 minimap gets=$gets hits=$hits")
    }

    @Test
    fun chestAndSettingsLayoutMatchOldFormulas() {
        var checked = 0
        for (w in listOf(0f, -5f, 100f, 320f, 360f, 412f,
            800f, 1280f)) {
            val oldCols = if (w <= 0f) 1 else
                ((w + 7f) / (52f + 7f)).toInt().coerceIn(1, 12)
            assertEquals(oldCols, ChestGrid.colsFor(w))
            for (cols in 1..12) {
                val cell = (w - 7f * (cols - 1)) / cols
                assertEquals(cell, ChestGrid.cellSize(w, cols))
                for (index in listOf(0, 1, 5, 17, 53)) {
                    val r = ChestGrid.cellRect(index, w, cols)
                    assertEquals(
                        (index % cols) * (cell + 7f), r[0])
                    assertEquals(
                        (index / cols) * (cell + 7f), r[1])
                    assertEquals(cell, r[2]); assertEquals(cell, r[3])
                    checked++
                }
                for (count in listOf(0, 1, 6, 27, 54)) {
                    val old = if (count <= 0) 0f else {
                        val rows = (count + cols - 1) / cols
                        rows * cell + (rows - 1) * 7f
                    }
                    assertEquals(
                        old, ChestGrid.contentHeight(count, w, cols))
                }
            }
        }
        val rows = listOf(62f, 60f, 78f, 46f)
        assertEquals(
            rows.sum() + 6f * rows.size + 44f,
            SettingsLayout.contentHeight(rows))
        assertEquals(44f, SettingsLayout.contentHeight(emptyList()))
        var scrollChecked = 0
        val rnd = Random(31)
        repeat(20000) {
            val content = rnd.nextFloat() * 4000f
            val view = rnd.nextFloat() * 1200f
            assertEquals(
                maxOf(0f, content - view),
                SettingsLayout.maxScroll(content, view))
            val bottom = rnd.nextFloat() * 4000f
            val scroll = rnd.nextFloat() * 2000f
            assertEquals(
                bottom - scroll <= view,
                SettingsLayout.rowFullyVisible(bottom, scroll, view))
            scrollChecked++
        }
        val model = IconCacheModel()
        for (item in 0 until 1024) for (style in 0..3) {
            assertEquals(
                (item.toLong() shl 8) or (style.toLong() and 0xFF),
                model.key(item, style))
        }
        println("V310 layout rects=$checked scroll=$scrollChecked")
    }

    @Test
    fun villagerPredicatesMatchOldFormulas() {
        fun oldMix(x: Int, z: Int, salt: Int): Long {
            var h = x.toLong() * 374761393L +
                z.toLong() * 668265263L +
                salt.toLong() * 2246822519L
            h = (h xor (h shr 13)) * 1274126177L
            h = h xor (h shr 16)
            return h and 0x7FFFFFFFL
        }
        var checked = 0
        for (cx in listOf(-100000, -16, 0, 16, 999984)) {
            for (cz in listOf(-999984, -1, 0, 32, 100000)) {
                for (index in 0..3) {
                    assertEquals(
                        ((index + oldMix(cx, cz, 3) % 4) % 4).toInt(),
                        Villagers.professionFor(cx, cz, index))
                    assertTrue(
                        Villagers.nameFor(cx, cz, index).isNotEmpty())
                    checked++
                }
            }
        }
        // Deterministic: same village, same people.
        assertEquals(
            Villagers.nameFor(160, -320, 2),
            Villagers.nameFor(160, -320, 2))
        var t = -0.1f
        while (t < 1.1f) {
            val old = when {
                t in 0.02f..0.44f -> Villagers.Phase.WANDER
                t in 0.44f..0.56f -> Villagers.Phase.HEAD_HOME
                t >= 0.56f || t < 0.02f -> Villagers.Phase.AT_HOME
                else -> Villagers.Phase.WANDER
            }
            assertEquals(old, Villagers.phaseAt(t))
            t += 0.001f
        }
        for (tier in -1..6) for (aff in -1..12) {
            val old = when {
                tier < 2 -> true
                tier == 2 -> aff >= 3
                else -> aff >= 7
            }
            assertEquals(old, Villagers.tierUnlocked(tier, aff))
        }
        for (aff in -2..12) {
            val old = when {
                aff < 3 -> 3 - aff
                aff < 7 -> 7 - aff
                else -> 0
            }
            assertEquals(old, Villagers.affectionToNextTier(aff))
        }
        var routes = 0
        for (route in Villagers.Route.entries) {
            for (phase in Villagers.Phase.entries) {
                for (reached in listOf(false, true)) {
                    Villagers.nextRoute(route, phase, reached)
                    routes++
                }
            }
        }
        assertEquals(36, routes)
        assertEquals(
            Villagers.Route.TO_DOOR_OUT,
            Villagers.nextRoute(
                Villagers.Route.WANDER,
                Villagers.Phase.AT_HOME, false))
        assertEquals(
            Villagers.Route.WANDER,
            Villagers.nextRoute(
                Villagers.Route.EXIT,
                Villagers.Phase.WANDER, true))
        for (d in listOf(-5f, 0f, 12f, 24f, 47.9f, 48f, 100f)) {
            val old = if (d >= 48f) 0f else {
                val u = 1f - d.coerceAtLeast(0f) / 48f
                u * u
            }
            assertEquals(old, WaterfallFx.levelForDistance(d))
        }
        println("V310 villager checked=$checked routes=$routes")
    }

    @Test
    fun inventoryExperienceDurabilityMatch() {
        val inv = Inventory()
        inv.add(10, 5); inv.add(11, 2)
        assertTrue(inv.canAfford(mapOf(10 to 5, 11 to 2)))
        assertTrue(!inv.canAfford(mapOf(10 to 6)))
        inv.creative = true
        assertTrue(inv.canAfford(mapOf(99 to 999)))
        assertTrue(inv.consumeForPlace(10))
        assertEquals(5, inv.count(10))
        inv.creative = false
        assertTrue(inv.consumeForPlace(10))
        assertEquals(4, inv.count(10))
        assertTrue(!inv.consumeForPlace(12345))
        var drops = 0
        for (block in 0 until 1024) {
            Drops.yieldFor(block); drops++
        }
        assertEquals(null, Drops.yieldFor(Blocks.AIR))
        assertEquals(null, Drops.yieldFor(Blocks.BEDROCK))
        assertEquals(
            Blocks.DIRT.toInt(), Drops.yieldFor(Blocks.GRASS))
        for (level in -3..200) {
            assertEquals(
                12 + 8 * level.coerceAtLeast(0),
                Experience.needFor(level))
        }
        val xp = Experience()
        assertEquals(12, xp.need())
        assertEquals(0f, xp.fraction())
        xp.gain(6)
        assertEquals(0.5f, xp.fraction())
        var xpBlocks = 0
        for (block in 0 until 1024) {
            val v = Experience.xpForBlock(block)
            assertTrue(v >= 0)
            if (v > 0) xpBlocks++
        }
        assertEquals(10, xpBlocks)
        val dur = ToolDurability()
        var tools = 0
        for (item in 0 until 1024) {
            val max = Items.maxDurability(item)
            if (max == 0) {
                assertEquals(0, dur.remaining(item))
                assertEquals(-1f, dur.fraction(item))
            } else {
                tools++
                assertEquals(max, dur.remaining(item))
                assertEquals(1f, dur.fraction(item))
            }
        }
        assertTrue("tools=$tools", tools > 0)
        println("V310 drops=$drops tools=$tools")
    }

    @Test
    fun wiringGuards() {
        val perf = source("Perf.kt")
        assertTrue(perf.contains("inline fun get(x: Int, z: Int)"))
        assertTrue(perf.contains("inline fun put(x: Int, z: Int"))
        val chest = source("ChestLogic.kt")
        assertTrue(chest.contains("inline fun cellRect"))
        assertTrue(chest.contains("inline fun maxScroll"))
        val villager = source("Villager.kt")
        assertTrue(villager.contains("inline fun phaseAt"))
        assertTrue(villager.contains("inline fun nextRoute"))
        assertTrue(villager.contains("inline fun levelForDistance"))
        val inv = source("Inventory.kt")
        assertTrue(inv.contains("inline fun canAfford"))
        assertTrue(inv.contains("inline fun yieldFor"))
        val ench = source("Enchant.kt")
        assertTrue(ench.contains("inline fun xpForBlock"))
        val items = source("Items.kt")
        assertTrue(items.contains("inline fun remaining"))
        assertTrue(items.contains("inline fun fraction"))
        val gradle = listOf(
            File("build.gradle.kts"),
            File("app/build.gradle.kts"),
            File("repo/app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 446"))
        assertTrue(gradle.contains("versionName = \"6.295.0\""))
    }
}
