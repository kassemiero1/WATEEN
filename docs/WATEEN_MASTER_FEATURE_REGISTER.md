# Wateen master feature register

Authoritative inventory of what exists in Wateen. Baseline: `main` at `c780dba` (build 189), 5 Dec 2026.
Update this file whenever a feature changes. Never mark a feature VERIFIED without a passing test or a
real-device observation, and say which.

Status key:
- **VERIFIED**: backed by a passing automated test (says "unit tests") or a real-device observation (says "device").
- **NOT VERIFIED**: implemented in code, traced, but no reliable proof it works on the current build.
- **PARTIAL**: some of the intended behaviour is missing.
- **BROKEN**: code shows it cannot work as intended.
- **PLANNED**: not in code.
- **UNKNOWN**: could not be established.

"Crawl" means the simulator tap crawl (demo data, no band) tapped the control without a crash or broken
text. That is evidence the control responds, not that its data is right.

Paths are relative to the repo root. `Core/` means `Packages/WateenCore/Sources/WateenCore/`.

---

## A. WHOOP band and health intelligence

### A1. Band pairing and connection (Whoop 5.0 and MG)
- Status: NOT VERIFIED on build 189. Build 158 connected and recorded real nights (device, nights 1 and 3).
  Build 189 added the PR 9 reconnect logic, which has no real-night result yet.
- Screen: Onboarding pairing pages (`Features/Onboarding/PairingFlow.swift`), Health > Band (`Features/Health/BandView.swift`), battery icon on Today top bar.
- Files: `Wateen/Bluetooth/WhoopBLETransport.swift` (BandHub, CoreBluetooth, restore id, 15 s watchdog, ConnectionLog), `Core/Band/WhoopFrame.swift`, `Core/Band/WhoopPackets.swift`.
- Data: writes `band/connection-log.txt`, `band.peripheralID`, `band.lastSync`.
- Interactions: Search for bands, Pair, Pair later, Forget, Sync now, Benchmark mode switch, Export files.
- Known bugs: none open in code; overnight reliability unproven since PR 9.
- Past fixes: R1, R2, R4, R5, R6 in the repaired-issues file.
- Depends on: Bluetooth permission, app kept in background (force-quit stops recording).
- Verify: regression checklist BAND-1..BAND-8.

### A2. Benchmark mode (listen-only next to the Whoop app)
- Status: VERIFIED (device, nights 1 and 3 on build 158: Whoop app kept scoring). Default ON.
- Files: `WhoopBLETransport.swift` (`benchmark`, `protectWhoopHistory`, `send` blocks writes), `Features/BandAlerts/BandAlertCenter.swift` (`BandBuzzer.mayBuzzInBenchmark` lets only cmd 19/122 through when opted in).
- Effect: blocks history offload, hello, alarm writes. See A11 for the alarm consequence.

### A3. Live heart rate and live-only recording
- Status: VERIFIED (device, build 158 nights 1 and 3). NOT VERIFIED on 189.
- Screens: Vitals, Band, Live workout, Breathing session, dashboard "Avg HR". No longer on Today (see Today section).
- Files: `WhoopBLETransport.swift` `live(_:)`, `BandStore.swift`, `Core/Analytics/Epochs.swift`.
- Past fixes: R9 (live HR blank reason).

### A4. History offload and firmware lock detection
- Status: PARTIAL / NOT VERIFIED. "History available" seen on firmware 50.44.1.0 (device, 2 Dec); a full offload into Wateen has not been confirmed.
- Files: `Core/Band/HistoryOffload.swift`, `Core/Band/RecordCodec.swift`, `WhoopBLETransport.swift` `tick()`, `Wateen/Bluetooth/UnlockWindow.swift`.
- Rule: each chunk saved before it is acknowledged.
- Past fixes: R7 (nothing-new vs locked), R8 (line lost in edit).

### A5. Battery
- Status: NOT VERIFIED on 189 (fix R6 not yet seen on device).
- Files: `WhoopBLETransport.swift` `setBattery(_:standard:)` (0x2A19 wins).
- Screen: Today top bar, Band.

### A6. Sleep detection, stages, sleep score, need and debt
- Status: VERIFIED for logic (unit tests, BandAnalyticsTests). Accuracy vs Whoop: close on timing, HRV, breathing; deep sleep underestimated (device, nights 1 and 3).
- Screen: Health > Sleep (`Features/Health/HealthViews.swift` SleepView), Today Sleep ring and Today's activities row, Tonight's sleep card.
- Files: `Core/Analytics/Sleep.swift`, `SleepScore.swift`, `Wear.swift`, `Wateen/Bluetooth/BandInsights.swift`.
- Known bugs: deep sleep under-counted on live-only nights (open, tuning via bake-off).
- Past fixes: R10 (sleep debt refresh), R11 (one calibration countdown), R12 (no skin temp on live-only nights).

### A7. Recovery
- Status: VERIFIED for logic (unit tests). Not yet scored on device (calibration nights still running).
- Screen: Today Recovery ring, Health > Recovery (`Features/Health/RecoveryView.swift`).
- Files: `Core/Analytics/Recovery.swift`, `HRV.swift`, cycle-aware baselines in `BandInsights.swift`.
- Calculations: HRV (ln RMSSD) and resting HR z-scores against own baseline, sleep; 3-night calibration.
- Past fixes: R13 (Whoop-like resting HR version).

### A8. Strain, heart-rate zones, calories, steps
- Status: VERIFIED for logic (unit tests). On device strain ran ~50% of Whoop's (fix R15 in 189, unverified).
- Screen: Today Strain ring (with target band), Health > Strain, Strain target sheet, Heart rate zones settings, dashboard tiles.
- Files: `Core/Analytics/HeartZones.swift`, `EnergyBurn.swift`, `StrainPlanner.swift`, `Features/Health/StrainPlanSheet.swift`, `Features/Settings/HeartZonesView.swift`, `Features/Health/MovementCard.swift` (Apple Health steps/distance/active energy).
- Past fixes: R14 (strain scale and max-HR spikes), R15 (calories from moderate effort), R16 (yesterday's strain label).

### A9. Workouts: detection, type guess, manual add, live recording with route
- Status: NOT VERIFIED (detection logic has unit tests; type guess and route have none).
- Screen: Today "Today's activities" card (Add activity, Start activity, tap to confirm a detected workout), Health > Strain > Activities, `LiveWorkoutView` full screen.
- Files: `Core/Analytics/Workouts.swift`, `Features/Activity/WorkoutTypeGuess.swift`, `ActivityTypes.swift`, `LiveWorkout.swift` (CoreLocation route), `Features/Health/ActivityViews.swift` (`ActivityStore` in UserDefaults `activities.manual`, `activities.names`, `activities.types`).
- Depends on: location permission only for Track route.

### A10. Stress monitor and breathing sessions
- Status: NOT VERIFIED (core logic in `Core/Analytics/Stress.swift`; no dedicated test seen).
- Screen: Today Stress monitor tile, dashboard stress chart, Health > Stress (`Features/Stress/StressView.swift`), `BreathSession.swift`. Intro set `sm`.
- Data: evening summary flag `stress.eveningSummary`, breath count for achievements.

### A11. Band vibration alarm and smart modes
- Status: PARTIAL. Commands are implemented and the stop fix exists, but in Benchmark mode (default during the Whoop month) the band alarm cannot be written (`listenOnly`), and smart re-timing (`BandAlarmSync.smartFire`) only runs after a history sync, which Benchmark mode never does. Physical buzz pattern not verified on 189.
- Screen: Sleep planner (`Features/Health/SleepPlannerView.swift`), legacy `Features/Alarm/AlarmView.swift` (BandAlarmSync, AlarmMode exact / sleep goal / in the green), Tonight's sleep card on Today.
- Files: `Core/Band/BandAlarm.swift` (cmd 66 set, 69 disable, 19 haptics, 122 stop).
- Past fixes: R17 (endless buzz: always send stop 122), R18 (Stop buzz button and auto-stop).
- Verify: ALARM-1..ALARM-6.

### A12. iPhone alarm with three-breath wake check
- Status: NOT VERIFIED on device.
- Files: `Features/Alarm/PhoneAlarm.swift` (AlarmKit on iOS 26+, notification fallback), `BreathingCheckView.swift` (3 held breaths, follow-up alarm every 3 min until done), `WakeStopIntent`, root `fullScreenCover` on `pendingBreathCheck`.

### A13. Band buzz alerts and double-tap
- Status: NOT VERIFIED (unit tests for alert rules in BandAlertsTests; band behaviour unverified; double-tap report undocumented).
- Screen: Settings > Band alerts (`Features/BandAlerts/BandAlertsView.swift`).
- Files: `Core/Band/BandAlerts.swift`, `BandAlertCenter.swift` (wind-down, high stress, strain target, workout detected, low battery; quiet hours; every buzz followed by stop 122).
- Owner decision: phone calls/messages buzzing the band CANCELLED (5 Dec).

### A14. Health monitor (vitals vs normal range)
- Status: NOT VERIFIED.
- Screen: Today Health monitor tile (in range count), Health > Vitals (`Features/Vitals/VitalsView.swift`).
- Calculation: HRV, RHR within mean ± 2 SD of 30 nights; skin temp within 1 °C; skin temp skipped on live-only nights.

### A15. Calibration timeline
- Status: NOT VERIFIED. Screen: Today calibration card, Health > Calibration (`Features/Health/CalibrationView.swift`).
- Past fix: R11 (one countdown).

### A16. Trends and history
- Status: NOT VERIFIED (crawl tapped range picker).
- Screen: Health > Trends and Lab > All trends (`Features/Trends/TrendsView.swift`, `TrendData.swift`), Lab Trends segment (30-day HRV, RHR, recovery).

### A17. Daily insights
- Status: NOT VERIFIED. Screen: Today insight card ("Read"/"Mark as read"). Files: `Features/Home/DailyInsights.swift` (53 EN+AR insights).
- Past fix: R22 (main thread stuck).

### A18. Wateen Age / Pace of aging, VO2 max estimate
- Status: VERIFIED for logic (HealthspanTests). Screen: `Features/Healthspan/WateenAgeViews.swift`; dashboard VO2 tile. Needs 21 days of data.

### A19. Day streak, achievements, levels
- Status: NOT VERIFIED. Screen: Today streak pill (opens Streak info), milestone celebration sheet, Profile (`Features/Profile/ProfileView.swift`, `Achievements.swift`, `Features/Home/StreakViews.swift`).

---

## B. AI health intelligence

### B1. Coach chat
- Status: NOT VERIFIED on 189 (crawl tapped every Coach control with no key). Night 3 saw a stuck "Thinking…"; fixed by a 45 s limit (R19).
- Screen: round Coach (و) button in the dock opens `CoachView` as a sheet; Today ask bar; opening check-in chips.
- Files: `Features/Coach/CoachView.swift`, `CoachContext.swift` (last-7-days logs and band data as context, caffeine still active), `Core/AI/AIClient.swift`, `Wateen/Services/AIStore.swift`, `Keychain.swift`.
- Providers: Claude (default model claude-opus-5-5), OpenAI, Gemini, OpenAI-compatible base URL; key in Keychain per provider. OpenRouter key exists per notes.
- Rules: claims tagged measured / estimate / pattern; Saudi dialect replies; Western digits.

### B2. Coach memory
- Status: NOT VERIFIED. Screen: Settings > What Coach remembers, Profile > My memory (`CoachMemory.swift`, UserDefaults `coach.memory`, last 40 items). Intro set `cm`.

### B3. Page coach (Coach bar + first-visit tips)
- Status: PARTIAL. Attached to Nutrition, Health, Sleep, Strain, Recovery, Stress, Vitals, Trends. **Removed from Today in build 189** (`CoachPage.today` unused).
- Files: `Features/Coach/PageCoach.swift`. Settings: "Show page tips again".

### B4. AI food logging (photo / description)
- Status: NOT VERIFIED on device (needs AI key). Screen: Add food sheet > Describe / Camera / Library (`Features/Nutrition/AddFoodSheet.swift`).

### B5. Caffeine logging and caffeine-in-body model
- Status: VERIFIED for logic (unit tests, Bateman model). UI NOT VERIFIED.
- Screens: Nutrition caffeine curve and presets, Today + menu > Caffeine (presets and custom), Siri. Today briefing line about active caffeine was **removed in 189**.
- Files: `Core/Intake/Caffeine.swift`, `Features/Nutrition/IntakeViews.swift`, settings half-life and sleep-safe threshold.
- Past fixes: R25 (caffeine audit fixes).

### B6. Hydration
- Status: VERIFIED for logic (unit tests). Screens: Nutrition water card with Undo, Today Fuel card 250 ml button and + menu, Siri, Ramadan water since iftar.
- Files: `Core/Intake/Hydration.swift`, `IntakeEntry` SwiftData.

### B7. Correlations and instant responses
- Status: PARTIAL. Instant HR response after caffeine/meals (`Core/Analytics/InstantResponse.swift`, `Wateen/Bluetooth/ResponseCenter.swift`) is computed, but in build 189 it only shows inside the Today Timeline, which is hidden by default. The "How your body responded" card was removed. Lab Patterns (permutation tests, "not proven" label) are intact.
- Rule to keep: correlation never presented as cause.

### B8. Weekly summary / weekly report
- Status: NOT VERIFIED. Coach weekly report button (`CoachView.swift`). Past fix R20 (button always responds).

### B9. Claude connection (share summary, Shortcuts summary, Cloudflare connector)
- Status: NOT VERIFIED. Settings > Claude (`Features/Settings/ClaudeSection.swift`), `Services/ClaudeExport.swift`, `ClaudeConnector.swift`, `connector/worker.js`, `WateenSummaryIntent`.

---

## C. Lab and education

### C1. Lab tab
- Status: NOT VERIFIED. Segments Trends, Patterns, Learn, Scores, Data (`Features/Lab/LabView.swift`). Toolbar Share CSV. Intro set `lb`.
- PARTIAL vs 4 Dec decision: Import Whoop export and Backup are not in Lab (still in Settings only).

### C2. Patterns and N-of-1 experiments
- Status: VERIFIED for logic (unit tests). UI crawl-tapped. Files: `Core/Analytics/Patterns.swift`, `Features/Lab/PatternViews.swift`.

### C3. Scores bake-off (~267 method versions)
- Status: VERIFIED for logic (unit tests, SweepTests). Screen: Lab > Scores (`ScoreboardView.swift`): group picker, metric boards, manual pick, lock in/unlock, Share results CSV, Whoop sleep screenshot (AI reads stages). Files: `Core/Bakeoff/*`, `Wateen/Bluetooth/BakeoffStore.swift`.
- Rules: every 4th night held out; simplest within noise; picks lock 3 days after membership ends.

### C4. Wateen vs Whoop comparison
- Status: NOT VERIFIED with a real export. `Features/Lab/ComparisonView.swift`, `Core/Analytics/Comparison.swift`.

### C5. Raw band data, replay, CSV export
- Status: NOT VERIFIED. Lab > Data, Band > Export files, `ReplayView.swift`, `Core/Band/Replay.swift`, `TodayLayout.swift` `DataExportCSV` (sleep.csv etc.).

### C6. Learn library and articles
- Status: NOT VERIFIED. 34 explainers (`Features/Learn/MetricInfo.swift` `MetricID`), `LearnView.swift` search, Whoop-style articles with recovery-scale ring, Whoop video/links opened on whoop.com, sources via Google Scholar, `StrainRecoveryGuide.swift`.
- Known minor: Learn search keyboard stays open when tapping the nav bar (Done on keyboard added).

### C7. Lab results (blood tests)
- Status: NOT VERIFIED. Health > Lab results (`Features/Labs/LabResults.swift`), photo or PDF read by the AI provider, stored in `labs.json`.
- Known bug: **not included in backup** (see repaired-issues O2).

### C8. Feature intros (12 sets)
- Status: PARTIAL. Sets sp, jr, sm, co, cm, hc, sv, lb, nu, ra, ix are attached; `st` (Strength trainer) is defined but not attached (no feature). Replay "i" button only on Sleep planner. Art = low-res crops (owner rejected). Suspected: Nutrition and Lab intros can fire at launch from hidden tabs.
- Files: `Features/Intro/IntroData.swift`, `IntroView.swift`, assets `Intro/*`.

---

## D. Sleep planning

### D1. Sleep planner (bedtime, wind-down, last meal, coffee cut-off)
- Status: VERIFIED for logic (unit tests `SleepPlan`). Screen: `SleepPlannerView.swift` (alarm is part of it), Today Tonight's sleep card, wind-down reminder (`SleepPlanner.syncReminder`).
- Files: `Core/Sleep/SleepPlan.swift`, `Features/Health/SleepPlanViews.swift`, `SleepGoals.swift` (sleep goal, weekly wake schedule `sleep.wakeSchedule`).

### D2. Bedtime "Wateen is recording" reminder and missed-night card
- Status: NOT VERIFIED. Today missed-night card (paired, no night, 05:00-15:00). Past fix R3.

---

## E. Environmental health intelligence
- Temperature, feels-like, humidity, wind, UV, air quality, dust, daylight, sunrise/sunset, environmental correlations: **REMOVED. Not in code. Mazen confirmed 5 Dec 2026: keep them out.**
- Owner history: weather and sun display REMOVED 27 Nov 2026; environmental health DEFERRED 1 Dec 2026. Listed again in the 5 Dec directive, then Mazen said "I removed them" (5 Dec). Do not build.
- Only remnant: `Core/Sky/SunTimes.swift` + `SolarMath.swift`, used for the Ramadan iftar default (Riyadh sunset).

---

## F. Daily experience

### F1. Today (home)
- Status: PARTIAL (build 189 rewrite). Present: top bar (profile/settings menu, streak pill, demo badge, day pager back 6 days, battery link to Band), و wordmark, Sleep / Recovery / Strain dials (tap to open), daily insight, Health and Stress monitor tiles, missed-night card, calibration card, Ramadan card, My day (+ menu: journal, meal, water 250 ml, caffeine presets/custom, add/start activity), ask bar (opens Coach), Today's activities, Tonight's sleep, Fuel (meal, 250 ml), My dashboard (customise, reorder, 29 metrics), Timeline (hidden by default).
- **Missing vs build 158:** Hijri date, Gregorian date, briefing card, "How your body responded", Body card (live HR, usual range), Today page coach, greeting with name. See audit 8.1.
- Files: `Features/Today/TodayView.swift`, `Features/Home/*`, `Features/Settings/TodayLayout.swift`.

### F2. Gregorian and Hijri dates
- Hijri calculation: VERIFIED (unit tests, Umm al-Qura with sunset rollover, adjustment ±2 days in Settings).
- Display: **BROKEN** in build 189: no screen shows the Hijri date; the Settings/setup "Hijri date" switch has no effect. Gregorian date not shown on Today.
- Files: `Core/Calendar/HijriDate.swift`, `TodayView.swift` (computes `hijri`, never displays it).
- Gregorian date pickers pinned (fix R23).

### F3. Live weather
- REMOVED (confirmed 5 Dec). Removed 27 Nov 2026 by owner (see E).

### F4. Ramadan mode
- Status: NOT VERIFIED (logic in `Core/Ramadan/Ramadan.swift`; Ramadan not active now). Auto by Hijri or on/off; user suhoor/iftar; iftar default Riyadh sunset. Today Ramadan card, fasting Live Activity. Intro set `ra`.

### F5. Journal
- Status: NOT VERIFIED. Today + menu > Journal sheet (`Features/Journal/JournalView.swift`, `JournalStore.swift`), habits in UserDefaults, entries in `journal.json`. Intro set `jr`.
- Known bug: **entries not included in backup**.

### F6. Nutrition tab
- Status: NOT VERIFIED (crawl: add food tapped 91 controls). Meals with macros, ~390-food Saudi/Arabic library, barcode (VisionKit + Open Food Facts), saved foods, AI estimate, goals (Mifflin-St Jeor, Cut/Recomp/Gain/Bulk), caffeine, water, delete by swipe. Files: `Features/Nutrition/*`, `Core/Nutrition/*`.

### F7. Widgets and Live Activities
- Status: NOT VERIFIED on 189. `WateenWidget/` (fuel widget, body/recovery-and-sleep widget, Live Activities: fasting countdown, caffeine sleep-safe countdown). App Group discovered from embedded profile (fix R24).

### F8. Siri and Shortcuts
- Status: NOT VERIFIED. `Wateen/Intents/WateenIntents.swift`: Log water, Log caffeine, Log meal, Today's recovery, Wateen summary.

### F9. Notifications
- Status: NOT VERIFIED. Recovery ready (`MorningSummary.swift`), wind-down and bedtime recording reminder, sideload expiry 1 day before (`SigningExpiry.swift`), phone alarm, stress evening summary.

---

## G. Women's health
- Status: NOT VERIFIED. Onboarding sex choice (Male / Female) turns on cycle features; Settings Cycle tracking switch; Cycle calendar (`Features/Cycle/CycleDetail.swift`, `CycleViews.swift`, symptoms `cycle.symptoms`); cycle-aware baselines (VERIFIED for logic, unit tests). Intro set `hc`.

---

## H. Platform, settings and data

### H1. Onboarding
- NOT VERIFIED on device; crawl covers onboarding pages 1-9 and pairing 1-4. Name, sex, language, digits, goals, AI, Whoop import, pairing.

### H2. Settings
- NOT VERIFIED (crawl tapped 39 controls in EN). Sections: AI, imports, Apple Health, notifications, language, digits, Customise Today (stale, see F1), sleep goal, heart zones, band alerts, coach memory, appearance, app icon, profile/body, goals, Ramadan, Hijri adjustment, intake goals, Claude, backup, demo mode. `Features/Settings/SettingsView.swift`.

### H3. Language and digits (English, Saudi Arabic, 123 / ١٢٣)
- VERIFIED by the render audit (EN + AR screens on simulator, latest dispatch). Live switch. Files: `WateenApp.swift` `AppLanguage`, `AppDigits`, `tr()`, `ArabicCount`, `Services/Fmt.swift`. Rules in `docs/arabic-style.md`.

### H4. Appearance (light/dark/automatic) and app icon choice
- NOT VERIFIED. Settings Theme picker, alternate icons AppIconLight/AppIconDark. Build 189 icon = approved I1 black-and-white ring + و.

### H5. Apple Health sync and import
- Sync: VERIFIED install with Health via patched iLoader / SideStore (device, build 62 and 29 Nov). Writes water, caffeine, kcal, macros; reads weight, height, steps, distance, active energy. `Services/HealthSync.swift`, `Features/Settings/AppleHealthSection.swift`.
- Import export.zip/xml: NOT VERIFIED. `Features/Import/AppleHealthImportView.swift`, `Core/Import/AppleHealthExport.swift`.

### H6. Whoop export import
- VERIFIED for parsing (unit tests). Device import NOT VERIFIED. `Features/Import/WhoopImportView.swift`, `Core/Import/WhoopExport.swift`. Intro set `ix`.

### H7. Backup and restore
- PARTIAL. One zip (manifest v1, intake, foods, settings, band folder, raw optional). **Missing `journal.json` and `labs.json`.** `Services/Backup.swift`, `Features/Settings/BackupSection.swift`.

### H8. Demo mode
- NOT VERIFIED on device; used by every CI audit. Three weeks of synthetic data kept apart from real data. `Services/DemoMode.swift`, `Core/Demo/DemoData.swift` (unit test).

### H9. Sideload expiry reminder
- NOT VERIFIED. `Services/SigningExpiry.swift`.

### H10. FakeBand Mac test band
- NOT VERIFIED recently. `Tools/FakeBand`.

### H11. Android app
- PAUSED (owner, 1 Dec 2026). `android/`, manual-only workflow.

---

## Removed by owner decision (do not restore without asking)
| Feature | Removed | Note |
|---|---|---|
| Weather on Today | 27 Nov 2026 | Re-confirmed removed 5 Dec |
| Sunrise/sunset/daylight, sky arc | 27 Nov 2026 | Re-confirmed removed 5 Dec |
| Prayer times | 27 Nov 2026 | |
| Circadian light advice | 28 Nov 2026 | |
| Whoop membership countdown card | 29 Nov 2026 | commit 128c14e |
| Phone calls/messages buzzing the band | 5 Dec 2026 | |
