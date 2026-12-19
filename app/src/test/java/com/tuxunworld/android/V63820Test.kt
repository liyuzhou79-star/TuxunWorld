package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63820Test {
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
    fun reconcileTables() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/Inventory.kt"
        ).readText()
        assertTrue(src.contains("Layout reconcile tables (v6.382.0)"))
        assertTrue(!src.contains("ownedSet"))
        val layout = listOf(5, 0, 9, 5, 7)
        val owned = listOf(9, 5, 3, 3, 0)
        val out = BagSlots.reconcileLayout(layout, owned)
        assertEquals(27, out.size)
        assertEquals(5, out[0])
        assertEquals(3, out[1])
        assertEquals(9, out[2])
        assertEquals(0, out[3])
        assertEquals(0, out[4])
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 587"))
        assertTrue(gradle.contains(
            "versionName = \"6.436.0\""))
    }
}
