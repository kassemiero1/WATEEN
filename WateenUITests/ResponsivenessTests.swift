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

    /// The dock's own tab buttons (Home's date pill also reads "Today").
    private func tab(_ app: XCUIApplication, _ name: String) -> XCUIElement {
        app.buttons.matching(identifier: "dock." + name).firstMatch
    }

    /// Switch tabs 12 times under a flood of band updates; none may take 5 s or more.
    func testTabsAnswerDuringDataFlood() {
        let app = launch(["-wateen.ui.flood", "1"])
        // The first launch makes three weeks of demo data and runs the bake-off before the dock shows.
        XCTAssertTrue(tab(app, "Nutrition").waitForExistence(timeout: 240), "The dock never appeared")
        let tabs = ["Nutrition", "Health", "Lab", "Today"]
        var slowest = 0.0
        for i in 0..<12 {
            let name = tabs[i % tabs.count]
            let start = Date()
            // XCUITest waits for the app to go idle before and after a tap, so a busy
            // main thread shows up as a slow tap.
            tab(app, name).tap()
            XCTAssertTrue(tab(app, name).waitForExistence(timeout: 3), "Tab \(name) didn't answer")
            let took = Date().timeIntervalSince(start)
            print("took \(String(format: "%.2f", took)) s: \(name)")
            slowest = max(slowest, took)
        }
        // A frozen main thread makes each tap wait for the app to go idle.
        XCTAssertLessThan(slowest, 5, "A tab switch took \(slowest) s during the flood")
        app.swipeUp(); app.swipeDown()
        XCTAssertTrue(tab(app, "Today").isHittable)
    }

    /// Tapping "Recovery ready" opens the Recovery page.
    func testNotificationTapOpensItsPage() {
        // A plain launch first makes the demo data (three weeks and the bake-off, slow under a flood),
        // then a cold start from the tap, with band data pouring in.
        let first = launch([])
        XCTAssertTrue(tab(first, "Nutrition").waitForExistence(timeout: 240), "The dock never appeared")
        first.terminate()
        let app = launch(["-wateen.ui.route", "recovery.ready", "-wateen.ui.flood", "1"])
        let page = app.descendants(matching: .any)["page.recovery"]
        if !page.waitForExistence(timeout: 60) {
            // What was on screen instead, for the CI log.
            for line in app.debugDescription.split(separator: "\n").prefix(80) { print("TREE: " + line) }
            XCTFail("Recovery didn't open from the notification")
        }
        // WHOOP: a deeper page hides the tab pill; the page's own long Coach bar replaces the dock.
        XCTAssertFalse(tab(app, "Nutrition").exists, "The tab pill still shows on a deeper page")
        app.navigationBars.buttons.element(boundBy: 0).tap()
        XCTAssertTrue(tab(app, "Nutrition").waitForExistence(timeout: 5), "The tab pill didn't come back on Today")
    }

    /// 24 Dec 2026: a swipe that began on one of Home's charts, after the finger rested a moment,
    /// didn't scroll the page. A plain card is tried too, to tell the chart from the page.
    func testSwipeOnAChartScrollsHome() {
        let app = launch([])
        XCTAssertTrue(tab(app, "Nutrition").waitForExistence(timeout: 240), "The dock never appeared")
        let height = app.frame.height
        var stuck: [String] = []
        for name in ["Calories", "Stress monitor", "Strain & recovery"] {
            let card = app.buttons.matching(NSPredicate(format: "label BEGINSWITH[c] %@", name)).firstMatch
            XCTAssertTrue(card.waitForExistence(timeout: 10), "No \(name) card on Home")
            for hold in [0.05, 0.15] {
                // Bring the card to the middle by the page's edge, where there is no chart, a bit at a time.
                for _ in 0..<40 {
                    let off = card.frame.midY - height * 0.55
                    if abs(off) < 70 { break }
                    let d = max(-250, min(250, off))
                    let a = app.coordinate(withNormalizedOffset: CGVector(dx: 0.012, dy: 0.5)).withOffset(CGVector(dx: 0, dy: d / 2))
                    a.press(forDuration: 0.01, thenDragTo: a.withOffset(CGVector(dx: 0, dy: -d)), withVelocity: .default, thenHoldForDuration: 0.2)
                }
                let before = card.frame
                let from = card.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.6))
                from.press(forDuration: hold, thenDragTo: from.withOffset(CGVector(dx: 0, dy: -180)))
                let after = card.exists ? card.frame : .zero
                print("took \(name), held \(hold) s: card at \(before) then \(after), finger at \(from.screenPoint)")
                if !card.exists || before.minY - after.minY < 60 { stuck.append("\(name) after \(hold) s") }
            }
        }
        XCTAssertTrue(stuck.isEmpty, "A swipe didn't scroll Home: \(stuck)")
        XCTAssertTrue(tab(app, "Today").isHittable, "The swipe opened a page instead of scrolling")
    }
}
