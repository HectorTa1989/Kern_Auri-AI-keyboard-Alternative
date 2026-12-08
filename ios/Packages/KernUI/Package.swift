// swift-tools-version: 5.9
import PackageDescription

// KernDesignTokens is Foundation/UIKit only. The keyboard extension links this and NOT KernUI,
// so SwiftUI is never loaded into the memory-capped extension process.
let package = Package(
    name: "KernUI",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [
        .library(name: "KernDesignTokens", targets: ["KernDesignTokens"]),
        .library(name: "KernUI", targets: ["KernUI"]),
    ],
    targets: [
        .target(name: "KernDesignTokens"),
        .target(name: "KernUI", dependencies: ["KernDesignTokens"]),
    ]
)
