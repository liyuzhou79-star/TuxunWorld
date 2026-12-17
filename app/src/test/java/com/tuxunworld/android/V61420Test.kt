package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61420Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(
            System.getProperty("user.dir")
        )
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Test
    fun creativeBagClassicSlots() {
        val main = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "MainActivity.kt"
        ).readText()
        // Creative no longer pre-empted by the
        // native catalog panel.
        val open = main.substring(
            main.indexOf("private fun openInventory()")
        ).take(1200)
        assertTrue(!open.contains("openNativePanel"))
        assertTrue(main.contains("CreativeBag.SINGLE_TABS"))
        // Classic 9-column full-width grid.
        assertEquals(9, BagLayout.STORAGE_COLS)
        assertEquals(9, BagLayout.cols(884f))
        assertTrue(BagLayout.cellPitch(884f) > 90f)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 389"))
        assertTrue(gradle.contains(
            "versionName = \"6.238.0\""))
    }
}
