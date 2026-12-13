import XCTest

/// The freeze of 13 Dec 2026: while band data poured in (the Whoop app's history
/// frames in benchmark mode), every frame recalculated and redrew the whole app and
/// a tapped notification froze Wateen. These tests flood the app with "new band data"
/// and check it still answers taps quickly, and that a notification tap opens its page.
final class ResponsivenessTests: XCTestCase {
    override func setUp() { continueAfterFailure = false }

    private func launch(_ extra: [String]) -> XCUIApplication {
        let app = XCUIApplication()
        app.launchArguments = ["-wateen.ui.screen", "tabs", "-wateen.ui.demo", "1", "-onboarding.done", "YES",
                               "-AppleLanguages", "(en)", "-AppleLocale", "en_US"] + extra
        app.launch()
        return app
    }

    /// Switch tabs 12 times under a flood of band updates; none may take 5 s or more.
    func testTabsAnswerDuringDataFlood() {
        let app = launch(["-wateen.ui.flood", "1"])
        XCTAssertTrue(app.buttons["Nutrition"].waitForExistence(timeout: 30), "The dock never appeared")
        let tabs = ["Nutrition", "Health", "Lab", "Today"]
        var slowest = 0.0
        for i in 0..<12 {
            let name = tabs[i % tabs.count]
            let start = Date()
            // XCUITest waits for the app to go idle before and after a tap, so a busy
            // main thread shows up as a slow tap.
            app.buttons[name].tap()
            XCTAssertTrue(app.buttons[name].waitForExistence(timeout: 3), "Tab \(name) didn't answer")
            slowest = max(slowest, Date().timeIntervalSince(start))
        }
        // A frozen main thread makes each tap wait for the app to go idle.
        XCTAssertLessThan(slowest, 5, "A tab switch took \(slowest) s during the flood")
        app.swipeUp(); app.swipeDown()
        XCTAssertTrue(app.buttons["Today"].isHittable)
    }

    /// Tapping "Recovery ready" opens the Recovery page.
    func testNotificationTapOpensItsPage() {
        let app = launch(["-wateen.ui.route", "recovery.ready", "-wateen.ui.flood", "1"])
        XCTAssertTrue(app.staticTexts["WHAT MOVED IT"].waitForExistence(timeout: 30)
                      || app.staticTexts["What moved it"].exists, "Recovery didn't open from the notification")
    }
}
