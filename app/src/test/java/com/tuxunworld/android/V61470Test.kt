package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61470Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(
            System.getProperty("user.dir")
        )
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    @Test
    fun fourBiomesGetOwnSpecies() {
        assertEquals(49, Animals.KIND_COUNT)
        assertEquals(
            Animals.SALT_FLAMINGO,
            Animals.kindFor(Survival.Biome.SALT_FLAT, 0.2f)
        )
        assertEquals(
            Animals.BLACKSAND_GULL,
            Animals.kindFor(Survival.Biome.BLACK_SAND, 0.2f)
        )
        assertEquals(
            Animals.OAK_BOAR,
            Animals.kindFor(Survival.Biome.OAK_FOREST, 0.2f)
        )
        assertEquals(
            Animals.CONIFER_LYNX,
            Animals.kindFor(
                Survival.Biome.CONIFER_FOREST, 0.2f
            )
        )
        // Old neighbours keep shares, tables differ.
        assertEquals(
            Animals.CRAB,
            Animals.kindFor(Survival.Biome.SALT_FLAT, 0.55f)
        )
        assertEquals(
            Animals.CRAB,
            Animals.kindFor(Survival.Biome.BLACK_SAND, 0.55f)
        )
        assertEquals(
            Animals.MAPLE_DEER,
            Animals.kindFor(Survival.Biome.OAK_FOREST, 0.5f)
        )
        assertEquals(
            Animals.FOX,
            Animals.kindFor(
                Survival.Biome.CONIFER_FOREST, 0.5f
            )
        )
    }

    @Test
    fun everySpeciesFullyWired() {
        for (kind in 0 until Animals.KIND_COUNT) {
            assertTrue(
                "loot $kind", Animals.lootFor(kind) > 0
            )
            assertTrue(
                "health $kind", Animals.healthFor(kind) > 0
            )
            assertTrue(
                "wander $kind",
                Animals.wanderSpeed(kind) > 0f
            )
            assertTrue(
                "flee $kind", Animals.fleeSpeed(kind) > 0f
            )
            assertTrue(
                "herd $kind",
                Animals.herdSize(kind, 0.5f) >= 1
            )
            val f = Animals.faceFor(kind)
            assertTrue("face $kind", f.headY in 0.1f..1.1f)
            assertTrue("hop $kind", Animals.hopVy(kind) >= 0f)
        }
        assertTrue(Animals.isFlyer(Animals.SALT_FLAMINGO))
        assertTrue(Animals.isFlyer(Animals.BLACKSAND_GULL))
        assertFalse(Animals.isFlyer(Animals.OAK_BOAR))
        assertFalse(Animals.isFlyer(Animals.CONIFER_LYNX))
        assertTrue(
            Animals.cruiseHeight(Animals.BLACKSAND_GULL) >
                Animals.cruiseHeight(Animals.SALT_FLAMINGO)
        )
        assertEquals(11, Animals.healthFor(Animals.OAK_BOAR))
        val renderer = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        for (name in listOf(
            "SALT_FLAMINGO", "BLACKSAND_GULL",
            "OAK_BOAR", "CONIFER_LYNX"
        )) {
            assertTrue(name, renderer.contains(
                "a.kind == Animals.$name"
            ))
        }
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 371"))
        assertTrue(gradle.contains(
            "versionName = \"6.220.0\""))
    }
}
