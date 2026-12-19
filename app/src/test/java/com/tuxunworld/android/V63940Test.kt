package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63940Test {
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
    fun bagStacksPacked() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/ChestLogic.kt").readText().contains("fromInventory"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/ChestLogic.kt").readText().contains("Triple(Items.categoryOf"))
        assertTrue(BagStacks.fromCounts(mapOf(8 to 1, 3 to 130)).map { it.item to it.count } == listOf(3 to 64, 3 to 64, 3 to 2, 8 to 1))
        assertTrue(BagStacks.fromInventory(Inventory()).isEmpty())
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 547"))
        assertTrue(gradle.contains(
            "versionName = \"6.396.0\""))
    }
}
