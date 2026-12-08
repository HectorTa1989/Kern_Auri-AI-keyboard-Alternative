import Foundation

/// Append-only text log in a directory both processes can write (the App Group container in production,
/// a temp directory in tests). Keeps the file small by trimming to the newest lines. This is how we debug
/// the keyboard extension without Instruments. It must never receive user text.
public final class SharedLog: @unchecked Sendable {
    private let fileURL: URL
    private let maxLines: Int
    private let lock = NSLock()

    public init(directory: URL, name: String = "kern.log", maxLines: Int = 200) {
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        self.fileURL = directory.appendingPathComponent(name)
        self.maxLines = maxLines
    }

    public func write(_ tag: String, _ message: String, at date: Date = Date()) {
        lock.lock(); defer { lock.unlock() }
        let line = "\(String(format: "%.3f", date.timeIntervalSince1970)) [\(tag)] \(message)"
        var lines = readLinesUnlocked()
        lines.append(line)
        if lines.count > maxLines { lines.removeFirst(lines.count - maxLines) }
        try? (lines.joined(separator: "\n") + "\n").data(using: .utf8)?.write(to: fileURL, options: .atomic)
    }

    public func tail(_ n: Int) -> [String] {
        lock.lock(); defer { lock.unlock() }
        return Array(readLinesUnlocked().suffix(n))
    }

    private func readLinesUnlocked() -> [String] {
        guard let s = try? String(contentsOf: fileURL, encoding: .utf8) else { return [] }
        return s.split(separator: "\n", omittingEmptySubsequences: true).map(String.init)
    }
}
