#if canImport(SwiftUI)
import SwiftUI
import KernDesignTokens

public extension Color {
    init(hex: UInt32, opacity: Double = 1) {
        self.init(
            .sRGB,
            red: Double((hex >> 16) & 0xFF) / 255,
            green: Double((hex >> 8) & 0xFF) / 255,
            blue: Double(hex & 0xFF) / 255,
            opacity: opacity
        )
    }
}

public extension KernTokens.Ink {
    func color(_ scheme: ColorScheme) -> Color { Color(hex: scheme == .dark ? dark : light) }
}
#endif
