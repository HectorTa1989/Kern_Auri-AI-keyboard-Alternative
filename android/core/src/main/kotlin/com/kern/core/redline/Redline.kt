package com.kern.core.redline

import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale

data class Hunk(val at: Int, val delCount: Int, val del: String, val ins: String)
data class RedlineResult(val hunks: List<Hunk>, val heavy: Boolean)

/**
 * Implements spec/redline/README.md. Pure Kotlin on the JVM; on Android java.text.BreakIterator is ICU-backed.
 * The three implementations (this, Swift, Node reference) must agree on spec/vectors/redline-*.json.
 */
object Redline {
    private enum class Cls { CJK, SPACE, WORD, OTHER }

    private val joiners = setOf("'", "\u2019", "-")

    fun normalize(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)

    private fun inR(c: Int, lo: Int, hi: Int) = c in lo..hi

    private fun isCjk(c: Int) = inR(c, 0x3400, 0x4DBF) || inR(c, 0x4E00, 0x9FFF) || inR(c, 0xF900, 0xFAFF) ||
        inR(c, 0x20000, 0x2A6DF) || inR(c, 0x3040, 0x30FF)

    private fun isSpace(c: Int) = inR(c, 9, 13) || c == 0x20 || c == 0x85 || c == 0xA0 || c == 0x1680 ||
        inR(c, 0x2000, 0x200A) || c == 0x2028 || c == 0x2029 || c == 0x202F || c == 0x205F || c == 0x3000

    private val wordTypes = setOf(
        Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.TITLECASE_LETTER, Character.MODIFIER_LETTER,
        Character.OTHER_LETTER, Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER,
        Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK,
    ).map { it.toInt() }.toSet()

    private fun classify(cluster: String): Cls {
        val cp = cluster.codePointAt(0)
        return when {
            isCjk(cp) -> Cls.CJK
            isSpace(cp) -> Cls.SPACE
            Character.getType(cp) in wordTypes -> Cls.WORD
            else -> Cls.OTHER
        }
    }

    private fun clusters(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val bi = BreakIterator.getCharacterInstance(Locale.ROOT)
        bi.setText(text)
        val out = ArrayList<String>()
        var start = bi.first()
        var end = bi.next()
        while (end != BreakIterator.DONE) { out.add(text.substring(start, end)); start = end; end = bi.next() }
        return out
    }

    fun tokenize(text: String): List<String> {
        val cl = clusters(normalize(text))
        val tokens = ArrayList<String>()
        var cur: StringBuilder? = null
        var curCls: Cls? = null
        var lastWord = false
        fun flush() { cur?.let { tokens.add(it.toString()) }; cur = null; curCls = null }
        for (k in cl.indices) {
            val c = cl[k]
            val cls = classify(c)
            if (cls == Cls.CJK || cls == Cls.OTHER) {
                if (c in joiners && curCls == Cls.WORD && lastWord && k + 1 < cl.size && classify(cl[k + 1]) == Cls.WORD) {
                    cur!!.append(c); lastWord = false; continue
                }
                flush(); tokens.add(c); continue
            }
            if (cur != null && curCls == cls) { cur!!.append(c); lastWord = cls == Cls.WORD }
            else { flush(); cur = StringBuilder(c); curCls = cls; lastWord = cls == Cls.WORD }
        }
        flush()
        return tokens
    }

    private fun isSpaceToken(t: String) = classify(t) == Cls.SPACE

    private enum class Op { EQ, DEL, INS }
    private class Step(val op: Op, val tok: String)

    private fun diffOps(a: List<String>, b: List<String>): List<Step> {
        val n = a.size
        val m = b.size
        val l = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0)
            l[i][j] = if (a[i] == b[j]) l[i + 1][j + 1] + 1 else maxOf(l[i + 1][j], l[i][j + 1])
        val ops = ArrayList<Step>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> { ops.add(Step(Op.EQ, a[i])); i++; j++ }
                l[i + 1][j] >= l[i][j + 1] -> { ops.add(Step(Op.DEL, a[i])); i++ }
                else -> { ops.add(Step(Op.INS, b[j])); j++ }
            }
        }
        while (i < n) ops.add(Step(Op.DEL, a[i++]))
        while (j < m) ops.add(Step(Op.INS, b[j++]))
        return ops
    }

    private class Run(val at: Int) { val del = ArrayList<String>(); val ins = ArrayList<String>() }

    fun diff(original: String, revised: String): RedlineResult {
        val a = tokenize(original)
        val b = tokenize(revised)
        val ops = diffOps(a, b)
        val runs = ArrayList<Run>()
        var oi = 0
        var run: Run? = null
        for (s in ops) {
            if (s.op == Op.EQ) { run = null; oi++; continue }
            if (run == null) { run = Run(oi); runs.add(run) }
            if (s.op == Op.DEL) { run.del.add(s.tok); oi++ } else run.ins.add(s.tok)
        }
        val hunks = ArrayList<Hunk>()
        for (r in runs) {
            val last = hunks.lastOrNull()
            if (last != null) {
                val gap = a.subList(last.at + last.delCount, r.at)
                if (gap.size == 1 && isSpaceToken(gap[0])) {
                    hunks[hunks.size - 1] = Hunk(
                        last.at, last.delCount + 1 + r.del.size,
                        last.del + gap[0] + r.del.joinToString(""), last.ins + gap[0] + r.ins.joinToString(""),
                    )
                    continue
                }
            }
            hunks.add(Hunk(r.at, r.del.size, r.del.joinToString(""), r.ins.joinToString("")))
        }
        val na = a.count { !isSpaceToken(it) }
        val nb = b.count { !isSpaceToken(it) }
        val changed = ops.count { it.op != Op.EQ && !isSpaceToken(it.tok) }
        val heavy = na > 0 && nb > 0 && maxOf(na, nb) >= 4 && changed * 2 > na + nb
        return RedlineResult(hunks, heavy)
    }

    /** Applies the hunks whose index is in [accepted]; the others keep the original text. */
    fun apply(original: String, hunks: List<Hunk>, accepted: Set<Int>): String {
        val toks = tokenize(original)
        val out = StringBuilder()
        var pos = 0
        hunks.forEachIndexed { k, h ->
            for (t in pos until h.at) out.append(toks[t])
            out.append(if (k in accepted) h.ins else h.del)
            pos = h.at + h.delCount
        }
        for (t in pos until toks.size) out.append(toks[t])
        return out.toString()
    }
}
