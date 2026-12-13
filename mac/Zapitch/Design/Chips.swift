import SwiftUI

/// A few choices side by side, such as countries. They scroll when there's no room for all.
struct Chips: View {
    let choices: [String]
    let chosen: String?
    /// Whether the arrow keys go through these.
    let hasKeyboard: Bool
    var leave: (_ down: Bool) -> Void = { _ in }
    let choose: (String) -> Void

    var body: some View {
        ScrollViewReader { scroll in
            ScrollView(.horizontal) {
                HStack(spacing: 8) {
                    ForEach(choices, id: \.self) { choice in
                        let isChosen = choice == chosen
                        Button {
                            choose(choice)
                        } label: {
                            Text(choice)
                                .fontWeight(.semibold)
                                .foregroundStyle(isChosen ? .chalk : .softChalk)
                                .padding(.horizontal, 16)
                                .frame(height: 32)
                                .background(isChosen ? .lightTurf : .turf, in: .capsule)
                                .keyboardMark(isChosen && hasKeyboard, cornerRadius: 16)
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(isChosen ? .isSelected : [])
                    }
                }
                .padding(3)
            }
            .scrollIndicators(.never)
            .arrowKeys(through: choices, from: chosen, across: 1, leave: leave) { choice in
                choose(choice)
                scroll.scrollTo(choice)
            }
        }
    }
}
