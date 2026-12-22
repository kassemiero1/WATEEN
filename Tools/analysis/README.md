# Analysis scripts

Python copies of Wateen's calculations, used to test changes on Mazen's real band data
against his WHOOP export before touching Swift. Rough research tools, not app code.

**Never commit data.** Put the files in `Tools/analysis/data/` (git-ignored) or point
`WATEEN_DATA` at another folder:

```
data/bk21/   an unzipped Wateen backup with raw band data (band/nights.json, band/days.json, band/records-*.bin)
data/wh20/   an unzipped WHOOP export (physiological_cycles.csv, sleeps.csv, workouts.csv, journal_entries.csv)
data/s20/    caches the scripts write (epochs_<BK>.pkl, naps_det.json, ...)
```

The folder names `bk21` / `wh20` are hard-coded in several scripts; `lib.py` also reads
`BK` and `WH` from the environment (for example `BK=bk22 WH=wh21`). Some scripts open
paths relative to the data folder, so run them from there:
`cd data && WATEEN_DATA=$PWD python3 ../pipe.py`.

**Start with `scorecard.py`**: one command, every metric's distance from WHOOP
before and after. It uses `wateen.py`, a clean copy of the current Swift calculations (sleep,
naps, need, sleep score, recovery, activities); change it whenever the Swift changes.
`WATEEN_DATA=<folder> BK=bk WH=wh python3 scorecard.py --days`

Older scripts (some hold rules since replaced), main entry points:
- `lib.py` decode band records into 30-s epochs; read the WHOOP export.
- `pipe.py` the full sleep pipeline (detection, end rule, start trim, stage split, HRV, resting HR) vs WHOOP.
- `vitals.py`, `hrvv.py` HRV / resting HR / skin temp vs WHOOP.
- `respg.py`, `resprec.py` breathing rate settings and their effect on recovery.
- `rec21.py`, `ideas.py`, `e2e.py` recovery vs WHOOP (band inputs, WHOOP inputs, end to end).
- `spe2e.py` sleep score from the band's parts vs WHOOP.
- `need_ship.py` (`DET=1 python3 need_ship.py chain`) sleep need as shipped, per night.
- `naps3.py`, `fullnap.py` nap detection.
- `det.py`, `det2b.py`, `det3.py` activity detection vs WHOOP's activities.
- `strain3.py`, `kcal.py` strain (held out) and calories.

These were written quickly during the December 2026 work; several overlap.
