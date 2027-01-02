# Wateen: master handover

Written 22 Dec 2026, at the end of a long series of Claude Code cloud sessions, for the next
session. It is the primary document. Read it whole, then the other three files in this folder:

| File | What it is |
|---|---|
| `MASTER_HANDOVER.md` (this) | What Wateen is, where everything is, history, architecture, state, decisions, rules |
| `WORKFLOW_AND_ENGINEERING_STANDARDS.md` | How work should be done from now on (stages, checks, standards) |
| `PROJECT_AUDIT.md` | Problems found by inspecting the code on 22 Dec 2026, with severity, fix and how to verify |
| `NEXT_SESSION_PROMPT.md` | The prompt Mazen pastes into the new chat |

**Algorithm research:** start with `docs/research/parity/WATEEN_COMPLETE_RESEARCH_HANDOFF.md` (2 Jan 2027).

Older docs that stay valid: `docs/ALGORITHM_CHANGES.md` (every calculation change with its
evidence), `docs/WATEEN_REPAIRED_ISSUES.md` (past repairs that must not come back),
`docs/WATEEN_WHOOP_SCREEN_MAP.md` (which Wateen screen copies which WHOOP screen),
`docs/arabic-style.md` (Arabic writing rules), `docs/research/How WHOOP formulas work.md`.
`docs/HANDOVER.md` is the shorter first version of this file; where they differ, this file wins.

**How sure each statement is.** Marks used below and in the audit:
- **[code]** checked by reading the code on 22 Dec 2026.
- **[CI]** checked by a GitHub Actions run.
- **[data]** measured on Mazen's real band data against his WHOOP export (1-20 Dec 2026).
- **[device]** seen on Mazen's iPhone (by him, in screenshots).
- **[said]** Mazen said it; not otherwise checked.
- **[unverified]** believed but not checked. Treat as a lead, not a fact.

---

## 1. The owner and how to talk to him

- Owner: **Mazen** (GitHub account `kassemiero1`). He is the only user. Saudi, uses the app in
  English and Arabic, prays at the mosque several times a day (this matters for activity detection).
- **He is not a programmer.** Short, plain replies; no jargon where a plain word works; numbers in
  small tables. Any question needing his approval goes **last, in its own short paragraph**, naming
  exactly what would be done.
- He sends side-by-side screenshots of the WHOOP app and Wateen and judges by them. "Thats soooo
  bad" means the numbers are visibly off from WHOOP's.
- He wears a WHOOP 5.0 band and keeps a WHOOP membership, so WHOOP's numbers exist for every day.

## 2. Product: what Wateen is and must stay

**Wateen (وتين)** is a personal iPhone app that reads the WHOOP 5.0 band directly over Bluetooth
and computes everything on the phone: sleep, recovery, strain, stress, vitals, calories, Healthspan
("Wateen Age"), plus Wateen-only features.

**Current direction (latest, binding):**
- **WHOOP is the one and only design and product reference.** "Make everything like whoop."
  Layout, typography, spacing, colours, gradients, buttons, cards and small interactions should
  match WHOOP's app as measured from Mazen's screenshots and recordings.
- **Numbers as close as possible to WHOOP's** on his data. "I need you to be accurate... Don't
  compromise, I want the best quality."
- The earlier mixed direction (WHOOP + Oura + Apple Health styling) is **superseded**. Do not
  bring back Oura- or Apple-Health-style design. Apple Health remains only as a data integration
  (reads weight/height/steps, writes water/caffeine/meals, imports export.zip).
- Premium, intelligent health product feel. No mock data in real screens (demo mode is separate).

**Wateen-only features to keep (styled in WHOOP's visual language):**
Nutrition (meals, macros, Saudi dishes, barcode, AI photo estimates, water, caffeine-in-body
curve), Lab (trends, pattern tests, N-of-1 experiments, method scoreboard), Coach (AI chat on own
data with own API key), Arabic UI, Ramadan mode and Hijri dates, prayer-aware features, backups,
Siri/Shortcuts, widgets/Live Activities, Claude connector.

**Ideas status:**

| Idea | Status |
|---|---|
| WHOOP-style UI everywhere | Current. Most screens done (see section 7) |
| AI Coach | Built (Coach tab button, per-page Coach, chat history on phone) |
| Food and caffeine tracking | Built (Nutrition) |
| Sleep planning | Built (Sleep Planner, sleep need, bedtime reminder) |
| Ramadan mode | Built (19 files reference it) [code] |
| Weather | **Removed on Mazen's decision. Stays removed.** No weather code remains [code] |
| "Environmental Health Intelligence" | **No code and no record in the last sessions' notes.** Mazen listed it as discussed; ask him what he wants before assuming anything |
| Oura / Apple-Health-style hybrid design | Superseded by WHOOP-only |
| WHOOP's muscular load in Strain | **Rejected**: logged lifting must never change Strain |

## 3. Where everything lives (paths checked 22 Dec 2026)

### 3.1 Code: GitHub (the source of truth)

| What | Path | Checked |
|---|---|---|
| Repository | `github.com/kassemiero1/wateen` (**public**; checked 2 Jan 2027) | [code] |
| Released branch | `main`. Every push builds release **"Latest build (#N)"**, tag `latest`, a prerelease. Last: **#378** (22 Dec, same app as #377 plus docs) | [CI] |
| Work branch of the last sessions | `claude/brave-gauss-2pllkh` (equal to `main` after the handover) | [code] |
| In a cloud session the repo is cloned to | `/home/user/WATEEN` (temporary, per session) | [code] |

Inside the repository:

| Part | Path |
|---|---|
| Xcode project spec (XcodeGen; `.xcodeproj` is generated, never committed) | `project.yml` |
| iOS app source | `Wateen/` (`App/`, `Bluetooth/`, `DesignSystem/`, `Features/<Screen>/`, `Intents/`, `Resources/`, `Services/`) |
| App settings, permissions text, background modes | `project.yml` (`targets.Wateen.info.properties`), generated `Wateen/Info.plist` |
| Entitlements (HealthKit, App Group `group.com.wateen.app`) | `Wateen/Wateen.entitlements`, `project.yml` |
| Pure logic package (algorithms, band protocol, imports) | `Packages/WateenCore/` (`Package.swift`, `Sources/WateenCore/{Analytics,Band,Bakeoff,Import,Intake,Nutrition,Cycle,Calendar,AI}`) |
| Core unit tests (141 tests) | `Packages/WateenCore/Tests/WateenCoreTests/` |
| UI tests (screen audits, tap crawl, responsiveness, profile) | `WateenUITests/` |
| Widgets and Live Activities | `WateenWidget/` |
| Code shared by app and widget | `Shared/` |
| English + Arabic strings (3,362 entries, all translated) | `Wateen/Resources/Localizable.xcstrings` |
| Fonts (Figtree, Barlow, El Messiri) | `Wateen/Resources/` |
| CI | `.github/workflows/build.yml` (iOS), `.github/workflows/android.yml` |
| Mac test band | `Tools/FakeBand/` |
| Python analysis harness (copies of the algorithms) | `Tools/analysis/` (see its README) |
| Claude connector (Cloudflare Worker) | `connector/` |
| Old side-by-side comparison images | `compare/` |
| Android app (current; see `docs/android/REPORT.md`) | `wateen-android/` |
| Old Android port (paused, kept until Mazen agrees to remove it) | `android/` |
| Docs | `docs/`, this folder `docs/handover/`, `CLAUDE.md` (auto-loaded by Claude Code) |

### 3.2 Mazen's Mac (reference material; NOT the code)

Mac name: `Mazens-MacBook-Pro-5`, user `kassem`. Reachable from a cloud chat only when he connects
it (Claude app, Remote Control, folder `WATEEN`). Checked 22 Dec 2026 [code: listed over Remote Control].

| What | Absolute path | Size |
|---|---|---|
| Reference folder (**not a git checkout of the code**) | `/Users/kassem/Desktop/WATEEN` | 3.3 GB |
| WHOOP reference library: 140 screenshots, 19 recordings analysed, 87 screens, measured design system, per-screen docs, navigation maps | `/Users/kassem/Desktop/WATEEN/WHOOP-REFERENCE` (start with `README.md`, `master-report.md`, `design-system/design-system.md`, `138-SCREENSHOT-AUDIT.md`, `best-screenshots/` 46 files, `screen-documentation/`) | 165 MB |
| Recording analysis (per-second OCR timelines REC-20..24, contact sheets, frames) | `/Users/kassem/Desktop/WATEEN/research/evidence` (`reports/`) | 367 MB with the rest of `research/` |
| Tooling notes (how the reference library was built) | `/Users/kassem/Desktop/WATEEN/research/toolkit` | |
| Copy of the WHOOP screenshots/recordings (originals of the library) | `/Users/kassem/Desktop/WATEEN/Wateen records copy` | 1.8 GB |
| Frame/OCR/video tools | `/Users/kassem/Desktop/WATEEN/tools` | 370 MB |
| Two WHOOP recordings of 14 Dec, one of 15 Dec | `/Users/kassem/Desktop/WATEEN/ScreenRecording_12-14-2026 11-31-53_1.MP4`, `...11-34-58_1.MP4`, `ms/ScreenRecording_12-15-2026 21-14-24_1.MP4` | ~450 MB |
| Claude Code setup used on the Mac (agents, commands, skills: ui-evidence-analyst, analyze-recording, compare-screens, ocr-screens, whoop-evidence-toolkit, replica-*) | `/Users/kassem/Desktop/WATEEN/.claude` | |
| **Mazen's health data**: a Wateen backup | `/Users/kassem/Desktop/WATEEN/Wateen-backup-2026-12-15.zip` | 12 MB |
| Unrelated project (Thekr TV app), not Wateen | `/Users/kassem/Desktop/WATEEN/thekr-tv`, `thekr-install`, `thekr tv` | |
| Newer WHOOP recordings ("the cloud drive" = iCloud Drive, not Google Drive). 34 items incl. **health data** `Wateen-backup-2026-12-12.zip` and `wateen-scores.csv` | `/Users/kassem/Library/Mobile Documents/com~apple~CloudDocs/Wateen records` | 3.3 GB |
| A folder containing a `project.yml` (probably an old local checkout, maybe of "noop"). **Not inspected**: access outside the connected folder was refused | `/Users/kassem/Developer/wateen/noop` | [unverified] |

### 3.3 Mazen's health data

Wateen backups (`Wateen-backup-*.zip`) and WHOOP exports (`my_whoop_data*.zip` / CSVs) are his
personal health data. **They never go into the repo, CI, artifacts, or any outside service.**
For analysis he uploads them into the chat; they live only in the session's temporary scratchpad
and vanish with it. A backup has: `manifest.json`, `intake.json`, `foods.json`, `settings.plist`,
`extra/` (journal, labs, coach chats), `band/` (`records-YYYYMMDD.bin` raw decoded band records per
day, `nights.json`, `days.json`, `connection-log.txt`, `healthspan-zones.json`; `raw-*.bin` frame logs
only if "Include raw frame logs" is on, not needed). The WHOOP export has
`physiological_cycles.csv`, `sleeps.csv`, `workouts.csv`, `journal_entries.csv`.

## 4. Development environment

- **No Mac builds.** Mazen's rule: build and test only through **GitHub Actions** (macOS runners).
  The cloud container is Linux: Swift for iOS cannot be built there. `swift test` for WateenCore
  runs in CI ("Core tests" job). His Mac (Intel, 4 cores, 8 GB) has Xcode CLI tools but is not
  used for builds.
- **Install path:** he downloads the unsigned IPA from the GitHub release and signs it with
  **iLoader** on the Mac with a free Apple ID (7-day installs). Variants: `-unsigned.ipa`,
  `-nohealth` (without HealthKit, for free signing), `-nohealth-nowidget`. Data survives updates;
  bundle id **`com.wateen.app`** must never change.
  Since 31 Dec 2026 he installs through **SideStore** on the iPhone; if its sign-in or pairing file
  breaks, see `SIDESTORE_SIGN_IN.md` in this folder.
- **CI** (`build.yml`): on push to `main` (build + release), on pull requests, and on
  `workflow_dispatch` with inputs `jobs` (`audit`, `crawl`, `responsive`, `profile`),
  `audit_variants` (e.g. `arabic-western,english-western`), `audit_only` (screen names). Screen
  audits render every screen in a simulator and push screenshots to `ui-audit*` branches.
  Commands are in `WORKFLOW_AND_ENGINEERING_STANDARDS.md`.
- **GitHub from a cloud chat:** only `gh api` (REST) works; `gh pr`, GraphQL don't.
- **Python harness:** `Tools/analysis/` reproduces the algorithms in Python to test changes on his
  data before touching Swift. Rough, many overlapping scripts, hard-coded folder names.

## 5. Architecture

**Dependencies:** none outside Apple's SDKs [code: `Package.swift`, `project.yml`]. WateenCore is
pure Foundation (iOS 17 / macOS 14), so it is testable with `swift test`. App: SwiftUI, iOS 17+,
Swift 5 language mode, portrait iPhone only. Frameworks: CoreBluetooth, SwiftData (2 models:
`IntakeEntry`, `SavedFood`), HealthKit, AlarmKit, ActivityKit, App Intents, WidgetKit, AVFoundation
(camera, mic), Speech, CoreLocation. Outside services: Open Food Facts (barcodes), the user's own AI
provider (Claude/ChatGPT/Gemini/OpenAI-compatible, key in Keychain), optional Cloudflare connector.

**Data flow:**
1. `Wateen/Bluetooth/WhoopBLETransport.swift` (821 lines): CoreBluetooth central, created at app
   launch for background state restoration (`CBCentralManagerOptionRestoreIdentifierKey`), WHOOP
   frame protocol, history offload (chunk saved before it is acknowledged), reconnect/watchdog,
   `connection-log.txt`, Benchmark mode (listen-only so WHOOP's own app keeps its history).
   Background mode: `bluetooth-central` only (no BGTaskScheduler).
2. `Wateen/Bluetooth/BandStore.swift`: files in Application Support `band/`: per-day binary records,
   `nights.json`, `days.json`, imported WHOOP/Apple data, one-time migrations
   (`migrateBreathing`, `migrateBreathingSteady`, `migrateRestingHR`, keyed in UserDefaults).
3. `Packages/WateenCore/Sources/WateenCore/Analytics/`: 30-s `Epoch`s, `SleepAnalyzer`
   (detection, stages, HRV, resting HR, breathing), `SleepScore.swift` (`NapDetector`, need/debt),
   `Recovery.swift`, `WhoopTuning.swift` (recovery S-curve, sleep score S-curve, per-user fit to
   imported WHOOP numbers), `Workouts.swift` (`WorkoutDetector`), strain, calories, stress,
   Healthspan. `Bakeoff/` keeps several method versions per metric for the Lab scoreboard.
4. `Wateen/Bluetooth/BandInsights.swift`, `NightNeed.swift`, `DayHistory.swift`,
   `WhoopTuningStore.swift` (`method = 7`: bump to retune all phones and rework saved days).
5. Views in `Wateen/Features/*` read the shared singletons (`BandHub.ble`, `BandInsights.shared`,
   `BandStore.shared`, ...; 17 files declare `static let shared`) as `ObservableObject`s.
6. Settings in `UserDefaults` (`SettingsKey`), App Group for the widget, API keys in Keychain
   (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`), journal/labs/chats as JSON files with
   complete file protection.

**Design system:** `Wateen/DesignSystem/` (`Typography.swift`: Figtree for text, Barlow for
numbers as WHOOP's DIN stand-in, system font in Arabic; WHOOP pieces like `WhoopSettingsKit.swift`).
Measured WHOOP facts: side margin 16 pt, card radius ≈12 pt, dashboard rows 60 pt + 12 pt gaps,
settings rows 362×56 pt + 10 pt gaps, body ≈15 pt, nav titles ≈13 pt tracked caps, section titles
≈21 pt (from `WHOOP-REFERENCE/design-system/design-system.md` on the Mac).

## 6. History (from git: 327 commits, 28 Nov - 21 Dec 2026)

| Dates | What happened |
|---|---|
| 28-29 Nov | First build: WHOOP export reader, imports, Nutrition, Lab, Coach, Arabic, widgets; Android port started (PR #5/#6); WHOOP membership countdown removed |
| 1-5 Dec | Real band nights: connection drops fixed (R1-R6 in `WATEEN_REPAIRED_ISSUES.md`), Benchmark mode. WHOOP reference library built on the Mac (5 Dec). Decision to rebuild the UI to WHOOP's |
| 5-6 Dec | Home rebuilt to WHOOP's measured sizes; CI screen audits; approvals for WHOOP-only features |
| 13-15 Dec | Stress every minute, press-and-slide charts, Daily Outlook, Profile/Settings/Levels/Achievements from recordings, lag fixes and CI profiling |
| 14 Dec | First "closer to WHOOP" algorithm round (sleep %, strain, breathing scale, skin temp range) |
| 19-21 Dec | Accuracy work on 1-20 Dec data: stage split (#370), recovery S-curve, need/debt, naps, Health Monitor "very elevated" (#375), steadier breathing + sleep score S-curve (#377) |
| 22 Dec | Handover docs (#378) |

## 7. State on 22 Dec 2026

**Newest accuracy, before and after, with everything tried: `docs/research/parity/REPORT_31_DEC_2026.md`.** Older table:

**Accuracy vs WHOOP, average distance per day, 2-20 Dec [data]:**

| Metric | Now | Note |
|---|---|---|
| Sleep start / end | 6 / 5.5 min | |
| Time asleep | ~10 min | |
| Deep / REM / light | 16 / 7.5 / 15 min | WHOOP-style split |
| HRV / resting HR | 1.2 ms / 0.6 bpm | near the limit |
| Breathing | 0.13 /min night to night | #377 method |
| Sleep need | ~39 min | mostly nap detection |
| Sleep score | ~4 points (1.2 with WHOOP's own inputs) | #377 |
| Recovery | ~5.3 points | floor with WHOOP's inputs is ~4.9: the rest is WHOOP's unknown formula |
| Day strain / activity strain | 0.6 / 0.3 | |
| Calories | ~4 % | |

**But on 21 Dec (app #375, before #377) [device]:** WHOOP sleep 76 / recovery 77 / strain 11.4 /
Health Monitor all in range; Wateen 57 / 49 / 12.3 / "High skin temperature", a fake 21-min
activity (mosque walk and prayer) and a "nap" while he lay awake. Averages hide bad days like this.
**Mazen had not installed #377** at that point.

**Built and working (to the level checked):** band pairing/offload/reconnect [device], sleep,
recovery, strain, stress, vitals, Health Monitor, Healthspan, calories, activities, Nutrition,
Lab, Coach, Arabic (all strings translated, 0 stale) [code], backups with restore, widgets, alarm
(band buzz + AlarmKit), imports, Siri, demo mode, Claude connector. UI screen audits pass in CI in
Arabic and English for the audited screens [CI].

**Later on 22 Dec, on `claude/affectionate-volta-6ppec5`, not published:** 21 Dec traced and fixed (sleep
57 -> 77, recovery about 50 -> 65). Average distance over 16 nights: need 60 -> 36 min, sleep 5.9 -> 4.5,
recovery 6.6 -> 5.4; nearly all of it is that one day. (Other days and rows than the table above, so
don't compare the two.) See `docs/ALGORITHM_CHANGES.md`.

**Partial / not verified:** background reliability across a whole night (the 15 Dec gap fits hundreds
of iOS restarts in the connection log, rare since); band "Max" vibration strength; nap vs quiet rest; activity detection around prayer;
Android (stage 1 only, paused).

## 8. Decisions and why (keep unless Mazen changes them)

- **Strain is heart-rate only.** Logged lifting never changes it (his decision; WHOOP adds muscular load).
- **Calculation changes are tested on his data against WHOOP, held out, before Swift.** Things tried
  and rejected because they were worse on held-out days are listed in `docs/ALGORITHM_CHANGES.md`
  (e.g. recovery reweighting, 7-vs-30-night HRV, one-sided breathing penalty). Don't retry them
  without new data.
- **Recovery** uses an S-curve over HRV/RHR/sleep/breathing with a per-user fit to imported WHOOP
  days (`WhoopTuning`). **Sleep score** uses the S-curve from github.com/majcheradam/whoop-formulas
  (MIT): `71/(1+e^(-8.35(share-0.449))) + 0.19*consistency + 0.37*efficiency - 33.8`.
- **Breathing** = median over 5-min asleep windows of a peak count on the detrended beat series,
  minus 0.5 to sit on WHOOP's scale.
- **Benchmark mode** on by default: Wateen must not consume the band's history that WHOOP's app needs.
- **Bundle id `com.wateen.app`**, App Group `group.com.wateen.app`: fixed forever (data lives under them).
- **Dock:** Today, Nutrition, Health, Lab + Coach button. Light mode stays. Weather stays removed.
- **Onboarding and pairing stay as they are** ("Wateen old setup is good, leave it").
- Arabic: simple modern فصحى since 24 Dec 2026 (it was Saudi dialect before), Western digits by default, wordmark "وتين", the ring+و logo never mirrors.
- Approved 6 Dec: non-activity stress excluding logged activities, VO2 max history, "My memory"
  tabs, Coach chat history on the phone, WHOOP's Strain Target screen with on/off and own goal.
- Settings Privacy/Language/Tutorials/About: designed in WHOOP's settings-list style (no recording).
- WHOOP has no in-app podcast player: a podcast card opens the article.
- PR #3 "keep separate, do not merge". Don't merge PRs he didn't ask for (open: #1, #3, #12).

## 9. Constraints (never break)

1. Never push to `main` without Mazen's explicit go for that change.
2. Never break or wipe stored data; migrations are one-time, keyed, and keep the old data.
3. Ask before: calculation changes going to his phone, storage/migration changes, privacy/security,
   anything costing money, destructive actions, major architecture changes.
4. Health data stays out of repo/CI/outside services.
5. No model names in commits, code or docs. Commits on Claude branches only, published by fast-forward.

## 10. Next priorities

In order (details in `PROJECT_AUDIT.md`):
1. Publish the 21 Dec fixes, once CI is green and Mazen says yes.
2. Data safety: built on the same branch, Mazen approved the work on 22 Dec (audit A1, A8, A24-A27).
   Rule from now on: the person's data is read and saved through `SafeFile`/`SafeDefaults`, never
   `try? decode ?? []` followed by a save (nights and days: `SavedList`). Left: screens that read the archive.
3. Finish the scorecard (what's missing: audit fix log, A12) and run it on new nights, which are the
   first true held-out test of the 21 Dec fixes.
4. Sleep need: the largest error left, over two hours on the worst night.
5. Band "Max" vibration after Mazen tests patterns. Missed-night background investigation.
6. Maintainability: move health rules out of views into WateenCore with tests; split the largest views.

## 11. Instructions for the incoming model

- Verify before you trust: this file is a snapshot. Check the code, `git log`, CI and releases.
- Read `PROJECT_AUDIT.md` and re-check each finding before fixing it; add what it missed.
- Follow `WORKFLOW_AND_ENGINEERING_STANDARDS.md`; improve it if you find a better way, and say why.
- Propose a prioritised plan and wait for Mazen's yes before big or risky changes.
- Keep Claude Code memory notes for durable rules only; the repo docs hold the details.

## Added 23 Dec 2026 (working branch, not on `main` until Mazen says so)

- **Introductions** (`Features/Intro`): every card's picture is drawn live by the app (`IntroScenes.swift`, one
  function per card, through `IntroPen.swift`); no photos. Laid out after WHOOP's Healthspan introduction. Shown once
  per feature (`intro3.seen.*`). Preview without a Mac: `node Tools/intro-art/preview.js out.png [seconds] [ids]`.
  `art-*` pictures left in the assets belong to the Read more articles.
- **Wateen Age** (`Features/Healthspan/WateenAgePage.swift`, `AgeOrb.swift`): layout and method after WHOOP's
  Healthspan (white paper 2025), worked out again every Sunday, see `docs/ALGORITHM_CHANGES.md` 29 Dec. Orb colours: purple locked, grey not yet revealed, green younger, blue same, gold older.
  Its edge gets rougher with Pace of Aging. Preview: `node Tools/intro-art/orb.js out.png`. The first look is a reveal
  (`wateenAge.revealed`). Earlier weeks are worked out again from saved days, not stored.
- **Home cards** (`Features/Home/InsightStack.swift`): each card keeps its own place while leaving; five a day at most.
- **Alarm** (`WakeLoop.swift`): keeps going until the breathing check or the sink scan is done.

## Added 28 Dec 2026

- **WHOOP comparison project:** start with `docs/research/parity/MASTER_PROGRESS.md` and `DISCREPANCY_REPORT.md` beside it. No design changes in that project.
- **Public open-source copy** (`kassemiero1/wateen-open-source-`): updated by hand, see `OPEN_SOURCE_COPY.md`.

## Added 29 Dec 2026

- **My Plan** (approved from drawings 29 Dec): one 7-day plan at a time, small steps from the person's own last
  30 days. Rules in the shared core, checked Swift against Kotlin: `Packages/WateenCore/Sources/WateenCore/Plan/WeekPlan.swift`
  and `wateen-android/shared/.../plan/WeekPlan.kt`. iPhone: `Wateen/Features/Plan/` (saved as `plan.week` in the app's
  settings, so backups carry it). Android: `app/.../plan/` (sealed file `plan`; an iPhone backup's plan comes over).
  A night belongs to the day before it. While a plan runs the morning journal also asks about its habits; the
  person's own chosen habits are never changed. Coach gets the plan's goals and progress as one line of facts.
  Nothing here changes any score.

## Added 2 Jan 2027 (working branch, not on `main` until Mazen says so)

- **Friends** (approved from drawings 1 Jan): two people connect with a code or QR (works once, 24 hours, both say yes)
  and see what each chose to share. Daily scores and body numbers are on at first; journal, food, cycle, labs and
  weight are off. Each friend has their own switches, how far back, pause and remove.
  - Everything is locked on the phone for one friend's key. The server (`friends-server/`, one Cloudflare Worker) can't
    read it. **It isn't set up yet:** Mazen makes it once with `friends-server/README.md`, then its address goes in
    `FriendsServer.address` in both apps. Until then the page says Friends isn't ready.
  - Core with tests on both sides: `Packages/WateenCore/Sources/WateenCore/Friends/` and
    `wateen-android/shared/.../friends/`. iPhone: `Wateen/Services/Friend*.swift`, `Wateen/Features/Friends/`.
    Android: `app/.../friends/`. Its files have a folder and key of their own and are in no backup.
  - **Asleep or awake** (`AsleepNow`): from the band's last minutes, for friends only; no score reads it.
  - **Health alerts** to a chosen friend: off at first, one switch per kind, the Health monitor's own ranges, once the
    night is over. There is no push server, so they arrive when the friend's Wateen syncs; the app says so.
- **The + by My Day** opens a panel (`PlusMenu`), and the **day streak** is shared as a picture (`StreakShare`).
