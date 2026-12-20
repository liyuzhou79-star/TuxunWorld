package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62580Test {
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
    fun stockScanHoist() {
        val vil = repoFile(
            "app/src/main/java/com/tuxunworld/android/Villager.kt"
        ).readText()
        val inv = repoFile(
            "app/src/main/java/com/tuxunworld/android/Inventory.kt"
        ).readText()
        assertTrue(vil.contains("Stock scan hoist (v6.258.0)"))
        assertTrue(vil.contains("while (++i < stockCount)"))
        assertTrue(vil.contains("Scalar villager decode (v6.456.0)"))
        assertTrue(!vil.contains("stock.indices"))
        assertTrue(!vil.contains("stockParts.indices"))
        assertTrue(inv.contains("while (++i < fallbackCount)"))
        assertTrue(!inv.contains("fallback.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 652"))
        assertTrue(gradle.contains(
            "versionName = \"6.501.0\""))
    }
}
