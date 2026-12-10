import XCTest
@testable import KernCore

final class ProposalLifecycleTests: XCTestCase {
    func testSharedScenarios() throws {
        let file = try Vectors.load("lifecycle.json", as: Vectors.LifecycleFile.self)
        XCTAssertGreaterThanOrEqual(file.cases.count, 30)
        for c in file.cases {
            var m = ProposalLifecycle(permission: PermissionStatus(rawValue: c.permission)!, sourceEnabled: c.sourceEnabled)
            var effects: [String] = []
            for name in c.events {
                guard let e = ProposalEvent(rawValue: name) else { XCTFail("unknown event \(name)"); continue }
                if let fx = m.handle(e) { effects.append(fx.rawValue) }
            }
            XCTAssertEqual(effects, c.effects, "\(c.name): effects")
            XCTAssertEqual(m.state.rawValue, c.state, "\(c.name): state")
        }
    }

    /// The first violated invariant from spec/actions/lifecycle.md, or nil.
    private func violation(_ perm: PermissionStatus, _ src: Bool, _ seq: [ProposalEvent]) -> String? {
        var m = ProposalLifecycle(permission: perm, sourceEnabled: src)
        var executes = 0, anyHold = false, anyEffect = false, approvedWhilePending = false, abandoned = false
        for e in seq {
            let before = m.state, terminalBefore = m.isTerminal
            if e == .holdCompleted { anyHold = true; if before == .pending { approvedWhilePending = true } }
            let fx = m.handle(e)
            if fx != nil { anyEffect = true }
            if fx == .execute {
                executes += 1
                if executes > 1 { return "execute emitted twice" }
                if !approvedWhilePending { return "execute without an approval" }
                if !m.sourceEnabled { return "execute with the source off" }
                if m.permission != .granted { return "execute without the permission" }
                if abandoned { return "execute after reject, expire or block" }
            }
            if terminalBefore && m.state != before { return "terminal state changed" }
            if terminalBefore && fx != nil { return "terminal state emitted an effect" }
            if [.rejected, .expired, .blocked].contains(m.state) && executes == 0 { abandoned = true }
            if [.backgrounded, .resumed, .retry].contains(e) && (fx != nil || m.state != before) { return "\(e) changed something" }
        }
        if !anyHold && anyEffect { return "effect without any approval" }
        return nil
    }

    func testEverySequenceOfUpToFourEventsKeepsTheInvariants() {
        let events = ProposalEvent.allCases
        let contexts: [(PermissionStatus, Bool)] = [.unknown, .granted, .denied].flatMap { p in [true, false].map { (p, $0) } }
        var count = 0
        for len in 1...4 {
            var idx = [Int](repeating: 0, count: len)
            while true {
                let seq = idx.map { events[$0] }
                for (p, s) in contexts {
                    if let v = violation(p, s, seq) { XCTFail("\(v): perm=\(p) src=\(s) events=\(seq)"); return }
                    count += 1
                }
                var k = 0
                while k < len { idx[k] += 1; if idx[k] < events.count { break }; idx[k] = 0; k += 1 }
                if k == len { break }
            }
        }
        XCTAssertGreaterThan(count, 300_000)
    }

    struct LCG: RandomNumberGenerator {
        var s: UInt64
        mutating func next() -> UInt64 { s = s &* 6364136223846793005 &+ 1442695040888963407; return s }
    }

    func testLongRandomSequencesKeepTheInvariants() {
        var rng = LCG(s: 2026)
        let events = ProposalEvent.allCases
        let perms: [PermissionStatus] = [.unknown, .granted, .denied]
        for _ in 0..<20_000 {
            let seq = (0..<40).map { _ in events.randomElement(using: &rng)! }
            let p = perms.randomElement(using: &rng)!, s = Bool.random(using: &rng)
            if let v = violation(p, s, seq) { XCTFail("\(v): perm=\(p) src=\(s) events=\(seq)"); return }
        }
    }

    func testTheExecutorIsReachableAtAll() {
        var m = ProposalLifecycle(permission: .granted, sourceEnabled: true)
        XCTAssertNil(m.handle(.shown))
        XCTAssertEqual(m.handle(.holdCompleted), .execute)
    }
}
