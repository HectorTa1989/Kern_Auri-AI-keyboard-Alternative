import Foundation

/// The few things the keyboard needs from the text field it types into. On iOS this wraps UITextDocumentProxy.
/// Lengths are counted in Characters (what `deleteBackward()` removes), so one emoji or accented letter is one unit.
public protocol FieldAccess: AnyObject {
    func textBeforeCursor(_ n: Int) -> String
    func textAfterCursor(_ n: Int) -> String
    /// The selected text, or nil or empty when nothing is selected.
    func selectedText() -> String?
    /// Inserts `text`, replacing the selection if there is one.
    func commit(_ text: String)
    func deleteAroundCursor(before: Int, after: Int)
    /// True when the field wants the next letter capitalised.
    func capsNow() -> Bool
    func batch(_ block: () -> Void)
}

public extension FieldAccess {
    func batch(_ block: () -> Void) { block() }
}

public struct Target: Equatable {
    public enum Kind { case selection, paragraph }
    public let kind: Kind
    public let original: String
    public let beforeLen: Int
    public let afterLen: Int
    public let contextBefore: String
    public let contextAfter: String
}

public enum Capture: Equatable {
    case ok(Target)
    case empty
    case tooLong
}

public enum TextContext {
    public static let maxChars = 2000
    private static let contextChars = 500
    private static let window = 4000

    static func scalars(_ s: String) -> Int { s.unicodeScalars.count }

    /// The selection if there is one, otherwise the paragraph around the cursor.
    public static func capture(_ f: FieldAccess, maxChars: Int = TextContext.maxChars) -> Capture {
        let before = f.textBeforeCursor(window)
        let after = f.textAfterCursor(window)
        if let sel = f.selectedText(), !sel.isEmpty {
            if sel.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return .empty }
            if scalars(sel) > maxChars { return .tooLong }
            return .ok(Target(kind: .selection, original: sel, beforeLen: 0, afterLen: 0, contextBefore: String(before.suffix(contextChars)), contextAfter: String(after.prefix(contextChars))))
        }
        let beforePara = before.lastIndex(where: { $0.isNewline }).map { String(before[before.index(after: $0)...]) } ?? before
        let afterPara = after.firstIndex(where: { $0.isNewline }).map { String(after[..<$0]) } ?? after
        let original = beforePara + afterPara
        if original.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return .empty }
        if scalars(original) > maxChars { return .tooLong }
        return .ok(Target(
            kind: .paragraph, original: original, beforeLen: beforePara.count, afterLen: afterPara.count,
            contextBefore: String(String(before.dropLast(beforePara.count)).suffix(contextChars)),
            contextAfter: String(String(after.dropFirst(afterPara.count)).prefix(contextChars))))
    }

    /// Replaces the target with `newText` in one operation, only if the field still holds exactly what was captured.
    @discardableResult
    public static func commit(_ f: FieldAccess, _ t: Target, _ newText: String) -> Bool {
        guard case .ok(let cur) = capture(f) else { return false }
        if cur.kind != t.kind || cur.original != t.original || cur.beforeLen != t.beforeLen || cur.afterLen != t.afterLen { return false }
        f.batch {
            if t.kind == .paragraph { f.deleteAroundCursor(before: t.beforeLen, after: t.afterLen) }
            f.commit(newText)
        }
        return true
    }
}
