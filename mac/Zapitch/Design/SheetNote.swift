import SwiftUI

/// A line of explanation in a sheet.
struct SheetNote: View {
    private let text: LocalizedStringKey

    init(_ text: LocalizedStringKey) {
        self.text = text
    }

    var body: some View {
        Text(text).foregroundStyle(.softChalk).fixedSize(horizontal: false, vertical: true)
    }
}
