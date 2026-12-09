import Foundation

/// Layout data model. The data itself is generated into Layouts.swift from the JSON files in spec/layouts.
public enum Key: Equatable, Sendable {
    case char(c: String, shift: String?, alternates: [String], width: Double)
    case shift(width: Double)
    case backspace(width: Double)
    case space(width: Double)
    case returnKey(width: Double)
    case nextKeyboard(width: Double)
    case spacer(width: Double)
    case layer(to: String, label: String, width: Double)

    public var width: Double {
        switch self {
        case .char(_, _, _, let w), .shift(let w), .backspace(let w), .space(let w),
             .returnKey(let w), .nextKeyboard(let w), .spacer(let w), .layer(_, _, let w):
            return w
        }
    }
}

public struct Row: Equatable, Sendable {
    public let inset: Double
    public let keys: [Key]
    public var totalWidth: Double { 2 * inset + keys.reduce(0) { $0 + $1.width } }
}

public struct Layout: Equatable, Sendable {
    public let id: String
    public let locale: String
    public let kind: String
    public let width: Double
    public let layers: [String: [Row]]
}
