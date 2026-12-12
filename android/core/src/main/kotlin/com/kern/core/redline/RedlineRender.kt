package com.kern.core.redline

/** One run of text in the redline sheet and how to draw it. */
data class Segment(val text: String, val kind: Kind, val hunk: Int = -1) {
    /** PLAIN unchanged; DELETED proposed removal (struck); INSERTED proposed addition (underlined); SETTLED accepted, now plain. */
    enum class Kind { PLAIN, DELETED, INSERTED, SETTLED }
}

object RedlineRender {
    /** The original text interleaved with each hunk's markup, in order. Concatenating PLAIN, DELETED and SETTLED... see [finalText]. */
    fun segments(s: RedlineSession): List<Segment> {
        val toks = Redline.tokenize(s.target.original)
        val out = ArrayList<Segment>()
        var pos = 0
        fun plain(upTo: Int) { if (upTo > pos) { out.add(Segment(toks.subList(pos, upTo).joinToString(""), Segment.Kind.PLAIN)); pos = upTo } }
        s.hunks.forEachIndexed { i, h ->
            plain(h.at)
            if (s.isAccepted(i)) { if (h.ins.isNotEmpty()) out.add(Segment(h.ins, Segment.Kind.SETTLED, i)) }
            else {
                if (h.del.isNotEmpty()) out.add(Segment(h.del, Segment.Kind.DELETED, i))
                if (h.ins.isNotEmpty()) out.add(Segment(h.ins, Segment.Kind.INSERTED, i))
            }
            pos = h.at + h.delCount
        }
        plain(toks.size)
        return out
    }

    /** What the field would contain if the person applied the primary action right now, as the sheet previews it. */
    fun preview(s: RedlineSession): String = s.primaryText()
}
