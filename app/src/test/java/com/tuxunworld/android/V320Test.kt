package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * v3.2.0 performance round: giant-pattern, mansion
 * coordinate, mesh-table and daily predicates inlined,
 * tenth batch. Same decisions and values; terrain,
 * ecosystem, mesh faces, far vertices, block ids, save
 * encoding and render-distance semantics are untouched.
 */
class V320Test {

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

    private fun oldInBand(dx: Int, dz: Int): Boolean {
        val adx = abs(dx)
        val adz = abs(dz)
        if (adx > 2475 || adz > 2475) return false
        if (adx <= 2310 && abs(adz - 165) <= 82) return true
        val r2 = dx.toLong() * dx + dz.toLong() * dz
        return r2 >= 2310L * 2310 && r2 <= 2475L * 2475
    }

    private fun oldInBandPadded(
        dx: Int, dz: Int, pad: Int
    ): Boolean {
        val adx = abs(dx)
        val adz = abs(dz)
        if (adx > 2475 + pad || adz > 2475 + pad) return false
        if (adx <= 2310 + pad &&
            abs(adz - 165) <= 82 + pad
        ) return true
        val r2 = dx.toLong() * dx + dz.toLong() * dz
        val inner = (2310 - pad).toLong()
        val outer = (2475 + pad).toLong()
        return r2 >= inner * inner && r2 <= outer * outer
    }

    @Test
    fun giantPatternMatchesOldFormula() {
        val rnd = Random(320)
        var checked = 0
        var inBand = 0
        // Dense sweep across ring, bars and outside.
        for (dz in -2600..2600 step 37) {
            for (dx in -2600..2600 step 37) {
                assertEquals(
                    oldInBand(dx, dz),
                    GiantPattern.inBand(dx, dz)
                )
                if (oldInBand(dx, dz)) inBand++
                checked++
            }
        }
        // Bar edges and ring edges exactly.
        for (dz in listOf(82, 83, 165, 247, 248, -83, -247)) {
            for (dx in listOf(0, 2310, 2311, 2475, 2476)) {
                assertEquals(
                    oldInBand(dx, dz),
                    GiantPattern.inBand(dx, dz)
                )
                checked++
            }
        }
        for (pad in listOf(0, 1, 8, 64)) {
            repeat(5000) {
                val dx = rnd.nextInt(-3000, 3000)
                val dz = rnd.nextInt(-3000, 3000)
                assertEquals(
                    oldInBandPadded(dx, dz, pad),
                    GiantPattern.inBandPadded(dx, dz, pad)
                )
                checked++
            }
        }
        // regionOf is floorDiv by 16384 for every Int shape.
        for (c in listOf(
            Int.MIN_VALUE, -16385, -16384, -1, 0, 1,
            16383, 16384, 10_000_000, -10_000_000,
            Int.MAX_VALUE
        )) {
            assertEquals(
                Math.floorDiv(c, 16384),
                GiantPattern.regionOf(c)
            )
            checked++
        }
        repeat(20000) {
            val c = rnd.nextInt()
            assertEquals(
                Math.floorDiv(c, 16384),
                GiantPattern.regionOf(c)
            )
            checked++
        }
        // Map coverage: 3x3 sub-sample of old inBand.
        var covered = 0
        for (cell in listOf(1, 3, 16, 128)) {
            val step = maxOf(1, cell / 3)
            for (z in -2600..2600 step 211) {
                for (x in -2600..2600 step 211) {
                    var old = false
                    for (dz in -step..step step step) {
                        for (dx in -step..step step step) {
                            if (oldInBand(x + dx, z + dz)) {
                                old = true
                            }
                        }
                    }
                    assertEquals(
                        old,
                        GiantPattern.mapCoverage(x, z, cell, 0, 0)
                    )
                    if (old) covered++
                    checked++
                }
            }
        }
        assertTrue("inBand=$inBand", inBand > 100)
        assertTrue("covered=$covered", covered > 0)
        println(
            "V320 pattern checked=$checked inBand=$inBand " +
                "covered=$covered"
        )
    }

    @Test
    fun mansionCoordinatesRoundTrip() {
        var checked = 0
        for (facing in -5..8) {
            for (v in -2..Mansion.D + 6 step 3) {
                for (u in -2..Mansion.W + 2 step 3) {
                    val off = Mansion.localToOffset(u, v, facing)
                    val back = Mansion.offsetToLocal(
                        off[0], off[1], facing
                    )
                    assertEquals(u, back[0])
                    assertEquals(v, back[1])
                    checked++
                }
            }
        }
        // Facing 0 is the plain centre offset.
        val c = Mansion.localToOffset(
            Mansion.W / 2, Mansion.D / 2, 0
        )
        assertEquals(0, c[0])
        assertEquals(0, c[1])
        // Mansion state key packs both signs losslessly.
        val rnd = Random(321)
        repeat(20000) {
            val cx = rnd.nextInt(-10_000_000, 10_000_000)
            val cz = rnd.nextInt(-10_000_000, 10_000_000)
            val key = MansionState.key(cx, cz)
            assertEquals(cx, (key shr 32).toInt())
            assertEquals(cz, key.toInt())
            checked++
        }
        assertTrue("checked=$checked", checked > 20000)
        println("V320 mansion checked=$checked")
    }

    @Test
    fun dailyPredicatesMatch() {
        var checked = 0
        // Enchant names / roman / effect text, all shapes.
        for (type in -2..10) {
            Enchants.typeName(type); checked++
            for (level in -1..5) {
                Enchants.effectText(type, level); checked++
            }
        }
        assertEquals("疾掘", Enchants.typeName(Enchants.SWIFT))
        assertEquals("", Enchants.typeName(99))
        assertEquals("III", Enchants.roman(3))
        assertEquals("", Enchants.roman(0))
        assertTrue(
            Enchants.effectText(Enchants.SWIFT, 2)
                .contains("70%")
        )
        // Item name/colour over the whole id space.
        var named = 0
        for (item in 0 until 1024) {
            val n = Items.name(item)
            assertTrue(n.isNotEmpty())
            if (n != "物品") named++
            Items.color(item)
            checked += 2
        }
        assertTrue("named=$named", named > 100)
        // Crafting affordability mirrors canAfford/creative.
        val inv = Inventory()
        inv.add(10, 3)
        val recipe = Recipe(11, 1, mapOf(10 to 3))
        assertTrue(Crafting.canCraft(inv, recipe))
        val dear = Recipe(11, 1, mapOf(10 to 4))
        assertTrue(!Crafting.canCraft(inv, dear))
        inv.creative = true
        assertTrue(Crafting.canCraft(inv, dear))
        inv.creative = false
        // Villager trades: every profession, fallback alike.
        for (prof in -2..10) {
            val trades = Villagers.tradesFor(prof)
            assertEquals(4, trades.size)
            assertEquals(trades[0], Villagers.tradeFor(prof))
            checked++
        }
        val book = VillagerBook()
        val state = book.stateFor(100, -200, 3)
        assertTrue(state === book.stateFor(100, -200, 3))
        assertTrue(state !== book.stateFor(100, -200, 4))
        // Region label top edge, font-scale floor included.
        for (fs in listOf(0f, 0.4f, 0.5f, 1f, 1.5f, 3f)) {
            assertEquals(
                10f + 34f * fs.coerceAtLeast(0.5f) + 6f,
                RegionLabel.labelTopDp(fs)
            )
            checked++
        }
        // Weather thunder is consumed exactly once.
        val weather = WeatherSystem(7L)
        assertTrue(!weather.consumeThunder())
        weather.thunderPending = true
        assertTrue(weather.consumeThunder())
        assertTrue(!weather.consumeThunder())
        for (kind in WeatherSystem.Kind.entries) {
            assertEquals(
                kind == WeatherSystem.Kind.RAIN ||
                    kind == WeatherSystem.Kind.SNOW ||
                    kind == WeatherSystem.Kind.THUNDER,
                WeatherSystem.drawsPrecipitation(kind)
            )
            checked++
        }
        // Minecart speed is the plain hypotenuse.
        val cart = Rail.Minecart(1, 0f, 64f, 0f, 3f, 4f)
        assertEquals(hypot(3f, 4f), cart.speed())
        cart.vx = 0f; cart.vz = 0f
        assertEquals(0f, cart.speed())
        // Hotbar encoding round-trips through the decoder.
        val hotbar = listOf(1, 2, 3, 100, 101, 102)
        assertEquals(
            hotbar,
            Inventory.decodeHotbar(
                Inventory.encodeHotbar(hotbar), hotbar
            )
        )
        // Chest peek/has/detail follow the live store.
        val store = ChestStore()
        val key = ChestKey(0, 5, 64, -7)
        assertTrue(!store.has(key))
        assertEquals(null, store.peek(key))
        val slots = store.slots(key)
        assertTrue(store.has(key))
        assertTrue(store.peek(key) === slots)
        val transfer = ChestTransfer(inv, slots)
        assertEquals(42, transfer.detailItem(42))
        println("V320 daily checked=$checked named=$named")
    }

    @Test
    fun wiringGuards() {
        val structures = source("Structures.kt")
        assertTrue(structures.contains("inline fun regionOf"))
        assertTrue(structures.contains("inline fun inBand("))
        assertTrue(
            structures.contains("inline fun inBandPadded")
        )
        assertTrue(structures.contains("inline fun mapCoverage"))
        assertTrue(
            structures.contains("private inline fun inStairRun")
        )
        assertTrue(
            structures.contains("inline fun localToOffset")
        )
        assertTrue(
            structures.contains("inline fun offsetToLocal")
        )
        val mesher = source("ChunkMesher.kt")
        assertTrue(mesher.contains("inline fun ensure(extra"))
        assertTrue(mesher.contains("inline fun add(p: Int"))
        assertTrue(
            mesher.contains("private inline fun torchNear")
        )
        assertTrue(mesher.contains("inline fun isCachedTables"))
        val ench = source("Enchant.kt")
        assertTrue(ench.contains("inline fun typeName"))
        assertTrue(ench.contains("inline fun effectText"))
        val items = source("Items.kt")
        assertTrue(items.contains("inline fun name(item"))
        assertTrue(items.contains("inline fun color(item"))
        assertTrue(items.contains("inline fun canCraft"))
        val villager = source("Villager.kt")
        assertTrue(villager.contains("inline fun tradesFor"))
        assertTrue(villager.contains("inline fun tradeFor"))
        val weather = source("Weather.kt")
        assertTrue(weather.contains("inline fun consumeThunder"))
        assertTrue(
            weather.contains("inline fun drawsPrecipitation")
        )
        val chest = source("ChestLogic.kt")
        assertTrue(chest.contains("inline fun peek"))
        assertTrue(chest.contains("inline fun detailItem"))
        val gradle = listOf(
            File("build.gradle.kts"),
            File("app/build.gradle.kts"),
            File("repo/app/build.gradle.kts")
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 611"))
        assertTrue(gradle.contains("versionName = \"6.460.0\""))
    }
}
