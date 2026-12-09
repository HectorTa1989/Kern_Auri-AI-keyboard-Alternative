import XCTest
@testable import KernCore

final class RedlineTests: XCTestCase {
    func testTokenizerVectors() throws {
        let file = try Vectors.load("redline-tokenize.json", as: Vectors.TokenizeFile.self)
        XCTAssertGreaterThanOrEqual(file.cases.count, 20)
        for c in file.cases { XCTAssertEqual(Redline.tokenize(c.text), c.tokens, c.name) }
    }

    func testDiffVectors() throws {
        let file = try Vectors.load("redline-diff.json", as: Vectors.DiffFile.self)
        XCTAssertGreaterThanOrEqual(file.cases.count, 30)
        for c in file.cases {
            let r = Redline.diff(c.original, c.revised)
            XCTAssertEqual(r.hunks, c.hunks, "\(c.name): hunks")
            XCTAssertEqual(r.heavy, c.heavy, "\(c.name): heavy")
        }
    }

    func testAcceptAllAndRejectAll() throws {
        let file = try Vectors.load("redline-diff.json", as: Vectors.DiffFile.self)
        for c in file.cases {
            let r = Redline.diff(c.original, c.revised)
            let all = Set(r.hunks.indices)
            XCTAssertEqual(Redline.apply(c.original, r.hunks, accepted: all), Redline.normalize(c.revised), "\(c.name): accept all")
            XCTAssertEqual(Redline.apply(c.original, r.hunks, accepted: []), Redline.normalize(c.original), "\(c.name): reject all")
        }
    }

    func testAcceptingOneHunkLeavesTheOthersAlone() {
        let o = "i think teh plan is god"
        let r = Redline.diff(o, "I think the plan is good")
        XCTAssertEqual(r.hunks.count, 3)
        XCTAssertEqual(Redline.apply(o, r.hunks, accepted: [1]), "i think the plan is god")
        XCTAssertEqual(Redline.apply(o, r.hunks, accepted: [0, 2]), "I think teh plan is good")
    }

    func testHunksAreOrderedAndNeverOverlap() throws {
        let file = try Vectors.load("redline-diff.json", as: Vectors.DiffFile.self)
        for c in file.cases {
            var end = 0
            for h in Redline.diff(c.original, c.revised).hunks {
                XCTAssertGreaterThanOrEqual(h.at, end, "\(c.name): overlap")
                end = h.at + h.delCount
            }
        }
    }

    struct LCG: RandomNumberGenerator {
        var s: UInt64
        mutating func next() -> UInt64 { s = s &* 6364136223846793005 &+ 1442695040888963407; return s }
    }

    func testRandomEditsKeepTheRoundTripInvariants() {
        var rng = LCG(s: 1234)
        let pool = ["the", "plan", "is", "good", "teh", "I", "i", "caf\u{E9}", "don't", "e-mail", "very", "bad", "idea",
                    "\u{1F600}", "Hello,", "world.", "\u{65E5}\u{672C}", "\u{645}\u{631}\u{62D}\u{628}\u{627}", "ch\u{E0}o", "5pm"]
        for _ in 0..<500 {
            var words = (0..<(1 + Int.random(in: 0..<14, using: &rng))).map { _ in pool.randomElement(using: &rng)! }
            let original = words.joined(separator: " ")
            for _ in 0..<(1 + Int.random(in: 0..<4, using: &rng)) {
                switch Int.random(in: 0..<4, using: &rng) {
                case 0: if !words.isEmpty { words.remove(at: Int.random(in: 0..<words.count, using: &rng)) }
                case 1: words.insert(pool.randomElement(using: &rng)!, at: Int.random(in: 0...words.count, using: &rng))
                case 2: if !words.isEmpty { words[Int.random(in: 0..<words.count, using: &rng)] = pool.randomElement(using: &rng)! }
                default: if !words.isEmpty { let i = Int.random(in: 0..<words.count, using: &rng); words[i] = words[i].uppercased() }
                }
            }
            let revised = words.joined(separator: " ")
            let r = Redline.diff(original, revised)
            XCTAssertEqual(Redline.apply(original, r.hunks, accepted: Set(r.hunks.indices)), Redline.normalize(revised), "accept all: [\(original)] -> [\(revised)]")
            XCTAssertEqual(Redline.apply(original, r.hunks, accepted: []), Redline.normalize(original), "reject all: [\(original)] -> [\(revised)]")
        }
    }
}
