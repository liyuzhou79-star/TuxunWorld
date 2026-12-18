package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63040Test {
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
    fun rangeBoundsHoist() {
        val snd = repoFile(
            "app/src/main/java/com/tuxunworld/android/SoundFx.kt"
        ).readText()
        assertTrue(snd.contains("Range bounds hoist (v6.304.0)"))
        assertTrue(snd.contains("block <= Blocks.MAX_ID"))
        assertTrue(!snd.contains("block in 0..Blocks.MAX_ID"))
        val panel = repoFile(
            "app/src/main/java/com/tuxunworld/android/PanelLogic.kt"
        ).readText()
        assertTrue(panel.contains("cx > 1000000"))
        assertTrue(!panel.contains("!in -1000000..1000000"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 509"))
        assertTrue(gradle.contains(
            "versionName = \"6.358.0\""))
    }
}
