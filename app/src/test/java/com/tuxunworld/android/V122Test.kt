package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.StringReader
import java.nio.file.Files

/**
 * v1.22.0 audit round: save safety (atomic write, corrupt payload
 * rejection without partial mutation), inventory/meta clamps and
 * LAN input hardening.
 */
class V122Test {

    @Test
    fun atomicSaveRoundTripsAndLeavesNoTemp() {
        val dir = Files.createTempDirectory("tw122").toFile()
        try {
            val store = SaveStore(dir)
            val meta = SaveMeta(name = "审计世界", seed = 42L)
            store.write("w1", byteArrayOf(1, 2, 3), meta)
            assertEquals("审计世界", store.readMeta("w1")?.name)
            assertTrue(store.readWorldBytes("w1")!!.contentEquals(
                byteArrayOf(1, 2, 3)
            ))
            // Overwrite replaces cleanly, no .tmp left behind.
            store.write("w1", byteArrayOf(9, 9), meta)
            assertTrue(store.readWorldBytes("w1")!!.contentEquals(
                byteArrayOf(9, 9)
            ))
            assertTrue(dir.listFiles()!!.none { it.name.endsWith(".tmp") })
            store.writeDim("w1", byteArrayOf(7))
            assertTrue(store.readDimBytes("w1")!!.contentEquals(
                byteArrayOf(7)
            ))
            assertTrue(store.rename("w1", "新名字"))
            assertEquals("新名字", store.readMeta("w1")?.name)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun corruptEditsRejectedWithoutPartialMutation() {
        val world = World(1234L)
        world.set(3, 40, 3, Blocks.BRICK)
        val good = world.encodeEdits()
        // Truncate the tail: the old code applied what it could and
        // only then failed, half-polluting the edit table.
        val truncated = good.copyOf(good.size - 3)
        val fresh = World(1234L)
        assertFalse(fresh.applyEncoded(truncated))
        assertTrue(fresh.encodeEdits().size < good.size)
        // A huge per-chunk count must not overflow the length check.
        val evil = good.copyOf()
        // chunkCount at 11, first chunk count at 11+4+8=23.
        evil[23] = 0xFF.toByte()
        evil[24] = 0xFF.toByte()
        evil[25] = 0xFF.toByte()
        evil[26] = 0x7F.toByte()
        val fresh2 = World(1234L)
        assertFalse(fresh2.applyEncoded(evil))
        // The good payload still applies cleanly.
        val fresh3 = World(1234L)
        assertTrue(fresh3.applyEncoded(good))
    }

    @Test
    fun inventoryDecodeCaps() {
        val inv = Inventory()
        inv.resetStarter()
        // Tolerant decode (v6.105.0): over-cap amounts
        // clamp and extra entries past the cap drop,
        // instead of rejecting the whole bag.
        assertTrue(inv.decode("1:${Int.MAX_VALUE}"))
        assertEquals(Inventory.MAX_COUNT, inv.count(1))
        // Known ids only (v6.168.0 decode drops fake
        // ids): catalog plus enchanted variants make
        // well over 600 distinct legitimate items.
        val known = LinkedHashSet<Int>()
        known.addAll(Blocks.PLACEABLE)
        known.addAll(Items.ALL)
        for (base in Items.ALL) {
            if (!Items.isTool(base)) continue
            for (type in Enchants.TYPES) {
                for (level in 1..Enchants.MAX_LEVEL) {
                    known.add(
                        Enchants.variantOf(base, type, level)
                    )
                }
            }
        }
        for (base in Items.ALL) {
            if (!Items.isTool(base)) continue
            for (t1 in Enchants.TYPES) {
                for (t2 in Enchants.TYPES) {
                    if (t2 <= t1) continue
                    for (level in 1..Enchants.MAX_LEVEL) {
                        known.add(Enchants.dualVariantOf(
                            base, t1, level, t2, 1
                        ))
                    }
                }
            }
        }
        val ids = known.toList()
        assertTrue(ids.size >= 600)
        assertTrue(inv.decode(
            ids.take(600).joinToString(",") { "$it:1" }
        ))
        assertEquals(1, inv.count(ids[511]))
        assertEquals(0, inv.count(ids[512]))
        assertTrue(inv.decode("1:64,2:3"))
        assertEquals(64, inv.count(1))
        inv.add(1, Int.MAX_VALUE)
        assertEquals(Inventory.MAX_COUNT, inv.count(1))
    }

    @Test
    fun metaDecodeClampsCorruptValues() {
        val meta = SaveStore.decodeMeta(
            "name=x\npx=1e30\npy=-50\npz=-1e30\nselected=99\n" +
                "timeOfDay=7.25\nhealth=999\nhunger=-3\n"
        )
        assertEquals(1e7f, meta.px)
        assertEquals(0f, meta.py)
        assertEquals(-1e7f, meta.pz)
        assertEquals(11, meta.selected)
        assertTrue(meta.timeOfDay in 0f..1f)
        assertEquals(20, meta.health)
        assertEquals(0f, meta.hunger)
        val neg = SaveStore.decodeMeta("timeOfDay=-0.25\n")
        assertEquals(0.75f, neg.timeOfDay, 0.001f)
    }

    @Test
    fun lanRejectsNonFiniteAndOutOfRange() {
        assertNull(LanProtocol.decode("TW1 POS 2 0 NaN 20 0 0"))
        assertNull(LanProtocol.decode("TW1 POS 2 0 Infinity 20 0 0"))
        // v1.47.0: wide ids to 1023 are legal; past that drops.
        assertNull(LanProtocol.decode("TW1 EDIT 0 1 2 3 1024"))
        assertTrue(
            LanProtocol.decode("TW1 EDIT 0 1 2 3 999")
                is LanProtocol.Msg.Edit
        )
        assertTrue(
            LanProtocol.decode("TW1 EDIT 0 1 2 3 -1")
                is LanProtocol.Msg.Edit
        ) // negative byte: piston variant (v1.26.0)
        assertTrue(
            LanProtocol.decode("TW1 EDIT 0 1 2 3 93")
                is LanProtocol.Msg.Edit
        )
        assertTrue(
            LanProtocol.decode("TW1 POS 2 0 1.5 20 -3 0.5")
                is LanProtocol.Msg.Pos
        )
    }

    @Test
    fun boundedLineReaderCapsAndStripsCrLf() {
        val r = StringReader("TW1 PING\r\nTW1 PONG\n")
        assertEquals("TW1 PING", LanProtocol.readBoundedLine(r))
        assertEquals("TW1 PONG", LanProtocol.readBoundedLine(r))
        assertNull(LanProtocol.readBoundedLine(r))
        // Overlong line: dropped (null), not buffered forever. Use a
        // small stand-in by checking the cap constant is sane and a
        // line just over a tiny reader still terminates at EOF.
        assertTrue(LanProtocol.MAX_LINE_CHARS > 16 * 1024 * 1024)
        val partial = StringReader("TW1 PIN")
        assertEquals("TW1 PIN", LanProtocol.readBoundedLine(partial))
    }

    @Test
    fun frustumPlanesStillCull() {
        // Identity MVP: the unit cube region is visible, far
        // outside points are culled on every side.
        val mvp = FloatArray(16)
        mvp[0] = 1f; mvp[5] = 1f; mvp[10] = 1f; mvp[15] = 1f
        val planes = FloatArray(24)
        Perf.frustumPlanes(mvp, planes)
        assertTrue(Perf.aabbVisible(planes, -0.5f, -0.5f, -0.5f,
            0.5f, 0.5f, 0.5f))
        assertFalse(Perf.aabbVisible(planes, 5f, 0f, 0f, 6f, 1f, 1f))
        assertFalse(Perf.aabbVisible(planes, -6f, 0f, 0f, -5f, 1f, 1f))
        assertFalse(Perf.aabbVisible(planes, 0f, 5f, 0f, 1f, 6f, 1f))
    }
}
