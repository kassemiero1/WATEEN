import Foundation
import SwiftData
import WateenCore

/// One logged drink. Stored on device with SwiftData.
@Model
final class IntakeEntry {
    enum Kind: String, Codable { case caffeine, water }

    var kindRaw: String
    /// Milligrams for caffeine, millilitres for water.
    var amount: Double
    var date: Date
    var label: String

    var kind: Kind { Kind(rawValue: kindRaw) ?? .water }

    init(kind: Kind, amount: Double, date: Date = .now, label: String) {
        kindRaw = kind.rawValue
        self.amount = amount
        self.date = date
        self.label = label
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
