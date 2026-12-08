import UIKit
import os
import Darwin
import KernCore
import KernDesignTokens

/// How we debug the keyboard without Instruments. Shows Full Access, App Group reachability, remaining
/// memory and the newest log lines from both processes. Never shows or logs anything the user typed.
final class DebugOverlayView: UIView {
    private let textView = UITextView()
    var onClose: (() -> Void)?

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = KernTokens.stock.uiColor
        textView.isEditable = false
        textView.backgroundColor = .clear
        textView.textColor = KernTokens.key.uiColor
        textView.font = .monospacedSystemFont(ofSize: 10, weight: .regular)
        textView.translatesAutoresizingMaskIntoConstraints = false

        let close = Self.button("Close", #selector(closeTapped))
        let copy = Self.button("Copy", #selector(copyTapped))
        let bar = UIStackView(arrangedSubviews: [close, copy, UIView()])
        bar.spacing = 12
        bar.translatesAutoresizingMaskIntoConstraints = false

        addSubview(bar); addSubview(textView)
        NSLayoutConstraint.activate([
            bar.topAnchor.constraint(equalTo: topAnchor, constant: 4),
            bar.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 8),
            bar.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -8),
            textView.topAnchor.constraint(equalTo: bar.bottomAnchor, constant: 4),
            textView.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 8),
            textView.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -8),
            textView.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -4),
        ])
    }
    required init?(coder: NSCoder) { fatalError("not used") }

    private static func button(_ title: String, _ action: Selector) -> UIButton {
        let b = UIButton(type: .system)
        b.setTitle(title, for: .normal)
        b.setTitleColor(KernTokens.key.uiColor, for: .normal)
        return b
    }

    @objc private func closeTapped() { onClose?() }
    @objc private func copyTapped() { UIPasteboard.general.string = textView.text }

    func refresh(hasFullAccess: Bool, group: AppGroup?) {
        var lines = [
            "fullAccess=\(hasFullAccess)",
            "appGroup=\(group?.identifier ?? "nil") container=\(group?.containerURL != nil)",
            "memory \(DebugOverlayView.memorySnapshot())",
            "---",
        ]
        if let dir = group?.url("logs") {
            let a = SharedLog(directory: dir, name: "app.log").tail(20)
            let k = SharedLog(directory: dir, name: "keyboard.log").tail(30)
            lines += (a + k).sorted().suffix(40)
        }
        textView.text = lines.joined(separator: "\n")
    }

    /// Bytes the extension may still allocate before the system terminates it. Needs iOS 13 or later.
    static func availableMemoryMB() -> Int { os_proc_available_memory() / 1_048_576 }

    /// The process's physical footprint, the number the system's memory limit is measured against.
    /// Available + footprint is a rough estimate of the cap on this device; log both for spike S2.
    static func footprintMB() -> Int {
        var info = task_vm_info_data_t()
        var count = mach_msg_type_number_t(MemoryLayout<task_vm_info_data_t>.size / MemoryLayout<integer_t>.size)
        let kr = withUnsafeMutablePointer(to: &info) {
            $0.withMemoryRebound(to: integer_t.self, capacity: Int(count)) {
                task_info(mach_task_self_, task_flavor_t(TASK_VM_INFO), $0, &count)
            }
        }
        return kr == KERN_SUCCESS ? Int(info.phys_footprint / 1_048_576) : -1
    }

    static func memorySnapshot() -> String { "availMB=\(availableMemoryMB()) footprintMB=\(footprintMB())" }
}
