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
        case notBackup, newerVersion
        var errorDescription: String? {
            switch self {
            case .notBackup: tr("That isn't a Wateen backup.")
            case .newerVersion: tr("This backup is from a newer Wateen. Install the latest build first.")
            }
        }
    }

    /// Files outside the band folder that hold the person's own data: Journal entries and Lab results.
    /// Plain names only; restore never writes anywhere else.
    static let extraFiles = ["journal.json", "labs.json", "coach-chats.json"]

    private static var supportFolder: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: base, withIntermediateDirectories: true)
        return base
    }

    /// Settings that belong to this iPhone, not to the person: never carried over.
    static func isDeviceKey(_ k: String) -> Bool {
        k.hasPrefix("demo.") || k.hasPrefix("health.signingBlocked") || k.hasPrefix("Apple") || k.hasPrefix("NS")
            || ["band.peripheralID", "band.lastSync", SettingsKey.aiConnected].contains(k)
    }

    @MainActor
    static func export(context: ModelContext, includeRaw: Bool) throws -> URL {
        let day = Date.now.formatted(Date.ISO8601FormatStyle(timeZone: .current).year().month().day())   // Riyadh date, not UTC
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

        if let id = Bundle.main.bundleIdentifier, let all = UserDefaults.standard.persistentDomain(forName: id) {
            let prefs = all.filter { !isDeviceKey($0.key) }
            try zip.add(name: "settings.plist",
                        data: PropertyListSerialization.data(fromPropertyList: prefs, format: .binary, options: 0))
        }

        // Journal and Lab results live next to the band folder, not in it (missed before build 190).
        for name in extraFiles {
            let url = supportFolder.appendingPathComponent(name)
            if let data = try? Data(contentsOf: url) { try zip.add(name: "extra/" + name, data: data) }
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
        guard manifest.version <= 1 else { throw BackupError.newerVersion }
        // Read everything first, so a bad file can't leave a half-restored phone.
        let intake = try files["intake.json"].map { try dec.decode([Intake].self, from: $0) }
        let foods = try files["foods.json"].map { try dec.decode([Food].self, from: $0) }
        let prefs = try files["settings.plist"].map { try PropertyListSerialization.propertyList(from: $0, format: nil) as? [String: Any] }

        if let items = intake {
            try context.delete(model: IntakeEntry.self)
            for i in items {
                let e = IntakeEntry(kind: IntakeEntry.Kind(rawValue: i.kind) ?? .water, amount: i.amount, date: i.date,
                                    label: i.label, protein: i.protein, carbs: i.carbs, fat: i.fat)
                e.syncID = i.syncID
                context.insert(e)
            }
        }
        if let items = foods {
            try context.delete(model: SavedFood.self)
            for f in items {
                let s = SavedFood(FoodItem(name: f.name, arabicName: f.arabicName, serving: f.serving, kcal: f.kcal,
                                           protein: f.protein, carbs: f.carbs, fat: f.fat, barcode: f.barcode, brand: f.brand))
                s.lastUsed = f.lastUsed; s.uses = f.uses
                context.insert(s)
            }
        }
        try context.save()

        if let prefs = prefs ?? nil {
            for (k, v) in prefs where !isDeviceKey(k) { UserDefaults.standard.set(v, forKey: k) }
        }
        // API keys live in this iPhone's Keychain: connected only if one is there.
        UserDefaults.standard.set(!AIStore.key(for: AIStore.provider).isEmpty, forKey: SettingsKey.aiConnected)

        // Backups made before build 190 have no extra/ files: leave Journal and Lab results as they are.
        for name in extraFiles {
            guard let data = files["extra/" + name] else { continue }
            try data.write(to: supportFolder.appendingPathComponent(name), options: [.atomic, .completeFileProtection])
        }
        JournalStore.shared.load()
        ChatStore.shared.load()

        let bandFiles = files.filter { $0.key.hasPrefix("band/") }
        if !bandFiles.isEmpty {
            // No save of nights or days may land in the middle of the swap and undo it.
            try BandStore.shared.whileNotSaving {
                BandStore.shared.eraseAll()
                for (name, data) in bandFiles {
                    // Plain file names only: no "band/../../" paths out of the folder.
                    let leaf = String(name.dropFirst(5))
                    guard !leaf.isEmpty, (leaf as NSString).lastPathComponent == leaf, leaf != "..", leaf != "." else { continue }
                    let dest = BandStore.shared.realFolder.appendingPathComponent(leaf)
                    try data.write(to: dest, options: .atomic)
                }
            }
        }
        return manifest
    }
}
