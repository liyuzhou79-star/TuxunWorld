package com.tuxunworld.android

/**
 * Crash-log text rules (v1.14.0), pure logic so they are unit
 * tested. The activity owns the file; this object only decides how
 * much text is kept and shown.
 */
object CrashLog {
    /** crash.log never grows past this; oldest entries are dropped. */
    const val MAX_BYTES = 256 * 1024

    /** Most text shown in the settings viewer (tail of the file). */
    const val MAX_VIEW_CHARS = 64 * 1024

    /**
     * Append [entry] to [existing], keeping at most [MAX_BYTES]
     * characters of the newest text. Truncation cuts at an entry
     * boundary ("=== ") when one is nearby so the kept log never
     * starts mid-stack-trace.
     */
    fun appendCapped(existing: String, entry: String): String {
        // Tail build (v6.486.0): only the kept
        // tail is allocated, no full combined
        // copy before truncation; the entry
        // boundary search reads across the seam.
        val total = existing.length + entry.length
        if (total <= MAX_BYTES) return existing + entry
        var cut = total - MAX_BYTES
        fun charAt(i: Int): Char =
            if (i < existing.length) existing[i]
            else entry[i - existing.length]
        var boundary = -1
        var i = cut
        val limit = minOf(total - 5, cut + 8191)
        while (i <= limit) {
            if (charAt(i) == '\n' &&
                charAt(i + 1) == '=' &&
                charAt(i + 2) == '=' &&
                charAt(i + 3) == '=' &&
                charAt(i + 4) == ' '
            ) {
                boundary = i
                break
            }
            i++
        }
        if (boundary >= 0) cut = boundary + 1
        val sb = StringBuilder(total - cut)
        if (cut < existing.length) {
            sb.append(existing, cut, existing.length)
        }
        sb.append(
            entry,
            maxOf(0, cut - existing.length),
            entry.length
        )
        return sb.toString()
    }

    /** Tail of [text] for display, with a marker when truncated. */
    fun viewText(text: String): String {
        if (text.isBlank()) return "暂无崩溃日志。"
        if (text.length <= MAX_VIEW_CHARS) return text
        // Tail build (v6.486.0): one presized
        // builder, no tail substring copy.
        val sb = StringBuilder(MAX_VIEW_CHARS + 32)
        sb.append("（日志较长，只显示最后部分）\n")
        sb.append(
            text,
            text.length - MAX_VIEW_CHARS,
            text.length
        )
        return sb.toString()
    }


    /** True when crash.log grew since last seen: a new crash to copy. */
    fun shouldAutoCopy(lastSeenBytes: Long, currentBytes: Long): Boolean =
        currentBytes > 0L && currentBytes > lastSeenBytes

    /**
     * One crash entry: version, device, system, thread, recent
     * action breadcrumbs and the stack. No save contents, seeds,
     * precise coordinates or account data ever go in.
     */
    fun formatEntry(
        dateText: String,
        versionName: String,
        device: String,
        system: String,
        threadName: String,
        breadcrumbs: List<String>,
        stack: String
    ): String {
        val crumbs = if (breadcrumbs.isEmpty()) {
            "（无）"
        } else {
            // Manual build (v6.418.0): no joinToString
            // lambda on the crash path, same text.
            val sb = StringBuilder()
            for ((i, crumb) in breadcrumbs.withIndex()) {
                if (i > 0) sb.append(" > ")
                sb.append(crumb)
            }
            sb.toString()
        }
        return "\n=== " + dateText + " thread=" + threadName + " ===\n" +
            "版本：" + versionName + "\n" +
            "设备：" + device + "\n" +
            "系统：" + system + "\n" +
            "最近操作：" + crumbs + "\n" +
            stack + "\n"
    }

    /** One-line summary for the settings row. */
    fun summary(byteCount: Long): String = when {
        byteCount <= 0L -> "暂无记录"
        byteCount < 1024L -> "$byteCount B"
        else -> String.format("%.1f KB", byteCount / 1024f)
    }
}

/** Recent-action breadcrumbs for crash reports (v1.19.0 hotfix).
 *  Action names only — never save contents, seeds, precise
 *  coordinates or account data. */
object Breadcrumbs {
    const val MAX = 30
    private val items = ArrayDeque<String>()

    @Synchronized
    fun add(action: String) {
        if (action.isBlank()) return
        items.addLast(action.take(48))
        while (items.size > MAX) items.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<String> = items.toList()

    @Synchronized
    fun clear() = items.clear()
}
