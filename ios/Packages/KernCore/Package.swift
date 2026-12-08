// swift-tools-version: 5.9
import PackageDescription

// Pure logic. No UIKit or SwiftUI, so `swift test` runs on a Linux CI runner.
let package = Package(
    name: "KernCore",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "KernCore", targets: ["KernCore"])],
    targets: [
        .target(name: "KernCore"),
        .testTarget(name: "KernCoreTests", dependencies: ["KernCore"]),
    ]
)
