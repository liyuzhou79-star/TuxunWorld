package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64820Test {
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
    fun lanFloatRange() {
        val lan = repoFile(
            "app/src/main/java/com/tuxunworld/android/Lan.kt"
        ).readText()
        assertTrue(lan.contains("Float range parse (v6.482.0)"))
        assertTrue(!lan.contains("toFloatOrNull"))
        assertTrue(!lan.contains("toDoubleOrNull"))
        val pos = LanProtocol.decode(
            "TW1 POS 3 0 1.5 64 -2.5 0.5 10.25 -20.5")
            as LanProtocol.Msg.Pos
        assertTrue(pos.x == 1.5f && pos.y == 64f)
        assertTrue(pos.z == -2.5f && pos.xD == 10.25)
        assertTrue(LanProtocol.decode(
            "TW1 POS 3 0 abc 64 0 0") == null)
        assertTrue(LanProtocol.decode(
            "TW1 POS 3 0 NaN 64 0 0") == null)
        val world = LanProtocol.decode(
            "TW1 WORLD 42 2 0 0 1 64 2 - - 1.5 20 3.5 4.5 0.5 2.0 3 18 0")
            as LanProtocol.Msg.WorldMsg
        assertTrue(world.seed == 42L && world.pxD == 3.5)
        assertTrue(world.abstractProb == 0.5f)

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 635"))
        assertTrue(gradle.contains(
            "versionName = \"6.484.0\""))
    }
}
