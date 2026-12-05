# Wateen approved requirements

Every requirement and design decision Mazen has approved, with the date. Sources: project notes and
thread history up to 5 Dec 2026. A new request that changes one of these must update this file and list
what else is affected. Conflicts are listed at the end and must be decided by Mazen.

Status: IMPLEMENTED / PARTIAL / NOT STARTED / REMOVED / SUPERSEDED. Evidence: register ID or test.

| ID | Requirement | Date | Priority | Screens / features | Acceptance | Status | Evidence |
|---|---|---|---|---|---|---|---|
| REQ-001 | Personal app for Mazen's own Whoop 5.0 (and MG), no new hardware, not publicly released | 27-28 Nov | Must | all | works with his band | PARTIAL | A1-A5 |
| REQ-002 | Everything on the iPhone, no account or cloud; AI uses own key | 27 Nov | Must | Coach, AI | no Wateen server | IMPLEMENTED | audit §10 |
| REQ-003 | English + Saudi dialect Arabic (not فصحى), full RTL, choice in setup and Settings | 28 Nov | Must | all | render audit clean | IMPLEMENTED | H3 |
| REQ-004 | Digits 123 / ١٢٣ choice, default 123 | 29 Nov | Must | all | LANG-2 | IMPLEMENTED | H3 |
| REQ-005 | Arabic rules: product names kept (Apple Health), short standard statuses (متصل/غير متصل/غير متاح), dialect for conversational text | 28 Nov | Must | all | LANG-1 | IMPLEMENTED | R28 |
| REQ-006 | Light and dark mode both | 27 Nov, 5 Dec | Must | all | LANG-5 | PARTIAL (C2 resolved: light mode stays) | design baseline |
| REQ-007 | Weather removed (incl. sunrise/sunset/daylight on Today); no location for weather | 27 Nov | — | Today | — | REMOVED | C1 resolved: Mazen confirmed 5 Dec 2026: keep out |
| REQ-008 | Prayer times removed | 27 Nov | — | — | — | REMOVED | |
| REQ-009 | Circadian light advice dropped | 28 Nov | — | — | — | REMOVED | |
| REQ-010 | Gregorian + Hijri date on Today | 27 Nov | Must | Today | TODAY-12 | **BROKEN in 189** | F2, O1 |
| REQ-011 | Ramadan mode with user-set times | 27 Nov | Should | Today, Settings | TODAY-11 | IMPLEMENTED (not verified) | F4 |
| REQ-012 | Onboarding asks Male / Female, per-sex features (cycle) | 27 Nov | Must | Onboarding, Health | | IMPLEMENTED (not verified) | G |
| REQ-013 | Light/Dark/Automatic switch; app icon choice | 27 Nov | Should | Settings | | IMPLEMENTED | H4 |
| REQ-014 | Band vibration alarm | 27 Nov | Must | Sleep planner | ALARM-1..4 | PARTIAL | A11 |
| REQ-015 | iPhone alarm with breathing (3 breaths) check | 27 Nov | Must | Alarm | ALARM-5 | IMPLEMENTED (not verified) | A12 |
| REQ-016 | Bring-your-own AI (Claude, ChatGPT, others) in setup and Settings | 27 Nov | Must | AI | | IMPLEMENTED | B1 |
| REQ-017 | Import Whoop export (setup + Settings) | 28 Nov | Must | Import | DATA-4 | IMPLEMENTED (parser tested) | H6 |
| REQ-018 | Apple Health sync | 28 Nov | Should | Settings | DATA-5 | IMPLEMENTED (install verified) | H5 |
| REQ-019 | Algorithm bake-off, ~267 versions, held-out nights | 28 Nov | Must | Lab > Scores | LAB-3 | IMPLEMENTED | C3 |
| REQ-020 | Capture everything from the one-month Whoop membership before 1 Jan 2027 | 28 Nov | Must | Lab, Import | | ONGOING | M6 |
| REQ-021 | Free solutions preferred; SideStore install keeps Apple Health | 28-29 Nov | Must | build/release | | IMPLEMENTED | R30 |
| REQ-022 | Master plan (53 gaps, 28 tasks) incl. calories/steps/distance on Strain, not Today | 1 Dec | Must | Strain | | IMPLEMENTED (build 158) | A8 |
| REQ-023 | Android paused | 1 Dec | — | android/ | | PAUSED | H11 |
| REQ-024 | Whoop-inspired redesign: Whoop layout, sizes, dials, dark data-first look, Whoop colours; Wateen logo/icons/wording | 2 Dec | Must | all | side-by-side check | PARTIAL (rejected 5 Dec) | design baseline |
| REQ-025 | Install over the current app: same bundle id, data store, backup format | 4 Dec | Must | all | DATA-1 | IMPLEMENTED in 189 | audit §4 |
| REQ-026 | Dock: Today, Nutrition, Health, Lab + round Coach button; Lab holds Scores, Wateen vs Whoop, Patterns, Experiments, Raw data, Import, CSV, Backup | 4 Dec | Must | Dock, Lab | | PARTIAL (Import/Backup not in Lab) | C1 |
| REQ-027 | Logo I1: thin ring + و, black and white; و never mirrors | 4 Dec | Must | icon, Today | LANG-4 | IMPLEMENTED | |
| REQ-028 | Feature intros, shown once, replay from (i) | 4-5 Dec | Should | 12 features | | PARTIAL | C8 |
| REQ-029 | 14 items: streak, alarm modes, activity auto-detect with type, articles (link Whoop's, The Locker preferred), sleep planner schedule, customisable dashboard, stress monitor + strain/recovery chart, daily insights | 5 Dec | Must | Today, Sleep planner, Learn | | IMPLEMENTED (not verified) | A9, A17, A19, D1, C6 |
| REQ-030 | Buttons: 44 pt, 12 pt bold tracked caps, radius 10; no 16-radius pills, no 56 pt | 5 Dec | Must | all | design review | PARTIAL (old screens still glass capsules) | design baseline |
| REQ-031 | Band-testing fixes (haptics stop, missed night, battery, nothing-new vs locked, RHR, strain, calories, sleep debt, labels, countdown, live HR reason, Coach stuck, skin temp) | 5 Dec | Must | Band, scores | BAND-*, SCORE-* | IMPLEMENTED (not device-verified) | R6-R19 |
| REQ-032 | Band buzz for Wateen's own alerts + double-tap to stop alarm; NO phone calls/messages on band | 5 Dec | Should | Band alerts | ALARM-6 | IMPLEMENTED (not verified) | A13 |
| REQ-033 | Full CI audit (EN+AR render + tap every control) is the last step before handing over a build; text-only report | 5 Dec | Must | process | | ONGOING | checklist §0 |
| REQ-034 | Measure every size from WHOOP screenshots, compare side by side per screen before shipping; ~20-25% smaller | 5 Dec | Must | all | | NOT STARTED | M2/M3 |
| REQ-035 | Master directive: preserve every feature, fix, integration and calculation; audit first; docs set; controlled autonomy after approval | 5 Dec | Must | process | | IN PROGRESS | this doc set |
| REQ-036 | Separate preview first for each new/redesigned piece, then app code after approval | 28 Nov | Must | process | | ONGOING | |

## Conflicts (all resolved 5 Dec 2026)
- C1. REQ-007/008 (weather, sun removed; environmental deferred 1 Dec) vs the 5 Dec directive listing weather, daylight, sunrise/sunset and environmental health. **Resolved 5 Dec: Mazen said keep them out ("I removed them").** Was → Roadmap Q1.
- C2. REQ-024 (look like WHOOP, which is dark-only) vs REQ-006 (light and dark). **Resolved 5 Dec: light mode stays** (derived from the WHOOP look). Was Roadmap Q2.
- C3. REQ-028 intro art from WHOOP recordings vs directive "no proprietary assets" (repo is public). **Resolved 5 Dec: use WHOOP's intro images; where a source is low quality, recreate it in the same style.** Was Roadmap Q3.
