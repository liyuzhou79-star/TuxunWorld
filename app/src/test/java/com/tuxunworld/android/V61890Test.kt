package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61890Test {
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
    fun experienceFieldCapped() {
        val meta = SaveStore.decodeMeta(
            "name=x\nexperience=" + "9".repeat(5000) + "\n"
        )
        assertEquals(64, meta.experience.length)
        val ok = SaveStore.decodeMeta(
            "name=x\nexperience=12:34\n"
        )
        assertEquals("12:34", ok.experience)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 526"))
        assertTrue(gradle.contains(
            "versionName = \"6.375.0\""))
    }
}
