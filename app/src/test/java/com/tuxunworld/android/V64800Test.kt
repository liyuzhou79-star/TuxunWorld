package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64800Test {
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
    fun layoutSeedRange() {
        val pan = repoFile(
            "app/src/main/java/com/tuxunworld/android/PanelLogic.kt"
        ).readText()
        assertTrue(pan.contains("Float range parse (v6.480.0)"))
        assertTrue(!pan.contains("toFloatOrNull"))
        assertTrue(!pan.contains("toLongOrNull"))
        val lay = HudLayout.decodeLayout("10,-20.5,NaN,1e30,abc")
        assertTrue(lay[0] == 10f && lay[1] == -20.5f)
        assertTrue(lay[2] == 0f && lay[3] == 1000f && lay[4] == 0f)
        assertTrue(SeedParse.parse(" -99 ") { 7L } == -99L)
        assertTrue(SeedParse.parse("  ") { 7L } == 7L)
        assertTrue(SeedParse.parse(null) { 7L } == 7L)
        assertTrue(SeedParse.parse(" hello ") { 7L } == SeedParse.hashText("hello"))

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 653"))
        assertTrue(gradle.contains(
            "versionName = \"6.502.0\""))
    }
}
