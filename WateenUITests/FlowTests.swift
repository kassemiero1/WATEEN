import XCTest

/// Goes through the new pages as a person would, and fails if a step doesn't lead where it should:
/// every choice in the + panel, the Friends pages, and saving the streak picture. English, demo data.
final class FlowTests: XCTestCase {
    private let helper = ButtonCrawlTests()

    override func setUpWithError() throws {
        let env = ProcessInfo.processInfo.environment
        try XCTSkipUnless(env["WATEEN_CRAWL_LANG"] == "en" && env["WATEEN_CRAWL_SHARD"] == "0", "runs once, beside the first crawl")
        helper.lang = "en"
        try? FileManager.default.createDirectory(at: helper.outDir.appendingPathComponent("shots"), withIntermediateDirectories: true)
        continueAfterFailure = true
    }

    private func open(_ screen: String) -> XCUIApplication { helper.launch(["-wateen.ui.screen", screen]) }
    private func named(_ q: XCUIElementQuery, _ word: String) -> XCUIElement { q.matching(NSPredicate(format: "label ==[c] %@", word)).firstMatch }
    private func starting(_ q: XCUIElementQuery, _ word: String) -> XCUIElement { q.matching(NSPredicate(format: "label BEGINSWITH[c] %@", word)).firstMatch }
    private func see(_ e: XCUIElement, _ what: String, line: UInt = #line) {
        XCTAssertTrue(e.waitForExistence(timeout: 8), "not there: \(what)", line: line)
    }
    private func tap(_ e: XCUIElement, _ what: String, line: UInt = #line) {
        see(e, what, line: line)
        if e.exists { e.tap() }
    }

    func testThePlusPanelOpensWhatWasPicked() {
        for pick in ["Start activity", "Add activity", "Strength Trainer", "Journal", "Meal", "Custom amount or time…"] {
            let app = open("tabs"), plus = named(app.buttons, "Add to my day")
            tap(plus, "+")
            if pick.hasPrefix("Custom") { tap(named(app.buttons, "Caffeine"), "Caffeine") }
            tap(named(app.buttons, pick), pick)
            sleep(2)
            helper.shot(app, "flow-plus-\(pick)")
            XCTAssertEqual(app.state, .runningForeground, "\(pick) closed the app")
            XCTAssertFalse(named(app.buttons, "Strength Trainer").exists && named(app.buttons, "Water, 250 ml").exists, "the panel stayed open after \(pick)")
            XCTAssertFalse(plus.exists && plus.isHittable, "\(pick) opened nothing")
            app.terminate()
        }
    }

    func testThePlusPanelLogsAndCloses() {
        let app = open("tabs"), plus = named(app.buttons, "Add to my day")
        see(plus, "+")
        let spot = plus.frame
        plus.tap()
        let out = named(app.buttons, "Close")
        see(out, "the way out"); sleep(1)
        helper.shot(app, "flow-plus-open")
        XCTAssertTrue(out.frame.intersects(spot), "the way out is at \(out.frame), the + at \(spot)")
        tap(out, "the way out"); sleep(1)
        XCTAssertTrue(plus.isHittable, "closing it left something open")
        tap(plus, "+"); tap(named(app.buttons, "Water, 250 ml"), "Water"); sleep(1)
        XCTAssertTrue(plus.isHittable, "water left something open")
        tap(plus, "+"); tap(named(app.buttons, "Caffeine"), "Caffeine")
        helper.shot(app, "flow-plus-drinks")
        let drink = app.buttons.matching(NSPredicate(format: "label ENDSWITH %@", " mg")).firstMatch
        tap(drink, "a drink"); sleep(1)
        XCTAssertTrue(plus.isHittable, "a drink left something open")
        helper.shot(app, "flow-plus-after")
        app.terminate()
    }

    func testFriendsPagesLeadToEachOther() {
        var app = open("tabs")
        tap(starting(app.buttons, "Friends"), "Friends on Home")
        see(named(app.staticTexts, "Friends is off in demo mode"), "the Friends page from Home")
        app.terminate()

        app = open("friendsAsk")
        func back() { let b = app.navigationBars.buttons["BackButton"]; (b.exists ? b : app.navigationBars.buttons.firstMatch).tap(); sleep(1) }
        tap(starting(app.buttons, "Sara"), "Sara's card")
        see(named(app.staticTexts, "Outside the usual"), "Sara's page")
        tap(starting(app.buttons, "HRV"), "Sara's HRV")
        see(named(app.staticTexts, "Over this time"), "the HRV trend")
        helper.shot(app, "flow-friend-trend")
        back(); back()
        tap(starting(app.buttons, "Khaled wants"), "Khaled's request")
        see(named(app.staticTexts, "What Khaled sees"), "what Khaled sees")
        back()
        tap(named(app.buttons, "Add a friend"), "the + on Friends")
        see(named(app.buttons, "Scan or enter a code"), "the code page")
        helper.shot(app, "flow-friend-add")
        app.terminate()
    }

    func testTheStreakPictureIsSaved() {
        let app = open("streakShare")
        tap(named(app.buttons, "Copy"), "Copy"); see(named(app.buttons, "Copied"), "Copied")
        tap(named(app.buttons, "Save"), "Save")
        let ask = XCUIApplication(bundleIdentifier: "com.apple.springboard").alerts.firstMatch
        if ask.waitForExistence(timeout: 8) {
            let ok = ask.buttons.matching(NSPredicate(format: "label BEGINSWITH %@ AND NOT label CONTAINS %@", "Allow", "Don")).firstMatch
            (ok.exists ? ok : ask.buttons.element(boundBy: ask.buttons.count - 1)).tap()
        }
        sleep(3)
        helper.shot(app, "flow-streak-saved")
        XCTAssertTrue(named(app.buttons, "Saved").exists, "the picture wasn't saved")
        app.terminate()
    }
}
