package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61620Test {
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
    fun mansionMaskDecodeBounds() {
        // Negative mask is corrupt (legal masks
        // are never negative): the entry drops
        // instead of reading as everyone killed.
        assertTrue(MansionState.decode(
            "100,200:-1").isEmpty())
        // Bits outside the legal set are stripped.
        val wide = MansionState.decode(
            "100,200:" + (0x30FFF or (1 shl 20) or
                (1 shl 30))
        )
        assertEquals(
            0x30FFF, wide[MansionState.key(100, 200)]
        )
        // Mask with only illegal bits drops out.
        assertTrue(MansionState.decode(
            "100,200:" + (1 shl 20)).isEmpty())
        assertTrue(MansionState.decode(
            "100,200:0").isEmpty())
        // Out-of-world coordinates drop, legal
        // entries beside them survive.
        val mixed = MansionState.decode(
            "99999999,0:1;100,200:5;-20000001,0:1"
        )
        assertEquals(1, mixed.size)
        assertEquals(5, mixed[MansionState.key(100, 200)])
        // Legal round trip is bit-identical,
        // including tower bits 16/17 and far
        // coordinates at the bound.
        val legal = linkedMapOf(
            MansionState.key(-20000000, 20000000) to
                (0x801 or (3 shl 16)),
            MansionState.key(640, -640) to 0xFFF
        )
        assertEquals(
            legal, MansionState.decode(
                MansionState.encode(legal))
        )
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 422"))
        assertTrue(gradle.contains(
            "versionName = \"6.271.0\""))
    }
}
