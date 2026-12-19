package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63960Test {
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
    fun creativeStacksPacked() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/ChestLogic.kt").readText().contains("creativeStacks"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/MainActivity.kt").readText().contains("Blocks.PLACEABLE + Items.ALL"))
        assertTrue(BagStacks.creativeStacks(emptyList()).isNotEmpty())
        assertTrue(BagStacks.creativeStacks(emptyList()).all { it.count == Inventory.MAX_STACK })
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 547"))
        assertTrue(gradle.contains(
            "versionName = \"6.396.0\""))
    }
}
