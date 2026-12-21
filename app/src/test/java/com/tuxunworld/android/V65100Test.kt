package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V65100Test {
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
    fun snapshotIsolatedFromLaterEdits() {
        val col = generateEarthBandColumn(
            { _, _ -> 100 }, { _, _, _ -> Blocks.GRASS })
        val snap = col.snapshot()
        assertEquals(Blocks.GRASS, snap.getLocal(0, 100, 0))
        col.setLocal(0, 100, 0, Blocks.STONE)
        col.setLocal(1, 500, 1, Blocks.STONE)
        // Snapshot unchanged by later edits.
        assertEquals(Blocks.GRASS, snap.getLocal(0, 100, 0))
        assertEquals(Blocks.AIR, snap.getLocal(1, 500, 1))
        assertEquals(100, snap.columnTopY(0, 0))
    }

    @Test
    fun serializeRoundTripEverestAndTrench() {
        for (hi in listOf(8849, -10935, 91)) {
            val col = generateEarthBandColumn(
                { _, _ -> hi },
                { _, _, _ -> Blocks.GRASS })
            val snap = col.snapshot()
            val bytes = EarthBandMesh.serialize(snap)
            // Uniform sections keep bytes bounded:
            // a 20 km column serialises in KB, not MB.
            assertTrue(
                "hi=$hi bytes=${bytes.size}",
                bytes.size < 64_000)
            val back = EarthBandMesh.deserialize(bytes)
            assertNotNull(back)
            back!!
            assertEquals(
                snap.sections.size, back.sections.size)
            for (y in listOf(
                Earth1to1.MIN_Y, hi - 1, hi, hi + 1, 0
            )) {
                if (y in Earth1to1.MIN_Y..Earth1to1.MAX_Y) {
                    assertEquals(
                        "hi=$hi y=$y",
                        snap.getLocal(3, y, 4),
                        back.getLocal(3, y, 4))
                }
            }
            assertEquals(
                snap.columnTopY(3, 4),
                back.columnTopY(3, 4))
        }
        // Bad data rejected whole.
        assertNull(EarthBandMesh.deserialize(
            byteArrayOf(1, 2, 3)))
        val good = EarthBandMesh.serialize(
            generateEarthBandColumn(
                { _, _ -> 50 },
                { _, _, _ -> Blocks.GRASS }).snapshot())
        assertNull(EarthBandMesh.deserialize(
            good.copyOf(good.size - 3)))
        assertNull(EarthBandMesh.deserialize(
            good + byteArrayOf(0)))
    }

    @Test
    fun exposedFacesWindowedAndCapped() {
        // Single block: 6 faces.
        val single = BandedChunkColumn()
        single.setLocal(8, 100, 8, Blocks.STONE)
        val faces = EarthBandMesh.exposedFaces(
            single.snapshot(), 0, 200, 1000)
        assertEquals(6, faces.size)
        assertEquals(
            setOf(0, 1, 2, 3, 4, 5),
            faces.map { it.dir }.toSet())
        // Solid 16x16x16 section: only outer shell.
        val solid = BandedChunkColumn()
        solid.setUniformSection(0, Blocks.STONE)
        val shell = EarthBandMesh.exposedFaces(
            solid.snapshot(), 0, 15, 100_000)
        assertEquals(6 * 16 * 16, shell.size)
        // Window excludes the section: no faces.
        assertTrue(EarthBandMesh.exposedFaces(
            solid.snapshot(), 100, 200, 1000).isEmpty())
        // Cap honoured on an Everest column window.
        val everest = generateEarthBandColumn(
            { _, _ -> 8849 },
            { _, _, _ -> Blocks.STONE }).snapshot()
        val capped = EarthBandMesh.exposedFaces(
            everest, 8800, 8849, 500)
        assertTrue(capped.size in 500..506)
        // Surface top faces exist at 8849.
        val top = EarthBandMesh.exposedFaces(
            everest, 8849, 8849, 100_000)
        assertTrue(top.any {
            it.dir == EarthBandMesh.DIR_PY &&
                it.y == 8849
        })
    }

    @Test
    fun isolationAndVersionPin() {
        val world = repoFile(
            "app/src/main/java/com/tuxunworld/" +
                "android/World.kt").readText()
        assertTrue(!world.contains("EarthBandMesh"))
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 662"))
        assertTrue(
            gradle.contains("versionName = \"6.511.0\""))
    }
}
