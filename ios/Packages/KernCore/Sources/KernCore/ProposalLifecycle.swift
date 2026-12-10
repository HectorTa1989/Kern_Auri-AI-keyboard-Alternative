import Foundation

public enum ProposalState: String, Sendable {
    case pending, awaitingPermission, executing, done, failed, rejected, expired, blocked
}
public enum PermissionStatus: String, Sendable { case unknown, granted, denied }
public enum ProposalEffect: String, Sendable { case execute, requestPermission }
public enum ProposalEvent: String, CaseIterable, Sendable {
    case shown, holdCompleted, holdCancelled, rejected, sourceOn, sourceOff, permissionGranted, permissionDenied
    case executorOk, executorFailed, backgrounded, resumed, retry, restarted, expire
}

/// Implements spec/actions/lifecycle.md. The executor must be called if and only if `handle` returns `.execute`.
/// Pure logic: no UIKit, no EventKit, no clock, no I/O.
public struct ProposalLifecycle: Sendable {
    public private(set) var state: ProposalState
    public private(set) var permission: PermissionStatus
    public private(set) var sourceEnabled: Bool

    public init(permission: PermissionStatus = .unknown, sourceEnabled: Bool = true, state: ProposalState = .pending) {
        self.permission = permission; self.sourceEnabled = sourceEnabled; self.state = state
    }

    public var isTerminal: Bool { [.done, .failed, .rejected, .expired, .blocked].contains(state) }

    public mutating func handle(_ e: ProposalEvent) -> ProposalEffect? {
        switch e {
        case .sourceOn:
            sourceEnabled = true; return nil
        case .sourceOff:
            sourceEnabled = false
            if state == .pending || state == .awaitingPermission { state = .blocked }
            return nil
        case .permissionDenied:
            permission = .denied
            if state == .awaitingPermission { state = .blocked }
            return nil
        case .permissionGranted:
            permission = .granted
            if state == .awaitingPermission {
                if sourceEnabled { return startExecution() }
                state = .blocked
            }
            return nil
        default:
            break
        }
        switch state {
        case .pending:
            switch e {
            case .holdCompleted: return approve()
            case .rejected: state = .rejected
            case .expire: state = .expired
            default: break
            }
        case .awaitingPermission:
            switch e {
            case .rejected: state = .rejected
            case .expire: state = .expired
            case .restarted: state = .pending
            default: break
            }
        case .executing:
            switch e {
            case .executorOk: state = .done
            case .executorFailed, .restarted: state = .failed
            default: break
            }
        default:
            break // terminal
        }
        return nil
    }

    private mutating func approve() -> ProposalEffect? {
        if !sourceEnabled { state = .blocked; return nil }
        switch permission {
        case .granted: return startExecution()
        case .denied: state = .blocked; return nil
        case .unknown: state = .awaitingPermission; return .requestPermission
        }
    }

    private mutating func startExecution() -> ProposalEffect { state = .executing; return .execute }
}
