import Foundation
import WateenCore

/// One night's sleep need, worked out the way Whoop does (see SleepNeed):
/// your baseline, plus the night before's shortfall, plus the strain of the
/// day before, minus any nap that day. Today's sleep % and every past day use
/// the need of the night being scored, never tonight's.
struct NightNeed: Sendable, Equatable {
    let base: Double
    /// Hours each part adds (strain, debt) or takes off (nap).
    let strain: Double
    let debt: Double
    let nap: Double
    /// The need (never more than an hour under the baseline).
    let total: Double

    /// - Parameters:
    ///   - strain: the day before's strain.
    ///   - previous: the night before (debt counts only if it ended within 30 hours).
    ///   - napMinutes: minutes napped between the two nights.
    init(base: Double, strain: Double?, previous: SleepNight?, napMinutes: Double) {
        let p = SleepNeed.parts(base: base, strain: strain, recentNights: previous.map { [$0] } ?? [])
        self.base = base
        self.strain = p.strain
        self.debt = p.debt
        self.nap = max(0, napMinutes) / 60
        total = SleepNeed.hours(base: base, strain: strain, recentNights: previous.map { [$0] } ?? [], napMinutes: napMinutes)
    }

    /// The need for `night`, from saved nights, saved day strain and the band's records.
    static func of(_ night: SleepNight, nights: [SleepNight], base: Double,
                   store: BandStore = .shared, calendar cal: Calendar = Fmt.calendar) -> NightNeed {
        let previous = nights.filter { $0.outOfBed <= night.inBed && !cal.isDate($0.outOfBed, inSameDayAs: night.outOfBed) }
            .max { $0.outOfBed < $1.outOfBed }
            .flatMap { night.inBed.timeIntervalSince($0.outOfBed) < 30 * 3600 ? $0 : nil }
        let dayBefore = cal.date(byAdding: .day, value: -1, to: cal.startOfDay(for: night.outOfBed))
        let strain = dayBefore.flatMap { d in store.days().first { cal.isDate($0.day, inSameDayAs: d) }?.strain }
        // Naps: after the night before (half an hour on, so its tail isn't read as one) until bed.
        let from = (previous?.outOfBed ?? night.inBed.addingTimeInterval(-16 * 3600)).addingTimeInterval(1800)
        let nap = from < night.inBed ? napMinutes(from: from, to: night.inBed, store: store) : 0
        return NightNeed(base: base, strain: strain, previous: previous, napMinutes: nap)
    }

    // A day's records take a while to decode: keep each window's answer while its records don't change.
    private static var napCache: [String: Double] = [:]
    private static let lock = NSLock()

    static func napMinutes(from: Date, to: Date, store: BandStore = .shared) -> Double {
        let key = "\(from.timeIntervalSince1970)-\(to.timeIntervalSince1970)|" + store.recordsStamp(from: from, to: to)
        lock.lock()
        if let hit = napCache[key] { lock.unlock(); return hit }
        lock.unlock()
        let minutes = NapDetector.detect(Epoch.build(from: store.records(from: from, to: to)))?.minutes ?? 0
        lock.lock()
        if napCache.count > 64 { napCache.removeAll() }
        napCache[key] = minutes
        lock.unlock()
        return minutes
    }
}
