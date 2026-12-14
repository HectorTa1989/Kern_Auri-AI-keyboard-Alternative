import XCTest
@testable import KernCore

private final class FakePort: GatewayPort {
    var reply: (TransformRequest) -> String
    var requests: [TransformRequest] = []
    var error: GatewayError?
    var ledgerCheck: (() -> Void)?
    init(_ reply: @escaping (TransformRequest) -> String = { $0.text }) { self.reply = reply }
    func transform(_ req: TransformRequest, cancel: Cancel, onEvent: @escaping (TransformEvent) -> Void) throws -> TransformResult {
        ledgerCheck?(); requests.append(req)
        if let e = error { throw e }
        return TransformResult(text: reply(req), tokensIn: 1, tokensOut: 1)
    }
}

private final class FlowRig {
    let gw: FakePort
    let ledger = Ledger(store: MemoryTextStore(), clock: { 0 })
    var states: [String] = []
    var last: ToolState = .idle
    var queue: [() -> Void]?
    var flow: ToolFlow!
    init(_ gw: FakePort = FakePort(), queued: Bool = false) {
        self.gw = gw; if queued { queue = [] }
        flow = ToolFlow(ledger: ledger, gateway: gw, background: { [unowned self] f in if self.queue != nil { self.queue!.append(f) } else { f() } }, main: { $0() })
    }
    func run(_ tool: Tool, _ f: FakeField, kind: FieldKind = FieldKind.from(IOSTraits()), tone: Tone = .tidy, lang: String? = nil) { flow.run(tool, field: f, kind: kind, tone: tone, languageCode: lang) { [unowned self] s in self.last = s } }
    func drain() { while let q = queue?.first { queue!.removeFirst(); q() } }
    var message: String? { if case .message(let m) = last { return m }; return nil }
}

final class ToolFlowTests: XCTestCase {
    func testFixGivesARedlineAndApplyFixesTheField() {
        let r = FlowRig(FakePort { _ in "I think the plan is good" }); let f = FakeField("i think teh plan is god", 5)
        r.run(.fix, f)
        guard case .redline(_, let s) = r.last else { return XCTFail("\(r.last)") }
        XCTAssertEqual(s.hunks.count, 3); XCTAssertEqual(r.flow.apply(f), .ok); XCTAssertEqual(f.text, "I think the plan is good")
    }
    func testLedgerEntryExistsBeforeTheRequest() {
        let gw = FakePort(); let r = FlowRig(gw)
        gw.ledgerCheck = { XCTAssertEqual(r.ledger.recent(5).count, 1); XCTAssertEqual(r.ledger.recent(1)[0].outcome, "sent") }
        r.run(.fix, FakeField("hello", 2)); XCTAssertEqual(r.ledger.recent(1)[0].outcome, "ok"); XCTAssertEqual(gw.requests.count, 1)
    }
    func testPrivateFieldsNeverReachTheGatewayOrTheLedger() {
        let r = FlowRig(); var t = IOSTraits(); t.isSecure = true
        r.run(.fix, FakeField("secret", 3), kind: FieldKind.from(t)); XCTAssertEqual(r.message, "AI is off in password fields."); XCTAssertTrue(r.gw.requests.isEmpty); XCTAssertTrue(r.ledger.recent(5).isEmpty)
    }
    func testEmptyAndTooLong() {
        let r = FlowRig(); r.run(.fix, FakeField("   ", 1)); XCTAssertEqual(r.message, "Nothing to work on yet. Type or select some text.")
        r.run(.fix, FakeField(String(repeating: "a", count: 2001), 3)); XCTAssertEqual(r.message, "That text is too long. Select a shorter part."); XCTAssertTrue(r.gw.requests.isEmpty)
    }
    func testToneStyleAndLanguage() {
        let r = FlowRig(); r.run(.rephrase, FakeField("hello there", 2), tone: .tight); r.run(.rephrase, FakeField("hello there", 2), tone: .asSaid)
        r.run(.translate, FakeField("hello there", 2), lang: "vi"); r.run(.translate, FakeField("hello there", 2))
        XCTAssertEqual(r.gw.requests.map(\.style), ["shorter", "clearer", nil, nil]); XCTAssertEqual(r.gw.requests.map(\.targetLang), [nil, nil, "vi", "en"])
    }
    func testTranslateAndContinue() {
        let r = FlowRig(FakePort { _ in "xin chao" }); let f = FakeField("hello", 2); r.run(.translate, f, lang: "vi")
        guard case .replacement = r.last else { return XCTFail() }; XCTAssertEqual(r.flow.apply(f), .ok); XCTAssertEqual(f.text, "xin chao")
        let r2 = FlowRig(FakePort { _ in " Let me know if you need anything." }); let g = FakeField("Thanks for your help.", 21); r2.run(.continue, g)
        guard case .redline(_, let s) = r2.last else { return XCTFail() }; XCTAssertEqual(s.hunks.count, 1); _ = r2.flow.apply(g); XCTAssertEqual(g.text, "Thanks for your help. Let me know if you need anything.")
        let r3 = FlowRig(FakePort { _ in "Let me know." }); let h = FakeField("Thanks.", 7); r3.run(.continue, h); _ = r3.flow.apply(h); XCTAssertEqual(h.text, "Thanks. Let me know.")
    }
    func testUnchangedBlankAndEdges() {
        let r = FlowRig(); r.run(.fix, FakeField("all fine here", 3)); XCTAssertEqual(r.message, "Looks good. No changes needed.")
        let b = FlowRig(FakePort { _ in "  \n" }); b.run(.fix, FakeField("hello", 2)); XCTAssertEqual(b.message, "Something went wrong on our side. Try again.")
        XCTAssertEqual(ToolFlow.matchEdges("  hi\n", "\n hello  "), "  hello\n"); XCTAssertEqual(ToolFlow.matchEdges("hi", " hello\n"), "hello")
    }
    func testGatewayErrors() {
        let r = FlowRig(); r.gw.error = GatewayError("quota"); r.run(.fix, FakeField("hello", 2))
        XCTAssertEqual(r.message, "You've used today's free allowance. It resets at midnight."); XCTAssertEqual(r.ledger.recent(1)[0].outcome, "quota")
        r.gw.error = GatewayError("network", sent: false); r.run(.fix, FakeField("hello", 2)); XCTAssertEqual(r.message, "Couldn't reach the server. Your text wasn't sent.")
    }
    func testStaleAnswerIsIgnoredAndCancelDrops() {
        let r = FlowRig(FakePort { _ in "HELLO" }, queued: true); r.run(.fix, FakeField("hello", 2)); r.run(.rephrase, FakeField("hello", 2)); r.drain()
        guard case .redline(let tool, _) = r.last else { return XCTFail() }; XCTAssertEqual(tool, .rephrase); XCTAssertEqual(r.ledger.recent(2).reversed().map(\.outcome), ["cancelled", "ok"])
        let c = FlowRig(queued: true); c.run(.fix, FakeField("hello", 2)); c.flow.cancel(); c.drain()
        if case .idle = c.flow.state {} else { XCTFail() }
    }
    func testApplyWithNothingAndAfterTyping() {
        XCTAssertNil(FlowRig().flow.apply(FakeField("x", 1)))
        let r = FlowRig(FakePort { _ in "Hello" }); let f = FakeField("hello", 5); r.run(.fix, f); f.commit("!"); XCTAssertEqual(r.flow.apply(f), .textChanged); XCTAssertEqual(f.text, "hello!")
    }
    func testContextOnlyWhenThereIsSome() {
        let r = FlowRig(); r.run(.fix, FakeField("hello", 2)); XCTAssertNil(r.gw.requests[0].before); XCTAssertFalse(r.ledger.recent(1)[0].context)
        r.run(.fix, FakeField("Intro\nhello", 8)); XCTAssertEqual(r.gw.requests[1].before, "Intro\n"); XCTAssertTrue(r.ledger.recent(1)[0].context)
    }
}

/// Live checks against a running dev gateway (see scripts/e2e.sh). Skipped unless KERN_E2E_URL is set.
final class GatewayClientLiveTests: XCTestCase {
    private func client() throws -> GatewayClient {
        guard let url = ProcessInfo.processInfo.environment["KERN_E2E_URL"] else { throw XCTSkip("set KERN_E2E_URL to run against a dev gateway") }
        return GatewayClient(baseURL: url, appVersion: "e2e", locale: "en-US", attestation: { ["deviceHint": "swift-e2e-\(UUID().uuidString)"] })
    }
    func testFixStreamsAndCaches() throws {
        let c = try client(); var events: [TransformEvent] = []
        let r = try c.transform(TransformRequest(task: "fix", text: "hey sara, i wanted teh plan", before: "Hi.")) { events.append($0) }
        XCTAssertEqual(r.text, "Hey sara, I wanted the plan"); XCTAssertGreaterThan(events.count, 2); if case .done = events.last! {} else { XCTFail() }
        XCTAssertEqual(try c.transform(TransformRequest(task: "fix", text: "dont stop")).text, "Don't stop")
    }
    func testUnicodeSurvivesSplitPackets() throws {
        let c = try client(); let s = "Xin chào các bạn 👋 日本語 café"
        XCTAssertEqual(try c.transform(TransformRequest(task: "fix", text: s)).text, s)
    }
    func testErrorsAndCancel() throws {
        let c = try client()
        XCTAssertThrowsError(try c.transform(TransformRequest(task: "fix", text: String(repeating: "a", count: 2001)))) { XCTAssertEqual(($0 as? GatewayError)?.code, "too_long") }
        XCTAssertThrowsError(try c.transform(TransformRequest(task: "rephrase", text: "hi", style: "nope"))) { XCTAssertEqual(($0 as? GatewayError)?.code, "unsupported") }
        let cancel = Cancel(); var got = 0; let start = Date()
        XCTAssertThrowsError(try c.transform(TransformRequest(task: "fix", text: String(repeating: "teh ", count: 450)), cancel: cancel) { if case .delta = $0 { got += 1; if got == 2 { cancel.cancel() } } }) { XCTAssertEqual(($0 as? GatewayError)?.code, "cancelled") }
        XCTAssertLessThan(Date().timeIntervalSince(start), 3)
    }
    func testNobodyHome() {
        let c = GatewayClient(baseURL: "http://127.0.0.1:1", appVersion: "e2e", locale: "en", attestation: { [:] }, connectTimeout: 2)
        XCTAssertThrowsError(try c.transform(TransformRequest(task: "fix", text: "x"))) { let e = $0 as? GatewayError; XCTAssertEqual(e?.code, "network"); XCTAssertEqual(e?.sent, false) }
    }
}
