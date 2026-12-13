package com.tuxunworld.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.21.0 LAN multiplayer: wire protocol codec, room codes,
 * heartbeat timeout and input sanitising. (Socket behaviour is
 * exercised on real devices; the codec is the contract.)
 */
class V121Test {

    @Test
    fun protocolRoundTripsEveryMessage() {
        val msgs = listOf(
            LanProtocol.Msg.Hello("小明"),
            LanProtocol.Msg.Welcome(3),
            LanProtocol.Msg.Join(2, "阿华"),
            LanProtocol.Msg.Leave(2),
            LanProtocol.Msg.WorldMsg(
                123456789L, 7, true, 1, 1.5f, 20f, -3.5f, "QUJD", "REVG"
            ),
            LanProtocol.Msg.WorldMsg(
                -42L, 1, false, 0, 0.5f, 19f, 0.5f, "", ""
            ),
            LanProtocol.Msg.Pos(2, 1, 10.5f, 21f, -4.25f, 0.6f),
            LanProtocol.Msg.Edit(1, -20, 30, 40, 87),
            LanProtocol.Msg.Edit(0, 5, 21, 5, 0),
            LanProtocol.Msg.Chat(2, "你好 世界"),
            LanProtocol.Msg.Bye(2),
            LanProtocol.Msg.Ping,
            LanProtocol.Msg.Pong
        )
        for (msg in msgs) {
            assertEquals(msg, LanProtocol.decode(LanProtocol.encode(msg)))
        }
    }

    @Test
    fun malformedLinesAreDropped() {
        assertNull(LanProtocol.decode(""))
        assertNull(LanProtocol.decode("hello"))
        assertNull(LanProtocol.decode("TW1"))
        assertNull(LanProtocol.decode("TW1 UNKNOWN 1"))
        assertNull(LanProtocol.decode("TW1 POS x y z"))
        assertNull(LanProtocol.decode("TW1 EDIT 0 1 2"))
        assertNull(LanProtocol.decode("TW2 PING"))
    }

    @Test
    fun worldPayloadBytesRoundTrip() {
        val bytes = byteArrayOf(1, 2, 3, 4, 5, -1, 0, 127)
        val text = LanProtocol.encodeBytes(bytes)
        assertTrue(text.isNotEmpty())
        assertTrue(bytes.contentEquals(LanProtocol.decodeBytes(text)))
        assertEquals("", LanProtocol.encodeBytes(null))
        assertEquals("", LanProtocol.encodeBytes(ByteArray(0)))
        assertNull(LanProtocol.decodeBytes(""))
        assertNull(LanProtocol.decodeBytes("!!!not-base64!!!"))
    }

    @Test
    fun roomCodeIsFourDigitsAndStable() {
        for (ip in listOf("192.168.1.5", "10.0.0.2", "172.16.3.9")) {
            val code = LanProtocol.roomCode(ip)
            assertTrue(code in 1000..9999)
            assertEquals(code, LanProtocol.roomCode(ip))
        }
    }

    @Test
    fun heartbeatTimeoutBoundary() {
        assertFalse(LanProtocol.isTimedOut(1000, 1000 + 9000))
        assertTrue(LanProtocol.isTimedOut(1000, 1000 + 9001))
        assertFalse(LanProtocol.isTimedOut(5000, 5000))
    }

    @Test
    fun namesAndChatAreSanitised() {
        assertEquals("玩家", LanProtocol.sanitizeName(""))
        assertEquals("玩家", LanProtocol.sanitizeName("  \n "))
        assertEquals("小明", LanProtocol.sanitizeName("小 明\n"))
        assertTrue(LanProtocol.sanitizeName("一二三四五六七八九十甲乙丙丁").length <= 12)
        assertEquals("你好 世界", LanProtocol.sanitizeChat("你好\n世界"))
        assertTrue(LanProtocol.sanitizeChat("长".repeat(100)).length <= 60)
    }

    @Test
    fun dimensionFieldsAreClamped() {
        val pos = LanProtocol.decode("TW1 POS 2 9 1 2 3 0.5")
            as LanProtocol.Msg.Pos
        assertEquals(1, pos.dimension)
        val edit = LanProtocol.decode("TW1 EDIT -3 1 2 3 7")
            as LanProtocol.Msg.Edit
        assertEquals(0, edit.dimension)
    }

    @Test
    fun guestCapAndPortAreSane() {
        assertEquals(4, LanProtocol.MAX_GUESTS)
        assertTrue(LanProtocol.PORT in 1024..65535)
        assertTrue(LanProtocol.MAX_WORLD_BYTES >= 1024 * 1024)
    }
}
