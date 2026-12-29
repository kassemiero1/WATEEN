# Wateen: project audit (22 Dec 2026)

Done by reading the code at commit `ad9900e` (= release #378), the CI setup, the git history, the
Mac reference folders (over Remote Control), and the accuracy measurements on Mazen's 1-20 Dec data.
**Nothing was changed by this audit.** Re-checked later the same day by a second session: see the
status column, A24-A26 and the fix log. It is a list for planning; each item must be re-checked
before it is fixed.

Marks: **[code]** read in the code; **[data]** measured on his data; **[device]** seen on his
phone; **[unverified]** a lead that still needs checking. Severity: **Critical** (data loss or
wrong health signal likely), **High**, **Medium**, **Low**.

What could **not** be checked: anything that needs running the app (no Mac builds, by rule), the
iPhone itself, a whole night in the background, and the folder `/Users/kassem/Developer/wateen/noop`
on the Mac (access outside the connected folder was refused).

---

## Summary

| # | Problem | Severity | Status |
|---|---|---|---|
| A1 | A bad `nights.json`/`days.json` read leads to overwriting all saved nights/days | Critical | Fixed on the work branch, not published |
| A2 | Nights are cut to the latest 200 (days 400), WHOOP imports included | High, not urgent | Fixed on the work branch: older entries go to an archive file |
| A3 | A nap is shown while it is still going on | High | Fixed on the work branch, not published |
| A4 | Health Monitor flags "High" too easily (range = middle half of 30 days) | High | Skin temperature fixed on the work branch, not published; the other vitals open |
| A5 | 21 Dec: sleep 57 vs 76, recovery 49 vs 77 (sleep need after an evening sleep) | High | Cause found; fixed on the work branch, not published |
| A6 | Mosque walk + prayer detected as an activity | High | Confirmed example fixed on the work branch, not published |
| A7 | Quiet rest awake counted as a nap | High | Mostly fixed on the work branch, not published |
| A8 | Saved-data writes fail silently (`try?`) | Medium | Fixed for the person's data on the work branch: a line in the connection log |
| A9 | Data migrations have no tests | Medium | [code] |
| A10 | Health rules live in view code without tests | Medium | [code] |
| A11 | Python analysis copies can drift from Swift | Medium | [code] |
| A12 | No single scorecard; averages hide bad days | Medium | Built, partial (see workflow, section 3) |
| A13 | Missed night 15 Dec in the background, cause unknown | Medium | Explained by the log [data]; watch |
| A14 | "Latest" vital value can be yesterday's | Low-Medium | [code] |
| A15 | README contradicts the current direction | Low-Medium | [code] |
| A16 | Very large view files | Medium (maintainability) | [code] |
| A17 | 622 fixed-size text styles ignore the user's text size | Low-Medium | [code] |
| A18 | Shared singletons marked `@unchecked Sendable` | Low (needs review) | [code] |
| A19 | Android signing key and password in the repo | Low | [code] |
| A20 | Stale branches and open PRs | Low | [code] |
| A21 | Backups are unencrypted zips with all health data | Low | [code] |
| A22 | Health data sits inside the Mac reference folder | Low (privacy hygiene) | [code] |
| A23 | Band "Max" vibration not built | Feature gap | waiting for Mazen's test |
| A24 | One-time migrations are marked done even when the nights couldn't be read | Medium | Fixed on the work branch |
| A25 | Restore erases the band folder, then writes files one by one | High | Fixed on the work branch |
| A26 | The "unreadable means empty" pattern is also in journal, labs, Coach chats and activities | Medium-High | Fixed on the work branch |
| A27 | The Journal kept its days in memory across demo mode, so demo answers could be saved into the real Journal | Medium | Fixed on the work branch |

Things checked and found **good**: no `try!`, no `fatalError`, no `print` leftovers, no TODO/FIXME
[code]; AI keys in Keychain, this-device-only [code]; backup restore blocks `../` paths and reads
everything before deleting anything [code] (the writing is safe too since A25); all 3,362 strings have Arabic, none stale [code];
connector requires a 32+ character key with constant-time comparison [code]; Bluetooth central
created at launch with state restoration [code]; no secrets (API keys, tokens) in the repo [code: pattern search].

---

## Findings

### A1. A bad read of saved nights can wipe them (Critical)
1. **What:** `BandStore.nights()` returns `[]` when `nights.json` can't be read or decoded
   (`cached(...) ?? []`). `upsert(_ night:)` then builds the new list from that empty list and writes
   it, replacing the file with one night. Same pattern for `days()`/`upsert(day:)`.
2. **Where:** `Wateen/Bluetooth/BandStore.swift` lines ~145, 151-159, 262-279.
3. **Why it matters:** one decoding change (a new non-optional field in `SleepNight`) or one damaged
   file erases every saved night on the next save. Breaks rule "never wipe stored data".
4. **Fix:** distinguish "file missing" from "file unreadable"; on unreadable, never write, keep a
   copy (`nights.json.bad-<date>`), log it. Make new model fields optional or give decode defaults.
5. **Verify:** unit test with a corrupt file and with an older/newer schema: the file is not
   overwritten; a backup round-trip keeps every night.

### A2. Only the latest 200 nights (400 days) are kept (High)
1. **What:** every write keeps `all.suffix(200)` nights and `suffix(400)` days; the breathing store
   keeps 200 days. WHOOP-imported nights go into the same list.
2. **Where:** `BandStore.swift` lines 159, 279, 301, 332; `BandInsights.swift` line 431.
3. **Why:** older nights silently disappear from trends, baselines and Lab after about 6.5 months of
   band use (sooner if a long WHOOP history is imported). The full WHOOP import is kept separately
   (`whoop-import.json`) and band raw records stay, but no code rebuilds the dropped summaries.
4. **Fix:** remove the caps (the files are small), or move old entries to a yearly archive file
   that trends can read. Ask Mazen before changing storage.
5. **Verify:** test with 250 nights and an import of 365 nights: all kept, trends read them.

### A3. A nap is shown before it has ended (High)
1. **What:** `NapDetector.detect` analyses epochs up to now and ends the nap at `outOfBed`, which is
   simply the last still epoch when he is still lying down. Nothing requires clear wake after it.
2. **Where:** `Packages/WateenCore/Sources/WateenCore/Analytics/SleepScore.swift` (`NapDetector`,
   ~171-195); called from `Wateen/Bluetooth/BandInsights.swift` ~338, `DayHistory.swift` ~118,
   `NightNeed.swift` ~86.
3. **Why:** 21 Dec 7:17-7:50 PM showed "Nap ... now" while he was awake on the bed [device]. A
   provisional nap also feeds sleep need/debt and the next scores.
4. **Fix:** a nap counts only once followed by e.g. 10+ minutes of clear wake (movement/HR), as
   WHOOP shows naps after waking. Check WHOOP's behaviour in a recording first.
5. **Verify:** test with a nap ending at "now" (not shown) and one followed by wake (shown); scorecard
   keeps every WHOOP nap of 2-20 Dec.

### A4. Health Monitor says "High" too easily (High)
1. **What:** the in-range band for each vital is the 25th-75th percentile of the last 30 days (skin
   temperature ±0.15 °C, others ±0). By construction about a quarter of normal days fall above it,
   so with four vitals a flag is common. "Very elevated" also needs ±2 SD.
2. **Where:** `Wateen/Features/Vitals/VitalsView.swift` (`Vital.make`, `skinTempMargin`, `concern`,
   `flagWord`), ~lines 25-85.
3. **Why:** 21 Dec Wateen said "High skin temperature" while WHOOP had 5/5 in range [device]. False
   alarms about health erode trust. (Whether this rule caused 21 Dec is [unverified].)
4. **Fix:** measure WHOOP's ranges from his screenshots over many days and fit the width (e.g. mean
   ± k·SD with a floor per vital), held out. Move the rule into WateenCore with tests (see A10).
5. **Verify:** scorecard row "Health Monitor flags": days flagged by Wateen vs by WHOOP.

### A5. 21 Dec sleep and recovery far below WHOOP (High)
1. **What:** WHOOP 76 / 77, Wateen 57 / 49, although sleep times matched within 2 min [device].
2. **Where:** likely sleep need/debt (`NightNeed.swift`, `SleepScore.swift`), after the evening sleep
   of 20 Dec 5:22-10:37 PM. [unverified]
3. **Why:** sleep score and recovery are his main numbers.
4. **Fix:** trace the day end to end with a new backup and WHOOP export (workflow doc section 2).
   Mazen's app was #375; check #377/#378 too.
5. **Verify:** 21 Dec within the usual error, no other day worse (scorecard, held out).

### A6. Mosque walks become activities (High)
1. **What:** 21 Dec 3:11-3:32 PM "Activity, strain 5.7" was a 5-min walk, prayer, 5-min walk back;
   WHOOP logged nothing [device]. 2-20 Dec had 6 extra activities overall [data].
2. **Where:** `WorkoutDetector` in `Packages/WateenCore/Sources/WateenCore/Analytics/Workouts.swift`
   (50 % HR reserve, dips ≤3 min, join 8 min, min 12 min, TRIMP ≥10).
3. **Why:** fake activities add strain and calories and clutter the day.
4. **Fix:** study the shape (walk / still with prayer movements and falling HR / walk). Prayer
   times are known in the app; a rule could use them, but test first. Label walks "Walking".
5. **Verify:** every WHOOP activity of 2-21 Dec still found; extras reduced; strain error unchanged.

### A7. Quiet rest counted as a nap (High)
Same code as A3. 21 Dec 7:17-7:50 PM awake on the bed [device]. Separate rest from sleep using HR,
HRV and movement patterns; verify against every WHOOP nap. Coordinate with A3.

### A8. Saved-data writes fail silently (Medium)
`BandStore.swift` uses `try?` for 11 encode/write calls. A full disk or protection error loses the
save with no trace. Fix: log failures to the connection/diagnostics log and keep the previous file.
Verify: test with an unwritable folder.

### A9. Data migrations are untested (Medium)
`migrateBreathing`, `migrateBreathingSteady`, `migrateRestingHR` (`BandStore.swift` ~167-245) live in
the app target; no test covers them. They rewrite saved nights. Fix: move the pure part into
WateenCore and test: runs once, idempotent, missing records, demo mode.

### A10. Health rules inside view files (Medium)
Health Monitor ranges and flags are in `VitalsView.swift`. Other views (TodayView, SleepPage) likely
hold logic too [unverified]. Fix: move into WateenCore as pure functions with unit tests when touched.

### A11. Python copies can drift from Swift (Medium)
`Tools/analysis/*.py` re-implement the Swift by hand; nothing checks they agree. Fix: shared JSON
fixtures (small made-up nights) with expected outputs, run by both `swift test` and Python.

### A12. No single scorecard (Medium, process)
Checks are spread over ~44 scripts with hard-coded folders. Averages hid 21 Dec. Fix: the scorecard
in the workflow doc, section 3.

### A13. Missed night of 15 Dec (Medium) [unverified]
iOS stopped Wateen during the night; cause unknown. Background mode is `bluetooth-central` only;
iOS doesn't relaunch a force-quit app (R3 covers that case with a reminder). Fix: read
`connection-log.txt` from a backup covering 15 Dec; check memory use and the restore path.

### A14. "Latest" vital may be yesterday's (Low-Medium)
`Vital.make` takes the last value if it is from today **or yesterday** (`VitalsView.swift` ~76).
After a missed night the Health Monitor can show yesterday's reading as current. Fix: show the date,
or only today. Verify with a missed-night test.

### A15. README out of date (Low-Medium)
`README.md` says "Whoop's own algorithms are proprietary, so Wateen doesn't reproduce them" and
describes picking methods by scoreboard; the current direction is fitting to WHOOP
(`WhoopTuning`). Fix: rewrite the README's Algorithms section (docs only).

### A16. Very large view files (Medium, maintainability)
`TodayView.swift` 1,720 lines, `SleepPage.swift` 1,464, `StressView.swift` 988. Hard to change
safely. Split into subviews when touched; no big-bang refactor.

### A17. Fixed text sizes (Low-Medium, accessibility)
622 uses of `.w(<size>)` use `Font.custom(..., fixedSize:)` and don't follow the iPhone text-size
setting (414 use scalable styles; Arabic uses the system font). Matching WHOOP's exact sizes was the
reason. Decide with Mazen; at least check VoiceOver labels on the main screens.

### A18. `@unchecked Sendable` singletons (Low, review)
`BandStore`, `WhoopBLETransport`, `CoachOpenings.Received`, `MockBand` opt out of compiler checks and
rely on locks/main queue. No bug known. Review lock coverage before enabling Swift 6 checks.

### A19. Android signing key in the repo (Low)
`android/signing/wateen-test.jks` with passwords in `android/app/build.gradle.kts` (43-45). Private
repo and a test key, but anyone with repo access can sign an app that installs over his. Move to
GitHub secrets if Android resumes.

### A20. Repository clutter (Low)
29 branches (15 stale `claude/project-thread-*`; `ui-audit*`/`ui-crawl*` are CI outputs), open PRs
#1, #3 (keep separate), #12. Ask Mazen before deleting any branch.

### A21. Backups are plain zips (Low)
A backup holds all health data unencrypted; it's saved to Files and sent around. Optional password
protection could be offered (ask Mazen; changes the backup format, so keep restoring old ones).

### A22. Health data mixed into the reference folder (Low, hygiene)
`/Users/kassem/Desktop/WATEEN/Wateen-backup-2026-12-15.zip` and, in iCloud "Wateen records",
`Wateen-backup-2026-12-12.zip` and `wateen-scores.csv`. If that folder is connected or uploaded to a
chat, those files go with it. Suggest a separate private folder for backups.

### A23. Band "Max" vibration (feature gap)
Waiting for Mazen to test effect patterns (Settings → Band alerts, Repeats 7). "Max" is
in `AlarmStrength` (`Wateen/Services/AppSettings.swift`) but unfelt on a real band. The per-slot `loopControl` field is
untested on the band.

### A24. Migrations marked done after a failed read (Medium, new)
`migrateBreathing`, `migrateBreathingSteady` and `migrateRestingHR` start from `nights()`. If the file
can't be read that is an empty list, so nothing changes, `changed` is 0, and the "done" key is still
set: the nights are never converted. Fix with A1: an unreadable file must stop the migration.

### A25. A failed restore can lose the band data (High, new)
`Backup.restore` calls `BandStore.eraseAll()` and then writes each file. If a write fails (a full
phone, say), the old band data is already gone and only part of the new is there. Fix: write
into a new folder first, check it, then swap the folders. Verify: a restore with a failing write
leaves the old data as it was.

### A26. Other stores overwrite what they couldn't read (Medium-High, new)
Same cause as A1 in `JournalStore.load/save`, `LabStore.reports`, `ChatStore.load/write` and
`ActivityLog.note` (also cut to 400 activities). Labs and Coach chats, and the journal right after a
restore, use complete file protection, so they can't be read while the phone is locked. Wateen does run
while locked, but today these stores are mainly opened from screens; a Siri/Shortcuts request reading
the journal is the one background route found [code]. Not seen happen. `Backup.make` also leaves an
unreadable one of these files out without a word. Fix with A1, using one shared safe read/write.
Still to cover: Lab experiments (`PatternViews.swift`, a text setting).

### A28. A quick swipe up sometimes leaves Home where it was (Low-Medium, 29 Dec 2026)
Measured on simulators with `SwipeTrace` (180 pt swipes; every gesture on the touch recorded). Never recorded on a phone.
- **Cause 1, fixed in `e76807a9`:** the insight card's own SwiftUI drag took swipes going up. It is now a pan
  that only starts sideways. Not seen again in the recordings since.
- **Cause 2, open:** the page's own scroll gesture starts but never moves on, although the touch arrives on time.
  Seen on the insight card before the fix (3 or more) and once after it. After the fix: insight card 1 of 49
  swipes, stress card with its chart 0 of 68. Strong inference, from one full recording: iOS's own
  `_UISystemGestureGateGestureRecognizer` on the window was still undecided when the finger lifted; in none of the
  completely recorded swipes that worked was it. Older recordings left that state out. Not shown: why the gate stays
  undecided, or whether a phone ever does it. Older builds got stuck too (Build 456: 1 of 69).
- The stress card has no chart soon after midnight, so recordings made then say nothing about the chart. The swipe
  jobs now set the Mac's clock to about 3 in the afternoon.

---

## Fix log

| Item | Fixed in | Verified how |
|---|---|---|
| A3, A7 | `1c2ab5c`, not published | Records replayed in arrival order: false naps 8 -> 1, all 8 WHOOP naps with band data kept |
| A5 | `1c2ab5c`, not published | An evening sleep WHOOP calls a nap was counted as a night, leaving false sleep debt. Scorecard; WHOOP's label on all 31 sleeps |
| A6 | `1c2ab5c`, not published | Not in WHOOP 7 -> 5, none of WHOOP's lost. One confirmed example only |
| A4 (skin temperature) | `1c2ab5c`, not published | Matches the three WHOOP readings there are: thin evidence |
| A1, A8, A24, A26 | `SafeFile`, `SafeDefaults`; not published | `StorageTests`: missing, damaged, cut-off, older-format and unreadable files. The app's own stores are checked by reading and compiling only |
| A1, A2 (nights and days) and two saves at once | `SavedList`, made on `claude/brave-gauss-2pllkh` and merged into `claude/affectionate-volta-6ppec5`; not published | `SavedListTests`. Nights past 200 and days past 400 go to `nights-archive.json` / `days-archive.json`; no screen reads those yet. The breathing store and the activity log still have their own limits |
| A25 | `FolderSwap`, `Backup.restore`; not published | `StorageTests`: a failed write, a failed swap and the app closing mid-swap all keep the old folder |
| A27 | `DemoMode` reloads the Journal; not published | By reading |
| A12 | `Tools/analysis/scorecard.py` | Still missing: stages, strain, calories, sleep times, Health Monitor flags, held-out runs |
| A13 | earlier background-gap change | `connection-log.txt`: hundreds of iOS restarts on 14-15 Dec, a handful since; nights since 16 Dec recorded |

The rules above were chosen and measured on the same nights, so they are **not** held-out results.
The limits sit in wide flat ranges, which helps, but new nights are the real test.
