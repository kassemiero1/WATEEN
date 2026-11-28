import Foundation
import SwiftData
import WateenCore

/// One file with everything: logs and saved foods (SwiftData), the band store
/// (records, nights, imports, references) and settings. API keys stay in the
/// Keychain and are not included. Raw frame logs are optional (they're large).
enum Backup {
    struct Manifest: Codable { var version = 1; var created = Date(); var app: String; var rawIncluded: Bool }

    struct Intake: Codable {
        var kind: String, amount: Double, date: Date, label: String
        var protein: Double?, carbs: Double?, fat: Double?, syncID: String?
    }

    struct Food: Codable {
        var name: String, arabicName: String?, serving: String, kcal: Double, protein: Double, carbs: Double, fat: Double
        var barcode: String?, brand: String?, lastUsed: Date, uses: Int
    }

    enum BackupError: LocalizedError {
        case notBackup
        var errorDescription: String? { String(localized: "That isn't a Wateen backup.") }
    }

    @MainActor
    static func export(context: ModelContext, includeRaw: Bool) throws -> URL {
        let day = Date.now.formatted(.iso8601.year().month().day())
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("Wateen-backup-\(day).zip")
        try? FileManager.default.removeItem(at: url)
        let zip = try ZipWriter(url: url)
        let enc = JSONEncoder()
        enc.dateEncodingStrategy = .iso8601
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "?"
        try zip.add(name: "manifest.json", data: enc.encode(Manifest(app: version, rawIncluded: includeRaw)))

        let entries = try context.fetch(FetchDescriptor<IntakeEntry>())
        try zip.add(name: "intake.json", data: enc.encode(entries.map {
            Intake(kind: $0.kindRaw, amount: $0.amount, date: $0.date, label: $0.label,
                   protein: $0.protein, carbs: $0.carbs, fat: $0.fat, syncID: $0.syncID)
        }))
        let foods = try context.fetch(FetchDescriptor<SavedFood>())
        try zip.add(name: "foods.json", data: enc.encode(foods.map {
            Food(name: $0.name, arabicName: $0.arabicName, serving: $0.serving, kcal: $0.kcal, protein: $0.protein,
                 carbs: $0.carbs, fat: $0.fat, barcode: $0.barcode, brand: $0.brand, lastUsed: $0.lastUsed, uses: $0.uses)
        }))

        if let id = Bundle.main.bundleIdentifier, let prefs = UserDefaults.standard.persistentDomain(forName: id) {
            try zip.add(name: "settings.plist",
                        data: PropertyListSerialization.data(fromPropertyList: prefs, format: .binary, options: 0))
        }

        for file in BandStore.shared.files {
            let name = file.lastPathComponent
            if name.hasPrefix("raw-") && !includeRaw { continue }
            try zip.add(name: "band/" + name, data: Data(contentsOf: file, options: .mappedIfSafe))
        }
        try zip.finish()
        return url
    }

    /// Replaces everything on this iPhone with the backup.
    @MainActor
    static func restore(from url: URL, context: ModelContext) throws -> Manifest {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        let files = try ZipReader.files(in: Data(contentsOf: url, options: .mappedIfSafe), maxFileSize: 1_500_000_000)
        let dec = JSONDecoder()
        dec.dateDecodingStrategy = .iso8601
        guard let m = files["manifest.json"], let manifest = try? dec.decode(Manifest.self, from: m) else { throw BackupError.notBackup }

        if let d = files["intake.json"] {
            let items = try dec.decode([Intake].self, from: d)
            try context.delete(model: IntakeEntry.self)
            for i in items {
                let e = IntakeEntry(kind: IntakeEntry.Kind(rawValue: i.kind) ?? .water, amount: i.amount, date: i.date,
                                    label: i.label, protein: i.protein, carbs: i.carbs, fat: i.fat)
                e.syncID = i.syncID
                context.insert(e)
            }
        }
        if let d = files["foods.json"] {
            let items = try dec.decode([Food].self, from: d)
            try context.delete(model: SavedFood.self)
            for f in items {
                let s = SavedFood(FoodItem(name: f.name, arabicName: f.arabicName, serving: f.serving, kcal: f.kcal,
                                           protein: f.protein, carbs: f.carbs, fat: f.fat, barcode: f.barcode, brand: f.brand))
                s.lastUsed = f.lastUsed; s.uses = f.uses
                context.insert(s)
            }
        }
        try context.save()

        if let d = files["settings.plist"],
           let prefs = try PropertyListSerialization.propertyList(from: d, format: nil) as? [String: Any] {
            for (k, v) in prefs { UserDefaults.standard.set(v, forKey: k) }
        }

        let bandFiles = files.filter { $0.key.hasPrefix("band/") }
        if !bandFiles.isEmpty {
            BandStore.shared.eraseAll()
            for (name, data) in bandFiles {
                let dest = BandStore.shared.realFolder.appendingPathComponent(String(name.dropFirst(5)))
                try data.write(to: dest, options: .atomic)
            }
        }
        return manifest
    }
}
