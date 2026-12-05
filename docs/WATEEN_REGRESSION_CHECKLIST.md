# Wateen regression checklist

Run the relevant sections after every meaningful change, and all of it before handing over a build.
Record each run in `docs/WATEEN_CHANGELOG.md` with the result per line (PASS / FAIL / NOT RUN + reason).

Where each check can run:
- **CI**: GitHub Actions (`build.yml`). Push to a branch or PR runs core tests + IPA. Screen audit and tap
  crawl run on manual dispatch (`jobs=audit,crawl`), ~5 macOS jobs at once. Never push to `main` to test:
  that publishes a release.
- **SIM**: simulator via the audit/crawl, demo data, no band, no Health, no AI key.
- **DEVICE**: Mazen's iPhone (iOS 27.2.1) + Whoop 5.0, installed over the existing app via SideStore.

If a check needs hardware, a key or a permission that is not available, mark it NOT RUN, never PASS.

## 0. Build gates (every change)
- [ ] BUILD-1 CI: core tests pass (`swift test --package-path Packages/WateenCore`, 106 tests at baseline).
- [ ] BUILD-2 CI: unsigned IPA builds; no new `error:`; new warnings listed in the changelog.
- [ ] BUILD-3 Bundle id still `com.wateen.app`, App Group `group.com.wateen.app`, SwiftData models unchanged (or a migration approved).
- [ ] BUILD-4 Backup manifest still version 1 and reads old backups.
- [ ] BUILD-5 SIM: render audit EN + AR (no leftover English in AR, no stray digits) for every changed screen.
- [ ] BUILD-6 SIM: tap crawl EN + AR for every changed screen: no crash, no broken text; any "no visible effect" control explained.

## 1. Band (DEVICE)
- [ ] BAND-1 Band screen: connected state, live HR moving; when blank, the reason is stated (R9).
- [ ] BAND-2 Benchmark mode on: Whoop app still scores the night; Wateen sends no writes (R4).
- [ ] BAND-3 Overnight with Wateen in background: a full night recorded (R1, R2).
- [ ] BAND-4 Turn band Bluetooth off/on or walk away: Wateen reconnects within ~30 s; `connection-log.txt` shows the events (R1).
- [ ] BAND-5 Force-quit at night: next morning the missed-night card shows 05:00-15:00 (R3).
- [ ] BAND-6 Battery matches the Whoop app within a few percent (R6).
- [ ] BAND-7 Sync right after the Whoop app synced: says nothing new, not locked (R7, R8).
- [ ] BAND-8 FakeBand on the Mac: pairs, live HR shows, nothing saved (R5).

## 2. Scores (DEVICE + Whoop app for reference; Whoop is a reference, not the truth)
- [ ] SCORE-1 Sleep window, stages, efficiency logged in `testing/whoop-vs-wateen-log.md`.
- [ ] SCORE-2 Resting HR within ~2 bpm of Whoop's (R13).
- [ ] SCORE-3 Day strain and calories in Whoop's range; "yesterday's strain" is yesterday's (R14-R16).
- [ ] SCORE-4 App left open overnight: sleep debt and tonight's need update by morning (R10).
- [ ] SCORE-5 Same calibration countdown on Today, Health and Calibration (R11).
- [ ] SCORE-6 No skin temperature on a live-only night (R12).
- [ ] SCORE-7 CI unit tests for Recovery, Sleep, Strain, HRV, Healthspan pass (logic).

## 3. Alarm and haptics (DEVICE, band nearby)
- [ ] ALARM-1 Sleep planner > Test on band: buzz stops by itself within seconds (R17).
- [ ] ALARM-2 Stop buzz button stops it at once (R17).
- [ ] ALARM-3 Benchmark on: band alarm shows the "Benchmark mode is on" message, not a silent failure.
- [ ] ALARM-4 Benchmark off: alarm saved on the band; it buzzes ~60 s and stops (R18).
- [ ] ALARM-5 iPhone alarm rings in Silent; Stop opens the 3-breath check; follow-up alarm every 3 min until done.
- [ ] ALARM-6 Band alerts: each Test plays its pattern and stops; quiet hours respected.

## 4. Today (SIM + DEVICE)
- [ ] TODAY-1 Sleep, Recovery, Strain dials open Sleep, Recovery, Strain pages.
- [ ] TODAY-2 Scrolling Today stays smooth for a minute; no freeze (R22).
- [ ] TODAY-3 + menu: Journal, Meal, Water 250 ml, Caffeine presets and custom, Add activity, Start activity each work and log.
- [ ] TODAY-4 Ask bar opens Coach (crawl cannot see this: check on DEVICE).
- [ ] TODAY-5 Health monitor tile opens Vitals; Stress tile opens Stress; calibration card opens Calibration.
- [ ] TODAY-6 Battery opens Band; streak pill opens Streak info; profile menu opens Profile and Settings.
- [ ] TODAY-7 Day pager goes back 6 days and returns; past days show their rings.
- [ ] TODAY-8 Detected workout tap opens the confirm sheet; manual activity opens its detail.
- [ ] TODAY-9 Tonight's sleep opens Sleep planner; shows bedtime and wake time / band alarm state.
- [ ] TODAY-10 Dashboard: Customize, add, remove, reorder, save; stress and strain-recovery charts open their pages.
- [ ] TODAY-11 Ramadan card shows when Ramadan mode is on.
- [ ] TODAY-12 Hijri and Gregorian dates visible; Settings "Hijri date" switch hides/shows Hijri. (FAILS at baseline: O1)
- [ ] TODAY-13 Instant HR response after caffeine/meal visible without opening hidden sections. (FAILS at baseline: O3)

## 5. Nutrition (SIM + DEVICE)
- [ ] NUTR-1 Log meal by search, library, barcode, manual; Save to My foods.
- [ ] NUTR-2 Over goal shows real overage, not 0 (R26).
- [ ] NUTR-3 Caffeine curve and sleep-safe time correct after logging (R25).
- [ ] NUTR-4 Water add and Undo last; swipe Delete on an entry.
- [ ] NUTR-5 AI describe/photo estimate (DEVICE with key).

## 6. Coach and AI (DEVICE with key)
- [ ] COACH-1 Coach answers using own data, claim tags shown, Saudi dialect, Western digits.
- [ ] COACH-2 Slow model: stops at 45 s with the message (R19).
- [ ] COACH-3 Weekly report button responds (R20).
- [ ] COACH-4 Page coach bar and tips on each page that has one.
- [ ] COACH-5 Coach memory add/remove persists.

## 7. Lab (SIM)
- [ ] LAB-1 Segments Trends, Patterns, Learn, Scores, Data all load.
- [ ] LAB-2 Start and remove an experiment.
- [ ] LAB-3 Scores: metric boards, manual pick, lock/unlock, Share results CSV.
- [ ] LAB-4 Export CSV share sheet opens with data.

## 8. Data safety (DEVICE)
- [ ] DATA-1 Install the new build over the old one: nights, Whoop import, bake-off picks, logs, settings all still there.
- [ ] DATA-2 Backup then restore on the same phone: everything returns, including Journal and Lab results. (FAILS at baseline: O2)
- [ ] DATA-3 Demo mode on/off: real data untouched.
- [ ] DATA-4 Whoop export import and Remove imported data.
- [ ] DATA-5 Apple Health sync writes water/caffeine/meals and deletes them when deleted in Wateen.

## 9. Language, layout, accessibility (SIM)
- [ ] LANG-1 Arabic: counted nouns correct, product names kept (R28).
- [ ] LANG-2 Digits 123 / ١٢٣ follow the setting everywhere.
- [ ] LANG-3 Date pickers Gregorian with Western digits on a Saudi-region device (R23).
- [ ] LANG-4 The و mark never mirrors in RTL (R29).
- [ ] LANG-5 Light and dark mode both checked for every changed screen.
- [ ] LANG-6 Touch targets ≥ 44 pt; VoiceOver labels on icon-only buttons.

## 10. Widgets, Siri, notifications (DEVICE)
- [ ] WIDGET-1 Widget shows today's fuel/recovery after logging (R24).
- [ ] WIDGET-2 Live Activities: caffeine sleep-safe and fasting countdowns.
- [ ] SIRI-1 Log water / caffeine / meal, Today's recovery, Wateen summary.
- [ ] NOTIF-1 Recovery ready, wind-down, bedtime recording reminder, sideload expiry reminder.
