package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61520Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Test
    fun everyItemHasExactlyOneTab() {
        val catalog = CreativeBag.catalog()
        assertTrue(catalog.size > 150)
        assertEquals(catalog.size, catalog.distinct().size)
        val homes = listOf(
            CreativeBag.TAB_BUILDING,
            CreativeBag.TAB_NATURE,
            CreativeBag.TAB_FUNCTIONAL,
            CreativeBag.TAB_MECHANICAL,
            CreativeBag.TAB_DECOR,
            CreativeBag.TAB_TOOLS,
            CreativeBag.TAB_FOOD,
            CreativeBag.TAB_INGREDIENTS
        )
        var covered = 0
        for (tab in homes) {
            val items = CreativeBag.itemsFor(tab, "")
            assertTrue("tab $tab empty", items.isNotEmpty())
            covered += items.size
        }
        assertEquals(catalog.size, covered)
        assertEquals(
            catalog.size,
            CreativeBag.itemsFor(CreativeBag.TAB_ALL, "").size
        )
        val found = CreativeBag.itemsFor(
            CreativeBag.TAB_SEARCH, "砖"
        )
        assertTrue(found.contains(Blocks.BRICK))
        assertTrue(found.all {
            Items.name(it).contains("砖")
        })
        assertEquals(10, CreativeBag.SINGLE_TABS.size)
        assertEquals(4, CreativeBag.BOTTOM_TABS.size)
    }

    @Test
    fun cursorTakePlaceSwapDelete() {
        val cursor = CreativeCursor()
        cursor.open()
        assertEquals(0, cursor.held)
        cursor.clickCatalog(Blocks.BRICK)
        assertEquals(Blocks.BRICK, cursor.held)
        var hotbar = listOf(Blocks.GRASS, 0, Blocks.DIRT)
        hotbar = cursor.clickHotbar(1, hotbar)!!
        assertEquals(Blocks.BRICK, hotbar[1])
        assertEquals(0, cursor.held)
        cursor.clickCatalog(Blocks.STONE)
        hotbar = cursor.clickHotbar(0, hotbar)!!
        assertEquals(Blocks.STONE, hotbar[0])
        assertEquals(Blocks.GRASS, cursor.held)
        cursor.clickDelete()
        assertEquals(0, cursor.held)
        hotbar = cursor.clickHotbar(2, hotbar)!!
        assertEquals(Blocks.DIRT, cursor.held)
        assertEquals(0, hotbar[2])
    }

    @Test
    fun oldCreativeDeletedSurvivalKept() {
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        assertTrue(main.contains("refreshCreativeBag()"))
        assertTrue(main.contains("CreativeBag.SINGLE_TABS"))
        // Old creative branch markers are gone.
        assertFalse(main.contains(
            "Category tabs + info + hotbar row"))
        assertFalse(main.contains(
            "Both modes use the classic slot bag"))
        // Survival bag entry stays.
        assertTrue(main.contains("refreshSurvivalBag()"))
        assertTrue(main.contains("BagLayout.survivalCellDp"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 598"))
        assertTrue(gradle.contains(
            "versionName = \"6.447.0\""))
    }
}
