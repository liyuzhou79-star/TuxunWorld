package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63900Test {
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
    fun encodeIntArraySort() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Inventory.kt").readText().contains("IntArray key sort (v6.390.0)"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Items.kt").readText().contains("IntArray key sort (v6.390.0)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Inventory.kt").readText().contains("entries.sortedBy"))
        assertTrue(Inventory().encode() == "")
        assertTrue(Inventory().apply { add(9, 2); add(3, 5) }.encode() == "3:5,9:2")
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 575"))
        assertTrue(gradle.contains(
            "versionName = \"6.424.0\""))
    }
}
