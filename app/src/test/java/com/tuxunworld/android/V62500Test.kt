package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62500Test {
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
    fun bagScanHoist() {
        val inv = repoFile(
            "app/src/main/java/com/tuxunworld/android/Inventory.kt"
        ).readText()
        assertTrue(inv.contains("Bag scan hoist (v6.250.0)"))
        assertTrue(inv.contains("while (++slot < hotbarCount)"))
        assertTrue(inv.contains("while (++i <= slot)"))
        assertTrue(!inv.contains("for (slot in hotbar.indices)"))
        assertTrue(!inv.contains("for (i in 0..slot)"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 517"))
        assertTrue(gradle.contains(
            "versionName = \"6.366.0\""))
    }
}
