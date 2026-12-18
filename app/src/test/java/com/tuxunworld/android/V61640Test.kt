package com.tuxunworld.android

import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61640Test {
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
    fun faceTableCachedPerKind() {
        for (kind in 0 until Animals.KIND_COUNT) {
            assertSame(
                Animals.faceFor(kind),
                Animals.faceFor(kind)
            )
        }
        // Known values unchanged (v4.4.0 table).
        val sheep = Animals.faceFor(Animals.SHEEP)
        assertTrue(sheep.headY == 0.72f)
        assertTrue(sheep.headZ == 0.70f)
        assertTrue(sheep.muzzle == 0.06f)
        // Out-of-range kinds keep the default face.
        val dflt = Animals.faceFor(9999)
        assertTrue(dflt.headY == 0.52f)
        assertTrue(dflt.headZ == 0.52f)
        assertTrue(dflt.headHalfW == 0.20f)
        val neg = Animals.faceFor(-1)
        assertTrue(neg.headY == 0.52f)
        val weather = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Weather.kt"
        ).readText()
        assertTrue(weather.contains("FACE_CACHE"))
        assertTrue(weather.contains("buildFace"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 529"))
        assertTrue(gradle.contains(
            "versionName = \"6.378.0\""))
    }
}
