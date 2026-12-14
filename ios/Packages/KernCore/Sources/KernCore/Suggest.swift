import Foundation

/// QWERTY neighbours, so a slip to an adjacent key is cheaper than a random substitution.
public enum KeyDistance {
    private static let rows = ["qwertyuiop", "asdfghjkl", "zxcvbnm"]
    private static let order: [Character] = rows.flatMap { Array($0) }
    private static let pos: [Character: (Int, Int)] = {
        var m: [Character: (Int, Int)] = [:]
        for (r, row) in rows.enumerated() { for (c, ch) in row.enumerated() { m[ch] = (r, c) } }
        return m
    }()
    public static func adjacent(_ a: Character, _ b: Character) -> Bool {
        guard let pa = pos[a], let pb = pos[b], a != b else { return false }
        return abs(pa.0 - pb.0) <= 1 && abs(pa.1 - pb.1) <= 1
    }
    public static func neighbours(_ a: Character) -> [Character] { order.filter { adjacent(a, $0) } }
}

/// Damerau-Levenshtein with keyboard-aware costs: insert/delete 1.0, substitute 1.0 (0.6 for adjacent keys), transpose 0.6.
public enum WeightedEditDistance {
    public static let insertDelete = 1.0, substitute = 1.0, substituteAdjacent = 0.6, transpose = 0.6

    public static func distance(_ aStr: String, _ bStr: String, limit: Double = .greatestFiniteMagnitude) -> Double {
        if aStr == bStr { return 0 }
        let a = Array(aStr), b = Array(bStr)
        let n = a.count, m = b.count
        if Double(abs(n - m)) * insertDelete > limit { return .greatestFiniteMagnitude }
        var prev2 = [Double](repeating: 0, count: m + 1)
        var prev = (0...m).map { Double($0) * insertDelete }
        var cur = [Double](repeating: 0, count: m + 1)
        if n == 0 { return prev[m] }
        for i in 1...n {
            cur[0] = Double(i) * insertDelete
            var rowMin = cur[0]
            if m > 0 {
                for j in 1...m {
                    let sub: Double = a[i - 1] == b[j - 1] ? 0 : (KeyDistance.adjacent(a[i - 1], b[j - 1]) ? substituteAdjacent : substitute)
                    var best = min(prev[j] + insertDelete, cur[j - 1] + insertDelete, prev[j - 1] + sub)
                    if i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] { best = min(best, prev2[j - 2] + transpose) }
                    cur[j] = best
                    if best < rowMin { rowMin = best }
                }
            }
            if rowMin > limit { return .greatestFiniteMagnitude }
            swap(&prev2, &prev); swap(&prev, &cur)
        }
        return prev[m]
    }
}

/// A frequency-ranked word list. A linear scan: fine for the development list and the harness, to be replaced by a trie before a big list ships.
public final class WordList {
    private let freq: [String: Int64]
    private let ranked: [String]
    public init(_ counts: [String: Int64]) {
        freq = counts
        ranked = counts.sorted { $0.value != $1.value ? $0.value > $1.value : $0.key < $1.key }.map(\.key)
    }
    public var size: Int { ranked.count }
    public func contains(_ w: String) -> Bool { freq[w] != nil }
    public func frequency(_ w: String) -> Int64 { freq[w] ?? 0 }
    public func complete(_ prefix: String, _ n: Int = 3) -> [String] { Array(ranked.lazy.filter { $0.hasPrefix(prefix) }.prefix(n)) }
    public func candidates(_ typed: String, _ maxDistance: Double, _ n: Int = 3) -> [(String, Double)] {
        var out: [(word: String, d: Double, rank: Int)] = []
        for (i, w) in ranked.enumerated() { let d = WeightedEditDistance.distance(typed, w, limit: maxDistance); if d <= maxDistance { out.append((w, d, i)) } }
        out.sort { $0.d != $1.d ? $0.d < $1.d : ($0.rank < $1.rank) }
        return out.prefix(n).map { ($0.word, $0.d) }
    }
}

public enum Dictionaries {
    public static func words(_ lines: [String]) -> WordList {
        var m: [String: Int64] = [:]
        for l in lines where !l.isEmpty && !l.hasPrefix("#") {
            let p = l.components(separatedBy: "\t"); if p.count >= 2, let c = Int64(p[1].trimmingCharacters(in: .whitespaces)) { m[p[0].trimmingCharacters(in: .whitespaces).lowercased()] = c }
        }
        return WordList(m)
    }
    public static func bigrams(_ lines: [String]) -> [String: [String]] {
        var m: [String: [String]] = [:]
        for l in lines where !l.isEmpty && !l.hasPrefix("#") {
            let p = l.components(separatedBy: "\t"); if p.count >= 2 { m[p[0].trimmingCharacters(in: .whitespaces).lowercased()] = p[1].split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces).lowercased() }.filter { !$0.isEmpty } }
        }
        return m
    }
}

/// Words the person types that the shipped dictionary does not know. Trusted once seen twice.
public final class UserDictionary {
    private let store: TextStore
    private let trustAfter: Int
    private var counts: [(String, Int)] = []
    public init(store: TextStore, trustAfter: Int = 2) {
        self.store = store; self.trustAfter = trustAfter
        for l in (store.load() ?? "").split(separator: "\n") { let p = l.split(separator: "\t"); if p.count == 2, let c = Int(p[1]) { counts.append((String(p[0]), c)) } }
    }
    private func index(_ w: String) -> Int? { counts.firstIndex { $0.0 == w } }
    private func save() { store.save(counts.map { "\($0.0)\t\($0.1)" }.joined(separator: "\n")) }
    public func observe(_ word: String) {
        let w = word.lowercased(); guard w.count >= 2, w.count <= 40 else { return }
        if let i = index(w) { counts[i].1 += 1 } else { counts.append((w, 1)) }
        save()
    }
    public func add(_ word: String) {
        let w = word.lowercased(); guard (2...40).contains(w.count) else { return }
        if let i = index(w) { counts[i].1 = max(counts[i].1, trustAfter) } else { counts.append((w, trustAfter)) }
        save()
    }
    public func contains(_ word: String) -> Bool { index(word.lowercased()).map { counts[$0].1 >= trustAfter } ?? false }
    public func trustedWords() -> [String] { counts.filter { $0.1 >= trustAfter }.map(\.0) }
    public func forget(_ word: String) { if let i = index(word.lowercased()) { counts.remove(at: i); save() } }
    public func clear() { counts.removeAll(); save() }
}

public struct Suggestion: Equatable {
    public enum Kind { case typed, correction, completion, next }
    public let text: String
    public let kind: Kind
    public init(_ text: String, _ kind: Kind) { self.text = text; self.kind = kind }
}

public final class Suggester {
    private let words: WordList
    private let user: UserDictionary?
    private let bigrams: [String: [String]]
    private let maxDistance: Double
    private let fallbackNext = ["the", "to", "i"]

    public init(words: WordList, user: UserDictionary? = nil, bigrams: [String: [String]] = [:], maxDistance: Double = 1.2) {
        self.words = words; self.user = user; self.bigrams = bigrams; self.maxDistance = maxDistance
    }

    public func known(_ lower: String) -> Bool { words.contains(lower) || (user?.contains(lower) ?? false) }

    private func completions(_ lower: String, _ n: Int) -> [String] {
        let mine = (user?.trustedWords() ?? []).filter { $0.hasPrefix(lower) && $0 != lower }
        var seen = Set<String>(); var out: [String] = []
        for w in mine + words.complete(lower, n + 1) where w != lower && seen.insert(w).inserted { out.append(w); if out.count == n { break } }
        return out
    }

    public func suggest(prefix: String, previousWord: String?) -> [Suggestion] {
        if prefix.isEmpty { return (bigrams[previousWord?.lowercased() ?? ""] ?? fallbackNext).prefix(3).map { Suggestion($0, .next) } }
        let lower = prefix.lowercased()
        var out = [Suggestion(prefix, .typed)]
        let comps = completions(lower, 3).map { Suggestion(Suggester.matchCase(prefix, $0), .completion) }
        let fixes = known(lower) ? [] : words.candidates(lower, maxDistance, 2).map { Suggestion(Suggester.matchCase(prefix, $0.0), .correction) }
        for i in 0..<max(comps.count, fixes.count) { if i < comps.count { out.append(comps[i]) }; if i < fixes.count { out.append(fixes[i]) } }
        var seen = Set<String>(); return Array(out.filter { seen.insert($0.text).inserted }.prefix(3))
    }

    public func correction(_ typed: String) -> String? {
        guard typed.count >= 2, typed.allSatisfy({ $0.isLetter || $0 == "'" || $0 == "\u{2019}" }) else { return nil }
        let lower = typed.lowercased()
        if known(lower) { return nil }
        guard let best = words.candidates(lower, maxDistance, 1).first else { return nil }
        return Suggester.matchCase(typed, best.0)
    }

    public static func matchCase(_ typed: String, _ word: String) -> String {
        if typed.count > 1 && typed.allSatisfy({ !$0.isLetter || $0.isUppercase }) { return word.uppercased() }
        if typed.first?.isUppercase == true { return word.prefix(1).uppercased() + word.dropFirst() }
        return word
    }
}

public enum Tone: String, CaseIterable {
    case asSaid = "as_said", tidy, tight, easy, formal
    public var label: String { switch self { case .asSaid: return "As said"; case .tidy: return "Tidy"; case .tight: return "Tight"; case .easy: return "Easy"; case .formal: return "Formal" } }
    public var rephraseStyle: String? { switch self { case .asSaid: return nil; case .tidy: return "clearer"; case .tight: return "shorter"; case .easy: return "casual"; case .formal: return "formal" } }
    public static func byId(_ id: String?) -> Tone { Tone(rawValue: id ?? "") ?? .tidy }
}

public enum TranslateLanguages {
    public static let all: [(code: String, name: String)] = [
        ("en", "English"), ("es", "Spanish"), ("fr", "French"), ("de", "German"), ("pt", "Portuguese"), ("it", "Italian"),
        ("vi", "Vietnamese"), ("ja", "Japanese"), ("ko", "Korean"), ("zh-Hans", "Chinese (Simplified)"), ("ru", "Russian"), ("ar", "Arabic"),
    ]
}

public final class ClipboardHistory {
    private var items_: [String] = []
    private let max: Int, maxChars: Int
    public init(max: Int = 8, maxChars: Int = 500) { self.max = max; self.maxChars = maxChars }
    @discardableResult public func add(_ text: String) -> Bool {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.isEmpty || t.count > maxChars { return false }
        items_.removeAll { $0 == t }; items_.insert(t, at: 0)
        while items_.count > max { items_.removeLast() }
        return true
    }
    public func items() -> [String] { items_ }
    public func remove(_ t: String) { items_.removeAll { $0 == t } }
    public func clear() { items_.removeAll() }
}
