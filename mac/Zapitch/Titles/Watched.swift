import Foundation
import ZapitchCore

/// A title someone started, with an id cheap to compare.
struct Watched: Identifiable {
    let item: ContinueItem
    let id: TitleId

    init(_ item: ContinueItem) {
        self.item = item
        id = TitleId(item.playable.title)
    }
}

extension ContinueItem {
    /// Nil for a movie.
    var episodeCode: String? {
        guard let season, let number else { return nil }
        return String(localized: "S\(season.int32Value) E\(number.int32Value)")
    }

    /// The episode for a show, and how long is left of a movie.
    var left: String {
        if let episodeCode { return episodeCode }
        let minutes = (progress.durationMillis - progress.positionMillis) / 60_000
        return minutes > 0 ? String(localized: "\(minutes) min left") : ""
    }
}
