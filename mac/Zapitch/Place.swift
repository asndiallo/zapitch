import SwiftUI

/// Where someone can go, in the TV's order and with its icons. Only places that exist are listed.
enum Place: CaseIterable {
    case liveTv

    var label: LocalizedStringKey {
        switch self {
        case .liveTv: "Live TV"
        }
    }

    var icon: ImageResource {
        switch self {
        case .liveTv: .Places.live
        }
    }
}
