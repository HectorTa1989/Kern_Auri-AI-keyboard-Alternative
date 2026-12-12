package com.kern.core.net

/**
 * Incremental server-sent-events reader. Feed it decoded text in any chunk sizes; it returns the data payload of each
 * event that has been completed by a blank line. Lines end with LF, CRLF or CR. Comment lines and unknown fields are
 * ignored; several `data:` lines in one event are joined with a newline. An event cut off by the end of the stream is
 * dropped, as the SSE specification says.
 */
class SseParser {
    private val line = StringBuilder()
    private val data = ArrayList<String>()
    private var lastWasCr = false

    fun feed(chunk: String): List<String> {
        val out = ArrayList<String>()
        for (c in chunk) {
            if (c == '\n' && lastWasCr) { lastWasCr = false; continue }
            lastWasCr = c == '\r'
            if (c == '\n' || c == '\r') { endLine(out); continue }
            line.append(c)
        }
        return out
    }

    private fun endLine(out: MutableList<String>) {
        val l = line.toString()
        line.setLength(0)
        if (l.isEmpty()) {
            if (data.isNotEmpty()) { out.add(data.joinToString("\n")); data.clear() }
            return
        }
        if (l.startsWith(":")) return
        val i = l.indexOf(':')
        val name = if (i < 0) l else l.substring(0, i)
        var value = if (i < 0) "" else l.substring(i + 1)
        if (value.startsWith(" ")) value = value.substring(1)
        if (name == "data") data.add(value)
    }
}
