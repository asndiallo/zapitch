import SwiftUI
import ZapitchCore

/// The ways to show a picture whose shape isn't the window's, for the player's button and the menu bar.
struct PicturePicker: View {
    @Binding var picture: PictureFit

    var body: some View {
        Picker("Picture", selection: $picture) {
            ForEach(PictureFit.allCases, id: \.self) { picture in
                Text(picture.name).tag(picture)
            }
        }
    }
}

extension PictureFit {
    fileprivate var name: LocalizedStringKey {
        switch self {
        case .whole: "Whole"
        case .fill: "Fill the window"
        case .stretch: "Stretch"
        case .sixteenNine: "16:9"
        case .fourThree: "4:3"
        }
    }
}
