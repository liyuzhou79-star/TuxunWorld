package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62440Test {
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
    fun segmentTableHoist() {
        val mesher = repoFile(
            "app/src/main/java/com/tuxunworld/android/ChunkMesher.kt"
        ).readText()
        assertTrue(mesher.contains("Segment table hoist (v6.244.0)"))
        assertTrue(mesher.contains("while (bi < bandCount)"))
        assertTrue(mesher.contains("while (g < groupCount)"))
        assertTrue(!mesher.contains("bands.indices"))
        assertTrue(!mesher.contains("plan.groups.indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 534"))
        assertTrue(gradle.contains(
            "versionName = \"6.383.0\""))
    }
}
