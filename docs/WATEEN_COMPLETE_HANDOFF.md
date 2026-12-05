# WATEEN — complete project handoff

Written 6 Dec 2026, 00:45 Riyadh (5 Dec 21:45 UTC) for a brand-new Claude Code conversation.
Repo branch at time of writing: `claude/project-thread-5iaeg8` head `db395f3` (draft PR #12, unmerged).
`main` = `c780dba` = build 189 (released 5 Dec).

This file is the entry point. It links to the detailed documents in `docs/` rather than repeating them.
Everything here was checked against the code, git, CI and the reference files on 5 Dec unless it says
**[unverified]** or **[from notes]**. Nothing in the app was changed to write it.

> **The three rules that matter most**
> 1. **WHOOP is the only design reference.** The WHOOP screenshots and recordings are the specification.
>    Old Wateen layouts (Atmosphere, build 158, build 189) must NOT guide the rebuild.
> 2. **Keep every working function.** Throw away old visuals, never old functionality, data, calculations,
>    Bluetooth behaviour, integrations or repairs (R1–R36).
> 3. **Reference first, one screen at a time.** Find the WHOOP reference before touching a screen, then
>    compare side by side (both in ENGLISH) before moving on. Never bigger or bolder than WHOOP.

---

## Contents
1. Project overview
2. Current project status
3. Technology stack and architecture
4. Complete project folder structure
5. Development history and previous decisions
6. Complete feature inventory
7. Completed features
8. Partially completed features
9. Broken features and known bugs
10. Planned and unimplemented features
11. WHOOP reverse-engineering progress
12. Screenshot and video reference inventory
13. WHOOP screen inventory and navigation
14. Mandatory WHOOP-only design requirements
15. Previous Wateen design decisions to discard
16. Functionality that must be preserved
17. Technical environment and limitations
18. Build and execution instructions
19. Important source files and what they do
20. Outstanding tasks and priorities
21. Known risks and unresolved questions
22. Exact instructions for the next Claude session
23. Continuation roadmap (Phases 1–7)

---

## 1. Project overview

- **Wateen (وتين)** is a personal iPhone app that reads Mazen's own **WHOOP 5.0** band directly over
  Bluetooth (like the open-source NOOP / OpenStrap projects) and computes its own sleep, recovery, strain,
  stress and health-monitor metrics. It also has nutrition/caffeine/water logging, an AI coach (bring your
  own API key), a Lab (algorithm bake-off, patterns, Wateen-vs-WHOOP comparison), Ramadan mode,
  Hijri/Gregorian dates, a sleep planner with band and iPhone alarms, women's-health features and more.
- **Personal project, not for public release.** The GitHub repo is public only to get free CI minutes.
- **Owner:** Mazen. Lives in Saudi Arabia (Asia/Riyadh). Languages: English + Saudi-dialect Arabic.
- **Current goal (5 Dec 2026):** rebuild the entire interface to reproduce the WHOOP app as closely as the
  evidence allows, screen by screen, while keeping all of Wateen's working functionality and its own extra
  features (shown in WHOOP-style cards below WHOOP's sections).
- **Hardware:** WHOOP 5.0 (MG support exists in code; MG ECG work is on a separate unmerged PR #3).
  Band firmware auto-updated by the WHOOP app on 1 Dec from 50.43.2.0 to **50.44.1.0**.
- **WHOOP membership:** one-month trial, **ends 2027-01-01**, will NOT be renewed. Any ground truth (exports,
  WHOOP scores, screenshots) must be captured before then.

## 2. Current project status

| Area | Status (5 Dec 2026) | Evidence |
|---|---|---|
| Build 189 on `main` | Released, installed on Mazen's iPhone. Mazen **rejected its design**. | `c780dba`, release `latest` |
| Audit (M0) | Done and approved | `docs/WATEEN_PROJECT_AUDIT.md` and the other docs |
| M1: restore what 189 lost (dates, briefing, responses, body card, Today coach, Customise Today, backup of journal/labs, intros on visible tab only) | Coded (R32–R36), CI build + tests pass, CI crawl clean. **Not device-verified, not merged.** | commit `32572d6`, `docs/FINAL_QA_REPORT.md` |
| Stage 1 design tokens (measured from WHOOP) | Coded and committed | `docs/WATEEN_DESIGN_SPEC.md`, `36918c6` |
| Page rebuild from WHOOP refs | **In progress.** Home partly matched (CLOSE). Recovery, Sleep, Strain, Stress Monitor, Trend view, Health Monitor rebuilt in code but **not yet compared side by side**. | `docs/WATEEN_VISUAL_QA.md` round 2 |
| Not started | Journal, Coach, My memory, Profile/Levels/Achievements/Streak, Band/Device settings (incl. charging animation, off-body reminder), Settings regroup, Calibration timeline, Health tab hub, Healthspan, Labs, article pages, Nutrition, Lab tab, onboarding/pairing, intros | `docs/WATEEN_WHOOP_SCREEN_MAP.md` |
| CI on the branch | `db395f3` build + core tests **passed** (run 47570360726). Full EN+AR screen audit run 47570179265 on `f4bcd40` was still running at handoff (it does not include `5555d62`). | GitHub Actions |
| Device testing | Only build 158 nights 1–3 and the Apple Health install are device-verified. Nothing from 189 or the branch has device evidence. | `/mnt/project-files/testing/` |
| Android | **Paused** (1 Dec). Code kept in `android/`; workflow manual-only. | |

Another thread ("Rebuild Wateen screens to match WHOOP") was handed the page rebuild on the same branch at
6 Dec 00:17 Riyadh. **Before you start, `git fetch` and check whether that thread pushed newer commits.**

## 3. Technology stack and architecture

- **iOS app:** SwiftUI, iOS 17+ deployment target, Swift 5 language mode, **XcodeGen** (`project.yml`;
  the `.xcodeproj` is generated, never committed). Bundle id **`com.wateen.app`**, widget
  `com.wateen.app.widget`, App Group **`group.com.wateen.app`**, UI tests `com.wateen.uitests`.
  `MARKETING_VERSION 0.1.0`; the build number is set by CI.
- **Pure-logic package:** `Packages/WateenCore` (Swift Package, no UI). **106 unit tests** in 6 files
  (CoreTests 36, BandAnalyticsTests 46, HealthspanTests 10, BandAlertsTests 8, SweepTests 5, DemoDataTests 1).
- **Bluetooth:** CoreBluetooth in `Wateen/Bluetooth/WhoopBLETransport.swift` (791 lines). WHOOP custom
  service `FD4B0001-CCE1-4033-93CE-002D5875F58A` (characteristics `FD4B00xx-…`), plus standard Heart Rate
  `180D/2A37`, Battery `180F/2A19`, Device Info `180A`. Background mode `bluetooth-central` with state
  restoration; the central is created in `WateenApp.init()` (`BandHub.ble.resume()`).
- **Persistence:** SwiftData (`IntakeEntry`, `SavedFood`), files in Application Support/`band/` (records,
  raw frames, nights, days, imports, bake-off stages, `connection-log.txt`), `journal.json`, `labs.json`,
  UserDefaults (settings, goals, alarm, dashboard, habits, activities, coach memory, cycle, streak, intro
  flags), Keychain (AI keys). Backup = one zip, manifest **v1**.
- **Navigation:** `RootView` keeps four tab stacks alive (Today, Nutrition, Health, Lab) in a `ZStack`,
  switched by opacity; floating `Dock` with the four tabs plus a round **Coach (و)** button that opens
  `CoachView` as a sheet. Health sub-pages route through `HealthRoute` (recovery, sleep, strain, alarm =
  Sleep planner, band, trends, stress, vitals, calibration) in `Features/Health/HealthViews.swift`.
- **Scores pipeline:** band records → `BandStore` → WateenCore analytics (Epochs, Wear, Sleep, SleepScore,
  HRV, Recovery, HeartZones, EnergyBurn, Stress, Workouts) → `BandInsights` (observable, `refresh()`),
  read by every screen. Bake-off picks the method version per metric (`Core/Bakeoff`, `BakeoffStore`).
- **AI:** `Core/AI/AIClient.swift` raw HTTP to Claude (default model `claude-opus-5-5`), OpenAI, Gemini, or
  any OpenAI-compatible base URL (OpenRouter is what Mazen uses). Key per provider in Keychain.
- **Other targets:** `WateenWidget/` (widgets + Live Activities), `WateenUITests/` (render audit + tap
  crawl), `Tools/FakeBand` (Mac CLI pretending to be a band), `connector/worker.js` (optional Cloudflare
  Worker MCP so Claude can read Wateen data), `android/` (paused Kotlin port).
- **Two UI kits coexist** (root of the "half redesigned" look): old Atmosphere (`DesignSystem/Components.swift`,
  `HealthComponents.swift`, `Typography.swift`) and the WHOOP kit (`Features/Home/HomeKit.swift`:
  `WCard`, `WDial`, `wWell`, `whoopPage`; `Features/Home/DetailKit.swift`: `detailNav`, `HeroRing` 260/16,
  `ContributorBlock`, `RatingRow`, `WeeklyTrendCard`). New work uses the WHOOP kit; retire old pieces only
  after no screen uses them.

Detail: `docs/WATEEN_PROJECT_AUDIT.md` sections 2–6.

## 4. Complete project folder structure

```
project.yml                 XcodeGen spec (targets, entitlements, Info.plist keys, permissions)
Packages/WateenCore/        Pure logic + 106 tests
  Sources/WateenCore/
    AI/          AIClient, AIModels
    Analytics/   Comparison, EnergyBurn, Epochs, HRV, HeartZones, InstantResponse, Patterns,
                 Recovery, Sleep, SleepScore, StrainPlanner, Stress, Wear, Workouts
    Bakeoff/     Methods (~267 versions), ReferenceStages, Scoreboard, ScoresExport, Sweep
    Band/        Band (protocol + MockBand), BandAlarm (cmd 66/69/19/122), BandAlerts, HistoryOffload,
                 RecordCodec, Replay, WhoopFrame, WhoopPackets
    Calendar/    HijriDate (Umm al-Qura, sunset rollover, ±2 day adjust)
    Cycle/ Demo/ Healthspan/ (VO2Max, WateenAge) Import/ (AppleHealthExport, WhoopExport, Zip*)
    Intake/      AppGroup, BodySnapshot, Caffeine (Bateman), Hydration, TodaySnapshot
    Nutrition/   EnergyTarget (Mifflin-St Jeor), Food, FoodLibraryData (~390 Saudi/Arabic foods), OpenFoodFacts
    Ramadan/ Sky/ (SolarMath, SunTimes — used only for the Ramadan iftar default) Sleep/ (SleepPlan)
  Tests/WateenCoreTests/  6 test files
Wateen/
  App/            WateenApp (entry, RootView, Dock, language/digits, tabVisible), UITestHook
  Bluetooth/      WhoopBLETransport (BandHub, CoreBluetooth, watchdog, ConnectionLog), BandStore,
                  BandInsights, BakeoffStore, ResponseCenter, UnlockWindow
  DesignSystem/   ColorTokens, Components, HealthComponents, Typography, KeyboardDismiss, TimeField, WDatePicker
  Features/       AI Activity Alarm BandAlerts Coach Cycle Health Healthspan Home Import Intro Journal
                  Lab Labs Learn Nutrition Onboarding Profile Ramadan Settings Stress Today Trends Vitals
  Intents/        Siri / Shortcuts (5 intents)
  Services/       AIStore AppSettings Backup ClaudeConnector ClaudeExport DemoMode Fmt HealthSync IntakeEntry
                  Keychain LiveActivities MethodNames MorningSummary SavedFood SigningExpiry WidgetSync
  Resources/      Localizable.xcstrings (EN + Saudi AR), Extra.xcstrings, fonts, pairing media, intro art
Shared/           WateenActivity (Live Activity attributes)
WateenWidget/     WateenWidget, WateenBodyWidget, WateenLiveActivity
WateenUITests/    ArabicAuditTests (render every screen), ButtonCrawlTests (tap every control)
Tools/FakeBand/   Mac test band
connector/        Cloudflare Worker + README
android/          Paused Android port
.github/workflows/ build.yml (core tests, IPA, release, on-demand audit/crawl), android.yml (manual)
docs/             see section 5 table
```
Feature-folder file lists: `docs/WATEEN_MASTER_FEATURE_REGISTER.md` (every feature names its files).

Outside the repo:
- `/mnt/project-files/` (shared Claude project folder): `research/` (BLE protocol, WHOOP master audit, WHOOP
  app study), `testing/` (nightly WHOOP vs Wateen log, night-1 findings), `tracker/`, `wateen-ui/` (previews,
  logo files, `whoop-refs-5dec/` reference screenshots), `wateen-docs/` (copies of some repo docs),
  `uploads/hearth/` (all files Mazen uploaded to the chat). Note `wateen-app/` there is an OUTDATED snapshot:
  use the repo.
- Mazen's Mac `~/Desktop/WATEEN/`: `WHOOP-REFERENCE/` (the reference library), `Wateen records copy/`
  (raw screenshots + recordings), `_frames/`, `claude-intro-frames/`, `claude-scratch/`, `frames.tar`
  (scratch; can be deleted only with Mazen's OK).

## 5. Development history and previous decisions

Short timeline (from git, 175 commits on the branch, and project notes):
- **27–28 Nov:** core app, Saudi Arabic, BLE layer, scoring, bake-off, demo mode, imports, backup, Apple
  Health, Siri, onboarding, band alarm. Weather, sun and prayer times removed.
- **29 Nov:** digit choice (123 / ١٢٣); Android port (paused 1 Dec).
- **1 Dec:** band arrived, membership activated. Build 158 "final build" (WHOOP-audit features, Coach bar
  on every page, Learn library of 34 explainers, Wateen Age / VO2).
- **2–4 Dec:** real-band nights 1–3; fixes collected; WHOOP-style redesign previews; logo approved.
- **5 Dec:** PR 8 Claude connector, PR 9 overnight reconnect, PR 10 redesign + 14 features + band fixes,
  PR 11 band buzz alerts → released as **build 189**. Mazen rejected 189's design; master directive audit;
  M1 repairs; stage 1 tokens; page rebuild started.

Existing documentation (read these, don't recreate them):

| Doc | What it holds |
|---|---|
| `docs/WATEEN_HANDOVER.md` | Short state + resume commands for the page-rebuild thread |
| `docs/WATEEN_PROJECT_AUDIT.md` | Full audit of build 189: structure, persistence, permissions, findings, security, metric sources |
| `docs/WATEEN_MASTER_FEATURE_REGISTER.md` | Every feature: status, screens, files, past fixes |
| `docs/WATEEN_REPAIRED_ISSUES.md` | Repairs R1–R36 and open problems O6–O8 (regression-sensitive) |
| `docs/WATEEN_REGRESSION_CHECKLIST.md` | BAND-, SCORE-, ALARM-, TODAY-, NUTR-, COACH-, DATA-, LANG-, WIDGET- checks |
| `docs/WATEEN_WHOOP_SCREEN_MAP.md` | Every WHOOP screen ↔ Wateen screen, action per screen, 9-stage plan (approved) |
| `docs/WATEEN_DESIGN_SPEC.md` | Stage 1 tokens measured from WHOOP screenshots |
| `docs/WATEEN_DESIGN_BASELINE.md` | Design history, the two UI kits, button audit of build 189 |
| `docs/WATEEN_VISUAL_QA.md` | Per-screen side-by-side status (rounds 1–2) |
| `docs/WATEEN_TRACEABILITY_MATRIX.md`, `docs/APPROVED_REQUIREMENTS.md` (REQ-001..036) | Requirement ↔ code ↔ test |
| `docs/PROJECT_ROADMAP.md` (M1–M8), `docs/PROJECT_PROGRESS.md`, `docs/WATEEN_CHANGELOG.md` | Plan and progress |
| `docs/FINAL_QA_REPORT.md`, `docs/WATEEN_RELEASE_READINESS.md` | QA results so far |
| `docs/arabic-style.md`, `docs/strings/` | Arabic rules and string audits |
| Mac `WHOOP-REFERENCE/README.md`, `master-report.md`, `138-SCREENSHOT-AUDIT.md` | Reference library |

Decisions that must not be reversed without Mazen:

| Decision | Date |
|---|---|
| **Weather, sunrise/sunset/daylight, and Environmental Health Intelligence are REMOVED** ("No dont include them i removed them"). Not planned. | 27 Nov, deferred 1 Dec, reconfirmed 5 Dec |
| Prayer times removed; circadian light advice dropped | 27–28 Nov |
| WHOOP membership countdown card removed; phone calls/messages buzzing the band cancelled | 29 Nov, 5 Dec |
| **WHOOP is the only design reference**; old Wateen designs erased ("erase the old wateen designs from your mind") | 5 Dec |
| **Light mode stays** (derived from the WHOOP look) | 5 Dec |
| **Dock: Today, Nutrition, Health, Lab + round Coach (و) button.** Lab stays a tab (holds Scores bake-off, Wateen vs WHOOP, Patterns, Experiments, Raw band data, Import WHOOP export, Export CSV, Backup and restore). | 4 Dec |
| **Logo: thin black-and-white ring with the و inside** (I1). Files `/mnt/project-files/wateen-ui/logo-i1/`. The و never mirrors in RTL. | 4 Dec |
| **Arabic:** Saudi dialect for conversational text only; UI labels/statuses plain (متصل / غير متصل / غير متاح); product names kept as-is ("Apple Health"). Digits user choice, default 123. | 28–29 Nov |
| Must **install over** the current app: same bundle id, same data store, same backup format (v1) | 4 Dec |
| Android paused | 1 Dec |
| Side-by-sides **both in English**; never bigger, bolder or more colourful than WHOOP; measure from full-res screenshots; search all references before asking Mazen for a screen | 5 Dec |
| **Do not copy WHOOP article text or photos into the app** (copyright; repo is public). Use WHOOP's layout, Wateen's own summary of the same facts, and a "Read on WHOOP" link. Own images. | 5 Dec |
| Intro art: WHOOP's own intro images at full resolution; recreate in the same style where quality is bad (Mazen's answer Q3). Note: this conflicts with the copyright rule above for a public repo; see section 21. | 5 Dec |
| **Strength trainer** and **Hide metrics** need Mazen's explicit yes before building | 5 Dec |
| WHOOP's numbers are a reference, not ground truth (Mazen's own observations can beat them) | 2 Dec |
| Benchmark mode (listen-only) ON by default during the WHOOP month so WHOOP keeps its history | 1 Dec |
| No pushes to `main` without Mazen's go (a push to `main` publishes a release) | standing |

## 6. Complete feature inventory

Status words required by the brief: **COMPLETE** (works and has test or device evidence), **PARTIALLY
COMPLETE**, **BROKEN**, **PLANNED**, **NOT IMPLEMENTED**, **UNKNOWN — REQUIRES VERIFICATION** (code exists,
traced, but no reliable evidence on the current build). Mapping from the register: VERIFIED → COMPLETE
(for the scope stated), NOT VERIFIED → UNKNOWN — REQUIRES VERIFICATION.
`Core/` = `Packages/WateenCore/Sources/WateenCore/`. Full detail per feature: `docs/WATEEN_MASTER_FEATURE_REGISTER.md`.

| # | Feature | Status | Main files | How it works / data | Known limits / what remains |
|---|---|---|---|---|---|
| A1 | WHOOP 5.0 / MG pairing and connection | UNKNOWN — REQUIRES VERIFICATION on 189 (worked on 158, device nights 1 & 3) | `Bluetooth/WhoopBLETransport.swift`, `Features/Onboarding/PairingFlow.swift`, `Features/Health/BandView.swift`, `Core/Band/WhoopFrame.swift`, `WhoopPackets.swift` | Scans WHOOP service, connects, subscribes; restore id; 15 s watchdog; retry; re-attach if iOS already holds link; `band/connection-log.txt` | PR 9 overnight reconnect not yet proven on a real night |
| A2 | Benchmark (listen-only) mode | COMPLETE (device, build 158) | `WhoopBLETransport.swift` `benchmark`, `protectWhoopHistory`, `send` | Blocks history offload, hello, alarm writes; only opted-in buzz cmds 19/122 | Blocks band alarm (O7) |
| A3 | Live heart rate + live-only night recording | COMPLETE on 158 (device); UNKNOWN on 189 | `WhoopBLETransport.live`, `BandStore.swift`, `Core/Analytics/Epochs.swift` | Standard HR 0x2A37 + R-R → epochs | Needs app alive in background; force-quit loses the night (R3 reminder) |
| A4 | History offload + firmware-lock detection | PARTIALLY COMPLETE | `Core/Band/HistoryOffload.swift`, `RecordCodec.swift`, `UnlockWindow.swift`, `tick()` | Chunk saved before ack; "History available" seen on fw 50.44.1.0 (2 Dec) | Full offload into Wateen never confirmed |
| A5 | Battery | UNKNOWN (fix R6 unverified) | `setBattery(_:standard:)` | 0x2A19 wins on disagreement >15 | |
| A6 | Sleep detection, stages, score, need, debt | Logic COMPLETE (unit tests); accuracy partial | `Core/Analytics/Sleep.swift`, `SleepScore.swift`, `Wear.swift`, `BandInsights.swift`, `Features/Health/HealthViews.swift` `SleepView` | HR + motion epochs | Deep sleep under-counted on live-only nights (O6); Sleep page rebuilt from WHOOP, not yet compared |
| A7 | Recovery | Logic COMPLETE (unit tests); not yet scored on device | `Core/Analytics/Recovery.swift`, `HRV.swift`, `Features/Health/RecoveryView.swift` | ln RMSSD + RHR z-scores vs own baseline + sleep; 3-night calibration; cycle-aware | Page rebuilt, not compared |
| A8 | Strain, HR zones, calories | Logic COMPLETE; R14/R15 fixes unverified on device | `Core/Analytics/HeartZones.swift`, `EnergyBurn.swift`, `StrainPlanner.swift`, `Features/Health/StrainPlanSheet.swift`, `HealthViews.swift` `StrainView`, `MovementCard.swift` | HR-reserve TRIMP 0–21; steps/distance/active energy from Apple Health | Strain was ~50% of WHOOP's on 158; page rebuilt from Night 3.MP4 0:47–0:56 |
| A9 | Workouts: detection, type guess, manual, live with route | UNKNOWN | `Core/Analytics/Workouts.swift`, `Features/Activity/*`, `Features/Health/ActivityViews.swift` | Location only during Track route | |
| A10 | Stress monitor (0–3) + breathing sessions | UNKNOWN | `Core/Analytics/Stress.swift`, `Features/Stress/StressView.swift`, `BreathSession.swift` | HR + HRV while still | Rebuilt; no day pager/zoom/gear (Mazen: no settings) |
| A11 | Band vibration alarm (exact / sleep goal / in the green) | PARTIALLY COMPLETE | `Core/Band/BandAlarm.swift`, `Features/Health/SleepPlannerView.swift`, `Features/Alarm/AlarmView.swift` | cmd 66 set, 69 disable, 19 haptics, 122 stop; re-armed each sync | Cannot reach band in Benchmark mode; smart re-time needs history sync (O7); physical buzz on 189 unverified |
| A12 | iPhone alarm + **three-deep-breath dismissal** | UNKNOWN (not device-tested) | `Features/Alarm/PhoneAlarm.swift` (AlarmKit iOS 26+, notification fallback), `BreathingCheckView.swift`, `WakeStopIntent` | 3 held breaths; follow-up alarm every 3 min until done | This is the working wake path this month |
| A13 | Band buzz alerts + double-tap | UNKNOWN | `Core/Band/BandAlerts.swift`, `Features/BandAlerts/*` | Wind-down, high stress, strain target, workout, low battery; quiet hours; every buzz followed by stop 122 | Double-tap report undocumented |
| A14 | Health Monitor (vitals vs normal range) | UNKNOWN | `Features/Vitals/VitalsView.swift` | Mean ± 2 SD of 30 nights; skin temp ±1 °C; skipped on live-only nights | Rebuilt from HEALTH-MONITOR-top.png; SpO2 not measured |
| A15 | Calibration timeline | UNKNOWN | `Features/Health/CalibrationView.swift` | One countdown everywhere (R11) | Not rebuilt yet |
| A16 | Trends / Trend view | UNKNOWN | `Features/Trends/TrendsView.swift`, `TrendData.swift` | | Rebuilt as WHOOP Trend view; metric picker sheet has no reference |
| A17 | Daily insights | UNKNOWN | `Features/Home/DailyInsights.swift` (53 EN+AR) | | |
| A18 | Wateen Age / VO2 max | Logic COMPLETE (unit tests) | `Core/Healthspan/*`, `Features/Healthspan/*` | 21+ days | Not rebuilt to WHOOP Healthspan |
| A19 | Streak, achievements, levels | UNKNOWN | `Features/Profile/*`, `Features/Home/StreakViews.swift` | | Not rebuilt |
| B1 | AI Coach chat | UNKNOWN on 189 | `Features/Coach/CoachView.swift`, `CoachContext.swift`, `Core/AI/AIClient.swift`, `Services/AIStore.swift`, `Keychain.swift` | Last 7 days of logs + band data as context; claims tagged measured/estimate/pattern; 45 s timeout | Not rebuilt |
| B2 | Coach memory | UNKNOWN | `Features/Coach/CoachMemory.swift` | UserDefaults `coach.memory`, last 40 | |
| B3 | Page coach (Coach bar + first-visit tips) | PARTIALLY COMPLETE | `Features/Coach/PageCoach.swift` | Today tip restored in M1 (`pageCoach(.today, bar: false)`) | |
| B4 | AI food logging (photo / description) | UNKNOWN (needs key, device) | `Features/Nutrition/AddFoodSheet.swift` | | |
| B5 | Caffeine logging + caffeine-in-body | Logic COMPLETE (unit tests) | `Core/Intake/Caffeine.swift`, `Features/Nutrition/IntakeViews.swift` | Bateman model, user half-life, sleep-safe threshold | |
| B6 | Hydration | Logic COMPLETE | `Core/Intake/Hydration.swift` | | |
| B7 | **Contextual analysis** of food/caffeine vs metrics: instant HR response + Lab Patterns | PARTIALLY COMPLETE | `Core/Analytics/InstantResponse.swift`, `Bluetooth/ResponseCenter.swift`, `Core/Analytics/Patterns.swift`, `Features/Lab/PatternViews.swift` | "How your body responded" restored on Today in M1; permutation tests labelled "not proven" | Correlation is never presented as cause |
| B8 | Weekly report | UNKNOWN | `CoachView.swift` | | |
| B9 | Claude connection (share, Shortcut, Cloudflare connector) | UNKNOWN | `Features/Settings/ClaudeSection.swift`, `Services/ClaudeExport.swift`, `ClaudeConnector.swift`, `connector/worker.js` | | |
| C1 | Lab tab (Trends, Patterns, Learn, Scores, Data) | UNKNOWN; PARTIAL vs 4 Dec decision | `Features/Lab/LabView.swift` | | Import + Backup still only in Settings |
| C2 | Patterns / N-of-1 experiments | Logic COMPLETE | `Core/Analytics/Patterns.swift` | | |
| C3 | Scores bake-off (~267 versions) | Logic COMPLETE (SweepTests) | `Core/Bakeoff/*`, `Bluetooth/BakeoffStore.swift`, `Features/Lab/ScoreboardView.swift` | Every 4th night held out; simplest within noise; picks lock 3 days after membership ends | Needs real nights + WHOOP export |
| C4 | Wateen vs WHOOP comparison | UNKNOWN (no real export yet) | `Features/Lab/ComparisonView.swift`, `Core/Analytics/Comparison.swift` | | |
| C5 | Raw band data, replay, CSV export | UNKNOWN | `Features/Health/ReplayView.swift`, `Core/Band/Replay.swift` | | |
| C6 | Learn library / scientific content (34 explainers, sources via Google Scholar, Strain & Recovery guide) | UNKNOWN | `Features/Learn/*` | Wateen's own text | WHOOP-style article pages not rebuilt |
| C7 | Lab results (blood tests, AI-read) | UNKNOWN | `Features/Labs/LabResults.swift`, `labs.json` | Backup fixed in M1 (R33) | |
| C8 | Feature intros (12 sets) | PARTIALLY COMPLETE | `Features/Intro/*` | Visible-tab only (R36) | Low-res art rejected; replay "i" only on Sleep planner; `st` set unused |
| D1 | **Sleep planner** (bedtime, wind-down, last meal, coffee cut-off, alarm) | Logic COMPLETE (unit tests) | `Core/Sleep/SleepPlan.swift`, `Features/Health/SleepPlannerView.swift`, `SleepPlanViews.swift`, `SleepGoals.swift` | | Visual not yet matched to WHOOP-084 / RSC-02..08 |
| D2 | "Wateen is recording" bedtime reminder + missed-night card | UNKNOWN | `SleepPlanViews.swift`, `TodayView.swift` | R3 | |
| E | **Environmental Health Intelligence** | NOT IMPLEMENTED — **REMOVED by owner decision** | none (grep finds no weather/air-quality code) | — | Do not build. See section 10 |
| F1 | Today (Home) | PARTIALLY COMPLETE | `Features/Today/TodayView.swift`, `Features/Home/*`, `Features/Settings/TodayLayout.swift` | M1 restored lost cards; Home CLOSE to WHOOP IMG_6525 | Sticky mini-ring header, My Journal card, sleep-debt row still to do |
| F2 | **Gregorian + Hijri dates** | Logic COMPLETE (unit tests); display restored in M1 (R32), device-unverified | `Core/Calendar/HijriDate.swift`, `TodayView.swift` `dateLine` | Umm al-Qura, sunset rollover, ±2 days | |
| F3 | Weather | NOT IMPLEMENTED — REMOVED | — | — | |
| F4 | **Ramadan mode** | UNKNOWN (Ramadan not active) | `Core/Ramadan/Ramadan.swift`, `Features/Ramadan/RamadanViews.swift` | Auto by Hijri; user suhoor/iftar; iftar default Riyadh sunset; fasting Live Activity | |
| F5 | Journal | UNKNOWN | `Features/Journal/*` | Backup fixed (R33) | Not rebuilt |
| F6 | Nutrition tab | UNKNOWN | `Features/Nutrition/*`, `Core/Nutrition/*` | Macros, ~390-food library, barcode (VisionKit + Open Food Facts), saved foods, AI estimate, goals Cut/Recomp/Gain/Bulk | No WHOOP equivalent screen; must be restyled in WHOOP language |
| F7 | Widgets + Live Activities | UNKNOWN on 189 | `WateenWidget/*` | App Group found from embedded profile (R24) | |
| F8 | Siri / Shortcuts | UNKNOWN | `Wateen/Intents/WateenIntents.swift` | | |
| F9 | Notifications (recovery ready, wind-down, signing expiry, alarm, stress summary) | UNKNOWN | `Services/MorningSummary.swift`, `SigningExpiry.swift` | | Off-body reminder PLANNED |
| G | **Women's health** (sex choice in onboarding, cycle tracking, symptoms, cycle-aware baselines) | Baselines logic COMPLETE; rest UNKNOWN | `Features/Cycle/*`, `Core/Cycle/CycleModel.swift` | | Not rebuilt to WHOOP Hormonal Insights |
| H1 | **Onboarding** (name, sex Male/Female, language, digits, goals, AI, WHOOP import, pairing) | UNKNOWN (crawl covers pages) | `Features/Onboarding/*` | Gender-specific features: cycle for women | Not rebuilt |
| H2 | Settings | UNKNOWN | `Features/Settings/SettingsView.swift` | One long list | WHOOP-style regroup to do |
| H3 | Language + digits | COMPLETE (render audit EN+AR) | `App/WateenApp.swift`, `Services/Fmt.swift` | | |
| H4 | Appearance (light/dark/auto) + app icon | UNKNOWN | | | |
| H5 | Apple Health sync | COMPLETE for install (device, SideStore) ; import UNKNOWN | `Services/HealthSync.swift`, `Features/Import/AppleHealthImportView.swift` | | |
| H6 | WHOOP export import | Parsing COMPLETE (unit tests); device UNKNOWN | `Core/Import/WhoopExport.swift`, `Features/Import/WhoopImportView.swift` | | |
| H7 | Backup / restore | PARTIALLY COMPLETE → fixed on branch (R33), device-unverified | `Services/Backup.swift` | manifest v1, `extra/journal.json`, `extra/labs.json` | No round-trip test |
| H8 | Demo mode | UNKNOWN on device; used by every CI audit | `Services/DemoMode.swift`, `Core/Demo/DemoData.swift` | Synthetic 3 weeks kept apart from real data | |
| H9 | Sideload expiry reminder | UNKNOWN | `Services/SigningExpiry.swift` | | |
| H10 | FakeBand | UNKNOWN recently | `Tools/FakeBand` | | |
| H11 | Android | PAUSED | `android/` | | |

## 7. Completed features (evidence-backed only)
- Benchmark mode keeps WHOOP's history intact (device, build 158).
- Live HR and live-only night recording (device, build 158 nights 1 and 3).
- Apple Health install via SideStore / patched iLoader (device).
- Language and digit switching EN / Saudi AR, 123 / ١٢٣ (CI render audit).
- Unit-tested logic: sleep/stages/score, recovery, strain/zones/energy, Hijri date, caffeine, hydration, sleep
  plan, patterns, bake-off sweep, Wateen Age/VO2, band alert rules, WHOOP export parsing, demo data
  (106 tests pass on CI).
- M1 repairs R32–R36 pass CI build, tests and crawl (device check pending).

## 8. Partially completed features
History offload (A4), band alarm in Benchmark mode (A11), instant responses / contextual analysis (B7),
page coach (B3), Lab tab contents vs 4 Dec decision (C1), feature intros (C8), Today vs WHOOP Home (F1),
backup (H7, fixed on branch only), and the WHOOP visual rebuild as a whole (section 11).

## 9. Broken features and known bugs
| ID | Problem | Where | State |
|---|---|---|---|
| O6 | Deep sleep under-counted on live-only nights (36 min vs WHOOP 2:06 night 1; 1:57 vs 2:56 night 3) | `Core/Analytics/Sleep.swift` | Open, tuning via bake-off |
| O7 | Band alarm and smart modes can't reach the band in Benchmark mode | `WhoopBLETransport.send`, `BandAlarmSync` | Open; iPhone alarm is the working path |
| O8 | Learn search keyboard stays open when tapping nav bar | `Features/Learn/LearnView.swift` | Minor |
| — | Build 189 on Mazen's phone still has the Today regressions (no Hijri, no briefing) until M1 ships | `main` | Fixed on branch only |
| — | Strain ran ~50% of WHOOP; RHR 4–5 bpm low; battery 10% vs 95% | R13–R15, R6 | Fixed in code, device-unverified |
| — | Overnight disconnect cost 2 nights (4–5 Dec) | R1 (PR 9) | Fixed in code, device-unverified |
Full list and protecting code: `docs/WATEEN_REPAIRED_ISSUES.md`.

## 10. Planned and unimplemented features
- **PLANNED (in the approved screen map):** sticky mini-ring header; My Journal week card; Sleep debt row
  and Trend metric; 8 sleep weekly-trend cards (partly in rebuild); info (i) sheets with Wateen's own text;
  Health tab hub; per-tile info modals; Healthspan restructure; Journal / Coach / My memory / Profile /
  Levels / Achievements / Streak rebuild; Device settings with Status/Advanced tabs; **charging animation**
  (from `DEVICE-charging-animation.mp4`); **off-body phone notification** (from `NOTIF-off-body.png`);
  Settings regroup; Calibration timeline rebuild; "What is Stress?" article in Wateen's own words; Lab tab
  to hold Import + Backup; intro replay "i" on every intro.
- **Needs Mazen's yes first:** Strength trainer (WHOOP-001, RSC-35..38); Hide metrics.
- **Queued idea, unanswered:** Workout button on Today's quick-log row and a Workouts row on Health.
- **Environmental Health Intelligence — REMOVED / OUT OF SCOPE.** Mazen's brief describes it (temperature,
  humidity, wind, UV, air quality, dust, daylight, linked to HR, HRV, sleep, recovery, strain, activities and
  hydration). For the record, the intended design was: an environment card plus correlations computed with
  the existing `Core/Analytics/Patterns.swift` permutation method (labelled "pattern, not proven"), needing a
  weather source (WeatherKit needs a paid developer account; Open-Meteo is free), location permission and a
  new privacy decision. **Mazen removed weather and sun on 27 Nov, deferred environmental health on 1 Dec,
  and on 5 Dec said "No dont include them i removed them."** Do not build it, do not re-ask. Only remnant:
  `Core/Sky/SunTimes.swift` + `SolarMath.swift`, used solely for the Ramadan iftar default.
- **Prayer times, circadian light advice:** removed, do not add.

## 11. WHOOP reverse-engineering progress

Two kinds of reverse engineering exist:

**a) Bluetooth protocol** — `/mnt/project-files/research/whoop5-ble-protocol.md` (sources: NOOP, OpenStrap,
whoop-rs, Atria; licences discussed). Implemented in `Core/Band/*` + `WhoopBLETransport.swift`. Known:
GATT layout, Format-1 framing with CRC, CLIENT_HELLO, live HR, history offload, alarm/haptic commands
(66/69/19/122). Unknown/risky: firmware ≥50.43 may lock history until WHOOP's app token; on 50.44.1.0
"History available" was seen once (2 Dec). Proprietary WHOOP algorithms are NOT available; Wateen computes
its own scores and compares them via the bake-off. SpO2 is not read.

**b) App UI/UX** — the reference library on the Mac plus the docs in section 5.
- Library built (stages 1–3 done): inventory, quality, frame extraction, classification, 1-fps timelines,
  measurements, per-screenshot notes (140), screen-group docs SCR-01..45, recording-only screens RSC-01..42,
  navigation map (8 Mermaid flows), interactions (60 types: 41 observed, 19 inferred), measured design system.
- Wateen side: screen map with an action per screen (`docs/WATEEN_WHOOP_SCREEN_MAP.md`), stage 1 tokens,
  six pages rebuilt in code, Home CLOSE. **No rebuilt page has a finished side-by-side yet.**
- What I personally inspected for this handoff: the library's README, master report, screenshot audit header,
  missing-screens report, recordings table, design-system head, recording-only list, and the file counts.
  I did not reopen every screenshot or replay the 19 videos for this handoff; earlier threads did the
  per-screenshot inspection (notes WHOOP-001..140 exist on the Mac).

## 12. Screenshot and video reference inventory (counted 5 Dec 2026)

| Location | What | Count (verified) |
|---|---|---|
| Mac `~/Desktop/WATEEN/Wateen records copy/` | Original WHOOP screenshots, lossless PNG 1206×2622 (402×874 pt @3x) | **140 PNG** (137 in `Screenshots/` + IMG_6301–6303 in the root). The "138" in the brief = 137 PNG + 1 MP4 in `Screenshots/`. |
| same | Screen recordings, HEVC 1206×2622 portrait | **19** (18 MP4 + 1 MOV), ≈ **20.3 min** total. REC-01 = "Night 3.MP4" (98.8 s). REC-19 is in `Screenshots/` (5 Dec, 64 s). |
| same — caveat | **Not WHOOP:** REC-01 after ~55 s and all of REC-18 show the Wateen build. | Excluded from reference |
| Mac `WHOOP-REFERENCE/` | Library: 140 per-screenshot notes + 140 measurement JSON, 46 screen docs, 179 extracted full-res frames, 9 inventory CSVs/MD, 3 navigation docs, 2 feature docs, 64 quality files (contact sheets), `scientific-content/educational-text.md` (WHOOP text verbatim, **reference only, never ship it**), scripts + venv | as listed |
| Mac `_frames/`, `claude-intro-frames/`, `claude-scratch/`, `frames.tar` | Scratch frames from earlier threads | 64 entries + 19.7 MB tar |
| `/mnt/project-files/wateen-ui/whoop-refs-5dec/` | Mazen's 5 Dec sharp screenshots: IMG_6525 (Home), IMG_6534–6538 (Recovery), IMG_6539–6556 (Sleep + info sheets + weekly trends), STRESS-* (5), HEALTH-MONITOR-top, NOTIF-off-body, SLEEP-today-top-v1, PREVIEW-stress-sheet (a Wateen preview, not WHOOP), DEVICE-charging-animation.mp4 | **33 images + 1 video** |
| `/mnt/project-files/uploads/hearth/` | Every chat upload (WHOOP and Wateen screenshots mixed, logs, zips) | 208 files: 141 PNG, 50 JPEG, 15 videos, 2 zips. **Not individually classified for this handoff.** |

Library IDs: screenshots **WHOOP-001..140** (IMG order), recordings **REC-01..19**, screen groups
**SCR-01..45**, recording-only screens **RSC-01..42**. Dec 5 screenshots are the current reference when
sources disagree (firmware, HR zones, settings promos changed between 1 and 5 Dec).

Quality: all 140 screenshots rated A; 1 exact duplicate (WHOOP-042); 11 near-duplicates. Unreadable text:
none in screenshots; a few carousel titles cut (WHOOP-043/046, 067).

**Still missing anywhere** (build from the nearest evidenced pattern and mark "not exact"):
Sleep ring pager pages 2–3; Trend view metric-picker sheet; breathing exercise in progress; an
article/podcast/video detail page; Privacy, Integrations, Language, Tutorials, About pages; Edit profile;
Customize dashboard / journal; Today's activities expanded; Home previous-day state; full light-theme Strain
Target page. (Strain detail is now covered by Night 3.MP4 0:47–0:56; Recovery top by IMG_6534; Stress
Monitor has no settings per Mazen; More tab and Humans are not needed.)

## 13. WHOOP screen inventory and navigation
Do not rebuild this list from scratch. Use:
- `docs/WATEEN_WHOOP_SCREEN_MAP.md` — every WHOOP screen (IMG / WHOOP-### / SCR / RSC) mapped to the Wateen
  screen and the action needed, in 11 sections: Home, Sleep, Recovery, Strain & activities, Stress &
  breathwork, Trend view, Health tab/Monitor/Labs/Healthspan, Journal & Coach, Profile, Band/Settings/
  Calibration, gaps.
- Mac `WHOOP-REFERENCE/navigation-flows/navigation-map.md` (solid = observed, dotted = inferred),
  `recording-timelines.md`, `recording-observations.md`, `feature-inventory/interactions.md`,
  `screen-inventory/master-screen-inventory.md`, `screen-inventory/recording-only-screens.csv`.

Top-level WHOOP navigation vs Wateen: WHOOP's tab bar (Home, Health, Humans, More) + AI button. **Wateen keeps
its own dock (Today, Nutrition, Health, Lab + Coach)** by Mazen's decision; everything inside a tab follows
WHOOP. Home rings → Sleep / Recovery / Strain detail pages; Health/Stress monitor half cards → their pages;
dashboard rows → that metric's Trend view; (i) → explainer sheets; top-left avatar → Profile; band % → Device.

## 14. Mandatory WHOOP-only design requirements

**WHOOP is the only design reference. The supplied WHOOP screenshots and recordings are the design
specification.** No Oura, Apple Health or other app styling; no "inspired by" reinterpretation.

Match, measured from the full-resolution references (`docs/WATEEN_DESIGN_SPEC.md` and Mac
`WHOOP-REFERENCE/design-system/design-system.md`):
- Colours with sampled hex: page vertical gradient ≈ #272F34 → #0F1314; cards subtle vertical gradient;
  inner buttons fill #3F4143; insight check button #373B3E; accent samples #6EE846 (recovery green),
  #83A0B8 / #7097B5 (sleep), #4090E0 / #0093E7 (strain), #BC56D1, toggles #00F19F; body text #BFC0C1 on
  explainers. Verify each against the screenshot before use.
- Type: body ~15 pt regular; section title ~21–22 pt medium; nav titles ~13 pt tracked caps (×0.9, semibold);
  ring value ~29 pt bold condensed numerals; hero ~52 pt; Trend average ~36 pt. Stand-in fonts in previews:
  Figtree + Barlow Semi Condensed (WHOOP's own fonts are not used).
- Sizes: screen 402 pt; side margin 16 pt (card width 370); text inset 16; card radius ≈12; card padding 16;
  dashboard rows 60 pt with 12 pt gaps; settings rows 362×56 with 10 pt gaps; half cards 178.7 pt;
  Home rings 88 pt / 6 pt stroke, ring centres at x = 77 / 201 / 325 pt; detail hero ring 260 / 16;
  inner buttons 40 pt high, radius ~6; insight check button 24×45 pt radius 6; tab bar pill 64 pt.
- Gradients, shadows, borders, strokes, chart gridlines, icon sizes, small labels: measure, don't flatten.
- Every control works; every card opens its real detail page; no generic shared page; no dead buttons.
- **Never bigger, bolder or more colourful than the reference.** Build 189 was ~20–25% too large and too bold.
- Light mode stays: derive it from the WHOOP look; WHOOP's dark mode is the primary reference.

**Mandatory screen-by-screen workflow (every screen, sheet and subpage):**
1. Find the WHOOP screenshot(s) and the recording segment (search library, `whoop-refs-5dec`, uploads and
   recordings **before** asking Mazen).
2. Inspect at full resolution; note every element, state and tap.
3. Document layout and visual details (sizes, colours, type) in the screen map / visual QA doc.
4. Compare with the current Wateen screen.
5. List what must be replaced.
6. Rebuild the presentation from the WHOOP reference using the shared WHOOP kit.
7. Connect real data and every interaction (no mock data on real screens).
8. Capture the Wateen screen (CI `ui-audit-english-western` simulator shots, 1206×2622).
9. Compare side by side **in English** (overlay/difference where useful); record in `docs/WATEEN_VISUAL_QA.md`
   with columns Wateen screen | WHOOP ref | Visual match | Functional match.
10. Fix discrepancies before moving on. A screen like Sleep is the full Sleep experience: landing, contributors,
    last-night detail, info sheets, weekly trends, each Trend view, not just a landing page.

Wateen keeps its own name, ring+و logo, icons, wording, Saudi Arabic and illustrations. WHOOP article text,
photos, videos and expert bios are not copied: WHOOP layout + Wateen's own summary + "Read on WHOOP" link.

## 15. Previous Wateen design decisions to discard
Do not use any of these as a template for the new interface:
- The "Atmosphere" palette and gradient direction (Oura-led, approved 27 Nov), the multi-colour category
  system (coral sleep, mint recovery, violet HRV…), the violet-blue AI gradient, Liquid Glass capsule buttons.
- Build 158 layouts and build 189's redesign (rejected 5 Dec: too large, too bold, wrong structure).
- The 2 Dec "Whoop-inspired" previews and the M2 sizes-only preview (rejected "Not even near").
- Old components: `Screen`, `Card`, `GradientRing`, `RingSummary`, `AtmosphereGlow`, `CategoryGradient`,
  `PrimaryButtonStyle` / `SecondaryButtonStyle` glass capsules — retire once nothing uses them.
- The earlier memory rule "Wateen must stay original, don't copy WHOOP's dark/uppercase look" is superseded.
Reuse an existing component only if it genuinely matches the WHOOP reference.

## 16. Functionality that must be preserved
Discard outdated visuals, never working functionality. Keep, untouched unless Mazen approves:
- All calculations in `Core/Analytics`, `Core/Bakeoff`, `Core/Healthspan`, `Core/Intake`, `Core/Sleep`,
  `Core/Calendar`, `Core/Ramadan`, and their 106 tests.
- The Bluetooth layer and all band repairs (R1–R9), Benchmark mode, history protection, connection log,
  battery fix, FakeBand handling.
- Data stores and backup format v1 (install-over rule), Apple Health sync, WHOOP and Apple Health imports.
- AI providers, Keychain keys, Coach context, timeout, memory, page coach, Claude connector.
- Alarm paths (band commands incl. always-send stop 122, iPhone AlarmKit alarm, three-breath check).
- Nutrition (all add-food paths), caffeine/water models, Ramadan, Hijri, cycle, journal, labs, widgets,
  Live Activities, Siri, notifications, demo mode, Arabic/digits rules (R28), و never mirrors (R29).
- Wateen-only features stay on their pages as WHOOP-style cards below WHOOP's sections.
Every change re-runs `docs/WATEEN_REGRESSION_CHECKLIST.md` sections that apply.

## 17. Technical environment and limitations

| Where | Facts | Can | Cannot |
|---|---|---|---|
| Claude cloud container | Linux, fresh clone; `gh api` REST only | Read/edit code, git, docs, dispatch CI | **No Swift toolchain, no Xcode, no simulator**; nothing compiles here |
| GitHub Actions `build.yml` (macos-latest) | The only builder | Core tests, unsigned IPA, release `latest` (on push to `main`), on-demand screen audit + tap crawl | No band, no real Health, no AI key; max ~5 macOS jobs; a new dispatch cancels a running one |
| Mazen's Mac | MacBook Pro mid-2017 Intel, macOS Sequoia 15.8.2 via OpenCore Legacy Patcher | Holds references; Python venv + ffmpeg in the library; FakeBand; patched iloader-health (backup sideload) | **No compatible Xcode, no simulator, no iPhone Mirroring.** Overheats. **Crashes if the iPhone is plugged in while a VPN is on the phone.** Often asleep. |
| Mazen's iPhone | iOS 27.2.1, Wi-Fi only, WHOOP app installed | The only real device; installs via **SideStore** (LocalDevVPN on), keeps Apple Health | No remote control from Claude; every device check needs Mazen |
| Signing | Free Apple ID: 7-day expiry, renewed by SideStore | | |

Physically tested so far: build 158 band nights 1 & 3, Benchmark mode, Apple Health install, firmware history
check, battery bug. **Not** device-tested: everything since build 189, PR 9 reconnect, band alarm buzz on 189,
phone alarm + breath check, band alerts, widgets on 189, backup restore, AI food photos.

## 18. Build and execution instructions
```
git clone https://github.com/kassemiero1/wateen && cd wateen
git fetch origin claude/project-thread-5iaeg8 && git checkout claude/project-thread-5iaeg8
git log --oneline -10            # check for commits newer than db395f3
```
- Build: push a `claude/…` branch / PR → `build.yml` runs core tests + IPA. Locally on a Mac with
  Xcode: `brew install xcodegen && xcodegen generate`, then `swift test` in `Packages/WateenCore`.
- Full screen audit + tap crawl (EN + AR):
  `gh api -X POST repos/kassemiero1/wateen/actions/workflows/build.yml/dispatches -f ref=<branch> -f 'inputs[jobs]=audit,crawl'`
  Results land on `ui-audit`, `ui-audit-english-western` and `ui-crawl-<lang>-<shard>` branches.
  Known false positives: iOS system/keyboard texts (filtered). Project note `wateen-ci-audit` has details.
- **Never push to `main` without Mazen's explicit go** — it publishes release `latest`.
- Install on iPhone: download the IPA from `releases/tag/latest`, SideStore → +, LocalDevVPN on, install over
  the existing app (same bundle id). Backup: patched iloader-health on the Mac (stock iLoader drops Health).

## 19. Important source files and what they do
| File | Role |
|---|---|
| `Wateen/App/WateenApp.swift` | Entry; BLE central at launch; RootView with 4 tab stacks + Dock + Coach sheet; onboarding and breath-check covers; `tabVisible`; language/digits |
| `Wateen/Bluetooth/WhoopBLETransport.swift` | CoreBluetooth, `BandHub`, Benchmark, reconnect/watchdog, live HR, history `tick()`, battery, `send` |
| `Wateen/Bluetooth/BandStore.swift` / `BandInsights.swift` | Band files on disk / all scores for the UI (`refresh()`, calibration countdown) |
| `Wateen/Bluetooth/BakeoffStore.swift`, `ResponseCenter.swift`, `UnlockWindow.swift` | Bake-off state, instant responses, history-unlock window |
| `Packages/WateenCore/Sources/WateenCore/Analytics/*` | Sleep, recovery, strain, stress, HRV, zones, energy, workouts, patterns |
| `…/Band/*` | WHOOP frames/packets, alarm + haptic commands, alerts, offload, codec, replay |
| `Wateen/Features/Today/TodayView.swift` | Home (WHOOP order, rings, insight, monitors, My Day, dashboard, restored M1 cards, `dateLine`) |
| `Wateen/Features/Home/HomeKit.swift`, `DetailKit.swift` | The WHOOP component kit to build on |
| `Wateen/Features/Health/HealthViews.swift` | `HealthRoute`, Health hub, `SleepView`, `StrainView` |
| `Wateen/Features/Health/RecoveryView.swift`, `Stress/StressView.swift`, `Vitals/VitalsView.swift`, `Trends/TrendsView.swift` | Rebuilt detail pages |
| `Wateen/Features/Health/SleepPlannerView.swift`, `Alarm/*` | Sleep planner, band + phone alarm, breath check |
| `Wateen/Features/Coach/*` | Coach chat, context, memory, page coach |
| `Wateen/Features/Nutrition/*` | Nutrition tab, add food, caffeine/water |
| `Wateen/Features/Lab/*` | Lab tab, patterns, scoreboard, comparison |
| `Wateen/Services/Backup.swift` | Backup zip v1 incl. `extra/` |
| `Wateen/Services/HealthSync.swift` | Apple Health read/write, signing-blocked fallback |
| `Wateen/DesignSystem/ColorTokens.swift` | Tokens (stage 1 values) |
| `project.yml`, `.github/workflows/build.yml` | Targets/permissions; CI |

## 20. Outstanding tasks and priorities
1. **P0** Check for newer commits from the rebuild thread; read the result of audit run 47570179265; re-dispatch
   the audit on the current head.
2. **P0** English side-by-sides for Home, Recovery, Sleep, Strain, Stress Monitor, Trend view, Health Monitor;
   fix differences; update `docs/WATEEN_VISUAL_QA.md`.
3. **P1** Continue the approved 9-stage plan: Health tab hub, Healthspan, Labs; Journal, Coach, My memory,
   Profile, Levels, Achievements, Streak; Device settings (charging animation, off-body notification),
   Settings regroup, Calibration timeline; info sheets and article pages (own text + "Read on WHOOP").
4. **P1** Restyle Wateen-only screens in WHOOP language: Nutrition, Lab, Sleep planner, Ramadan, Cycle,
   onboarding/pairing, intros.
5. **P1** Device verification with Mazen (M6) before 1 Jan 2027: PR 9 reconnect, battery, alarm + stop, breath
   check, alerts, backup round-trip, widgets; nightly WHOOP vs Wateen log; WHOOP data export.
6. **P2** O6 deep-sleep tuning via bake-off; O7 alarm in Benchmark mode (needs a decision).
7. **P2** Retire the old Atmosphere kit once no screen uses it.
8. Ask Mazen only for: Strength trainer, Hide metrics, merging to `main`, any calculation/data/privacy change.

## 21. Known risks and unresolved questions
- **Merge risk:** the branch carries M1 + stage 1 + six rebuilt pages unmerged. Mazen's phone still runs 189.
  Merging to `main` ships a release — only on his go.
- **Concurrent work:** another thread was handed the page rebuild on the same branch; coordinate (fetch first,
  never force-push).
- **Membership deadline 2027-01-01:** ground truth (WHOOP export, nightly screenshots) must be captured before.
- **Firmware:** auto-updates may change the protocol (battery scale changed once); history lock behaviour on
  50.44.1.0 not fully confirmed.
- **Copyright in a public repo:** WHOOP pairing clips (Mazen accepted) and intro crops from WHOOP recordings are
  public. Mazen answered Q3 "use WHOOP's images", while the 5 Dec article rule says own images. Resolve with
  him before shipping WHOOP imagery in rebuilt intros. `scientific-content/educational-text.md` is verbatim WHOOP
  text: never paste it into the app.
- **Accuracy:** Wateen metrics are estimates from its own algorithms; deep sleep, strain and RHR differed from
  WHOOP. Keep measured / estimate / pattern labels; never fabricate data.
- **Two UI kits** until the rebuild finishes; shared-component edits touch many screens.
- **No app-level unit tests** for views, backup round-trip or BLE transport.
- Unclassified uploads (208 files) may hold more WHOOP screens; search them before declaring a screen missing.

## 22. Exact instructions for the next Claude session
1. Read this file, then `docs/WATEEN_HANDOVER.md`, `docs/WATEEN_WHOOP_SCREEN_MAP.md`,
   `docs/WATEEN_DESIGN_SPEC.md`, `docs/WATEEN_VISUAL_QA.md`, `docs/WATEEN_REPAIRED_ISSUES.md`,
   `docs/WATEEN_MASTER_FEATURE_REGISTER.md`, and the Mac library `README.md` + `design-system/design-system.md`.
2. `git fetch` and compare the branch head with `db395f3`; note anything newer.
3. Verify a sample of this file's claims against the code (paths in section 19) and say what differs.
4. Report your understanding and proposed first steps to Mazen **before changing code.**
5. Then work screen by screen with the section 14 workflow, on `claude/…` branches, CI for every build,
   English side-by-sides, docs updated as you go. Never push to `main` without his go.
6. Don't re-ask decisions recorded in section 5. Don't ask for a screen without searching every source first.
7. Reply to Mazen in plain text, short, conversational; he is detail-focused and wants evidence for every claim.

## 23. Continuation roadmap

| Phase | Task | Priority | Depends on | Relevant files | Current status | Expected outcome | Verified by |
|---|---|---|---|---|---|---|---|
| 1 Understanding | Read handoff + docs; fetch branch; check new commits | P0 | — | `docs/*` | Not started | Correct picture of the branch | Written summary to Mazen |
| 1 | Verify feature statuses on a sample of code paths | P0 | above | section 19 files | Not started | Discrepancies listed | Notes in this file |
| 1 | Read CI audit 47570179265 and re-dispatch on head | P0 | — | `build.yml` | Running at handoff | Fresh EN + AR shots | CI run green, 0 findings |
| 2 References | Re-open library notes + `whoop-refs-5dec` for the next screens | P0 | Mac awake | Mac `WHOOP-REFERENCE/` | Library complete; rebuild uses it | Reference list per screen | Screen map rows filled |
| 2 | Search uploads/recordings for the "missing" screens | P1 | — | `uploads/hearth/`, recordings | Not done | Fewer "not exact" screens | Updated section 12 list |
| 3 Design system | Finish WHOOP kit (sheet header, sticky ring header, chart kit, list rows, empty/loading/error states, light-mode values) | P0 | Phase 2 | `HomeKit.swift`, `DetailKit.swift`, `ColorTokens.swift`, `docs/WATEEN_DESIGN_SPEC.md` | Stage 1 done | One kit used by every screen | Spec values match measurements; CI build |
| 4 Screens | Side-by-side + fix: Home, Recovery, Sleep, Strain, Stress, Trend view, Health Monitor | P0 | Phase 3, CI shots | those views | Rebuilt, not compared | MATCH rows in visual QA | English side-by-sides |
| 4 | Health hub, Healthspan, Labs | P1 | above | `HealthViews.swift`, `Healthspan/*`, `Labs/*` | Not started | WHOOP structure | Side-by-side + crawl |
| 4 | Journal, Coach, My memory, Profile, Levels, Achievements, Streak | P1 | above | `Journal/*`, `Coach/*`, `Profile/*` | Not started | WHOOP structure, all taps | Side-by-side + crawl |
| 4 | Device settings (+ charging animation, off-body notification), Settings regroup, Calibration | P1 | above | `BandView.swift`, `SettingsView.swift`, `CalibrationView.swift`, `BandAlerts/*` | Not started | WHOOP structure; all band actions kept | Side-by-side + crawl + BAND checks |
| 4 | Wateen-only screens in WHOOP language: Nutrition, Lab, Sleep planner, Ramadan, Cycle, onboarding/pairing, intros, articles | P1 | above | respective folders | Not started | Consistent WHOOP look | Side-by-side with nearest WHOOP pattern |
| 5 Function | Wire every tap to its real destination; no dead buttons; real data only | P0 | Phase 4 per screen | all | Partly | Crawl 0 dead controls | `ButtonCrawlTests` EN + AR |
| 5 | O7 alarm in Benchmark mode, O6 deep sleep (after Mazen's OK) | P2 | Mazen | `BandAlarm.swift`, `Sleep.swift` | Open | Decided fix | Device night |
| 6 QA | Per-screen side-by-side, overlay, difference list | P0 | Phase 4 | `docs/WATEEN_VISUAL_QA.md` | Round 2 | Every screen MATCH or listed diffs | QA doc |
| 7 Regression | Full regression checklist, CI audit + crawl, device pass with Mazen, install-over test, then release on his go | P0 | all | `docs/WATEEN_REGRESSION_CHECKLIST.md`, `FINAL_QA_REPORT.md`, `WATEEN_RELEASE_READINESS.md` | Not started | Safe release | Checklist + device results before 2027-01-01 |

---
*Facts vs assumptions:* counts in section 12 were taken from the Mac and the shared folder on 5 Dec. Feature
statuses come from code tracing, CI results and the device log; "UNKNOWN" means no evidence on the current
build. Previous Claude conversations were not read directly; history comes from git, docs, project notes and
the shared folder.
