package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62660Test {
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
    fun packedGroupScanHoist() {
        val src = repoFile(
            "app/src/main/java/com/tuxunworld/android/ChunkMesher.kt"
        ).readText()
        assertTrue(src.contains("Packed group scan hoist (v6.266.0)"))
        assertTrue(src.contains("while (++g < groupCount)"))
        assertTrue(!src.contains("groupFaces.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 623"))
        assertTrue(gradle.contains(
            "versionName = \"6.472.0\""))
    }
}
