# Algorithm lab: leaderboard and log

Started 2 January 2027. One wearer, one month. Averages only; no health data belongs in this repository. Nothing here is in the app.
Scripts: `Tools/analysis/lab/`. Each reads a private folder made by `parity/workspace.sh` (on `claude/affectionate-volta-6ppec5`): `LAB=<folder> python3 load.py` once, then any script.
Some print single days (`gapfill.py`): keep their output private.

**LOO** = each item judged without itself. **BLOCK** = five mornings in a row left out. **FWD** = judged by earlier days only. "Chosen inside" = the choice between candidates is made without the judged item.
All of it is development data that has been looked at before. **There is no independent validation here**, and nothing says it holds for another person.

## Checks of the earlier work

| Claim | Result |
|---|---|
| Baseline of Build 486 | Reproduced exactly, all 31 rows |
| Records | My own reader, written from the byte layout: 4,571,951 rows, 2,336,214 seconds, none unreadable. Same as the app's |
| Need = base + strain + debt - naps | Confirmed: on the last 12 nights the left-over base varies by 0.6 min; debt 0.3 min off |
| Consistency | Confirmed: none of 100 other settings is better, left out 1.75 |
| Average rate x 29/30 | Not a law. The mean of the lowest beat rate within 15 s fits about as well (days 0.48, activities 0.71, against 0.38, 0.95). Reason still unknown |
| "Level of consistency" as a new recovery input | **Weakened.** The consistency of a neighbouring night works as well or better, and random slow series match it 3-10 % of the time. It stands for something slow |
| "Window hardly matters" for recovery | **Incomplete.** True for one window. Two speeds together do better |

## Leaderboard

| Metric | Today | Best candidate | Kind | LOO | Held out further | Worst | Verdict |
|---|---|---|---|---|---|---|---|
| Strain, days with missing hours (10) | 1.32, lean -1.28 | **G1**: load in a hole from the steps the band counted through it | New input | **0.65**, lean +0.06 | Fitted on other, full days. Gain 0.67 (95 % -0.11 to +1.64); better on 6, worse on 4 | 4.7 -> 1.5 | **Better, not proven** |
| Calories, same days | 97, lean -88 | G1 | New input | **43**, lean +9 | as above | 215 -> 102 | **Better, not proven** |
| Recovery, WHOOP's inputs (27) | 5.15 | **R1**: HRV and sleep only; usual HRV is half the last 7 nights, half a long-term level | Two speeds, fewer inputs | **4.10** (gain 0.43 to 1.79) | BLOCK 5.31 -> 4.16, FWD 5.20 -> 4.26 (gain 0.45 to 1.35). Chosen inside 216: 4.19, 4.13, 4.46 | 20 -> 18 | **Better, not proven** |
| Recovery, band's readings (24) | 6.33 | R1 | same | 5.96 (gain -0.52 to +1.21) | BLOCK 6.73 -> 5.79, FWD 6.97 -> 5.41 (gain 0.27 to 2.75) | 19 -> 20 | Probably better |
| Sleep score, WHOOP's inputs (28) | 1.91 | **S1**: consistency counts for more above 60 | One bend | 1.23 | Earlier only 2.34 -> 1.42; term chosen inside 1.80 | - | **Rests on 3 nights.** Wait |
| Deep | 10.3 | Model learned from nightly totals | Label proportions | 10.1 | FWD 12.1, lines refitted also 12.1 | - | Equal |
| REM | 8.3 (refitted 8.2) | The same with time of night | as above | 7.4 | FWD 9.1 against 9.4 | 29 | Equal; best of 12 |
| Day strain, full days (19) | 0.25 | Same shape refitted, or five free zones | - | 0.20-0.21 | - | 0.9 -> 0.4-0.7 | Equal |
| Activities found (21) | 10, 5 extra (F1 0.56) | Simple rule from about 44 % of the range | 540 rules, chosen inside | 15, 10 extra (F1 0.65) | FWD 10 of 16, 4 extra (0.67) | - | Trades misses for false ones |
| HRV, resting rate | 1.28, 0.43 | One weighting for both, more on deep and late sleep (WHOOP's own description) | - | 2.27, 0.53 | - | - | Worse. Keep |
| Consistency, need, debt | 1.75, 0.6, 0.3 on WHOOP's inputs | - | - | - | - | - | Keep |

Recovery's 5.15 is today's *form* learned without the morning. The scorecard's 4.83 uses weights the phone fitted on most of these mornings, so the two can't be compared.
Rounding of WHOOP's numbers alone would give 0.5 points, so recovery's gap is not just noise.

## In the real code (separate copy, 2 January 2027)

Both candidates behind switches in a copy of the app's Kotlin code (`real_code_patch.py`, `real_code_held.py`). Switches off gives the published numbers, file for file. Same nights as before, so still no independent test.
**Version to carry forward: G1 only when 10 % or more of the day is missing, with R1.** The limit was added after G1 on every small hole made full days worse (0.24 -> 0.28); 10 % is the scorecard's own line for a full day, not a fitted number. Refitting the strain curve on filled days changed nothing.

| | n | Published | New | Gain, 95 % | Closer / further | Worst |
|---|---|---|---|---|---|---|
| Strain, incomplete days | 7 | 1.07 | **0.50** | 0.57 (0.11 to 1.03) | 5 / 2 | 2.0 -> 0.8 |
| Calories, incomplete days | 7 | 81 | **42** | 39 (-1 to 77) | 5 / 2 | 177 -> 75 |
| Recovery, tuned as the phone | 24 | 4.83 | 4.67 | 0.17 (-1.58 to 1.54) | 12 / 7 | 15 -> 15 |
| Recovery, LOO | 24 | 5.38 | 4.79 | 0.58 (-1.12 to 2.12) | 11 / 8 | 17 -> 16 |
| Recovery, blocks of 5 left out | 24 | 5.62 | 4.67 | 0.96 (-0.92 to 2.58) | 14 / 7 | 19 -> 17 |
| Recovery, earlier mornings only | 15 | 5.67 | 4.53 | 1.13 (0.13 to 2.07) | 9 / 3 | 14 -> 11 |
| Recovery, standard weights, no import | 24 | 5.83 | 4.96 | 0.88 (-1.25 to 2.71) | 13 / 9 | 17 -> 16 |

Full-day strain and calories, HRV, resting rate, breathing, temperature, sleep times and stages, naps, activities: unchanged. Need 15.6 -> 15.8 min, sleep score 2.50 -> 2.46, debt 5.4 -> 5.3.
A hole means no records at all, so a band taken off isn't filled; checked again with that rule, same numbers. Instructions for building it: `PUBLISH_STRAIN_MISSING_HOURS.md`.
Not done: the Swift twin, `Today.kt` (the running day), tests, and what the recovery page shows when resting rate and breathing no longer count.

## The candidates

**G1, missing hours.** The band keeps counting steps while nothing is recorded; the count after a hole minus the count before is a measurement, not a guess. Typical holes hold almost no steps, which is why filling them with usual activity failed.
```
load in a hole = hours x (0.78 + 0.067 x (steps an hour)^0.8)        then today's strain curve
```
- Pretend holes on full days: 1.93 -> 0.51. With 5-8 hours missing, 9 in 10 within 0.9; with 12-20 hours, 1.9.
- Against it: with the steps shuffled between the real holes the average is 0.94, but 1 shuffle in 20 reaches 0.61. So filling helps; that the steps are what helps is clear on pretend holes, not yet on the ten real days.
- Without the day with most hours missing: 0.94 -> 0.68 (gain -0.29 to +0.82).
- If the counter restarted inside a hole, steps before the restart are lost: the number is a low estimate. An effort without steps is invisible.
- A filled day must say it is partly estimated. That is a display choice, for the owner.

**R1, recovery.**
```
usual    = (7 x mean of last 7 nights + 7 x long-term level) / 14, on ln HRV
recovery = S-curve of  middle + a (ln HRV - usual) / spread + b x sleep part
```
- Without the long-term level the gain is gone (5.16). Adding resting rate and breathing makes it worse (4.27, 4.59, 4.79).
- Same structure as the public whoop-formulas project found on another wearer (7 and 30 nights; resting rate and breathing add little), and as common HRV practice (a 7-day average against a longer normal range).
- For people without an export (own average as the long-term level, nothing learned): 5.28 -> 4.68, from the 14th morning 5.65 -> 4.88.
- About 850 recovery variants were tried in this round, after the hundreds before. The chosen-inside row is the honest one.
- WHOOP says it uses resting rate and breathing. This month can't show it; during illness it may matter. Dropping them could hide a real warning.

**S1.** Only 3 nights have consistency over 60. They are also the nights where recovery read too high. Taking consistency out fully (hours and efficiency only) removes that lean (+5.4 to +1.2) but doesn't help R1 overall (4.10 -> 4.19).

## Failed, don't repeat

- Recovery: own spread with a lower floor; one fixed level for HRV (5.97, FWD 7.52); hours slept instead of the sleep score (6.9-7.2); one-sided breathing; temperature, oxygen, yesterday's strain, debt, time of waking; a steeper curve above usual; whoop-formulas as published (7.15); averaging it with today's (5.67 on all, 5.14 from the 14th morning).
- A window that is always 30 nights with unknown earlier ones at one level: 5.36.
- Stages from heart rate, beats, movement and breathing regularity without time of night: 13-21 min. The steady-heart-rate line stays best for deep.
- Activities learned minute by minute with a two-state chain: F1 0.54-0.58.
- Strain: saturating curve 0.29, whoop-formulas as published 0.41 on days. Sleep score as a product 5.17, in straight pieces 2.64.

## Can't be tested with this data

- Naps against quiet rest: one false nap. Sleep broken for hours: one case. 35-hour day: one case.
- VO2 max (one WHOOP value), stress, daily steps, Wateen Age: no targets in the export.
- Strain above 18, zones 4-5. Anyone else.

## Roadmap

| | Work | Needs | Also moves |
|---|---|---|---|
| 1 | G1 in the real code, in a separate copy, whole scorecard | Owner's yes before the app | Strain, calories; about 4 minutes of need per strain point; sleep score and recovery a little |
| 2 | R1 in the real code, in a separate copy, run beside today's recovery | Owner's yes before the app | Recovery only |
| 3 | Lock G1, R1 and S1 as written here, score once on new paired days | A later month of WHOOP, or another person who agrees | - |
| 4 | Stages, naps, joined sleeps | More unusual nights | Everything after sleep |

REA was not used: it reads app code, and the source is here. It can't fit formulas.
