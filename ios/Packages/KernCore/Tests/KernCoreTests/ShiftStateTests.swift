import XCTest
@testable import KernCore

final class ShiftStateTests: XCTestCase {
    func testSharedVectors() throws {
        let file = try Vectors.load("shift-state.json", as: Vectors.ShiftFile.self)
        XCTAssertGreaterThanOrEqual(file.cases.count, 20)
        for c in file.cases {
            var s = ShiftState()
            var upper: [Bool] = []
            for ev in c.events {
                switch ev.e {
                case "shiftTap": s.shiftTap(ev.t ?? 0)
                case "letter": upper.append(s.letter())
                case "other": break
                case "autoCap": s.autoCap(ev.v ?? false)
                case "reset": s.reset()
                default: XCTFail("unknown event \(ev.e)")
                }
            }
            XCTAssertEqual(upper, c.uppercase, "\(c.name): uppercase")
            XCTAssertEqual(s.mode.rawValue, c.mode, "\(c.name): mode")
        }
    }
}
