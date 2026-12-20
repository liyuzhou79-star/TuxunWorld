package com.tuxunworld.android

import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63700Test {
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
    fun tabCache() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/CreativeBag.kt"
        ).readText()
        assertTrue(src.contains("tabCache"))
        for (tab in listOf(0, 1, 2, 3, 4, 6, 7, 8)) {
            assertSame(
                CreativeBag.itemsFor(tab, ""),
                CreativeBag.itemsFor(tab, "")
            )
            assertTrue(
                CreativeBag.itemsFor(tab, "") ==
                    CreativeBag.catalog().filter {
                        CreativeBag.categoryOf(it) == tab
                    }
            )
        }
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 639"))
        assertTrue(gradle.contains(
            "versionName = \"6.488.0\""))
    }
}
