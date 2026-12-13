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
        val combined = existing + entry
        if (combined.length <= MAX_BYTES) return combined
        var cut = combined.length - MAX_BYTES
        val boundary = combined.indexOf("\n=== ", cut)
        if (boundary >= 0 && boundary - cut < 8192) cut = boundary + 1
        return combined.substring(cut)
    }

    /** Tail of [text] for display, with a marker when truncated. */
    fun viewText(text: String): String {
        if (text.isBlank()) return "暂无崩溃日志。"
        if (text.length <= MAX_VIEW_CHARS) return text
        return "（日志较长，只显示最后部分）\n" +
            text.substring(text.length - MAX_VIEW_CHARS)
    }

    /** One-line summary for the settings row. */
    fun summary(byteCount: Long): String = when {
        byteCount <= 0L -> "暂无记录"
        byteCount < 1024L -> "$byteCount B"
        else -> String.format("%.1f KB", byteCount / 1024f)
    }
}
