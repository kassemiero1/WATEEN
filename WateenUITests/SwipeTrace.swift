import XCTest

/// The quick swipes of ResponsivenessTests, over and over, while the app records its main thread and
/// its touches (MainThreadSampler, TouchWatch), to find why one now and then leaves Home where it was.
/// Run only by the "swipetrace" CI job; Tools/stuck_swipes.py reads what it writes.
final class SwipeTrace: XCTestCase {
    func testQuickSwipesWithRecorder() {
        let home = ProcessInfo.processInfo.environment["SIMULATOR_HOST_HOME"] ?? NSTemporaryDirectory()
        // The stress chart, with the insight card now and then between.
        let cards = ["Stress monitor", "Stress monitor", "Stress monitor", "Stress monitor", "insight"]
        var stuck = 0, all = 0
        var eachStuck: [String: Int] = [:], eachAll: [String: Int] = [:]
        for session in 1...4 {
            let dir = URL(fileURLWithPath: home).appendingPathComponent("wateen-swipes/\(session)")
            try? FileManager.default.removeItem(at: dir)
            try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            let app = XCUIApplication()
            app.launchArguments = ["-wateen.ui.screen", "tabs", "-wateen.ui.demo", "1", "-onboarding.done", "YES",
                                   "-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
            app.launchEnvironment["WATEEN_PROFILE_DIR"] = dir.path
            app.launchEnvironment["WATEEN_PROFILE_TOUCHES"] = "1"
            app.launch()
            let began = Date()
            XCTAssertTrue(app.buttons["dock.Nutrition"].firstMatch.waitForExistence(timeout: 240), "The dock never appeared")
            let height = app.frame.height
            func card(_ name: String) -> XCUIElement? {
                if name == "insight" { let c = app.buttons["insight.check"]; return c.waitForExistence(timeout: 10) ? c : nil }
                let same = app.buttons.matching(NSPredicate(format: "label BEGINSWITH[c] %@", name))
                guard same.firstMatch.waitForExistence(timeout: 10) else { return nil }
                return (0..<same.count).first { same.element(boundBy: $0).frame.width > (name == "Stress monitor" ? 300 : 100) }
                    .map { same.element(boundBy: $0) }
            }
            // The recorder stops by itself after 10 minutes.
            while Date().timeIntervalSince(began) < 530 {
                for name in cards where Date().timeIntervalSince(began) < 530 {
                    guard let c = card(name) else { continue }
                    for _ in 0..<40 {
                        let off = c.frame.midY - height * 0.55
                        if abs(off) < 70 { break }
                        let d = max(-250, min(250, off))
                        let a = app.coordinate(withNormalizedOffset: CGVector(dx: 0.012, dy: 0.5)).withOffset(CGVector(dx: 0, dy: d / 2))
                        a.press(forDuration: 0.01, thenDragTo: a.withOffset(CGVector(dx: 0, dy: -d)), withVelocity: .default, thenHoldForDuration: 0.2)
                    }
                    // Without its chart (soon after midnight) this card says nothing about the chart.
                    if name == "Stress monitor", c.frame.height < 180 {
                        print("SWIPE session \(session): no stress chart (\(Int(c.frame.height)) pt), not counted"); sleep(20); continue
                    }
                    let y = c.frame.midY
                    let from = app.coordinate(withNormalizedOffset: .zero)
                        .withOffset(CGVector(dx: name == "insight" ? 150 : c.frame.midX, dy: name == "insight" ? y : c.frame.minY + c.frame.height * 0.6))
                    from.press(forDuration: 0.05, thenDragTo: from.withOffset(CGVector(dx: 0, dy: -180)))
                    let moved = c.exists ? y - c.frame.midY : -1
                    all += 1
                    eachAll[name, default: 0] += 1
                    if moved < 60 { stuck += 1; eachStuck[name, default: 0] += 1; print("SWIPE session \(session) \(name): moved \(Int(moved)) pt from \(Int(y)) STUCK") }
                }
            }
            try? Data().write(to: dir.appendingPathComponent("stop"))
            let stacks = dir.appendingPathComponent("stacks.txt")
            for _ in 0..<120 where !FileManager.default.fileExists(atPath: stacks.path) { sleep(1) }
            app.terminate()
        }
        for name in eachAll.keys.sorted() { print("SWIPE CARD \(name): stuck \(eachStuck[name] ?? 0) of \(eachAll[name] ?? 0)") }
        print("SWIPE TOTAL stuck \(stuck) of \(all)")
    }
}
