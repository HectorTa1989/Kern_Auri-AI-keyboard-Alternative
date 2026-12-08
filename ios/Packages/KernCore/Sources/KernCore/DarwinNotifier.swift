#if canImport(Darwin)
import Foundation

/// Cross-process "something changed" signal. Darwin notifications carry no payload, so the data travels
/// in an App Group file and this only says "go read it".
public final class DarwinNotifier: @unchecked Sendable {
    private let name: String
    private var handler: (() -> Void)?

    public init(name: String) { self.name = name }

    public func post() {
        CFNotificationCenterPostNotification(
            CFNotificationCenterGetDarwinNotifyCenter(),
            CFNotificationName(rawValue: name as CFString),
            nil, nil, true
        )
    }

    public func observe(_ handler: @escaping () -> Void) {
        self.handler = handler
        let me = Unmanaged.passUnretained(self).toOpaque()
        CFNotificationCenterAddObserver(
            CFNotificationCenterGetDarwinNotifyCenter(), me,
            { _, observer, _, _, _ in
                guard let observer else { return }
                Unmanaged<DarwinNotifier>.fromOpaque(observer).takeUnretainedValue().handler?()
            },
            name as CFString, nil, .deliverImmediately
        )
    }

    deinit {
        CFNotificationCenterRemoveEveryObserver(
            CFNotificationCenterGetDarwinNotifyCenter(), Unmanaged.passUnretained(self).toOpaque())
    }
}
#endif
