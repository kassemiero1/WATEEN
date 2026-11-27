import XCTest
@testable import WateenCore

final class PrayerTimesTests: XCTestCase {
    private func hm(_ date: Date?, _ tz: String) -> String {
        guard let date else { return "nil" }
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone(identifier: tz)
        f.dateFormat = "HH:mm"
        return f.string(from: date)
    }

    private func assertClose(_ date: Date?, _ expected: String, _ tz: String, tolerance: Int = 2,
                             file: StaticString = #filePath, line: UInt = #line) {
        let got = hm(date, tz)
        let toMin: (String) -> Int = { s in
            let p = s.split(separator: ":").compactMap { Int($0) }
            return p.count == 2 ? p[0] * 60 + p[1] : -9999
        }
        XCTAssertLessThanOrEqual(abs(toMin(got) - toMin(expected)), tolerance,
                                 "got \(got), expected \(expected)", file: file, line: line)
    }

    /// Reference values published in the Adhan library README
    /// (Raleigh NC, 12 July 2015, ISNA, Hanafi Asr).
    func testRaleighISNAHanafi() {
        let t = PrayerTimes(coordinates: .init(latitude: 35.7750, longitude: -78.6336),
                            date: DateComponents(year: 2015, month: 7, day: 12),
                            settings: .init(method: .northAmerica, asr: .hanafi))
        let tz = "America/New_York"
        assertClose(t.fajr, "04:42", tz)
        assertClose(t.sunrise, "06:08", tz)
        assertClose(t.dhuhr, "13:21", tz)
        assertClose(t.asr, "18:22", tz)
        assertClose(t.maghrib, "20:32", tz)
        assertClose(t.isha, "21:57", tz)
    }

    /// NOAA solar calculator: London, 21 June 2024, sunrise 04:43, sunset 21:21 BST.
    func testLondonSolsticeSunriseSunset() {
        let s = SunTimes(coordinates: .init(latitude: 51.5072, longitude: -0.1276),
                         date: DateComponents(year: 2024, month: 6, day: 21))
        assertClose(s.sunrise, "04:43", "Europe/London")
        assertClose(s.sunset, "21:21", "Europe/London")
        assertClose(s.solarNoon, "13:02", "Europe/London")
    }

    /// At 18° Fajr never happens in London in June; the high-latitude rule must still give a time.
    func testHighLatitudeRuleProvidesFajr() {
        let date = DateComponents(year: 2024, month: 6, day: 21)
        let london = Coordinates(latitude: 51.5072, longitude: -0.1276)
        let unbounded = PrayerTimes(coordinates: london, date: date, settings: .init(highLatitudeRule: .none))
        XCTAssertNil(unbounded.fajr)
        let bounded = PrayerTimes(coordinates: london, date: date, settings: .init(highLatitudeRule: .angleBased))
        XCTAssertNotNil(bounded.fajr)
        XCTAssertLessThan(bounded.fajr!, bounded.sunrise!)
    }

    func testUmmAlQuraIshaIsNinetyMinutesAfterMaghrib() {
        let t = PrayerTimes(coordinates: .init(latitude: 21.4225, longitude: 39.8262),
                            date: DateComponents(year: 2026, month: 11, day: 27),
                            settings: .init(method: .ummAlQura))
        XCTAssertEqual(t.isha!.timeIntervalSince(t.maghrib!), 90 * 60, accuracy: 60)
        let ramadan = PrayerTimes(coordinates: .init(latitude: 21.4225, longitude: 39.8262),
                                  date: DateComponents(year: 2026, month: 11, day: 27),
                                  settings: .init(method: .ummAlQura), isRamadan: true)
        XCTAssertEqual(ramadan.isha!.timeIntervalSince(ramadan.maghrib!), 120 * 60, accuracy: 60)
    }

    func testOrderAndNext() {
        let t = PrayerTimes(coordinates: .init(latitude: 33.8938, longitude: 35.5018),
                            date: DateComponents(year: 2026, month: 3, day: 1))
        let times = Prayer.allCases.compactMap { t.time(for: $0) }
        XCTAssertEqual(times.count, 6)
        XCTAssertEqual(times, times.sorted())
        XCTAssertEqual(t.next(after: t.dhuhr.addingTimeInterval(60)), .asr)
        XCTAssertEqual(t.current(at: t.dhuhr.addingTimeInterval(60)), .dhuhr)
        XCTAssertNil(t.next(after: t.isha!.addingTimeInterval(60)))
        XCTAssertGreaterThan(t.lastThird!, t.midnight!)
    }
}

final class HijriTests: XCTestCase {
    func testKnownDate() {
        // 1 Ramadan 1447 in Umm al-Qura is 18 February 2026.
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: "Asia/Riyadh")!
        let noon = cal.date(from: DateComponents(year: 2026, month: 2, day: 18, hour: 12))!
        let h = HijriDate(noon, timeZone: cal.timeZone)
        XCTAssertEqual(h.month, 9)
        XCTAssertEqual(h.year, 1447)
        XCTAssertEqual(h.day, 1)
        XCTAssertTrue(h.isRamadan)
        XCTAssertEqual(h.englishMonth, "Ramadan")
    }

    func testRollsOverAtMaghrib() {
        let now = Date()
        let before = HijriDate(now, maghrib: now.addingTimeInterval(60))
        let after = HijriDate(now, maghrib: now.addingTimeInterval(-60))
        XCTAssertFalse(before.isEvening)
        XCTAssertTrue(after.isEvening)
        XCTAssertNotEqual(before, after)
    }
}

final class IntakeTests: XCTestCase {
    func testCaffeinePeaksThenHalves() {
        let model = CaffeineModel(halfLifeHours: 5)
        let t0 = Date(timeIntervalSinceReferenceDate: 0)
        let doses = [CaffeineDose(milligrams: 100, time: t0)]
        XCTAssertEqual(model.amount(at: t0, doses: doses), 0)
        let at45 = model.amount(at: t0.addingTimeInterval(45 * 60), doses: doses)
        XCTAssertGreaterThan(at45, 85)
        let at6h = model.amount(at: t0.addingTimeInterval(6 * 3600), doses: doses)
        let at11h = model.amount(at: t0.addingTimeInterval(11 * 3600), doses: doses)
        XCTAssertEqual(at11h / at6h, 0.5, accuracy: 0.01)
        let below = model.timeBelow(50, after: t0, doses: doses)!
        XCTAssertGreaterThan(below, t0.addingTimeInterval(4 * 3600))
        XCTAssertLessThan(below, t0.addingTimeInterval(6 * 3600))
        XCTAssertEqual(model.timeBelow(50, after: t0, doses: []), t0)
    }

    func testWaterTotalsAndFormat() {
        let cal = Calendar(identifier: .gregorian)
        let today = cal.date(from: DateComponents(year: 2026, month: 11, day: 27, hour: 15))!
        let entries = [
            WaterEntry(milliliters: 500, time: today),
            WaterEntry(milliliters: 250, time: today.addingTimeInterval(-3600)),
            WaterEntry(milliliters: 750, time: today.addingTimeInterval(-86_400)),
        ]
        let totals = Hydration.dailyTotals(entries, endingOn: today, days: 7, calendar: cal)
        XCTAssertEqual(totals.count, 7)
        XCTAssertEqual(totals.last?.milliliters, 750)
        XCTAssertEqual(totals[5].milliliters, 750)
        XCTAssertEqual(Hydration.format(1250), "1.25 L")
        XCTAssertEqual(Hydration.format(2000), "2 L")
        XCTAssertEqual(Hydration.format(600), "600 ml")
    }
}
