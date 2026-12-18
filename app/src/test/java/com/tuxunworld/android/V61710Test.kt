package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61710Test {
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
    fun chestFakeItemIdsDropped() {
        val item = Items.ALL.first()
        val variant = Enchants.variantOf(
            Items.WOOD_PICK, Enchants.SWIFT, 2
        )
        val store = ChestStore()
        store.decode(
            "0,10,64,20:" + item + ".5,2000000000.64," +
                variant + ".1" +
                ";0,30,64,40:999999.64"
        )
        assertEquals(1, store.size)
        val slots = store.peek(ChestKey(0, 10, 64, 20))!!
        assertEquals(item, slots[0].item)
        assertEquals(5, slots[0].count)
        assertTrue(slots[1].isEmpty)
        assertEquals(variant, slots[2].item)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 453"))
        assertTrue(gradle.contains(
            "versionName = \"6.302.0\""))
    }
}
