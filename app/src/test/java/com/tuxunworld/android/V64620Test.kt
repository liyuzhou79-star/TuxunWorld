package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64620Test {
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
    fun durabilityIntRange() {
        val itm = repoFile(
            "app/src/main/java/com/tuxunworld/android/Items.kt"
        ).readText()
        assertTrue(itm.contains("Int range parse (v6.462.0)"))
        assertTrue(!itm.contains("substring("))

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 634"))
        assertTrue(gradle.contains(
            "versionName = \"6.483.0\""))
    }
}
