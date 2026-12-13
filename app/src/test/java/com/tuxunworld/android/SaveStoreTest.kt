package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SaveStoreTest {
    @Test
    fun formatSizeIsHuman() {
        assertEquals("0 B", SaveStore.formatSize(0))
        assertEquals("512 B", SaveStore.formatSize(512))
        assertEquals("1.0 KB", SaveStore.formatSize(1024))
        assertEquals("1.50 MB", SaveStore.formatSize(1024L * 1024 * 3 / 2))
        assertEquals("2.00 GB", SaveStore.formatSize(1024L * 1024 * 1024 * 2))
    }

    @Test
    fun metaRoundTrip() {
        val meta = SaveMeta(
            name = "我的小屋",
            seed = -123456789L,
            updatedAt = 1700000000000L,
            px = 12.5f, py = 24f, pz = -8000.25f,
            yaw = 1.2f, pitch = -0.3f, timeOfDay = 0.4f,
            fly = true, selected = 3,
            inventory = "1:16,102:1", creative = false,
            hotbar = "1,2,3", legacyPos = false
        )
        val restored = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(meta.name, restored.name)
        assertEquals(meta.seed, restored.seed)
        assertEquals(meta.updatedAt, restored.updatedAt)
        assertEquals(meta.px, restored.px)
        assertEquals(meta.pz, restored.pz)
        assertEquals(meta.fly, restored.fly)
        assertEquals(meta.inventory, restored.inventory)
        assertEquals(meta.hotbar, restored.hotbar)
    }

    @Test
    fun listSizesRenameDelete() {
        val dir = Files.createTempDirectory("saves").toFile()
        try {
            val store = SaveStore(dir)
            store.write(
                "a", ByteArray(2048),
                SaveMeta(name = "世界A", seed = 1L, updatedAt = 1000L)
            )
            store.write(
                "b", ByteArray(512),
                SaveMeta(name = "世界B", seed = 2L, updatedAt = 2000L)
            )
            val entries = store.list()
            assertEquals(2, entries.size)
            // Most recent first.
            assertEquals("b", entries[0].id)
            assertTrue(entries[0].sizeBytes > 512)
            assertTrue(entries[1].sizeBytes > 2048)
            assertEquals(
                entries.sumOf { it.sizeBytes }, store.totalSize(entries)
            )
            assertTrue(store.rename("a", "新名字"))
            assertEquals("新名字", store.list().first { it.id == "a" }.name)
            assertTrue(store.delete("a"))
            assertEquals(1, store.list().size)
            assertFalse(File(dir, "a.bin").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun sanitizeName() {
        assertEquals("未命名世界", SaveStore.sanitizeName("  "))
        assertEquals("a b", SaveStore.sanitizeName("a\nb"))
        assertTrue(SaveStore.sanitizeName("x".repeat(100)).length <= 40)
    }

    @Test
    fun healthRoundTripsAndOldSavesLoadFull() {
        val meta = SaveMeta(name = "世界", health = 7)
        val decoded = SaveStore.decodeMeta(SaveStore.encodeMeta(meta))
        assertEquals(7, decoded.health)
        // Pre-v0.8 meta without a health field defaults to full.
        val old = SaveStore.decodeMeta("name=旧世界\nseed=1\n")
        assertEquals(20, old.health)
    }
}

class TouchTest {
    @Test
    fun fingersKeepIndependentRoles() {
        val tracker = PointerTracker()
        tracker.assign(0, TouchRole.JOYSTICK)
        tracker.assign(1, TouchRole.LOOK)
        tracker.assign(2, TouchRole.DIG)
        tracker.assign(3, TouchRole.JUMP)
        // Walking + looking + digging + jumping at the same time.
        assertEquals(TouchRole.JOYSTICK, tracker.roleOf(0))
        assertEquals(TouchRole.LOOK, tracker.roleOf(1))
        assertEquals(TouchRole.DIG, tracker.roleOf(2))
        assertEquals(TouchRole.JUMP, tracker.roleOf(3))
        assertEquals(TouchRole.LOOK, tracker.release(1))
        assertEquals(TouchRole.JOYSTICK, tracker.roleOf(0))
        assertTrue(tracker.hasRole(TouchRole.DIG))
    }

    @Test
    fun sprintOnlyWhenPushedFullyForward() {
        assertTrue(PointerTracker.isSprintPush(0f, 1f))
        assertTrue(PointerTracker.isSprintPush(0.3f, 0.95f))
        assertFalse(PointerTracker.isSprintPush(0f, 0.8f))
        assertFalse(PointerTracker.isSprintPush(1f, 0f))
        assertFalse(PointerTracker.isSprintPush(0f, -1f))
    }
}
