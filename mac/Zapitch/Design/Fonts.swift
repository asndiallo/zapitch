import CoreText
import SwiftUI

/// The TV app's typeface and its two voices (`Type.kt`), at a Mac's sizes.
extension Font {
    /// A title's page, and what's shown large on Home.
    static let hero = title(34)
    /// The name of what plays.
    static let playing = title(24)
    /// What a sheet or a question is about.
    static let question = title(18)
    /// The number two devices compare.
    static let code = title(44)
    /// Above a row of cards.
    static let heading = text(16, .semibold)
    /// Under a large title.
    static let lead = text(16)
    /// A few lines to read.
    static let reading = text(15)
    /// A channel's name in a list.
    static let name = text(15, .semibold)
    /// Everything else, and the same where it stands out.
    static let plain = text(13)
    static let strong = text(13, .semibold)
    static let small = text(12)
    static let tiny = text(11)

    /// Wide and bold.
    private static func title(_ size: CGFloat) -> Font { archivo(size, weight: 700, width: 112) }

    /// Narrow, as providers write long names in capitals.
    private static func text(_ size: CGFloat, _ weight: Weight = .regular) -> Font {
        archivo(size, weight: weight == .semibold ? 600 : 400, width: 93)
    }

    static func letter(_ size: CGFloat) -> Font { archivo(size, weight: 600, width: 93) }

    /// The file holds every weight and width. SwiftUI can't ask for a width, so Core Text does.
    private static func archivo(_ size: CGFloat, weight: Int, width: Int) -> Font {
        guard let file else { return .system(size: size, weight: weight > 400 ? .semibold : .regular) }
        let wanted: [CFString: Any] = [
            kCTFontVariationAttribute: [axis("wght"): weight, axis("wdth"): width],
            // Digits of one width, so times and counts don't shake as they change.
            kCTFontFeatureSettingsAttribute: [
                [kCTFontOpenTypeFeatureTag: "tnum", kCTFontOpenTypeFeatureValue: 1] as [CFString: Any]
            ],
        ]
        let descriptor = CTFontDescriptorCreateCopyWithAttributes(file, wanted as CFDictionary)
        return Font(CTFontCreateWithFontDescriptor(descriptor, size, nil))
    }

    private static var file: CTFontDescriptor? {
        guard let url = Bundle.main.url(forResource: "archivo", withExtension: "ttf") else { return nil }
        return (CTFontManagerCreateFontDescriptorsFromURL(url as CFURL) as? [CTFontDescriptor])?.first
    }

    /// An axis's four letters, as the number Core Text knows it by.
    private static func axis(_ letters: String) -> NSNumber {
        NSNumber(value: letters.utf8.reduce(UInt32(0)) { $0 << 8 | UInt32($1) })
    }
}
