import Foundation

/// Messages between the keyboard extension and the containing app (spike S1, versioned for Phase 3).
/// Payloads are small JSON files in the App Group; a Darwin notification only says "go read the file".
/// Messages never carry user text in Phase 0.
public struct IPCMessage: Codable, Equatable, Sendable {
    public static let currentVersion = 1

    public enum Kind: String, Codable, Sendable { case command, state }
    public enum Command: String, Codable, Sendable { case start, stop, cancel }
    public enum State: String, Codable, Sendable { case off, ready, recording, error }

    public var v: Int
    public var kind: Kind
    /// Seconds since 1970.
    public var ts: Double
    public var command: Command?
    public var state: State?
    /// For `ready`: how long the mic window stays open.
    public var windowSeconds: Int?
    /// Input level 0...1 while recording. Never audio.
    public var level: Double?
    /// Short machine-readable reason for `error`. Never user content.
    public var detail: String?

    public init(kind: Kind, ts: Double, command: Command? = nil, state: State? = nil,
                windowSeconds: Int? = nil, level: Double? = nil, detail: String? = nil,
                v: Int = IPCMessage.currentVersion) {
        self.v = v; self.kind = kind; self.ts = ts; self.command = command; self.state = state
        self.windowSeconds = windowSeconds; self.level = level; self.detail = detail
    }

    public static func command(_ c: Command, at ts: Double = Date().timeIntervalSince1970) -> IPCMessage {
        IPCMessage(kind: .command, ts: ts, command: c)
    }

    public static func state(_ s: State, windowSeconds: Int? = nil, level: Double? = nil, detail: String? = nil,
                             at ts: Double = Date().timeIntervalSince1970) -> IPCMessage {
        IPCMessage(kind: .state, ts: ts, state: s, windowSeconds: windowSeconds, level: level, detail: detail)
    }
}

public enum IPCError: Error, Equatable {
    case unsupportedVersion(Int)
    case missingField(String)
    case outOfRange(String)
}

public enum IPCCodec {
    public static func encode(_ m: IPCMessage) throws -> Data {
        try validate(m)
        let e = JSONEncoder()
        e.outputFormatting = [.sortedKeys]
        return try e.encode(m)
    }

    public static func decode(_ data: Data) throws -> IPCMessage {
        let m = try JSONDecoder().decode(IPCMessage.self, from: data)
        try validate(m)
        return m
    }

    static func validate(_ m: IPCMessage) throws {
        guard m.v == IPCMessage.currentVersion else { throw IPCError.unsupportedVersion(m.v) }
        switch m.kind {
        case .command: if m.command == nil { throw IPCError.missingField("command") }
        case .state: if m.state == nil { throw IPCError.missingField("state") }
        }
        if let l = m.level, !(0...1).contains(l) { throw IPCError.outOfRange("level") }
        if let w = m.windowSeconds, w <= 0 { throw IPCError.outOfRange("windowSeconds") }
    }
}
