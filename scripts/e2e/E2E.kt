// End-to-end check across the real boundary: the dev gateway (Node) over real HTTP, driven by the real Kotlin client,
// tool flow, ledger and redline session. Run by scripts/e2e.sh, which starts the gateway first.
import com.kern.core.field.FakeFieldForE2E
import com.kern.core.field.FieldKind
import com.kern.core.keyboard.MemoryTextStore
import com.kern.core.keyboard.Tone
import com.kern.core.ledger.Ledger
import com.kern.core.net.*
import com.kern.core.redline.CommitResult
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

var failures = 0
fun check(ok: Boolean, what: String) { println((if (ok) "ok   " else "FAIL ") + what); if (!ok) failures++ }

fun main(args: Array<String>) {
    val base = args[0]
    val client = GatewayClient(base, "android", "e2e", "en-US", Attestation { mapOf("deviceHint" to "e2e-device") })
    val ledger = Ledger(MemoryTextStore(), { System.currentTimeMillis() })
    val bg = Executors.newSingleThreadExecutor()
    val mainQueue = LinkedBlockingQueue<() -> Unit>()
    val flow = ToolFlow(ledger, client, { bg.execute(it) }, { mainQueue.add(it) })
    val kind = FieldKind.from(FieldKind.TYPE_CLASS_TEXT, 0)

    /** Runs a tool and waits for its final state, draining the "main thread" queue like a Handler would. */
    fun run(tool: Tool, text: String, cursor: Int, tone: Tone = Tone.TIDY, lang: String? = null): Pair<ToolState, FakeFieldForE2E> {
        val field = FakeFieldForE2E(text, cursor)
        var last: ToolState = ToolState.Idle
        val done = java.util.concurrent.atomic.AtomicBoolean(false)
        flow.run(tool, field, kind, tone, lang) { s -> last = s; if (s !is ToolState.Waiting) done.set(true) }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!done.get() && System.nanoTime() < deadline) mainQueue.poll(50, TimeUnit.MILLISECONDS)?.invoke()
        return last to field
    }

    // 1. fix, applied to the field
    val (s1, f1) = run(Tool.FIX, "Intro line\nhey sara, i wanted to follow up on the the proposal\nOutro", 30)
    check(s1 is ToolState.Redline, "fix returns a redline")
    if (s1 is ToolState.Redline) {
        check(s1.session.hunks.size >= 2, "fix found several separate changes (${s1.session.hunks.size})")
        check(ToolFlow.matchEdges("x", "y") == "y", "edge helper works")
        check(flow.apply(f1) == CommitResult.OK, "applying the redline succeeds")
        check(f1.text == "Intro line\nHey sara, I wanted to follow up on the proposal\nOutro", "the field now holds the fixed paragraph only (got: ${f1.text.replace("\n", "|")})")
    }

    // 2. choosing one hunk applies only that one
    val (s2, f2) = run(Tool.FIX, "i think teh plan is god", 5)
    if (s2 is ToolState.Redline) { s2.session.toggle(0); flow.apply(f2); check(f2.text.startsWith("I think teh"), "only the chosen change applied (${f2.text})") } else check(false, "second fix returned a redline")

    // 3. rephrase with tones, translate, continue
    val (s3, _) = run(Tool.REPHRASE, "it is really very good", 2, Tone.TIGHT)
    check(s3 is ToolState.Redline && s3.session.primaryText() == "It is good", "tight tone shortens (${(s3 as? ToolState.Redline)?.session?.primaryText()})")
    val (s4, f4) = run(Tool.TRANSLATE, "hello world", 3, lang = "vi")
    check(s4 is ToolState.Replacement, "translate gives a replacement"); flow.apply(f4); check(f4.text == "[Vietnamese] hello world", "translation replaced the text (${f4.text})")
    val (s5, f5) = run(Tool.CONTINUE, "Thanks for your help.", 21)
    check(s5 is ToolState.Redline, "continue gives one insertion"); flow.apply(f5); check(f5.text == "Thanks for your help. Let me know if you need anything else.", "continuation appended (${f5.text})")

    // 4. unicode survives the round trip, and 'no changes' is reported
    val vi = "Xin chào các bạn 👋 日本語"
    val (s6, _) = run(Tool.FIX, vi, 3)
    check(s6 is ToolState.Message && s6.text == "Looks good. No changes needed.", "unchanged unicode text reports no changes (${s6})")

    // 5. a text with a typo and emoji
    val (s7, f7) = run(Tool.FIX, "caf\u00E9 \uD83D\uDE00 teh plan", 4)
    if (s7 is ToolState.Redline) { flow.apply(f7); check(f7.text == "Caf\u00E9 \uD83D\uDE00 the plan", "emoji and accents survive a fix and the sentence start is capitalised (${f7.text})") } else check(false, "unicode fix returned a redline ($s7)")

    // 6. cancelling a slow stream, through the tool flow (so the ledger sees it)
    val longText = "teh ".repeat(400).trim().take(1900)
    run { val f = FakeFieldForE2E(longText, 5); flow.run(Tool.FIX, f, kind, Tone.TIDY, null) { } }
    Thread.sleep(250); val t0 = System.nanoTime(); flow.cancel()
    var sawCancelled = false
    while (System.nanoTime() - t0 < TimeUnit.SECONDS.toNanos(6) && !sawCancelled) { mainQueue.poll(50, TimeUnit.MILLISECONDS)?.invoke(); sawCancelled = ledger.recent(1).firstOrNull()?.outcome == "cancelled" }
    check(sawCancelled, "cancelling a live request is recorded as cancelled")
    check((System.nanoTime() - t0) / 1_000_000 < 3000, "...and the client let go quickly (${(System.nanoTime() - t0) / 1_000_000} ms)")
    check(flow.state == ToolState.Idle, "...and the flow is idle again")

    // 7. the quota (the script starts the gateway with a small daily limit) and its message
    var quotaMessage: String? = null
    repeat(12) { if (quotaMessage == null) { val (s, _) = run(Tool.FIX, "hello there", 3); if (s is ToolState.Message && s.text.contains("free allowance")) quotaMessage = s.text } }
    check(quotaMessage == "You've used today's free allowance. It resets at midnight.", "the daily limit stops requests with the right message")

    // 8. the ledger recorded everything, before and after
    val entries = ledger.recent(100)
    check(entries.size >= 8 && entries.none { it.outcome == "sent" }, "every request has a finished ledger entry (${entries.size}, outcomes ${entries.map { it.outcome }.toSet()})")
    check(entries.any { it.outcome == "quota" } && entries.any { it.outcome == "cancelled" }, "quota and cancellation were recorded")
    check(entries.first { it.task == "translate" }.sentText == "hello world", "the exact text sent was kept")

    // 9. nobody home
    val dead = GatewayClient("http://127.0.0.1:1", "android", "e2e", "en-US", Attestation { emptyMap() }, connectTimeoutMs = 1500)
    val de = try { dead.transform(TransformRequest("fix", "x")); null } catch (x: GatewayException) { x }
    check(de?.code == "network" && de.sent == false, "an unreachable gateway means the text was not sent")

    bg.shutdownNow()
    println(if (failures == 0) "E2E PASSED" else "E2E FAILED: $failures")
    System.exit(if (failures == 0) 0 else 1)
}
