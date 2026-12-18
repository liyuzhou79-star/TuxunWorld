package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62840Test {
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
    fun rainSampleScanHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/SoundFx.kt"
        ).readText()
        assertTrue(src.contains("Rain sample scan hoist (v6.284.0)"))
        assertTrue(src.contains("while (++i < sampleCount)"))
        assertTrue(!src.contains("samples.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 514"))
        assertTrue(gradle.contains(
            "versionName = \"6.363.0\""))
    }
}
