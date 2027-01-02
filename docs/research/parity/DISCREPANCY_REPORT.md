# Discrepancy report: Wateen against WHOOP

Updated 2 January 2027. Newest numbers, and the place to start: `WATEEN_COMPLETE_RESEARCH_HANDOFF.md`. Baseline: **Build 456**. Update this file after every validated algorithm change.
One wearer, December 2026, about 3.5 weeks. Averages only; the raw data stays out of the repo.
Scripts: `Tools/analysis/parity/`. Overall plan and log: `MASTER_PROGRESS.md`.

**Which data is untouched.** Build 456 was shaped on nights up to 27 December, so none of those are a true test for
*new fitted numbers*. Tests below that fit nothing are marked "nothing fitted". The untouched set was **28-31 December**.
On 29 December the nights of 28 and 29 December were opened to look for faults, before anything new was tuned. The rest was opened on 31 December
and 2 January to score the locked proposals once. **Nothing is untouched any more**, and WHOOP has ended.

## Summary

| Gap | Root cause | Class | Correction | State |
|---|---|---|---|---|
| Steps 25 % low | A day's record stops being updated once the next day starts; what the band sends later is lost from it. Plus hours never received | Confirmed in code and data | C1, C3 | C1, in Build 470 |
| Saved strain and calories low | The same | Confirmed | C1 | In Build 470 |
| Strain low on "incomplete wear" | The band was worn. Wateen wasn't running when the WHOOP app took the stored history, and the band then deletes it | Confirmed for the stretches WHOOP recorded something in, strongly inferred for the rest | C3 | No formula fix; filling the hours in failed its test |
| VO2 max 52, WHOOP 43 | The formula can't go as low as WHOOP: with no activity at all it still gives 49.7 | Confirmed (formula), WHOOP's method unknown | none | One WHOOP value can't support a change |
| Large recovery misses | Mostly the formula, not the band: they stay when WHOOP's own inputs are used | Experimentally supported | none yet | More nights needed |
| Sleep times, minutes awake | WHOOP starts and ends a sleep at the edges of complete stillness; Wateen waited for the heart rate too | Experimentally supported | C5 | In Build 470 |
| Deep and light sleep 17 min | Deep minutes came from a straight line on total sleep, not from the night's signals | Confirmed in code | C5 | In Build 470. REM still comes from the line |
| False nap, nap too long | The band's own flag says "sleep" for both | Confirmed | none | The one rule that fixed it broke another nap |
| Average heart rate | WHOOP's average is about 29/30 of the plain mean | Experimentally supported, reason unknown | C2 | In Build 486. Kept day passed, kept activities missed their limit |
| A night cut off, then false sleep debt | Wateen wasn't running, so hours of the night are missing | Confirmed | C6 | Published |
| Wateen Age 2 to 3 years low | Zone minutes counted all day, not in activities; only the birth year is known; VO2 max reads high | First two confirmed, third see VO2 max | C7, then C8 | Published |

## 1. Steps, and saved strain

1. **Problem.** Wateen's saved average is about 6,800 a day; WHOOP's 30-day average is about 9,000.
2. **Evidence.** The band's own step counter gives 8,100 a day over the same days, and about 9,100 on days recorded at least
   90 %. Counting rules lose under 1 %. On 14 well-recorded days the saved record stopped between 0 and 12 hours before
   the day ended.
3. **Cause.** `BandInsights.compute` writes a `DaySummary` only for the current day. When the next sleep starts a new day, the
   old record is never written again, though more history arrives from the band. `WhoopTuningStore.recalculateDays` mends
   strain, recovery and calories only when the tuning changes, and says itself that steps "stay as they were".
   Android's `Today.kt` and `WhoopTuner.again` do the same. The day page recalculates from the records, so it is right;
   everything reading the saved record is not: trends, the week, Wateen Age, achievements, the Coach, and the strain
   part of sleep need.
4. **Correction (C1).** No new maths. When a day's records have changed since its record was saved, work the last few finished
   days out again with the formula already in use, steps included. Imported days, saved recoveries and days without records
   stay as they are. The original list is kept aside once. Code: `SavedDays.swift`, `SavedDays.kt`.
5. **Results, nothing fitted.** Same formula both ways, only the stopping differs:

| 14 days, band 90 % | Saved early | Whole day |
|---|---|---|
| Steps, 7-18 Dec (9 days) | 9,463 | 10,787 |
| Steps, 19-26 Dec (5 days) | 5,385 | 7,255 |
| Strain miss, 7-18 Dec | 1.13 | 0.38 |
| Strain miss, 19-26 Dec | 2.28 | **0.23** |
| Sleep need, effect of the stopped strain | 5 min low on average, up to 21 | none |

   **The app's own code on a backup** (28 December). Build 456 re-scored strain and calories once when it was installed, so the days
   in this backup already have those right (strain miss 0.19 on 14 days), and the repair changed only steps there: 8,007 to 9,500 on
   the well-recorded days, 6,773 to 8,081 on all. No recovery, strain or calorie value changed. The strain rows above
   are what the fault costs each day saved after that install. Four days went *down* by 34 to 742 steps: they had also
   counted steps from after midnight that belong to the day before; they now equal the band's counter within 0.5 %.
   **Same fault in Wateen Age, iPhone only:** each day's zone minutes were kept the first time they were worked out. 12 of 26 days were
   short by 10 minutes or more, 54 easy-zone minutes a day instead of 84. Android already followed late data. Fixed with C1, so
   Wateen Age and VO2 max can move a little on the iPhone.
6. **Untouched data.** To do on 28-31 December. Prediction, locked now: saved steps within 2 % of the counter's full-day
   total, saved strain within 0.4 on average on days recorded at least 90 %.

**Unknown:** WHOOP's steps for single days aren't in its export, so the step count itself has only been compared as a
30-day average, over a window that doesn't match exactly.

## 2. Strain on days with missing hours

1. **Problem.** Seven days with 23-42 % missing read 1.0 low on average, up to 2.3.
2. **Evidence.** 85 of 620 hours have no record at all. WHOOP's export has activities, naps and nights *inside* those
   hours, so the band was on. Records without a heart rate, the sign of a band taken off, come to under half an hour in all.
3. **Cause.** Wateen runs in listening mode (Benchmark, on by default) so that WHOOP keeps every night. It copies stored history
   only while the WHOOP app downloads it. If iOS isn't running Wateen then, WHOOP confirms the data, the band deletes it,
   and Wateen can't ask again. The log is empty for hours across the longest recent gap.
4. **Tested correction.** Count missing waking minutes at a typical rate, mixing the day's own rate and the usual one.
5. **Development** (real gap shapes laid over complete days): miss 1.95 to 0.63.
6. **Validation** (the seven real days, opened once): miss **1.04 to 1.36, worse**. **Rejected.** Real gaps are quieter than
   average waking time, and sleep inside a gap is invisible.

**C3, not a formula:** keep Wateen running when WHOOP is opened, and after WHOOP is no longer used turn listening mode off, so that
Wateen collects the history itself and nothing is lost. Never before the last WHOOP export.

**Why it wasn't running (28 December, `relaunch.py`).** iOS restarted Wateen for the band 421 times in the log. Yet 14 gaps, 23.4 of the 41 logged
hours, ended only with an ordinary opening, none with a restart by iOS. Apple's list (Technical Q&A QA1962) says iOS restarts an app it removed
or that crashed, but not one the user swiped closed or after Bluetooth was turned off. So the likely cause is Wateen being swiped closed, or a new build
being installed: strongly inferred, the log can't tell which. A background refresh task wouldn't help, iOS doesn't run those for a
swiped-closed app either (from general knowledge, not checked in Apple's text). In the other 32 gaps, 17.9 hours, Wateen was running; most are short, cause open.
What helps: leave Wateen in the background. Possible later, with approval: a notification when nothing has arrived for some hours.

**Risk to check:** a note in `UnlockWindow.swift` says firmware 50.43 and later hands over stored history for only about 45 days
after WHOOP's app last authorised it. The source isn't recorded and it hasn't been tested. If true, nights could lose
stages, HRV and steps some weeks after the subscription ends. Wateen must not get around such a lock.

## 3. VO2 max

1. **Problem.** 52 against 43.
2. **Evidence.** The calculation was taken apart with the app's own inputs. The activity part is 9.5 of 14.5 and moves the
   result by about 2. With no activity it is 49.7. Reaching 43 would need an impossible activity value.
3. **Cause.** The published formula (Nes 2011) is set by age, body mass index and resting heart rate. It was built on adults
   averaging about 48 years and its own error is 5.8, so this gap is 1.5 of its errors. WHOOP states 3.3-3.7 for its own
   estimate, from its own testing, and also uses signals from daily wear. Two smaller things: easy zone 1 minutes count as
   sweaty exercise (about +1.3), and 5 beats are added to a resting rate that has since become the sleeping median (about -0.8).
4. **Correction.** None proposed. WHOOP has shown one value, 43; any formula can be bent to one number.
   The app already takes WHOOP's number or a lab test as a reference and moves half the gap for one entry.
5-6. **Results.** None possible until there are several WHOOP values or a real fitness test.

## 4. Recovery, the large misses

1. **Problem.** Average miss 3.9 points, worst 11.
2. **Evidence.** The same formula was fed Wateen's inputs, WHOOP's, and one swapped at a time (17 mornings). Wateen's inputs 4.7,
   WHOOP's own 5.4. HRV alone from WHOOP 4.5; resting rate, breathing and sleep swapped alone don't help. Of the three worst mornings
   none is repaired by WHOOP's inputs (still 7-9 off).
3. **Best-supported cause.** The formula or its idea of "usual", not the measurements. Misses are also larger where the curve is
   steep, WHOOP 34-66 % (5.5 against 4.2).
4. **Correction.** None proposed. The best earlier alternative gained 0.8 points, give or take 1.8. Telling them apart needs roughly
   125-250 mornings with both numbers.

## 5. Sleep times and stages (C5)

1. **Problem.** Average miss on 21 nights: start 7.3 minutes, wake 4.4, time asleep 12.2, awake 8.6, light 16.5, deep 17.1, REM 7.9.
2. **Evidence.** 33 sleeps (21 nights, 12 naps) where WHOOP's export and the band's records cover the same time.
   - WHOOP's start is the end of the last movement before five minutes of complete stillness, on 30 of 33 within a minute, even while the heart rate is still high.
   - Its wake time is the end of the last such stretch on most nights.
   - Its deep minutes follow the minutes with a steady heart rate (correlation 0.96). Shuffling the signal removes the gain. Total sleep adds nothing after that.
3. **Cause.** Wateen waited for a low heart rate to start, counted a raised heart rate without movement as awake, and set deep minutes from total sleep.
4. **Correction.** `SleepAnalyzer.stillSleep`, see `docs/ALGORITHM_CHANGES.md`. HRV, resting rate, breathing and skin temperature keep the stretch they were checked on.
5. **Development and held-out results.** Every night here helped the idea along, so held out means the settings for a sleep were chosen without it.

| 33 sleeps, average miss in minutes | Before | Settings chosen without the sleep | Settings from earlier sleeps only |
|---|---|---|---|
| Start | 8.8 | 0.8 (gain 5.2 to 11.1) | 9.0 to 0.4 |
| Wake | 5.2 | 2.7 (gain 0.0 to 5.5) | 5.5 to 3.4 |
| Asleep | 12.3 | 6.4 (gain 2.2 to 10.0) | 13.9 to 7.1 |
| Deep | 18.0 | 9.0 (line only) | 20.1 to 11.3 (line only) |

6. **Untouched nights.** 28-31 December, to be opened once. Locked: start within 3 minutes on 90 % of sleeps, asleep within 15 on 85 %, average deep miss under 14.

**What it costs.** Recovery's miss went from 4.2 to 4.9 points on 20 mornings (0.05 to 1.40 worse at 95 %). With WHOOP's own sleep score put in, it is 4.4 with the old
sleep and 4.3 with the new one: the old sleep's errors partly cancelled the formula's own. Experimentally supported, on 20 mornings.

**Limits.** One wearer. The deep line (31.5 + 0.673 x) is fitted to that wearer: fitted on nights it misses naps by 16 minutes, and the other way round by 22. One nap ends 33 minutes
early under the plain rule. REM still can't show an unusual night. The 40 % share was picked with all sleeps in view; 50 % gives 4.8 minutes asleep instead of 4.3.
WHOOP itself agreed with a sleep lab on about 64 % of half-minutes, so part of what is left is WHOOP's own error.

## 6. Naps

1. **Problem.** 11 of 12 found, one false (two hours), one 44 minutes too long.
2. **Evidence.** In both, the band's own flag says "sleep" throughout, with almost no movement. The false nap's heart rate and movement sit
   in the middle of the real naps' range. The missed one was a five-hour evening sleep that Wateen
   counts as a main sleep.
3. **Cause.** Quiet rest looks like sleep to the band. What WHOOP used to reject it is unknown.
4. **Tested correction.** Ten steps in a minute end a nap.
5. **All naps:** the long one goes from 30 to 2 minutes late, but another real nap then ends 33 minutes early. **Rejected.**

## 7. Average heart rate

1. **Problem.** Wateen reads 0.9 low over days and 3.4 high over activities; highest heart rates match exactly.
2. **Evidence.** WHOOP's average is 0.967 (+-0.005) of the plain per-second mean over days and 0.965 (+-0.009) over activities.
   Wateen uses a harmonic mean of half-minutes, which is close for days by chance and wrong for activities.
3. **Cause.** Unknown. Fifteen other kinds of average fitted worse.
4. **Correction (C2).** Plain mean x 29/30.
5. **Development.** Days 1.02 to 0.19 (16), activities 3.36 to 0.69 (16). A factor taken from activities only gives 0.31 on days.
6. **Untouched data.** Locked prediction for 28-31 December: days within 0.5, activities within 1.0. Calories use an average-rate
   factor of their own, so they must be checked with it.

## 8. Days split in two (new, 28 December)

1. **Problem.** One day's calories are 1,000 low, by far the worst day.
2. **Evidence.** WHOOP ran a single 35-hour day there and lists the five-hour evening sleep inside it as a nap. Wateen started a new day at that
   sleep; its two days add up to 3,344 kcal, WHOOP's one to 3,364.
3. **Cause.** `TrackingDay` lets every saved sleep start a day. The sleep need already uses `MainSleep` (of two sleeps under 12 hours
   apart, the shorter is a nap). Confirmed in code and data, on one case.
4. **Correction (C4).** Use `MainSleep` for finished days too. Not built: it would remove a day already saved and shown, so it needs
   approval, and more than one case.

## Change history

| Date | Version | Change | Effect |
|---|---|---|---|
| 28 Dec 2026 | Build 456 | Baseline frozen | see `ALGORITHM_INVENTORY.md` |
| 28 Dec 2026 | Build 470 (29 Dec) | C1: finished days and the iPhone's zone minutes follow late band data. No formula changed | Steps 8,007 to 9,500 on well-recorded days; other saved values unchanged |
| 28 Dec 2026 | Build 470 (29 Dec) | C5: sleep start, end, awake and deep minutes from stillness and steady heart rate | Asleep 12.2 to 5.0 min, deep 17.1 to 8.1; HRV, resting rate, breathing and temperature unchanged; recovery 4.2 to 4.9 points |
| 29 Dec 2026 | Published by 31 Dec | C6: sleep runs through hours without records when the band says asleep on both sides and counted no steps | One night of 25: asleep 316 to 523 min (WHOOP 505); recovery on 22 mornings 4.8 points |
| 29 Dec 2026 | Published by 31 Dec | C7: Wateen Age counts zone minutes during activities only | About 600 to 81-95 a week (WHOOP 98); Wateen Age from 3.4 to 1.9 years under WHOOP's |
| 29 Dec 2026 | Published by 31 Dec | C8: Wateen Age on the method in WHOOP's white paper; weekly on Sunday; birth month and day | Years older +5.1 (WHOOP +5.1), with WHOOP's VO2 max typed in; four published people 0.68 to 0.55 years |
| 31 Dec 2026 | Build 486 (31 Dec) | Resting rate from the calmest 90 %; average heart rate x 29/30 (C2); recovery without the consistency part. See `REPORT_31_DEC_2026.md` | 0.56 to 0.35 bpm; activities 3.54 to 0.98 bpm; 4.87 to 4.43 points |

## 9. A sleep broken by two hours awake (new, 2 January)

1. **Problem.** WHOOP made one night of two parts with about two hours up between them and counted that time as awake. Wateen ended the night at the first part: about three hours short, the largest sleep miss so far.
2. **Cause.** A break over 20 minutes ends a sleep. The records are complete; nothing is missing.
3. **Correction.** None proposed. One case, and on another day WHOOP called a sleep after 2.5 hours a nap. Needs more cases, then approval.

## WHOOP Age habit by habit (one Healthspan page, week of 27 Dec 2026)

CONFIRMED on that page: the habits' years add up exactly to the gap shown (a plain sum), lean body mass left out when unknown. Its
scales: consistency 40-100 %, sleep 5-8 h, zones 1-3 0-3 h, zones 4-5 0-1 h, strength 0-2 h, steps 0-16,000, VO2 max 15-70, resting
heart rate 40-80. New WHOOP Age every Sunday.

C8 (29 Dec, branch) rebuilt Wateen Age on the method in WHOOP's own Healthspan white paper (2025): years = 10 x ln(risk), added up, and
the published points where a habit adds nothing. WHOOP does not publish its weights.

| Habit | WHOOP, years | Build 470, years | C8, years |
|---|---|---|---|
| Strength, none | +1.5 | +0.5 | +1.5 |
| VO2 max (WHOOP's number typed in) | +1.0 | -0.4 | +1.0 |
| Sleep consistency | +0.9 | +2.1 | +0.5 |
| Sleep, hours | +1.1 | +0.6 | +1.3 |
| Resting heart rate | +0.6 | +0.3 | +0.7 |
| Zones 1-3 | +0.1 | -0.7 | +0.1 |
| Zones 4-5 | +0.1 | +0.4 | +0.1 |
| Steps | -0.2 | +1.3 | -0.1 |
| **Together** | **+5.1** | - | **+5.1** (23 Dec +5.0) |

- **The "together" row is not a test.** Each weight is a study's hazard ratio scaled so the habit gives WHOOP's years on the 23 December page; the
  27 December page has nearly the same habits. It shows the method can reproduce the page, no more.
- The independent check: four people in the white paper's table 2, who had no part in the weights. Average miss 0.68 years before, 0.55 now
  (+6.3, -2.0, +8.7, -2.0 against WHOOP's +6.0, -1.6, +7.5, -1.6). Four people is few.
- Without WHOOP's VO2 max typed in, Wateen's own estimate reads higher and the gap is +3.1 to +3.2, two years short.
- Consistency differs because the two apps' consistency differs, not the formula. With the WHOOP export also loaded the gap is +5.4 to +5.5.
- Evidence: years = 10 ln(risk), the plain sum, the neutral points, Sunday updates and 6 months / 30 days are CONFIRMED (white paper and page).
  Weights are EXPERIMENTALLY SUPPORTED for one person. The shape of strength above 40 minutes follows a page drawn in the paper: HYPOTHESIS.
- Wateen Age's list of strength activities follows WHOOP's. The Strain page has its own, wider list (boxing, climbing); left as it is.
