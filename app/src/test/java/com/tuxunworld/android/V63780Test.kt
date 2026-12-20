package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63780Test {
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
    fun bagSortKeyPrecompute() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/ChestLogic.kt"
        ).readText()
        assertTrue(src.contains("Sort-key precompute (v6.378.0)"))
        assertTrue(!src.contains("compareBy({ Items.categoryOf(it.key) }"))
        val stone = Blocks.STONE.toInt()
        val stacks = BagStacks.fromCounts(
            mapOf(stone to 130, Items.BERRY to 3, Blocks.DIRT.toInt() to 0)
        )
        assertEquals(
            listOf(
                SlotStack(stone, 64), SlotStack(stone, 64),
                SlotStack(stone, 2), SlotStack(Items.BERRY, 3)
            ),
            stacks
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 641"))
        assertTrue(gradle.contains(
            "versionName = \"6.490.0\""))
    }
}
