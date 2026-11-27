import Foundation

// MARK: - Foods
//
// A food is per serving. Built-in list = common Saudi and Arabic dishes, with
// rough values for a typical home or restaurant serving (they vary a lot, so
// the app marks them as estimates).

public struct FoodItem: Hashable, Sendable, Identifiable, Codable {
    public var id: String { barcode ?? "\(name)|\(serving)" }
    public var name: String
    public var arabicName: String?
    public var serving: String
    public var kcal: Double
    public var protein: Double
    public var carbs: Double
    public var fat: Double
    public var barcode: String?
    public var brand: String?

    public init(name: String, arabicName: String? = nil, serving: String, kcal: Double,
                protein: Double, carbs: Double, fat: Double, barcode: String? = nil, brand: String? = nil) {
        self.name = name; self.arabicName = arabicName; self.serving = serving
        self.kcal = kcal; self.protein = protein; self.carbs = carbs; self.fat = fat
        self.barcode = barcode; self.brand = brand
    }

    /// Match English or Arabic names, ignoring case and Arabic letter variants.
    public func matches(_ query: String) -> Bool {
        let q = FoodItem.fold(query)
        guard !q.isEmpty else { return true }
        return [name, arabicName ?? "", brand ?? ""].contains { FoodItem.fold($0).contains(q) }
    }

    /// Lowercase, strip diacritics and tashkeel, unify alef/ya/ta marbuta forms.
    public static func fold(_ s: String) -> String {
        var t = s.folding(options: [.caseInsensitive, .diacriticInsensitive], locale: nil)
        let map: [Character: Character] = ["أ": "ا", "إ": "ا", "آ": "ا", "ى": "ي", "ة": "ه", "ؤ": "و", "ئ": "ي"]
        t = String(t.map { map[$0] ?? $0 })
        t = String(String.UnicodeScalarView(t.unicodeScalars.filter { !(0x064B...0x0652).contains($0.value) && $0.value != 0x0640 }))
        return t.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

public enum FoodLibrary {
    public static let saudi: [FoodItem] = [
        FoodItem(name: "Chicken kabsa", arabicName: "كبسة دجاج", serving: "1 plate (400 g)", kcal: 650, protein: 38, carbs: 80, fat: 19),
        FoodItem(name: "Lamb kabsa", arabicName: "كبسة لحم", serving: "1 plate (400 g)", kcal: 760, protein: 36, carbs: 80, fat: 32),
        FoodItem(name: "Mandi chicken", arabicName: "مندي دجاج", serving: "1 plate (400 g)", kcal: 700, protein: 42, carbs: 78, fat: 23),
        FoodItem(name: "Lamb mandi", arabicName: "مندي لحم", serving: "1 plate (400 g)", kcal: 820, protein: 40, carbs: 78, fat: 38),
        FoodItem(name: "Mathbi chicken", arabicName: "مظبي دجاج", serving: "1 plate (400 g)", kcal: 680, protein: 44, carbs: 76, fat: 20),
        FoodItem(name: "Jareesh", arabicName: "جريش", serving: "1 bowl (300 g)", kcal: 360, protein: 12, carbs: 50, fat: 12),
        FoodItem(name: "Saleeg", arabicName: "سليق", serving: "1 plate (350 g)", kcal: 560, protein: 30, carbs: 62, fat: 20),
        FoodItem(name: "Margoog", arabicName: "مرقوق", serving: "1 bowl (350 g)", kcal: 420, protein: 22, carbs: 52, fat: 13),
        FoodItem(name: "Mutabbaq (meat)", arabicName: "مطبق لحم", serving: "1 piece", kcal: 480, protein: 20, carbs: 38, fat: 27),
        FoodItem(name: "Chicken shawarma wrap", arabicName: "شاورما دجاج", serving: "1 wrap", kcal: 520, protein: 30, carbs: 45, fat: 24),
        FoodItem(name: "Meat shawarma wrap", arabicName: "شاورما لحم", serving: "1 wrap", kcal: 580, protein: 28, carbs: 44, fat: 32),
        FoodItem(name: "Chicken shawarma plate", arabicName: "صحن شاورما دجاج", serving: "1 plate", kcal: 900, protein: 45, carbs: 85, fat: 42),
        FoodItem(name: "Falafel sandwich", arabicName: "ساندويتش فلافل", serving: "1 sandwich", kcal: 420, protein: 13, carbs: 55, fat: 17),
        FoodItem(name: "Foul medames", arabicName: "فول", serving: "1 bowl (250 g)", kcal: 330, protein: 17, carbs: 40, fat: 12),
        FoodItem(name: "Hummus", arabicName: "حمص", serving: "100 g", kcal: 170, protein: 8, carbs: 14, fat: 10),
        FoodItem(name: "Mutabbal", arabicName: "متبل", serving: "100 g", kcal: 140, protein: 3, carbs: 8, fat: 11),
        FoodItem(name: "Tabbouleh", arabicName: "تبولة", serving: "1 bowl (150 g)", kcal: 180, protein: 3, carbs: 15, fat: 12),
        FoodItem(name: "Fattoush", arabicName: "فتوش", serving: "1 bowl (200 g)", kcal: 220, protein: 4, carbs: 22, fat: 13),
        FoodItem(name: "Lentil soup", arabicName: "شوربة عدس", serving: "1 bowl (300 ml)", kcal: 230, protein: 13, carbs: 35, fat: 5),
        FoodItem(name: "Harees", arabicName: "هريس", serving: "1 bowl (300 g)", kcal: 380, protein: 22, carbs: 45, fat: 12),
        FoodItem(name: "Samboosa (meat)", arabicName: "سمبوسة لحم", serving: "1 piece", kcal: 130, protein: 5, carbs: 10, fat: 8),
        FoodItem(name: "Samboosa (cheese)", arabicName: "سمبوسة جبن", serving: "1 piece", kcal: 120, protein: 4, carbs: 10, fat: 7),
        FoodItem(name: "Kunafa", arabicName: "كنافة", serving: "1 piece (100 g)", kcal: 370, protein: 7, carbs: 45, fat: 18),
        FoodItem(name: "Luqaimat", arabicName: "لقيمات", serving: "5 pieces", kcal: 280, protein: 3, carbs: 38, fat: 13),
        FoodItem(name: "Basbousa", arabicName: "بسبوسة", serving: "1 piece (80 g)", kcal: 300, protein: 4, carbs: 45, fat: 12),
        FoodItem(name: "Kleija", arabicName: "كليجا", serving: "1 piece", kcal: 160, protein: 2, carbs: 24, fat: 6),
        FoodItem(name: "Dates (Sukkari)", arabicName: "تمر سكري", serving: "3 dates (30 g)", kcal: 85, protein: 0.7, carbs: 23, fat: 0),
        FoodItem(name: "Dates (Khalas)", arabicName: "تمر خلاص", serving: "3 dates (30 g)", kcal: 85, protein: 0.6, carbs: 22, fat: 0),
        FoodItem(name: "Dates (Ajwa)", arabicName: "تمر عجوة", serving: "3 dates (30 g)", kcal: 80, protein: 0.7, carbs: 21, fat: 0),
        FoodItem(name: "Arabic coffee", arabicName: "قهوة عربية", serving: "1 finjan", kcal: 2, protein: 0, carbs: 0, fat: 0),
        FoodItem(name: "Laban", arabicName: "لبن", serving: "1 cup (240 ml)", kcal: 120, protein: 8, carbs: 11, fat: 5),
        FoodItem(name: "Labneh", arabicName: "لبنة", serving: "2 tbsp (40 g)", kcal: 70, protein: 3, carbs: 2, fat: 6),
        FoodItem(name: "Tamees bread", arabicName: "خبز تميس", serving: "1 piece", kcal: 300, protein: 9, carbs: 58, fat: 3),
        FoodItem(name: "Arabic bread", arabicName: "خبز عربي", serving: "1 loaf", kcal: 165, protein: 5, carbs: 33, fat: 1),
        FoodItem(name: "Mutabbaq (sweet)", arabicName: "مطبق حلو", serving: "1 piece", kcal: 450, protein: 8, carbs: 55, fat: 22),
        FoodItem(name: "Shakshuka", arabicName: "شكشوكة", serving: "1 pan (2 eggs)", kcal: 280, protein: 15, carbs: 12, fat: 19),
        FoodItem(name: "Grilled chicken (half)", arabicName: "نص دجاج مشوي", serving: "half chicken", kcal: 520, protein: 60, carbs: 0, fat: 30),
        FoodItem(name: "Broast (2 pieces)", arabicName: "بروستد", serving: "2 pieces", kcal: 560, protein: 34, carbs: 26, fat: 36),
        FoodItem(name: "Kofta kebab", arabicName: "كفتة", serving: "2 skewers", kcal: 420, protein: 28, carbs: 4, fat: 32),
        FoodItem(name: "Shish tawook", arabicName: "شيش طاووق", serving: "2 skewers", kcal: 330, protein: 45, carbs: 4, fat: 14),
        FoodItem(name: "Fried rice with chicken (Bukhari)", arabicName: "رز بخاري", serving: "1 plate (400 g)", kcal: 720, protein: 36, carbs: 86, fat: 25),
        FoodItem(name: "Areeka", arabicName: "عريكة", serving: "1 bowl", kcal: 520, protein: 9, carbs: 70, fat: 22),
        FoodItem(name: "Vimto (glass)", arabicName: "فيمتو", serving: "1 glass (250 ml)", kcal: 110, protein: 0, carbs: 27, fat: 0),
        FoodItem(name: "Sobia", arabicName: "سوبيا", serving: "1 glass (250 ml)", kcal: 140, protein: 1, carbs: 32, fat: 1),
        FoodItem(name: "Qamar al-din juice", arabicName: "قمر الدين", serving: "1 glass (250 ml)", kcal: 150, protein: 1, carbs: 36, fat: 0),
        FoodItem(name: "Karak tea", arabicName: "شاي كرك", serving: "1 cup", kcal: 120, protein: 3, carbs: 18, fat: 4),
    ]
}
