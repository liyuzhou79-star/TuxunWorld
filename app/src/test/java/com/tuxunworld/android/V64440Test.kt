package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64440Test {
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
    fun inventoryDecodeScalar() {
        val inv = repoFile(
            "app/src/main/java/com/tuxunworld/android/Inventory.kt"
        ).readText()
        assertTrue(inv.contains("Scalar segments (v6.444.0)"))
        assertTrue(!inv.contains("for (part in text.split(','))"))
        val bag = Inventory()
        assertTrue(bag.decode("1:5,bad,2:3:4,3:7"))
        assertTrue(bag.count(1) == 5)
        assertTrue(bag.count(3) == 7)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 659"))
        assertTrue(gradle.contains(
            "versionName = \"6.508.0\""))
    }
}
