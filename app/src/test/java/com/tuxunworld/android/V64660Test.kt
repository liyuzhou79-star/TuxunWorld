package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V64660Test {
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
    fun villagerIntRange() {
        val vil = repoFile(
            "app/src/main/java/com/tuxunworld/android/Villager.kt"
        ).readText()
        assertTrue(vil.contains("Int range parse (v6.466.0)"))
        assertTrue(!vil.contains("substring("))

        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 646"))
        assertTrue(gradle.contains(
            "versionName = \"6.495.0\""))
    }
}
