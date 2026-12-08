import AppKit

/// Puts the window back where it was left. SwiftUI saves a window's place and size but doesn't put them back, and
/// replaces the name AppKit would keep them under, so they're kept here.
@MainActor
enum WindowPlace {
    private static let key = "Window frame"
    private static var kept: NSWindow?
    private static var observers: [NSObjectProtocol] = []

    /// Moves [window] to its last place, and keeps where it goes from now on. Call once SwiftUI has placed it.
    static func keep(_ window: NSWindow) {
        guard window !== kept else { return }
        forget()
        kept = window
        if let frame = UserDefaults.standard.string(forKey: key) { window.setFrame(from: frame) }
        let center = NotificationCenter.default
        let number = window.windowNumber
        let changes = [NSWindow.didMoveNotification, NSWindow.didResizeNotification]
        for name in changes {
            observers.append(
                center.addObserver(forName: name, object: window, queue: .main) { _ in
                    MainActor.assumeIsolated { NSApp.window(withWindowNumber: number).map(save) }
                })
        }
        observers.append(
            center.addObserver(forName: NSWindow.willCloseNotification, object: window, queue: .main) { _ in
                MainActor.assumeIsolated { forget() }
            })
    }

    private static func save(_ window: NSWindow) {
        // Full screen is a state of the window, not a place to come back to.
        guard !window.styleMask.contains(.fullScreen) else { return }
        UserDefaults.standard.set(window.frameDescriptor, forKey: key)
    }

    private static func forget() {
        for observer in observers { NotificationCenter.default.removeObserver(observer) }
        observers = []
        kept = nil
    }
}
