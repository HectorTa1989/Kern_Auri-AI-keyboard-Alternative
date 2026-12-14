import Foundation
@testable import KernCore

/// Loads the shared vectors from spec/vectors so Swift, Kotlin and the Node reference are checked against one source.
enum Vectors {
    static func url(_ name: String) -> URL {
        var u = URL(fileURLWithPath: #filePath)
        for _ in 0..<6 { u.deleteLastPathComponent() }   // Vectors.swift, KernCoreTests, Tests, KernCore, Packages, ios
        return u.appendingPathComponent("spec/vectors/\(name)")
    }

    static func load<T: Decodable>(_ name: String, as type: T.Type) throws -> T {
        try JSONDecoder().decode(T.self, from: Data(contentsOf: url(name)))
    }

    struct ShiftEvent: Decodable { let e: String; let t: Int64?; let v: Bool? }
    struct ShiftCase: Decodable { let name: String; let events: [ShiftEvent]; let uppercase: [Bool]; let mode: String }
    struct ShiftFile: Decodable { let cases: [ShiftCase] }

    struct TokenizeCase: Decodable { let name: String; let text: String; let tokens: [String] }
    struct TokenizeFile: Decodable { let cases: [TokenizeCase] }

    struct DiffCase: Decodable { let name: String; let original: String; let revised: String; let hunks: [Hunk]; let heavy: Bool }
    struct DiffFile: Decodable { let cases: [DiffCase] }
}

extension Vectors {
    struct LifecycleCase: Decodable {
        let name: String; let permission: String; let sourceEnabled: Bool
        let events: [String]; let state: String; let effects: [String]
    }
    struct LifecycleFile: Decodable { let cases: [LifecycleCase] }
}

extension Vectors {
    struct SseCase: Decodable { let name: String; let chunks: [String]; let events: [String] }
    struct SseFile: Decodable { let cases: [SseCase] }
}
