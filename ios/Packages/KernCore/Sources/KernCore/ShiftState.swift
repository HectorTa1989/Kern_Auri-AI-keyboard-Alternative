import Foundation

public enum ShiftMode: String, Sendable { case lower, shift, caps }

/// Implements spec/redline/shift-state.md. Pure, no UIKit.
public struct ShiftState: Sendable {
    public static let doubleTapMs: Int64 = 300

    public private(set) var mode: ShiftMode = .lower
    public private(set) var auto = false
    private var lastTap: Int64?

    public init() {}

    public mutating func shiftTap(_ t: Int64) {
        let double = lastTap.map { t - $0 <= Self.doubleTapMs } ?? false
        lastTap = t
        if double && mode != .caps { mode = .caps; auto = false }
        else if mode == .caps { mode = .lower }
        else if mode == .lower { mode = .shift; auto = false }
        else { mode = .lower; auto = false }
    }

    /// Returns true when the letter being typed should be upper case.
    public mutating func letter() -> Bool {
        let upper = mode != .lower
        if mode == .shift { mode = .lower; auto = false }
        return upper
    }

    public mutating func autoCap(_ on: Bool) {
        if mode == .lower && on { mode = .shift; auto = true }
        else if mode == .shift && auto && !on { mode = .lower; auto = false }
    }

    public mutating func reset() { mode = .lower; auto = false; lastTap = nil }
}
