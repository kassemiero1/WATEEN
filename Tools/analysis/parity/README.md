Scripts behind `docs/research/parity/`. They read personal data, so keep that outside the repo and never commit it. What they found, and which are out of date:
`docs/research/parity/WATEEN_COMPLETE_RESEARCH_HANDOFF.md`, section 8.1.

**Start here (one command, about half a minute):**

    Tools/analysis/parity/workspace.sh <Wateen backup.zip> <WHOOP export.zip> <new folder outside the repo>

It makes a private folder with the unzipped data (`bk`, `wh`), a separate copy of the app's code (`code`), tables (`trial`) and the trial scripts (here, and in `im`), runs the app's own code and prints every metric's miss.
To try a change: edit the Kotlin code in `<folder>/code`, run `score.sh <folder> <new name>`, compare the cards in `im`. `FIT=fresh` tunes on the whole export. `ZONE` sets the time zone. Needs Java 21, Python 3, numpy, scipy.

**Trial scripts** run from `<folder>` (`dec31/*.py`) or `<folder>/im` (`dec31/im/*.py`, `sleep/*.py`, `data.py` first) with `DATA=<folder> ZONE_SECONDS=10800`, and some with `RH` (usual resting rate) and `MAXHR`.

**Older scripts** (`gaps`, `frozen_days`, `strain_gaps`, `recovery_split`, `naps`, `vo2`, `relaunch`, `stages`, `stages_signals`, `average_hr`) need `DATA`, `ZONE_SECONDS`, `AGE`, `KG`, `CM`, `MAXHR`. `FinishTrial.kt` then
`finish.py`: saved days before and after `SavedDays`. `AgeTrial.kt`: Wateen Age on a backup. Copy a `*Trial.kt` into `<folder>/code/wateen-android/shared/src/jvmTest/kotlin/com/wateen/shared/`, never into the repo.

`scorecard.py --test` checks the scorecard's own sums. `sleep/app.py` is a Python copy of the sleep rules from before 28 December: a test bench, not what the app says. `sleep/ecg.py` and `dec31/im/feat.py` need `pip install sleepecg`.

Output with single nights is personal: keep it outside the repo.
