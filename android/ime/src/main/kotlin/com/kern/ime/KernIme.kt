package com.kern.ime

import android.content.ClipboardManager
import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.kern.core.AppContainer
import com.kern.core.KernContainerOwner
import com.kern.core.clipboard.ClipboardHistory
import com.kern.core.field.FieldKind
import com.kern.core.field.ReturnAction
import com.kern.core.keyboard.*
import com.kern.core.layout.Layouts
import com.kern.core.ledger.Ledger
import com.kern.core.net.*
import com.kern.core.redline.CommitResult
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The Kern keyboard. It wires the views to the controller and the tool flow, and owns the things that need an Android
 * context: the input connection, haptics, the clipboard and the files. All typing behaviour lives in core.
 * Typing needs no permission and no network; the tools need the gateway address set in Kern's settings.
 */
class KernIme : InputMethodService() {
    private lateinit var settings: KernSettings
    private lateinit var theme: Theme
    private lateinit var controller: KeyboardController
    private lateinit var keyboard: KeyboardView
    private lateinit var strip: StripView
    private lateinit var toneStrip: ToneStripView
    private lateinit var toolRow: ToolRowView
    private lateinit var sheet: SheetView
    private lateinit var tools: LinearLayout
    private lateinit var user: UserDictionary
    private lateinit var ledger: Ledger
    private lateinit var flow: ToolFlow
    private val clipboard = ClipboardHistory()
    private val main = Handler(Looper.getMainLooper())
    private val background = Executors.newSingleThreadExecutor()
    private var info: EditorInfo? = null
    private var ownEditUntil = 0L
    private var suggestions: List<Suggestion> = emptyList()
    private var gateway: GatewayClient? = null
    private var gatewayUrl = ""

    private val container: AppContainer? get() = (application as? KernContainerOwner)?.container

    private val field = InputConnectionField({ currentInputConnection }, { info?.inputType ?: 0 })

    private val host = object : KeyboardHost {
        override val field get() = this@KernIme.field
        override fun returnKey(action: ReturnAction) {
            ownEdit()
            val code = FieldKind.editorActionCode(action)
            if (code != null) currentInputConnection?.performEditorAction(code) else currentInputConnection?.commitText("\n", 1)
        }
        override fun switchKeyboard() {
            if (Build.VERSION.SDK_INT >= 28) switchToNextInputMethod(false)
            else (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        override fun redraw() { keyboard.layoutChanged() }
        override fun suggestionsChanged(list: List<Suggestion>) { suggestions = list; refreshStrip() }
        override fun feedback(f: Feedback) {
            val level = settings.haptics
            if (level > 0) keyboard.performHapticFeedback(if (level >= 2 || f == Feedback.SPECIAL) HapticFeedbackConstants.VIRTUAL_KEY else HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    override fun onCreate() {
        super.onCreate()
        settings = KernSettings(this)
        theme = Theme(this)
        val dir = filesDir
        user = UserDictionary(FileTextStore(File(dir, "user_words.tsv")))
        ledger = Ledger(FileTextStore(File(dir, "ledger.jsonl")), storeExactText = settings.keepExactText)
        val words = assets.open("en-dev-words.tsv").bufferedReader().useLines { Dictionaries.words(it) }
        val bigrams = assets.open("en-dev-bigrams.tsv").bufferedReader().useLines { Dictionaries.bigrams(it) }
        controller = KeyboardController(Layouts.all, host, Suggester(words, user, bigrams), user)
        flow = ToolFlow(ledger, DelayedGateway { gatewayOrNull() }, { background.execute(it) }, { main.post(it) })
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).addPrimaryClipChangedListener { captureClipboard() }
    }

    private fun gatewayOrNull(): GatewayClient? {
        val url = settings.gatewayUrl
        if (url.isBlank()) return null
        if (gateway == null || url != gatewayUrl) {
            gatewayUrl = url
            val version = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "0" } catch (e: Exception) { "0" }
            gateway = GatewayClient(url, "android", version, Locale.getDefault().toLanguageTag(), Attestation { mapOf("deviceHint" to settings.deviceHint) })
        }
        return gateway
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        theme = Theme(this)
        keyboard = KeyboardView(this, theme, { controller }, container?.latency)
        keyboard.hapticLevel = { settings.haptics }
        strip = StripView(this, theme).apply { toolsOpen = settings.toolsOpen; onTap = ::onStripTap; onToggleTools = ::toggleTools }
        toneStrip = ToneStripView(this, theme).apply { selected = Tone.byId(settings.tone); onTone = { settings.tone = it.id } }
        toolRow = ToolRowView(this, theme).apply { onTool = ::onTool }
        sheet = SheetView(this, theme).apply { onApply = ::onSheetApply; onReject = ::onSheetClose }
        tools = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(toolRow); addView(toneStrip); visibility = if (settings.toolsOpen) View.VISIBLE else View.GONE }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(theme.stock)
            addView(tools); addView(strip); addView(keyboard)
        }
        return FrameLayout(this).apply {
            addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(sheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    override fun onStartInputView(editorInfo: EditorInfo, restarting: Boolean) {
        super.onStartInputView(editorInfo, restarting)
        info = editorInfo
        val kind = FieldKind.from(editorInfo.inputType, editorInfo.imeOptions)
        flow.cancel(); sheet.hide()
        controller.autocorrect = settings.autocorrect
        controller.startField(kind)
        toolRow.enabledForField = !kind.isPrivate; toolRow.activeTool = null
        if (!kind.isPrivate) captureClipboard()
        refreshStrip()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        flow.cancel()
        runCatching { container?.writeLatencyCsv("s3-latency.csv") }   // debug builds: adb exec-out run-as ... cat files/s3-latency.csv
    }

    override fun onUpdateSelection(oSS: Int, oSE: Int, nSS: Int, nSE: Int, cS: Int, cE: Int) {
        super.onUpdateSelection(oSS, oSE, nSS, nSE, cS, cE)
        // Our own edits also arrive here. Only treat it as an outside change when we did not just make one.
        if (SystemClock.uptimeMillis() > ownEditUntil && ::controller.isInitialized) controller.onExternalChange()
    }

    override fun onDestroy() { background.shutdownNow(); super.onDestroy() }

    // ------------------------------------------------------------------------------------------------------------

    private fun ownEdit() { ownEditUntil = SystemClock.uptimeMillis() + 150 }

    private fun captureClipboard() {
        val k = info?.let { FieldKind.from(it.inputType, it.imeOptions) }
        if (k?.isPrivate == true) return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val t = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString() ?: return
        if (clipboard.add(t) && ::strip.isInitialized) refreshStrip()
    }

    private fun refreshStrip() {
        if (!::strip.isInitialized) return
        val k = controller.kind
        val fieldEmpty = field.textBeforeCursor(1).isEmpty()
        strip.items = when {
            k.isPrivate -> emptyList()
            suggestions.isEmpty() || (fieldEmpty && clipboard.items().isNotEmpty() && suggestions.all { it.kind == Suggestion.Kind.NEXT }) ->
                clipboard.items().take(3).map { StripView.Item(it.replace('\n', ' ')) }
            else -> suggestions.mapIndexed { i, s -> StripView.Item(s.text, emphasis = i == 1 && s.kind != Suggestion.Kind.TYPED) }
        }
    }

    private fun onStripTap(i: Int) {
        ownEdit()
        val showingClipboard = suggestions.isEmpty() || (field.textBeforeCursor(1).isEmpty() && suggestions.all { it.kind == Suggestion.Kind.NEXT } && clipboard.items().isNotEmpty())
        if (showingClipboard) { clipboard.items().getOrNull(i)?.let { field.commit(it); controller.onExternalChange() } }
        else suggestions.getOrNull(i)?.let { controller.tapSuggestion(it) }
    }

    private fun toggleTools() {
        settings.toolsOpen = !settings.toolsOpen
        tools.visibility = if (settings.toolsOpen) View.VISIBLE else View.GONE
        strip.toolsOpen = settings.toolsOpen
    }

    private fun onTool(tool: Tool) {
        if (gatewayOrNull() == null) { sheet.showMessage("Set the gateway address in Kern's settings first."); return }
        if (tool == Tool.TRANSLATE) { sheet.showLanguages(settings.translateLang) { code -> settings.translateLang = code; runTool(tool, code) }; return }
        runTool(tool, null)
    }

    private fun runTool(tool: Tool, lang: String?) {
        ownEdit()
        toolRow.activeTool = tool
        flow.run(tool, field, controller.kind, Tone.byId(settings.tone), lang) { state ->
            sheet.render(state)
            if (state !is ToolState.Waiting) toolRow.activeTool = null
        }
    }

    private fun onSheetApply() {
        ownEdit()
        when (flow.apply(field)) {
            CommitResult.OK -> { sheet.hide(); controller.onExternalChange() }
            CommitResult.TEXT_CHANGED -> sheet.showMessage("The text changed. Run it again.")
            null -> sheet.hide()
        }
    }

    private fun onSheetClose() { flow.cancel(); sheet.hide(); toolRow.activeTool = null }
}

/** Lets the tool flow be built once while the gateway address can still change in settings. */
private class DelayedGateway(private val get: () -> GatewayClient?) : GatewayPort {
    override fun transform(req: TransformRequest, cancel: Cancel, onEvent: (TransformEvent) -> Unit): TransformResult =
        (get() ?: throw GatewayException("network", sent = false)).transform(req, cancel, onEvent)
}
