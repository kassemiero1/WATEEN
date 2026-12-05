# Wateen handover

Read this first in a new conversation. Updated 5 Dec 2026 after the audit (M0).

## State
- Repo `github.com/kassemiero1/wateen` (public). `main` = `c780dba` = build 189 (released 5 Dec, release "latest"). Mazen rejected 189's design the same day.
- Audit docs on branch `claude/project-thread-5iaeg8` (draft PR). No application source changed.
- Waiting on Mazen: approval of `docs/PROJECT_ROADMAP.md`. Decisions 5 Dec: weather/environmental stay REMOVED; light mode stays; intro art = WHOOP's images, recreated in the same style where low quality.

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
M1 is coded (commit 32572d6, R32-R36). Next: check the audit+crawl run 47538103785, report, then M2 (one design system, from the WHOOP reference library).

## Resume commands
```
git clone https://github.com/kassemiero1/wateen && cd wateen
git fetch origin claude/project-thread-5iaeg8 && git checkout claude/project-thread-5iaeg8
ls docs/
```
