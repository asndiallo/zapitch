import Foundation
import ZapitchCore

extension Episode {
    /// "S1 E2".
    var code: String { String(localized: "S\(season) E\(number)") }

    /// "S1 E2  ·  Its name", or the first alone when it has none.
    var label: String { name.isEmpty ? code : "\(code)  ·  \(name)" }

    /// Whether it was watched, where it was left, or else how long it is.
    func detail(_ progress: ZapitchCore.Progress?) -> String? {
        if progress?.finished == true { return String(localized: "Watched") }
        if let progress, progress.started { return String(localized: "Resume at \(clock(progress.positionMillis))") }
        guard let seconds = durationSeconds?.intValue, seconds >= 60 else { return nil }
        return minutes(seconds)
    }
}

/// A position or a length, as minutes and seconds, with hours when there are any.
func clock(_ millis: Int64) -> String {
    let time = Duration.seconds(millis / 1000)
    return time.formatted(.time(pattern: time < .seconds(3600) ? .minuteSecond : .hourMinuteSecond))
}

func minutes(_ seconds: Int) -> String { String(localized: "\((seconds + 30) / 60) min") }
