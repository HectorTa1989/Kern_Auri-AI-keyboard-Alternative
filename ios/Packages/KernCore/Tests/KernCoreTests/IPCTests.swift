import XCTest
@testable import KernCore

final class IPCTests: XCTestCase {
    /// Walks up from this file to the repo root so the shared vectors in spec/ are the single source of truth.
    private func vectorsURL() -> URL {
        var url = URL(fileURLWithPath: #filePath)
        for _ in 0..<6 { url.deleteLastPathComponent() }
        return url.appendingPathComponent("spec/vectors/ipc-v1.json")
    }

    func testSharedVectors() throws {
        let data = try Data(contentsOf: vectorsURL())
        let root = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        let cases = try XCTUnwrap(root["cases"] as? [[String: Any]])
        XCTAssertGreaterThanOrEqual(cases.count, 10)
        for c in cases {
            let name = c["name"] as? String ?? "?"
            let valid = c["valid"] as? Bool ?? false
            let payload = try JSONSerialization.data(withJSONObject: try XCTUnwrap(c["json"]))
            if valid {
                XCTAssertNoThrow(try IPCCodec.decode(payload), name)
            } else {
                XCTAssertThrowsError(try IPCCodec.decode(payload), name)
            }
        }
    }

    func testRoundTrip() throws {
        let m = IPCMessage.state(.recording, level: 0.5, at: 1_765_000_000)
        let back = try IPCCodec.decode(try IPCCodec.encode(m))
        XCTAssertEqual(m, back)
    }

    func testEncodeRejectsInvalid() {
        XCTAssertThrowsError(try IPCCodec.encode(IPCMessage(kind: .command, ts: 0)))
    }

    func testSharedLogKeepsNewestLines() {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("kern-log-\(UUID().uuidString)")
        let log = SharedLog(directory: dir, maxLines: 5)
        for i in 1...12 { log.write("t", "line \(i)") }
        let tail = log.tail(10)
        XCTAssertEqual(tail.count, 5)
        XCTAssertTrue(tail.last!.hasSuffix("line 12"))
        XCTAssertTrue(tail.first!.hasSuffix("line 8"))
    }

    func testAppGroupNotificationNameIsNamespaced() {
        XCTAssertEqual(AppGroup(identifier: "group.x.y").notificationName("command"), "group.x.y.command")
    }
}
