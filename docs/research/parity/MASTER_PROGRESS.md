# WHOOP comparison project: master progress

**New session: read `WATEEN_COMPLETE_RESEARCH_HANDOFF.md` first.** It holds the newest state, baseline and limits. This file is the log. Updated 2 January 2027.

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
| 5 Validation | Done for this wearer: the locked guesses are scored, no untouched day is left |
| 6 Implementation | C1, C5 in Build 470; C6-C8, C2, resting rate and recovery published by Build 486 (31 Dec) |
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
| Sleep period (C5 on the branch changes its ends) | Longest still run with a low heart rate, breaks up to 20 min, at least 3 h; starts 5 min before the first 10 unbroken minutes | Limits checked on one wearer |
| Stages (C5 changes deep) | Amounts from a line on minutes asleep, places from signals | **Yes, heavily** |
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

In `ALGORITHM_INVENTORY.md`, section 2.
These are the numbers when a day is worked out from its full records. The saved copies are worse: see C1.

## Unresolved questions

1. Why is WHOOP's average heart rate 29/30 of the plain mean?
2. What does WHOOP call "usual" for recovery, and over how many nights?
3. How does WHOOP reject quiet rest as a nap?
4. How does strain rise in the first hours of a day?
5. When does WHOOP move the base sleep need?
6. Do WHOOP's single-day steps equal the band's counter?
7. Does the band stop handing over history some weeks after the subscription ends?

8. Why did 32 gaps, 18 hours, happen while Wateen was running?

## Next

See the handoff, sections 8 and 11. The older list:

1. The 32 gaps where Wateen was running (C3).
2. (Done.) 31 December: open 30-31 December once and score the locked predictions: C1, C2, C5 (start within 3 minutes on 90 % of sleeps, asleep within 15 on 85 %, average
   deep miss under 14), resting rate from the lowest 90 %, sleep score one point lower.
3. C2 only if it passes.
4. Recovery and REM when there are far more nights, best from other people.

## Research log

- **2 Jan 2027.** Last export and newest backup. Every trial run again on 26 nights, one command now makes the whole workspace (`Tools/analysis/parity/workspace.sh`), handoff written. The 14-night usual scored once and
  rejected. Taking consistency out of recovery holds (left-one-out gain 1.08 on WHOOP's inputs, 95 % 0.45 to 1.78). New lead, hypothesis only: the level of sleep consistency as its own term. No formula changed.
- **31 Dec 2026.** New export and backup. Full review, dependency map and roadmap in `REPORT_31_DEC_2026.md`. Three changes built, none published. Sleep need's large misses traced to a base WHOOP
  moved and one false nap, not the formula.
- **29 Dec 2026.** 28 and 29 December opened. C6 and C7 built. Recovery tried again: today's formula stays. Locked predictions on the two nights: start
  within 1 minute on both; asleep 18 over (the night with the hole) and 13.5 under; deep 7 over and 14 under; average heart rate of two activities 1.0 and 1.9 off (limit 1.0; today 2.4 and
  4.3); resting rate from the lowest 90 % 0.40 off against 0.30 today; sleep score one lower: no difference in total miss.
- **28 Dec 2026.** REA installed and checked. Baseline frozen. 29/30 found. Six gaps traced: two confirmed causes for steps and strain; three corrections rejected
  by their tests (missing-hour filling, step-ended naps, signal-based REM); none adopted in the app.

### Every change and experiment

| Date | Change | Old -> new version | Development data | Independent check | Regressions | Decision |
|---|---|---|---|---|---|---|
| 28 Dec | C1 finished days follow late data | saved while the day ran -> again when its records change (`SavedDays`) | nothing fitted; backup to 27 Dec | steps equal the band's counter within 0.5 % on the four days that fell; 28-31 Dec to come | recovery, strain, calories unchanged on 26 days | **Accepted** for the branch |
| 28 Dec | C1b zone minutes, iPhone | kept once -> again when records change | nothing fitted | none | Wateen Age and VO2 max move a little | **Accepted** for the branch |
| 28 Dec | Filling missing hours with typical strain | none | made-up gaps 1.95 -> 0.63 | 7 real days 1.04 -> 1.36 | - | **Rejected** |
| 28 Dec | Ten steps in a minute end a nap | none | 25 Dec nap 30 -> 2 min late | another nap 33 min short | - | **Rejected** |
| 28 Dec | Deep sleep from six signals | line on minutes asleep | 16.6 -> 13.8 left-one-out | later sleeps 18.3 -> 17.9 | - | **Rejected** for now |
| 28 Dec | REM from six signals | line on minutes asleep | 7.9 -> 9.9 | later sleeps 8.5 -> 12.6 | - | **Rejected** |
| 28 Dec | Background refresh task against missing hours | none | cause traced first | - | - | **Not built**: the long gaps follow the app being closed, where iOS runs nothing |
| 28 Dec | C2 average heart rate = plain mean x 29/30 | harmonic mean | days 1.02 -> 0.19, activities 3.36 -> 0.69 | waits for 28-31 Dec | calories to check | Open |
| 28 Dec | C4 a long nap doesn't start a day | every sleep starts one | one case | none | removes a saved day | Open, needs approval |
| 28 Dec | **C5** sleep start and end from stillness | low heart rate -> edges of 5 still minutes (`stillSleep`) | asleep 12.3 -> 4.3 min on 33 sleeps | settings chosen without the sleep 6.4; earlier only 13.9 -> 7.1; 28-31 Dec to come | HRV, resting rate, breathing, temperature the same; recovery 4.2 -> 4.9, see the report | **Accepted** for the branch |
| 28 Dec | **C5** awake = movement and raised heart rate | either one -> both | awake 6.3 -> 3.9 min | in the figure above | - | **Accepted** for the branch |
| 28 Dec | **C5** deep minutes from the steady heart rate | line on minutes asleep -> line on steady minutes | 18.0 -> 9.0 left-one-out | later sleeps 20.1 -> 11.3 | light better, REM 0.5 min worse | **Accepted** for the branch; replaces the six-signal attempt |
| 28 Dec | Awake goes on while the heart rate stays up | none | no gain | - | - | **Rejected** |
| 28 Dec | REM from time of night, unsteady heart rate, or a published lab model (SleepECG, BSD licence) | line on minutes asleep | 8.0-8.2 at best against 8.0 | - | - | **Rejected** |
| 28 Dec | HRV from steady stretches, or scaled | all light and deep stretches | 1.19 -> 0.94 left-one-out | earlier only 1.23 -> 1.23 | protected | **Rejected** |
| 28 Dec | Resting rate = mean of the lowest 90 % asleep | middle value | 0.57 -> 0.33 | choice made without the night: gain 0.19 (-0.01 to 0.39) | protected | **Locked**, judged once on 28-31 Dec |
| 28 Dec | Recovery refitted: 21 meanings of "usual", with and without resting rate, breathing and a low-sleep term | today's formula | 5.2 against 5.5 left-one-out (choice inside: 6.2) | earlier mornings only 6.7 against 6.1 | - | **Rejected**: too few mornings |
| 28 Dec | Sleep score one point lower | -33.8 -> -34.9 | reads 1.1 high on WHOOP's own inputs; 1.49 -> 1.33 left-one-out | earlier only 1.65 -> 1.35; recovery doesn't move | - | **Locked**, judged once on 28-31 Dec |
| 28 Dec | Wake ends at the band's "up" flag, on top of C5 | the last 5 still minutes, whatever the flag -> no later than the flag | wake 2.23 -> 3.69 min on 33 sleeps (before C5: 5.25) | - | one sleep 11 min better, two worse by 23 and 36 | **Rejected**. Known limit: lying still awake after the flag can count as sleep |
| 29 Dec | **C6** sleep runs through hours without records | the hole ends the night -> joined when asleep on both sides and 100 steps or fewer across (`acrossHoles`) | pretend holes: 0 % wrong from 3 to 8 hours, about 1 % at 30-60 min | no other saved night changes; the night that showed the fault is no test | HRV 0.04 ms, others none | **Accepted** for the branch |
| 29 Dec | **C7** zone minutes for Wateen Age during activities only | all day -> activities | nothing fitted | WHOOP's weekly figure 98, Wateen 81-95; age miss 3.4 -> 1.9 years on two dates | VO2 max moves 0.5 or less | **Accepted** for the branch |
| 29 Dec | **C8** Wateen Age on the method in WHOOP's white paper | overlap correction and guideline targets -> plain sum, published neutral points, weights scaled to one page | his two pages +5.0 and +5.1 against +5.1 (the first set the weights, the second is nearly the same: no test) | four published people 0.68 -> 0.55 years | Pace of Aging; VO2 max unchanged except that WHOOP's typed number counts in full | **Accepted** for the branch |
| 29 Dec | Recovery against a fixed usual, six sets of inputs | rolling usual of up to 30 nights -> fixed | 5.4 today against 6.4-7.4 left-one-out | earlier mornings only 6.1 against 6.5-8.8; the two new mornings mixed | - | **Rejected** |
| 29 Dec | Recovery with WHOOP's own HRV, resting rate, breathing or sleep score, one at a time | - | 5.57 -> 5.07, 5.33, 5.19, 5.05; all four 5.12 | - | - | No single input explains the misses; the formula does |
| 31 Dec | Resting rate = mean of the lowest 90 % asleep | middle value | 0.56 -> 0.35 on 24 nights | three kept nights 0.49 -> 0.36 | strain keeps the middle value, unmoved | **Accepted** for the branch |
| 31 Dec | C2 average heart rate x 29/30 | harmonic mean | days 1.00 -> 0.34, activities 3.54 -> 0.98 | kept day 0.55 -> 0.19; three kept activities 4.36 -> 1.26 (limit 1.0 missed) | calories unmoved | **Accepted** for the branch |
| 31 Dec | Recovery without the sleep score's consistency part | whole score | 4.87 -> 4.43 | left-one-out 5.17 -> 4.83, earlier only 5.81 -> 5.19, both within chance | sleep score unmoved | **Accepted** for the branch, supported, not proven |
| 31 Dec | Recovery, about 200 meanings of "usual"; free-form models | up to 30 nights | 4.70 at best against 4.91 | chosen held out 6.4 | - | **Rejected**; 14 nights **locked** |
| 31 Dec | Sleep score one lower, refitted, other curves | -33.8 | 1.78 against 1.56 left-one-out | worse on 30 Dec | - | **Rejected** |
| 31 Dec | REM from 12 signals, one by one and together | line on minutes asleep | 7.3 against 7.7 at best, worse on nights | shuffled copies reach 7.5 | - | **Rejected** |
| 31 Dec | Activities from 45 % of the range with load 16, joined within 4 min | 50 %, 8 min, TRIMP 10 | 13 of 21 with 5 extra, was 10 with 5 | later days 5 of 7, was 2 | changes a lot with small steps; splits sessions | **Rejected**, **locked** as a guess |
| 2 Jan | Recovery: usual of 14 nights (locked 31 Dec) | 30 nights | 5.65 against 5.33 left-one-out (25 mornings) | two new mornings, scored once: 18.3 against 12.9 off | - | **Rejected** |
| 2 Jan | Recovery without consistency, again | whole score | 6.47 -> 5.39 on WHOOP's inputs; 6.33 -> 6.28 from the band | the same two mornings 17.6 -> 12.9 | - | **Kept**; still far too high on both |
| 2 Jan | Recovery: level of consistency as its own term | none | gain 2.45 on WHOOP's inputs, shuffled copies reach 0.95 one time in twenty | none: found on the same mornings | - | **Hypothesis**, nothing built |
| 2 Jan | Locked activity rule, activity average within 1.0 | - | - | no new activities | - | Can't be scored |
| 2 Jan | Everything tuned again on the whole export | tuned to 27 Dec | recovery 4.83 -> 4.92, need 15.6 -> 15.4, sleep score 2.50 both | flattered, and still no better | - | Not worth doing |
| 2 Jan | "Asleep now": still and heart rate within 20 of usual, 12 min to fall asleep, 10 to wake | new, shown nowhere yet | 1-15 Dec: right 96.7 % of 260 h | 16-30 Dec, once: 95.0 % of 336 h; all 20 sleeps seen; sleep noticed after 12 min, waking after 5 | no score uses it | **Built** on the branch, both apps |
