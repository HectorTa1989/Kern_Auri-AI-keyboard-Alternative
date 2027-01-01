import UIKit
import KernCore
import KernDesignTokens

/// UIKit keyboard using the shared typing controller. AI and dictation remain separate release work.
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
    private let grid = UIStackView()
    private lazy var proxyField = ProxyField(owner: self)
    private lazy var keyboard = KeyboardController(host: self)
    private var renderedLayer = ""
    private var renderedUppercase = false

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = KernTokens.stock.uiColor
        log?.write("kb", "viewDidLoad fullAccess=\(hasFullAccess) \(DebugOverlayView.memorySnapshot())")

        status.font = .systemFont(ofSize: KernTokens.Scale.caption)
        status.textColor = KernTokens.key.uiColor
        status.text = "Kern"

        grid.axis = .vertical
        grid.spacing = 6
        grid.distribution = .fillEqually
        configure(globe, title: "\u{1F310}")
        globe.addTarget(self, action: #selector(handleInputModeList(from:with:)), for: .allTouchEvents)
        configure(micKey, title: "mic")
        micKey.addAction(UIAction { [weak self] _ in self?.micTapped() }, for: .touchUpInside)

        let utility = row([micKey] + debugKey())
        utility.heightAnchor.constraint(equalToConstant: 40).isActive = true
        status.heightAnchor.constraint(equalToConstant: 22).isActive = true
        var rows: [UIView] = [grid, utility]
        rows.insert(status, at: 0)
        let stack = UIStackView(arrangedSubviews: rows)
        stack.axis = .vertical
        stack.spacing = 6
        stack.distribution = .fill
        stack.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(stack)
        NSLayoutConstraint.activate([
            stack.topAnchor.constraint(equalTo: view.topAnchor, constant: 6),
            stack.bottomAnchor.constraint(equalTo: view.bottomAnchor, constant: -6),
            stack.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 6),
            stack.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -6),
        ])
        let h = view.heightAnchor.constraint(equalToConstant: 280)
        h.priority = .init(999)
        h.isActive = true
        heightConstraint = h

        bridge.observeState { [weak self] in self?.refreshMic() }
        keyboard.startField(currentFieldKind())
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
    }

    override func textDidChange(_ textInput: UITextInput?) {
        super.textDidChange(textInput)
        let kind = currentFieldKind()
        if kind != keyboard.kind { keyboard.startField(kind) }
    }

    private func currentFieldKind() -> FieldKind {
        let p = textDocumentProxy
        var traits = IOSTraits()
        switch p.keyboardType {
        case .numberPad: traits.keyboardType = "numberPad"
        case .decimalPad: traits.keyboardType = "decimalPad"
        case .phonePad: traits.keyboardType = "phonePad"
        case .asciiCapableNumberPad: traits.keyboardType = "asciiCapableNumberPad"
        case .numbersAndPunctuation: traits.keyboardType = "numbersAndPunctuation"
        case .emailAddress: traits.keyboardType = "emailAddress"
        case .URL: traits.keyboardType = "URL"
        default: break
        }
        switch p.autocapitalizationType {
        case .words: traits.autocapitalization = "words"
        case .sentences: traits.autocapitalization = "sentences"
        case .allCharacters: traits.autocapitalization = "allCharacters"
        default: traits.autocapitalization = "none"
        }
        switch p.returnKeyType {
        case .go: traits.returnKeyType = "go"
        case .search: traits.returnKeyType = "search"
        case .send: traits.returnKeyType = "send"
        case .next: traits.returnKeyType = "next"
        case .done: traits.returnKeyType = "done"
        default: break
        }
        traits.isSecure = p.isSecureTextEntry
        traits.autocorrection = p.autocorrectionType == .no ? "no" : "default"
        traits.spellChecking = p.spellCheckingType == .no ? "no" : "default"
        return FieldKind.from(traits)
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

extension KeyboardViewController: KeyboardHost {
    var field: FieldAccess { proxyField }

    func returnKey(_ action: ReturnAction) { textDocumentProxy.insertText("\n") }
    func switchKeyboard() { advanceToNextInputMode() }
    func suggestionsChanged(_ list: [Suggestion]) { /* Suggestions UI follows after device latency validation. */ }
    func feedback(_ f: Feedback) { }

    func redraw() {
        let upper = keyboard.isUpperCase()
        guard renderedLayer != keyboard.layerId || renderedUppercase != upper else { return }
        renderedLayer = keyboard.layerId
        renderedUppercase = upper
        for view in grid.arrangedSubviews {
            grid.removeArrangedSubview(view)
            view.removeFromSuperview()
        }
        for r in keyboard.rows {
            var buttons: [UIView] = []
            for k in r.keys {
                let title: String
                switch k {
                case .char, .layer: title = keyboard.label(k)
                case .shift: title = "\u{21E7}"
                case .backspace: title = "\u{232B}"
                case .space: title = "space"
                case .returnKey: title = "return"
                case .nextKeyboard: title = "\u{1F310}"
                case .spacer: title = ""
                }
                if case .spacer = k {
                    buttons.append(UIView())
                } else if case .nextKeyboard = k {
                    globe.isHidden = !needsInputModeSwitchKey
                    buttons.append(globe)
                } else {
                    buttons.append(key(title) { [weak self] in self?.keyboard.tap(k) })
                }
            }
            grid.addArrangedSubview(row(buttons))
        }
    }
}
