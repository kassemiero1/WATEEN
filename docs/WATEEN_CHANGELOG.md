# Wateen changelog

Every meaningful change, newest first. Classes: VISUAL ONLY, INTERACTION, FUNCTIONAL, DATA, INTEGRATION,
BUG FIX, ARCHITECTURE, DOCS. Each entry: what, why, files, presentation or functionality, features possibly
affected, tests run, results, remaining risks.

---

## 2026-12-05 · BUG FIX + DATA · M1: restore what build 189 lost (commit 32572d6)
- What: Today shows Gregorian + Hijri dates again; Today's briefing, "How your body responded" and the body card (live HR, HRV, usual range) are back; Today's Coach bar shows the page line; first-visit Coach tip on Today; Customise Today lists only real sections; backup includes Journal and Lab results; feature intros wait for their tab.
- Why: audit findings O1-O5; roadmap approved by Mazen 5 Dec.
- Files: `Features/Today/TodayView.swift`, `Features/Coach/PageCoach.swift` (`bar:` option, default unchanged), `Features/Settings/TodayLayout.swift`, `Services/Backup.swift`, `Features/Intro/IntroView.swift`, `App/WateenApp.swift`, `Resources/Extra.xcstrings`.
- Calculations untouched (briefing reuses CaffeineModel, SleepPlanner, BandInsights as in build 158).
- Data: backup format stays v1; old backups restore; new backups carry `extra/journal.json` and `extra/labs.json`.
- Tests: CI build + core tests PASS (run 47537450869). Audit + crawl EN+AR: run 47538103785. Not verified on device.
- Risks: Today is longer.

## 2026-12-05 · DOCS · Light mode and intro art decisions
- What: Mazen answered Q2 (light mode stays) and Q3 (intro art from WHOOP, recreated in the same style where quality is bad). Requirements, roadmap, progress, handover updated; fixed C2/C3 lines that an earlier edit had wrongly marked.
- Application source changed: none.

## 2026-12-05 · DOCS · Weather and environmental health marked REMOVED
- What: Mazen answered Q1 ("No dont include them i removed them"). Register, audit, roadmap (M7 dropped), requirements, traceability, progress and handover updated.
- Application source changed: none.

## 2026-12-05 · DOCS · Audit baseline (branch `claude/project-thread-5iaeg8`)
- What: added `docs/WATEEN_PROJECT_AUDIT.md`, `WATEEN_MASTER_FEATURE_REGISTER.md`, `WATEEN_REPAIRED_ISSUES.md`,
  `WATEEN_DESIGN_BASELINE.md`, `WATEEN_REGRESSION_CHECKLIST.md`, `WATEEN_TRACEABILITY_MATRIX.md`,
  `APPROVED_REQUIREMENTS.md`, `PROJECT_ROADMAP.md`, `PROJECT_PROGRESS.md`, `WATEEN_HANDOVER.md`,
  `FINAL_QA_REPORT.md`, `WATEEN_RELEASE_READINESS.md`, this changelog.
- Why: Mazen's master directive (5 Dec): audit before any code change.
- Application source changed: **none**.
- Tests: none needed (docs only). Baseline recorded: CI on `c780dba` core tests PASS, IPA PASS (run 47523692246).
- Risks: none to the app.

---

## History before this changelog (summary from git; details in `WATEEN_REPAIRED_ISSUES.md`)
| Date | Build / PR | Class | Summary |
|---|---|---|---|
| 2026-12-05 | build 189, PR 10 + 11 (`c780dba`) | VISUAL + FUNCTIONAL + BUG FIX | WHOOP-style Today, dock, ring logo, intros, articles, dashboard, streak, sleep planner with modes and schedule, workout type guess, daily insights; band-testing fixes; band buzz alerts. **Removed from Today:** dates, briefing, responses card, body card, page coach (unintended, see O1/O3). |
| 2026-12-05 | PR 9 (`e0e0b58`) | BUG FIX | Keep the band connected overnight |
| 2026-12-05 | PR 8 (`6d21db9`) | INTEGRATION | Ask Claude, Shortcuts summary, Cloudflare connector |
| 2026-12-01 | build 158, PR 6 (`a730a10`) | FUNCTIONAL | Whoop audit features, Coach on every page, Learn library, Wateen Age |
| 2026-11-29 | PR 4, 5 | FUNCTIONAL | Digit choice; Android port (paused) |
| 2026-11-27..29 | PR 1-3 | FUNCTIONAL | Core app, Arabic, bake-off, BLE, imports, backup, Apple Health, Siri |
