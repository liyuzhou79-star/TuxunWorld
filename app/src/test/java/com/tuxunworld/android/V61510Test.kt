package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class V61510Test {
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
    fun bothTermsBitIdentical() {
        val rnd = Random(61510)
        repeat(2000) {
            val planes = FloatArray(24) {
                rnd.nextFloat() * 2f - 1f
            }
            val minX = rnd.nextFloat() * 512f - 256f
            val minZ = rnd.nextFloat() * 512f - 256f
            val maxX = minX + 16f
            val maxZ = minZ + 16f
            val pOld = FloatArray(12)
            val nOld = FloatArray(12)
            val pNew = FloatArray(12)
            val nNew = FloatArray(12)
            Perf.frustumColumnTerms(
                planes, minX, minZ, maxX, maxZ, pOld
            )
            Perf.frustumColumnNearTerms(
                planes, minX, minZ, maxX, maxZ, nOld
            )
            Perf.frustumColumnBothTerms(
                planes, minX, minZ, maxX, maxZ,
                pNew, nNew
            )
            for (i in 0 until 12) {
                assertEquals(
                    pOld[i].toBits(), pNew[i].toBits()
                )
                assertEquals(
                    nOld[i].toBits(), nNew[i].toBits()
                )
            }
            val minY = rnd.nextFloat() * 64f
            val maxY = minY + 32f
            assertEquals(
                Perf.aabbVisible(
                    planes, minX, minY, minZ,
                    maxX, maxY, maxZ
                ),
                Perf.aabbColumnVisible(
                    planes, pNew, minY, maxY
                )
            )
        }
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(ren.contains("frustumColumnBothTerms"))
        assertTrue(!ren.contains("indices.reversed()"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 598"))
        assertTrue(gradle.contains(
            "versionName = \"6.447.0\""))
    }
}
