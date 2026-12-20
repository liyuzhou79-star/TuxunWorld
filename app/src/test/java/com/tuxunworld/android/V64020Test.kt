package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64020Test {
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
    fun layoutEncodeManual() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Inventory.kt").readText().split("Manual build (v6.402.0)").size == 3)
        assertTrue(Inventory.encodeHotbar(listOf(1, 2, 3)) == "1,2,3")
        assertTrue(BagSlots.encodeLayout(listOf(4, 5)) == "4,5")
        assertTrue(Inventory.encodeHotbar(emptyList()).isEmpty())
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 617"))
        assertTrue(gradle.contains(
            "versionName = \"6.466.0\""))
    }
}
