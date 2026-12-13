import SwiftUI

/// The categories down the side, of channels or of films.
struct CategoryList<Category, Key: Hashable>: View {
    let categories: [Category]
    let key: KeyPath<Category, Key>
    let chosen: Key?
    /// Without what's already shown above.
    let name: (Category) -> String
    let hasKeyboard: Bool
    let choose: (Category) -> Void

    var body: some View {
        ScrollViewReader { scroll in
            ScrollView {
                LazyVStack(spacing: 4) {
                    ForEach(categories, id: key) { category in
                        let isChosen = category[keyPath: key] == chosen
                        Button {
                            choose(category)
                        } label: {
                            Text(name(category))
                                .fontWeight(isChosen ? .semibold : .regular)
                                .foregroundStyle(isChosen ? .chalk : .softChalk)
                                .lineLimit(1)
                                .padding(.horizontal, 14)
                                .frame(maxWidth: .infinity, minHeight: 38, alignment: .leading)
                                .background(isChosen ? .turf : .clear, in: .rect(cornerRadius: 8))
                                .keyboardMark(isChosen && hasKeyboard, cornerRadius: 8)
                                .contentShape(.rect)
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(isChosen ? .isSelected : [])
                    }
                }
                .padding(3)
            }
            .arrowKeys(through: categories.map { $0[keyPath: key] }, from: chosen, down: 1) { next in
                guard let category = categories.first(where: { $0[keyPath: key] == next }) else { return }
                choose(category)
                scroll.scrollTo(next)
            }
        }
    }
}
