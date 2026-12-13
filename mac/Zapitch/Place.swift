import SwiftUI

/// Where someone can go, in the TV's order and with its icons. Only places that exist are listed.
enum Place: CaseIterable {
    case home
    case liveTv
    case movies
    case shows
    case library

    var label: LocalizedStringKey {
        switch self {
        case .home: "Home"
        case .liveTv: "Live TV"
        case .movies: "Movies"
        case .shows: "Shows"
        case .library: "Library"
        }
    }

    var icon: ImageResource {
        switch self {
        case .home: .Places.home
        case .liveTv: .Places.live
        case .movies: .Places.movies
        case .shows: .Places.shows
        case .library: .Places.library
        }
    }
}
