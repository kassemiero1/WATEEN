Scripts behind `docs/research/parity/`. They read personal data, so keep that outside the repo and never commit it.

1. Unzip a Wateen backup to `$DATA/bk` and a WHOOP export to `$DATA/wh`; make `$DATA/trial`.
2. Copy `StepTrial.kt`, `BaselineTrial.kt`, `RealTrial.kt` (and `HeartTrial.kt`) into
   `wateen-android/shared/src/jvmTest/kotlin/com/wateen/shared/`, run `:shared:jvmTest --tests '*Trial*'` with the variables
   named at the top of each file, then remove the copies. They run the app's own code and write tables to `$DATA/trial`.
3. `scorecard.py <export> <signals.csv> <scores.csv> <details.csv> [version]` gives every metric's miss; `scorecard.py --test` checks its sums. Then `steps_raw.py` first
   (it makes `raw.npy`), and any of: `gaps`, `frozen_days`, `strain_gaps`, `recovery_split`, `naps`, `vo2`, `relaunch`, `stages`, `stages_signals`, `average_hr`.
   Variables: `DATA`, `ZONE_SECONDS`, `AGE`, `KG`, `CM`, `MAXHR`. Needs numpy and scipy.

4. `FinishTrial.kt` then `finish.py`: saved days before and after `SavedDays` brings them up to date.

`scorecard.py`'s output with single nights is personal: keep it outside the repo.
