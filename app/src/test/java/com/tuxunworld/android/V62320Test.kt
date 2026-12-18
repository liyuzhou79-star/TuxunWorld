package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62320Test {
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
    fun entityDrawHoist() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(ren.contains("while (vi < villagerCount)"))
        assertTrue(ren.contains("while (ai < animalCount)"))
        assertTrue(ren.contains("while (mi < monsterCount)"))
        assertTrue(!ren.contains("villagers.indices"))
        assertTrue(!ren.contains("animals.indices"))
        assertTrue(!ren.contains("monsters.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 453"))
        assertTrue(gradle.contains(
            "versionName = \"6.302.0\""))
    }
}
