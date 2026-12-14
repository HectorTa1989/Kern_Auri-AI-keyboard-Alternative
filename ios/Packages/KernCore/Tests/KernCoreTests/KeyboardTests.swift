import XCTest
@testable import KernCore

enum Fixtures {
    static var words: WordList { WordList([
        "the": 1000, "there": 400, "this": 500, "that": 600, "thanks": 300, "thank": 250, "you": 900, "hi": 300, "ok": 200, "is": 800, "it": 700, "a": 900,
        "i": 950, "to": 980, "and": 970, "hello": 200, "world": 100, "help": 150, "meeting": 90, "tomorrow": 80, "don't": 120, "cafe": 40]) }
    static let bigrams: [String: [String]] = ["the": ["same", "best"], "thank": ["you"]]
}

final class TestHost: KeyboardHost {
    let f: FieldAccess
    var returns: [ReturnAction] = []
    var switches = 0
    var suggestions: [Suggestion] = []
    init(_ f: FieldAccess) { self.f = f }
    var field: FieldAccess { f }
    func returnKey(_ action: ReturnAction) { returns.append(action) }
    func switchKeyboard() { switches += 1 }
    func redraw() {}
    func suggestionsChanged(_ list: [Suggestion]) { suggestions = list }
    func feedback(_ f: Feedback) {}
}

private final class Rig {
    let field: FakeField
    let host: TestHost
    let user = UserDictionary(store: MemoryTextStore())
    let c: KeyboardController
    var now: Int64 = 0
    init(_ text: String = "", field: FakeField? = nil) {
        let fld = field ?? SentenceField(text, text.count)
        self.field = fld; host = TestHost(fld)
        var clockRef: (() -> Int64) = { 0 }
        let box = ClockBox()
        clockRef = { box.now }
        c = KeyboardController(host: host, suggester: Suggester(words: Fixtures.words, user: user, bigrams: Fixtures.bigrams), user: user, clock: clockRef)
        self.box = box
    }
    let box0 = 0
    var box: ClockBox!
    var text: String { field.text }
    func key(_ ch: String) -> Key { c.rows.flatMap(\.keys).first { if case .char(let x, _, _, _) = $0 { return x == ch }; return false }! }
    func special(_ pick: (Key) -> Bool) -> Key { c.rows.flatMap(\.keys).first(where: pick)! }
    var shiftKey: Key { special { if case .shift = $0 { return true }; return false } }
    var spaceKey: Key { special { if case .space = $0 { return true }; return false } }
    var returnKey: Key { special { if case .returnKey = $0 { return true }; return false } }
    func type(_ s: String) { for ch in s { if ch == " " { c.tap(spaceKey) } else { c.tap(key(String(ch))) } } }
    func start(_ t: IOSTraits = IOSTraits()) { var tr = t; if t.autocapitalization == "sentences" && t.keyboardType == "default" && !sentenceCaps { tr.autocapitalization = "none" }; c.startField(FieldKind.from(tr)) }
    var sentenceCaps = false
}
final class ClockBox { var now: Int64 = 0 }

final class KeyboardControllerTests: XCTestCase {
    private func plain() -> IOSTraits { var t = IOSTraits(); t.autocapitalization = "none"; return t }

    func testTypesLowercase() { let r = Rig(); r.start(plain()); r.type("hello"); XCTAssertEqual(r.text, "hello") }
    func testShiftCapitalisesOneLetter() { let r = Rig(); r.start(plain()); r.c.tap(r.shiftKey); r.type("hi"); XCTAssertEqual(r.text, "Hi"); XCTAssertEqual(r.c.shift.mode, .lower) }
    func testDoubleTapShiftIsCapsLock() {
        let r = Rig(); r.start(plain()); r.c.tap(r.shiftKey); r.box.now = 100; r.c.tap(r.shiftKey); r.type("hi"); XCTAssertEqual(r.text, "HI")
        r.box.now = 5000; r.c.tap(r.shiftKey); r.type("hi"); XCTAssertEqual(r.text, "HIhi")
    }
    func testSentenceCapitalisation() { let r = Rig(); var t = IOSTraits(); t.autocapitalization = "sentences"; r.c.startField(FieldKind.from(t)); r.type("hi there. ok"); XCTAssertEqual(r.text, "Hi there. Ok") }
    func testNoCapitalisationWhenNotAsked() { let r = Rig(); r.start(plain()); r.type("hi there. ok"); XCTAssertEqual(r.text, "hi there. ok") }

    func testLayerKeysSwitchLayers() {
        let r = Rig(); r.start(plain())
        r.c.tap(r.special { if case .layer = $0 { return true }; return false }); XCTAssertEqual(r.c.layerId, "numbers"); r.type("1"); XCTAssertEqual(r.text, "1")
        r.c.tap(r.special { if case .layer(let to, _, _) = $0 { return to == "letters" }; return false }); XCTAssertEqual(r.c.layerId, "letters")
    }
    func testNumberFieldsGetThePad() {
        let r = Rig(); var t = IOSTraits(); t.keyboardType = "numberPad"; r.c.startField(FieldKind.from(t))
        XCTAssertEqual(r.c.layerId, "pad"); r.type("507"); XCTAssertEqual(r.text, "507"); r.c.backspace(); XCTAssertEqual(r.text, "50")
    }

    func testCorrectsTypos() {
        let r = Rig(); r.start(plain()); r.type("teh "); XCTAssertEqual(r.text, "the ")
        let r2 = Rig(); r2.start(plain()); r2.type("teh."); XCTAssertEqual(r2.text, "the.")
        let r3 = Rig(); r3.start(plain()); r3.c.tap(r3.shiftKey); r3.type("teh "); XCTAssertEqual(r3.text, "The ")
        let r4 = Rig(); r4.start(plain()); r4.type("hello "); XCTAssertEqual(r4.text, "hello ")
    }
    func testAutocorrectCanBeOff() { let r = Rig(); r.c.autocorrect = false; r.start(plain()); r.type("teh "); XCTAssertEqual(r.text, "teh ") }

    func testBackspaceUndoesCorrectionOnce() {
        let r = Rig(); r.start(plain()); r.type("teh "); r.c.backspace(); XCTAssertEqual(r.text, "teh")
        r.type(" "); XCTAssertEqual(r.text, "teh "); r.type("teh "); XCTAssertEqual(r.text, "teh the ")
    }
    func testExternalChangeCancelsUndo() { let r = Rig(); r.start(plain()); r.type("teh "); r.c.onExternalChange(); r.c.backspace(); XCTAssertEqual(r.text, "the") }

    func testPrivateFieldsGetNothing() {
        let r = Rig(); var t = plain(); t.isSecure = true; r.c.startField(FieldKind.from(t))
        r.type("teh "); r.type("zork "); r.type("zork "); XCTAssertEqual(r.text, "teh zork zork "); XCTAssertFalse(r.user.contains("zork")); XCTAssertTrue(r.host.suggestions.isEmpty)
    }
    func testNoSuggestionsFields() {
        let r = Rig(); var t = plain(); t.autocorrection = "no"; r.c.startField(FieldKind.from(t)); r.type("teh "); XCTAssertEqual(r.text, "teh "); XCTAssertTrue(r.host.suggestions.isEmpty)
    }
    func testLearnsAfterTwoUses() {
        let r = Rig(); r.start(plain()); r.type("kern "); XCTAssertFalse(r.user.contains("kern")); r.type("kern "); XCTAssertTrue(r.user.contains("kern")); r.type("kern "); XCTAssertEqual(r.text, "kern kern kern ")
    }

    func testSuggestions() {
        let r = Rig(); r.start(plain()); r.type("th")
        XCTAssertEqual(r.host.suggestions.first, Suggestion("th", .typed)); XCTAssertTrue(r.host.suggestions.contains { ["the", "that", "this"].contains($0.text) })
        let r2 = Rig(); r2.start(plain()); r2.type("the "); XCTAssertEqual(r2.host.suggestions.map(\.text), ["same", "best"])
        let r3 = Rig(); r3.start(plain()); r3.type("th"); r3.c.tapSuggestion(r3.host.suggestions.first { ["there", "that", "this"].contains($0.text) }!); XCTAssertTrue(["there ", "that ", "this "].contains(r3.text))
        let r4 = Rig(); r4.start(plain()); r4.type("zork"); r4.c.tapSuggestion(Suggestion("zork", .typed)); XCTAssertEqual(r4.text, "zork "); XCTAssertTrue(r4.user.contains("zork"))
    }

    func testBackspaceRemovesWholeCharacters() {
        let family = "\u{1F468}\u{200D}\u{1F469}\u{200D}\u{1F467}"
        let r = Rig("a\(family)"); r.start(plain()); r.c.backspace(); XCTAssertEqual(r.text, "a")
        let r2 = Rig("cafe\u{301}"); r2.start(plain()); r2.c.backspace(); XCTAssertEqual(r2.text, "caf")
        let r3 = Rig(""); r3.start(plain()); r3.c.backspace(); XCTAssertEqual(r3.text, "")
        let f = SentenceField("hello world", 6); f.selEnd = 11; let r4 = Rig(field: f); r4.start(plain()); r4.c.backspace(); XCTAssertEqual(f.text, "hello ")
    }

    func testReturnRunsTheFieldAction() {
        let r = Rig(); var t = plain(); t.returnKeyType = "send"; r.c.startField(FieldKind.from(t)); r.type("teh"); r.c.tap(r.returnKey)
        XCTAssertEqual(r.text, "the"); XCTAssertEqual(r.host.returns, [.send])
    }
    func testGlobeAndAlternatesAndLabels() {
        let r = Rig(); r.start(plain()); r.c.tap(r.special { if case .nextKeyboard = $0 { return true }; return false }); XCTAssertEqual(r.host.switches, 1)
        let e = r.key("e"); guard case .char(_, _, let alts, _) = e else { return XCTFail() }
        XCTAssertFalse(alts.isEmpty); XCTAssertEqual(r.c.alternates(for: e), alts); XCTAssertEqual(r.c.label(r.key("q")), "q")
        r.c.tap(r.shiftKey); XCTAssertEqual(r.c.alternates(for: e), alts.map { $0.uppercased() }); XCTAssertEqual(r.c.label(r.key("q")), "Q")
        r.c.chooseAlternate(r.c.alternates(for: e)[0]); XCTAssertEqual(r.text, alts[0].uppercased()); XCTAssertEqual(r.c.shift.mode, .lower)
    }
    func testEveryKeyOnEveryLayerCanBeTapped() {
        for (id, layout) in Layouts.all { for lid in layout.layers.keys {
            let r = Rig(); r.c.startField(FieldKind(layoutRef: "\(id)/\(lid)", isPrivate: false, autoCap: .none, returnAction: .newline, multiLine: false, noSuggestions: false))
            for k in r.c.rows.flatMap(\.keys) { r.c.tap(k) }
        } }
    }
}

final class GeometryTests: XCTestCase {
    private let rows = Layouts.all["en-qwerty"]!.layers["letters"]!
    private lazy var rects = KeyGeometry.layout(rows: rows, layoutWidth: 10, width: 1000, height: 400, gap: 8, padding: 4)
    private func rect(_ c: String) -> KeyRect { rects.first { if case .char(let x, _, _, _) = $0.key { return x == c }; return false }! }
    private func ch(_ r: KeyRect?) -> String { if case .char(let c, _, _, _)? = r?.key { return c }; return "?" }

    func testEveryKeyGetsARectInsideTheBoard() {
        XCTAssertEqual(rects.count, rows.map(\.keys.count).reduce(0, +))
        for r in rects { XCTAssertTrue(r.left >= 0 && r.right <= 1000 && r.top >= 0 && r.bottom <= 400 && r.right > r.left && r.bottom > r.top) }
        let w = rects.filter { $0.row == 0 }.map { $0.right - $0.left }; XCTAssertEqual(rects.filter { $0.row == 0 }.count, 10); XCTAssertLessThan(w.max()! - w.min()!, 0.01)
    }
    func testHitTesting() {
        let q = rect("q"), w = rect("w"), mid = (q.right + w.left) / 2, y = (q.top + q.bottom) / 2
        XCTAssertEqual(ch(KeyGeometry.hit(rects, x: q.centerX, y: y)), "q")
        XCTAssertEqual(ch(KeyGeometry.hit(rects, x: mid - 0.5, y: y)), "q"); XCTAssertEqual(ch(KeyGeometry.hit(rects, x: mid + 0.5, y: y)), "w")
        XCTAssertEqual(KeyGeometry.hit(rects, x: -50, y: -50)!.row, 0); XCTAssertEqual(KeyGeometry.hit(rects, x: 5000, y: 5000)!.row, rows.count - 1)
        let r0 = rects.filter { $0.row == 0 }, r1 = rects.filter { $0.row == 1 }; let boundary = (r0.map(\.bottom).max()! + r1.map(\.top).min()!) / 2
        XCTAssertEqual(KeyGeometry.hit(rects, x: 500, y: boundary - 1)!.row, 0); XCTAssertEqual(KeyGeometry.hit(rects, x: 500, y: boundary + 1)!.row, 1)
        XCTAssertNil(KeyGeometry.hit([], x: 1, y: 1)); XCTAssertTrue(KeyGeometry.layout(rows: [], layoutWidth: 10, width: 100, height: 100).isEmpty)
    }
    func testSpacersAreNeverHitAndInsetsShift() {
        let pad = KeyGeometry.layout(rows: Layouts.all["number-pad"]!.layers["pad"]!, layoutWidth: 3, width: 300, height: 400)
        let sp = pad.first { if case .spacer = $0.key { return true }; return false }!
        if case .spacer? = KeyGeometry.hit(pad, x: sp.centerX, y: (sp.top + sp.bottom) / 2)?.key { XCTFail("hit a spacer") }
        XCTAssertGreaterThan(rect("a").left, rect("q").left)
    }
}

final class SuggesterTests: XCTestCase {
    private let s = Suggester(words: Fixtures.words, bigrams: Fixtures.bigrams)
    func testCorrections() {
        XCTAssertEqual(s.correction("teh"), "the"); XCTAssertEqual(s.correction("Teh"), "The"); XCTAssertEqual(s.correction("TEH"), "THE"); XCTAssertEqual(s.correction("dont"), "don't")
        for w in ["hello", "x", "abc123", "e-mail", "zzzzzz", "don't"] { XCTAssertNil(s.correction(w), w) }
    }
    func testSuggestions() {
        XCTAssertEqual(s.suggest(prefix: "", previousWord: "the").map(\.text), ["same", "best"]); XCTAssertEqual(s.suggest(prefix: "", previousWord: nil).map(\.text), ["the", "to", "i"])
        let th = s.suggest(prefix: "th", previousWord: nil); XCTAssertEqual(th[0].text, "th"); XCTAssertLessThanOrEqual(th.count, 3)
        let teh = s.suggest(prefix: "teh", previousWord: nil); XCTAssertEqual(teh[1], Suggestion("the", .correction))
        XCTAssertTrue(s.suggest(prefix: "Th", previousWord: nil).dropFirst().allSatisfy { $0.text.first!.isUppercase })
    }
    func testUserWordsAreTrustedAndOffered() {
        let u = UserDictionary(store: MemoryTextStore()); u.observe("kernel"); u.observe("kernel"); let su = Suggester(words: Fixtures.words, user: u)
        XCTAssertNil(su.correction("kernel")); XCTAssertTrue(su.suggest(prefix: "ker", previousWord: nil).contains { $0.text == "kernel" })
    }
    func testUserDictionary() {
        let u = UserDictionary(store: MemoryTextStore()); u.observe("Zork"); XCTAssertFalse(u.contains("zork")); u.observe("zork"); XCTAssertTrue(u.contains("ZORK"))
        let store = MemoryTextStore(); UserDictionary(store: store).add("quill"); XCTAssertTrue(UserDictionary(store: store).contains("quill"))
        let v = UserDictionary(store: MemoryTextStore()); v.add("a"); v.add(String(repeating: "x", count: 41)); XCTAssertFalse(v.contains("a"))
        let w = UserDictionary(store: store); w.add("two"); w.forget("quill"); XCTAssertFalse(w.contains("quill")); w.clear(); XCTAssertFalse(UserDictionary(store: store).contains("two"))
    }
    func testDevDictionariesLoad() throws {
        var u = URL(fileURLWithPath: #filePath); for _ in 0..<6 { u.deleteLastPathComponent() }
        let words = try String(contentsOf: u.appendingPathComponent("spec/dictionary/en-dev-words.tsv"), encoding: .utf8).components(separatedBy: "\n")
        let list = Dictionaries.words(words); XCTAssertGreaterThan(list.size, 300); XCTAssertTrue(list.contains("the"))
        let bg = Dictionaries.bigrams(try String(contentsOf: u.appendingPathComponent("spec/dictionary/en-dev-bigrams.tsv"), encoding: .utf8).components(separatedBy: "\n")); XCTAssertTrue(bg["thank"]!.contains("you"))
    }
    func testEditDistanceAndClipboardAndTones() {
        XCTAssertEqual(WeightedEditDistance.distance("hello", "gello"), 0.6, accuracy: 1e-9); XCTAssertEqual(WeightedEditDistance.distance("hello", "pello"), 1.0, accuracy: 1e-9)
        XCTAssertEqual(WeightedEditDistance.distance("teh", "the"), 0.6, accuracy: 1e-9); XCTAssertEqual(WeightedEditDistance.distance("abcdef", "uvwxyz", limit: 1.0), .greatestFiniteMagnitude)
        let h = ClipboardHistory(max: 3); for t in ["a", "b", "c", "d"] { h.add(t) }; XCTAssertEqual(h.items(), ["d", "c", "b"]); h.add("b"); XCTAssertEqual(h.items(), ["b", "d", "c"])
        let h2 = ClipboardHistory(maxChars: 5); XCTAssertFalse(h2.add("   ")); XCTAssertFalse(h2.add("toolong")); XCTAssertTrue(h2.add("  ok  ")); XCTAssertEqual(h2.items(), ["ok"])
        for t in Tone.allCases { XCTAssertEqual(Tone.byId(t.rawValue), t) }; XCTAssertEqual(Tone.byId("nope"), .tidy); XCTAssertEqual(TranslateLanguages.all.count, 12)
        XCTAssertEqual(Set(Tone.allCases.map(\.rawValue)), Set(KernTokensToneIds.ids))
    }
}

final class IOSFieldKindTests: XCTestCase {
    func testKeyboardTypesMapToLayouts() {
        var t = IOSTraits(); XCTAssertEqual(FieldKind.from(t).layoutRef, "en-qwerty/letters")
        for (kt, ref) in [("numberPad", "number-pad/pad"), ("decimalPad", "decimal-pad/pad"), ("phonePad", "phone-pad/pad"), ("numbersAndPunctuation", "en-qwerty/numbers"), ("emailAddress", "en-qwerty/letters")] { t.keyboardType = kt; XCTAssertEqual(FieldKind.from(t).layoutRef, ref, kt) }
        t.keyboardType = "somethingNew"; XCTAssertEqual(FieldKind.from(t).layoutRef, "en-qwerty/letters")
    }
    func testTraits() {
        var t = IOSTraits(); t.isSecure = true; XCTAssertTrue(FieldKind.from(t).isPrivate)
        t = IOSTraits(); t.autocorrection = "no"; XCTAssertTrue(FieldKind.from(t).noSuggestions)
        for (rk, a) in [("send", ReturnAction.send), ("search", .search), ("google", .search), ("go", .go), ("next", .next), ("done", .done), ("default", .newline), ("emergencyCall", .newline)] { t = IOSTraits(); t.returnKeyType = rk; XCTAssertEqual(FieldKind.from(t).returnAction, a, rk) }
        for (ac, a) in [("none", AutoCap.none), ("words", .words), ("sentences", .sentences), ("allCharacters", .characters)] { t = IOSTraits(); t.autocapitalization = ac; XCTAssertEqual(FieldKind.from(t).autoCap, a, ac) }
    }
}
