import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public struct TransformRequest {
    public var task: String, text: String
    public var style: String?, targetLang: String?, before: String?, after: String?
    public init(task: String, text: String, style: String? = nil, targetLang: String? = nil, before: String? = nil, after: String? = nil) {
        self.task = task; self.text = text; self.style = style; self.targetLang = targetLang; self.before = before; self.after = after
    }
}
public enum TransformEvent: Equatable { case delta(String), done(Int, Int) }
public struct TransformResult: Equatable { public let text: String; public let tokensIn: Int; public let tokensOut: Int
    public init(text: String, tokensIn: Int, tokensOut: Int) { self.text = text; self.tokensIn = tokensIn; self.tokensOut = tokensOut } }

/// A failure the person can be told about. `code` is a gateway code, or `network` (never left the device), or
/// `network_read` (left, answer cut off), or `cancelled`. `sent` says whether the text may have reached the server.
public struct GatewayError: Error, Equatable {
    public let code: String
    public let retryAfterSec: Int?
    public let sent: Bool
    public init(_ code: String, retryAfterSec: Int? = nil, sent: Bool = true) { self.code = code; self.retryAfterSec = retryAfterSec; self.sent = sent }
    public var userMessage: String { UserMessages.forCode(code) }
}

public enum UserMessages {
    static let m: [String: String] = [
        "quota": "You've used today's free allowance. It resets at midnight.", "rate": "Too many requests. Try again in a moment.",
        "too_long": "That text is too long. Select a shorter part.", "unsupported": "That isn't supported yet.",
        "provider": "Something went wrong on our side. Try again.", "attestation": "Couldn't verify this device. Update Kern and try again.",
        "bad_request": "Something went wrong. Update Kern and try again.", "auth": "Please try again.",
        "network": "Couldn't reach the server. Your text wasn't sent.", "network_read": "Something went wrong on our side. Try again.", "cancelled": "",
    ]
    public static func forCode(_ c: String) -> String { m[c] ?? m["provider"]! }
}

/// Lets the caller stop a request in flight.
public final class Cancel: @unchecked Sendable {
    private let lock = NSLock()
    private var _cancelled = false
    private var onCancel: (() -> Void)?
    public init() {}
    public var cancelled: Bool { lock.lock(); defer { lock.unlock() }; return _cancelled }
    func attach(_ f: @escaping () -> Void) { lock.lock(); onCancel = f; let c = _cancelled; lock.unlock(); if c { f() } }
    public func cancel() { lock.lock(); _cancelled = true; let f = onCancel; lock.unlock(); f?() }
}

public protocol GatewayPort: AnyObject {
    func transform(_ req: TransformRequest, cancel: Cancel, onEvent: @escaping (TransformEvent) -> Void) throws -> TransformResult
}

private final class StreamDelegate: NSObject, URLSessionDataDelegate {
    var status: Int?
    var retryAfterHeader: Int?
    var errorBody = Data()
    var completionError: Error?
    var parser = SseParser()
    var pending = Data()
    var text = ""
    var tokensIn = 0, tokensOut = 0
    var done = false
    var streamError: String?
    let onEvent: (TransformEvent) -> Void
    let finished = DispatchSemaphore(value: 0)
    weak var task: URLSessionTask?
    init(onEvent: @escaping (TransformEvent) -> Void) { self.onEvent = onEvent }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse, completionHandler: @escaping (URLSession.ResponseDisposition) -> Void) {
        if let r = response as? HTTPURLResponse { status = r.statusCode; retryAfterHeader = (r.value(forHTTPHeaderField: "retry-after")).flatMap(Int.init) }
        completionHandler(.allow)
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        guard status == 200 else { errorBody.append(data); return }
        pending.append(data)
        // Decode only whole UTF-8 characters; keep a partial one for the next packet.
        var cut = pending.count
        while cut > 0, cut > pending.count - 4, String(data: pending.prefix(cut), encoding: .utf8) == nil { cut -= 1 }
        guard cut > 0, let chunk = String(data: pending.prefix(cut), encoding: .utf8) else { return }
        pending = Data(pending.dropFirst(cut))
        for payload in parser.feed(chunk) {
            // A malformed event is an error the person sees, never a silent gap in their text.
            guard let d = payload.data(using: .utf8), let m = try? JSONSerialization.jsonObject(with: d) as? [String: Any] else { streamError = "provider"; task?.cancel(); return }
            switch m["type"] as? String {
            case "delta": if let t = m["text"] as? String { text += t; onEvent(.delta(t)) }
            case "done":
                let u = m["usage"] as? [String: Any]
                tokensIn = (u?["in"] as? NSNumber)?.intValue ?? 0; tokensOut = (u?["out"] as? NSNumber)?.intValue ?? 0; done = true; onEvent(.done(tokensIn, tokensOut))
            case "error": streamError = (m["code"] as? String) ?? "provider"; task?.cancel()
            default: break
            }
        }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) { completionError = error; finished.signal() }
}

/// Blocking client. Call from a background queue. Foundation only (URLSession), plus the core JSON and SSE code.
public final class GatewayClient: GatewayPort, @unchecked Sendable {
    private let baseURL: String, platform: String, appVersion: String, locale: String
    private let attestation: () -> [String: Any]
    private let clock: () -> Int64
    private let connectTimeout: TimeInterval, readTimeout: TimeInterval
    private var token: String?
    private var tokenExpiresAt: Int64 = 0
    private let lock = NSLock()

    public init(baseURL: String, platform: String = "ios", appVersion: String, locale: String, attestation: @escaping () -> [String: Any],
                clock: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) }, connectTimeout: TimeInterval = 10, readTimeout: TimeInterval = 30) {
        self.baseURL = baseURL; self.platform = platform; self.appVersion = appVersion; self.locale = locale; self.attestation = attestation
        self.clock = clock; self.connectTimeout = connectTimeout; self.readTimeout = readTimeout
    }

    private func makeRequest(_ path: String, bearer: String?, body: Data) -> URLRequest {
        var r = URLRequest(url: URL(string: baseURL.trimmingCharacters(in: CharacterSet(charactersIn: "/")) + path)!, timeoutInterval: readTimeout)
        r.httpMethod = "POST"; r.httpBody = body
        r.setValue("application/json", forHTTPHeaderField: "content-type"); r.setValue("application/json, text/event-stream", forHTTPHeaderField: "accept")
        if let b = bearer { r.setValue("Bearer \(b)", forHTTPHeaderField: "authorization") }
        return r
    }

    private static func classify(_ e: Error) -> GatewayError {
        let ns = e as NSError
        if ns.domain == NSURLErrorDomain {
            switch ns.code {
            case NSURLErrorCannotConnectToHost, NSURLErrorCannotFindHost, NSURLErrorDNSLookupFailed, NSURLErrorNotConnectedToInternet: return GatewayError("network", sent: false)
            case NSURLErrorCancelled: return GatewayError("cancelled")
            default: break
            }
        }
        return GatewayError("network_read")
    }

    private static func failure(status: Int, body: Data, retryHeader: Int?) -> GatewayError {
        let err = ((try? JSONSerialization.jsonObject(with: body)) as? [String: Any])?["error"] as? [String: Any]
        let code = (err?["code"] as? String) ?? (status == 401 ? "auth" : "provider")
        return GatewayError(code, retryAfterSec: (err?["retryAfterSec"] as? NSNumber)?.intValue ?? retryHeader)
    }

    private func ensureSession(force: Bool = false) throws -> String {
        lock.lock(); let t = token, exp = tokenExpiresAt; lock.unlock()
        if !force, let t = t, clock() < exp - 30_000 { return t }
        let payload: [String: Any] = ["platform": platform, "attestation": attestation(), "app": appVersion]
        let body = try JSONSerialization.data(withJSONObject: payload)
        var status = 0, data = Data(), retry: Int?, failure: Error?
        let sem = DispatchSemaphore(value: 0)
        let session = URLSession(configuration: .ephemeral)
        session.dataTask(with: makeRequest("/v1/session", bearer: nil, body: body)) { d, r, e in
            data = d ?? Data(); failure = e
            if let h = r as? HTTPURLResponse { status = h.statusCode; retry = h.value(forHTTPHeaderField: "retry-after").flatMap(Int.init) }
            sem.signal()
        }.resume()
        sem.wait(); session.finishTasksAndInvalidate()
        if let f = failure { throw GatewayClient.classify(f) }
        if status != 200 { throw GatewayClient.failure(status: status, body: data, retryHeader: retry) }
        guard let m = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any], let tok = m["token"] as? String, let ttl = (m["expiresIn"] as? NSNumber)?.int64Value else { throw GatewayError("provider") }
        lock.lock(); token = tok; tokenExpiresAt = clock() + ttl * 1000; lock.unlock()
        return tok
    }

    private func payload(_ r: TransformRequest) throws -> Data {
        var m: [String: Any] = ["task": r.task, "text": r.text, "client": ["platform": platform, "app": appVersion, "locale": locale]]
        if let s = r.style { m["style"] = s }
        if let l = r.targetLang { m["targetLang"] = l }
        var ctx: [String: String] = [:]
        if let b = r.before { ctx["before"] = b }
        if let a = r.after { ctx["after"] = a }
        if !ctx.isEmpty { m["context"] = ctx }
        return try JSONSerialization.data(withJSONObject: m)
    }

    public func transform(_ req: TransformRequest, cancel: Cancel = Cancel(), onEvent: @escaping (TransformEvent) -> Void = { _ in }) throws -> TransformResult {
        var retried = false
        while true {
            let bearer = try ensureSession(force: retried)
            let delegate = StreamDelegate(onEvent: onEvent)
            let cfg = URLSessionConfiguration.ephemeral; cfg.timeoutIntervalForRequest = readTimeout
            let session = URLSession(configuration: cfg, delegate: delegate, delegateQueue: OperationQueue())
            let task = session.dataTask(with: makeRequest("/v1/transform", bearer: bearer, body: try payload(req)))
            delegate.task = task
            cancel.attach { task.cancel() }
            task.resume()
            delegate.finished.wait(); session.finishTasksAndInvalidate()
            if cancel.cancelled { throw GatewayError("cancelled") }
            if delegate.status == 401 && !retried { retried = true; lock.lock(); token = nil; lock.unlock(); continue }
            if let s = delegate.status, s != 200 { throw GatewayClient.failure(status: s, body: delegate.errorBody, retryHeader: delegate.retryAfterHeader) }
            if let code = delegate.streamError { throw GatewayError(code) }
            if let e = delegate.completionError { throw GatewayClient.classify(e) }
            if !delegate.done { throw GatewayError("network_read") }
            return TransformResult(text: delegate.text, tokensIn: delegate.tokensIn, tokensOut: delegate.tokensOut)
        }
    }
}
