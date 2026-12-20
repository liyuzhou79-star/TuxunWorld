package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63860Test {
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
    fun biomeCompatNoSet() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/Survival.kt").readText().contains("Direct checks (v6.386.0)"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/Survival.kt").readText().contains("val cold = setOf"))
        assertTrue(!Survival.biomesCompatible(Survival.Biome.SNOW, Survival.Biome.RAINFOREST))
        assertTrue(!Survival.biomesCompatible(Survival.Biome.REEF, Survival.Biome.GLACIER))
        assertTrue(Survival.biomesCompatible(Survival.Biome.PLAINS, Survival.Biome.JUNGLE))
        assertTrue(Survival.biomesCompatible(Survival.Biome.SNOW, Survival.Biome.SNOW))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 629"))
        assertTrue(gradle.contains(
            "versionName = \"6.478.0\""))
    }
}
