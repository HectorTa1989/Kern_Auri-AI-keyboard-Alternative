import SwiftUI
import KernUI
import KernDesignTokens

struct ContentView: View {
    @Environment(\.colorScheme) private var scheme
    @StateObject private var mic = MicSession()
    @State private var tryText = ""
    @State private var windowMinutes = 5
    private let refresh = Timer.publish(every: 2, on: .main, in: .common).autoconnect()

    private func ink(_ i: KernTokens.Ink) -> Color { i.color(scheme) }

    private func heading(_ s: String) -> some View {
        Text(s).font(.system(size: KernTokens.Scale.lead, weight: .bold)).foregroundStyle(ink(KernTokens.key)).padding(.top, 24)
    }

    private func action(_ label: String, _ run: @escaping () -> Void) -> some View {
        Button(action: run) {
            HStack(spacing: 12) {
                Rectangle().fill(ink(KernTokens.cyan)).frame(width: 3, height: 24)
                Text(label).foregroundStyle(ink(KernTokens.key))
                Spacer()
            }
        }
        .padding(.vertical, 6)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 8) {
                Text("Kern").font(.system(size: KernTokens.Scale.display, weight: .bold)).foregroundStyle(ink(KernTokens.key))
                Text("Development build. The keyboard supports basic typing and tests the mic handoff. Assistant features are still in progress.")
                    .foregroundStyle(ink(KernTokens.key))

                heading("Set up the keyboard")
                Text("1. Settings, General, Keyboard, Keyboards, Add New Keyboard, Kern.\n2. Tap Kern in that list and turn on Allow Full Access. The mic handoff needs it.\n3. In any text field, press and hold the globe key and choose Kern.")
                    .foregroundStyle(ink(KernTokens.key))

                heading("Try it")
                HStack(spacing: 12) {
                    Rectangle().fill(ink(KernTokens.cyan)).frame(width: 3, height: 40)
                    TextField("Type here", text: $tryText).textFieldStyle(.plain).foregroundStyle(ink(KernTokens.key))
                }

                heading("Spike S1: mic handoff")
                Text("State: \(mic.state.rawValue)" + (mic.state == .off ? "" : "   \(mic.secondsLeft) s left"))
                    .foregroundStyle(ink(KernTokens.key))
                Picker("Mic window", selection: $windowMinutes) {
                    Text("1 min").tag(1); Text("5 min").tag(5); Text("15 min").tag(15)
                }.pickerStyle(.segmented)
                if mic.state == .off {
                    action("Open mic window") { Task { await mic.openWindow(seconds: windowMinutes * 60) } }
                } else {
                    action("Close mic window") { mic.closeWindow(reason: "user") }
                }
                Text("Open the window, switch to Notes or Safari, select Kern, tap the mic key, tap it again. Repeat 20 times, then come back and read the log.")
                    .font(.footnote).foregroundStyle(ink(KernTokens.key))

                heading("Log (app and keyboard)")
                Text(mic.logLines.joined(separator: "\n"))
                    .font(.system(size: 11, design: .monospaced)).foregroundStyle(ink(KernTokens.key))
                    .textSelection(.enabled)
            }
            .padding(24)
        }
        .background(ink(KernTokens.stock).ignoresSafeArea())
        .onReceive(refresh) { _ in mic.refreshLog() }
    }
}
