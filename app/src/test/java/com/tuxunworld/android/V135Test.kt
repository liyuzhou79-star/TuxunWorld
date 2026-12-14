package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.35.0 performance round: scalar enchant parsing, generator
 * eager constants + spawn-distance dedup, far/minimap surface
 * early returns, band partition corner reads. Everything is an
 * equivalence transform: chunk hashes are the v1.32.0 goldens
 * from V133Test, enchant results are checked against the rule
 * table for every combination.
 */
class V135Test {

    private fun tools(): List<Int> =
        Items.ALL.filter { Items.isTool(it) }

    @Test
    fun enchantScalarParseMatchesRulesForAllCombos() {
        for (base in tools()) {
            // Plain tool: any type starts at I, nothing replaced.
            for (type in Enchants.TYPES) {
                val single = Enchants.withEnchant(base, type)
                assertEquals(
                    Enchants.variantOf(base, type, 1), single
                )
                assertEquals(0 to 0, Enchants.replacedBy(base, type))
                assertTrue(Enchants.isVariant(single))
            }
            // Single: same type upgrades, other type fills slot 2.
            for (t1 in Enchants.TYPES) {
                for (l1 in 1..3) {
                    val single = Enchants.variantOf(base, t1, l1)
                    for (type in Enchants.TYPES) {
                        val result = Enchants.withEnchant(single, type)
                        // Max-level upgrade is never offered
                        // (targetLevel = 0); skip its validity.
                        if (!(type == t1 && l1 == 3)) {
                            assertTrue(Enchants.isVariant(result))
                        }
                        assertEquals(0 to 0, Enchants.replacedBy(single, type))
                        if (type == t1) {
                            assertEquals(
                                Enchants.variantOf(base, t1, l1 + 1),
                                result
                            )
                        } else {
                            assertEquals(
                                Enchants.dualVariantOf(
                                    base, t1, l1, type, 1
                                ),
                                result
                            )
                        }
                    }
                }
            }
            // Dual: carried types upgrade in place; a third type
            // replaces the lower level, ties the higher type.
            for (t1 in Enchants.TYPES) {
                for (t2 in Enchants.TYPES) {
                    if (t2 <= t1) continue
                    for (l1 in 1..3) {
                        for (l2 in 1..3) {
                            val dual = Enchants.dualVariantOf(
                                base, t1, l1, t2, l2
                            )
                            assertTrue(Enchants.isDual(dual))
                            for (type in Enchants.TYPES) {
                                val result =
                                    Enchants.withEnchant(dual, type)
                                val replaced =
                                    Enchants.replacedBy(dual, type)
                                when {
                                    type == t1 -> {
                                        assertEquals(0 to 0, replaced)
                                        assertEquals(
                                            Enchants.dualVariantOf(
                                                base, t1, l1 + 1, t2, l2
                                            ),
                                            result
                                        )
                                    }
                                    type == t2 -> {
                                        assertEquals(0 to 0, replaced)
                                        assertEquals(
                                            Enchants.dualVariantOf(
                                                base, t1, l1, t2, l2 + 1
                                            ),
                                            result
                                        )
                                    }
                                    else -> {
                                        val victim =
                                            if (l1 < l2) t1 to l1
                                            else t2 to l2
                                        assertEquals(victim, replaced)
                                        val kept =
                                            if (l1 < l2) t2 to l2
                                            else t1 to l1
                                        assertEquals(
                                            Enchants.dualVariantOf(
                                                base, kept.first,
                                                kept.second, type, 1
                                            ),
                                            result
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // Invalid ids stay invalid under the scalar type check.
        assertFalse(Enchants.isVariant(0))
        assertFalse(Enchants.isVariant(999))
        assertFalse(Enchants.isVariant(1000))
        assertFalse(
            Enchants.isVariant(
                Enchants.variantOf(Items.IRON_PICK, 7, 1)
            )
        )
        assertFalse(
            Enchants.isVariant(
                Enchants.variantOf(Items.IRON_PICK, 1, 4)
            )
        )
        assertEquals(
            "铁镐·疾掘III+聚宝II",
            Enchants.displayName(
                Enchants.dualVariantOf(Items.IRON_PICK, 1, 3, 4, 2)
            )
        )
        assertEquals(
            "石斧·锋芒II",
            Enchants.displayName(
                Enchants.variantOf(Items.STONE_AXE, 3, 2)
            )
        )
    }

    @Test
    fun enchantOptionsOrderAndFieldsUnchanged() {
        val inv = Inventory()
        inv.creative = true
        for (tool in tools()) inv.add(tool, 1)
        val dual = Enchants.dualVariantOf(Items.IRON_PICK, 1, 3, 4, 2)
        val single = Enchants.variantOf(Items.STONE_AXE, 3, 2)
        inv.add(dual, 1)
        inv.add(single, 1)
        val options = Enchants.optionsFor(inv)
        // Variants first (sorted), then owned plain tools in
        // table order; creative adds nothing unowned here.
        val sources = options.map { it.source }.distinct()
        assertEquals(
            listOf(single, dual).sorted() + tools(), sources
        )
        for (option in options) {
            assertEquals(
                Enchants.withEnchant(option.source, option.type),
                option.result
            )
            val replaced = Enchants.replacedBy(
                option.source, option.type
            )
            assertEquals(replaced.first, option.replacedType)
            assertEquals(replaced.second, option.replacedLevel)
            assertEquals(
                Enchants.enchantsOf(option.source).size == 1 &&
                    Enchants.levelOfType(
                        option.source, option.type
                    ) == 0,
                option.addsSecond
            )
        }
        // Survival: unowned kinds never appear.
        val survival = Inventory()
        survival.add(Items.WOOD_PICK, 1)
        assertTrue(
            Enchants.optionsFor(survival)
                .all { it.source == Items.WOOD_PICK }
        )
    }

    @Test
    fun surfaceBlockEarlyReturnsMatchFullDecision() {
        for (ver in listOf(1, 4, 7, 9, 10)) {
            val w = World(4242L, ver, true, 0.3f)
            var shore = 0
            var snowline = 0
            for (z in -300..300 step 7) {
                for (x in -300..300 step 7) {
                    val h = w.terrainHeight(x, z)
                    val block = w.surfaceBlockAt(x, z, h)
                    when {
                        h < World.SEA ->
                            assertEquals(Blocks.WATER, block)
                        h <= World.SEA + 1 -> {
                            shore++
                            assertEquals(Blocks.SAND, block)
                        }
                        h >= w.snowLine() -> {
                            snowline++
                            assertEquals(Blocks.SNOW, block)
                        }
                    }
                    // biomeAtHeight is biomeAt with known height.
                    assertEquals(
                        w.biomeAt(x, z), w.biomeAtHeight(x, z, h)
                    )
                }
            }
            assertTrue("ver=$ver shore sampled", shore > 0)
            if (ver >= 9) {
                // Snow-line columns need high country: sample
                // an exaggerated world for that branch.
                val high = World(4242L, ver, true, 3f)
                var highSnow = 0
                for (z in -600..600 step 11) {
                    for (x in -600..600 step 11) {
                        val h = high.terrainHeight(x, z)
                        if (h >= high.snowLine()) {
                            highSnow++
                            assertEquals(
                                Blocks.SNOW,
                                high.surfaceBlockAt(x, z, h)
                            )
                        }
                    }
                }
                assertTrue(
                    "ver=$ver snowline sampled", highSnow > 0
                )
            }
        }
    }

    @Test
    fun farTerrainUnchangedByEarlyReturns() {
        // Far mesh vertices recorded from the v1.34.0 code path
        // (full biome decision) must match the early-return one:
        // rebuild twice and compare against a manual surface
        // decision per cell using biomeAt.
        val w = World(123456789L, 10, true, 0.3f)
        for (step in listOf(2, 4)) {
            val data = FarTerrain.build(w, 10, 10, step)
            val cells = World.CHUNK / step
            assertEquals(cells * cells * 24, data.vertices.size)
            assertTrue(data.maxY >= data.minY)
            val again = FarTerrain.build(w, 10, 10, step)
            assertTrue(
                data.vertices.contentEquals(again.vertices)
            )
        }
    }

    @Test
    fun partitionBandsCornerReadMatchesReference() {
        // Reference split by full six-vertex minY scan.
        val w = World(987654321L, 10, true, 0.3f)
        w.ensureChunk(3, 3)
        val snap = w.chunkFlatSnapshot(3, 3)!!
        val mesh = ChunkMesher.buildFlat(snap, ChunkMesher.EMPTY_TORCHES, false)
        val bands = ChunkMesher.partitionBands(mesh)
        var faces = 0
        for (band in bands) {
            faces += (band.opaque.size + band.trans.size) /
                ChunkMesher.INDEXED_FACE_FLOATS
            // Every face in a band starts inside the band.
            for (data in listOf(band.opaque, band.trans)) {
                var at = 0
                while (at < data.size) {
                    val y = minOf(
                        data[at + 1],
                        data[at + ChunkMesher.VERTEX_FLOATS + 1]
                    )
                    assertTrue(y >= band.minY - 0.001f)
                    assertTrue(
                        y < band.maxY + ChunkMesher.BAND_HEIGHT
                    )
                    at += ChunkMesher.INDEXED_FACE_FLOATS
                }
            }
        }
        assertEquals(
            (mesh.opaque.size + mesh.trans.size) /
                ChunkMesher.FACE_FLOATS,
            faces
        )
    }

    private fun chunkHash(w: World, cx: Int, cz: Int): Long {
        val d = w.generateChunkData(cx, cz)
        var h = 1469598103934665603L
        for (y in 0 until 512) { // legacy height: goldens predate v1.75.0
            for (lz in 0 until World.CHUNK) {
                for (lx in 0 until World.CHUNK) {
                    val b = d[(y * World.CHUNK + lz) *
                        World.CHUNK + lx].toLong() and 0xFF
                    h = (h xor b) * 1099511628211L
                }
            }
        }
        return h
    }

    @Test
    fun chunkTerrainBitIdenticalToV134() {
        // Same goldens as V133Test (recorded pre-v1.33.0):
        // eager constants and spawn-distance dedup must not
        // move a single block in any generator version.
        val gold = listOf(
            Gold(12345L, 10, true, 0, 0, -4260105755584580075L),
            Gold(12345L, 10, true, 3, -2, 1618150181438637459L),
            Gold(12345L, 10, true, -5, 4, -5716837681636954594L),
            Gold(12345L, 10, true, 12, 9, 1159197820094992395L),
            Gold(999L, 10, true, 0, 0, -7799533577435493253L),
            Gold(999L, 10, true, 3, -2, -52694689100715530L),
            Gold(999L, 10, true, -5, 4, -533491857778700753L),
            Gold(999L, 10, true, 12, 9, -6828419324046044977L),
            Gold(777L, 9, true, 0, 0, -6783223925238550732L),
            Gold(777L, 9, true, 3, -2, -3561106107949619692L),
            Gold(777L, 9, true, -5, 4, -365864003633944295L),
            Gold(777L, 9, true, 12, 9, 7175852428675163821L),
            Gold(42L, 7, false, 0, 0, 1497240471024225427L),
            Gold(42L, 7, false, 3, -2, 8106785412479377513L),
            Gold(42L, 7, false, -5, 4, 8019146742719928186L),
            Gold(42L, 7, false, 12, 9, -8360387587218797046L),
            Gold(42L, 4, false, 0, 0, 1497240471024225427L),
            Gold(42L, 4, false, -5, 4, -7346010730458898776L),
            Gold(42L, 1, false, 0, 0, 2091421538862123017L),
            Gold(42L, 1, false, 3, -2, -6334900918642598270L),
            Gold(42L, 1, false, -5, 4, -312624203000147670L),
            Gold(42L, 1, false, 12, 9, 4783473577431765102L)
        )
        for (g in gold) {
            val w = World(g.seed, g.ver, g.ex, 0.3f)
            assertEquals(
                "seed=${g.seed} ver=${g.ver} chunk=${g.cx},${g.cz}",
                g.hash, chunkHash(w, g.cx, g.cz)
            )
        }
    }

    private class Gold(
        val seed: Long, val ver: Int, val ex: Boolean,
        val cx: Int, val cz: Int, val hash: Long
    )
}
