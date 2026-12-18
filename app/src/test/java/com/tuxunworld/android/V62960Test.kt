package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V62960Test {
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
    fun faunaVillagerBoundsHoist() {
        val w = repoFile(
            "app/src/main/java/com/tuxunworld/android/Weather.kt"
        ).readText()
        val v = repoFile(
            "app/src/main/java/com/tuxunworld/android/Villager.kt"
        ).readText()
        assertTrue(w.contains("Fauna bounds hoist (v6.296.0)"))
        assertTrue(v.contains("Villager bounds hoist (v6.296.0)"))
        assertTrue(w.contains("kind < HOP_VY.size"))
        assertTrue(v.contains("profession < TRADE_TABLES.size"))
        assertTrue(!w.contains(".indices"))
        assertTrue(!v.contains(".indices"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 535"))
        assertTrue(gradle.contains(
            "versionName = \"6.384.0\""))
    }
}
