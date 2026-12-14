import Foundation

public enum CommitResult: Equatable { case ok, textChanged }

/// The state behind the redline sheet: the proposed change, which hunks were accepted, and the one commit.
public final class RedlineSession {
    public let target: Target
    public let result: RedlineResult
    private var accepted = Set<Int>()

    public init(target: Target, revised: String) {
        self.target = target
        self.result = Redline.diff(target.original, revised)
    }

    public var hunks: [Hunk] { result.hunks }
    public var heavy: Bool { result.heavy }
    public var unchanged: Bool { hunks.isEmpty }
    public var acceptedCount: Int { accepted.count }

    public func toggle(_ i: Int) {
        guard hunks.indices.contains(i) else { return }
        if accepted.contains(i) { accepted.remove(i) } else { accepted.insert(i) }
    }
    public func isAccepted(_ i: Int) -> Bool { accepted.contains(i) }

    public func primaryLabel() -> String { accepted.isEmpty ? "Accept all" : "Apply \(accepted.count)" }
    public func primaryText() -> String { Redline.apply(target.original, hunks, accepted: accepted.isEmpty ? Set(hunks.indices) : accepted) }

    public func commit(_ field: FieldAccess) -> CommitResult {
        TextContext.commit(field, target, primaryText()) ? .ok : .textChanged
    }
}

/// For translation: a replacement, not a redline.
public final class ReplaceSession {
    public let target: Target
    public let replacement: String
    public init(target: Target, replacement: String) { self.target = target; self.replacement = replacement }
    public func commit(_ field: FieldAccess) -> CommitResult { TextContext.commit(field, target, replacement) ? .ok : .textChanged }
}

public struct Segment: Equatable {
    public enum Kind { case plain, deleted, inserted, settled }
    public let text: String
    public let kind: Kind
    public let hunk: Int
    public init(_ text: String, _ kind: Kind, hunk: Int = -1) { self.text = text; self.kind = kind; self.hunk = hunk }
}

public enum RedlineRender {
    /// The original text interleaved with each hunk's markup, in order.
    public static func segments(_ s: RedlineSession) -> [Segment] {
        let toks = Redline.tokenize(s.target.original)
        var out: [Segment] = []
        var pos = 0
        func plain(_ upTo: Int) { if upTo > pos { out.append(Segment(toks[pos..<upTo].joined(), .plain)); pos = upTo } }
        for (i, h) in s.hunks.enumerated() {
            plain(h.at)
            if s.isAccepted(i) { if !h.ins.isEmpty { out.append(Segment(h.ins, .settled, hunk: i)) } }
            else {
                if !h.del.isEmpty { out.append(Segment(h.del, .deleted, hunk: i)) }
                if !h.ins.isEmpty { out.append(Segment(h.ins, .inserted, hunk: i)) }
            }
            pos = h.at + h.delCount
        }
        plain(toks.count)
        return out
    }
    public static func preview(_ s: RedlineSession) -> String { s.primaryText() }
}
