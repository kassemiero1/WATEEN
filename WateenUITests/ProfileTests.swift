import XCTest

/// Drives the app the way a person does (scrolls Today, switches tabs, scrolls each page)
/// while CI records Apple's Time Profiler on it, to find what keeps the main thread busy
/// (lag on Mazen's phone, 15 Dec 2026). Run only by the "profile" CI job.
final class ProfileTests: XCTestCase {
    override func setUp() { continueAfterFailure = true }

    func testScrollAndSwitchTabs() {
        let app = XCUIApplication()
        app.launchArguments = ["-wateen.ui.screen", "tabs", "-wateen.ui.demo", "1", "-onboarding.done", "YES",
                               "-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()
        let today = app.buttons.matching(identifier: "dock.Today").firstMatch
        XCTAssertTrue(today.waitForExistence(timeout: 240), "The dock never appeared")
        // Tell CI the app is up (prints reach its log only at the end): it attaches the profiler now.
        let home = ProcessInfo.processInfo.environment["SIMULATOR_HOST_HOME"] ?? NSTemporaryDirectory()
        let dir = URL(fileURLWithPath: home).appendingPathComponent("wateen-profile")
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        try? Data().write(to: dir.appendingPathComponent("ready"))
        print("PROFILE: ready")
        // Time for the profiler to attach.
        sleep(20)
        print("PROFILE: start")
        for round in 0..<2 {
            for name in ["Today", "Health", "Lab", "Nutrition"] {
                let tab = app.buttons.matching(identifier: "dock." + name).firstMatch
                let start = Date()
                if tab.exists { tab.tap() }
                print("PROFILE: \(name) tab \(String(format: "%.2f", Date().timeIntervalSince(start))) s (round \(round))")
                for _ in 0..<3 {
                    let s = Date()
                    app.swipeUp(velocity: .fast)
                    print("PROFILE: \(name) swipe \(String(format: "%.2f", Date().timeIntervalSince(s))) s")
                }
                for _ in 0..<3 { app.swipeDown(velocity: .fast) }
            }
        }
        print("PROFILE: done")
    }
}
