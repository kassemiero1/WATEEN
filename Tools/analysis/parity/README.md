Scripts behind `docs/research/parity/`. They read personal data, so keep that outside the repo and never commit it.

1. Unzip a Wateen backup to `$DATA/bk` and a WHOOP export to `$DATA/wh`; make `$DATA/trial`.
2. Copy `StepTrial.kt`, `BaselineTrial.kt`, `RealTrial.kt` (and `HeartTrial.kt`) into
   `wateen-android/shared/src/jvmTest/kotlin/com/wateen/shared/`, run `:shared:jvmTest --tests '*Trial*'` with the variables
   named at the top of each file, then remove the copies. They run the app's own code and write tables to `$DATA/trial`.
3. `scorecard.py <export> <signals.csv> <scores.csv> <details.csv> [version]` gives every metric's miss; `scorecard.py --test` checks its sums. Then `steps_raw.py` first
   (it makes `raw.npy`), and any of: `gaps`, `frozen_days`, `strain_gaps`, `recovery_split`, `naps`, `vo2`, `relaunch`, `stages`, `stages_signals`, `average_hr`.
   Variables: `DATA`, `ZONE_SECONDS`, `AGE`, `KG`, `CM`, `MAXHR`. Needs numpy and scipy.

4. `FinishTrial.kt` then `finish.py`: saved days before and after `SavedDays` brings them up to date.

5. Sleep (C5). From an empty folder outside the repo with `DATA` set (`trial/raw.npy` and `trial/beats.csv` from step 3 and `HeartTrial.kt`): `sleep/data.py`, then `sleep/app.py`
   (a Python copy of the sleep rules, checked against the app's own answers), then `edge2.py` (start and end), `awake4.py`, `full.py` (minutes and stages together),
   `vit3.py` (HRV, resting rate), `ecg.py` (SleepECG, needs `pip install sleepecg`). `recovery.py` and `sleep_score.py` read `det_old.csv` and `det_new.csv`, the details from
   `scorecard.py` for `RealTrial.kt` run with `SLEEP=again` on each version.

`scorecard.py`'s output with single nights is personal: keep it outside the repo.
