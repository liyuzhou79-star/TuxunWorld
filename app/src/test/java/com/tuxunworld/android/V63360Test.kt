package com.tuxunworld.android

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V63360Test {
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
    fun groundCoverHoldBoundsDirect() {
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/Renderer.kt"
        ).readText()
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("b >= MUSHROOM_RED && b <= REED"))
        assertTrue(!repoFile("app/src/main/java/com/tuxunworld/android/World.kt").readText().contains("b in MUSHROOM_RED"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/PanelLogic.kt").readText().contains("heldRole < 3 || heldRole > 6"))
        assertTrue(repoFile("app/src/main/java/com/tuxunworld/android/TemplateLibrary.kt").readText().contains("b >= Blocks.MODEL_FIRST"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionCode = 578"))
        assertTrue(gradle.contains(
            "versionName = \"6.427.0\""))
    }
}
