import Foundation
import SwiftData
import WateenCore

/// One logged drink. Stored on device with SwiftData.
@Model
final class IntakeEntry {
    enum Kind: String, Codable { case caffeine, water, meal }

    var kindRaw: String
    /// Milligrams for caffeine, millilitres for water, kilocalories for a meal.
    var amount: Double
    var date: Date
    var label: String
    /// Grams, meals only. Optional so older stores migrate automatically.
    var protein: Double?
    var carbs: Double?
    var fat: Double?
    /// Links the entry to its Apple Health samples (sync identifier).
    var syncID: String?

    var kind: Kind { Kind(rawValue: kindRaw) ?? .water }

    init(kind: Kind, amount: Double, date: Date = .now, label: String,
         protein: Double? = nil, carbs: Double? = nil, fat: Double? = nil) {
        kindRaw = kind.rawValue
        self.amount = amount
        self.date = date
        self.label = label
        self.protein = protein
        self.carbs = carbs
        self.fat = fat
        self.syncID = UUID().uuidString
    }
}

extension Array where Element == IntakeEntry {
    var caffeineDoses: [CaffeineDose] {
        filter { $0.kind == .caffeine }.map { CaffeineDose(milligrams: $0.amount, time: $0.date) }
    }
    var waterEntries: [WaterEntry] {
        filter { $0.kind == .water }.map { WaterEntry(milliliters: $0.amount, time: $0.date) }
    }
}
