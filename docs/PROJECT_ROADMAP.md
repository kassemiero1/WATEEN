# Wateen project roadmap

Status: **PROPOSED, awaiting Mazen's approval** (5 Dec 2026). No application source changes until approved.
Baseline `c780dba` (build 189). Every milestone works on a `claude/…` branch with a PR; nothing goes to `main`
until Mazen says to publish (a push to `main` releases a build). Each milestone ends with the regression
checklist and the CI audit + crawl (EN + AR) as the last step, text-only report.

Dependency order: M1 → M2 → M3 → M4 → M5 → M6 → M8. M7 dropped (Mazen, 5 Dec).
M2 also depends on the WHOOP reference library (other thread) for measured sizes.

---

## M1. Restore what build 189 lost, and close the data gaps (small, low risk)
- Objective: every function that existed in build 158 works again, inside the new Today layout.
- Screens: Today, Settings > Customise Today, Settings > Backup.
- Work:
  1. Gregorian + Hijri date on Today (honours the Hijri switch and ±2 day adjustment). Fixes O1.
  2. Bring back the briefing facts (caffeine still active + sleep-safe time, bed by, coffee cut-off, logged so far, recovery vs baseline + skin temp note) as a WHOOP-style card. Fixes O3.
  3. "How your body responded" (instant HR response) visible on Today again, not only in the hidden Timeline. Fixes O3.
  4. Live HR and "your usual range" back on Today (likely inside the Health monitor tile). Fixes O3.
  5. Re-attach the Today page coach. Fixes O3.
  6. Customise Today: map switches to the sections that now exist (or merge into the dashboard Customize). Fixes O4. Needs one small decision.
  7. Backup: include `journal.json` and `labs.json`; restore them; old backups still restore (manifest stays v1-readable). Fixes O2.
  8. Feature intros only when their tab is actually visible. Fixes O5 (after confirming on device).
- Files likely: `Features/Today/TodayView.swift`, `Features/Settings/TodayLayout.swift`, `Services/Backup.swift`, `Features/Intro/IntroView.swift`.
- Risks: Today is crowded again; keep each item compact. Backup change touches data: write a round-trip test.
- Tests: CI core tests; new unit test for backup file list; crawl Today/Settings EN+AR; DEVICE DATA-1, DATA-2, TODAY-12, TODAY-13.
- Acceptance: regression checklist TODAY-*, DATA-1/2 pass; no feature in the register lost.

## M2. One design system, measured from WHOOP
- Objective: a single token + component set; old Atmosphere components retired only after every screen moved.
- Work: extend the WHOOP kit (card, header, list row, stat row, big ring hero, chart frame, sheet, empty/loading/error states, well/solid/text buttons replacing glass capsules); sizes measured from the 140 screenshots (402x874 pt); light-mode values derived from the WHOOP look (Mazen, 5 Dec: light mode stays).
- Files likely: `Features/Home/HomeKit.swift` → move to `DesignSystem/`, `ColorTokens.swift`, `Typography.swift`, `Components.swift`.
- Depends on: WHOOP-REFERENCE design-system output; Mazen's answer on light mode.
- Risks: shared components touch every screen; change one at a time, re-crawl all users of it.
- Acceptance: a component sheet (separate preview, per Mazen's workflow) approved before screens move.

## M3. Health screens rebuild (the ones Mazen rejected)
- Screens: Health hub, Sleep, Recovery, Strain, then Stress, Vitals, Trends, Calibration.
- Rule: side-by-side with the matching WHOOP screenshots before shipping; reuse `BandInsights`, `HealthRoute`, all calculations untouched.
- Acceptance per screen: design baseline section 3 table filled for every control; screen acceptance list (directive §19); crawl EN+AR; light+dark.

## M4. Nutrition, Coach, Lab rebuild
- Same rules. Keep every Add food path (search, library, barcode, AI, manual), Coach tags and timeout, all Lab segments and bake-off controls.

## M5. Settings, Profile, Onboarding/pairing, Band, alarm screens, intros
- Merge the legacy Alarm screen into Sleep planner without losing strength, repeat days, iPhone alarm, Test on band.
- Intros: WHOOP's own intro images at full resolution (from the 1206x2622 screenshots/recordings); any image that is low quality is recreated in the same style (Mazen, 5 Dec); (i) replay on every feature that has an intro.

## M6. Device verification with Mazen
- Band nights with PR 9 reconnect, battery, nothing-new vs locked, alarm + stop, band alerts, double-tap, Apple Health, widgets, Siri, backup/restore on device. Results into the register and the Whoop-vs-Wateen log.
- Blocked by: Mazen's time and the Whoop membership (ends 1 Jan 2027).

## M7. Environmental health: REMOVED (Mazen, 5 Dec: "I removed them"). Kept for the record only.
- Weather, feels-like, humidity, wind, UV, air quality, dust, daylight, sunrise/sunset, correlations with sleep/recovery/HR/HRV/strain/hydration.
- Needs: a data source (Apple WeatherKit needs a paid developer account; free options such as Open-Meteo), location permission, a new privacy decision. Correlations reuse `Core/Analytics/Patterns.swift`.

## M8. Final QA, release readiness, handover
- Full regression checklist, CI audit + crawl EN+AR, device pass, `FINAL_QA_REPORT.md`, `WATEEN_RELEASE_READINESS.md`, `WATEEN_HANDOVER.md`. Install-over test via SideStore keeps all data.

---

## Decisions (all answered 5 Dec 2026)
- Q1. Weather, sunrise/sunset/daylight and environmental health were removed (27 Nov) and deferred (1 Dec); the new directive lists them. Back in scope (M7), or stay out? **Answered 5 Dec: stay out.**
- Q2. WHOOP is dark only, but the directive requires light and dark. Keep a light mode derived from the WHOOP look (recommended), or go dark-only? **Answered 5 Dec: light mode stays.**
- Q3. Intro art: build 189 uses crops of WHOOP's own intro art; the directive says no proprietary assets and the repo is public. Replace with Wateen-made art (recommended), or keep WHOOP-derived art? **Answered 5 Dec: use WHOOP's images; recreate in the same style where quality is bad.**
