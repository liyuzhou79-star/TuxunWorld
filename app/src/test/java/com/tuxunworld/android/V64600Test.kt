package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64600Test {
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
    fun intRangeParse() {
        val inv = repoFile(
            "app/src/main/java/com/tuxunworld/android/Inventory.kt"
        ).readText()
        assertTrue(inv.contains("Int range parse (v6.460.0)"))
        assertTrue(!inv.contains("substring("))
        assertTrue(Inventory.parseIntRange("12:34", 0, 2) == 12)
        assertTrue(Inventory.parseIntRange("12:34", 3, 5) == 34)
        assertTrue(Inventory.parseIntRange("-5", 0, 2) == -5)
        assertTrue(Inventory.parseIntRange("+7", 0, 2) == 7)
        assertTrue(Inventory.parseIntRange("2147483647", 0, 10) == Int.MAX_VALUE)
        assertTrue(Inventory.parseIntRange("-2147483648", 0, 11) == Int.MIN_VALUE)
        assertTrue(Inventory.parseIntRange("2147483648", 0, 10) == null)
        assertTrue(Inventory.parseIntRange("-2147483649", 0, 11) == null)
        assertTrue(Inventory.parseIntRange("", 0, 0) == null)
        assertTrue(Inventory.parseIntRange("-", 0, 1) == null)
        assertTrue(Inventory.parseIntRange("1a", 0, 2) == null)
        assertTrue(Inventory.parseIntRange(" 1", 0, 2) == null)
        assertTrue(Inventory.parseIntRange("\u0661\u0662", 0, 2) == 12)

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 619"))
        assertTrue(gradle.contains(
            "versionName = \"6.468.0\""))
    }
}
