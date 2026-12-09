import XCTest
@testable import KernCore

final class LayoutsTests: XCTestCase {
    private func keys(_ rows: [Row]) -> [Key] { rows.flatMap { $0.keys } }

    func testEveryRowFitsItsLayoutWidth() {
        for (id, l) in Layouts.all { for (lid, rows) in l.layers { for (r, row) in rows.enumerated() {
            XCTAssertLessThanOrEqual(row.totalWidth, l.width + 1e-9, "\(id)/\(lid) row \(r)")
        } } }
    }

    func testEveryLayerHasBackspaceAndTextLayersHaveSpaceReturnAndGlobe() {
        for (id, l) in Layouts.all { for (lid, rows) in l.layers {
            let ks = keys(rows)
            XCTAssertTrue(ks.contains { if case .backspace = $0 { return true } else { return false } }, "\(id)/\(lid) backspace")
            if l.kind == "text" {
                XCTAssertTrue(ks.contains { if case .space = $0 { return true } else { return false } }, "\(id)/\(lid) space")
                XCTAssertTrue(ks.contains { if case .returnKey = $0 { return true } else { return false } }, "\(id)/\(lid) return")
                XCTAssertTrue(ks.contains { if case .nextKeyboard = $0 { return true } else { return false } }, "\(id)/\(lid) next keyboard")
            }
        } }
    }

    func testLayerKeysPointAtExistingLayers() {
        for (id, l) in Layouts.all { for (lid, rows) in l.layers { for k in keys(rows) {
            if case .layer(let to, _, _) = k { XCTAssertNotNil(l.layers[to], "\(id)/\(lid) -> \(to)") }
        } } }
    }

    func testNoDuplicateCharactersInsideALayer() {
        for (id, l) in Layouts.all { for (lid, rows) in l.layers {
            let chars: [String] = keys(rows).compactMap { if case .char(let c, _, _, _) = $0 { return c } else { return nil } }
            XCTAssertEqual(chars.count, Set(chars).count, "\(id)/\(lid)")
        } }
    }

    func testEnglishLettersLayerIsQwerty() {
        let rows = Layouts.all["en-qwerty"]!.layers["letters"]!
        func chars(_ r: Row) -> String { r.keys.compactMap { if case .char(let c, _, _, _) = $0 { return c } else { return nil } }.joined() }
        XCTAssertEqual(chars(rows[0]), "qwertyuiop")
        XCTAssertEqual(chars(rows[1]), "asdfghjkl")
        XCTAssertEqual(chars(rows[2]), "zxcvbnm")
        if case .char(_, let shift, _, _) = rows[0].keys[0] { XCTAssertEqual(shift, "Q") } else { XCTFail("first key is not a char") }
    }

    func testKeyboardTypeMapsPointAtRealLayers() {
        for (name, target) in Layouts.iosKeyboardTypes.merging(Layouts.androidInputTypes, uniquingKeysWith: { a, _ in a }) {
            let parts = target.split(separator: "/").map(String.init)
            XCTAssertNotNil(Layouts.all[parts[0]]?.layers[parts[1]], "\(name) -> \(target)")
        }
    }

    func testNumberDecimalAndPhoneFieldsGetPadLayouts() {
        for n in ["numberPad", "phonePad", "decimalPad", "asciiCapableNumberPad"] {
            let id = Layouts.iosKeyboardTypes[n]!.split(separator: "/").map(String.init)[0]
            XCTAssertEqual(Layouts.all[id]?.kind, "pad", n)
        }
        for n in ["number", "numberDecimal", "phone"] {
            let id = Layouts.androidInputTypes[n]!.split(separator: "/").map(String.init)[0]
            XCTAssertEqual(Layouts.all[id]?.kind, "pad", n)
        }
    }
}
