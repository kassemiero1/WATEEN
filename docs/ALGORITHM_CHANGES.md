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
