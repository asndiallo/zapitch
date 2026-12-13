import SwiftUI

/// What Command-F looks through on the screen that's shown.
struct FindAction {
    let label: LocalizedStringKey
    let run: () -> Void
}

/// Adds what the keyboard is on to the favorites or My list, or takes it out.
struct KeepAction {
    let label: LocalizedStringKey
    let run: () -> Void
}

/// The lists beside and above the one being read. Nil where there's no such list.
struct ListActions {
    var category: ((_ step: Int) -> Void)?
    var group: ((_ step: Int) -> Void)?
    var switchView: (() -> Void)?
}

extension FocusedValues {
    /// Nil while something plays, as leaving would end it.
    @Entry var place: Binding<Place>?
    @Entry var find: FindAction?
    @Entry var keep: KeepAction?
    @Entry var lists: ListActions?
}

extension View {
    /// What Command-F does here. Command-P does too, for those used to it in editors: there's nothing to print.
    func finds(_ action: FindAction?) -> some View {
        focusedSceneValue(\.find, action)
            .background {
                if let action {
                    Button(action.label, action: action.run)
                        .keyboardShortcut("p")
                        .opacity(0)
                        .accessibilityHidden(true)
                }
            }
    }
}

/// Getting around without the mouse. The menus show each shortcut, so that's where they're learned.
struct BrowseCommands: Commands {
    @FocusedValue(\.place) private var current
    @FocusedValue(\.find) private var find
    @FocusedValue(\.keep) private var keep
    @FocusedValue(\.lists) private var lists

    var body: some Commands {
        CommandGroup(after: .textEditing) {
            Button(find?.label ?? "Search") { find?.run() }
                .keyboardShortcut("f")
                .disabled(find == nil)
            Button(keep?.label ?? "Add to or Remove from Favorites") { keep?.run() }
                .keyboardShortcut("d")
                .disabled(keep == nil)
        }
        CommandGroup(before: .toolbar) {
            Button("Switch Between List and Tiles") { lists?.switchView?() }
                .keyboardShortcut("l", modifiers: [.command, .shift])
                .disabled(lists?.switchView == nil)
        }
        CommandMenu("Go") {
            ForEach(Array(Place.allCases.enumerated()), id: \.element) { index, place in
                Button(place.label) { current?.wrappedValue = place }
                    .keyboardShortcut(KeyEquivalent(Character("\(index + 1)")))
                    .disabled(current == nil)
            }
            Divider()
            step("Next Category", .downArrow, 1, lists?.category)
            step("Previous Category", .upArrow, -1, lists?.category)
            step("Next Country or Shelf", .rightArrow, 1, lists?.group)
            step("Previous Country or Shelf", .leftArrow, -1, lists?.group)
        }
    }

    private func step(
        _ label: LocalizedStringKey, _ key: KeyEquivalent, _ step: Int, _ action: ((Int) -> Void)?
    ) -> some View {
        Button(label) { action?(step) }
            .keyboardShortcut(key, modifiers: [.command, .option])
            .disabled(action == nil)
    }
}
