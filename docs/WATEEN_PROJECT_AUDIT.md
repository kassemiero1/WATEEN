# Wateen project audit

Audit date: 5 Dec 2026 (Riyadh). Audited commit: `c780dba` on `main` (build 189).
Scope: read-only investigation. No application source was changed for this audit.
Companion documents (all in `docs/`): WATEEN_MASTER_FEATURE_REGISTER, WATEEN_REPAIRED_ISSUES,
WATEEN_DESIGN_BASELINE, WATEEN_TRACEABILITY_MATRIX, APPROVED_REQUIREMENTS, PROJECT_ROADMAP,
PROJECT_PROGRESS, WATEEN_CHANGELOG, WATEEN_REGRESSION_CHECKLIST, WATEEN_HANDOVER, FINAL_QA_REPORT,
WATEEN_RELEASE_READINESS.

## 0. Working environment (what can and cannot be tested)

| Where | What it is | What it can do | What it cannot do |
|---|---|---|---|
| Claude's cloud container | Linux, fresh clone of `kassemiero1/wateen` | Read and edit code, git, GitHub API, write docs | No Swift toolchain, no Xcode, no simulator; nothing here compiles the app |
| GitHub Actions (`build.yml`, macOS runners) | The only place the app is built | Core unit tests, unsigned IPA, simulator render audit and tap crawl (manual dispatch) | No band, no real Apple Health, no AI key; simulator only |
| Mazen's Mac (MacBook Pro mid-2017, Intel, macOS Sequoia via OpenCore) | Holds recordings, screenshots, the WHOOP reference library | File work, Python scripts, FakeBand | Current Xcode does not run on it; no iPhone Mirroring; overheats; crashes if the iPhone is plugged in with a VPN on |
| Mazen's iPhone (iOS 27.2.1) + Whoop 5.0 | The only real device | Real band, Health, alarms, haptics; installs via SideStore (LocalDevVPN on) | No remote control from Claude; every device check needs Mazen |

Consequence: "VERIFIED" in these docs means a passing CI test (logic), a CI simulator run (UI), or
Mazen's own device observation. Simulator results are never reported as device results.

Checkpoint: `main` at `c780dba` is the last known state (released as build 189). All audit work is on
branch `claude/project-thread-5iaeg8`; nothing is pushed to `main` (a push to `main` publishes a release).
No uncommitted work existed in the clone when the audit started.

## 1. How this audit was done and how far to trust it

| Evidence | What it covers | Limits |
|---|---|---|
| Source code at `c780dba` (166 Swift files, ~33k lines incl. strings) | Every screen, service and model listed here was traced in code | No Swift toolchain in the audit container, so nothing was compiled or run here |
| Git history (147 commits, 27 Nov to 5 Dec 2026) | What was added, fixed and when | Commit messages describe intent, not proof |
| GitHub Actions on `c780dba` | Core tests and the unsigned IPA build passed (run 47523692246) | The release push did not run the screen audit or tap crawl |
| Last tap crawl (`ui-crawl-*` branches, commits `2c140d4` to `3c300de`) | Every control tapped in English and Arabic on the simulator, with demo data | Simulator only, demo data, no band, no Apple Health, no AI key. English shards 0 serious; Arabic shard 0 had 2 flags already classed as known false positives. Arabic shards 1 and 2 were last run on an older commit (`5b7cbc4`) |
| Project notes (project memory, `testing/night-1-findings.md`, `research/wateen-whoop-master-audit.md`) | Real-band nights 1 to 3, owner decisions, rejected build 189 | Secondary evidence; checked against code where possible |

Nothing in this audit is marked VERIFIED unless a passing test or a real-device observation backs it.
Most of the app is "IMPLEMENTED BUT NOT VERIFIED" because the only automated device-level evidence is a
simulator tap crawl with demo data.

## 2. Repository structure

```
project.yml                  XcodeGen spec (xcodeproj generated, not committed). iOS 17+, Swift 5 mode.
                             Bundle id com.wateen.app, widget com.wateen.app.widget, App Group group.com.wateen.app.
Packages/WateenCore/         Pure logic, unit-tested with `swift test` (106 tests in 6 files)
  AI/                        Bring-your-own AI client (Claude, OpenAI, Gemini, OpenAI-compatible), model lists
  Analytics/                 Epochs, HRV, sleep staging, sleep score, recovery, strain, zones, stress, wear,
                             workouts, energy burn, instant response (HR after caffeine/meal), patterns, comparison
  Bakeoff/                   ~267 method versions per metric, scoreboard, sweep, reference stages, CSV export
  Band/                      Whoop frames and packets, alarm/haptic commands, band alerts, history offload,
                             record codec, replay harness
  Calendar/ Cycle/ Demo/ Healthspan/ Import/ Intake/ Nutrition/ Ramadan/ Sky/ Sleep/
Wateen/                      SwiftUI app
  App/                       WateenApp (entry, RootView, Dock, language/digits), UITestHook
  Bluetooth/                 WhoopBLETransport (CoreBluetooth, BandHub), BandStore, BandInsights,
                             BakeoffStore, ResponseCenter, UnlockWindow
  DesignSystem/              Two coexisting kits: "Atmosphere" (Screen, Card, GradientRing, wPrimary/wSecondary)
                             and the new Whoop kit lives in Features/Home/HomeKit.swift (WCard, WDial, wWell)
  Features/                  24 feature folders (see the register)
  Intents/                   Siri and Shortcuts (5 intents)
  Services/                  Settings keys, backup, Apple Health sync, Claude export/connector, demo mode,
                             formatting (Fmt), keychain, live activities, widget sync, signing expiry
  Resources/                 Localizable.xcstrings (EN + Saudi AR), Extra.xcstrings, fonts, pairing media, intro art
WateenWidget/                Home/Lock Screen widgets and Live Activities
WateenUITests/               ArabicAuditTests (render every screen), ButtonCrawlTests (tap every control)
Tools/FakeBand/              Mac CLI that pretends to be a band
connector/                   Optional Cloudflare Worker (MCP) so Claude can read Wateen data
android/                     Kotlin port, PAUSED since 1 Dec 2026 (workflow is manual-only)
.github/workflows/           build.yml (core tests, IPA, release "latest", on-demand audit/crawl), android.yml
docs/                        arabic-style.md, strings/
```

## 3. Entry point, navigation and state

- Entry: `Wateen/App/WateenApp.swift` `WateenApp`. At launch it sets the notification router, creates the
  Bluetooth central (`BandHub.ble.resume()`, needed for overnight background restore) and starts
  `BandAlertCenter`. SwiftData container holds `IntakeEntry` and `SavedFood`.
- Root: `RootView` keeps four tab stacks alive in a `ZStack` (Today, Nutrition, Health, Lab) and shows one by
  opacity. A floating `Dock` holds the four tabs and a round Coach button that opens `CoachView` as a sheet.
- Full-screen covers on the root: onboarding (until `onboarded`), breathing check after the phone alarm
  (`pendingBreathCheck`).
- On launch and on becoming active: band reconnect, `BandInsights.refresh()`, signing-expiry reminder,
  sleep-planner reminder, Claude connector sync, widget sync on leaving.
- Health sub-pages are routed through `HealthRoute` (recovery, sleep, strain, alarm/sleep planner, band,
  trends, stress, vitals, calibration).
- Language and digits switch live via `.environment(\.locale)` and `.id(languageRaw + digitsRaw)`; text built
  in code uses `tr()`.

## 4. Persistence (what must survive an upgrade)

| Store | Location | In backup? |
|---|---|---|
| Intake log (water, caffeine, meals) | SwiftData `IntakeEntry` | Yes (`intake.json`) |
| Saved foods | SwiftData `SavedFood` | Yes (`foods.json`) |
| Band records, raw frames, nights, days, Whoop import, Apple Health import, healthspan cache, bake-off stages, connection log | Application Support/`band/` | Yes (`band/…`, raw optional) |
| Settings, goals, alarm, dashboard, journal habits, activities, coach memory, cycle, streak, intro-seen flags | UserDefaults | Yes (`settings.plist`, minus device keys) |
| Journal entries | Application Support/`journal.json` | **No** (outside `band/`) |
| Lab results (blood tests) | Application Support/`labs.json` | **No** (outside `band/`) |
| AI keys | Keychain | No (by design) |

Upgrade-in-place rule (owner, 4 Dec): same bundle id, same data store, same backup format. Build 189 kept
all three (bundle id unchanged, no SwiftData model change, backup manifest still version 1).

## 5. Permissions and capabilities (from project.yml)

Bluetooth (always, background `bluetooth-central`), HealthKit read/write, AlarmKit, Live Activities, camera,
photo library, microphone and speech recognition (Coach voice), location when in use (route recording during a
live workout only), App Group. Note: earlier project notes say "the app no longer asks for location"; that
was true for weather, but route tracking added location back for workouts.

## 6. Build, tests and release baseline

- CI `build.yml`: on push to `main` it runs core tests, builds unsigned IPAs and publishes release `latest`.
  A push to `main` therefore ships a build. Screen audit and tap crawl run only on manual dispatch.
- Baseline on `c780dba`: core tests passed, IPA built. 106 core unit tests (CoreTests 36, BandAnalytics 46,
  Healthspan 10, BandAlerts 8, Sweep 5, Demo 1).
- No unit tests for the app target's view logic, backup round-trip, or BLE transport. UI coverage is the
  render audit and tap crawl only.
- Android is paused; its CI is manual-only.

## 7. Development history (short)

- 27-28 Nov: core app, Arabic, bake-off, BLE layer, demo mode, imports, backup, Apple Health, Siri.
- 29 Nov: digit choice, Android port (now paused).
- 1 Dec: build 158 "final build" (Whoop audit features, Coach bar on every page, Learn library, Wateen Age).
- 2-4 Dec: real-band nights, findings logged; redesign previews and logo approved.
- 5 Dec: PR 8 Claude connector, PR 9 overnight reconnect, PR 10 redesign + 14 features + band fixes,
  PR 11 band buzz alerts. Released as build 189. Same day the owner rejected build 189's design and asked
  to stop.

## 8. Key findings

### 8.1 Regressions introduced by the build 189 Today rewrite (functional, not just visual)
Compared with build 158's Today (`git show 1d18f05:Wateen/Features/Today/TodayView.swift`):

1. **Hijri date no longer shown anywhere.** `TodayView` still computes `hijri` but never displays it; no other
   screen or widget shows it. The "Hijri date" switch in Settings and setup now does nothing. (BROKEN)
2. **Gregorian date no longer shown on Today.** The pager shows "Today"/"Yesterday" only.
3. **Today's briefing card removed**: caffeine still active and sleep-safe time, "bed by" time, coffee
   cut-off, logged-so-far line, recovery explanation with HRV/RHR vs baseline and skin-temperature note.
   Parts survive elsewhere (caffeine on Nutrition, bedtime on the Tonight card) but the combined
   briefing is gone.
4. **"How your body responded" card removed** (instant HR response after caffeine/meals). The data now only
   appears inside the Timeline, which is **hidden by default** in build 189 (`hideTimeline` default changed
   from false to true). This is the directive's own example feature (energy drink then raised HR).
5. **Body card removed**: live heart rate on Today and "your usual HRV and RHR range". Live HR still exists on
   Vitals and Band.
6. **Today page coach removed**: `.pageCoach(.today)` is no longer attached, so the Coach bar and first-visit
   tip on Today are gone (they still exist on 8 other pages).
7. **Settings > Customise Today is stale**: four of its six switches (briefing, responses, quick log, body)
   control sections that no longer exist. Only Fuel and Timeline still work. The new dashboard has its own
   Customize sheet.

### 8.2 Other defects or risks found in code
8. **Backup misses Journal and Lab results** (`journal.json`, `labs.json` sit outside `band/`). A restore
   loses them. Not a build 189 regression; present since those features were added.
9. **Feature intros may fire for hidden tabs at launch (suspected).** Nutrition and Lab attach
   `.featureIntro` on `onAppear`, but all four tabs are rendered at launch (hidden by opacity), so their
   intros can present over Today on first launch after an upgrade. Needs a device check.
10. **Intro replay ("i" button) exists only on Sleep planner**, though the approved spec says every feature.
11. **Band alarm and smart alarm modes cannot reach the band in Benchmark mode** (default on during the
    Whoop month): `setAlarm` throws `listenOnly`, and smart re-timing only runs after a history sync,
    which Benchmark mode never does. The iPhone (AlarmKit) alarm is the working path this month.
12. **Strength trainer intro** (5 cards) exists in assets but no Strength trainer feature exists; it is
    not attached anywhere. Dashboard "Strength activity time" uses manual activities only.
13. **Lab tab does not hold Import / Backup** as decided on 4 Dec; those are still only in Settings.
14. **Two design systems coexist** (see the design baseline). This is the root of the "half redesigned"
    impression, not a functional bug.

### 8.3 Directive items that conflict with earlier owner decisions
The new directive lists these as product features. The code and the owner's earlier decisions say:

| Item | Status | Owner decision |
|---|---|---|
| Live weather, temperature, feels-like, humidity, wind | PLANNED (not in code) | Weather REMOVED 27 Nov 2026 |
| Sunrise, sunset, daylight | PLANNED (sun math kept only for Ramadan iftar default) | REMOVED from UI 27 Nov 2026 |
| UV, air quality, dust, environmental correlations | PLANNED (not in code) | Environmental health DEFERRED 1 Dec 2026 |
| Prayer times | Not in directive; REMOVED 27 Nov 2026 | Stay removed unless asked |

These are recorded as PLANNED and are not being built until the owner confirms they are back in scope.

### 8.3b WHOOP reference library (verified, not redone)
A separate thread is building it on the Mac at `~/Desktop/WATEEN/WHOOP-REFERENCE` (read-only check on
5 Dec, ~18:20 Riyadh):
- Source `~/Desktop/WATEEN/Wateen records copy`: **140 screenshots** (not 138) and **19 recordings**
  (20.0 min, all 1206x2622 HEVC). IDs WHOOP-001..140 and REC-01..19.
- Done: stage 1 inventory and metadata (`quality-reports/stage1-inventory.md`, `screen-inventory/screenshots.csv`),
  quality metrics, near-duplicate check, 7 contact sheets, stage 2 recording analysis started.
- In progress: per-screen notes (WHOOP-001..024 written at check time), extracted frames, design system,
  navigation flows, feature inventory.
- This audit does not duplicate that work. The visual rebuild (roadmap M3+) depends on it.

### 8.4 Duplicated or apparently unused code (report only, nothing deleted)
- Old Atmosphere components (`Screen`, `Card`, `GradientRing`, `RingSummary`, `AtmosphereGlow`,
  `CategoryGradient`) and the new Whoop kit (`WCard`, `WDial`, `whoopPage`) both in use.
- `PrimaryButtonStyle`/`SecondaryButtonStyle` (glass capsule) alongside `WellButtonStyle`.
- `TodaySection` cases briefing/responses/quickLog/body are now unused by Today.
- `CoachPage.today` text is unused (Today no longer attaches the page coach).
- `IntroSet.st` (Strength trainer) is defined but never shown.
- `WateenCore/Sky/SunTimes` used only for the Ramadan iftar default.
- `android/` is paused but kept.

## 9. Recommended implementation sequence (needs approval)
1. Restore the lost Today functions inside the new layout (Hijri + Gregorian date, briefing facts,
   instant responses, live HR/usual range, Today page coach), and fix or retire the stale Customise Today
   switches. Presentation-layer only; data and services already exist.
2. Fix backup coverage for `journal.json` and `labs.json` (data, small, keeps backup version 1 readable).
3. Confirm or fix the hidden-tab intro trigger; add intro replay buttons where spec'd.
4. Then the visual rebuild, screen by screen, measured against the owner's WHOOP reference library
   (being built in a separate thread): Sleep, Recovery, Strain, Health first (still in the old layout),
   then sizes (~20-25% too large), buttons (lighter than the glass capsules), intro art.
   One screen per change, each checked against the regression checklist.
5. Only after the owner confirms scope: environmental health / weather.

## 10. Security and privacy (static review)
- No accounts, no analytics, no Wateen server. Health data stays on the iPhone except where the user turns on:
  - **AI provider** (Claude / OpenAI / Gemini / OpenRouter / custom base URL): Coach sends the last 7 days of
    logs and band summaries as context; meal photos, Whoop screenshots and lab reports are sent for reading.
    Keys are in the Keychain per provider (`Services/Keychain.swift`), never in source.
  - **Claude connector**: uploads the last 90 days to the user's own Cloudflare Worker, Bearer key compared
    in constant time (`connector/worker.js`); delete endpoint exists.
  - **Open Food Facts**: barcode digits only.
  - **Apple Health**: on-device HealthKit.
- Network hosts in code: api.anthropic.com, api.openai.com, generativelanguage.googleapis.com,
  openrouter.ai, world.openfoodfacts.org, user's workers.dev; links to whoop.com and scholar.google.com.
- No `print`/`NSLog` logging of health data found. `connection-log.txt` holds BLE events only.
- Band data folder is included in the iPhone's own backup (`isExcludedFromBackup = false`); lab results use
  complete file protection.
- The repo is PUBLIC (since 28 Nov, for free CI minutes): bundled Whoop pairing clips and intro crops from
  Whoop recordings are therefore public. Owner accepted the pairing clips; intro crops were not discussed.
  Directive says "do not copy proprietary assets": flag for decision when intros are rebuilt.

## 11. Health metric source of truth (summary)
Every metric is labelled measured / estimate / pattern in the UI (`ClaimChip`). Whoop numbers are a reference,
not ground truth (owner rule).

| Metric | Source | Unit | Method (file) | Missing data | Limitation |
|---|---|---|---|---|---|
| Heart rate (live) | Band BLE live stream | bpm | `WhoopBLETransport.live` | blank with reason | needs app alive in background |
| HRV | Band R-R intervals overnight | ms (RMSSD) | `Core/Analytics/HRV.swift` | "—" | live-only nights fewer beats |
| Resting HR | Overnight HR | bpm | `Recovery.swift`/`Sleep.swift` (Whoop-like version in 189) | "—" | 4-5 bpm below Whoop before fix |
| Sleep window, stages | HR + motion epochs | h:mm | `Sleep.swift`, `Epochs.swift`, `Wear.swift` | patchy nights marked, not scored | deep sleep under-counted live-only |
| Sleep score, need, debt | Derived | %, h | `SleepScore.swift`, `BandInsights` | calibrating text | different model from Whoop |
| Recovery | HRV, RHR z vs own baseline, sleep | 0-100 % | `Recovery.swift` | calibrating 3 nights | cycle-aware for women |
| Strain | HR reserve TRIMP | 0-21 | `HeartZones.swift` | "—" | ran ~50% of Whoop before fix |
| Calories | HR-based energy burn | kcal | `EnergyBurn.swift` | "—" | estimate |
| Steps, distance, active energy | Apple Health | count, km, kcal | `HealthSync.swift` | hidden | not from the band |
| Skin temp | Band (not in Benchmark live-only) | °C delta | `BandInsights` | hidden on live-only nights | |
| Respiratory rate | Band | breaths/min | `Sleep.swift` | "—" | |
| Stress | HR + HRV while still | 0-3 | `Stress.swift` | "No reading yet" | estimate |
| VO2 max, Wateen Age | Derived over 21+ days | ml/kg/min, years | `Core/Healthspan/*` | countdown | estimate |
| Caffeine in body | Logged doses, Bateman model | mg | `Caffeine.swift` | 0 | population half-life, user-adjustable |
| Instant response | HR before/after a log | Δ bpm | `InstantResponse.swift` | none shown | one event is not a pattern |
| Patterns | Logs vs metrics, permutation test | effect, p | `Patterns.swift` | "not enough days" | labelled "not proven" |
| SpO2 | not measured | | | | known gap |
