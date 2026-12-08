import Foundation
import KernCore

/// Spike S1, keyboard side. Sends start/stop to the app and reads back its state.
/// The keyboard never touches audio. A state file older than a few seconds means the app is gone.
final class MicBridge {
    private let group: AppGroup?
    private let log: SharedLog?
    private let commandNotifier: DarwinNotifier?
    private let stateNotifier: DarwinNotifier?
    static let staleAfter: TimeInterval = 3.5

    init(group: AppGroup?, log: SharedLog?) {
        self.group = group
        self.log = log
        commandNotifier = group.map { DarwinNotifier(name: $0.notificationName("command")) }
        stateNotifier = group.map { DarwinNotifier(name: $0.notificationName("state")) }
    }

    func observeState(_ handler: @escaping () -> Void) {
        stateNotifier?.observe { DispatchQueue.main.async(execute: handler) }
    }

    /// The state to show the user, with a short reason when it is off.
    func effectiveState(now: Date = Date()) -> (state: IPCMessage.State, detail: String?, level: Double?) {
        guard let url = group?.url("ipc/state.json"), let data = try? Data(contentsOf: url),
              let m = try? IPCCodec.decode(data), m.kind == .state, let s = m.state else {
            return (.off, "no_state", nil)
        }
        if now.timeIntervalSince1970 - m.ts > Self.staleAfter { return (.off, "app_not_running", nil) }
        return (s, m.detail, m.level)
    }

    @discardableResult
    func toggle() -> String {
        let cur = effectiveState().state
        let cmd: IPCMessage.Command
        switch cur {
        case .recording: cmd = .stop
        case .ready: cmd = .start
        default:
            log?.write("mic", "toggle ignored: state=\(cur.rawValue)")
            return "Open Kern and start a mic window first."
        }
        send(cmd)
        return cmd == .start ? "Recording" : "Stopped"
    }

    private func send(_ c: IPCMessage.Command) {
        guard let url = group?.url("ipc/command.json") else { log?.write("mic", "no container"); return }
        do {
            try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
            try IPCCodec.encode(.command(c)).write(to: url, options: .atomic)
            commandNotifier?.post()
            log?.write("mic", "sent \(c.rawValue)")
        } catch {
            log?.write("mic", "send failed: \(error.localizedDescription)")
        }
    }
}
