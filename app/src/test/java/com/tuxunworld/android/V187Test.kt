package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v1.87.0 bag/chest UI overhaul + settings fixes.
 * Chest is real storage (27 slots per position, saved);
 * transfers pick/put/merge/swap/quick-move/sort conserve
 * items; dirty cells and icon cache bound the redraw work;
 * settings rows are taller with bottom padding so the last
 * row scrolls fully above the footer.
 */
class V187Test {

    private fun transfer(
        bag: Map<Int, Int> = emptyMap(),
        chest: List<SlotStack> = emptyList(),
        creative: Boolean = false
    ): Pair<Inventory, ChestTransfer> {
        val inv = Inventory()
        inv.resetEmpty()
        inv.creative = creative
        for ((item, count) in bag) inv.add(item, count)
        val slots = MutableList(ChestStore.SLOTS) { SlotStack.EMPTY }
        for ((i, stack) in chest.withIndex()) slots[i] = stack
        return inv to ChestTransfer(inv, slots)
    }

    @Test
    fun pickPutMergeSwap() {
        val stone = Blocks.STONE.toInt()
        val dirt = Blocks.DIRT.toInt()
        val (inv, t) = transfer(
            chest = listOf(SlotStack(stone, 40), SlotStack(dirt, 10))
        )
        // Pick up from chest, put into empty slot.
        assertTrue(t.clickChest(0))
        assertEquals(SlotStack(stone, 40), t.cursor)
        assertTrue(t.chest[0].isEmpty)
        assertTrue(t.clickChest(5))
        assertEquals(SlotStack(stone, 40), t.chest[5])
        assertEquals(null, t.cursor)
        // Merge into same item, remainder stays in hand.
        t.clickChest(5)
        t.chest[6] = SlotStack(stone, 50)
        assertTrue(t.clickChest(6))
        assertEquals(SlotStack(stone, 64), t.chest[6])
        assertEquals(SlotStack(stone, 26), t.cursor)
        // Swap with a different item.
        assertTrue(t.clickChest(1))
        assertEquals(SlotStack(stone, 26), t.chest[1])
        assertEquals(SlotStack(dirt, 10), t.cursor)
        // Full same-item stack: no-op, nothing lost.
        t.returnCursorToBag()
        assertEquals(10, inv.count(dirt))
        t.clickBag(dirt)
        t.chest[2] = SlotStack(dirt, 64)
        assertFalse(t.clickChest(2))
        assertEquals(SlotStack(dirt, 10), t.cursor)
        assertEquals(SlotStack(dirt, 64), t.chest[2])
    }

    @Test
    fun bagPickReturnAndSwap() {
        val stone = Blocks.STONE.toInt()
        val dirt = Blocks.DIRT.toInt()
        val (inv, t) = transfer(bag = mapOf(stone to 100, dirt to 5))
        // Pick one stack of 64, bag keeps the rest.
        assertTrue(t.clickBag(stone))
        assertEquals(SlotStack(stone, 64), t.cursor)
        assertEquals(36, inv.count(stone))
        // Tap same item: everything returns.
        assertTrue(t.clickBag(stone))
        assertEquals(null, t.cursor)
        assertEquals(100, inv.count(stone))
        // Pick stone, tap dirt: swap, stone returns whole.
        t.clickBag(stone)
        assertTrue(t.clickBag(dirt))
        assertEquals(SlotStack(dirt, 5), t.cursor)
        assertEquals(100, inv.count(stone))
        assertEquals(0, inv.count(dirt))
        // Blank tap returns; close returns too.
        assertTrue(t.clickBagEmpty())
        assertEquals(5, inv.count(dirt))
        t.clickBag(stone)
        t.returnCursorToBag()
        assertEquals(100, inv.count(stone))
        assertEquals(null, t.cursor)
    }

    @Test
    fun quickMoveBothWaysAndFullChest() {
        val stone = Blocks.STONE.toInt()
        val dirt = Blocks.DIRT.toInt()
        val (inv, t) = transfer(
            bag = mapOf(stone to 100),
            chest = listOf(SlotStack(stone, 60))
        )
        // Quick bag->chest: merge 4 first, then empty slot 60.
        assertEquals(64, t.quickBagToChest(stone))
        assertEquals(SlotStack(stone, 64), t.chest[0])
        assertEquals(SlotStack(stone, 60), t.chest[1])
        assertEquals(36, inv.count(stone))
        // Quick chest->bag always fits.
        assertTrue(t.quickChestToBag(1))
        assertTrue(t.chest[1].isEmpty)
        assertEquals(96, inv.count(stone))
        // Full chest: nothing moves, bag untouched.
        for (i in t.chest.indices) t.chest[i] = SlotStack(dirt, 64)
        assertEquals(0, t.quickBagToChest(stone))
        assertEquals(96, inv.count(stone))
        // One partial same-item slot: only the room moves.
        t.chest[3] = SlotStack(stone, 62)
        assertEquals(2, t.quickBagToChest(stone))
        assertEquals(94, inv.count(stone))
    }

    @Test
    fun sortMergesAndOrders() {
        val stone = Blocks.STONE.toInt()
        val dirt = Blocks.DIRT.toInt()
        val berry = Items.BERRY
        val (_, t) = transfer(
            chest = listOf(
                SlotStack(berry, 10), SlotStack(stone, 30),
                SlotStack.EMPTY, SlotStack(stone, 50),
                SlotStack(dirt, 5)
            )
        )
        t.sortChest()
        val filled = t.chest.filter { !it.isEmpty }
        // Stone merged 30+50=64+16, blocks before food.
        assertEquals(
            listOf(
                SlotStack(dirt, 5), SlotStack(stone, 64),
                SlotStack(stone, 16), SlotStack(berry, 10)
            ).sortedWith(
                compareBy({ Items.categoryOf(it.item) }, { it.item })
            ),
            filled
        )
        assertEquals(ChestStore.SLOTS, t.chest.size)
        assertTrue(t.chest.drop(filled.size).all { it.isEmpty })
    }

    @Test
    fun bagStacksSplitAndOrder() {
        val stone = Blocks.STONE.toInt()
        val stacks = BagStacks.fromCounts(
            mapOf(stone to 130, Items.BERRY to 3, Blocks.DIRT.toInt() to 0)
        )
        assertEquals(
            listOf(
                SlotStack(stone, 64), SlotStack(stone, 64),
                SlotStack(stone, 2), SlotStack(Items.BERRY, 3)
            ),
            stacks
        )
    }

    @Test
    fun creativePickAndReturn() {
        val stone = Blocks.STONE.toInt()
        val (inv, t) = transfer(creative = true)
        assertTrue(t.clickBag(stone))
        assertEquals(SlotStack(stone, 64), t.cursor)
        assertTrue(t.clickChest(0))
        assertEquals(SlotStack(stone, 64), t.chest[0])
        // Quick-move from chest in creative discards into
        // the infinite bag; chest still empties.
        assertTrue(t.quickChestToBag(0))
        assertTrue(t.chest[0].isEmpty)
        assertEquals(0, inv.count(stone))
        // Quick bag->chest in creative fills a stack free.
        assertEquals(64, t.quickBagToChest(stone))
        assertEquals(SlotStack(stone, 64), t.chest[0])
    }

    @Test
    fun seedLootOverflowToBag() {
        val stone = Blocks.STONE.toInt()
        val (inv, t) = transfer()
        for (i in 0 until ChestStore.SLOTS - 1) {
            t.chest[i] = SlotStack(Blocks.DIRT.toInt(), 64)
        }
        t.seedLoot(listOf(stone to 100))
        assertEquals(SlotStack(stone, 64), t.chest[ChestStore.SLOTS - 1])
        assertEquals(36, inv.count(stone))
    }

    @Test
    fun storeEncodeDecodeRoundTrip() {
        val store = ChestStore()
        val key = ChestKey(0, -123456, 70, 987654)
        val dimKey = ChestKey(1, -123456, 70, 987654)
        store.slots(key)[0] = SlotStack(Blocks.STONE.toInt(), 64)
        store.slots(key)[26] = SlotStack(Items.BERRY, 3)
        store.slots(dimKey)[1] = SlotStack(Blocks.DIRT.toInt(), 1)
        store.slots(ChestKey(0, 1, 2, 3)) // empty: dropped
        val text = store.encode()
        val back = ChestStore()
        back.decode(text)
        assertEquals(2, back.size)
        assertEquals(
            SlotStack(Blocks.STONE.toInt(), 64), back.peek(key)!![0]
        )
        assertEquals(SlotStack(Items.BERRY, 3), back.peek(key)!![26])
        assertEquals(
            SlotStack(Blocks.DIRT.toInt(), 1), back.peek(dimKey)!![1]
        )
        // Digging returns contents and forgets the chest.
        val inside = back.takeAll(key)
        assertEquals(2, inside.size)
        assertFalse(back.has(key))
        // Old save / garbage: empty, never fatal.
        back.decode(null)
        assertEquals(0, back.size)
        back.decode("garbage;;9,9,9,9:1.2;0,1,2,3:5.999,0,x.y")
        assertEquals(1, back.size)
        assertEquals(
            SlotStack(5, Inventory.MAX_STACK),
            back.peek(ChestKey(0, 1, 2, 3))!![0]
        )
    }

    @Test
    fun gridNeverOverlaps() {
        for (width in listOf(320f, 420f, 560f, 884f)) {
            val cols = ChestGrid.colsFor(width / 2f).coerceIn(4, 6)
            val rects = (0 until 60).map {
                ChestGrid.cellRect(it, width / 2f, cols)
            }
            for (i in rects.indices) {
                for (j in i + 1 until rects.size) {
                    val a = rects[i]
                    val b = rects[j]
                    val overlap = a[0] < b[0] + b[2] &&
                        b[0] < a[0] + a[2] &&
                        a[1] < b[1] + b[3] &&
                        b[1] < a[1] + a[3]
                    assertFalse("overlap $i/$j w=$width", overlap)
                }
            }
            // Cell size stays usable on a half screen.
            assertTrue(
                ChestGrid.cellSize(width / 2f, cols) >= 40f
            )
        }
        assertEquals(6, ChestGrid.CHEST_COLS)
        assertTrue(ChestGrid.MIN_CELL_DP >= 52f)
    }

    @Test
    fun dirtyCellsOnlyChanged() {
        val a = listOf(
            SlotStack(1, 5), SlotStack(2, 5), SlotStack.EMPTY
        )
        val b = listOf(
            SlotStack(1, 5), SlotStack(2, 6), SlotStack.EMPTY
        )
        assertEquals(listOf(1), DirtyCells.changed(a, b, -1, -1))
        assertEquals(
            listOf(0, 1), DirtyCells.changed(a, b, 0, -1)
        )
        assertEquals(
            emptyList<Int>(), DirtyCells.changed(a, a, 2, 2)
        )
    }

    @Test
    fun iconCacheEvictsAndInvalidates() {
        val cache = IconCacheModel(cap = 3)
        cache.put(1, 0); cache.put(2, 0); cache.put(3, 0)
        assertTrue(cache.touch(1, 0))
        assertFalse(cache.touch(9, 0))
        // 2 is now eldest and gets evicted.
        val evicted = cache.put(4, 0)
        assertEquals(cache.key(2, 0), evicted)
        assertEquals(1, cache.evictions)
        assertEquals(3, cache.size)
        // Style is part of the key.
        assertFalse(cache.touch(1, 1))
        cache.invalidateAll()
        assertEquals(0, cache.size)
        assertEquals(1, cache.invalidations)
    }

    @Test
    fun settingsBottomPaddingScrollsToEnd() {
        val rows = listOf(
            SettingsLayout.ROW_SLIDER_H,
            SettingsLayout.ROW_TOGGLE_H,
            SettingsLayout.ROW_CYCLE_H,
            SettingsLayout.ROW_BUTTON_H
        )
        val content = SettingsLayout.contentHeight(rows)
        val viewport = 200f
        val maxScroll = SettingsLayout.maxScroll(content, viewport)
        val lastBottom = content - SettingsLayout.BOTTOM_PAD
        // At max scroll the last row is fully visible with
        // padding to spare above the footer.
        assertTrue(
            SettingsLayout.rowFullyVisible(
                lastBottom, maxScroll, viewport
            )
        )
        assertTrue(viewport - (lastBottom - maxScroll) >= 20f)
        // Touch targets: rows and knob are finger sized.
        assertTrue(SettingsLayout.ROW_TOGGLE_H >= 56f)
        assertTrue(SettingsLayout.ROW_SLIDER_H >= 72f)
        assertTrue(SettingsLayout.SLIDER_KNOB >= 34f)
        assertTrue(SettingsLayout.SLIDER_TRACK_H >= 14f)
    }

    @Test
    fun dynTextPlanIncremental() {
        val a = listOf("视距", "渲染距离", "开")
        assertTrue(
            DynTextPlan.plan(a, a) is DynTextPlan.Plan.None
        )
        val partial = DynTextPlan.plan(
            a, listOf("视距", "渲染距离", "关")
        )
        assertTrue(partial is DynTextPlan.Plan.Partial)
        assertEquals(
            listOf(2), (partial as DynTextPlan.Plan.Partial).cells
        )
        assertTrue(
            DynTextPlan.plan(a, a + "新") is DynTextPlan.Plan.Full
        )
        val many = (0..20).map { "t$it" }
        val manyChanged = (0..20).map { "x$it" }
        assertTrue(
            DynTextPlan.plan(many, manyChanged)
                is DynTextPlan.Plan.Full
        )
    }

    @Test
    fun wiringGuards() {
        val main = File(
            "app/src/main/java/com/tuxunworld/android/MainActivity.kt"
        ).let {
            if (it.exists()) it.readText() else File(
                "src/main/java/com/tuxunworld/android/MainActivity.kt"
            ).readText()
        }
        // Chest screen: left bag, right chest, cursor return.
        assertTrue(main.contains("chestHeader(\"背包\")"))
        assertTrue(main.contains("chestHeader(\"箱子\")"))
        assertTrue(main.contains("returnCursorToBag()"))
        assertTrue(main.contains("onOpenChest"))
        assertTrue(main.contains("meta.chests"))
        assertTrue(main.contains("state.chestStore.decode"))
        // Plain-language settings label, no implementation talk.
        assertTrue(main.contains("快速构建地形"))
        assertFalse(main.contains("原生网格构建"))
        val renderer = File(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).let {
            if (it.exists()) it.readText() else File(
                "src/main/java/com/tuxunworld/android/Renderer.kt"
            ).readText()
        }
        assertTrue(renderer.contains("onOpenChest?.invoke"))
        assertTrue(renderer.contains("chestStore.takeAll"))
        // Instant-loot path is gone.
        assertFalse(renderer.contains("开箱得到"))
        val cpp = File("app/src/main/cpp/tuxunui.cpp").let {
            if (it.exists()) it.readText() else File(
                "src/main/cpp/tuxunui.cpp"
            ).readText()
        }
        // Settings bottom padding + bigger slider knob.
        assertTrue(cpp.contains("dp(30)"))
        assertTrue(cpp.contains("dp(36), dp(36)"))
        val nativeUi = File(
            "app/src/main/java/com/tuxunworld/android/NativeUi.kt"
        ).let {
            if (it.exists()) it.readText() else File(
                "src/main/java/com/tuxunworld/android/NativeUi.kt"
            ).readText()
        }
        assertTrue(nativeUi.contains("texSubImage2D"))
        assertTrue(nativeUi.contains("DynTextPlan.plan"))
    }
}
