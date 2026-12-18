package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61680Test {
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
    fun fakeItemIdsDroppedOnDecode() {
        val block = Blocks.PLACEABLE.first()
        val item = Items.ALL.first()
        val variant = Enchants.variantOf(
            Items.WOOD_PICK, Enchants.SWIFT, 2
        )
        assertTrue(Inventory.isKnownItem(block))
        assertTrue(Inventory.isKnownItem(item))
        assertTrue(Inventory.isKnownItem(variant))
        val inv = Inventory()
        assertTrue(inv.decode(
            block.toString() + ":5," +
                item + ":3," + variant + ":1," +
                "2000000000:64,999999:64"
        ))
        assertEquals(5, inv.count(block))
        assertEquals(3, inv.count(item))
        assertEquals(1, inv.count(variant))
        assertEquals(0, inv.count(2000000000))
        assertEquals(0, inv.count(999999))
        val hotbar = Inventory.decodeHotbar(
            block.toString() + ",2000000000," + item,
            List(10) { 0 }
        )
        assertEquals(block, hotbar[0])
        assertEquals(0, hotbar[1])
        assertEquals(item, hotbar[2])
        val layout = BagSlots.decodeLayout(
            "2000000000," + item
        )
        assertEquals(0, layout[0])
        assertEquals(item, layout[1])
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 454"))
        assertTrue(gradle.contains(
            "versionName = \"6.303.0\""))
    }
}
