import Foundation

// MARK: - Calories burned
//
// Resting burn: Mifflin-St Jeor (the same equation as the calorie target),
// spread evenly over the day. Active burn: for each epoch where heart rate is
// clearly above resting (30 % or more of heart-rate reserve), Keytel et al.
// 2005 (J Sports Sci 23:289) gives kcal/min from heart rate, weight, age and
// sex; whatever it gives above the resting rate counts as active. Below that
// threshold Keytel isn't valid, so only the resting rate counts. Estimate.

public struct EnergyBurn: Sendable, Equatable {
    /// Calories above resting, from heart rate.
    public let activeKcal: Double
    /// Resting calories so far today.
    public let restingKcal: Double
    public var totalKcal: Double { activeKcal + restingKcal }

    /// - Parameters:
    ///   - epochs: today's epochs (from midnight).
    ///   - elapsed: seconds since midnight, for the resting share of the day.
    public init(epochs: [Epoch], elapsed: TimeInterval, restingHR: Double, age: Int, female: Bool,
                weightKg: Double, heightCm: Double, maxHR: Double? = nil) {
        let bmr = 10 * weightKg + 6.25 * heightCm - 5 * Double(age) + (female ? -161 : 5)
        let bmrPerMin = bmr / 1440
        let hrMax = maxHR ?? HeartZones.ageMax(age: age)
        let minutes = Epoch.length / 60
        var active = 0.0
        for e in epochs {
            guard let hr = e.bpm else { continue }
            let hrr = (hr - restingHR) / max(1, hrMax - restingHR)
            // Keytel's formula overshoots at light effort; count active burn from
            // moderate intensity (40 % of reserve, ACSM) up. At 30 % Wateen read
            // 35-45 % above Whoop on Mazen's band (5 Dec 2026).
            guard hrr >= 0.4 else { continue }
            let perMin = Self.keytel(hr: hr, weightKg: weightKg, age: age, female: female)
            active += max(0, perMin - bmrPerMin) * minutes
        }
        activeKcal = active.rounded()
        restingKcal = (bmr * min(1, max(0, elapsed / 86400))).rounded()
    }

    /// Keytel 2005, kcal per minute.
    public static func keytel(hr: Double, weightKg: Double, age: Int, female: Bool) -> Double {
        let a = Double(age)
        let kj = female
            ? -20.4022 + 0.4472 * hr - 0.1263 * weightKg + 0.074 * a
            : -55.0969 + 0.6309 * hr + 0.1988 * weightKg + 0.2017 * a
        return max(0, kj / 4.184)
    }
}
