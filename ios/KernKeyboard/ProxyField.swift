import UIKit
import KernCore

/// UIKit boundary for the pure Swift keyboard controller. The proxy belongs to the active host field.
final class ProxyField: FieldAccess {
    unowned let owner: UIInputViewController
    init(owner: UIInputViewController) { self.owner = owner }
    private var proxy: UITextDocumentProxy { owner.textDocumentProxy }

    func textBeforeCursor(_ n: Int) -> String { String((proxy.documentContextBeforeInput ?? "").suffix(n)) }
    func textAfterCursor(_ n: Int) -> String { String((proxy.documentContextAfterInput ?? "").prefix(n)) }
    func selectedText() -> String? { proxy.selectedText }
    func commit(_ text: String) { proxy.insertText(text) }

    func deleteAroundCursor(before: Int, after: Int) {
        // Apple documents forward deletion as moving the insertion point then deleting backwards.
        let availableAfter = min(after, textAfterCursor(after).count)
        if availableAfter > 0 {
            proxy.adjustTextPosition(byCharacterOffset: availableAfter)
            for _ in 0..<availableAfter { proxy.deleteBackward() }
        }
        let availableBefore = min(before, textBeforeCursor(before).count)
        for _ in 0..<availableBefore { proxy.deleteBackward() }
    }

    func capsNow() -> Bool {
        let before = proxy.documentContextBeforeInput ?? ""
        return before.isEmpty || before.last == "\n" ||
            before.trimmingCharacters(in: .whitespaces).last.map { ".!?".contains($0) } == true
    }
}
