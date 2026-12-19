package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V61550Test {
    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            val f = File(dir, path)
            if (f.exists()) return f
            dir = dir.parentFile
        }
        return File(path)
    }

    // Pre-v6.155 algorithm, kept as the oracle.
    private fun oldDesired(
        neighborDy: IntArray, currentShape: Int,
        facingAxis: Int
    ): Int {
        fun slopeShape(dir: Int) = when (dir) {
            2 -> 6; 1 -> 7; 0 -> 8; else -> 9
        }
        fun curveShape(a: Int, b: Int): Int =
            when (setOf(a, b)) {
                setOf(2, 1) -> 2
                setOf(1, 0) -> 3
                setOf(0, 3) -> 4
                else -> 5
            }
        val present = (0..3).filter {
            neighborDy[it] != Int.MIN_VALUE
        }
        for (d in 0..3) {
            if (neighborDy[d] != 1) continue
            val perp = listOf((d + 1) % 4, (d + 3) % 4)
            if (perp.any {
                    neighborDy[it] != Int.MIN_VALUE
                }) continue
            val opp = neighborDy[(d + 2) % 4]
            if (opp == Int.MIN_VALUE || opp <= 0) {
                return slopeShape(d)
            }
        }
        if (currentShape in 6..9) {
            val high = when (currentShape) {
                6 -> 2; 7 -> 1; 8 -> 0; else -> 3
            }
            if (neighborDy[high] == 1) return currentShape
        }
        if (currentShape in 2..5) {
            val c = when (currentShape) {
                2 -> intArrayOf(2, 1)
                3 -> intArrayOf(1, 0)
                4 -> intArrayOf(0, 3)
                else -> intArrayOf(3, 2)
            }
            if (neighborDy[c[0]] != Int.MIN_VALUE &&
                neighborDy[c[1]] != Int.MIN_VALUE
            ) return currentShape
        }
        return when (present.size) {
            0 -> if (facingAxis == 1) 1 else 0
            1 -> {
                val d = present[0]
                if (neighborDy[d] == 1) slopeShape(d)
                else if (d == 0 || d == 2) 0 else 1
            }
            2 -> {
                val a = present[0]; val b = present[1]
                if ((a + 2) % 4 == b) {
                    if (a == 0 || a == 2) 0 else 1
                } else curveShape(a, b)
            }
            else -> {
                val ns = neighborDy[0] != Int.MIN_VALUE &&
                    neighborDy[2] != Int.MIN_VALUE
                val ew = neighborDy[1] != Int.MIN_VALUE &&
                    neighborDy[3] != Int.MIN_VALUE
                when {
                    ns && ew ->
                        if (facingAxis == 1) 1 else 0
                    ns -> 0
                    else -> 1
                }
            }
        }
    }

    @Test
    fun desiredShapeExhaustiveEquivalence() {
        val values = intArrayOf(
            Int.MIN_VALUE, -1, 0, 1
        )
        var checked = 0
        for (a in values) for (b in values)
            for (c in values) for (d in values) {
                val dy = intArrayOf(a, b, c, d)
                for (shape in -1..9) for (axis in 0..1) {
                    assertEquals(
                        oldDesired(dy, shape, axis),
                        Rail.desiredShape(dy, shape, axis)
                    )
                    checked++
                }
            }
        assertEquals(256 * 11 * 2, checked)
        for (shape in 0..9) for (dir in 0..3) {
            assertEquals(
                Rail.connections(shape).contains(dir),
                Rail.connectsTo(shape, dir)
            )
        }
        val rail = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Rail.kt"
        ).readText()
        assertTrue(!rail.contains("(0..3).filter"))
        val ren = repoFile(
            "app/src/main/java/com/tuxunworld/android/" +
                "Renderer.kt"
        ).readText()
        assertTrue(ren.contains("railDyScratch"))
        assertTrue(!ren.contains(
            "for (dy in intArrayOf(0, 1, -1))"))
        assertTrue(TemplateIsolation.TABLE.size >= 70)
        val gradle = repoFile("app/build.gradle.kts")
            .readText()
        assertTrue(gradle.contains("versionCode = 576"))
        assertTrue(gradle.contains(
            "versionName = \"6.425.0\""))
    }
}
