import Combine
import ZapitchCore

/// Keeps a screen's Kotlin view model for as long as SwiftUI keeps the view, and stops its work once the view is gone.
/// Made inside `@StateObject`, so a view rebuilt with the same identity keeps the same model.
@MainActor
final class Held<Model: Lifecycle_viewmodelViewModel>: ObservableObject {
    private let screen: Screen<Model>

    init(_ screen: Screen<Model>) {
        self.screen = screen
    }

    var model: Model { screen.model }

    isolated deinit {
        screen.close()
    }
}
