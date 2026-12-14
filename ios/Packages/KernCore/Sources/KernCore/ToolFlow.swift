import Foundation

public enum Tool: String, CaseIterable { case fix, rephrase, translate, `continue`
    public var task: String { rawValue } }

public enum ToolState {
    case idle
    case waiting(Tool, original: String)
    case redline(Tool, RedlineSession)
    case replacement(ReplaceSession)
    case message(String)
}

/// Runs one writing tool at a time: capture, write the ledger entry BEFORE anything leaves the device, call the gateway off the
/// main thread, ignore the answer if the person has moved on, and turn it into a redline or a replacement.
public final class ToolFlow {
    private let ledger: Ledger
    private let gateway: GatewayPort
    private let background: (@escaping () -> Void) -> Void
    private let main: (@escaping () -> Void) -> Void
    public private(set) var state: ToolState = .idle
    private var generation = 0
    private var cancelToken: Cancel?

    public init(ledger: Ledger, gateway: GatewayPort, background: @escaping (@escaping () -> Void) -> Void, main: @escaping (@escaping () -> Void) -> Void) {
        self.ledger = ledger; self.gateway = gateway; self.background = background; self.main = main
    }

    public func cancel() { generation += 1; cancelToken?.cancel(); cancelToken = nil; state = .idle }

    public func run(_ tool: Tool, field: FieldAccess, kind: FieldKind, tone: Tone, languageCode: String?, onState: @escaping (ToolState) -> Void) {
        cancel()
        func set(_ s: ToolState) { state = s; onState(s) }
        if kind.isPrivate { set(.message("AI is off in password fields.")); return }
        let target: Target
        switch TextContext.capture(field) {
        case .empty: set(.message("Nothing to work on yet. Type or select some text.")); return
        case .tooLong: set(.message(UserMessages.forCode("too_long"))); return
        case .ok(let t): target = t
        }
        let request = TransformRequest(
            task: tool.task, text: target.original,
            style: tool == .rephrase ? (tone.rephraseStyle ?? "clearer") : nil, targetLang: tool == .translate ? (languageCode ?? "en") : nil,
            before: target.contextBefore.isEmpty ? nil : target.contextBefore, after: target.contextAfter.isEmpty ? nil : target.contextAfter)
        let hasContext = request.before != nil || request.after != nil
        let id = ledger.begin(task: tool.task, chars: target.original.unicodeScalars.count, context: hasContext, memory: false, exactText: target.original)
        generation += 1
        let myGen = generation
        let myCancel = Cancel(); cancelToken = myCancel
        set(.waiting(tool, original: target.original))
        background { [self] in
            do {
                let result = try gateway.transform(request, cancel: myCancel, onEvent: { _ in })
                main { [self] in
                    if myGen != generation { ledger.finish(id, outcome: "cancelled"); return }
                    ledger.finish(id, outcome: "ok")
                    set(build(tool, target, result.text))
                }
            } catch let e as GatewayError {
                main { [self] in
                    ledger.finish(id, outcome: e.code)
                    if myGen == generation && e.code != "cancelled" { set(.message(e.userMessage)) }
                }
            } catch {
                main { [self] in ledger.finish(id, outcome: "provider"); if myGen == generation { set(.message(UserMessages.forCode("provider"))) } }
            }
        }
    }

    private func build(_ tool: Tool, _ target: Target, _ raw: String) -> ToolState {
        let text = ToolFlow.matchEdges(target.original, raw)
        if text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return .message(UserMessages.forCode("provider")) }
        switch tool {
        case .translate: return .replacement(ReplaceSession(target: target, replacement: text))
        case .continue:
            let joiner = (target.original.last?.isWhitespace ?? false) || (text.first?.isWhitespace ?? false) ? "" : " "
            return .redline(tool, RedlineSession(target: target, revised: target.original + joiner + text.trimmingCharacters(in: .whitespacesAndNewlines)))
        default:
            let s = RedlineSession(target: target, revised: text)
            return s.unchanged ? .message(tool == .fix ? "Looks good. No changes needed." : "That already reads that way.") : .redline(tool, s)
        }
    }

    /// Puts the current proposal into the field. Returns nil when there is nothing to apply.
    public func apply(_ field: FieldAccess) -> CommitResult? {
        switch state {
        case .redline(_, let s): return s.commit(field)
        case .replacement(let s): return s.commit(field)
        default: return nil
        }
    }

    public static func matchEdges(_ original: String, _ result: String) -> String {
        let lead = String(original.prefix(while: { $0.isWhitespace }))
        let trail = String(String(original.reversed().prefix(while: { $0.isWhitespace })).reversed())
        return lead + result.trimmingCharacters(in: .whitespacesAndNewlines) + trail
    }
}
