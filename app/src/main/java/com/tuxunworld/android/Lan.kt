package com.tuxunworld.android

import java.io.BufferedReader
import java.io.Reader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/**
 * LAN multiplayer (v1.21.0): same-WiFi host/join over a plain TCP
 * line protocol, no server. The host's world is authoritative: a
 * joining guest receives seed/generator/edits and plays in that
 * world; block edits and positions then flow both ways. All socket
 * work runs on daemon threads and reports through [LanSession]
 * events; failures surface as events, never as crashes.
 */
object LanProtocol {
    const val PORT = 47821
    const val MAX_GUESTS = 4
    /** Join payload cap: bigger edit histories refuse politely. */
    const val MAX_WORLD_BYTES = 8 * 1024 * 1024
    const val PING_INTERVAL_MS = 3000L
    const val TIMEOUT_MS = 9000L
    /** Longest accepted line: a full WORLD payload (8MB edits as
     *  Base64, twice) plus slack. Longer lines drop the peer
     *  instead of eating memory (v1.22.0 audit). */
    const val MAX_LINE_CHARS = 24 * 1024 * 1024
    /** Connections that have not said HELLO yet (thread cap). */
    const val MAX_PENDING = 8

    sealed class Msg {
        data class Hello(val name: String) : Msg()
        data class Welcome(val id: Int) : Msg()
        data class Join(val id: Int, val name: String) : Msg()
        data class Leave(val id: Int) : Msg()
        data class WorldMsg(
            val seed: Long,
            val generatorVersion: Int,
            val exaggerated: Boolean,
            val dimension: Int,
            val px: Float, val py: Float, val pz: Float,
            val editsB64: String,
            val dimEditsB64: String,
            /** Exaggerated level (v1.24.0); old peers omit it. */
            val exaggeratedLevel: Float = TerrainScale.DEFAULT_LEVEL,
            /** Underground depth (v1.75.0); old peers omit it. */
            val undergroundDepth: Int =
                TerrainScale.LEGACY_DEPTH,
            /**
             * Exact Double host position (v1.81.0 far
             * coordinates): Float px/pz snap to whole
             * blocks at 10M. Optional tail fields; old
             * peers parse by index and ignore them,
             * NaN = absent (old peer).
             */
            val pxD: Double = Double.NaN,
            val pzD: Double = Double.NaN,
            /**
             * Abstract stacking (v4.2.0): without these the
             * guest generated different terrain from the
             * host. Optional tail fields; old peers ignore
             * them, old hosts omit them (defaults = off).
             */
            val abstractProb: Float = 0f,
            val abstractArea: Float = 1f,
            val abstractLayers: Int = 3,
            val abstractLayerHeight: Int = 18,
            /** Real-Earth template (v6.8.0), tail field. */
            val earthTemplate: Int = 0
        ) : Msg()
        data class Pos(
            val id: Int, val dimension: Int,
            val x: Float, val y: Float, val z: Float, val yaw: Float,
            /** Exact Double position (v1.81.0), optional
             *  tail fields old peers ignore; NaN absent. */
            val xD: Double = Double.NaN,
            val zD: Double = Double.NaN
        ) : Msg()
        data class Edit(
            val dimension: Int,
            val x: Int, val y: Int, val z: Int, val block: Int
        ) : Msg()
        data class Chat(val id: Int, val text: String) : Msg()
        data class Bye(val id: Int) : Msg()
        object Ping : Msg()
        object Pong : Msg()
    }

    fun sanitizeName(name: String): String {
        // Manual scan (v6.490.0): no Regex
        // matcher or replace/trim copies;
        // removal, trim and 12-char cap
        // are unchanged.
        val sb = StringBuilder(
            minOf(name.length, 64))
        for (c in name) {
            if (c != '\r' && c != '\n' && c != ' ') {
                sb.append(c)
            }
        }
        var start = 0
        var end = sb.length
        while (start < end &&
            sb[start].isWhitespace()) start++
        while (end > start &&
            sb[end - 1].isWhitespace()) end--
        if (start >= end) return "玩家"
        return sb.substring(
            start, minOf(end, start + 12))
    }

    fun sanitizeChat(text: String): String {
        // Manual scan (v6.490.0): bounds in
        // place, newline becomes space,
        // 60-char cap unchanged.
        var start = 0
        var end = text.length
        while (start < end &&
            text[start].isWhitespace()) start++
        while (end > start &&
            text[end - 1].isWhitespace()) end--
        if (start >= end) return ""
        val capped = minOf(end, start + 60)
        var bad = false
        for (i in start until capped) {
            if (text[i] == '\r' || text[i] == '\n') {
                bad = true
                break
            }
        }
        if (!bad) return text.substring(start, capped)
        val sb = StringBuilder(capped - start)
        for (i in start until capped) {
            val c = text[i]
            sb.append(
                if (c == '\r' || c == '\n') ' ' else c)
        }
        return sb.toString()
    }

    /** Friendly 4-digit room code derived from the host IP. */
    fun roomCode(ip: String): Int {
        var h = 0
        for (c in ip) h = h * 31 + c.code
        return 1000 + ((h and 0x7FFFFFFF) % 9000)
    }

    fun isTimedOut(lastSeenMs: Long, nowMs: Long): Boolean =
        nowMs - lastSeenMs > TIMEOUT_MS

    fun encode(msg: Msg): String = when (msg) {
        is Msg.Hello -> "TW1 HELLO ${sanitizeName(msg.name)}"
        is Msg.Welcome -> "TW1 WELCOME ${msg.id}"
        is Msg.Join -> "TW1 JOIN ${msg.id} ${sanitizeName(msg.name)}"
        is Msg.Leave -> "TW1 LEAVE ${msg.id}"
        is Msg.WorldMsg -> "TW1 WORLD ${msg.seed} ${msg.generatorVersion} " +
            "${if (msg.exaggerated) 1 else 0} ${msg.dimension} " +
            "${msg.px} ${msg.py} ${msg.pz} " +
            "${msg.editsB64.ifEmpty { "-" }} " +
            "${msg.dimEditsB64.ifEmpty { "-" }} " +
            msg.exaggeratedLevel.toString() + " " +
            msg.undergroundDepth.toString() +
            if (msg.pxD.isFinite() && msg.pzD.isFinite()) {
                " ${msg.pxD} ${msg.pzD}"
            } else {
                " NaN NaN"
            } +
            " ${msg.abstractProb} ${msg.abstractArea} " +
            "${msg.abstractLayers} ${msg.abstractLayerHeight} " +
            msg.earthTemplate.toString()
        is Msg.Pos -> "TW1 POS ${msg.id} ${msg.dimension} " +
            "${msg.x} ${msg.y} ${msg.z} ${msg.yaw}" +
            if (msg.xD.isFinite() && msg.zD.isFinite()) {
                " ${msg.xD} ${msg.zD}"
            } else {
                ""
            }
        is Msg.Edit -> "TW1 EDIT ${msg.dimension} " +
            "${msg.x} ${msg.y} ${msg.z} ${msg.block}"
        is Msg.Chat -> "TW1 CHAT ${msg.id} ${sanitizeChat(msg.text)}"
        is Msg.Bye -> "TW1 BYE ${msg.id}"
        Msg.Ping -> "TW1 PING"
        Msg.Pong -> "TW1 PONG"
    }

    /**
     * Read one line with a hard length cap (v1.22.0). Returns null
     * at EOF or when the line exceeds [MAX_LINE_CHARS]; the caller
     * then drops the connection. BufferedReader.readLine() had no
     * cap, so a peer could grow one line until OOM.
     */
    fun readBoundedLine(reader: Reader): String? {
        val sb = StringBuilder()
        while (true) {
            val c = reader.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) {
                if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') {
                    sb.setLength(sb.length - 1)
                }
                return sb.toString()
            }
            sb.append(c.toChar())
            if (sb.length > MAX_LINE_CHARS) return null
        }
    }

    // Float range parse (v6.482.0): POS/WORLD
    // coordinates read in place, no substring;
    // bad or non-finite values still drop.
    private fun finiteFloat(
        text: String, start: Int, end: Int
    ): Float {
        val v = Inventory.parseDoubleRange(
            text, start, end)
            ?: throw NumberFormatException()
        val f = v.toFloat()
        require(f.isFinite()) { "non-finite" }
        return f
    }

    /**
     * Peer coordinate clamped to the playable span
     * (v6.153.0): the Double tail fields were clamped
     * to +/-2e7 but the Float POS/WORLD coordinates
     * were not, so a peer could park a remote player
     * (or a guest spawn) at 1e30. Bounds match the
     * save decode coerce; legit peers are unchanged.
     */
    private fun clampedCoord(
        text: String, start: Int, end: Int,
        y: Boolean
    ): Float =
        if (y) {
            finiteFloat(text, start, end)
                .coerceIn(0f, 4096f)
        } else {
            finiteFloat(text, start, end)
                .coerceIn(-2e7f, 2e7f)
        }

    /** Optional Double tail field (v1.81.0). */
    private fun finiteDoubleOrNaN(
        text: String, start: Int, end: Int
    ): Double {
        val v = Inventory.parseDoubleRange(
            text, start, end) ?: return Double.NaN
        return if (v.isFinite()) {
            v.coerceIn(-2e7, 2e7)
        } else {
            Double.NaN
        }
    }

    /** Parse one line; malformed lines return null and are dropped. */
    fun decode(line: String): Msg? {
        if (line.length > MAX_LINE_CHARS) return null
        // Trim bounds (v6.498.0): scanned in
        // place, no trim copy per received
        // line; tokens read from the
        // original line within the bounds.
        var lineStart = 0
        var lineEnd = line.length
        while (lineStart < lineEnd &&
            line[lineStart].isWhitespace()) lineStart++
        while (lineEnd > lineStart &&
            line[lineEnd - 1].isWhitespace()) lineEnd--
        if (lineEnd - lineStart < 4 ||
            !line.regionMatches(lineStart, "TW1 ", 0, 4)
        ) return null
        // Scalar lan decode (v6.458.0): space
        // indices in growable range arrays, no
        // split sub-list per received line.
        var starts = IntArray(32)
        var ends = IntArray(32)
        var partCount = 0
        var tokStart = lineStart
        while (tokStart <= lineEnd) {
            val sp = line.indexOf(' ', tokStart)
            val tokEnd = if (sp < 0 || sp > lineEnd) lineEnd else sp
            if (partCount == starts.size) {
                starts = starts.copyOf(partCount * 2)
                ends = ends.copyOf(partCount * 2)
            }
            starts[partCount] = tokStart
            ends[partCount] = tokEnd
            partCount++
            if (sp < 0 || sp >= lineEnd) break
            tokStart = sp + 1
        }
        fun part(i: Int): String =
            line.substring(starts[i], ends[i])
        fun partOrNull(i: Int): String? =
            if (i < partCount) part(i) else null
        // Int range parse (v6.472.0): numeric
        // fields read in place, no substring;
        // bad numbers still throw and drop.
        fun intPart(i: Int): Int =
            Inventory.parseIntRange(
                line, starts[i], ends[i])
                ?: throw NumberFormatException()
        fun intPartOrNull(i: Int): Int? =
            if (i < partCount) Inventory
                .parseIntRange(
                    line, starts[i], ends[i])
            else null
        fun longPart(i: Int): Long =
            Inventory.parseLongRange(
                line, starts[i], ends[i])
                ?: throw NumberFormatException()
        fun doublePartOrNaN(i: Int): Double =
            if (i < partCount) finiteDoubleOrNaN(
                line, starts[i], ends[i])
            else Double.NaN
        fun floatPartOrNull(i: Int): Float? =
            if (i < partCount) Inventory
                .parseDoubleRange(
                    line, starts[i], ends[i])
                ?.toFloat()
            else null
        if (partCount < 2) return null
        return try {
            when (part(1)) {
                "HELLO" -> Msg.Hello(sanitizeName(partOrNull(2) ?: ""))
                "WELCOME" -> Msg.Welcome(intPart(2))
                "JOIN" -> Msg.Join(
                    intPart(2), sanitizeName(partOrNull(3) ?: "")
                )
                "LEAVE" -> Msg.Leave(intPart(2))
                "WORLD" -> Msg.WorldMsg(
                    seed = longPart(2),
                    generatorVersion = intPart(3).coerceIn(1, 65),
                    exaggerated = part(4) == "1",
                    dimension = intPart(5).coerceIn(0, 1),
                    px = clampedCoord(line, starts[6], ends[6], false),
                    py = clampedCoord(line, starts[7], ends[7], true),
                    pz = clampedCoord(line, starts[8], ends[8], false),
                    editsB64 = part(9).takeIf { it != "-" } ?: "",
                    dimEditsB64 = partOrNull(10)
                        ?.takeIf { it != "-" } ?: "",
                    exaggeratedLevel = TerrainScale.clampLevel(
                        floatPartOrNull(11)
                            ?: TerrainScale.DEFAULT_LEVEL
                    ),
                    undergroundDepth = TerrainScale.clampDepth(
                        intPartOrNull(12)
                            ?: TerrainScale.LEGACY_DEPTH
                    ),
                    pxD = doublePartOrNaN(13),
                    pzD = doublePartOrNaN(14),
                    abstractProb = Perf.finiteClamp(
                        floatPartOrNull(15) ?: 0f,
                        0f, 0f, 1f
                    ),
                    abstractArea = Perf.finiteClamp(
                        floatPartOrNull(16) ?: 1f,
                        1f, 0.25f, 4f
                    ),
                    abstractLayers = (intPartOrNull(17) ?: 3).coerceIn(1, 8),
                    abstractLayerHeight = (intPartOrNull(18) ?: 18).coerceIn(4, 64),
                    earthTemplate = EarthTemplate.migrate(
                        intPartOrNull(19) ?: 0
                    )
                )
                "POS" -> Msg.Pos(
                    intPart(2), intPart(3).coerceIn(0, 1),
                    clampedCoord(line, starts[4], ends[4], false),
                    clampedCoord(line, starts[5], ends[5], true),
                    clampedCoord(line, starts[6], ends[6], false),
                    // Peer yaw normalised (v6.180.0):
                    // coordinates were clamped but yaw
                    // only checked finite, so 1e30 fed
                    // the remote model a heading with
                    // no float precision left. Same
                    // heading, wrapped to -pi..pi like
                    // the save decode (v6.174.0).
                    GlWorldState.sanitizeYaw(
                        finiteFloat(line, starts[7], ends[7])
                    ),
                    doublePartOrNaN(8),
                    doublePartOrNaN(9)
                )
                "EDIT" -> {
                    // Wire value (v1.47.0): ids up to 255 keep
                    // the signed-byte face (128..255 travel as
                    // -128..-1) so old peers see no change;
                    // wide ids travel as themselves, 256..MAX.
                    // Anything else (the non-canonical plain
                    // 128..255 face, past MAX, below -128) drops
                    // the line whole instead of truncating into
                    // an arbitrary block (v1.22.0); an old peer
                    // likewise drops wide edits and stays
                    // connected.
                    val block = intPart(6)
                    require(
                        (block >= -128 && block <= 127) ||
                            (block >= 256 && block <= Blocks.MAX_ID)
                    ) { "block range" }
                    // Coordinates bounded too (v6.153.0):
                    // an unbounded EDIT made world.set
                    // allocate a real chunk at a fake far
                    // position and persist it in the edits
                    // save; a peer could flood thousands.
                    // Out-of-span drops the line whole,
                    // same as the block range above.
                    val ex = intPart(3)
                    val ey = intPart(4)
                    val ez = intPart(5)
                    require(
                        (ex >= -20_000_000 && ex <= 20_000_000) &&
                            (ez >= -20_000_000 && ez <= 20_000_000) &&
                            (ey >= 0 && ey < World.HEIGHT)
                    ) { "edit coords" }
                    Msg.Edit(
                        intPart(2).coerceIn(0, 1),
                        ex, ey, ez, block
                    )
                }
                "CHAT" -> {
                    // Manual build (v6.422.0): no drop-copy
                    // or joinToString on the chat path.
                    val sb = StringBuilder()
                    for (i in 3 until partCount) {
                        if (i > 3) sb.append(' ')
                        sb.append(part(i))
                    }
                    Msg.Chat(intPart(2), sanitizeChat(sb.toString()))
                }
                "BYE" -> Msg.Bye(intPart(2))
                "PING" -> Msg.Ping
                "PONG" -> Msg.Pong
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * EDIT wire value for a block id (v1.47.0): the signed-byte
     * face up to 255 (old peers unchanged), the id itself past
     * that (old peers drop the line, never disconnect).
     */
    fun wireBlock(block: Int): Int =
        if ((block >= 128 && block <= 255)) block - 256 else block

    /** Block id behind an EDIT wire value (see [wireBlock]). */
    fun normalizedBlock(wire: Int): Int =
        if (wire < 0) wire and 0xFF else wire

    fun encodeBytes(bytes: ByteArray?): String =
        if (bytes == null || bytes.isEmpty()) {
            ""
        } else {
            Base64.getEncoder().encodeToString(bytes)
        }

    fun decodeBytes(text: String): ByteArray? = try {
        // Pre-cap (v6.207.0): reject by encoded length
        // before allocating the decoded array; callers
        // already bound the result by MAX_WORLD_BYTES.
        if (text.isEmpty() ||
            text.length > MAX_WORLD_BYTES / 3 * 4 + 4
        ) {
            null
        } else {
            Base64.getDecoder().decode(text)
        }
    } catch (e: Exception) {
        null
    }
}

/** One remote player as drawn by the renderer. */
class RemotePlayer(
    val id: Int,
    @Volatile var name: String,
    @Volatile var dimension: Int = 0,
    @Volatile var xD: Double = 0.0,
    @Volatile var y: Float = 0f,
    @Volatile var zD: Double = 0.0,
    @Volatile var yaw: Float = 0f,
    @Volatile var lastSeenMs: Long = System.currentTimeMillis()
) {
    /** Float views of the Double position (v1.81.0);
     *  assignments sync the Double, like GameState. */
    var x: Float
        get() = xD.toFloat()
        set(v) { xD = v.toDouble() }
    var z: Float
        get() = zD.toFloat()
        set(v) { zD = v.toDouble() }
}

class LanSession(private val listener: (Event) -> Unit) {

    sealed class Event {
        object HostReady : Event()
        data class GuestReady(val id: Int) : Event()
        data class PeerJoined(val id: Int, val name: String) : Event()
        data class PeerLeft(val id: Int) : Event()
        data class WorldReceived(val world: LanProtocol.Msg.WorldMsg) : Event()
        data class PosReceived(val pos: LanProtocol.Msg.Pos) : Event()
        data class EditReceived(val edit: LanProtocol.Msg.Edit) : Event()
        data class ChatReceived(val id: Int, val text: String) : Event()
        data class Disconnected(val reason: String) : Event()
        data class Error(val message: String) : Event()
    }

    /** 0 = off, 1 = host, 2 = guest. */
    @Volatile var mode = 0
        private set
    @Volatile var myId = 0
        private set
    @Volatile var myName = "玩家"
        private set

    private class Conn(
        val socket: Socket,
        @Volatile var id: Int,
        @Volatile var name: String
    ) {
        val writer = BufferedWriter(
            OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)
        )
        @Volatile var lastSeenMs = System.currentTimeMillis()
        @Volatile var open = true

        fun send(line: String): Boolean {
            if (!open) return false
            return try {
                synchronized(writer) {
                    writer.write(line)
                    writer.write("\n")
                    writer.flush()
                }
                true
            } catch (e: Exception) {
                false
            }
        }

        fun close() {
            open = false
            try {
                socket.close()
            } catch (e: Exception) {
                // Already gone.
            }
        }
    }

    private val conns = ConcurrentHashMap<Int, Conn>()
    /** Accepted sockets not yet in [conns] (no HELLO yet). */
    private val pendingCount = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var worldProvider: (() -> LanProtocol.Msg.WorldMsg)? =
        null
    @Volatile private var heartbeatThread: Thread? = null

    val peerCount: Int get() = conns.size
    val isActive: Boolean get() = mode != 0

    fun startHost(
        name: String,
        provider: () -> LanProtocol.Msg.WorldMsg
    ) {
        stop(silent = true)
        myName = LanProtocol.sanitizeName(name)
        worldProvider = provider
        mode = 1
        myId = 1
        Thread({
            try {
                val server = ServerSocket(LanProtocol.PORT)
                serverSocket = server
                listener(Event.HostReady)
                startHeartbeat()
                while (mode == 1) {
                    val socket = try {
                        server.accept()
                    } catch (e: Exception) {
                        break
                    }
                    if (conns.size >= LanProtocol.MAX_GUESTS ||
                        pendingCount.get() >= LanProtocol.MAX_PENDING
                    ) {
                        try {
                            socket.close()
                        } catch (e: Exception) {
                            // Full room: refuse quietly.
                        }
                        continue
                    }
                    socket.tcpNoDelay = true
                    pendingCount.incrementAndGet()
                    val conn = Conn(socket, 0, "玩家")
                    Thread({ hostReadLoop(conn) }, "lan-guest").apply {
                        isDaemon = true
                        start()
                    }
                }
            } catch (e: Exception) {
                if (mode == 1) {
                    mode = 0
                    listener(
                        Event.Error(
                            "开房失败：端口被占用或网络不可用（${e.message}）"
                        )
                    )
                }
            }
        }, "lan-host").apply { isDaemon = true; start() }
    }

    fun join(ip: String, name: String) {
        stop(silent = true)
        myName = LanProtocol.sanitizeName(name)
        mode = 2
        myId = 0
        Thread({
            try {
                val socket = Socket()
                socket.connect(
                    InetSocketAddress(ip.trim(), LanProtocol.PORT), 5000
                )
                socket.tcpNoDelay = true
                val conn = Conn(socket, 1, "房主")
                conns[1] = conn
                conn.send(
                    LanProtocol.encode(LanProtocol.Msg.Hello(myName))
                )
                startHeartbeat()
                guestReadLoop(conn)
            } catch (e: Exception) {
                if (mode == 2) {
                    mode = 0
                    conns.clear()
                    listener(
                        Event.Disconnected(
                            "连接失败：检查 IP 是否正确、两台设备是否连着同一个 WiFi"
                        )
                    )
                }
            }
        }, "lan-join").apply { isDaemon = true; start() }
    }

    fun sendPos(
        dimension: Int, x: Double, y: Float, z: Double, yaw: Float
    ) {
        if (!isActive || myId == 0) return
        broadcast(
            LanProtocol.encode(
                LanProtocol.Msg.Pos(
                    myId, dimension, x.toFloat(), y,
                    z.toFloat(), yaw, x, z
                )
            ),
            exceptId = -1
        )
    }

    fun sendEdit(edit: LanProtocol.Msg.Edit) {
        if (!isActive) return
        broadcast(LanProtocol.encode(edit), exceptId = -1)
    }

    fun sendChat(text: String) {
        val clean = LanProtocol.sanitizeChat(text)
        if (!isActive || clean.isEmpty() || myId == 0) return
        broadcast(
            LanProtocol.encode(LanProtocol.Msg.Chat(myId, clean)),
            exceptId = -1
        )
    }

    fun stop(silent: Boolean = false) {
        val wasActive = isActive
        if (isActive && myId != 0) {
            broadcast(
                LanProtocol.encode(LanProtocol.Msg.Bye(myId)),
                exceptId = -1
            )
        }
        mode = 0
        myId = 0
        for ((_, conn) in conns) conn.close()
        conns.clear()
        try {
            serverSocket?.close()
        } catch (e: Exception) {
            // Already closed.
        }
        serverSocket = null
        heartbeatThread?.interrupt()
        heartbeatThread = null
        if (wasActive && !silent) {
            listener(Event.Disconnected("已断开联机"))
        }
    }

    private fun broadcast(line: String, exceptId: Int) {
        for ((id, conn) in conns) {
            if (id == exceptId) continue
            if (!conn.send(line)) conn.close()
        }
    }

    private fun startHeartbeat() {
        heartbeatThread?.interrupt()
        heartbeatThread = Thread({
            while (isActive) {
                try {
                    Thread.sleep(LanProtocol.PING_INTERVAL_MS)
                } catch (e: InterruptedException) {
                    break
                }
                if (!isActive) break
                val now = System.currentTimeMillis()
                for ((_, conn) in conns) {
                    if (LanProtocol.isTimedOut(conn.lastSeenMs, now)) {
                        conn.close()
                    } else {
                        conn.send(LanProtocol.encode(LanProtocol.Msg.Ping))
                    }
                }
            }
        }, "lan-heartbeat").apply { isDaemon = true; start() }
    }

    private fun nextGuestId(): Int {
        for (id in 2..(1 + LanProtocol.MAX_GUESTS)) {
            if (!conns.containsKey(id)) return id
        }
        return 0
    }

    private fun hostReadLoop(conn: Conn) {
        try {
            val reader = BufferedReader(
                InputStreamReader(conn.socket.getInputStream(), Charsets.UTF_8)
            )
            while (mode == 1 && conn.open) {
                val line = LanProtocol.readBoundedLine(reader) ?: break
                conn.lastSeenMs = System.currentTimeMillis()
                val msg = LanProtocol.decode(line) ?: continue
                when (msg) {
                    is LanProtocol.Msg.Hello -> {
                        val id = nextGuestId()
                        if (id == 0) break
                        conn.id = id
                        conn.name = msg.name
                        conns[id] = conn
                        conn.send(
                            LanProtocol.encode(
                                LanProtocol.Msg.Welcome(id)
                            )
                        )
                        val world = worldProvider?.invoke()
                        if (world != null) {
                            conn.send(LanProtocol.encode(world))
                        }
                        // Tell the newcomer who is already here.
                        conn.send(
                            LanProtocol.encode(
                                LanProtocol.Msg.Join(1, myName)
                            )
                        )
                        for ((otherId, other) in conns) {
                            if (otherId != id) {
                                conn.send(
                                    LanProtocol.encode(
                                        LanProtocol.Msg.Join(
                                            otherId, other.name
                                        )
                                    )
                                )
                            }
                        }
                        broadcast(
                            LanProtocol.encode(
                                LanProtocol.Msg.Join(id, msg.name)
                            ),
                            exceptId = id
                        )
                        listener(Event.PeerJoined(id, msg.name))
                    }
                    is LanProtocol.Msg.Pos -> {
                        if (conn.id != 0) {
                            val relay = msg.copy(id = conn.id)
                            broadcast(LanProtocol.encode(relay), conn.id)
                            listener(Event.PosReceived(relay))
                        }
                    }
                    is LanProtocol.Msg.Edit -> {
                        broadcast(LanProtocol.encode(msg), conn.id)
                        listener(Event.EditReceived(msg))
                    }
                    is LanProtocol.Msg.Chat -> {
                        if (conn.id != 0) {
                            val relay = msg.copy(id = conn.id)
                            broadcast(LanProtocol.encode(relay), conn.id)
                            listener(Event.ChatReceived(conn.id, msg.text))
                        }
                    }
                    LanProtocol.Msg.Ping ->
                        conn.send(LanProtocol.encode(LanProtocol.Msg.Pong))
                    is LanProtocol.Msg.Bye -> break
                    else -> Unit
                }
            }
        } catch (e: Exception) {
            // Guest vanished; cleanup below.
        } finally {
            pendingCount.decrementAndGet()
            val id = conn.id
            conn.close()
            if (id != 0 && conns.remove(id) != null && mode == 1) {
                broadcast(
                    LanProtocol.encode(LanProtocol.Msg.Leave(id)),
                    exceptId = -1
                )
                listener(Event.PeerLeft(id))
            }
        }
    }

    private fun guestReadLoop(conn: Conn) {
        var welcomed = false
        try {
            val reader = BufferedReader(
                InputStreamReader(conn.socket.getInputStream(), Charsets.UTF_8)
            )
            while (mode == 2 && conn.open) {
                val line = LanProtocol.readBoundedLine(reader) ?: break
                conn.lastSeenMs = System.currentTimeMillis()
                val msg = LanProtocol.decode(line) ?: continue
                when (msg) {
                    is LanProtocol.Msg.Welcome -> {
                        myId = msg.id
                        welcomed = true
                        listener(Event.GuestReady(msg.id))
                    }
                    is LanProtocol.Msg.WorldMsg ->
                        listener(Event.WorldReceived(msg))
                    is LanProtocol.Msg.Join ->
                        listener(Event.PeerJoined(msg.id, msg.name))
                    is LanProtocol.Msg.Leave ->
                        listener(Event.PeerLeft(msg.id))
                    is LanProtocol.Msg.Pos ->
                        listener(Event.PosReceived(msg))
                    is LanProtocol.Msg.Edit ->
                        listener(Event.EditReceived(msg))
                    is LanProtocol.Msg.Chat ->
                        listener(Event.ChatReceived(msg.id, msg.text))
                    LanProtocol.Msg.Ping ->
                        conn.send(LanProtocol.encode(LanProtocol.Msg.Pong))
                    is LanProtocol.Msg.Bye -> {
                        if (mode == 2) {
                            mode = 0
                            conns.clear()
                            listener(
                                Event.Disconnected(
                                    "房主已退出，已回到自己的存档"
                                )
                            )
                        }
                        return
                    }
                    else -> Unit
                }
            }
        } catch (e: Exception) {
            // Connection dropped; handled below.
        }
        if (mode == 2) {
            mode = 0
            conns.clear()
            listener(
                Event.Disconnected(
                    if (welcomed) {
                        "与房主的连接已断开，已回到自己的存档"
                    } else {
                        "连接失败：检查 IP 是否正确、两台设备是否连着同一个 WiFi"
                    }
                )
            )
        }
    }
}
