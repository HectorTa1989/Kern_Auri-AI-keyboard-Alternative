import Foundation

public enum AutoCap { case none, words, sentences, characters }
public enum ReturnAction: Equatable { case newline, go, search, send, next, done, previous }

/// The traits of an iOS text field as plain strings, so this package needs no UIKit. The keyboard maps
/// UIKeyboardType, UIReturnKeyType and UITextAutocapitalizationType to these names.
public struct IOSTraits {
    public var keyboardType = "default"
    public var returnKeyType = "default"
    public var autocapitalization = "sentences"      // none, words, sentences, allCharacters
    public var isSecure = false
    public var autocorrection = "default"            // default, no, yes
    public var spellChecking = "default"
    public init() {}
}

public struct FieldKind: Equatable {
    public let layoutRef: String
    public let isPrivate: Bool
    public let autoCap: AutoCap
    public let returnAction: ReturnAction
    public let multiLine: Bool
    public let noSuggestions: Bool

    public init(layoutRef: String, isPrivate: Bool, autoCap: AutoCap, returnAction: ReturnAction, multiLine: Bool, noSuggestions: Bool) {
        self.layoutRef = layoutRef; self.isPrivate = isPrivate; self.autoCap = autoCap; self.returnAction = returnAction; self.multiLine = multiLine; self.noSuggestions = noSuggestions
    }

    public static func from(_ t: IOSTraits) -> FieldKind {
        let ref = Layouts.iosKeyboardTypes[t.keyboardType] ?? Layouts.iosKeyboardTypes["default"]!
        let cap: AutoCap = { switch t.autocapitalization { case "words": return .words; case "sentences": return .sentences; case "allCharacters": return .characters; default: return .none } }()
        let action: ReturnAction = { switch t.returnKeyType {
            case "go", "join", "route", "continue": return .go
            case "search", "google", "yahoo": return .search
            case "send": return .send
            case "next": return .next
            case "done": return .done
            default: return .newline } }()
        return FieldKind(layoutRef: ref, isPrivate: t.isSecure, autoCap: cap, returnAction: action, multiLine: false,
                         noSuggestions: t.autocorrection == "no" || t.spellChecking == "no")
    }
}
