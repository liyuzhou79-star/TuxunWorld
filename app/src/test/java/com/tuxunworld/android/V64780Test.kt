package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64780Test {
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
    fun metaRangeScan() {
        val sav = repoFile(
            "app/src/main/java/com/tuxunworld/android/SaveStore.kt"
        ).readText()
        assertTrue(sav.contains("Range scan (v6.478.0)"))
        val meta = SaveStore.decodeMeta(
            "name=测试\\n seed = 42 \\r\\npx=1.5\\nbadline\\n=orphan\\nseed=43\\n")
        assertTrue(meta.seed == 43L)
        assertTrue(meta.px == 1.5f)
        assertTrue(meta.name == "测试")

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 629"))
        assertTrue(gradle.contains(
            "versionName = \"6.478.0\""))
    }
}
