package com.kern.ime

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kern.core.AppContainer
import com.kern.core.KernContainerOwner

/**
 * Phase 0 keyboard. It types "a" and backspace and nothing else. It exists to answer spike S3:
 * can a ComposeView live inside an InputMethodService, and how fast does a key respond on the Redmi 10?
 *
 * An IME service is not a LifecycleOwner, so we implement the three owners Compose looks for and attach
 * them to the IME window's decor view (plan section 4.3).
 */
class KernIme : InputMethodService(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val registry = LifecycleRegistry(this)
    private val vmStore = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = vmStore
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private val container: AppContainer get() = (application as KernContainerOwner).container

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    override fun onCreateInputView(): View {
        val decor = window.window!!.decorView
        decor.setViewTreeLifecycleOwner(this)
        decor.setViewTreeViewModelStoreOwner(this)
        decor.setViewTreeSavedStateRegistryOwner(this)

        val panel = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { ProbePanel() }
        }
        val keys = ProbeKeyboardView(this, container.latency) { key -> onProbeKey(key) }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(panel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(keys, LinearLayout.LayoutParams(MATCH_PARENT, (resources.displayMetrics.density * 200).toInt()))
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        registry.currentState = Lifecycle.State.RESUMED
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        registry.currentState = Lifecycle.State.STARTED
        // Debug builds only: lets `adb exec-out run-as ... cat files/s3-latency.csv` read the numbers.
        runCatching { container.writeLatencyCsv("s3-latency.csv") }
    }

    override fun onDestroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        vmStore.clear()
        super.onDestroy()
    }

    private fun onProbeKey(key: ProbeKey) {
        when (key) {
            ProbeKey.A -> currentInputConnection?.commitText("a", 1)
            ProbeKey.BACKSPACE -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
    }
}
