package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs

class V61800Test {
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
    fun peerYawNormalisedOnDecode() {
        val big = LanProtocol.decode(
            "TW1 POS 2 0 10.0 40.0 10.0 1.0E30"
        ) as LanProtocol.Msg.Pos
        assertTrue(abs(big.yaw) <= PI.toFloat() + 0.001f)
        val normal = LanProtocol.decode(
            "TW1 POS 2 0 10.0 40.0 10.0 0.6"
        ) as LanProtocol.Msg.Pos
        assertEquals(0.6f, normal.yaw, 0.0001f)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 527"))
        assertTrue(gradle.contains(
            "versionName = \"6.376.0\""))
    }
}
