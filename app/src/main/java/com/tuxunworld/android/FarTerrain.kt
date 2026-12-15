package com.tuxunworld.android

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Simplified far terrain (v1.16.0): beyond the full-detail radius a
 * chunk is one heightfield surface (8x8 quads) sampled from the
 * terrain formula, so view distance can reach 32 chunks without
 * generating or meshing thousands of full chunks. Built on a
 * background thread at low priority; the GL thread only uploads.
 * Vertex format matches chunk meshes: (x, y, z, u, v, shade),
 * indexed-ready since v1.28.0 (4 vertices per quad, drawn with
 * ChunkMesher.indexPattern, same triangles as before).
 */
object FarTerrain {
    class FarMeshData(
        val vertices: FloatArray,
        val minY: Float,
        val maxY: Float
    )

    /** Blocks per far quad edge (normal mode). */
    const val STEP = 2

    // Worker-thread scratch (v1.60.0): corner heights and
    // the UV rect were allocated per far chunk, and large
    // view distances build them in batches on the chunk
    // workers. Same reuse shape as the mesher scratch;
    // the vertex array stays per-chunk because the GL
    // thread uploads it later. Heights are fully rewritten
    // for the (cells+1)^2 prefix each build, so no stale
    // value is ever read.
    private class Scratch {
        val heights = FloatArray(
            (World.CHUNK + 1) * (World.CHUNK + 1)
        )
        val uv = FloatArray(4)
    }
    private val scratch =
        ThreadLocal.withInitial { Scratch() }

    /**
     * Build one far chunk. [step] is the quad edge in blocks:
     * 2 normally, 4 while altitude simplification is active
     * (v1.26.0), merging four quads into one and quartering
     * both faces and surface samples.
     */
    fun build(
        world: World, cx: Int, cz: Int, step: Int = STEP
    ): FarMeshData {
        val quadStep = step.coerceIn(1, World.CHUNK)
        val x0 = cx * World.CHUNK
        val z0 = cz * World.CHUNK
        val cells = World.CHUNK / quadStep
        // Corner heights, (cells+1) x (cells+1), in the
        // thread scratch (v1.60.0).
        val sc = scratch.get()!!
        val heights = sc.heights
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        // Corner cursors (v2.0.0): every corner
        // recomputed gx/gz * quadStep and the
        // gz * (cells + 1) + gx index, and read
        // seaLevel twice. Row base plus walking
        // coordinate/index cursors visit the exact
        // same corners; seaY is the exact float
        // seaLevel + 0.88f computed once.
        val seaLevel = world.seaLevel
        val seaY = seaLevel + 0.88f
        // Pattern centre once per far chunk
        // (v2.2.0): 81 corner heights and 64 cell
        // blocks each re-resolved the same region
        // centre through the memo. Resolved here
        // once; edge corners in the next region
        // fall back inside the overloads.
        val regionX = GiantPattern.regionOf(x0)
        val regionZ = GiantPattern.regionOf(z0)
        val patternCenter = if (
            world.generatorVersion >= 14 &&
            !world.isDimension
        ) {
            world.patternCenterRaw(regionX, regionZ)
        } else {
            null
        }
        val cornerStride = cells + 1
        for (gz in 0..cells) {
            var at = gz * cornerStride
            var wx = x0
            val wz = z0 + gz * quadStep
            for (gx in 0..cells) {
                // Height only (v1.28.0): surfaceEstimate also
                // resolved biome/temperature/humidity per corner
                // and the block was thrown away here.
                val h = world.terrainHeightFar(
                    wx, wz, patternCenter, regionX, regionZ
                )
                val y = if (h < seaLevel) {
                    seaY
                } else {
                    h + 1f
                }
                heights[at] = y
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                at++
                wx += quadStep
            }
        }
        val out = FloatArray(cells * cells * 4 * 6)
        var at = 0
        val uv = sc.uv
        // UV reuse (v1.41.0): neighbouring far cells usually
        // share the surface block, and uvInto ran divisions
        // per cell. Same block, same rect, value for value.
        var lastBlock = Int.MIN_VALUE
        // Row bases and edge float once (v1.99.0):
        // every cell recomputed the corner-row
        // multiplies, the centre multiplies and
        // quadStep.toFloat; the centre now walks
        // the row and the corner rows are bases.
        // Same cells, same vertices.
        val s = quadStep.toFloat()
        val rowStride = cells + 1
        // UV rect in locals (v2.1.0): the vertex
        // writes read uv[0..3] eight times a cell;
        // the four values only change with the
        // surface block, so they ride in locals
        // refreshed exactly when uvInto runs.
        var uv0 = 0f
        var uv1 = 0f
        var uv2 = 0f
        var uv3 = 0f
        for (gz in 0 until cells) {
            // Corner cursors (v2.1.0): the four
            // corner reads recomputed row0 + gx /
            // row1 + gx per cell; two walking
            // indices visit the same slots.
            var i0 = gz * rowStride
            var i1 = i0 + rowStride
            var cx = x0 + quadStep / 2
            val cz = z0 + gz * quadStep + quadStep / 2
            // Vertex x walks the row, z is the row's
            // (v2.0.0): px/pz were a multiply plus
            // toFloat per cell; the walked values are
            // small integers in float, exact. The
            // far edges px + s / pz + s were each
            // added twice a cell (v2.1.0): pz1 once
            // a row, px1 once a cell.
            var px = 0f
            val pz = (gz * quadStep).toFloat()
            val pz1 = pz + s
            for (gx in 0 until cells) {
                // Block only (v1.31.0): the estimate's height
                // half and its IntArray were thrown away, and
                // the vertex array below was allocated per cell.
                // One pattern verdict (v1.93.0): the
                // old height+block pair judged the
                // carved band twice per cell.
                // Cell centre trusted in-region
                // (v2.3.0): no per-cell regionOf
                // pair, no Int.toInt() no-op.
                val block = world.farSurfaceBlockCell(
                    cx, cz, patternCenter
                )
                if (block != lastBlock) {
                    lastBlock = block
                    Textures.uvInto(Textures.tileFor(block, 2), uv)
                    uv0 = uv[0]; uv1 = uv[1]
                    uv2 = uv[2]; uv3 = uv[3]
                }
                val y00 = heights[i0]
                val y10 = heights[i0 + 1]
                val y01 = heights[i1]
                val y11 = heights[i1 + 1]
                i0++
                i1++
                // Slope shading keeps ridges readable at distance.
                // No coerce (v1.99.0): slope is a sum
                // of absolutes, so shade already lies
                // in [0.62, 1] and the old coerceIn
                // (0.55, 1) never fired; NaN passed
                // through it unchanged too.
                val slope = max(
                    abs(y10 - y00), abs(y01 - y00)
                ) + max(abs(y11 - y10), abs(y11 - y01))
                val shade = 1f - min(0.38f, slope * 0.035f)
                // Chunk-local vertices (v1.81.0): 0..16,
                // renderer restores the chunk origin via
                // the uOrigin uniform (see ChunkMesher).
                // Indexed quad A,B,C,D (v1.28.0): pattern
                // 0,1,2,0,2,3 gives the same two triangles,
                // counter-clockwise seen from above.
                val px1 = px + s
                out[at++] = px; out[at++] = y00; out[at++] = pz
                out[at++] = uv0; out[at++] = uv3; out[at++] = shade
                out[at++] = px; out[at++] = y01; out[at++] = pz1
                out[at++] = uv0; out[at++] = uv1; out[at++] = shade
                out[at++] = px1; out[at++] = y11; out[at++] = pz1
                out[at++] = uv2; out[at++] = uv1; out[at++] = shade
                out[at++] = px1; out[at++] = y10; out[at++] = pz
                out[at++] = uv2; out[at++] = uv3; out[at++] = shade
                cx += quadStep
                px += s
            }
        }
        return FarMeshData(out, minY, maxY)
    }
}
