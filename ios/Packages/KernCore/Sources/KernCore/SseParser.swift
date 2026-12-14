import Foundation

/// Incremental server-sent-events reader: feed it text in any chunk sizes, get the data payload of each completed event.
/// Lines end with LF, CRLF or CR. Comments and unknown fields are ignored; an event cut off by the end of the stream is dropped.
public final class SseParser {
    private var line = String.UnicodeScalarView()
    private var data: [String] = []
    private var lastWasCR = false

    public init() {}

    public func feed(_ chunk: String) -> [String] {
        var out: [String] = []
        for c in chunk.unicodeScalars {
            if c == "\n" && lastWasCR { lastWasCR = false; continue }
            lastWasCR = (c == "\r")
            if c == "\n" || c == "\r" { endLine(&out); continue }
            line.append(c)
        }
        return out
    }

    private func endLine(_ out: inout [String]) {
        let l = String(line)
        line = String.UnicodeScalarView()
        if l.isEmpty {
            if !data.isEmpty { out.append(data.joined(separator: "\n")); data.removeAll() }
            return
        }
        if l.hasPrefix(":") { return }
        let name: String
        var value: String
        if let i = l.firstIndex(of: ":") { name = String(l[..<i]); value = String(l[l.index(after: i)...]) } else { name = l; value = "" }
        if value.hasPrefix(" ") { value.removeFirst() }
        if name == "data" { data.append(value) }
    }
}
