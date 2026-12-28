# WHOOP comparison project: master progress

Start here in a new session, then read `DISCREPANCY_REPORT.md`. Updated 28 December 2026.

**Goal:** the closest match to WHOOP's visible numbers that the evidence supports, without inventing formulas.
**Limits set by the owner:** no change to Wateen's design; no getting around security; no claim without evidence; ask before calculation or
storage changes; personal data stays out of the repo. Comparisons end when the WHOOP subscription does, 1 January 2027.

Evidence classes: CONFIRMED, STRONGLY INFERRED, EXPERIMENTALLY SUPPORTED, HYPOTHESIS, UNKNOWN.

| Phase | State |
|---|---|
| 0 REA and environment | Done |
| 1 Wateen audit | Done for the algorithms; not every screen's use of them |
| 2 WHOOP data inventory | Done; experiments listed below |
| 3-4 Findings and formulas | Under way: `DISCREPANCY_REPORT.md` |
| 5 Validation | Scorecard built; untouched days 28-31 December waiting |
| 6 Implementation | Nothing changed yet. C1 waits for approval, C2 for the untouched days |
| 7-9 Tuning, other wearers, final audit | Not started. Need other people's data |

## Phase 0: REA and environment

- **Investigated:** REA (npm `rea-agents` 7.2.0, github.com/morluto/rea, MIT). Installed in the cloud session at user level, outside this repo.
- **Found:** its server answers with 288 tools, and inspected Wateen's own Android build correctly. A new cloud session needs it installed again.
- **Can do:** open apps and programs, follow their code, compare versions. **Can't do:** fit formulas to data.
- **Decision:** it isn't used on WHOOP's app. There is no copy here, the iPhone app is encrypted, and search extracts of WHOOP's terms say they forbid
  decompiling. The full terms couldn't be read. That is a question for a lawyer, as is how far they reach comparisons like this one.
- **Method instead:** the wearer's own WHOOP numbers next to the band's own signals.

| Layer | Where | Class | Visible to us |
|---|---|---|---|
| Heart rate, beat gaps, movement, step counter, skin temperature, sleep/still/up flag | Band | CONFIRMED | Yes, second by second |
| Sleep, recovery, strain, stages | WHOOP's servers | STRONGLY INFERRED (pending states, server incidents) | Results only |
| Display | WHOOP's app | STRONGLY INFERRED | Screens, export |

## Phase 1: how Wateen calculates

Swift: `Packages/WateenCore/Sources/WateenCore/Analytics` and `Healthspan`. Kotlin twins: `wateen-android/shared`, held to the same answers by
`wateen-android/parity`. App-side: `Wateen/Bluetooth` (`BandInsights` today, `DayHistory` past days, `BandStore` storage, `WhoopTuningStore` tuning).

Flow: band records each second -> half-minute steps (`Epoch`) -> night (`SleepAnalyzer`) -> usual values (`Baseline`) -> recovery, strain, need -> saved
records (`nights.json`, `days.json`) -> screens. A WHOOP import tunes a few constants (`WhoopTuning`).

| Metric | Rule in Build 456 | Depends on this wearer |
|---|---|---|
| HRV | RMSSD of cleaned beat gaps (300-2000 ms, jumps over 20 % dropped) in 5-minute stretches of light and deep sleep, averaged on a log scale | No |
| Resting heart rate | Median while asleep | No |
| Breathing | Rhythm in the beat gaps, plus an offset fitted within +-1.5 | Offset |
| Skin temperature | Middle value of the night | No |
| Sleep period | Longest still run with a low heart rate, breaks up to 20 min, at least 3 h; starts 5 min before the first 10 unbroken minutes | Limits checked on one wearer |
| Stages | Amounts from a line on minutes asleep, places from signals | **Yes, heavily** |
| Sleep need | Base + 12.4 (strain/10)^2.68 min + 9/14 of the shortfall (half under 57 % slept, at most 127) - nap minutes | Base |
| Consistency | Minute-by-minute agreement with the 4 days before, weights x0.7 a day, cubed | Shape |
| Sleep score | S-curve of share slept, plus 0.19 consistency, 0.37 efficiency, -33.8 | Shape |
| Recovery | 100/(1+e^-(middle+0.9z)); z = 0.30 HRV - 0.30 resting rate - 0.30 breathing (each against up to 30 nights) + 0.50 (sleep score-70)/15 | Middle, weights |
| Strain | 3.39 + 5.46 ln(1 + 0.027 load); load = sum over minutes of e^(4(x-0.5)), x at least 0.31 of the range from the usual resting rate to maximum | Curve |
| Activities | At least 50 % of the range, 12 min, dips up to 3 min | Limits |
| Calories | Harris-Benedict at rest + 1.72 x^2.5 active | Scale |
| VO2 max | Nes 2011, plus Uth 2004 after a near-maximal effort | No |

Known weak points: stages, the first hours of a day's strain (curve below 5.4 is an assumption), activities (10 of 16 found, 5 extra), and the saved-day
fault in the discrepancy report. Earlier code findings: `docs/handover/PROJECT_AUDIT.md`.

## Phase 2: data on hand

WHOOP export to 27 December: 27 days, 25 scored nights, 14 naps, 18 activities. Band records for 1-27 December, 535 of 620 hours. Screens: WHOOP Age twice,
VO2 max, monthly steps, stress. Missing: strong efforts (no activity with real time in zones 4-5), other wearers, single-day steps, stress over time.

**Before 1 January:** wear the band all day with Wateen left open in the background; on 31 December, late, make a last WHOOP export and Wateen backup;
photograph WHOOP's daily steps for each day of the last week or two, stress, VO2 max, WHOOP Age, Pace of Aging and maximum heart rate; read strain several times in one morning.
**After it:** another wearer's long WHOOP export, with their consent and without the journal, is worth the most.

## Baseline, Build 456

Average miss against WHOOP. These days helped shape the rules, so new days will be worse.

| Metric | Nights or days | Miss |
|---|---|---|
| HRV | 21 | 1.2 ms |
| Resting heart rate | 21 | 0.6 bpm |
| Breathing | 21 | 0.16 a minute |
| Skin temperature | 21 | 0.03 C |
| Time asleep | 21 | 12 min |
| Light / deep / REM / awake | 21 | 17 / 17 / 8 / 9 min |
| Efficiency | 21 | 2.1 |
| Fell asleep / woke | 21 | 7 / 4 min |
| Average heart rate, day / activity | 16 / 16 | 1.0 / 3.4 bpm |
| Highest heart rate, day / activity | 16 / 16 | 0 / 0 |
| Nap minutes | 11 | 7 |
| Sleep need | 22 | 21 min |
| Sleep score | 22 | 2.2 |
| Consistency | 21 | 2.7 |
| Recovery | 20 | 3.9, worst 11 |
| Day strain, recorded 90 % | 16 | 0.24, worst 0.8 |
| Activity strain | 10 | 0.39 |
| Calories | 16 | 101 kcal, one day off by 1,000 |

Nights missed 0. Naps 11 of 12, 1 extra. Activities 10 of 16, 5 extra.

These are the numbers when a day is worked out from its full records. The saved copies are worse: see C1.

## Unresolved questions

1. Why is WHOOP's average heart rate 29/30 of the plain mean?
2. What does WHOOP call "usual" for recovery, and over how many nights?
3. How does WHOOP reject quiet rest as a nap?
4. How does strain rise in the first hours of a day?
5. When does WHOOP move the base sleep need?
6. Do WHOOP's single-day steps equal the band's counter?
7. Does the band stop handing over history some weeks after the subscription ends?

## Next

1. C1 in both apps after approval, with tests, preserving every original saved value that can't be worked out again.
2. 31 December: open 28-31 December once and score C1's and C2's locked predictions.
3. C2 only if it passes.
4. Recovery and deep sleep when there are far more nights, best from other people.

## Research log

- **28 Dec 2026.** REA installed and checked. Baseline frozen. 29/30 found. Six gaps traced: two confirmed causes for steps and strain; three corrections rejected
  by their tests (missing-hour filling, step-ended naps, signal-based REM); none adopted in the app.
