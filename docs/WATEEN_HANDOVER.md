# Wateen handover

Read this first in a new conversation. Updated 5 Dec 2026 after the audit (M0).

## State (updated 6 Dec 2026, 00:20 Riyadh, handing the page rebuild to a new thread)
- Repo `github.com/kassemiero1/wateen` (public). `main` = `c780dba` = build 189 (released 5 Dec). Mazen rejected 189's design.
- All work is on branch `claude/project-thread-5iaeg8` (draft PR #12), head `5555d62`. NOT merged; merging to `main` publishes a release, so only on Mazen's go.
- M1 (O1-O5 repairs) done and QA'd (see FINAL_QA_REPORT). Roadmap and the 9-stage WHOOP plan in `docs/WATEEN_WHOOP_SCREEN_MAP.md` are approved.
- Rebuild progress (Mazen 5 Dec: "erase the old Wateen designs", rebuild every page from his WHOOP screenshots; keep Wateen's extra features in WHOOP-style cards below WHOOP's sections):
  - Stage 1 tokens done (`docs/WATEEN_DESIGN_SPEC.md`, measured values).
  - Home: WHOOP order at top, measured gaps, rings in 3 equal columns, centred day pill, insight card dismiss by check or swipe, check button 24x45. Briefing/responses/body cards moved under My Day.
  - Rebuilt from refs (code built on CI, not yet compared side by side): Recovery, Sleep, Strain, Stress Monitor, Trend view, Health Monitor. Shared kit `Wateen/Features/Home/DetailKit.swift` (detailNav, HeroRing 260/16, ContributorBlock/Row, RatingRow, WeeklyTrendCard).
  - Not started: Journal, Coach, Profile/Levels/Achievements, Band + Settings (incl. charging animation and off-body reminder, see screen map section 10), Calibration, article pages. Strength trainer and Hide metrics need Mazen's yes.
- CI at handover: audit run 47570179265 (EN + AR, every screen) running on `f4bcd40` (does not include `5555d62` rings/pill). Next: English side-by-sides from `ui-audit-english-western` shots vs WHOOP refs, then re-dispatch.
- Rules from Mazen this session: side-by-sides BOTH IN ENGLISH; never bigger/bolder than WHOOP; measure from his full-res screenshots; search the library, uploads and recordings before asking for a screen; articles = WHOOP layout, own summary, "Read on WHOOP" link, own images.
- References: `/mnt/project-files/wateen-ui/whoop-refs-5dec/` (Home, Recovery, Sleep, Stress, Health Monitor, charging video, off-body notification); Mac `~/Desktop/WATEEN/Wateen records copy/` (screenshots + recordings; Strain page in "Night 3.MP4" 0:47-0:56); library `~/Desktop/WATEEN/WHOOP-REFERENCE`. Scratch frames in `~/Desktop/WATEEN/claude-scratch/` (can be deleted).

## Architecture in one paragraph
SwiftUI app (iOS 17+, XcodeGen `project.yml`) + `Packages/WateenCore` pure-logic package with 106 unit tests. Band via CoreBluetooth in `Wateen/Bluetooth/WhoopBLETransport.swift`; scores in `BandInsights` from WateenCore analytics; logs in SwiftData; band data as files in Application Support/`band/`; settings in UserDefaults. Root = 4 tab stacks + Coach sheet. Two UI kits coexist (old Atmosphere, new WHOOP kit in `Features/Home/HomeKit.swift`).

## Verified vs not
See the register. Logic is unit-tested; UI is simulator-crawled with demo data; real-device evidence exists only from build 158 nights 1-3 and the Apple Health install.

## Protected repairs
`docs/WATEEN_REPAIRED_ISSUES.md` R1-R31. R32-R36 (M1). Open problems O6-O8.

## How to work
- Cloud container has no Swift/Xcode. Build = push a `claude/…` branch / PR → GitHub Actions `build.yml` (core tests + IPA). Never push to `main` without Mazen's go (it publishes a release).
- Full audit: `gh api -X POST repos/kassemiero1/wateen/actions/workflows/build.yml/dispatches -f ref=<branch> -f inputs[jobs]=audit,crawl` (see project note wateen-ci-audit: max 5 macOS jobs, a new dispatch cancels a running one, results on `ui-crawl-<lang>-<shard>` / `ui-audit` branches).
- Install on iPhone: SideStore + IPA from the release, LocalDevVPN on; install over the existing app.
- Mac (Intel 2017, OCLP Sequoia) cannot run current Xcode. WHOOP reference library: `~/Desktop/WATEEN/WHOOP-REFERENCE` (140 screenshots, 19 recordings; built by another thread).

## Next recommended task
Wait for audit 47570179265, make English side-by-sides of Home, Recovery, Sleep, Strain, Stress, Trend view and Health Monitor against the WHOOP refs, fix differences, update `docs/WATEEN_VISUAL_QA.md`, then continue with the pages not started (list above).

## Resume commands
```
git clone https://github.com/kassemiero1/wateen && cd wateen
git fetch origin claude/project-thread-5iaeg8 && git checkout claude/project-thread-5iaeg8
ls docs/
```
