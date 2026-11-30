import Foundation

/// The one calendar-day key the shells use for local records.
///
/// ISO "yyyy-MM-dd" in the Gregorian calendar, so a device whose region
/// defaults to another calendar (Buddhist, Japanese, …) still writes the
/// same day the core publishes in /days and the vet book. A bare
/// DateFormatter would render the year in the device calendar and split
/// the archive into two eras.
enum DuckDate {
    static func dayKey(_ now: Date = Date()) -> String {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.timeZone = .current
        formatter.dateFormat = "yyyy-MM-dd"
        return formatter.string(from: now)
    }
}
