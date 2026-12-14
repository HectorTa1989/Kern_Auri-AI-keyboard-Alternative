import Foundation

public struct KeyRect {
    public let key: Key
    public let row: Int
    public let index: Int
    public let left: Double, top: Double, right: Double, bottom: Double
    public var centerX: Double { (left + right) / 2 }
}

public enum KeyGeometry {
    public static func layout(rows: [Row], layoutWidth: Double, width: Double, height: Double, gap: Double = 0, padding: Double = 0) -> [KeyRect] {
        if rows.isEmpty { return [] }
        let unit = (width - 2 * padding) / layoutWidth
        let rowH = (height - 2 * padding) / Double(rows.count)
        var out: [KeyRect] = []
        for (r, row) in rows.enumerated() {
            var x = padding + row.inset * unit
            let top = padding + Double(r) * rowH
            for (i, k) in row.keys.enumerated() {
                let w = k.width * unit
                out.append(KeyRect(key: k, row: r, index: i, left: x + gap / 2, top: top + gap / 2, right: x + w - gap / 2, bottom: top + rowH - gap / 2))
                x += w
            }
        }
        return out
    }

    /// Nearest-key hit test with no dead zones. Spacers are never hit.
    public static func hit(_ rects: [KeyRect], x: Double, y: Double) -> KeyRect? {
        let tappable = rects.filter { if case .spacer = $0.key { return false }; return true }
        if tappable.isEmpty { return nil }
        let rows = Dictionary(grouping: tappable, by: \.row)
        func vdist(_ ks: [KeyRect]) -> Double { let t = ks.map(\.top).min()!, b = ks.map(\.bottom).max()!; return y < t ? t - y : (y > b ? y - b : 0) }
        guard let rowKeys = rows.min(by: { (vdist($0.value), $0.key) < (vdist($1.value), $1.key) })?.value else { return nil }
        func hdist(_ k: KeyRect) -> Double { x < k.left ? k.left - x : (x > k.right ? x - k.right : 0) }
        return rowKeys.min { (hdist($0), $0.index) < (hdist($1), $1.index) }
    }
}
