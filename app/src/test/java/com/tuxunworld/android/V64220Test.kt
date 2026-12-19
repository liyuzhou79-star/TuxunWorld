package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64220Test {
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
    fun lanChatBuild() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Lan.kt").readText().contains("Manual build (v6.422.0)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Lan.kt").readText().contains("drop(3)." + "joinToString"))
        assertTrue((LanProtocol.decode("TW1 CHAT 7 hello wide world") as LanProtocol.Msg.Chat).text == "hello wide world")
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 584"))
        assertTrue(gradle.contains(
            "versionName = \"6.433.0\""))
    }
}
