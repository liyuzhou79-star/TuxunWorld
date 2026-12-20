package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.137.0 custom bag layout + crafting grid. */
class V61370Test {
    private fun repoFile(rel: String): File = listOf(
        File(rel), File("../" + rel),
        File(System.getProperty("user.home") +
            "/workspace/tuxunworld-project/repo/" + rel)
    ).first { it.exists() }

    @Test
    fun layoutKeepsPlacesAndEmpties() {
        val layout = MutableList(27) { 0 }
        layout[5] = 3
        layout[26] = 7
        val out = BagSlots.reconcileLayout(
            layout, listOf(7, 3, 9))
        assertEquals(3, out[5])
        assertEquals(7, out[26])
        assertEquals(9, out[0])
        assertEquals(0, out[1])
        assertEquals(0, out[25])
        // Item gone: cell empties, others stay put.
        val out2 = BagSlots.reconcileLayout(
            out, listOf(3, 9))
        assertEquals(0, out2[26])
        assertEquals(3, out2[5])
        // Duplicate/corrupt cells dedupe.
        val dup = MutableList(27) { 0 }
        dup[2] = 3; dup[4] = 3; dup[6] = -5
        val out3 = BagSlots.reconcileLayout(
            dup, listOf(3))
        assertEquals(3, out3[2])
        assertEquals(0, out3[4])
        // Save round trip keeps exact places.
        val back = BagSlots.decodeLayout(
            BagSlots.encodeLayout(out))
        assertEquals(out, back)
        val meta = SaveMeta(bagLayout =
            BagSlots.encodeLayout(out))
        assertEquals(meta.bagLayout,
            SaveStore.decodeMeta(
                SaveStore.encodeMeta(meta)).bagLayout)
    }

    @Test
    fun moveSwapAndHotbarPlace() {
        val sel = BagSelection()
        sel.open(-1)
        val layout = MutableList(27) { 0 }
        layout[3] = 10; layout[8] = 20
        val hotbar = MutableList(10) { 0 }
        hotbar[0] = 30
        // Pick cell 3, move to empty cell 20.
        sel.clickStorageCell(3, 10, hotbar, layout)
        assertEquals(10, sel.selected)
        val (_, moved) = sel.clickStorageCell(
            20, 0, hotbar, layout)
        assertEquals(0, moved!![3])
        assertEquals(10, moved[20])
        assertEquals(20, moved[8])
        // Pick cell 8, swap with cell 20.
        sel.clickStorageCell(8, 20, hotbar, moved)
        val (_, swapped) = sel.clickStorageCell(
            20, 10, hotbar, moved)
        assertEquals(10, swapped!![8])
        assertEquals(20, swapped[20])
        // Hotbar pick onto a cell swaps back.
        sel.clickHotbarCell(0, hotbar)
        assertEquals(30, sel.selected)
        val (nextHot, placed) = sel.clickStorageCell(
            8, 10, hotbar, swapped)
        assertEquals(30, placed!![8])
        assertEquals(10, nextHot!![0])
    }

    @Test
    fun gridMatchExactOnly() {
        assertNull(Crafting.matchGrid(listOf(0, 0, 0, 0)))
        val planks = Crafting.matchGrid(
            listOf(Blocks.LOG.toInt(), 0, 0, 0))
        assertEquals(
            Blocks.PLANKS.toInt(), planks!!.result)
        val stick = Crafting.matchGrid(listOf(
            Blocks.PLANKS.toInt(),
            Blocks.PLANKS.toInt(), 0, 0))
        assertEquals(Items.STICK, stick!!.result)
        assertNull(Crafting.matchGrid(listOf(
            Blocks.PLANKS.toInt(), 0, 0, 0)))
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt").readText()
        assertTrue(main.contains("Crafting.matchGrid"))
        assertTrue(!main.contains(
            "RECIPES.firstOrNull"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 613"))
        assertTrue(gradle.contains(
            "versionName = \"6.462.0\""))
    }
}
