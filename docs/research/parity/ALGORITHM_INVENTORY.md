# Algorithm inventory, baseline, data quality and roadmap

28 December 2026, Build 456, one wearer. Averages only. Swift in `Packages/WateenCore/Sources/WateenCore/Analytics` unless named; every rule has a Kotlin twin.
Evidence: **C** confirmed, **S** strongly inferred, **E** experimentally supported, **H** hypothesis, **U** unknown. WHOOP publishes none of its formulas; nothing
here is presented as one. "Open" is what is still uncertain. Details of tested corrections: `DISCREPANCY_REPORT.md`.

**31 December: the newest baseline, before and after, is in `REPORT_31_DEC_2026.md`.** On the branch: resting rate from the calmest 90 % of the sleep, average heart
rate x 29/30, recovery without the sleep score's consistency part. The tables below are the older state.

## 1. Every algorithm

Inputs come from the band: heart rate and beat gaps each second, movement, step counter, skin temperature, and a sleep/still/up flag.

### Heart rate, resting heart rate, HRV, breathing, skin temperature
| | Implementation and assumptions | WHOOP shows | Gap, cause | Proposed | Validated | Open |
|---|---|---|---|---|---|---|
| Heart rate (`Epochs`) | Half-minute steps, median of readings. Average = harmonic mean of the steps | Average and highest per day and activity | Day 1.0, activity 3.4 bpm. WHOOP's average is about 29/30 of the plain mean **E**, reason **U** | C2: plain mean x 29/30 | Highest exact. C2 waits for untouched days | Why 29/30 |
| Zones (`HeartZones`) | 40/60/70/80/90 % of the range from usual resting rate to maximum. Maximum: entered, else highest seen up to formula+8, else 208-0.7 age | Zone minutes per activity | Maximum heart rate drives it | None | Same limits **S** | WHOOP's own maximum |
| Resting rate (`Sleep`) | Median while asleep. Assumes WHOOP uses the night | One number a day | 0.6 bpm | **Protected** | 21 nights | Whether WHOOP weights the end of the night |
| HRV (`HRV`, `Sleep`) | RMSSD of cleaned gaps (300-2000 ms, jumps over 20 % dropped), 5-minute stretches of light and deep sleep, log average | One number a day | 1.2 ms | **Protected** | 21 nights | Other wearers with irregular beats |
| Breathing (`Sleep`) | Rhythm in the beat gaps, plus an offset per wearer within 1.5 | One number a day | 0.16 a minute | None | 21 nights | Offset for people with no WHOOP export |
| Skin temperature | Middle value of the night | Number and change from usual | 0.03 C | None | 21 nights | None found |

### Sleep
| | Implementation and assumptions | WHOOP shows | Gap, cause | Proposed | Validated | Open |
|---|---|---|---|---|---|---|
| Detection, duration (`Sleep`) | Longest still run with a low heart rate, breaks up to 20 min, at least 3 h. **On the branch:** its ends move to the edges of complete stillness (C5) | Start, wake, minutes | Asleep 12 min, start 7, wake 4; with C5 5, 0.4, 1.9. A 2.7-hour main sleep (24 Dec) is under the 3-hour limit when a night is read alone; the app has it, but the baseline tables skip it | C5 | Chosen without the sleep: 6.4 | Why one nap ended while still |
| Stages (`SleepAnalyzer.whoopSplit`) | Amounts are a line on minutes asleep; signals only place them **C**. **On the branch:** deep minutes from the steady heart rate (C5) | Minutes per stage, a drawing | Light 17, deep 17, REM 8; with C5 11, 8, 8. An unusual night still can't show in REM | C5 | Deep 18 to 9 left-one-out, 20 to 11 on later sleeps | The deep line on other wearers. WHOOP agrees with a sleep lab on about 64 %, so some gap is its own |
| Sleep need (`NightNeed`, `SleepDebt`) | Base + 12.4 (strain/10)^2.68 min + 9/14 of the shortfall (half after very short nights, at most 127) - nap minutes | Need and its parts | 21 min average, 13.5 median: a few nights with wrong naps or strain carry it | Correct strain (C1), naps | 0.7 min on WHOOP's own inputs, 3 later nights | When WHOOP moves the base |
| Sleep performance (`WhoopTuning.sleepScore`) | S-curve of the share slept + 0.19 consistency + 0.37 efficiency - 33.8 | One score | 2.2 points, follows need and minutes | None | 22 nights | Long nights over the need |
| Consistency (`SleepConsistency`) | Minute-by-minute agreement with 4 days before, weights x0.7, cubed | One score | 2.7 points | None | 1.8 left-one-out | Whether missing nights are skipped |
| Naps (`NapDetector`) | At least 45 min asleep, at most 4.5 h in bed, shown 15 min after waking | Naps with minutes | 11 of 12, 1 extra, one 44 min long. The band's flag says "sleep" for both errors **C** | None passed | Ten-steps rule rejected | What WHOOP uses to reject rest |

### Recovery, strain and activity
| | Implementation and assumptions | WHOOP shows | Gap, cause | Proposed | Validated | Open |
|---|---|---|---|---|---|---|
| Recovery (`Recovery`) | 100/(1+e^-(middle+0.9z)); z from HRV, resting rate, breathing against up to 30 nights, and sleep score. Assumes a fixed "usual" window | One score | 3.9 points, worst 11. Stays with WHOOP's own inputs, so the formula **E** | None yet | 5.4 when each morning is judged only by earlier ones | How WHOOP defines "usual"; about 125-250 mornings needed |
| Day strain (`Recovery`, `WhoopTuning`) | 3.39 + 5.46 ln(1+0.027 load), load from minutes above 0.31 of the range | 0-21 | 0.24, worst 0.8 with the band recorded 90 %; **1.24 low** under that, because the hours never arrived **C** | C1 for saved days, C3 for missing hours. No filling-in | Filling-in rejected | The first hours of a day: the curve under 5.4 is an assumption |
| Activities (`Workouts`) | At least 50 % of the range for 12 min, dips to 3 min, joined within 8 | List, times, strain | 10 of 16 found, 5 extra; strain 0.4 when found | None yet | - | Some of WHOOP's were started by hand, which no detector can match |
| Calories (`EnergyBurn`) | Harris-Benedict at rest + 1.72 x effort^2.5, scale 0.5-1.5 from 3 WHOOP activities | Day and activity | 41 kcal, plus one day 1,000 low: that day was split in two **C** | C4 | 16 days | None large |
| Steps (`Epochs`) | The band's running counter, at most 4 a second | Day count, not in the export | 6,800 saved against 9,000 (30-day average). Saved days stopped early **C**, and hours never received | C1 | Repaired days equal the counter within 0.5 % | Whether WHOOP shows the raw counter |
| Day boundary (`TrackingDay`) | Fell asleep to fell asleep; calendar day after 22 h awake | The same **S** | Every saved sleep starts a day, but WHOOP may call one of them a nap and run a 35-hour day | C4: use the `MainSleep` rule the sleep need already uses | One case only **H** | Needs more cases |
| Strain target (`StrainPlanner`) | Middle 6 + 12 x recovery/100, +-1.5 | A range | Not compared | None | - | WHOOP's target isn't in the export |

### Longer-term
| | Implementation and assumptions | WHOOP shows | Gap, cause | Proposed | Validated | Open |
|---|---|---|---|---|---|---|
| VO2 max (`Healthspan/VO2Max`) | Nes 2011; Uth 2004 after a near-maximal effort; moves half-way to an entered reference | One number | 52 against 43. The formula can't go below 49.7 here **C** | None: one value can't support a change | - | Needs WHOOP values over time or a fitness test |
| Stress (`Stress`) | 0.5 + (heart rate - resting)/30 + (usual - present log HRV), 0-3, 5 minutes each minute | A line on the screen | Not in the export; earlier comparison from screens only | None | - | Needs WHOOP stress screens |
| Wateen Age, pace (`Healthspan/WateenAge`) | Published hazard ratios scaled to one WHOOP page, years = 10 ln(HR), plain sum, neutral points of WHOOP's white paper (C8); weekly on Sunday; pace projects 30 days for 6 months | WHOOP Age, Pace of Aging | Inputs were short: steps and, on iPhone, zone minutes (section 3) | C1 | Two WHOOP Age values only | WHOOP's weights are its own |
| Usual values (`Baseline`) | Last 30 good nights, at least 3, with a lowest spread | Not shown | Feeds recovery | See recovery | - | Window and weighting |
| Fitting (`WhoopTuning`) | Strain, recovery, base need and breathing offset, pulled toward the standard values, kept only if closer | - | Judged on the days it was fitted to, so its own "after" number is optimistic | Held-out check inside the fit | - | Other wearers |
| Data quality (`Wear`) | Off the wrist under 28 C or no heart rate. Night not scored under 70 % heart rate or 25 % beat data | - | - | None | - | - |

## 2. Baseline

`python3 scorecard.py` (see `Tools/analysis/parity`). "Close" is our own tolerance, set before 28-31 December was opened. The last column splits the
days in time order: getting worse there would be a sign of overfitting. These days helped shape the rules, so **none of this is independent validation**.

| Metric | n | Average miss | Lean | 9 in 10 within | Worst | Close | First 2/3 -> last 1/3 |
|---|---|---|---|---|---|---|---|
| HRV, ms | 21 | 1.19 | -0.44 | 2.42 | 2.64 | 100 % (3) | 1.10 -> 1.36 |
| Resting rate, bpm | 21 | 0.57 | +0.31 | 1.33 | 1.47 | 81 % (1) | 0.60 -> 0.52 |
| Breathing, a minute | 21 | 0.16 | +0.09 | 0.29 | 0.51 | 90 % (0.3) | 0.16 -> 0.18 |
| Skin temperature, C | 21 | 0.03 | -0.01 | 0.07 | 0.09 | 100 % (0.1) | 0.03 -> 0.02 |
| Time asleep, min | 21 | 12.2 | -3.8 | 25.5 | 39.5 | 62 % (15) | 11.8 -> 13.0 |
| Light, min | 21 | 16.5 | -8.2 | 29.0 | 41.5 | 62 % (20) | 15.0 -> 19.6 |
| Deep, min | 21 | 17.1 | +3.3 | 27.5 | 47.5 | 43 % (15) | 16.3 -> 18.6 |
| REM, min | 21 | 7.9 | +1.1 | 18.5 | 32.0 | 86 % (15) | 8.5 -> 6.7 |
| Awake, min | 21 | 8.6 | +2.4 | 15.5 | 34.0 | 67 % (10) | 7.2 -> 11.4 |
| Fell asleep / woke, min | 21 | 7.3 / 4.4 | +5.5 / +0.6 | 15.1 / 8.6 | 28.6 / 30.2 | 81 / 90 % (10) | 9.0 -> 4.0 / 5.4 -> 2.4 |
| Sleep need, min | 22 | 20.9 | -7.7 | 44.0 | 103 | 50 % (15) | 24.6 -> 14.4 |
| Sleep performance | 22 | 2.18 | -0.18 | 5 | 6 | 77 % (3) | 2.43 -> 1.75 |
| Consistency | 21 | 2.71 | -0.74 | 6.3 | 9.4 | 62 % (3) | 3.23 -> 1.67 |
| Recovery | 20 | 3.90 | -0.30 | 9 | 11 | 70 % (5) | 3.85 -> 4.00 |
| Day strain | 16 | 0.24 | -0.04 | 0.6 | 0.8 | 88 % (0.5) | 0.26 -> 0.22 |
| Day strain, band under 90 % | 5 | **1.24** | -1.24 | 2.0 | 2.0 | 20 % (0.5) | too few |
| Calories, kcal | 16 | 101 | -40 | 132 | 1000 | 94 % (150) | 37 -> 210, one split day |
| Calories, band under 90 % | 5 | 105 | -105 | 173 | 173 | 60 % (150) | too few |
| Activity strain | 10 | 0.39 | -0.05 | 0.8 | 1.8 | 80 % (0.5) | 0.40 -> 0.38 |
| Average rate, day / activity | 16 / 16 | 1.02 / 3.36 | -0.86 / +3.36 | 2.3 / 4.8 | 2.9 / 4.9 | 69 / 0 % (1 / 2) | 0.9 -> 1.2 / 3.0 -> 3.9 |
| Nap minutes | 11 | 6.8 | +5.6 | 9.5 | 44 | 91 % (10) | one long nap |

Judged only by earlier days (walk-forward), done so far: recovery 5.4 points (fitted value 4.7), deep sleep line 18.3 minutes, REM line 8.5.

### C5 against Build 456's sleep rules

Same days, app code and tuning; every band night measured again from its records with both sets of rules (so the first column can differ slightly from the table above).

| Metric | n | Build 456 rules | C5 | Gain, 95 % |
|---|---|---|---|---|
| HRV, resting rate, breathing, temperature | 21 | 1.19 / 0.57 / 0.16 / 0.03 | the same | none |
| Time asleep, min | 21 | 12.2 | 5.0 | 2.4 to 12.7 |
| Light, min | 21 | 16.5 | 10.6 | 1.1 to 10.6 |
| Deep, min | 21 | 17.1 | 8.1 | 3.4 to 14.5 |
| REM, min | 21 | 7.9 | 8.4 | -2.2 to 1.4 |
| Awake, min | 21 | 8.6 | 4.4 | 1.1 to 7.5 |
| Efficiency, points | 21 | 2.1 | 1.1 | 0.1 to 1.8 |
| Start / wake, min | 21 | 7.3 / 4.4 | 0.4 / 1.9 | - |
| Sleep need, min | 22 | 21.1 | 17.3 | 0.2 to 8.4 |
| Sleep score, points | 22 | 2.4 | 2.3 | -0.6 to 0.8 |
| Consistency, points | 21 | 2.5 | 2.4 | -0.5 to 0.6 |
| **Recovery, points** | 20 | **4.2** | **4.9** | **-1.4 to -0.05** |
| Nap minutes | 11 | 6.8 | 3.4 | - |
| Day strain | 16 | 0.24 | 0.24 | none |

## 3. Data quality

| Problem | Size | Effect | Class |
|---|---|---|---|
| Hours that never reached Wateen | 85 of 620 | Strain, steps, calories, naps; the band was worn | **C** for hours WHOOP recorded something in, **S** for the rest |
| - Wateen was closed until opened by hand (swiped away, or a new build installed) | 23.4 h in 14 gaps since the log began | | **S** |
| - Wateen was running | 17.9 h in 32 gaps | | **U** |
| - before the log began, or shorter than 10 min | the rest | | **U** |
| Band off the wrist | 0.4 h | None | **C** |
| Saved days stopped early | Steps 8,007 instead of 9,500 on 14 well-recorded days | Trends, week, Wateen Age, achievements, Coach, sleep need | **C** |
| Zone minutes for Wateen Age stopped early, iPhone only | 12 of 26 days short by 10 min or more; easy-zone average 54 instead of 84 min a day | Wateen Age, VO2 max | **C** |
| One WHOOP day split in two | 1 of 26 | That day's calories, strain, steps | **C** |
| WHOOP's export has no steps, stress, VO2 max, WHOOP Age, targets | - | Can't be compared except from screens | **C** |
| One wearer, 27 days, no hard efforts | - | Everything fitted may not suit others | **C** |

## 4. Largest remaining differences, in order

1. Hours that never arrive: 14 % of all time. No formula can repair it.
2. Saved days, and the iPhone's zone minutes, stopping early.
3. Recovery's formula: 30 % of mornings more than 5 points off.
4. Deep and light sleep: amounts don't follow the night (C5 halves the deep miss, on the branch).
5. VO2 max: 9 points, one comparison.
6. Activities: 6 of 16 not found, 5 extra.
7. Average heart rate in activities: 3.4 high, a constant factor.
8. Naps: quiet rest looks like sleep.

## 5. Roadmap

| | Work | Needs | State |
|---|---|---|---|
| 1a | **C1**: finished days and zone minutes follow the band's late data | Approval to publish | Built and tested on the working branch |
| 1b | **C3**: keep Wateen running in the background | Not swiping Wateen closed; listening mode off after WHOOP ends | Cause found for 23 hours, 18 hours open |
| 2 | Recovery: other definitions of "usual", judged only by earlier mornings | Longer histories, best from other wearers | Waiting for data |
| 3-4 | **C5**: sleep times, awake and deep minutes from stillness | Approval to publish; 28-31 December as the check | Built and tested on the working branch |
| 5 | VO2 max | WHOOP values over time or a fitness test | Waiting for data |
| 6 | Naps | Examples of quiet rest and naps | One rule rejected |
| 7 | **C2** average heart rate; **C4** long naps and the day boundary | C2: untouched days. C4: more cases, approval (changes how days are stored) | C2 locked, C4 proposed |

Order follows the owner's priorities. HRV and resting heart rate are protected: any change that worsens them is refused.

## 6. Observations needed

| For | What | By |
|---|---|---|
| Everything | WHOOP export and Wateen backup, late on 31 December; Wateen left open in the background until then | 31 Dec |
| Steps | WHOOP's steps for each day of the last two weeks | 31 Dec |
| VO2 max, Wateen Age | WHOOP's VO2 max, WHOOP Age, Pace of Aging, maximum heart rate | 31 Dec |
| Stress | WHOOP's stress screen on a calm and a busy day | 31 Dec |
| First hours of strain | WHOOP's strain several times in one morning, with the time | 31 Dec |
| Recovery, stages, naps | A long WHOOP export from another wearer who agrees, without the journal | Any time |
| VO2 max | A measured fitness test | Any time |
