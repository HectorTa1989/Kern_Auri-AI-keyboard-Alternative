package com.kern.core.net

import com.kern.core.field.Capture
import com.kern.core.field.FieldAccess
import com.kern.core.field.FieldKind
import com.kern.core.field.Target
import com.kern.core.field.TextContext
import com.kern.core.keyboard.Tone
import com.kern.core.ledger.Ledger
import com.kern.core.redline.CommitResult
import com.kern.core.redline.RedlineSession
import com.kern.core.redline.ReplaceSession

/** What [GatewayClient] offers the flow. A fake in tests. */
interface GatewayPort { fun transform(req: TransformRequest, cancel: Cancel, onEvent: (TransformEvent) -> Unit): TransformResult }

enum class Tool(val task: String) { FIX("fix"), REPHRASE("rephrase"), TRANSLATE("translate"), CONTINUE("continue") }

sealed interface ToolState {
    data object Idle : ToolState
    data class Waiting(val tool: Tool, val original: String) : ToolState
    data class Redline(val tool: Tool, val session: RedlineSession) : ToolState
    data class Replacement(val session: ReplaceSession) : ToolState
    data class Message(val text: String) : ToolState
}

/**
 * Runs one writing tool at a time: capture the text, write the ledger entry BEFORE anything leaves the device, call the
 * gateway off the main thread, ignore the answer if the person has moved on, and turn it into a redline or a replacement.
 * [background] and [main] are how work is moved between threads (an executor and a Handler on Android, inline in tests).
 */
class ToolFlow(
    private val ledger: Ledger,
    private val gateway: GatewayPort,
    private val background: (() -> Unit) -> Unit,
    private val main: (() -> Unit) -> Unit,
) {
    var state: ToolState = ToolState.Idle
        private set
    private var generation = 0
    private var cancel: Cancel? = null

    fun cancel() { generation++; cancel?.cancel(); cancel = null; state = ToolState.Idle }

    /** Starts [tool] on whatever the field holds. [onState] is called on the main thread with every state change. */
    fun run(tool: Tool, field: FieldAccess, kind: FieldKind, tone: Tone, languageCode: String?, onState: (ToolState) -> Unit) {
        cancel()
        fun set(s: ToolState) { state = s; onState(s) }
        if (kind.isPrivate) { set(ToolState.Message("AI is off in password fields.")); return }
        val target = when (val c = TextContext.capture(field)) {
            is Capture.Empty -> { set(ToolState.Message("Nothing to work on yet. Type or select some text.")); return }
            is Capture.TooLong -> { set(ToolState.Message(UserMessages.forCode("too_long"))); return }
            is Capture.Ok -> c.target
        }
        val request = TransformRequest(
            task = tool.task, text = target.original,
            style = if (tool == Tool.REPHRASE) tone.rephraseStyle ?: "clearer" else null,
            targetLang = if (tool == Tool.TRANSLATE) languageCode ?: "en" else null,
            before = target.contextBefore.ifEmpty { null }, after = target.contextAfter.ifEmpty { null },
        )
        val hasContext = request.before != null || request.after != null
        val id = ledger.begin(tool.task, target.original.codePointCount(0, target.original.length), hasContext, false, target.original)
        val myGen = ++generation
        val myCancel = Cancel().also { cancel = it }
        set(ToolState.Waiting(tool, target.original))
        background {
            try {
                val result = gateway.transform(request, myCancel) {}
                main {
                    if (myGen != generation) { ledger.finish(id, "cancelled"); return@main }
                    ledger.finish(id, "ok")
                    set(build(tool, target, result.text))
                }
            } catch (e: GatewayException) {
                main {
                    ledger.finish(id, e.code)
                    if (myGen == generation && e.code != "cancelled") set(ToolState.Message(e.userMessage))
                }
            } catch (e: Exception) {
                // Anything unexpected must still end the waiting state. Never inspect or log the error: it can echo the text.
                main {
                    ledger.finish(id, "provider")
                    if (myGen == generation) set(ToolState.Message(UserMessages.forCode("provider")))
                }
            }
        }
    }

    private fun build(tool: Tool, target: Target, raw: String): ToolState {
        val text = matchEdges(target.original, raw)
        if (text.isBlank()) return ToolState.Message(UserMessages.forCode("provider"))
        return when (tool) {
            Tool.TRANSLATE -> ToolState.Replacement(ReplaceSession(target, text))
            Tool.CONTINUE -> {
                val joiner = if (target.original.last().isWhitespace() || text.first().isWhitespace()) "" else " "
                ToolState.Redline(tool, RedlineSession(target, target.original + joiner + text.trim()))
            }
            else -> {
                val s = RedlineSession(target, text)
                if (s.unchanged) ToolState.Message(if (tool == Tool.FIX) "Looks good. No changes needed." else "That already reads that way.") else ToolState.Redline(tool, s)
            }
        }
    }

    /** Puts the current proposal into the field. Returns null when there is nothing to apply. */
    fun apply(field: FieldAccess): CommitResult? = when (val s = state) {
        is ToolState.Redline -> s.session.commit(field)
        is ToolState.Replacement -> s.session.commit(field)
        else -> null
    }

    companion object {
        /** Models often add or drop surrounding whitespace. Keep the original's exactly and take only the words from the result. */
        fun matchEdges(original: String, result: String): String {
            val lead = original.takeWhile { it.isWhitespace() }
            val trail = original.takeLastWhile { it.isWhitespace() }
            return lead + result.trim() + trail
        }
    }
}
