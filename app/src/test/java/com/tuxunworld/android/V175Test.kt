package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.75.0: deep underground by exaggerated-slider band
 * (128/160/208/256/312, default 0.3 -> 128), new saves
 * only; old saves keep depth 15 and exact terrain. Strata
 * (cavern / stalactite / deep ore / lava) scale with the
 * depth, the slider "?" guide reads the same constants,
 * and the world is 1024 tall so mountains keep their
 * height above a 312-deep underground.
 */
class V175Test {

    @Test
    fun depthMappingBands() {
        assertEquals(128, TerrainScale.depthFor(false, 10f))
        assertEquals(128, TerrainScale.depthFor(true, 0.1f))
        assertEquals(128, TerrainScale.depthFor(true, 0.3f))
        assertEquals(160, TerrainScale.depthFor(true, 0.31f))
        assertEquals(160, TerrainScale.depthFor(true, 1f))
        assertEquals(208, TerrainScale.depthFor(true, 1.01f))
        assertEquals(208, TerrainScale.depthFor(true, 3f))
        assertEquals(256, TerrainScale.depthFor(true, 3.01f))
        assertEquals(256, TerrainScale.depthFor(true, 6f))
        assertEquals(312, TerrainScale.depthFor(true, 6.01f))
        assertEquals(312, TerrainScale.depthFor(true, 10f))
        assertEquals(15, TerrainScale.clampDepth(15))
        assertEquals(15, TerrainScale.clampDepth(-4))
        assertEquals(208, TerrainScale.clampDepth(200))
        assertEquals(312, TerrainScale.clampDepth(9999))
    }

    @Test
    fun legacyWorldsKeepSeaAndTerrain() {
        val legacy = World(
            42L, generatorVersion = 11, exaggerated = true,
            exaggeratedLevel = 10f,
            undergroundDepth = 312
        )
        assertEquals(15, legacy.seaLevel)
        assertEquals(0, legacy.yOffset)
        val dim = World(
            42L, generatorVersion = 12, dimension = 1,
            undergroundDepth = 312
        )
        assertEquals(15, dim.seaLevel)
        assertEquals(1024, World.HEIGHT)
    }

    @Test
    fun surfaceShiftedExactly() {
        // v12 surface column = v11 column shifted by the
        // offset, cell for cell above the deep strata.
        val seed = 20261214L
        val old = World(
            seed, generatorVersion = 11, exaggerated = true,
            exaggeratedLevel = 0.3f
        )
        val deep = World(
            seed, generatorVersion = 12, exaggerated = true,
            exaggeratedLevel = 0.3f, undergroundDepth = 128
        )
        assertEquals(128, deep.seaLevel)
        assertEquals(113, deep.yOffset)
        for ((cx, cz) in listOf(0 to 0, 3 to -2, -5 to 4)) {
            val a = old.generateChunkData(cx, cz)
            val b = deep.generateChunkData(cx, cz)
            for (lz in 0 until 16) for (lx in 0 until 16) {
                for (y in 1..220) {
                    val expected = a.getLocal(lx, y, lz)
                    val actual = b.getLocal(
                        lx, y + deep.yOffset, lz
                    )
                    if (y == 1 && expected == Blocks.BEDROCK) {
                        // Legacy bedrock row becomes stone.
                        continue
                    }
                    assertEquals(
                        "chunk $cx,$cz cell $lx,$y,$lz",
                        expected, actual
                    )
                }
            }
        }
        // Heights and spawn shift by the same offset.
        assertEquals(
            old.terrainHeight(100, -50) + 113,
            deep.terrainHeight(100, -50)
        )
        assertEquals(
            old.spawnBlock()[1] + 113, deep.spawnBlock()[1]
        )
        assertEquals(old.biomeAt(100, -50), deep.biomeAt(100, -50))
    }

    @Test
    fun everyDepthDiggableToBottomWithLayers() {
        for (depth in TerrainScale.DEPTHS) {
            val w = World(
                777001L, generatorVersion = 12,
                exaggerated = true,
                exaggeratedLevel = when (depth) {
                    128 -> 0.3f; 160 -> 1f; 208 -> 3f
                    256 -> 6f; else -> 10f
                },
                undergroundDepth = depth
            )
            assertEquals(depth, w.seaLevel)
            // Sample a 3x3 chunk area away from spawn.
            val counts = HashMap<Int, Int>()
            val layerSolid = IntArray(4)
            val layerCells = IntArray(4)
            val layerAir = IntArray(4)
            var bedrockFloor = 0
            var patchy = 0
            var columns = 0
            for (cz in 8..10) for (cx in 8..10) {
                val data = w.generateChunkData(cx, cz)
                for (lz in 0 until 16) for (lx in 0 until 16) {
                    columns++
                    if (data.getLocal(lx, 0, lz) ==
                        Blocks.BEDROCK
                    ) {
                        bedrockFloor++
                    }
                    if (data.getLocal(lx, 1, lz) ==
                        Blocks.BEDROCK
                    ) {
                        patchy++
                    }
                    for (y in 1 until depth) {
                        val b = data.getLocal(lx, y, lz)
                        counts[b] = (counts[b] ?: 0) + 1
                        val layer = Underground.layerIndex(
                            depth, y
                        )
                        layerCells[layer]++
                        if (b == Blocks.AIR) {
                            layerAir[layer]++
                        } else if (Blocks.isSolid(b)) {
                            layerSolid[layer]++
                        }
                    }
                }
            }
            // Bedrock floor complete, patchy layer diggable
            // around (never sealed, never absent).
            assertEquals(columns, bedrockFloor)
            val patchyFrac = patchy.toFloat() / columns
            assertTrue(
                "depth $depth patchy $patchyFrac",
                patchyFrac in 0.15f..0.55f
            )
            // Every layer mostly solid rock with real caves.
            for (layer in 0..3) {
                val solidFrac = layerSolid[layer].toFloat() /
                    layerCells[layer]
                assertTrue(
                    "depth $depth layer $layer solid $solidFrac",
                    solidFrac in 0.55f..0.999f
                )
            }
            assertTrue(
                "depth $depth cavern air ${layerAir[2]}",
                layerAir[2] > 0
            )
            assertTrue(
                "depth $depth deep air ${layerAir[1]}",
                layerAir[1] > 0
            )
            // Ores, stalactites and lava all present.
            for (ore in listOf(
                Blocks.COAL, Blocks.IRON_ORE, Blocks.GOLD,
                Blocks.CRYSTAL, Blocks.EMBER_ORE,
                Blocks.STALACTITE, Blocks.LAVA,
                Blocks.BASALT, Blocks.EMBER_ROCK
            )) {
                assertTrue(
                    "depth $depth block $ore count " +
                        (counts[ore] ?: 0),
                    (counts[ore] ?: 0) > 0
                )
            }
            // Generation budget shape: allocated sections
            // stay proportional to depth + surface, never
            // the whole 1024 column.
            val sections = w.generateChunkData(8, 8)
                .sectionCount()
            assertTrue(
                "depth $depth sections $sections",
                sections <= (depth + 220) / 16 + 2
            )
        }
    }

    @Test
    fun layerBoundsScaleWithDepth() {
        for (depth in TerrainScale.DEPTHS) {
            val layers = Underground.layers(depth)
            assertEquals(4, layers.size)
            assertEquals(1, layers[0].fromY)
            assertEquals(depth, layers[3].toY)
            for (i in 1..3) {
                assertEquals(
                    layers[i - 1].toY + 1, layers[i].fromY
                )
            }
            assertTrue(layers[0].lava)
            assertTrue(layers[1].stalactite)
            assertTrue(layers[2].stalactite)
            // Deep layers richer in crystal than shallow.
            assertTrue(
                layers[1].crystal > layers[3].crystal
            )
            assertTrue(layers[3].coal > layers[1].coal)
        }
        assertEquals(8, Underground.lavaTop(128))
        assertEquals(19, Underground.lavaTop(312))
    }

    @Test
    fun saveDepthRoundTripAndLegacyCompat() {
        val meta = SaveMeta(
            generatorVersion = 12, undergroundDepth = 256
        )
        val decoded = SaveStore.decodeMeta(
            SaveStore.encodeMeta(meta)
        )
        assertEquals(12, decoded.generatorVersion)
        assertEquals(256, decoded.undergroundDepth)
        // Old meta without the field: legacy depth, and a
        // pre-v12 generator never gains depth from a stray
        // field.
        val old = SaveStore.decodeMeta(
            "name=old\ngeneratorVersion=11\n"
        )
        assertEquals(15, old.undergroundDepth)
        val stray = SaveStore.decodeMeta(
            "generatorVersion=11\nundergroundDepth=312\n"
        )
        assertEquals(15, stray.undergroundDepth)
        val corrupt = SaveStore.decodeMeta(
            "generatorVersion=12\nundergroundDepth=abc\n"
        )
        assertEquals(15, corrupt.undergroundDepth)
    }

    @Test
    fun lanDepthRoundTripAndOldFormat() {
        val msg = LanProtocol.Msg.WorldMsg(
            seed = 5L, generatorVersion = 12,
            exaggerated = true, dimension = 0,
            px = 1f, py = 200f, pz = 2f,
            editsB64 = "", dimEditsB64 = "",
            exaggeratedLevel = 8f, undergroundDepth = 312
        )
        val back = LanProtocol.decode(
            LanProtocol.encode(msg)
        ) as LanProtocol.Msg.WorldMsg
        assertEquals(12, back.generatorVersion)
        assertEquals(312, back.undergroundDepth)
        // Old peer line without the depth field.
        val oldLine = "TW1 WORLD 5 11 1 0 1.0 30.0 2.0 - - 0.3"
        val old = LanProtocol.decode(oldLine)
            as LanProtocol.Msg.WorldMsg
        assertEquals(11, old.generatorVersion)
        assertEquals(15, old.undergroundDepth)
    }

    @Test
    fun guideTextOrderAndRealNumbers() {
        val text = TerrainGuide.text(true, 10f)
        val character = text.indexOf("这一档什么样")
        val rare = text.indexOf("稀有地貌出现概率")
        val how = text.indexOf("生成器怎么工作")
        val table = text.indexOf("详细数值")
        assertTrue(character in 0 until rare)
        assertTrue(rare < how && how < table)
        assertTrue(text.contains("地下深 312 格"))
        assertTrue(text.contains("海平面：y=312"))
        for (layer in Underground.layers(312)) {
            assertTrue(
                text.contains(
                    "${layer.name}：y=${layer.fromY}~" +
                        "${layer.toY}"
                )
            )
        }
        // Slider position changes the numbers live.
        val shallow = TerrainGuide.text(true, 0.3f)
        assertTrue(shallow.contains("地下深 128 格"))
        assertTrue(shallow.contains("海平面：y=128"))
        val off = TerrainGuide.text(false, 10f)
        assertTrue(off.contains("地下深 128 格"))
        // Sampled rows are the measured ones.
        assertEquals(
            496, TerrainGuide.sampleFor(true, 10f).hMax
        )
        assertEquals(
            -1f, TerrainGuide.sampleFor(false, 10f).level
        )
    }

    @Test
    fun greedyMesherHandlesHighY() {
        // Faces above the old 511 ceiling merge correctly
        // (10-bit packed plane/b in both meshers).
        ChunkMesher.aoStrength = 0.55f
        val get = { x: Int, y: Int, z: Int ->
            if (x in 0..15 && z in 0..15 && y in 700..702) {
                Blocks.STONE
            } else {
                Blocks.AIR
            }
        }
        val merged = ChunkMesher.build(
            0, 0, 702, get, ChunkMesher.EMPTY_TORCHES, true
        )
        val reference = ChunkMesher.build(
            0, 0, 702, get, ChunkMesher.EMPTY_TORCHES, false
        )
        assertTrue(merged.opaque.isNotEmpty())
        assertTrue(
            merged.opaque.size <= reference.opaque.size
        )
        // A merged face really sits at y=703 (top of slab).
        var maxY = 0f
        var i = 1
        while (i < merged.opaque.size) {
            if (merged.opaque[i] > maxY) {
                maxY = merged.opaque[i]
            }
            i += ChunkMesher.VERTEX_FLOATS
        }
        assertEquals(703f, maxY, 0.01f)
    }

    @Test
    fun shiftUpExact() {
        val col = ChunkColumn()
        col.setLocal(1, 0, 2, Blocks.BEDROCK)
        col.setLocal(3, 15, 4, Blocks.GRASS)
        col.setLocal(3, 16, 4, Blocks.STONE)
        col.setLocal(5, 100, 6, Blocks.CRYSTAL)
        col.shiftUp(113)
        assertEquals(Blocks.BEDROCK, col.getLocal(1, 113, 2))
        assertEquals(Blocks.GRASS, col.getLocal(3, 128, 4))
        assertEquals(Blocks.STONE, col.getLocal(3, 129, 4))
        assertEquals(Blocks.CRYSTAL, col.getLocal(5, 213, 6))
        assertEquals(213, col.actualTopY())
        assertEquals(213, col.columnTopY(5, 6))
        assertEquals(Blocks.AIR, col.getLocal(1, 0, 2))
    }

    // ---- atlas texture lifecycle (transparent blocks) ----

    @Test
    fun atlasReuploadDecisions() {
        // Steady state: same surface/style/handle, no entry.
        assertFalse(
            AtlasTextureState.needsUpload(3, 3, 5, 5, 7, false)
        )
        // Exit / re-enter and new world request an upload.
        assertTrue(
            AtlasTextureState.needsUpload(3, 3, 5, 5, 7, true)
        )
        // Surface recreate (context may be new).
        assertTrue(
            AtlasTextureState.needsUpload(4, 3, 5, 5, 7, false)
        )
        // Art-style switch.
        assertTrue(
            AtlasTextureState.needsUpload(3, 3, 6, 5, 7, false)
        )
        // Lost handle is recreated, never drawn with id 0.
        assertTrue(
            AtlasTextureState.needsUpload(3, 3, 5, 5, 0, false)
        )
        // Stale derived handles drop across generations only.
        assertTrue(AtlasTextureState.dropStaleHandles(2, 3))
        assertFalse(AtlasTextureState.dropStaleHandles(3, 3))
        // Fog window can never collapse to a white wash.
        assertEquals(49f, AtlasTextureState.fogEnd(48f, 48f), 0.001f)
        assertEquals(96f, AtlasTextureState.fogEnd(48f, Float.NaN), 0.001f)
        assertEquals(48f, AtlasTextureState.fogStart(Float.NaN), 0.001f)
    }

    @Test
    fun atlasLifecycleWiringGuard() {
        // Source guards: the re-upload paths and the opaque
        // fallback must stay wired (CI cwd is app/).
        fun src(name: String): String {
            val candidates = listOf(
                java.io.File("src/main/java/com/tuxunworld/android/$name"),
                java.io.File(
                    "app/src/main/java/com/tuxunworld/android/$name"
                ),
                java.io.File(
                    "repo/app/src/main/java/com/tuxunworld/android/$name"
                )
            )
            val f = candidates.firstOrNull { it.isFile }
            return f?.readText() ?: ""
        }
        val renderer = src("Renderer.kt")
        if (renderer.isNotEmpty()) {
            assertTrue(renderer.contains("atlasWorldEntryPending = true"))
            assertTrue(renderer.contains("bindAtlasForWorld()"))
            assertTrue(renderer.contains("uOpaqueFallback"))
            assertTrue(renderer.contains("glGenerateMipmap"))
            assertTrue(renderer.contains("nameTextures.clear()"))
            // Chunk uniforms immediately before band draws:
            // no horizon-disc program between them.
            val uniformAt = renderer.indexOf("cuAtlas, Textures.COLS")
            val bandAt = renderer.indexOf(
                "drawBandPass(trans = false, nowMs)"
            )
            val horizonAt = renderer.indexOf("drawHorizonDisc(sky)")
            assertTrue(horizonAt in 0 until uniformAt)
            assertTrue(uniformAt in 0 until bandAt)
        }
        val nativeUi = src("NativeUi.kt")
        if (nativeUi.isNotEmpty()) {
            assertTrue(nativeUi.contains("dynTexId = 0"))
        }
    }
}
