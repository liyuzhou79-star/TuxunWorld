package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64400Test {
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
    fun cartScalarSegments() {
        val rail = repoFile(
            "app/src/main/java/com/tuxunworld/android/Rail.kt"
        ).readText()
        assertTrue(rail.contains("Scalar segments (v6.440.0)"))
        assertTrue(!rail.contains("split(\";\")"))
        assertTrue(!rail.contains("split(\",\")"))
        val carts = Rail.decodeCarts(
            "0,1.5,64.0,-2.5,0.1,-0.2;bad;1,3,65,4,0,0;0,1,2,3,4,5,6"
        )
        assertTrue(carts.size == 2)
        assertTrue(carts[0].dimension == 0 && carts[1].dimension == 1)
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 633"))
        assertTrue(gradle.contains(
            "versionName = \"6.482.0\""))
    }
}
