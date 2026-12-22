# Wateen repaired issues (regression-sensitive)

Every known repair, the code that protects it, and how to check it still holds.
Baseline `c780dba` (build 189). Sources: git history, `testing/night-1-findings.md` (real-band nights),
project notes. "Device-verified" means seen fixed on the iPhone; most build 189 fixes are not yet.

A redesign is not done if any of these comes back.

---

## Band connection and data

### R1. Band dropped during the night and did not come back (cost 2 nights, 4-5 Dec)
1. Problem: Wateen lost the band while iOS still showed it connected (the Whoop app held the link).
2. Root cause: `didDisconnect` queued a connect with no timeout, retry, or check of `retrieveConnectedPeripherals`.
3. Fix (PR 9, `e0e0b58`): retry failed connects, iOS 17 auto-reconnect, re-attach when iOS still has the link, central created at app launch for background restore, 15 s watchdog, `connection-log.txt`.
4. Files: `Wateen/Bluetooth/WhoopBLETransport.swift` (`reconnectSaved`, `startWatchdog`, `watch`, `centralManager(_:didDisconnectPeripheral:…)`, `ConnectionLog`), `Wateen/App/WateenApp.swift` `init()` (`BandHub.ble.resume()`).
5. Reproduce: wear band, leave Wateen in background overnight with the Whoop app also connected.
6. Verify: BAND-3, BAND-4. Status: not device-verified yet.

### R2. Background restore lost if the central was created late
- Fix: central created in `WateenApp.init()`, not on first screen. Protect: do not move `BandHub.ble.resume()` out of `init()`.

### R3. Force-quit night lost silently (night 2)
- Cause: iOS never relaunches a force-quit app for Bluetooth.
- Fix: bedtime "Wateen is recording" reminder and morning missed-night card (`d96c755`). Files: `Features/Health/SleepPlanViews.swift` (reminder), `Features/Today/TodayView.swift` `missedNight` / `missedNightCard`.
- Verify: BAND-5.

### R4. Benchmark mode safety (Whoop history must stay intact during the membership month)
- Fix (`65fbd76`, `c86e5b4`): Benchmark on by default; `protectWhoopHistory` switches it back on if history appears after a lock. Writes blocked except opted-in buzz (cmd 19/122).
- Files: `WhoopBLETransport.swift` (`benchmarkDefault`, `protectWhoopHistory`, `send`), `BandAlertCenter.swift` `BandBuzzer.mayBuzzInBenchmark`.
- Device-verified on build 158 (Whoop kept scoring nights 1 and 3). Verify: BAND-2.

### R5. Test band and hello replies never stored
- Fix: FakeBand recognised and nothing saved; hello/diagnostic replies not stored. `WhoopBLETransport.swift`, `BandStore.swift`. Verify: BAND-8.

### R6. Battery showed 10% when the real value was 95% (2 Dec, firmware 50.44.1.0)
- Cause: a Whoop-protocol battery offset/scale changed with firmware.
- Fix (`d3e782e`): standard 0x2A19 value wins when the two disagree by more than 15 points. `WhoopBLETransport.swift` `setBattery(_:standard:)`.
- Verify: BAND-6.

### R7. "The band didn't send history" when there was simply nothing new (3 Dec)
- Cause: `tick()` treated silence after a Whoop-app sync as a firmware lock.
- Fix (`d3e782e`, then `b32144f` restored a lost line): if history came through in the last 3 days (`UnlockWindow.lastUnlocked`), report "nothing new" not "locked". `WhoopBLETransport.swift` `tick()`, `UnlockWindow.swift`.
- Verify: BAND-7.

### R8. Lost line in the nothing-new check
- `b32144f`. Same code as R7. Lesson: diff band code line by line after any edit.

### R9. Live HR showed a bare dash before bed
- Fix: Band screen says whether the phone isn't connected or the band isn't broadcasting. `Features/Health/BandView.swift`, `HealthViews.swift` live line. Verify: BAND-1.

## Scores and calculations

### R10. Sleep debt and tonight's need stuck on yesterday's numbers with the app open all night (night 3)
- Fix: Today re-scores every 10 minutes (`TodayView.swift` `.onChange(of: now)` calls `insights.refresh()` after 600 s). Labels unified ("7 nights").
- Verify: SCORE-4.

### R11. Countdown text disagreed across screens (night 1)
- Fix: one countdown everywhere (`Features/Health/CalibrationView.swift`, `BandInsights.calibrationNightsLeft`). Verify: SCORE-5.

### R12. Skin temperature 33.3 shown on a listen-only night
- Fix: skin temp hidden on live-only nights (`HealthViews.swift` ~line 250, Today `vitalsInRange` skips it when `liveOnly`). Verify: SCORE-6.

### R13. Resting HR 4-5 bpm below Whoop's
- Fix: Whoop-like resting HR version (sleep average, not lowest). `Core/Analytics/Recovery.swift`, `Sleep.swift`; bake-off version. Verify: SCORE-2.

### R14. Strain about half of Whoop's; max HR 198 inflated by single-beat spikes
- Fix: a seen peak only raises max HR a little; strain scale corrected. `Core/Analytics/HeartZones.swift` (~line 42), tests in `BandAnalyticsTests`. Verify: SCORE-3.

### R15. Calories too high
- Fix: calories from moderate effort only. `Core/Analytics/EnergyBurn.swift`. Verify: SCORE-3.

### R16. "Yesterday's strain" showed today's value
- Fix in `d3e782e` (labels). Verify: SCORE-3.

## Alarm and haptics

### R17. HIGH: test vibration never stopped; band needed a reboot (2 Dec)
- Cause: nothing ever sent stop haptics (cmd 122).
- Fix: always send cmd 122 after a few seconds; Stop buzz button; every alert buzz followed by stop. Files: `Features/Alarm/AlarmView.swift` (~line 166), `Features/Health/SleepPlannerView.swift` (~line 246), `Features/BandAlerts/BandAlertCenter.swift` (`BandBuzzer.play`, `stopNow`).
- Reproduce (safe only with the band nearby): Sleep planner > Test on band.
- Verify: ALARM-1, ALARM-2. Not device-verified on 189.

### R18. Alarm buzz auto-stop
- Band alarm record uses a 60 s duration then stops (`BandAlarmSync.apply`). Phone alarm Stop or notification also stops the band.

## Coach and AI

### R19. Coach stuck on "Thinking…" for a minute (night 3)
- Fix (`909765c`): elapsed timer and 45 s limit with a clear message. `Features/Coach/CoachView.swift` (`timeout = 45`). Verify: COACH-2.

### R20. Weekly report button sometimes did nothing
- Fix (`e52694b`): always responds and shows it is working. Verify: COACH-3.

### R21. Coach replies in Arabic-Indic digits; keyboard Done covered the input
- Fix (`8963b1a`, `11c857f`): Western digits in prompt and display; stop button; keyboard dismiss.

## Today, nutrition, formatting

### R22. Today's main thread stuck (audit, 5 Dec)
- Cause: daily insight picked inside `body` and wrote UserDefaults every render.
- Fix (`2c140d4`): picked outside `body`, write only on change. `TodayView.swift` `pickInsight`, `DailyInsights.swift`. Verify: TODAY-2.

### R23. Hijri dates in pickers on a Saudi-region iPhone
- Fix (`f69fa24`, `3cf0969`): Gregorian everywhere, Western digits in pickers. `WateenApp.swift` `formattingCalendar`, `DesignSystem/WDatePicker.swift`, `Services/Fmt.swift`. Verify: LANG-3.

### R24. Widget lost data after iLoader renamed the App Group
- Fix (`4a19e64`): find the real App Group from the embedded profile. `Core/Intake/AppGroup.swift`. Verify: WIDGET-1.

### R25. Caffeine audit fixes
- `65968d8`, `b6753ce`, `9c443af`: fresh "now", drinks counted in full, longer lookback, "tomorrow" wording. `Core/Intake/Caffeine.swift`, `IntakeViews.swift`. Verify: NUTR-3.

### R26. Nutrition ring showed 0 when over goal
- Fix (`626e1f6`): real overage (+15) with a warm ring. `NutritionView.swift`. Verify: NUTR-2.

### R27. Keyboard could not be dismissed
- Fix (`4dbb607`): tap outside closes the keyboard app-wide. `DesignSystem/KeyboardDismiss.swift`, installed in `WateenApp`. Known minor left: Learn search via nav bar.

### R28. Arabic: counted nouns, digits, product names, statuses
- Fixes across 28-29 Nov and 5 Dec (`2e65e67`, `40034ff`, `d801c1a`, others): `ArabicCount.fix`, `displayDigits`, "Apple Health" kept as a name, متصل / غير متصل / غير متاح. Verify: LANG-1, LANG-2.

### R29. The و mark mirrored in right-to-left
- Fix (`6a67bf7`): never mirrors (`TodayView.wordmark` forces LTR; `WateenMarkView`). Verify: LANG-4.

### R30. Apple Health install blocked by free-ID signing
- Fix: detect the entitlement error, set `health.signingBlocked`, hide Health; release ships full, -nohealth and -nohealth-nowidget IPAs. Patched iLoader / SideStore keep Health (device-verified). `Services/HealthSync.swift`, `build.yml`.

### R31. Text fixes after build 158
- `1d18f05`: guide link "No data yet", lower-case after the name in the Coach bar, "1 day".

---

## M1 repairs (5 Dec 2026, commit 32572d6, device check pending)
### R32. Today dates restored (was O1)
- Gregorian date and, with the Hijri switch on, the Hijri date (with the user's adjustment) under the wordmark; follows the day picker. File: `Features/Today/TodayView.swift` (`dateLine`).
### R33. Backup includes Journal and Lab results (was O2)
- `journal.json` and `labs.json` go in `extra/` inside the backup; restore writes them back with file protection and reloads Journal. Manifest stays v1, old backups still restore. File: `Services/Backup.swift`.
### R34. Today's lost cards restored (was O3)
- Today's briefing (recovery evidence, caffeine still active, water/kcal logged, bedtime and coffee cutoff), "How your body responded" (measured, one event is not a pattern), body card (live HR or resting HR, HRV, usual range; opens Vitals), Coach bar line from build 158, first-visit Coach tip. Timeline still hidden by default (unchanged; switch in Customise Today).
### R35. Customise Today switches all work (was O4)
- Lists only sections that exist on Today: briefing, responses, body, fuel, timeline. Quick log lives in the + menu, always shown. File: `Features/Settings/TodayLayout.swift`.
### R36. Intros only on the visible tab (was O5)
- `tabVisible` environment value; FeatureIntro shows only when its tab is on screen. Files: `Features/Intro/IntroView.swift`, `App/WateenApp.swift`.

## Saved data (22 Dec 2026, audit A1/A2, device check pending)
### R37. Saved nights and days can't be wiped or dropped
1. Problem: an unreadable `nights.json`/`days.json` counted as empty, so the next save wrote over every saved night with one; lists were cut to the newest 200 nights / 400 days; two saves at once (background refresh vs import or restore) could undo each other.
2. Fix: every save goes through `SavedList.change` (WateenCore `Storage/SavedList.swift`) via `BandStore.changeNights` / `changeDays` under one lock. A file that can't be opened is never saved over; unreadable entries are skipped after the whole file is copied aside as `<name>.unreadable-<time>.json`; entries past the newest 200/400 move to `nights-archive.json` / `days-archive.json`. Migrations work out values first, then apply them to the nights as saved at that moment. Backup restore holds saving while it swaps files (`whileNotSaving`).
3. Protect: never write `nights.json` or `days.json` any other way; new fields in `SleepNight`/`DaySummary` must be optional.
4. Verify: `SavedListTests` (CI core tests); backup round-trip keeps every night, archive and copies included.

## Open problems (not repaired yet, found in this audit or earlier)
- O1-O5: repaired in M1 (R32-R36).
- O6. Deep sleep under-counted on live-only nights (tuning).
- O7. Band alarm and smart modes cannot reach the band in Benchmark mode.
- O8. Learn search keyboard stays open when tapping the nav bar (minor).
