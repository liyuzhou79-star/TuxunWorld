package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61530Test {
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
    fun editCoordsBounded() {
        // In-span edits decode unchanged, edges included.
        assertNotNull(LanProtocol.decode(
            "TW1 EDIT 0 20000000 1023 -20000000 7"))
        assertNotNull(LanProtocol.decode(
            "TW1 EDIT 0 -20000000 0 20000000 7"))
        val ok = LanProtocol.decode(
            "TW1 EDIT 1 -9999999 512 9999999 7")
            as LanProtocol.Msg.Edit
        assertEquals(-9999999, ok.x)
        assertEquals(512, ok.y)
        assertEquals(9999999, ok.z)
        // Out-of-span drops the line whole.
        assertNull(LanProtocol.decode(
            "TW1 EDIT 0 20000001 10 0 7"))
        assertNull(LanProtocol.decode(
            "TW1 EDIT 0 0 10 -20000001 7"))
        assertNull(LanProtocol.decode(
            "TW1 EDIT 0 2000000000 10 0 7"))
        assertNull(LanProtocol.decode(
            "TW1 EDIT 0 0 1024 0 7"))
        assertNull(LanProtocol.decode(
            "TW1 EDIT 0 0 -1 0 7"))
    }

    @Test
    fun posAndWorldCoordsClamped() {
        val pos = LanProtocol.decode(
            "TW1 POS 3 0 1e30 1e30 -1e30 0.5")
            as LanProtocol.Msg.Pos
        assertEquals(2e7f, pos.x)
        assertEquals(4096f, pos.y)
        assertEquals(-2e7f, pos.z)
        val near = LanProtocol.decode(
            "TW1 POS 3 0 100.5 70 -200.25 0.5")
            as LanProtocol.Msg.Pos
        assertEquals(100.5f, near.x)
        assertEquals(70f, near.y)
        assertEquals(-200.25f, near.z)
        val world = LanProtocol.decode(
            "TW1 WORLD 42 45 0 0 1e30 -5 -1e30 - -")
            as LanProtocol.Msg.WorldMsg
        assertEquals(2e7f, world.px)
        assertEquals(0f, world.py)
        assertEquals(-2e7f, world.pz)
        val lan = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Lan.kt"
        ).readText()
        assertTrue(lan.contains("edit coords"))
        assertTrue(lan.contains("clampedCoord"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 323"))
        assertTrue(gradle.contains(
            "versionName = \"6.172.0\""))
    }
}
