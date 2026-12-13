import SwiftUI

/// What's typed in a place's search, and where the keyboard went from it.
struct SearchField: Equatable {
    var text = "" {
        didSet { if text != oldValue { inResults = false } }
    }
    /// Whether the search is in use, or is asked to take the keyboard.
    var shown = false
    /// Goes up each time Return is pressed in the field, which hands the keyboard to what was found.
    var entered = 0
    /// Whether the keyboard went to what was found, to come back there from what was opened.
    var inResults = false

    /// Nothing else may take the keyboard, even once the field is emptied and the lists show again.
    var isTyping: Bool { shown && !inResults }
}

@MainActor
protocol Searchable: AnyObject {
    var search: SearchField { get set }
}

extension Searchable {
    func askForSearch() {
        // Already shown, the field only takes the keyboard again once it's asked anew.
        search.shown = false
        Task { search.shown = true }
    }
}

extension View {
    /// The toolbar's search, for this screen.
    func searchField(_ search: Binding<SearchField>, prompt: LocalizedStringKey) -> some View {
        searchable(text: search.text, isPresented: search.shown, prompt: prompt)
            .onSubmit(of: .search) { search.wrappedValue.entered += 1 }
    }
}
