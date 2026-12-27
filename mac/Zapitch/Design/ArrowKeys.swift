import AppKit
import SwiftUI

/// Asks for the keyboard until it's had, for about two seconds. The window refuses it while it's still putting a screen
/// in the last one's place, and says nothing when it does. Not if someone is [typing] by then.
@MainActor
func takeKeyboard(
    unless typing: () -> Bool = { false }, has: @escaping () -> Bool, ask: @escaping () -> Void
) async {
    for attempt in 0..<8 {
        try? await Task.sleep(for: .milliseconds(250))
        if Task.isCancelled || has() { return }
        // Only before the search can be given it below, which looks the same as typing there.
        if attempt == 0, typing() { return }
        // Once the view that had the keyboard is gone, the window keeps it and refuses every request until something in
        // it has been given it. Once is enough, and more would move it about while a place loads.
        if attempt == 0 { NSApp.keyWindow?.selectNextKeyView(nil) }
        ask()
    }
}

extension Array where Element: Equatable {
    /// The one [step] away from [current], nil past either end, or the first when there's no such current one.
    func item(_ step: Int, from current: Element?) -> Element? {
        guard let current, let index = firstIndex(of: current) else { return first }
        return indices.contains(index + step) ? self[index + step] : nil
    }
}

extension View {
    /// Lets the arrow keys go through [items] from [current] while this has the keyboard: left and right by [across],
    /// up and down by [down], either of them 0 where it goes nowhere.
    /// Where up and down go nowhere, they [leave] for what's above or below.
    /// The items are only listed once a key is pressed, as there can be thousands.
    func arrowKeys<Item: Equatable>(
        through items: @autoclosure @escaping () -> [Item], from current: Item?, across: Int = 0, down: Int = 0,
        leave: @escaping (_ down: Bool) -> Void = { _ in },
        choose: @escaping (Item) -> Void
    ) -> some View {
        focusable()
            // The item chosen shows it, with keyboardMark.
            .focusEffectDisabled()
            .onMoveCommand { direction in
                let step =
                    switch direction {
                    case .up: -down
                    case .down: down
                    case .left: -across
                    case .right: across
                    @unknown default: 0
                    }
                guard step != 0 else {
                    if direction == .up || direction == .down { leave(direction == .down) }
                    return
                }
                if let next = items().item(step, from: current) { choose(next) }
            }
    }

    /// Shows that the arrow keys move from here, on the item chosen in the list that has the keyboard.
    /// On something [accented], the accent wouldn't show.
    func keyboardMark(_ shown: Bool, cornerRadius: CGFloat, accented: Bool = false) -> some View {
        overlay {
            if shown {
                RoundedRectangle(cornerRadius: cornerRadius + (accented ? 4 : 0))
                    .strokeBorder(accented ? .chalk : .lime, lineWidth: 2)
                    .padding(accented ? -4 : 0)
            }
        }
    }
}
