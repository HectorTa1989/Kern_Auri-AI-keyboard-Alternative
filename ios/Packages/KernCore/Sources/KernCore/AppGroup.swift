import Foundation

/// Locates the shared App Group container. The identifier comes from the `KernAppGroup` Info.plist key,
/// which is filled from the `KERN_APP_GROUP` build setting, so no identifier is hardcoded in Swift.
public struct AppGroup: Sendable {
    public let identifier: String

    public init(identifier: String) { self.identifier = identifier }

    public static func fromBundle(_ bundle: Bundle = .main) -> AppGroup? {
        (bundle.object(forInfoDictionaryKey: "KernAppGroup") as? String)
            .flatMap { $0.isEmpty || $0.hasPrefix("$(") ? nil : AppGroup(identifier: $0) }
    }

    public var containerURL: URL? {
        #if os(Linux)
        return nil
        #else
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: identifier)
        #endif
    }

    public func url(_ relativePath: String) -> URL? { containerURL?.appendingPathComponent(relativePath) }

    /// Darwin notification names are global to the device, so they are namespaced by the group id.
    public func notificationName(_ suffix: String) -> String { "\(identifier).\(suffix)" }
}
