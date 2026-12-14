import Foundation

public protocol TextStore: AnyObject { func load() -> String?; func save(_ text: String) }
public final class MemoryTextStore: TextStore {
    public var text: String?
    public init(_ text: String? = nil) { self.text = text }
    public func load() -> String? { text }
    public func save(_ text: String) { self.text = text }
}
public final class FileTextStore: TextStore {
    private let url: URL
    public init(_ url: URL) { self.url = url }
    public func load() -> String? { try? String(contentsOf: url, encoding: .utf8) }
    public func save(_ text: String) {
        try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? text.data(using: .utf8)?.write(to: url, options: .atomic)
    }
}

public struct LedgerEntry: Equatable {
    public let id: String
    public let ts: Int64
    public let task: String
    public let chars: Int
    public let context: Bool
    public let memory: Bool
    public var outcome: String
    public var sentText: String?
}

/// The local record of everything that leaves the device. `begin` is called BEFORE the request is made.
public final class Ledger {
    private let store: TextStore
    private let clock: () -> Int64
    private let keepExactMs: Int64
    private let keepEntryMs: Int64
    private let storeExactText: Bool
    private var entries: [LedgerEntry] = []
    private var seq = 0

    public init(store: TextStore, clock: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) },
                keepExactMs: Int64 = 24 * 3_600_000, keepEntryMs: Int64 = 30 * 24 * 3_600_000, storeExactText: Bool = true) {
        self.store = store; self.clock = clock; self.keepExactMs = keepExactMs; self.keepEntryMs = keepEntryMs; self.storeExactText = storeExactText
        for line in (store.load() ?? "").split(separator: "\n") where !line.isEmpty {
            guard let d = line.data(using: .utf8), let m = try? JSONSerialization.jsonObject(with: d) as? [String: Any],
                  let id = m["id"] as? String, let ts = (m["ts"] as? NSNumber)?.int64Value, let task = m["task"] as? String,
                  let chars = (m["chars"] as? NSNumber)?.intValue, let ctx = m["context"] as? Bool, let mem = m["memory"] as? Bool, let outcome = m["outcome"] as? String else { continue }
            entries.append(LedgerEntry(id: id, ts: ts, task: task, chars: chars, context: ctx, memory: mem, outcome: outcome, sentText: m["text"] as? String))
        }
        purge()
    }

    @discardableResult
    public func begin(task: String, chars: Int, context: Bool, memory: Bool, exactText: String?) -> String {
        let now = clock()
        let id = "\(now)-\(seq)"; seq += 1
        entries.append(LedgerEntry(id: id, ts: now, task: task, chars: chars, context: context, memory: memory, outcome: "sent", sentText: storeExactText ? exactText : nil))
        save()
        return id
    }

    public func finish(_ id: String, outcome: String) {
        if let i = entries.firstIndex(where: { $0.id == id }) { entries[i].outcome = outcome; save() }
    }

    public func recent(_ n: Int) -> [LedgerEntry] { Array(entries.suffix(n).reversed()) }

    public func purge() {
        let now = clock()
        let before = entries.count
        entries.removeAll { now - $0.ts > keepEntryMs }
        var changed = entries.count != before
        for i in entries.indices where entries[i].sentText != nil && now - entries[i].ts > keepExactMs { entries[i].sentText = nil; changed = true }
        if changed { save() }
    }

    public func clear() { entries.removeAll(); save() }

    private func save() {
        let lines: [String] = entries.compactMap { e in
            var m: [String: Any] = ["id": e.id, "ts": e.ts, "task": e.task, "chars": e.chars, "context": e.context, "memory": e.memory, "outcome": e.outcome]
            m["text"] = e.sentText ?? NSNull()
            guard let d = try? JSONSerialization.data(withJSONObject: m, options: [.sortedKeys]) else { return nil }
            return String(data: d, encoding: .utf8)
        }
        store.save(lines.joined(separator: "\n"))
    }
}
