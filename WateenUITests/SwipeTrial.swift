import XCTest

/// The same quick swipe over Home's stress card many times, to compare two versions of the app
/// ("swipes" in the Build workflow). It only counts and never fails for a stuck swipe:
/// ResponsivenessTests is the check.
final class SwipeTrial: XCTestCase {
    func testStressCardSwipes() {
        var stuck = 0, all = 0, firstStuck = 0
        let stop = Date().addingTimeInterval(28 * 60)
        var round = 0
        while round < 12, Date() < stop {
            round += 1
            let app = XCUIApplication()
            app.launchArguments = ["-wateen.ui.screen", "tabs", "-wateen.ui.demo", "1", "-onboarding.done", "YES",
                                   "-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
            app.launch()
            XCTAssertTrue(app.buttons["dock.Nutrition"].firstMatch.waitForExistence(timeout: 240), "The dock never appeared")
            let same = app.buttons.matching(NSPredicate(format: "label BEGINSWITH[c] %@", "Stress monitor"))
            XCTAssertTrue(same.firstMatch.waitForExistence(timeout: 20), "No stress card")
            guard let at = (0..<same.count).first(where: { same.element(boundBy: $0).frame.width > 300 }) else { XCTFail("No wide stress card"); return }
            let card = same.element(boundBy: at), height = app.frame.height
            for n in 1...3 {
                // To the middle by the page's edge, as ResponsivenessTests does.
                for _ in 0..<40 {
                    let off = card.frame.midY - height * 0.55
                    if abs(off) < 70 { break }
                    let d = max(-250, min(250, off))
                    let a = app.coordinate(withNormalizedOffset: CGVector(dx: 0.012, dy: 0.5)).withOffset(CGVector(dx: 0, dy: d / 2))
                    a.press(forDuration: 0.01, thenDragTo: a.withOffset(CGVector(dx: 0, dy: -d)), withVelocity: .default, thenHoldForDuration: 0.2)
                }
                let before = card.frame.minY, began = Date()
                let from = card.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.6))
                from.press(forDuration: 0.05, thenDragTo: from.withOffset(CGVector(dx: 0, dy: -180)))
                let moved = card.exists ? before - card.frame.minY : -1
                all += 1
                if moved < 60 { stuck += 1; if n == 1 { firstStuck += 1 } }
                print("SWIPE round \(round) try \(n): moved \(Int(moved)) pt from \(Int(before)) in \(String(format: "%.1f", Date().timeIntervalSince(began))) s\(moved < 60 ? " STUCK" : "")")
            }
            app.terminate()
        }
        print("SWIPE TOTAL stuck \(stuck) of \(all), first tries \(firstStuck) of \(round)")
    }
}
