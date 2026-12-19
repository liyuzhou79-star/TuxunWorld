package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64460Test {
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
    fun hotbarLayoutScalar() {
        val inv = repoFile(
            "app/src/main/java/com/tuxunworld/android/Inventory.kt"
        ).readText()
        assertTrue(inv.split("Scalar slots (v6.446.0)").size == 2)
        assertTrue(inv.split("Scalar cells (v6.446.0)").size == 2)
        assertTrue(!inv.contains(".split(',')"))
        val hot = Inventory.decodeHotbar(
            "1,bad,3", listOf(0, 0, 0, 0))
        assertTrue(hot == listOf(1, 0, 3, 0))
        val lay = BagSlots.decodeLayout("1,,3")
        assertTrue(lay.size == BagSlots.STORAGE_SLOTS)
        assertTrue(lay[0] == 1 && lay[1] == 0 && lay[2] == 3)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 608"))
        assertTrue(gradle.contains(
            "versionName = \"6.457.0\""))
    }
}
