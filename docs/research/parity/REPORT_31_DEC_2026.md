# Full review, 31 December 2026

One wearer, December 2026, export and backup of 31 December. Averages only. "Before" is Build 484, "now" is the working branch (**not published**).
Evidence words as in `ALGORITHM_INVENTORY.md`. WHOOP publishes none of these formulas; everything here describes what its numbers do.

## 1. The data

- Export: 30 days, 28 scored nights, 42 sleeps (14 naps), 23 activities. No value from the earlier export changed. One time zone.
- Backup: 29 nights, 30 days, 2.17 million different seconds. 24 nights and 18 full days have both. 28 and 30 December miss 16 and 19 % of their hours.
- Alignment: sleep starts agree within 0.4 minutes and the highest heart rate of every day and activity is identical, so the clocks agree.
- New since the last look: one night, one full day, three activities.
- Not in the export: steps per day, stress, VO2 max, WHOOP Age. Those can't be tested without screenshots.

## 2. Before and now

| Metric | n | Before, average miss | Now | WHOOP is the target; worst now | Improvement | Class |
|---|---|---|---|---|---|---|
| Resting rate, bpm | 24 | 0.56 (83 % within 1) | **0.35** (96 %) | 1.2 | 0.21 (95 %: 0.05 to 0.39) | Experimentally supported |
| Average rate, whole day, bpm | 18 | 1.00 | **0.34** | 1.1 | 0.66 | Experimentally supported |
| Average rate, activity, bpm | 21 | 3.54 (0 % within 2) | **0.98** (90 %) | 2.4 | 2.56 | Experimentally supported; missed its own limit, see 3 |
| Recovery, points | 23 | 4.87 (57 % within 5) | **4.43** (70 %) | 15 | 0.44, could still be chance | Hypothesis with support, see 3 |
| HRV, ms | 24 | 1.23 | same | 2.6 | protected | |
| Breathing, a minute | 24 | 0.16 | same | 0.5 | protected | |
| Skin temperature, C | 24 | 0.04 | same | 0.4 (the night with a hole) | protected | |
| Asleep, min | 24 | 5.7 | same | 18 | - | |
| Light / deep / REM, min | 24 | 11.3 / 9.0 / 10.6 | same | 41 / 33 / 52 | nothing beat today's | |
| Fell asleep / woke, min | 24 | 0.4 / 2.0 | same | 3.9 / 11 | - | |
| Sleep score | 25 | 2.3 | same | 8 | nothing beat today's | |
| Consistency | 24 | 2.3 | same | 9 | - | |
| Sleep need, min | 25 | 16.0, middle 8.5 | same | 103 | old nights, see 4 | |
| Day strain | 18 | 0.24 | same | 0.8 | protected | |
| Day strain, band under 90 % | 6 | 1.08 | same | 2.0 | missing data, no formula | |
| Calories | 18 | 79 (22 in the middle) | same | 955, a day split in two | - | |
| Activities found | 21 | 10, and 5 extra | same | - | rules not steady enough | |
| Naps found | 12 | 11, and 1 extra | same | - | - | |

**Development or independent?** Most of these nights helped to shape the rules at some time. What was never used:

| Rule fixed beforehand | Untouched data | Result |
|---|---|---|
| Resting rate from the calmest 90 % | 28, 29, 30 Dec | 0.36 against 0.49 |
| Average rate x 29/30, days | 29 Dec | 0.19 against 0.55 (limit 0.5: **pass**) |
| The same, activities | 3 new ones | 1.26 against 4.36 (limit 1.0: **miss**, though far closer than before) |
| Sleep start, wake, asleep | 30 Dec | 0.1, 0.3 and 0.0 min (**pass**) |
| Sleep score one lower | 28-30 Dec | worse on 30 Dec: **rejected** |

One night, one day and three activities are little. These are checks, not proof.

## 3. What was tried

| Problem | Different approaches | Result | Decision |
|---|---|---|---|
| **Resting rate** | middle value; lowest 90 %; deep sleep; lowest minutes | lowest 90 % wins on all nights and the kept ones | **Built.** The old number is kept beside it, strain still uses it |
| **Average rate** | harmonic mean; median; percentiles; shifted or wider windows; beats counted; mean less part of the spread; mean x 29/30 | x 29/30, taken from days only, is right for activities too. Less 0.25 of the spread fits activities a little better (0.71 left-one-out) but was found on them | **Built** with 29/30. Reason unknown |
| **Recovery, "usual"** | about 200 mixes: windows of 3-30 nights, fading weights, middle value, percentile, fixed | best 4.70 against 4.91; picking among them held out is worse (6.4) | **Rejected.** 14 nights is locked for later mornings |
| **Recovery, other shapes** | smooth free-form model (Gaussian process), nearest mornings, straight refit | 4.6-5.2, about 10, no gain | **Rejected** |
| **Recovery, missing signal** | 25 extra signals, each against shuffled copies | one beats chance: sleep consistency, with a **minus** sign. So recovery seems to use the sleep score without its consistency part. A published equation from another WHOOP wearer has the same sign | **Built.** Share taken from the sleep score, nothing fitted |
| **REM** | time of night, unsteady rate, raised rate, low HRV, time awake before, REM owed, all together | best 7.3 min against 7.7 on 36 sleeps, and 8.7 against 7.8 on nights alone (on a test bench with its own sleep times); shuffled copies reach 7.5 one time in twenty | **Rejected** |
| **Sleep score** | one point lower, refitted weights, other curves | 1.78 left-one-out against 1.56 today | **Rejected** |
| **Activities** | 576 rules on height, breaks, length, load, movement; learned day by day; then in the app's own code | on paper 14-15 of 21 with 5 extra. In the app 13 with 5 extra, but 8 found when the joining gap goes from 4 to 2 minutes, 9 extra when the load goes from 16 to 14, and it breaks the rule that two parts 6 minutes apart are one session | **Rejected**, kept as a locked guess |

**Recovery, honestly.** On WHOOP's own numbers, each morning judged by the others: 5.1 to 4.6 (gain 0.6, 95 % range 0.0 to 1.2; shuffled copies do as well 2 % of the time).
Through the whole app: 5.2 to 4.8 left-one-out (gain 0.35, range -0.5 to 1.2), 5.8 to 5.2 when only earlier mornings are known (range -0.4 to 1.6). Every version
points the same way, none proves it. On the last three mornings it was closer on two and further on one. The largest miss, 15 points, stays.

## 4. Where the large misses come from

- **Sleep need.** Not the formula. Until 11 December WHOOP used a base about 20 minutes lower and then moved it; one false nap costs 104 minutes on 11 December and
  61 more as debt the next night. Since 13 December the average miss is 5.9 minutes.
- **Calories.** One day that WHOOP ran for 35 hours and Wateen split in two. One case; needs more before days are joined.
- **REM on 28 December** (52 minutes): the night with hours missing.
- **Strain on days with missing hours:** the data never reached Wateen. Filling it in was tested and made it worse.

## 5. What feeds what

| Changing | Moves | Checked here |
|---|---|---|
| Sleep start and end | asleep, stages, efficiency, consistency, sleep score, debt, need, recovery, the start of the day, and so strain, steps, calories | unchanged |
| Resting rate | recovery and its usual, Wateen Age, VO2 max estimate, the page's number | recovery scored; strain, zones, calories, activities stay on the old number and did not move |
| HRV, breathing | recovery, stress | unchanged |
| Sleep score's consistency part | sleep score (still in), recovery (now out) | sleep score unchanged |
| Average rate | activity pages, the Lab, the guess between a run and sprints (its limit moved 30 to 34 to match) | calories use the readings, not the average: unchanged |
| Strain | next night's need, sleep score, recovery, target | unchanged |
| Naps | need, debt, consistency | unchanged |
| WHOOP import | recovery weights, strain curve, base need, breathing offset | refitted once |

## 6. Next, in order

| | Work | Needs |
|---|---|---|
| 1 | Score the locked guesses once: 14-night usual, activity rule, activities within 1.0 | last export and backup, 31 Dec to 1 Jan |
| 2 | VO2 max, stress, daily steps | screenshots from WHOOP before 1 January |
| 3 | Recovery | 125-250 mornings with both numbers, best from other people who agree |
| 4 | REM | more unusual nights |
| 5 | Activities | more of them, and which were started by hand |
| 6 | Days split in two | a second case, then approval |
| 7 | Missing hours | after WHOOP ends: listening mode off, never before the last export |

**Limits.** One person: nothing here shows it holds for anyone else. For people without a WHOOP export the resting and average rate rules are likely to carry over, being
about how WHOOP counts; recovery's weights stay the standard ones.
