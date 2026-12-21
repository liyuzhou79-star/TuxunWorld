package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64980Test {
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
    fun lanDecodeTrimBounds() {
        val lan = repoFile(
            "app/src/main/java/com/tuxunworld/android/Lan.kt"
        ).readText()
        assertTrue(lan.contains("Trim bounds (v6.498.0)"))
        assertTrue(!lan.contains("line.trim()"))
        assertTrue(LanProtocol.decode("  TW1 PING  ") is LanProtocol.Msg.Ping)
        val hello = LanProtocol.decode(" TW1 HELLO bob ")
        assertTrue(hello is LanProtocol.Msg.Hello && hello.name == "bob")
        assertTrue(LanProtocol.decode("XX TW1 PING") == null)
        assertTrue(LanProtocol.decode("   ") == null)
        val chat = LanProtocol.decode("TW1 CHAT 0 hi there ")
        assertTrue(chat is LanProtocol.Msg.Chat && chat.text == "hi there")

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 662"))
        assertTrue(gradle.contains(
            "versionName = \"6.511.0\""))
    }
}
