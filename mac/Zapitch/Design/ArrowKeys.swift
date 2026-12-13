import SwiftUI

extension View {
    /// Lets the arrow keys go through [items] from [current] while this has the keyboard: left and right by [across],
    /// up and down by [down], either of them 0 where it goes nowhere.
    /// The items are only listed once a key is pressed, as there can be thousands.
    func arrowKeys<Item: Equatable>(
        through items: @autoclosure @escaping () -> [Item], from current: Item?, across: Int = 0, down: Int = 0,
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
                guard step != 0 else { return }
                let items = items()
                guard let first = items.first else { return }
                guard let current, let index = items.firstIndex(of: current) else { return choose(first) }
                if items.indices.contains(index + step) { choose(items[index + step]) }
            }
    }

    /// Shows that the arrow keys move from here, on the item chosen in the list that has the keyboard.
    func keyboardMark(_ shown: Bool, cornerRadius: CGFloat) -> some View {
        overlay {
            if shown { RoundedRectangle(cornerRadius: cornerRadius).strokeBorder(.lime, lineWidth: 2) }
        }
    }
}
