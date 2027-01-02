# Wateen algorithm changes

Health-calculation changes are logged here with the evidence behind them.
Whoop is a reference, not the ground truth; Mazen's own account wins (for
example his 4:49 wake time on night 1). Each change is small and kept to
WateenCore so it can be checked again by the Lab > Scores bake-off once 8+
paired nights exist.

## 6 Dec 2026: Whoop-like scoring pass

Evidence: /mnt/project-files/testing/whoop-vs-wateen-log.md and
night-1-findings.md (nights of 1, 3 and 5 Dec 2026, Whoop / Wateen).

| Metric | Before | Now | Why |
|---|---|---|---|
| Deep sleep | HR <= 30th pct AND epoch RMSSD >= median AND first 70 % of night | 5-min smoothed HR < 45th pct (30th in the last 40 % of the night), steady HR (5-min SD < 4), vetoed only by clearly low HRV (< 60 % of median) | Whoop 2:06 / 2:56 / 1:51 vs Wateen 0:36 / 1:57 / 0:32; light absorbed the difference. The AND with a noisy 30 s RMSSD halved deep. |
| Resting HR | Mean of the calmest third of 5-min windows | Mean HR in deep sleep, last deep stretch counted twice (fallback: calmest third) | Whoop 61 / 65 / 62 vs Wateen 57 / 60 / 60. Whoop takes its recovery reading in the last slow-wave period. |
| Strain | 21 x (1 - e^(-TRIMP/110)) | 4.6 x ln(1 + TRIMP/10), max 21 (also used by the strain planner and live workout, which still had /250) | Whoop calls strain logarithmic. Same loads: Whoop 4.5 / 9.1 / 4.7, old 1.5 / 4.8 / 2.7, new 4.8 / 9.3 / 4.2. |
| Sleep debt | Sum of shortfalls over N nights | Shortfall x 1/2 last night, 1/4 the night before, 1/8 ... | 5-6 Dec: Whoop 2:02 = half of 8:01 - 3:56. Old sum read 7h 25m. |
| Sleep regularity | Bed/wake clock distance, 0 % after a 2 h shift, needed 2 earlier nights | Overlap / union of the sleep windows by clock time vs each of the last 4 nights, needs 1 | Whoop consistency 25 % on 3-4 Dec (this gives 23-26 %), 48 % on 5-6 Dec (about 40 %); old rule gave 0 %. |
| Skin temp baseline | Mean of any nights (1 night gave 0.0°) | Needs 3 nights with band temperature; live-only nights excluded | 5-6 Dec showed 0.0°; Whoop shows nothing while calibrating. |

Not changed: recovery formula (45 % Whoop vs 54 % Wateen on one night with
HRV equal; one point is too few to retune, and the resting-HR and sleep fixes
above feed into it), HRV, breathing rate, sleep need, sleep detection.

Fit to 3-4 nights only: re-check every number above against new nights, and
let the bake-off pick between versions once it has held-out nights.

## 12 Dec 2026: second pass, from Whoop's weekly trends (1-7 Dec)

| Metric | Before | Now | Evidence |
|---|---|---|---|
| Sleep debt | 1/2, 1/4, 1/8 of recent shortfalls | Half of last night's shortfall only | Whoop debt 2:06, 2:07, 0:00, 0:00, 2:02, 2:06 = half of each night's shortfall (4:12, 4:13, 0, 0, 4:05, 4:12); no carry-over. |
| Sleep need | base + strain + 1/3 of 3-night shortfall (max 1.5 h), rounded to 15 min | base + strain + full debt, to the minute | Whoop 7 Dec: 7:45 + 0:07 + 2:02 - 1:17 naps = 8:37. |
| Sleep performance | 0.50 hours + 0.25 consistency + 0.25 efficiency | 0.55 / 0.30 / 0.15 | Whoop 76, 80, 53, 59 on 4-7 Dec; new weights give 77, 83, 56, 60 from Whoop's own parts; old gave 80, 86, 61, 64. |
| Deep sleep thresholds | 45th / 30th percentile | 55th / 40th | 7 Dec: Wateen deep 1:13 (24 %), light 2:42; Whoop 1:48 (39 %), 1:42. |
| Wake events | awake bouts of 2+ min | every awake bout after sleep onset | Whoop 5 events in 3 min awake (2 Dec), 7 in 21 min (7 Dec); Wateen showed 0. |
| Recovery HRV spread floor | ln RMSSD SD >= 0.05 | >= 0.10 | 7 Dec: HRV 49 vs 55 cost 16 points (Wateen 29 %, Whoop 39 % with HRV 48 vs 54). |

Not changed: strain. Wateen now reads high on full days (12.0 vs 9.2 on 7 Dec,
17.9 vs 11.2 on 5 Dec) but low on mornings. The likely cause is that sitting
heart rate all day adds load that Whoop doesn't count; fixing that needs the
real heart-rate data (a Wateen backup), not more guessing from screenshots.
Resting HR still reads 2-3 bpm under Whoop (61 vs 64); more deep sleep should
lift it a little.

## 12 Dec 2026: third pass, fitted on Mazen's real band data

Source: Mazen's Wateen backup of 12 Dec (band history 1-12 Dec, about
712,000 one-second records with motion and beat-to-beat data) and the Whoop
export inside it (11 nights, 6 naps, 6 workouts). Wateen's analysis was
re-run in Python on the raw records and compared with Whoop night by night.
9 nights had enough band data; 5 full days and 5 workouts for strain.

| Metric | Before | Now | Result on Mazen's data |
|---|---|---|---|
| Sleep stages | deep under 55th / 40th pct, swing < 4, REM swing >= 2.5 | deep under 40th / 30th pct, swing < 6, REM swing >= 1.5 | Average bias deep -1, light 0, REM 0 min (was deep +21, REM -18). Per-night error still about 20 min per stage; leave-one-out says the fit is not much better than that, so don't tune further on stages without more nights. |
| Resting HR | mean HR in deep sleep (last deep stretch x2) | median HR while asleep | 0.3 bpm high on average, max 1.5 off (deep mean was 2.4 low). |
| Strain curve | 4.6 x ln(1 + TRIMP/10) | 2.7 x ln(1 + TRIMP/2) | 10 points (Whoop 4.2-13.9) within 0.35 on average; old curve read about 2 high on full days. Untested above Whoop ~14 (no zone 4-5 time). |
| Naps | up to 3 h in bed | up to 4 h | The 8 Dec nap (2:39 asleep, 3:03 still) is now found; all 5 naps with data matched Whoop within 5 min. |
| Recovery | 0.55 HRV / 0.25 RHR / 0.20 sleep, floors 0.10 / 1 bpm | 0.40 / 0.10 / 0.35, floors 0.10 / 3 bpm | Using Whoop's own HRV, RHR and sleep, mean miss 6 points over 8 scored nights (was 13). Leave-one-out about 10, so expect 5-10. |

Note: the app counts day strain from waking; Whoop's cycle starts at sleep
onset. Sleep adds little load, so this is a small difference.

## 12 Dec 2026: fourth pass, full audit with held-out testing

Mazen asked for a complete audit of every algorithm against Whoop. Each
metric was recomputed from the raw band records of his backup (9 nights, 5
full Whoop cycles, 5 workouts) with an exact Python port of the Swift code,
and compared with his Whoop export on identical windows. Anything with a
fitted constant was tested leave-one-out (fit on all nights but one, score
the one left out, repeat). Every change is tagged:
**Verified** = Whoop's own published method; **Science** = a published,
standard method with no fitted constant; **Fitted** = constants read off
Whoop's numbers, with the held-out error given.

| Metric | Before | Now | Tag | Held-out result (average miss) |
|---|---|---|---|---|
| Recovery inputs and weights | HRV 0.40, RHR 0.10, hours vs need 0.35 | HRV 0.30, RHR 0.30, breathing 0.30, sleep performance 0.50; SD floors 0.15 / 2 bpm / 0.3 | Inputs verified (Whoop: HRV, RHR, sleep performance, respiratory rate), weights fitted | End to end on Wateen's own measurements: 3.9 points (was 9.2). On Whoop's inputs: 3.6. |
| Deep sleep | smoothed HR under 40th / 30th pct | smoothed ln RMSSD >= 60th pct with smoothed HR under the median; HR rule without R-R | Science (vagal signature of slow-wave sleep), 2 cut-offs fitted | Deep 21 -> 16 min, light 30 -> 23 min per night; all 3 stages leave-one-out 78 -> 50 min. |
| Respiratory rate | bake-off only | stored on every night (RSA peaks, median of 5-min blocks) | Science, no fitted constant | 0.4 /min, never over 0.6. |
| Sleep need, strain part | 3 min per strain point over 10 | 0.967 x e^(0.2486 x strain) min | Fitted from Whoop's need | 0.4 min (was 13.5 min, every night low). |
| Sleep debt | half of last night's shortfall vs the baseline | vs last night's full need (base + strain + carried debt - naps), chained over 4 nights | Fitted (rule) | Exact on 8 of 10 nights given Whoop's need; 2 nights 20-22 min under, unexplained. Was up to 51 min under. |
| Sleep consistency | overlap of night windows | naps count as sleep in each day's window | Science (SRI idea), no fitted constant | 4.6 points end to end (was 7.6, +6 bias gone). |
| HR zones | 50 / 60 / 70 / 80 / 90 % of reserve | 40 / 60 / 70 / 80 / 90 % | Verified (Whoop's published zones) | Zone minutes on 5 workouts: 26 of 95 min off (was 49). |
| Max HR (day, workout) | highest 30-s mean | highest single reading | Verified against Whoop's numbers | Exact on all 10 (was 7-22 bpm low). |
| Average HR | mean of readings | beats / time (harmonic mean) | Science | Day: 0.6 bpm (was 3.3). Workouts still 3 bpm high, not explained. |
| Bake-off | debt used the old 3-night rule | same debt as the app | Fix | - |

Unchanged, already close (held-out where fitted): resting HR 0.5 bpm, HRV
1.4 ms, skin temperature 0.1 C, strain 0.3 (leave-one-out), sleep time 12 min,
calories 6 %. Open: stage error per night is still 16-23 min; the Whoop
zone minutes fit best with a max HR near 190, not the 198 that Mazen's age
gives (his Whoop profile may hold a different birth year); workout average
HR 3 bpm high; two sleep-debt nights. The full audit, with the method
sources, is in the project files (testing/algorithm-audit).

## 13 Dec 2026: combined with the tuning branch

The two sessions' work was combined. The formulas above stay as they are.
Added on top:

| What | How | Why |
|---|---|---|
| Tuning to each Whoop export | Each time a Whoop export is imported, the strain curve's k and c, the four recovery weights, the three sleep-score weights and the baseline sleep need are fitted again to that export (`WhoopTuning`). Each fit is pulled toward the values above, needs enough data (6 strain points, 8 mornings, 7 nights, 3 nights) and is kept only when it reads closer to Whoop than the values above. Saved band days are then worked out again with the new numbers. | Approved by Mazen. Whoop's formulas are not public; this keeps Wateen's numbers following his own Whoop as more data arrives. |
| Night end | The night ends at the last real wake-up: under 15 minutes of still time after 15+ minutes awake doesn't stretch it. | 13 Dec: Wateen ended the night at 11:55, Whoop at 11:07; now 11:10. Nights 2-12 Dec unchanged. |
| Each night's own need | Last night's sleep % and recovery, and every past day's, are scored against that night's own need (baseline + the day before's strain + debt chained over the nights before - naps), not tonight's. | Whoop scores sleep performance against the need of the night being scored. |
| Saved nights' resting HR | Saved band nights get the sleep median once, worked out again from their records (old value kept as `effortHR`, unused). Strain, zones, calories and activities use the same median, which the strain curve was fitted on. | Approved by Mazen. Without it, older nights kept the deep-sleep mean and the baseline mixed the two. |
| Activity detection | The stricter rules (50 % of reserve, rests up to 3 min, bouts 8 min apart joined, 12 min minimum). | The looser rules found 96 activities over 1-13 Dec where Whoop found 13 (approved). |

## 13 Dec 2026 (evening): debt limit, breathing history, live stress

| What | Change | Why |
|---|---|---|
| Sleep debt | At most 2 h 07 m carried into a night. | Whoop's export read 126-127 min after every short night (2-13 Dec), even where half the shortfall was 2 h 45 m. 13 Dec: Wateen 3:01, Whoop 2:07. |
| Breathing history | Once: breathing rate worked out for saved band nights from their records; Whoop nights take Whoop's number. | Recovery compares breathing with your usual, but older nights had none, so the term dropped out (13 Dec: about 8 points, Wateen 54 vs Whoop 70). |
| Stress | Scored in every 5-minute window with heart rate, moving or not (moving windows marked, left out of alerts); Home and the Stress page add a fresh reading every minute / 30 s. The dial's time is when the reading was taken. | Whoop's line runs through the whole day and its dial is live; Wateen's showed gaps while you moved and a reading hours old. |

## 13 Dec 2026 (night): stress every minute

| What | Change | Why |
|---|---|---|
| Stress | A reading every minute, each over the 5 minutes ending with it (same formula, same 5-minute look-back). Minutes in each level count one minute per reading. | Whoop's line has a reading every minute (screen recording, 13 Dec); Wateen's moved in 5-minute steps. |
| High-stress buzz | Still readings of the last 5 minutes must all be 2 or more (a missing minute is fine). | With the 5-minute look-back this is the same 10 minutes of high stress as the old two 5-minute windows. |

## 14 Dec 2026: stress no longer reads high all day

| What | Change | Why |
|---|---|---|
| Stress | Heart rate counts one point per 21 bpm above resting (0.8 of that while moving); HRV counts only where it sits below your usual *awake* level (sleeping baseline minus 0.5 on the log scale), at half weight; no beat-to-beat data means heart rate alone (it used to count heart rate twice). | Awake HRV is always lower than sleeping HRV, so comparing them read high most of the day (14 Dec: Wateen 2:26 high, 1:29 medium; WHOOP 1:19 high, 3:00 medium). Fitted to WHOOP's 12 readings in the 13 Dec recording (mean miss 0.3) and its day split; sleep now sits a little above 0 as WHOOP's does. |

## 14 Dec 2026 (later): stress fitted to WHOOP minute by minute

| What | Change | Why |
|---|---|---|
| Stress | Every minute, over the 5 minutes before it: 0.5 + (heart rate − resting) / 30 + (usual ln RMSSD − ln RMSSD now); without beat-to-beat data 0.5 + (heart rate − resting) / 33; kept between 0 and 3. One formula asleep, awake, still or moving (no lower reading while moving, no awake allowance). | WHOOP's stress values were read off Mazen's two screen recordings of its stress line, every minute the finger passed (about 1,000 readings, 13 Dec 01:46 to 14 Dec 11:34; the two recordings agree exactly where they overlap). Fitted on 13 Dec (630 minutes), checked on 14 Dec, which the fit never saw (153 minutes). Typical miss per minute: 0.59 before, 0.21 now on 14 Dec (0.42 to 0.19 on 13 Dec). The minute's level matched WHOOP 59 % of the time before and 80 % now. Time in each level, 13 Dec: WHOOP 10:44 low / 10:05 medium / 2:54 high; before 14:42 / 7:38 / 1:20; now 9:05 / 11:44 / 2:51. 14 Dec to 11:34: WHOOP 4:24 / 3:16 / 1:37; before 6:17 / 1:55 / 0:39; now 3:59 / 3:48 / 1:04. Tried and left out because they did not help on the unseen day: a lag, smoothing, holding the last HRV, a steps term, separate numbers while moving. |

## 14 Dec 2026 (night): strain back to Wateen's own, breathing on WHOOP's scale, skin temperature range

Approved by Mazen ("Yes do all three").

| What | Change | Why |
|---|---|---|
| Day strain | Always Wateen's own (Banister TRIMP, 2.7 × ln(1 + TRIMP / 2), tuned to the Whoop export). The Lab scoreboard still scores the other versions but no longer switches day strain by itself; only a version picked by hand in the Lab replaces it. Saved days are worked out again once (tuning method 4). | The scoreboard had picked an Edwards version on % of max heart rate. Against WHOOP on full days 2-11 Dec it read 1.9 high on average and never low, and it climbed fast in the morning (14 Dec: WHOOP 7.7, Wateen 11.7 in the morning). Wateen's own was 0.9 off on full days and about 0.3 on workouts. |
| Breathing rate shown | The band's breathing rate + 0.45 /min wherever it is shown (Health Monitor, Sleep, Trends, Recovery rows, Coach). Fitted again after each Whoop import: the median gap on nights with both, to 0.05, within ±1.5, at least 3 nights. Saved values are not changed; the shift is added when they are read. Nothing is added if the Lab's breathing version is itself calibrated to Whoop. | On the 10 nights with both (2-13 Dec) the band read lower on 9: median gap 0.46 /min, 8 of 10 nights 0.3-0.6. 14 Dec: band 16.7, WHOOP 17.1. |
| Recovery | Unchanged: it compares the band's breathing with the band's own usual. | Checked on the 8 past days with both: shifting the breathing that recovery uses made recovery further from WHOOP's (about 3.6 points off on average now, 5.1 with the shift), because the shift moved only the two Whoop-imported nights' share of the usual. The 14 Dec gap (57 vs 50) is not from breathing: WHOOP also saw breathing well below usual (17.1 vs about 18). |
| Skin temperature range | Health Monitor's range is the middle half of your nights widened by 0.15 °C each side. Every vital is now judged in range or not as it is shown (whole numbers; tenths for breathing and skin temperature). | 14 Dec: both read +0.4; WHOOP's range was −0.1 to +0.4 (in range), Wateen's ended at +0.3 (flagged high). WHOOP measures it from a longer history, which put its range about 0.15 °C higher than Wateen's on the same nights. A reading of 67 could also be flagged above a range that showed "63 - 67". |

## 15 Dec 2026: sleep % shaped like WHOOP's, naps in the sleep debt chain

Approved by Mazen ("Do them"). Checked on his 11 nights with WHOOP (2-14 Dec), from his Wateen backup and WHOOP export of 14-15 Dec.

| What | Change | Why |
|---|---|---|
| Sleep % | 0.78 × min(100, hours vs. need / 0.76). Consistency and efficiency are still worked out and shown, but by default no longer move the score. Re-tuned after each WHOOP import (where hours count as full, and the weights of hours, consistency and efficiency), kept only when 0.5 closer than the standard. A tuning saved before this keeps the old shape until it is tuned again (tuning method 4 re-tunes on the next launch). | WHOOP's own numbers: its sleep % followed hours against need and stopped near 78 % once about three quarters of the need was slept (full nights 76, 78, 80 %); consistency and efficiency barely moved it. On WHOOP's own numbers the new shape is 2.1 points off, the old 0.55 / 0.30 / 0.15 split 4.1 (3.7 as tuned). On the band's numbers with Wateen's own need (and the nap fix below): 3.2 points off, was 6.0 (11 Dec: 55 → 70, WHOOP 71). WHOOP's sleep % matched deep + REM against need even better (within 1.3), but the band's deep + REM is about 30 min a night off WHOOP's, which made it no better than now. |
| Sleep need: debt chain | Naps between the last 4 nights come off each night's need in the debt chain, never more than an hour under the baseline (as tonight's nap already did). | Without them, Wateen thought you were further behind: 11 Dec need 9:38, WHOOP 8:15 (debt 1:13 vs 0). Average miss against WHOOP's need 28 min before, 12 min after. |
| Recovery | Unchanged formula; it now uses the new sleep %. | Tried and left out, each tested against WHOOP's recovery on 6-14 Dec: re-fitting the weights (dropped resting heart rate entirely, too few days to trust), WHOOP's history as the baseline, shorter baselines, other SD floors, breathing shifted / capped / only counted when faster, skin temperature, yesterday's strain, deep + REM. WHOOP's own numbers through Wateen's formula are 3.2 points from WHOOP's recovery, so the formula is close; the rest is day-to-day noise in the band's readings, mostly breathing rate. With the new sleep % recovery was about 4.8 points off on those days, 4.3 before: within noise on 9 days. To look at again with 3+ weeks of data. |

## 19 Dec 2026: sleep split by the band's "up" flag, activity minimum, calories

Mazen: "I dont know what whoop did but am gonna give you both exports and you judge", then
"Do improvements on the algorithm". Checked on his Wateen backup and WHOOP export of 19 Dec
(band records 1-19 Dec; 15 WHOOP nights with band data, 10 full cycles, 14 WHOOP activities).

| What | Change | Why |
|---|---|---|
| Sleep detection | The band's "up" flag with a still wrist (under 0.03 g) and a sleeping heart rate keeps a sleep going; after it, the sleep grows again only once 10 minutes of sleep follow. In staging such epochs count as asleep. | 19 Dec: the flag came for an hour (8:45-9:45 PM, HR 59-63, 0.007-0.02 g) in a 5:25 PM-11:20 PM sleep, which split it; Wateen kept the 3:46-7:29 AM sleep as the night and showed the evening as a nap, so recovery stayed at 28 % where WHOOP said 85 %. Now 5:19-11:22 PM (WHOOP 5:25-11:20). Across the 18 nights the flag in sleep came with a median 0.007 g, awake with 0.08 g; no other night changed. |
| Activities found by themselves | Need a TRIMP of 10 (about 4.8 strain), besides the 12 minutes at half of reserve. | Replayed 2-19 Dec against WHOOP's activity list: every WHOOP activity Wateen found had 10.6 or more; 4 of the 9 Wateen found that WHOOP never logged were under 10 (walking about at just over half of reserve for 13-15 min, e.g. 19 Dec 9:02 AM at 9.3). None of WHOOP's are lost. |
| Calories | Heart-rate reserve counts as work from 25 % (fully from 50 %), was 20 % (45 %). | On the 10 full WHOOP cycles (band on 94 %+ of the time) Wateen read 23 % high every day (16-34 %), 10 % high after calibrating to his WHOOP workouts. Now 4 % (0-15 %), 2 % calibrated; the workouts still land on WHOOP's numbers (calibration 0.90). Saved days keep their calories, as before. |
| Sleep stages | Unchanged. | Tested the awake heart-rate limit (night median + 8 to + 18) and the deep-sleep cut-offs. +12 and a 60th-percentile calm cut-off removed the averages' bias within WHOOP's windows (stage miss 63 to 58 min a night), but with Wateen's own sleep window asleep time moved 6 min high and deep sleep's per-night miss grew (19 to 21 min). No clear gain. |
| Recovery | Unchanged. | On WHOOP's own inputs Wateen's formula is 5.1 points from WHOOP's recovery over 15 days. Refitted weights: 7.1 on held-out days; a stretched or S-shaped scale: 4.5-6.3. 14 and 16 Dec had nearly the same inputs (HRV, resting HR, breathing, sleep %) and WHOOP said 50 % and 77 %, so part of WHOOP's number comes from something the band doesn't report. To look at again with more weeks. |

## 19 Dec 2026 (later): heart rate variability, sleep start, day strain

Mazen: "Improve the algorithm using the data i gave you and the previous datas. I want it to
be as close as possible to whoops data". Every number in his WHOOP export was compared with
Wateen's, worked out again from the band's records (1-19 Dec). A change was kept only where it
was closer to WHOOP on nights or days it was not fitted on.

| What | Change | Before → after (average miss against WHOOP) |
|---|---|---|
| Heart rate variability | RMSSD of each 5-minute stretch of light or deep sleep (8 of 10 epochs), averaged on the log scale; under 3 stretches keeps the pooled RMSSD. No fitted constant. | 1.7 → 1.2 ms over 15 nights; largest miss 8 → 3 ms (19 Dec: 53 → 58, WHOOP 61). Window length 3-10 min gave 1.1-1.4, so the choice isn't fragile. |
| Sleep start | 5 minutes before the first 10 minutes of unbroken sleep (lying awake before that is left out). | Start 11 → 6 min; time in bed 15 → 8 min (bias +10 → +0.5); time asleep 10 min either way. |
| Day strain | Minutes under 25 % of heart-rate reserve add nothing; curve 3.1 × ln(1 + TRIMP / 3) (was 2.7 × ln(1 + TRIMP / 2), every minute). Saved days are worked out again; the per-export tuning runs again (method 5). | Held out (each day or activity scored with a curve fitted on the rest): days 0.96 → 0.55, activities 0.28 → 0.26. 12 Dec: 14.8 → 15.3 (WHOOP 17.9); 9 Dec: 13.4 → 12.9 (12.1). A 30 % floor fitted days better (0.32) but activities worse (0.42). |
| Already close, unchanged | Resting HR 0.6 bpm, skin temperature 0.13 °C, time asleep 10 min, sleep end 5.5 min. | - |

## 19 Dec 2026 (night): deep, REM and light shaped like WHOOP's

Mazen: "Make deep and light sleep closer to whoop".

| What | Change | Average miss against WHOOP per night |
|---|---|---|
| Stage minutes | Deep = 47 + 0.235 × minutes asleep, REM = −28 + 0.319 × minutes asleep, light the rest (fitted on his 18 WHOOP nights, 2-19 Dec 2026). The band's signal places them: deep on the calmest, most vagal, earliest stretches; REM on the liveliest later ones (rarely in the first hour). Awake time is the band's. HRV, resting HR and breathing keep the band's own stages. Saved nights keep their stages. | Each night scored with the lines fitted on the other nights: deep 19 → 18 min, REM 11 → 8.5, light 24 → 16 (all three 54 → 42). WHOOP's deep sleep moved with the night's length (short nights mostly deep) far more than with anything the band measured: a constant share of the night already did better on light (18) than the band's own stages (24), and letting the band's stage minutes pull on the lines made them worse. |

## 20 Dec 2026: an evening sleep that began before 6 PM

After midnight the app looks for last night's sleep from 6 PM the day before, so a sleep
that began earlier was cut at 6 PM. On 19 Dec WHOOP had 5:25-11:20 PM (5:41 asleep) and
Wateen showed 6:00-11:21 PM (5:01): sleep 65 % vs 76 %, recovery 61 vs 85. When the sleep
found starts at the window's edge, the app now reads up to 6 more hours back and keeps the
whole sleep (the band data gives 5:19-11:22 PM for that night). Nothing else changes.

## 20 Dec 2026 (later): recovery curve, sleep need, naps, end of the night

Checked on Mazen's band data and WHOOP export, 2-20 Dec 2026 (16 scored days).

- **Recovery** is now an S-curve of the same blend, 100 / (1 + e^-(0.35 + 0.9 z)), in place
  of the straight line 55 + 20 z. A normal day reads 59. Wateen's own measurements came 6.0
  points from WHOOP's recovery on average (7.3 with the line; 5.8 with the curve fitted with
  each day held out), WHOOP's own inputs 4.9 (5.4). Refitting the four weights did not help
  on held-out days, so they stay. The per-person tuning fits its weights on the same curve.
- **Sleep need**: no floor an hour under the baseline (WHOOP's need was 4:19 after a 4-hour
  nap on 19 Dec; Wateen's floor said 6:45), and 0.8 of each night's shortfall carried as debt
  (was 0.5). With WHOOP's naps, need came 17 min from WHOOP's on held-out nights (31 before);
  with the naps Wateen finds, 39 (49).
- **Naps**: up to 4.5 h in bed (WHOOP's 19 Dec nap ran 3:43-7:55 AM), and every nap between
  two nights, not just the longest; extra ones need 45 minutes asleep. Nap minutes came 26 min
  from WHOOP's per gap, 48 before.
- **End of the night**: after a 15-minute wake, under 20 minutes of dozing (was 15) no longer
  keeps the night going. 20 Dec ended at 11:19 PM, WHOOP 10:37; now 10:44. End 5.5 min from
  WHOOP's on average (7.7); no other night changed.
- Checked and left as they are: deep/REM targets (refit no better held out), HRV (1.2 ms),
  resting HR (0.6 bpm), day strain (0.6 held out), activity strain (0.3), calories (4 %).

Last night (20 Dec) end to end: sleep % about 64 (WHOOP 63, Wateen showed 54); recovery about
36 (WHOOP 51, Wateen showed 28). The rest is breathing: the band read 0.2 above WHOOP where it
usually reads 0.3 below, which takes 8 points off.

## 21 Dec 2026: steadier breathing, sleep score S-curve (approved by Mazen)

Checked on Mazen's band data and WHOOP export, 2-20 Dec 2026 (16 band nights, 14 with
Wateen's own sleep score and recovery end to end). Background: a review of what is public
about WHOOP's formulas (its support pages, patents, and outside attempts such as the
whoop-formulas project) found no published weights; the outside copies all use an S-curve
around HRV against your own normal.

- **Breathing rate**: each 5-minute block of R-R now has a 5-beat moving mean taken off (was
  7) and counts bumps over 3 ms (was 2). Night to night it followed WHOOP's breathing within
  0.13 a minute on nights it wasn't tuned on (0.28 before). It reads about half a breath above
  WHOOP's, so 0.5 is taken off where it is measured: the band's numbers sit on WHOOP's scale,
  next to nights imported from WHOOP, and the screens no longer add the 0.45 offset (a fit
  from the person's own export still can). Saved band nights are worked out again once from
  their records (BandStore.migrateBreathingSteady); a night whose records are gone moves by
  the offset the screens added before.
- **Sleep score**: 71 / (1 + e^(-8.35 (share - 0.449))) + 0.19 consistency + 0.37 efficiency
  - 33.8, where share is asleep / need capped at 1 (shape and numbers from
  github.com/majcheradam/whoop-formulas, MIT licence). On WHOOP's own parts it read 1.2 points
  from WHOOP's sleep % on nights with a consistency (the old 0.78 x min(100, hours / 0.76):
  2.5); from the band's parts 4.0 (4.9). It is no longer fitted per person.
- **Recovery** from the band, both together: 5.3 points from WHOOP on average (6.1 before).
  With WHOOP's exact HRV, resting HR and breathing it would be 4.9, so most of what can be
  closed from the band's side is closed. Tried and left out: comparing HRV with both the last
  week and the last month, a one-sided breathing penalty, a steeper rise above baseline, and
  refitting the weights (6.4 on held-out days).

20 Dec stays the hard day: about 40 (WHOOP 51). Even WHOOP's own inputs give about 43 with
Wateen's formula; the rest is WHOOP's unpublished formula.

## Long naps, naps shown too early, short walks, skin temperature range (tuning method 8)

22 Dec 2026. On the work branch, not published until Mazen says so. Checked with
`Tools/analysis/scorecard.py` on 16 band nights with a WHOOP score (2-21 Dec 2026).

- **Night or nap**: of two sleeps under 12 hours apart, the shorter counts as a nap for the sleep
  need (`MainSleep`). Any limit from 9.6 to 14 h gives WHOOP's own labels. Saved nights don't change.
- **Naps**: only where the band sent movement, 45 minutes asleep or more, shown once 15 minutes of
  band history follow. A live beat has no movement and used to read as lying still. Cost: a real nap
  under 45 minutes isn't counted, and a band that only streams heart rate gives no naps.
- **Activities**: a session under 30 minutes is split at quiet stretches (4 minutes under 40 % of
  reserve and 15 steps a minute); only parts that count alone are kept. Tuned on one confirmed
  example. Day strain is unchanged.
- **Walking** from 80 steps a minute (was 95).
- **Skin temperature** is high only past the night-to-night SD too. Few readings to go on.

Most of the gain comes from one day; no night got worse.

Evidence (Mazen allowed these day notes in the repo on 22 Dec 2026; raw backups and exports stay out):

- **Night or nap**: he slept 5:22-10:37 PM on 20 Dec and again from 4:25 AM on 21 Dec. WHOOP's export has
  the evening as a nap, debt 0 and a need of 3:16; Wateen asked for 9:58 with 2:07 of debt. The rule gives
  WHOOP's label for all 31 sleeps. 21 Dec: sleep 57 -> 77 (WHOOP 76), recovery about 50 -> 65 (WHOOP 77;
  WHOOP's own inputs give 67 with Wateen's formula).
- **Naps**: awake on his bed, 21 Dec 7:17-7:50 PM showed as a nap. Records replayed in arrival order: false
  naps shown at some point 8 -> 1, all 8 WHOOP naps with band data kept. The one left is 10 Dec,
  11:56 AM-2:04 PM, which looks like sleep in every signal.
- **Activities**: walk to the mosque, prayer, walk back on 21 Dec, 3:11-3:32 PM (the confirmed example) goes,
  and 16 Dec 7:13 PM; none of WHOOP's are lost, the same from 38 to 43 % of reserve. Not in WHOOP: 7 -> 5.
- **Skin temperature**: 21 Dec +0.5 read High over +0.3, in range on WHOOP; 14 Dec (in range) and 19 Dec
  (very elevated) stay as WHOOP had them.
- **Average distance from WHOOP**: need 60 -> 36 min, sleep % 5.9 -> 4.5, recovery 6.6 -> 5.4. Without
  21 Dec: need 37 -> 36, sleep % 5.0 -> 4.8, recovery 5.1 -> 4.9.

## Sleep need right after a WHOOP import (tuning method 9)

23 Dec 2026, approved by Mazen ("Yes add the fix to both apps").

- **What**: for days the band recorded nothing, sleep need uses the import's naps and day strain. Before,
  both were left out, so the sleep debt came out too high on the first nights.
- **How it was tested**: his WHOOP history up to a day imported into an empty app, the band put on for the
  next night only, 14 mornings (7-21 Dec 2026), each compared with WHOOP's number for it. Run in the Kotlin
  port of the same code.
- **First morning, average distance from WHOOP**: need 94 -> 28 min, sleep % 6.9 -> 2.2, recovery 9.9 -> 6.1,
  recovery colour right 9 -> 12 of 14.
- **After two nights with the band**: recovery 5.4 -> 6.0, sleep % 5.5 -> 6.1, need 36 -> 41 min: slightly worse.
- **Limits**: one person, about 20 days of WHOOP history. A long history wasn't tested on real data.

## 23 Dec 2026: bedtime from tonight's real sleep need (approved by Mazen)

The sleep planner, its reminder, the alarm's Sleep goal mode and the band's quiet hours counted
bedtime from the fixed sleep need in Settings. WHOOP counts it from tonight's need: the baseline,
plus today's strain, plus the sleep debt, minus naps. Wateen already worked that number out
(NightNeed, SleepNeed) but only showed it.

Tested before changing anything, on 18 nights of his WHOOP export with WHOOP's own strain, debt
and naps as inputs, each night left out in turn: the fixed need missed WHOOP's by 72 minutes on
average (worst 294), the full sum by 10 (worst 26), closer on 16 of 18 nights. On the second half
alone, untouched: 121 against 23. With Wateen's own measurements as inputs the miss is larger,
about 39 minutes.

- Goal share is taken from tonight's need: Peak 100%, Perform 85%, Get by 70%.
- The need follows the day until bedtime, then stays as it is until the wake time, so a night
  still being recorded can't move the alarm. An early night still going doesn't count as a nap.
- With no sleep from the band in the last 30 hours, the fixed need is used as before.
- Same rules on both phones: TonightNeed.swift and TonightNeed.kt, with the same tests.

## 24 Dec 2026: Health Monitor says "near" as WHOOP does

Asked for by Mazen, with both apps' Health Monitor side by side. WHOOP keeps a green tick on a
reading just outside the range and calls it "near"; Wateen warned at once.

- The range is the middle half of the last 30 nights, for every vital. The 0.15 °C added to each
  side of skin temperature's range is gone: WHOOP's own nights give WHOOP's range without it.
- Outside the range but within one standard deviation of the average is "near", and not a warning.
- Beyond that: high / low as before, and "very elevated" past two.

Nothing was fitted. Checked on his WHOOP export and band nights: it agrees with every WHOOP label
there is, on 13, 14, 19, 21 and 24 Dec. Over 11 nights the band's warnings go from 11 to 9. Few labels,
so thin evidence. The readings themselves are unchanged.

## 24 Dec 2026: the band's possible blood oxygen byte is kept (not shown)

Approved by Mazen. The WHOOP 5.0 history record has a byte (82) that the NOOP project found to look
like the band's own oxygen percentage, in 30 s bursts about every 20 minutes asleep. Their evidence
is split: it followed WHOOP closely on one band and not on another. Wateen dropped it until now.

- Each second's record keeps the byte when it isn't 0. Older files read as before.
- iPhone: past nights' bytes are read once out of the raw logs into `oxygen-past.bin`
  (OxygenLog.swift), which backups carry.
- Nothing is shown or calculated from it. Before it is: at least 5 nights against WHOOP's export,
  compared night by night, average miss of 1 point or less.

## 24 Dec 2026: skin temperature is the night's middle value

Approved by Mazen. WHOOP's nightly skin temperature is the median over the sleep, not the average:
a cold or warm stretch (blanket off, band settling) moved Wateen's number and not WHOOP's.

| 19 nights, on Wateen's own sleep times | Average (before) | Median (now) |
|---|---|---|
| Mean miss | 0.13° | 0.02° |
| Worst night | 0.48° | 0.08° |
| First 9 nights / last 10 nights | 0.07° / 0.18° | 0.02° / 0.02° |
| Difference from the usual, mean miss | 0.14° | 0.03° |

- Nothing was fitted; it is the median of the 30 s readings already used.
- Saved band nights are worked out again from their own records. The average stays with the night
  as `skinTempMean`, which also marks it as done; a night whose records are gone keeps its number.
- Recovery, Sleep and Strain don't read skin temperature, so they don't move. (Two of the Lab's
  other recovery methods do.)

## 25 Dec 2026: the sleep trends use each night's own need (display only)

The trend and the Recovery page's weekly card scored every night against the usual sleep need, so a
night could read differently there and in the Sleep ring. Both now score each night against its own
need, as the Sleep page always has. No formula, saved number or Recovery score changed.

Sleep stress was looked at the same day (Wateen 0 %, WHOOP 6 % on 24 Dec) and left alone: Wateen
started that sleep about 15 minutes late and the rest of the difference sits just under the 2.0
line. One night is too little to change it on; it needs WHOOP's figure for more nights.

## 27 Dec 2026: Pace of Aging opens with the age

Approved by Mazen. WHOOP shows Pace of Aging as soon as WHOOP Age opens; Wateen waited for 60 days.
It now needs 21 days of data in the last 30, like the age itself. The formula did not change.

- In the first month the last 30 days are the whole history, so it reads 1.0x. Until 60 days it
  carries a "still calibrating" line.
- The calibration timeline and its card now end at 21 nights.

## 27 Dec 2026: strain from the usual resting heart rate, WHOOP's sleep need rule, whole nights

From `docs/research/Algorithm study 27 Dec 2026.md`, which holds the results and how they were checked.

**Strain**
- Load = the sum over minutes of e^(4 (x - 0.5)) where x, the share of heart-rate reserve, is 0.31 or more. The
  reserve starts at the usual resting heart rate (average of the last 30 nights), no longer last night's.
- Strain = 3.39 + 5.46 ln(1 + 0.027 load), at most 21. Was 3.1 ln(1 + TRIMP / 3).
- Under a load of 5.42, the lightest WHOOP gave a number for, the curve runs down to 0 through a power with the same
  slope. **That stretch is an assumption**: it needs WHOOP's strain read a few times in one morning.
- An import moves the start and rise only with 6 or more points and a gain of over 0.05 (`strainStart`, `strainRise`).
- TRIMP stays for one thing: how much effort makes an activity. Calories don't change.

**Sleep need** = base + strain + debt - naps
- Debt: 9/14 of last night's shortfall, half of it after sleeping under 57 % of the need, at most 127 minutes. Was 0.8.
- Strain: 12.4 (strain / 10)^2.68 minutes. Was 0.967 e^(0.2486 strain).
- Base: the middle of WHOOP's last 5 nights, not of all of them. WHOOP raised Mazen's by about 18 minutes on 13 Dec.
- A nap takes off its minutes asleep, not its whole length.

**A night cut in two**
- Sleep of 45 minutes or more that ends under 20 minutes before the night starts is part of the night. Its heart rate
  is judged against its own middle value. 27 Dec: 4:00 instead of 5:34 (WHOOP 4:04).
- Of 26 saved nights only that one changes.
- Only with movement data. From heart rate alone a quiet evening reads as sleep, and joining it made a night of 8 hours 10.

**Saved data**: after the update each saved band day's strain and recovery are worked out again once (method 10), and
a saved night that was cut is replaced by the whole one. The band's own records are not touched. Old tunings still open.

## 27 Dec 2026: sleep consistency as WHOOP counts it, recovery's level, calories

The second round of the same study, which holds how each was checked.

**Sleep consistency**
- Take the 24 hours up to waking and each of the 4 days before them. Minute by minute, count the share spent the
  same way, asleep or awake. Naps count as sleep. The 4 shares are averaged, each day further back counting 0.7 as
  much, and the average is cubed. A day with no sleep recorded is left out.
- Was: how much last night's window overlapped the 4 nights before.
- Used everywhere consistency shows: the Sleep pages, trends, the sleep score, recovery's sleep part, Wateen Age.
- The Human Metronome shield (90 % for 7 nights) follows it, on the saved nights alone.

**Sleep score**: the same curve. Only the consistency that goes in changed.

**Recovery**: an import now also fits the curve's middle, the score of a normal day (`recoveryMiddle`, kept from -0.8 to
1.5). Without an import it stays 0.35, a normal day of 59.

**Sleep need**: debt and naps carry over a gap of up to 36 hours, was 30. WHOOP carried them over 30.2 on 19 Dec.

**Calories**
- At rest: Harris-Benedict, was Mifflin-St Jeor. The food target keeps Mifflin-St Jeor.
- Active: 1.72 x^2.5 of the most the body can burn, never over all of it, where x is the share of heart-rate reserve
  above the usual resting heart rate, faded in from 0.30 to 0.40. Was x itself, faded in from 0.25 to 0.50, above last
  night's resting heart rate + 5.
- Resting calories no longer stop at 24 hours: a day from falling asleep to falling asleep can be longer.
- Scaling to WHOOP's workouts allows for what an average heart rate hides (1.2). Without that it read 20 % high.

**Saved data**: strain, recovery and calories of saved band days are worked out again once (method 11). Steps, imported
days, the band's own records and old tunings are untouched.

## 28 Dec 2026: finished days follow late band data (published 29 Dec in Build 470)

No formula changed. A day's saved numbers were written only while that day was still going, so whatever the band sent after
the next sleep began was missing from them. The day's own page was right; trends, the week, Wateen Age, achievements, the Coach and
the strain part of the sleep need read the saved numbers.

- `SavedDays`: when a finished day's records change, its strain, steps and calories are worked out again with the same formulas, three days
  in a pass. A day that shares its last file with today waits half an hour between tries. Days over 30 days old are done once.
- A saved recovery stays: it belongs to the morning. Imported days and days without records stay.
- iPhone: each day's zone minutes for Wateen Age are worked out again in the same way. Android did this already.
- The day list as it was is copied aside once, before the first change (`days-before-update`).

On a backup of 27 days, after Build 456's own re-score: steps 8,007 to 9,500 on the 14 well-recorded days (6,773 to 8,081 on all);
strain, calories and recovery unchanged there. Days saved after that re-score would lose strain too: 1.5 on average.
Four days fell by 34 to 742 steps that belonged to the day before; they equal the band's own counter within 0.5 %.

## 28 Dec 2026: sleep from stillness (published 29 Dec in Build 470)

`SleepAnalyzer.stillSleep`, both apps. The sleep is found exactly as before; then, for a band night with movement data:

| Part | Before | Now |
|---|---|---|
| Start | 5 min before the first 10 unbroken minutes asleep | The end of the last movement before 5 minutes without any (under 0.012 g), whatever the heart rate. Looked for up to an hour back while each 5 minutes is at least 40 % still |
| End | The last real wake-up | The end of the last such 5 minutes, up to an hour on |
| Awake | Movement, or heart rate 10 over the middle one | Movement over 0.03 g **and** heart rate more than 2 over the middle one |
| Deep, minutes | 47 + 0.235 x minutes asleep | 31.5 + 0.673 x steady minutes (awake left out, heart rate SD under 1.25 bpm over 7.5 min) |
| REM, minutes | -28 + 0.319 x minutes asleep | The same line |
| Where stages go | Signals | The same |
| Time to fall asleep | 5 min or more | 0: the night starts asleep, as in WHOOP's export. The "caffeine after 2 PM" pattern leaves such nights out, so it gets no new nights |

HRV, resting heart rate, breathing, skin temperature and data quality are still read over the night and stages found first, so
none of them changes. No movement data, or never 5 still minutes: nothing changes. Saved nights stay as they are; a cut-off night is still
joined only when the first-found ends say so (`rejoined`).

The band's "up" flag doesn't stop the sleep growing to its last still 5 minutes: stopping there made the wake time worse on 33 sleeps
(3.7 against 2.2 min; 5.3 before this change). The cost: lying still awake after the flag can count as sleep, 11 minutes at worst so far.

In the app's own code on 21 nights, average miss from WHOOP: time asleep 12.2 to 5.0 min, start 7.3 to 0.4, wake 4.4 to 1.9, awake
8.6 to 4.4, light 16.5 to 10.6, deep 17.1 to 8.1, REM 7.9 to 8.4, efficiency 2.1 to 1.1 points, sleep need 21 to 17 min, sleep score 2.4 to
2.3, nap minutes 6.8 to 3.4. **Recovery went from 4.2 to 4.9 points.** These nights shaped the rules: `docs/research/parity` has the
held-out figures, and why recovery moved.

## 29 Dec 2026: sleep through hours without records, and activity minutes for Wateen Age (on the working branch, not published)

**Sleep through a hole in the records.** Wateen wasn't running for 3 h 9 min on the morning of 28 Dec, so the band's records for those hours are
gone and the night ended where they stop. `SleepAnalyzer.acrossHoles`, both apps: a hole of 20 minutes to 6 hours counts as sleep when the band's
flag says "asleep" for 2 minutes on both sides and its step counter rose by 100 or less across it.

The older test "a gap ends the night" (band off for 2 hours) now has the band report being awake as it is taken off, and heart rate alone; both still
end the night. The same gap with sleep on both sides and no steps is the new rule. The test is in both apps with the same made-up night.

- Pretend holes cut into the month: with the flag alone, 9.5 % of 4-hour holes were wrong; with the step check none of 3 to 8 hours, and 1.1-1.3 %
  of those of 30 to 60 minutes. Of 35 real holes only this one passes, and WHOOP slept through 98 % of it.
- HRV, resting rate, breathing, temperature and data quality come from what was measured. Deep minutes assume the hole was as steady as
  the rest. Stages inside it are an estimate.
- A saved night cut off that way is made whole once (`throughHole`), and saved days are worked out again once. The tuning isn't redone.

| | Build 470 | Now | WHOOP |
|---|---|---|---|
| 28 Dec, asleep | 316 min | 523 | 505 |
| 28 Dec, wake | 206 min early | 4 late | |
| 28 Dec, recovery | 69 | 76 | 80 |
| 29 Dec, sleep debt | 127 min | 0 | 13 |
| 29 Dec, sleep need | 637 min | 510 | 522 |
| 29 Dec, sleep score | 81 | 86 | 86 |
| 29 Dec, recovery | 70 | 73 | 79 |

No other saved night changes. The rule was found because of the 28 Dec night, so that night is not a test of it.

**Zone minutes for Wateen Age.** They were counted all day, about 600 a week; WHOOP Age showed 98 a week, and WHOOP's own recorded activities add up to
about 100. Both apps now count them only during activities: found by Wateen or added by hand. Wateen then has 81-95 a week. Minutes saved before are
not used, only that day's highest heart rate. VO2 max reads the same minutes and moves by 0.5 or less.

With the steps corrected in Build 470: Wateen Age 20.4 to 21.8 on 23 Dec and 20.4 to 21.9 on 27 Dec; WHOOP Age was 23.8 both times. The rest: Wateen knows
only the birth year, WHOOP the date (about 0.7 year), and WHOOP's VO2 max is 43 against 51. Two dates of one person: a check, not a proof.

## 29 Dec 2026: Wateen Age on WHOOP's published method (on the working branch, not published)

WHOOP's Healthspan white paper (2025) gives the method and the point where each habit adds nothing. Both apps now follow it:

- Years = 10 x ln(risk) for each habit, simply added to the person's own age. The correction for habits that go together is gone: WHOOP's page adds up
  without one, and the weights hold it already.
- Neutral points: sleep 7 h, consistency 70 %, zones 1-3 100 min and zones 4-5 10 min a week (less with age), strength 40 min, steps 8,000 (5,600 for
  older adults), VO2 max by age and sex, resting rate 60 for men and 64 for women, lean mass 80 and 67 %.
- Weights: the studies WHOOP cites, scaled to the years on one WHOOP page (23 Dec). WHOOP doesn't publish its own.
- Worked out for the week that ended on Saturday, so it changes on Sundays, like WHOOP's.
- Birth month and day can be set in Settings; without them the age is the year less the birth year, as before.
- A WHOOP VO2 max typed in counts in full. A lab result still moves the estimate part of the way.
- Days with records but no strength activity count as none, so "no strength" adds years, as on WHOOP's page.

Years older on his page: WHOOP +5.1 on both dates, Wateen +5.0 and +5.1 with WHOOP's VO2 max typed in, +3.1 and +3.2 without it. The weights were set on
the first page and the second is nearly the same, so this is no test. The independent check is four people in the white paper: average miss 0.68 to 0.55 years.

The page follows WHOOP's too: scales, wording of the six-month and 30-day averages, next update, week from Sunday to Saturday, black behind the orb in
dark mode, and a Coach bar whose line is made on the phone. Coach's facts now hold the week's Wateen Age, unless it is hidden or not opened yet; they go only
to the AI the person connected.

## 30 Dec 2026: blood oxygen from the band (approved by Mazen, both apps)

The test set on 24 Dec: at least 5 nights against WHOOP's export, average miss of 1 point or less.

- The byte is a percentage when it is 70 to 100 (centred on 95); its other values look like status codes.
- Method: the plain average of the 70 to 100 values during sleep. It was picked on the first 12 nights
  out of seven simple averages, then checked on the last 12. Nothing was fitted.

| Wateen's own sleep times | Mean miss | Bias | Within 1 point | Worst |
|---|---|---|---|---|
| All 24 nights | 0.60 | -0.23 | 21 | 3.4 |
| First 12 (method picked here) | 0.75 | -0.16 | 9 | 3.4 |
| Last 12 (held out) | 0.45 | -0.31 | 12 | 0.85 |

- Always guessing his usual value would miss by 1.35 (all nights) and 1.18 (last 12).
- Three nights had no such seconds in the logs, so they would show no number.
- One person and one band: EXPERIMENTALLY SUPPORTED for his band, UNKNOWN for others. NOOP saw it
  follow WHOOP on one band and not on another. Not a medical reading.

In the apps:

- `BloodOxygen` (Swift and Kotlin): the average of the night's 70 to 100 readings, at least 30 of them, else no number.
  Saved with the night as `oxygen`, an optional field: older files read as before and nothing saved is changed.
- Past band nights are filled once from their own records (iPhone: also `oxygen-past.bin`). Nights without enough
  readings are listed in `oxygen-tried`, so they aren't read again.
- A morning shows the band's number; WHOOP's from an export only where the band has none, and the page says which.
- Under 90 % counts as low, as before. Recovery, sleep and strain don't use it.
- The Health tab's card with five readings is now the same in both designs.

## 31 Dec 2026: resting rate, average heart rate, recovery (on the working branch, not published)

Reasons, tests and everything rejected: `docs/research/parity/REPORT_31_DEC_2026.md`. Method stamp 11.1 to 12.0, both apps.

- **Resting rate** = average of the calmest nine tenths of the sleep (`SleepAnalyzer.calmHR`), was the middle value. 0.56 to 0.35 bpm on 24 nights.
  Strain, zones, calories and activities were fitted on the middle value and stay on it: it is saved beside the new one as `middleHR`, an optional field, so older
  files read as before. Saved band nights move once from their own records (`calmResting`); nights without records and WHOOP's nights stay.
- **Average heart rate** = plain average x 29/30, was the harmonic mean. Activities 3.54 to 0.98 bpm, days 1.00 to 0.34. The limit between "run" and "sprint" moved from 30 to 34 to match.
- **Recovery** uses the sleep score less its consistency part: score - 0.19 x (consistency - 60). The sleep score itself is unchanged. 4.87 to 4.43 points on 23 mornings;
  supported, not proven. An import without consistency uses the score as it is.
- Saved days are worked out again once after the update; the list as it was is kept aside first.

To go back: `restingHR = middleHR` where it is set, and the three functions above to their old lines.

## 2 Jan 2027: strain and calories on finished days with hours missing (on a working branch, not published)

Both apps. Found in the research of 2 January (G1): `docs/research/lab/PUBLISH_STRAIN_MISSING_HOURS.md` on the branch `claude/laughing-dijkstra-l10lb4`.

The band's step counter keeps running while nothing reaches the app, so the steps walked through a gap are measured. `HoleFill` (Swift and Kotlin) turns them
into the gap's share of the day, only when the day is finished, has at least 20 heart rates and 10 % or more of it has no records at all:

- strain load added = hours x (0.777 + 0.0672 x steps an hour^0.8)
- active calories added = the person's own burn x 1.72 x hours x (0.1527 + 0.0005 x steps an hour^1.2)

| Average miss from WHOOP, real app code | Before | Now |
|---|---|---|
| Strain, scorecard days with hours missing (7) | 1.07 | 0.50 |
| Calories, same days | 81 | 42 |
| Strain, every filled day with a WHOOP number (10) | 1.30 | 0.72 (closer on 6, further on 4) |
| Strain and calories, full days (19) | 0.24, 78 | the same |
| Recovery (24) | 4.83 | 4.92 |
| Sleep score (26), sleep need | 2.50, 15.6 min | 2.46, 15.8 min |

- One person and one month, and the same month was used to find it: promising, not proven. Recovery moves through sleep need only, by a point at most.
- The load kept with the day holds the estimate. Zone minutes, steps, activities and sleep stay as measured. A band taken off isn't filled. The day still going isn't either.
- When the missing records arrive later, the day is worked out again and the estimate shrinks. Records that only arrive for the hours after the day's end don't
  trigger that; the steps of a gap across that end then stay unknown, which reads low.
- Steps before a counter restart inside a gap are lost: a low estimate. Effort without steps is invisible.
- Saved days are worked out again once (`days` stamp .0 to .1); the list as it was is kept aside. Imported days and records are untouched.

To go back: remove `.adding(holes)` in `DayHistory.swift` and `PastDay.kt` and move the `days` stamp.
