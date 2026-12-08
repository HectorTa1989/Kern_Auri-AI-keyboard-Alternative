import AVFoundation
import Foundation
import KernCore

/// Spike S1, app side. Holds the microphone so the keyboard can start and stop recording without
/// ever touching audio itself. Phase 0 discards audio: it only measures a level and keeps the
/// session alive, which is exactly what the handoff test needs.
///
/// States: off -> ready (engine running, discarding) -> recording (engine running, level published) -> ready ...
@MainActor
final class MicSession: ObservableObject {
    @Published private(set) var state: IPCMessage.State = .off
    @Published private(set) var secondsLeft = 0
    @Published private(set) var logLines: [String] = []

    private let engine = AVAudioEngine()
    private let level = LevelBox()
    private let group = AppGroup.fromBundle()
    private var log: SharedLog?
    private var commandNotifier: DarwinNotifier?
    private var stateNotifier: DarwinNotifier?
    private var timer: Timer?
    private var windowSeconds = 0
    private var observers: [NSObjectProtocol] = []

    init() {
        if let group, let dir = group.url("logs") { log = SharedLog(directory: dir, name: "app.log") }
        if let group {
            commandNotifier = DarwinNotifier(name: group.notificationName("command"))
            stateNotifier = DarwinNotifier(name: group.notificationName("state"))
            commandNotifier?.observe { [weak self] in
                Task { @MainActor in self?.handleCommandFile() }
            }
        }
        note("init", "appGroup=\(group?.identifier ?? "nil") container=\(group?.containerURL != nil)")
        let nc = NotificationCenter.default
        observers.append(nc.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] n in
            let type = (n.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt).flatMap(AVAudioSession.InterruptionType.init(rawValue:))
            Task { @MainActor in self?.note("interruption", "type=\(String(describing: type))"); if type == .began { self?.closeWindow(reason: "interrupted") } }
        })
        observers.append(nc.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] n in
            let reason = n.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt ?? 0
            Task { @MainActor in self?.note("routeChange", "reason=\(reason)") }
        })
        observers.append(nc.addObserver(forName: .AVAudioEngineConfigurationChange, object: engine, queue: .main) { [weak self] _ in
            Task { @MainActor in self?.note("engineConfigChange", "running=\(self?.engine.isRunning ?? false)") }
        })
        refreshLog()
    }

    // MARK: window

    func openWindow(seconds: Int) async {
        guard state == .off else { return }
        let granted = await AVAudioApplication.requestRecordPermission()
        guard granted else { note("permission", "denied"); publish(.state(.error, detail: "mic_denied")); return }
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.record, mode: .default)
            try session.setActive(true)
            let input = engine.inputNode
            input.removeTap(onBus: 0)
            let box = level
            input.installTap(onBus: 0, bufferSize: 2048, format: nil) { buffer, _ in
                guard let ch = buffer.floatChannelData?[0] else { return }
                let n = Int(buffer.frameLength)
                var sum: Float = 0
                for i in 0..<n { sum += ch[i] * ch[i] }
                box.set(n > 0 ? min(1, (sum / Float(n)).squareRoot() * 4) : 0)
            }
            engine.prepare()
            try engine.start()
        } catch {
            note("openWindow", "failed: \(error.localizedDescription)")
            publish(.state(.error, detail: "engine_start_failed"))
            return
        }
        windowSeconds = seconds
        secondsLeft = seconds
        state = .ready
        note("window", "open seconds=\(seconds)")
        publish(.state(.ready, windowSeconds: seconds))
        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.tick() }
        }
    }

    func closeWindow(reason: String) {
        guard state != .off else { return }
        timer?.invalidate(); timer = nil
        engine.inputNode.removeTap(onBus: 0)
        engine.stop()
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        state = .off
        secondsLeft = 0
        note("window", "closed reason=\(reason)")
        publish(.state(.off, detail: reason))
    }

    private func tick() {
        guard state != .off else { return }
        secondsLeft -= 1
        if secondsLeft <= 0 { closeWindow(reason: "window_elapsed"); return }
        // Heartbeat: the keyboard treats a state file older than a few seconds as "app gone".
        publish(state == .recording
            ? .state(.recording, level: Double(level.get()))
            : .state(.ready, windowSeconds: windowSeconds))
    }

    // MARK: IPC

    private func handleCommandFile() {
        guard let url = group?.url("ipc/command.json"), let data = try? Data(contentsOf: url) else {
            note("command", "unreadable"); return
        }
        guard let m = try? IPCCodec.decode(data), m.kind == .command, let c = m.command else {
            note("command", "invalid"); return
        }
        note("command", "\(c.rawValue) while \(state.rawValue) latencyMs=\(Int((Date().timeIntervalSince1970 - m.ts) * 1000))")
        switch (c, state) {
        case (.start, .ready): state = .recording; publish(.state(.recording, level: 0))
        case (.stop, .recording), (.cancel, .recording): state = .ready; publish(.state(.ready, windowSeconds: windowSeconds))
        case (.start, .off): publish(.state(.off, detail: "window_closed"))
        default: publish(.state(state))
        }
    }

    private func publish(_ message: IPCMessage) {
        guard let url = group?.url("ipc/state.json") else { return }
        do {
            try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
            try IPCCodec.encode(message).write(to: url, options: .atomic)
            stateNotifier?.post()
        } catch { note("publish", "failed: \(error.localizedDescription)") }
    }

    private func note(_ tag: String, _ message: String) {
        log?.write(tag, message)
        refreshLog()
    }

    func refreshLog() {
        guard let dir = group?.url("logs") else { logLines = ["No App Group container. Check signing and the App Group id."]; return }
        let a = SharedLog(directory: dir, name: "app.log").tail(25)
        let k = SharedLog(directory: dir, name: "keyboard.log").tail(25)
        logLines = Array((a + k).sorted().suffix(40))
    }
}

/// Audio thread writes, main thread reads.
final class LevelBox: @unchecked Sendable {
    private var value: Float = 0
    private let lock = NSLock()
    func set(_ v: Float) { lock.lock(); value = v; lock.unlock() }
    func get() -> Float { lock.lock(); defer { lock.unlock() }; return value }
}
