import XCTest
@testable import KernCore

final class TextContextTests: XCTestCase {
    private func ok(_ c: Capture) -> Target { if case .ok(let t) = c { return t }; XCTFail("expected a target, got \(c)"); fatalError() }

    func testSelectionWinsOverParagraph() {
        let t = ok(TextContext.capture(FakeField("Hello big world", 6, selEnd: 9)))
        XCTAssertEqual(t.kind, .selection); XCTAssertEqual(t.original, "big"); XCTAssertEqual(t.contextBefore, "Hello "); XCTAssertEqual(t.contextAfter, " world")
    }
    func testParagraphAroundTheCursor() {
        let t = ok(TextContext.capture(FakeField("First line.\nSecond lin here.\nThird.", 22)))
        XCTAssertEqual(t.kind, .paragraph); XCTAssertEqual(t.original, "Second lin here."); XCTAssertEqual(t.beforeLen, 10); XCTAssertEqual(t.afterLen, 6)
        XCTAssertEqual(t.contextBefore, "First line.\n"); XCTAssertEqual(t.contextAfter, "\nThird.")
    }
    func testEmptyAndTooLong() {
        XCTAssertEqual(TextContext.capture(FakeField("   ", 1)), .empty); XCTAssertEqual(TextContext.capture(FakeField("", 0)), .empty)
        XCTAssertEqual(TextContext.capture(FakeField(String(repeating: "a", count: 2001), 5)), .tooLong)
        if case .ok = TextContext.capture(FakeField(String(repeating: "a", count: 2000), 5)) {} else { XCTFail() }
        XCTAssertEqual(TextContext.capture(FakeField("x " + String(repeating: "b", count: 2100), 0, selEnd: 2100)), .tooLong)
    }
    func testLimitCountsScalarsNotUtf16() {
        if case .ok = TextContext.capture(FakeField(String(repeating: "\u{1F600}", count: 2000), 10)) {} else { XCTFail() }
        XCTAssertEqual(TextContext.capture(FakeField(String(repeating: "\u{1F600}", count: 2001), 10)), .tooLong)
    }
    func testCommitReplacesSelectionAndParagraph() {
        let f = FakeField("Hello big world", 6, selEnd: 9); XCTAssertTrue(TextContext.commit(f, ok(TextContext.capture(f)), "small")); XCTAssertEqual(f.text, "Hello small world")
        let g = FakeField("Intro\nhey \u{1F600} teh plan\nOutro", 14); let t = ok(TextContext.capture(g)); XCTAssertEqual(t.original, "hey \u{1F600} teh plan")
        XCTAssertTrue(TextContext.commit(g, t, "Hey \u{1F600} the plan")); XCTAssertEqual(g.text, "Intro\nHey \u{1F600} the plan\nOutro")
    }
    func testCommitRefusesWhenTextChangedOrCursorMoved() {
        let f = FakeField("Hello teh world", 8); let t = ok(TextContext.capture(f)); f.commit("x"); let before = f.text
        XCTAssertFalse(TextContext.commit(f, t, "Hello the world")); XCTAssertEqual(f.text, before)
        let g = FakeField("Hello teh world", 8); let t2 = ok(TextContext.capture(g)); g.selStart = 3; g.selEnd = 3
        XCTAssertFalse(TextContext.commit(g, t2, "x")); XCTAssertEqual(g.text, "Hello teh world")
        let h = FakeField("one two three", 0, selEnd: 3); let t3 = ok(TextContext.capture(h)); h.selStart = 4; h.selEnd = 7
        XCTAssertFalse(TextContext.commit(h, t3, "ONE")); XCTAssertEqual(h.text, "one two three")
    }
    func testContextIsTrimmedTo500() {
        let f = FakeField(String(repeating: "a", count: 900) + "\nmid\n" + String(repeating: "b", count: 900), 903); let t = ok(TextContext.capture(f))
        XCTAssertEqual(t.original, "mid"); XCTAssertEqual(t.contextBefore.count, 500); XCTAssertEqual(t.contextAfter.count, 500)
    }
}

final class RedlineSessionTests: XCTestCase {
    private func session(_ f: FakeField, _ revised: String) -> RedlineSession {
        guard case .ok(let t) = TextContext.capture(f) else { fatalError() }
        return RedlineSession(target: t, revised: revised)
    }
    func testAcceptAllFixesTheParagraph() {
        let f = FakeField("Intro\ni think teh plan is god\nOutro", 12); let s = session(f, "I think the plan is good")
        XCTAssertEqual(s.hunks.count, 3); XCTAssertEqual(s.primaryLabel(), "Accept all"); XCTAssertEqual(s.commit(f), .ok); XCTAssertEqual(f.text, "Intro\nI think the plan is good\nOutro")
    }
    func testChoosingIndividualHunks() {
        let f = FakeField("i think teh plan is god", 5); let s = session(f, "I think the plan is good")
        s.toggle(1); XCTAssertEqual(s.primaryLabel(), "Apply 1"); XCTAssertTrue(s.isAccepted(1)); XCTAssertFalse(s.isAccepted(0)); _ = s.commit(f); XCTAssertEqual(f.text, "i think the plan is god")
        let g = FakeField("i think teh plan", 3); let s2 = session(g, "I think the plan"); s2.toggle(0); s2.toggle(0); s2.toggle(99); XCTAssertEqual(s2.acceptedCount, 0)
    }
    func testRefusesAfterMoreTyping() {
        let f = FakeField("hello teh world", 8); let s = session(f, "hello the world"); f.commit("!"); let typed = f.text
        XCTAssertEqual(s.commit(f), .textChanged); XCTAssertEqual(f.text, typed)
    }
    func testUnchangedHeavyAndContinue() {
        XCTAssertTrue(session(FakeField("all fine here", 3), "all fine here").unchanged)
        XCTAssertTrue(session(FakeField("Can you send me the file", 3), "Please forward the document when ready").heavy)
        let f = FakeField("Thanks for your help.", 21); guard case .ok(let t) = TextContext.capture(f) else { return XCTFail() }
        let s = RedlineSession(target: t, revised: t.original + " Let me know if you need anything."); XCTAssertEqual(s.hunks.count, 1); XCTAssertEqual(s.hunks[0].delCount, 0)
        _ = s.commit(f); XCTAssertEqual(f.text, "Thanks for your help. Let me know if you need anything.")
    }
    func testTranslationReplaces() {
        let f = FakeField("hello world", 3); guard case .ok(let t) = TextContext.capture(f) else { return XCTFail() }
        XCTAssertEqual(ReplaceSession(target: t, replacement: "xin chao").commit(f), .ok); XCTAssertEqual(f.text, "xin chao")
        let g = FakeField("hello world", 3); guard case .ok(let t2) = TextContext.capture(g) else { return XCTFail() }; g.commit("x")
        XCTAssertEqual(ReplaceSession(target: t2, replacement: "bad").commit(g), .textChanged)
    }
    func testRenderSegments() {
        let s = session(FakeField("send the file today", 3), "send the document today")
        XCTAssertEqual(RedlineRender.segments(s), [Segment("send the ", .plain), Segment("file", .deleted, hunk: 0), Segment("document", .inserted, hunk: 0), Segment(" today", .plain)])
        let s2 = session(FakeField("i think teh plan is god", 3), "I think the plan is good"); s2.toggle(0); s2.toggle(2)
        let text = RedlineRender.segments(s2).filter { $0.kind != .inserted }.map(\.text).joined()
        XCTAssertEqual(text, "I think teh plan is good"); XCTAssertEqual(RedlineRender.preview(s2), "I think teh plan is good")
    }
}

final class LedgerTests: XCTestCase {
    private let hour: Int64 = 3_600_000
    func testBeginBeforeAndFinish() {
        let store = MemoryTextStore(); let l = Ledger(store: store, clock: { 1000 })
        let id = l.begin(task: "fix", chars: 12, context: true, memory: false, exactText: "hello there")
        XCTAssertEqual(l.recent(1)[0].outcome, "sent"); XCTAssertTrue(store.text!.contains("hello there")); l.finish(id, outcome: "ok"); XCTAssertEqual(l.recent(1)[0].outcome, "ok")
    }
    func testExactTextPurgedButEntryStays() {
        var now: Int64 = 0; let store = MemoryTextStore(); let l = Ledger(store: store, clock: { now })
        l.begin(task: "fix", chars: 5, context: false, memory: false, exactText: "secret words"); now = 25 * hour; l.purge()
        XCTAssertNil(l.recent(1)[0].sentText); XCTAssertEqual(l.recent(1)[0].chars, 5); XCTAssertFalse(store.text!.contains("secret"))
        now = 31 * 24 * hour; l.purge(); XCTAssertTrue(l.recent(5).isEmpty)
    }
    func testOrderRestartAndSpecialCharacters() {
        var now: Int64 = 0; let store = MemoryTextStore(); let l = Ledger(store: store, clock: { now })
        l.begin(task: "fix", chars: 1, context: false, memory: false, exactText: nil); now = 5; l.begin(task: "translate", chars: 2, context: false, memory: false, exactText: "line\n\"quote\" \u{1F600}")
        XCTAssertEqual(l.recent(10).map(\.task), ["translate", "fix"])
        let again = Ledger(store: store, clock: { now }); XCTAssertEqual(again.recent(1)[0].sentText, "line\n\"quote\" \u{1F600}")
        let none = Ledger(store: MemoryTextStore(), clock: { 0 }, storeExactText: false); let s2 = MemoryTextStore(); _ = s2
        none.begin(task: "fix", chars: 1, context: false, memory: false, exactText: "secret"); XCTAssertNil(none.recent(1)[0].sentText)
        l.clear(); XCTAssertTrue(Ledger(store: store, clock: { now }).recent(5).isEmpty)
    }
}

final class SseParserTests: XCTestCase {
    func testSharedVectors() throws {
        let file = try Vectors.load("sse.json", as: Vectors.SseFile.self)
        XCTAssertGreaterThanOrEqual(file.cases.count, 20)
        for c in file.cases { let p = SseParser(); XCTAssertEqual(c.chunks.flatMap { p.feed($0) }, c.events, c.name) }
    }
}
