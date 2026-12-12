package com.kern.core.redline

import com.kern.core.field.FieldAccess
import com.kern.core.field.Target
import com.kern.core.field.TextContext

enum class CommitResult { OK, TEXT_CHANGED }

/**
 * The state behind the redline sheet: the proposed change, which hunks the person accepted, and the one commit.
 * Tapping a mark toggles it; the primary button applies everything when nothing was chosen individually,
 * otherwise just the chosen hunks.
 */
class RedlineSession(val target: Target, revised: String) {
    val result: RedlineResult = Redline.diff(target.original, revised)
    val hunks: List<Hunk> get() = result.hunks
    val heavy: Boolean get() = result.heavy
    val unchanged: Boolean get() = hunks.isEmpty()
    private val accepted = sortedSetOf<Int>()

    fun toggle(i: Int) { if (i in hunks.indices) { if (!accepted.add(i)) accepted.remove(i) } }
    fun isAccepted(i: Int) = i in accepted
    val acceptedCount: Int get() = accepted.size

    fun primaryLabel(): String = if (accepted.isEmpty()) "Accept all" else "Apply ${accepted.size}"
    fun primaryText(): String = Redline.apply(target.original, hunks, if (accepted.isEmpty()) hunks.indices.toSet() else accepted)

    fun commit(field: FieldAccess): CommitResult =
        if (TextContext.commit(field, target, primaryText())) CommitResult.OK else CommitResult.TEXT_CHANGED
}

/** For translation: a replacement, not a redline. Shows the result with the original beneath it. */
class ReplaceSession(val target: Target, val replacement: String) {
    fun commit(field: FieldAccess): CommitResult =
        if (TextContext.commit(field, target, replacement)) CommitResult.OK else CommitResult.TEXT_CHANGED
}
