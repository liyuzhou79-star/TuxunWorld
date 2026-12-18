package com.tuxunworld.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** v6.91.0 berry bush walk-through. */
class V6910Test {
    @Test
    fun bushWalkThroughRootSolid() {
        assertFalse(Blocks.isSolid(Blocks.BERRY_BUSH))
        assertTrue(Blocks.isSolid(Blocks.MANGROVE_ROOT))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
    }

    @Test
    fun version() {
        val gradle = listOf(
            File("app/build.gradle.kts"),
            File("../app/build.gradle.kts"),
            File(
                System.getProperty("user.home") +
                    "/workspace/tuxunworld-project/repo/" +
                    "app/build.gradle.kts"
            )
        ).first { it.exists() }.readText()
        assertTrue(gradle.contains("versionCode = 514"))
        assertTrue(gradle.contains("versionName = \"6.363.0\""))
    }
}
