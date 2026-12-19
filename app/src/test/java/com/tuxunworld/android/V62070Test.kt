package com.tuxunworld.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62070Test {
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
    fun decodeBytesPreCapped() {
        val data = byteArrayOf(1, 2, 3, 4, 5)
        assertArrayEquals(
            data,
            LanProtocol.decodeBytes(
                LanProtocol.encodeBytes(data)
            )
        )
        assertNull(
            LanProtocol.decodeBytes(
                "A".repeat(
                    LanProtocol.MAX_WORLD_BYTES / 3 * 4 + 8
                )
            )
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 558"))
        assertTrue(gradle.contains(
            "versionName = \"6.407.0\""))
    }
}
