package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62920Test {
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
    fun hotbarBoundsHoist() {
        val bag = repoFile(
            "app/src/main/java/com/tuxunworld/android/CreativeBag.kt"
        ).readText()
        val inv = repoFile(
            "app/src/main/java/com/tuxunworld/android/Inventory.kt"
        ).readText()
        assertTrue(bag.contains("Hotbar bounds hoist (v6.292.0)"))
        assertTrue(inv.contains("Hotbar bounds hoist (v6.292.0)"))
        assertTrue(bag.contains("slot >= hotbar.size"))
        assertTrue(inv.contains("slot >= hotbar.size"))
        assertTrue(!bag.contains("hotbar.indices"))
        assertTrue(!inv.contains("hotbar.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 540"))
        assertTrue(gradle.contains(
            "versionName = \"6.389.0\""))
    }
}
