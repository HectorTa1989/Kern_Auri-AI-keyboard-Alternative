package com.kern.core

import android.app.Application
import java.io.File

/**
 * Composition root (manual DI, no Hilt/Dagger). The app and the keyboard service share one process,
 * so the IME reads the same container through [KernContainerOwner]; no IPC is needed on Android.
 * Phase 0 holds only what the spikes need.
 */
class AppContainer(val app: Application) {
    val latency = LatencyRecorder()

    /** Writes the latency summary where `adb exec-out run-as <applicationId> cat files/<name>` can read it (debug builds). */
    fun writeLatencyCsv(name: String): File = File(app.filesDir, name).also { it.writeText(latency.toCsv()) }
}

/** Implemented by the Application class so other modules can reach the container without depending on :app. */
interface KernContainerOwner {
    val container: AppContainer
}
