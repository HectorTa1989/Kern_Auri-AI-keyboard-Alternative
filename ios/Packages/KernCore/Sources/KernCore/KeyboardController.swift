import Foundation

public enum Feedback { case key, special }

public protocol KeyboardHost: AnyObject {
    var field: FieldAccess { get }
    func returnKey(_ action: ReturnAction)
    func switchKeyboard()
    func redraw()
    func suggestionsChanged(_ list: [Suggestion])
    func feedback(_ f: Feedback)
}

/// All the typing behaviour, no UIKit: layers, shift and auto-capitalisation, autocorrect with one-tap undo, learning,
/// suggestions, long-press alternates and backspace by whole character. In private fields nothing is corrected,
/// learned or suggested. This mirrors the Kotlin controller; the two are tested with the same scenarios.
public final class KeyboardController {
    private struct Correction { let original: String; let corrected: String; let terminator: String }

    public var shift = ShiftState()
    public private(set) var kind = FieldKind(layoutRef: "en-qwerty/letters", isPrivate: false, autoCap: .none, returnAction: .newline, multiLine: false, noSuggestions: false)
    public private(set) var layerId = "letters"
    public var autocorrect = true
    private var layout: Layout
    private weak var host: KeyboardHost?
    private let suggester: Suggester?
    private let user: UserDictionary?
    private let clock: () -> Int64
    private var lastCorrection: Correction?
    private var suppress: String?

    public init(host: KeyboardHost, suggester: Suggester? = nil, user: UserDictionary? = nil, clock: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) }) {
        self.host = host; self.suggester = suggester; self.user = user; self.clock = clock
        layout = Layouts.all["en-qwerty"]!
    }

    public var rows: [Row] { layout.layers[layerId]! }
    public var layoutWidth: Double { layout.width }
    private var isText: Bool { layout.kind == "text" }
    private var aiOff: Bool { kind.isPrivate }
    private var field: FieldAccess { host!.field }

    public func startField(_ newKind: FieldKind) {
        kind = newKind
        let parts = newKind.layoutRef.split(separator: "/").map(String.init)
        layout = Layouts.all[parts[0]]!; layerId = parts[1]
        shift.reset(); lastCorrection = nil; suppress = nil
        refreshAfterEdit()
    }

    public func onExternalChange() { lastCorrection = nil; refreshAfterEdit() }
    public func isUpperCase() -> Bool { shift.mode != .lower }

    public func label(_ k: Key) -> String {
        switch k {
        case .char(let c, let sh, _, _): return isUpperCase() && (c.first?.isLetter ?? false) ? (sh ?? c.uppercased()) : c
        case .layer(_, let label, _): return label
        case .space: return "space"
        default: return ""
        }
    }

    public func tap(_ key: Key) {
        switch key {
        case .char(let c, let sh, _, _): typeChar(c, sh); host?.feedback(.key)
        case .space: terminate(" "); host?.feedback(.key)
        case .returnKey: terminate(""); host?.returnKey(kind.returnAction); lastCorrection = nil; refreshAfterEdit(); host?.feedback(.special)
        case .backspace: backspace(); host?.feedback(.key)
        case .shift: shift.shiftTap(clock()); host?.redraw(); host?.feedback(.special)
        case .layer(let to, _, _): layerId = to; host?.redraw(); refreshAfterEdit(); host?.feedback(.special)
        case .nextKeyboard: host?.switchKeyboard()
        case .spacer: break
        }
    }

    public func alternates(for key: Key) -> [String] {
        guard case .char(_, _, let alts, _) = key else { return [] }
        return alts.map { isUpperCase() ? $0.uppercased() : $0 }
    }

    public func chooseAlternate(_ alt: String) {
        _ = shift.letter(); field.commit(alt); lastCorrection = nil; refreshAfterEdit(); host?.feedback(.key)
    }

    public func backspace() {
        let f = field
        let lc = lastCorrection
        lastCorrection = nil
        if let lc = lc {
            f.batch { f.deleteAroundCursor(before: lc.corrected.count + lc.terminator.count, after: 0); f.commit(lc.original) }
            suppress = lc.original
        } else if let sel = f.selectedText(), !sel.isEmpty {
            f.commit("")
        } else if !f.textBeforeCursor(1).isEmpty {
            f.deleteAroundCursor(before: 1, after: 0)          // one Character: a whole emoji or accented letter
        }
        refreshAfterEdit()
    }

    public func tapSuggestion(_ s: Suggestion) {
        let f = field
        let prefix = KeyboardController.trailingWord(f.textBeforeCursor(48))
        if s.kind == .typed {
            if !aiOff && prefix.count >= 2 { user?.add(prefix) }
            f.commit(" ")
        } else {
            f.batch { f.deleteAroundCursor(before: prefix.count, after: 0); f.commit(s.text + " ") }
        }
        lastCorrection = nil; suppress = nil
        refreshAfterEdit(); host?.feedback(.key)
    }

    private func typeChar(_ c: String, _ sh: String?) {
        if c.first?.isLetter == true {
            let upper = shift.letter()
            field.commit(upper ? (sh ?? c.uppercased()) : c)
            lastCorrection = nil; suppress = nil
            refreshAfterEdit()
        } else if KeyboardController.terminators.contains(c) {
            terminate(c)
        } else {
            field.commit(c); lastCorrection = nil; suppress = nil; refreshAfterEdit()
        }
    }

    private func terminate(_ t: String) {
        let f = field
        let word = KeyboardController.trailingWord(f.textBeforeCursor(48))
        var correctedTo: String?
        if isText && !aiOff && !kind.noSuggestions, let sg = suggester, !word.isEmpty {
            if autocorrect && word.lowercased() != suppress?.lowercased() { correctedTo = sg.correction(word) }
            if correctedTo == nil && word.count >= 2 && !sg.known(word.lowercased()) { user?.observe(word) }
        }
        if let corrected = correctedTo {
            f.batch { f.deleteAroundCursor(before: word.count, after: 0); f.commit(corrected + t) }
            lastCorrection = t.isEmpty ? nil : Correction(original: word, corrected: corrected, terminator: t)
        } else {
            if !t.isEmpty { f.commit(t) }
            lastCorrection = nil
        }
        suppress = nil
        refreshAfterEdit()
    }

    private func refreshAfterEdit() {
        shift.autoCap(kind.autoCap != .none && layerId == "letters" && field.capsNow())
        host?.redraw()
        guard isText, !aiOff, !kind.noSuggestions, let sg = suggester else { host?.suggestionsChanged([]); return }
        let before = field.textBeforeCursor(96)
        let prefix = KeyboardController.trailingWord(before)
        let rest = String(before.dropLast(prefix.count)).trimmingCharacters(in: .whitespaces)
        let prev = KeyboardController.trailingWord(rest)
        host?.suggestionsChanged(sg.suggest(prefix: prefix, previousWord: prev.isEmpty ? nil : prev))
    }

    public static let terminators = [".", ",", "!", "?", ";", ":"]

    public static func trailingWord(_ before: String) -> String {
        var i = before.endIndex
        while i > before.startIndex {
            let p = before.index(before: i); let ch = before[p]
            if ch.isLetter || ch == "'" || ch == "\u{2019}" { i = p } else { break }
        }
        return String(before[i...])
    }
}
