import Foundation
@testable import KernCore

/// A text field in memory with a cursor or a selection. Units are Characters, like the real adapter.
class FakeField: FieldAccess {
    var chars: [Character]
    var selStart: Int
    var selEnd: Int
    var caps = false
    init(_ text: String, _ cursor: Int, selEnd: Int? = nil) { chars = Array(text); selStart = cursor; self.selEnd = selEnd ?? cursor }
    var text: String { String(chars) }
    func textBeforeCursor(_ n: Int) -> String { String(chars[max(0, selStart - n)..<selStart]) }
    func textAfterCursor(_ n: Int) -> String { String(chars[selEnd..<min(chars.count, selEnd + n)]) }
    func selectedText() -> String? { selEnd > selStart ? String(chars[selStart..<selEnd]) : nil }
    func commit(_ t: String) { chars.replaceSubrange(selStart..<selEnd, with: Array(t)); selStart += t.count; selEnd = selStart }
    func deleteAroundCursor(before: Int, after: Int) { chars.removeSubrange((selStart - before)..<(selEnd + after)); selStart -= before; selEnd = selStart }
    func capsNow() -> Bool { caps }
}

/// A field whose caps mode follows sentence starts, like a text field with CAP_SENTENCES.
final class SentenceField: FakeField {
    override func capsNow() -> Bool {
        let b = textBeforeCursor(8)
        if b.isEmpty || b.last!.isNewline { return true }
        return b.range(of: "[.!?]\\s+$", options: .regularExpression) != nil
    }
}
