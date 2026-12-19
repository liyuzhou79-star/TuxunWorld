package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63660Test {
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
    fun roleCounts() {
        val hud = repoFile(
            "app/src/main/java/com/tuxunworld/android/HudView.kt"
        ).readText()
        assertTrue(hud.contains("roleCounts[role.ordinal] > 0"))
        assertFalse(hud.contains("roles.values.contains"))
        val tr = PointerTracker()
        tr.assign(1, TouchRole.JUMP)
        tr.assign(2, TouchRole.JUMP)
        tr.assign(1, TouchRole.JUMP)
        assertTrue(tr.hasRole(TouchRole.JUMP))
        tr.release(1)
        assertTrue(tr.hasRole(TouchRole.JUMP))
        tr.assign(2, TouchRole.DIG)
        assertFalse(tr.hasRole(TouchRole.JUMP))
        assertTrue(tr.hasRole(TouchRole.DIG))
        tr.clear()
        assertFalse(tr.hasRole(TouchRole.DIG))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 574"))
        assertTrue(gradle.contains(
            "versionName = \"6.423.0\""))
    }
}
