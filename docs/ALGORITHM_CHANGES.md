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
