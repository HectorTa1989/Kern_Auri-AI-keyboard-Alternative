import UIKit
import KernCore
import KernDesignTokens

/// Phase 0 keyboard. It inserts "a" and a space, deletes, shows the next-keyboard key, and drives the mic
/// handoff for spike S1. It does nothing else. Typing works with Full Access off; the mic key needs it.
final class KeyboardViewController: UIInputViewController {
    private let group = AppGroup.fromBundle()
    private lazy var log: SharedLog? = group?.url("logs").map { SharedLog(directory: $0, name: "keyboard.log") }
    private lazy var bridge = MicBridge(group: group, log: log)

    private let status = UILabel()
    private let globe = UIButton(type: .system)
    private let micKey = UIButton(type: .system)
    private var overlay: DebugOverlayView?
    private var timer: Timer?
    private var heightConstraint: NSLayoutConstraint?

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = KernTokens.stock.uiColor
        log?.write("kb", "viewDidLoad fullAccess=\(hasFullAccess) \(DebugOverlayView.memorySnapshot())")

        status.font = .systemFont(ofSize: KernTokens.Scale.caption)
        status.textColor = KernTokens.key.uiColor
        status.text = "Kern"

        let aKey = key("a") { [weak self] in self?.textDocumentProxy.insertText("a") }
        let space = key("space") { [weak self] in self?.textDocumentProxy.insertText(" ") }
        let del = key("\u{232B}") { [weak self] in self?.textDocumentProxy.deleteBackward() }
        configure(globe, title: "\u{1F310}")
        globe.addTarget(self, action: #selector(handleInputModeList(from:with:)), for: .allTouchEvents)
        configure(micKey, title: "mic")
        micKey.addAction(UIAction { [weak self] _ in self?.micTapped() }, for: .touchUpInside)

        var rows: [UIView] = [row([globe, aKey, space, del]), row([micKey] + debugKey())]
        rows.insert(status, at: 0)
        let stack = UIStackView(arrangedSubviews: rows)
        stack.axis = .vertical
        stack.spacing = 6
        stack.distribution = .fillEqually
        stack.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(stack)
        NSLayoutConstraint.activate([
            stack.topAnchor.constraint(equalTo: view.topAnchor, constant: 6),
            stack.bottomAnchor.constraint(equalTo: view.bottomAnchor, constant: -6),
            stack.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 6),
            stack.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -6),
        ])
        let h = view.heightAnchor.constraint(equalToConstant: 216)
        h.priority = .init(999)
        h.isActive = true
        heightConstraint = h

        bridge.observeState { [weak self] in self?.refreshMic() }
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        refreshMic()
        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in self?.refreshMic() }
        // Memory every 30 s is cheap and is the S2 evidence.
        Timer.scheduledTimer(withTimeInterval: 30, repeats: true) { [weak self] t in
            guard let self, self.view.window != nil else { t.invalidate(); return }
            self.log?.write("mem", DebugOverlayView.memorySnapshot())
        }
    }

    override func viewDidDisappear(_ animated: Bool) {
        super.viewDidDisappear(animated)
        timer?.invalidate(); timer = nil
    }

    override func viewWillLayoutSubviews() {
        super.viewWillLayoutSubviews()
        globe.isHidden = !needsInputModeSwitchKey
    }

    // MARK: mic

    private func micTapped() {
        guard hasFullAccess else {
            status.text = "Turn on Allow Full Access for Kern in Settings to use the mic."
            log?.write("mic", "tap without full access")
            return
        }
        status.text = bridge.toggle()
        log?.write("mic", "tap -> \(status.text ?? "")")
    }

    private func refreshMic() {
        let s = bridge.effectiveState()
        switch s.state {
        case .recording: micKey.setTitle("mic: recording", for: .normal)
        case .ready: micKey.setTitle("mic: ready", for: .normal)
        default: micKey.setTitle("mic: off", for: .normal)
        }
        if s.state == .off, let d = s.detail, d != "no_state" {
            status.text = d == "app_not_running" ? "Open Kern and start a mic window." : "Mic is off (\(d))."
        } else if s.state != .off {
            status.text = s.state == .recording ? "Recording" : "Mic ready"
        }
        overlay?.refresh(hasFullAccess: hasFullAccess, group: group)
    }

    // MARK: debug overlay (opened from its own key, because a long-press on the globe is the system keyboard menu)

    private func debugKey() -> [UIView] {
        guard Bundle.main.object(forInfoDictionaryKey: "KernDebugOverlay") as? Bool == true else { return [] }
        return [key("debug") { [weak self] in self?.toggleOverlay() }]
    }

    private func toggleOverlay() {
        if let overlay { overlay.removeFromSuperview(); self.overlay = nil; return }
        let o = DebugOverlayView()
        o.translatesAutoresizingMaskIntoConstraints = false
        o.onClose = { [weak self] in self?.toggleOverlay() }
        view.addSubview(o)
        NSLayoutConstraint.activate([
            o.topAnchor.constraint(equalTo: view.topAnchor), o.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            o.leadingAnchor.constraint(equalTo: view.leadingAnchor), o.trailingAnchor.constraint(equalTo: view.trailingAnchor),
        ])
        overlay = o
        o.refresh(hasFullAccess: hasFullAccess, group: group)
        log?.write("kb", "overlay opened \(DebugOverlayView.memorySnapshot())")
    }

    // MARK: small view helpers

    private func configure(_ b: UIButton, title: String) {
        b.setTitle(title, for: .normal)
        b.setTitleColor(KernTokens.key.uiColor, for: .normal)
        b.backgroundColor = KernTokens.key.uiColor.withAlphaComponent(0.1)
        b.layer.cornerRadius = KernTokens.Shape.key
    }

    private func key(_ title: String, _ action: @escaping () -> Void) -> UIButton {
        let b = UIButton(type: .system)
        configure(b, title: title)
        b.addAction(UIAction { _ in action() }, for: .touchUpInside)
        return b
    }

    private func row(_ views: [UIView]) -> UIStackView {
        let s = UIStackView(arrangedSubviews: views)
        s.spacing = 6
        s.distribution = .fillEqually
        return s
    }
}
