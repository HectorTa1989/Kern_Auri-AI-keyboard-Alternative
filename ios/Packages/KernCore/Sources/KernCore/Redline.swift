import Foundation

public struct Hunk: Equatable, Codable, Sendable {
    public let at: Int
    public let delCount: Int
    public let del: String
    public let ins: String
    public init(at: Int, delCount: Int, del: String, ins: String) {
        self.at = at; self.delCount = delCount; self.del = del; self.ins = ins
    }
}

public struct RedlineResult: Equatable, Sendable {
    public let hunks: [Hunk]
    public let heavy: Bool
}

/// Implements spec/redline/README.md. The three implementations (this, Kotlin, Node reference) must agree
/// on spec/vectors/redline-*.json.
public enum Redline {
    enum Cls { case cjk, space, word, other }
    static let joiners: Set<String> = ["'", "\u{2019}", "-"]

    public static func normalize(_ s: String) -> String { s.precomposedStringWithCanonicalMapping }

    static func isCjk(_ c: Int) -> Bool {
        (0x3400...0x4DBF).contains(c) || (0x4E00...0x9FFF).contains(c) || (0xF900...0xFAFF).contains(c) ||
        (0x20000...0x2A6DF).contains(c) || (0x3040...0x30FF).contains(c)
    }

    static func isSpace(_ c: Int) -> Bool {
        (9...13).contains(c) || c == 0x20 || c == 0x85 || c == 0xA0 || c == 0x1680 ||
        (0x2000...0x200A).contains(c) || c == 0x2028 || c == 0x2029 || c == 0x202F || c == 0x205F || c == 0x3000
    }

    static func classify(_ ch: Character) -> Cls {
        guard let first = ch.unicodeScalars.first else { return .other }
        let cp = Int(first.value)
        if isCjk(cp) { return .cjk }
        if isSpace(cp) { return .space }
        switch first.properties.generalCategory {
        case .uppercaseLetter, .lowercaseLetter, .titlecaseLetter, .modifierLetter, .otherLetter,
             .decimalNumber, .letterNumber, .otherNumber, .nonspacingMark, .spacingMark, .enclosingMark:
            return .word
        default:
            return .other
        }
    }

    public static func tokenize(_ text: String) -> [String] {
        let cl = Array(normalize(text))
        var tokens: [String] = []
        var cur: String? = nil
        var curCls: Cls? = nil
        var lastWord = false
        func flush() { if let c = cur { tokens.append(c) }; cur = nil; curCls = nil }
        for k in 0..<cl.count {
            let c = cl[k]
            let cls = classify(c)
            if cls == .cjk || cls == .other {
                if joiners.contains(String(c)), curCls == .word, lastWord, k + 1 < cl.count, classify(cl[k + 1]) == .word {
                    cur!.append(c); lastWord = false; continue
                }
                flush(); tokens.append(String(c)); continue
            }
            if cur != nil && curCls == cls { cur!.append(c); lastWord = cls == .word }
            else { flush(); cur = String(c); curCls = cls; lastWord = cls == .word }
        }
        flush()
        return tokens
    }

    static func isSpaceToken(_ t: String) -> Bool { t.first.map { classify($0) == .space } ?? false }

    enum Op { case eq, del, ins }

    static func diffOps(_ a: [String], _ b: [String]) -> [(Op, String)] {
        let n = a.count, m = b.count
        var l = [[Int]](repeating: [Int](repeating: 0, count: m + 1), count: n + 1)
        if n > 0 && m > 0 {
            for i in stride(from: n - 1, through: 0, by: -1) {
                for j in stride(from: m - 1, through: 0, by: -1) {
                    l[i][j] = a[i] == b[j] ? l[i + 1][j + 1] + 1 : max(l[i + 1][j], l[i][j + 1])
                }
            }
        }
        var ops: [(Op, String)] = []
        var i = 0, j = 0
        while i < n && j < m {
            if a[i] == b[j] { ops.append((.eq, a[i])); i += 1; j += 1 }
            else if l[i + 1][j] >= l[i][j + 1] { ops.append((.del, a[i])); i += 1 }
            else { ops.append((.ins, b[j])); j += 1 }
        }
        while i < n { ops.append((.del, a[i])); i += 1 }
        while j < m { ops.append((.ins, b[j])); j += 1 }
        return ops
    }

    final class Run {
        let at: Int
        var del: [String] = []
        var ins: [String] = []
        init(at: Int) { self.at = at }
    }

    public static func diff(_ original: String, _ revised: String) -> RedlineResult {
        let a = tokenize(original), b = tokenize(revised)
        let ops = diffOps(a, b)
        var runs: [Run] = []
        var oi = 0
        var run: Run? = nil
        for (op, tok) in ops {
            if op == .eq { run = nil; oi += 1; continue }
            if run == nil { let r = Run(at: oi); runs.append(r); run = r }
            if op == .del { run!.del.append(tok); oi += 1 } else { run!.ins.append(tok) }
        }
        var hunks: [Hunk] = []
        for r in runs {
            if let last = hunks.last {
                let gap = Array(a[(last.at + last.delCount)..<r.at])
                if gap.count == 1 && isSpaceToken(gap[0]) {
                    hunks[hunks.count - 1] = Hunk(
                        at: last.at, delCount: last.delCount + 1 + r.del.count,
                        del: last.del + gap[0] + r.del.joined(), ins: last.ins + gap[0] + r.ins.joined())
                    continue
                }
            }
            hunks.append(Hunk(at: r.at, delCount: r.del.count, del: r.del.joined(), ins: r.ins.joined()))
        }
        let na = a.filter { !isSpaceToken($0) }.count
        let nb = b.filter { !isSpaceToken($0) }.count
        let changed = ops.filter { $0.0 != .eq && !isSpaceToken($0.1) }.count
        let heavy = na > 0 && nb > 0 && max(na, nb) >= 4 && changed * 2 > na + nb
        return RedlineResult(hunks: hunks, heavy: heavy)
    }

    /// Applies the hunks whose index is in `accepted`; the others keep the original text.
    public static func apply(_ original: String, _ hunks: [Hunk], accepted: Set<Int>) -> String {
        let toks = tokenize(original)
        var out = ""
        var pos = 0
        for (k, h) in hunks.enumerated() {
            if h.at > pos { out += toks[pos..<h.at].joined() }
            out += accepted.contains(k) ? h.ins : h.del
            pos = h.at + h.delCount
        }
        if pos < toks.count { out += toks[pos...].joined() }
        return out
    }
}
