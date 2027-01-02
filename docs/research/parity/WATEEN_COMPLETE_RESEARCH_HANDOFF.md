# WATEEN: complete research handoff for a new Claude Code session

Written 2 January 2027. Purpose: a new session, which has seen none of the earlier conversations, can check, reproduce, challenge and go beyond the algorithm work.

**You need four things:** (1) this file, (2) the Wateen backup of 2 January 2027, (3) the WHOOP export of 1 January 2027, (4) the repository on branch `claude/affectionate-volta-6ppec5`.
The branch matters: `main` has neither this file nor the newest research tools. The owner attaches the two zips to the chat; they are not in the repository.

**This repository is public.** The owner's health data never goes into it. This file holds averages and method only. Single-night values, the body profile and dates of unusual nights stay
in the private workspace (section 2.6).

### How sure each statement is

| Tag | Meaning |
|---|---|
| **[V]** | Verified for this handoff on 1-2 January 2027: read in the code, or run on the newest data |
| **[R]** | In the repository's research notes; run at the time, not run again now. Older numbers use older data and older code |
| **[E]** | Experimentally supported on one wearer, not proven |
| **[H]** | Hypothesis |
| **[U]** | Unknown, or could not be verified |

Nothing here is a known WHOOP formula. WHOOP publishes inputs and general descriptions, not equations. Every formula below is Wateen's description of what WHOOP's numbers do.

### The ten things to know first

1. **One wearer, about a month.** 26 nights and 19 well-recorded days have both apps' numbers. The WHOOP subscription ended around 1 January 2027, so **no more paired days will come from this wearer**.
2. **No untouched data is left.** Every paired day has now been looked at. Any new formula can only be judged by leaving days out or by using earlier days only, never by a truly fresh test.
3. **Most metrics are already close** (section 5). Recovery, REM, activity detection, VO₂ max and missing hours are what is left.
4. **Recovery's misses are mostly the formula's, not the band's.** They stay when WHOOP's own HRV, resting rate, breathing and sleep score are fed in. Two mornings with nearly the same inputs got WHOOP
   scores 18 points apart, so something is probably missing from the inputs [H].
5. **Refitting recovery has failed every time.** About 200 definitions of "usual", free-form models and refitted weights look better until the choice itself is held out.
6. **Missing hours can't be repaired by a formula.** 102 of 751 hours never reached Wateen. Filling them in was tested and made strain worse.
7. **The app's own code is the only truth for "what Wateen says".** `Tools/analysis/parity/score.sh` runs it on the data. The Python copy of the sleep rules (`sleep/app.py`) is out of date.
8. **Numbers saved on the phone are not the same as the formulas' numbers.** The phone's saved nights were partly made by older rules (section 7.8). Compare with both, and say which.
9. **Protected:** HRV, resting heart rate, breathing, skin temperature, day strain, sleep start. A change that worsens them is refused.
10. **Nothing is published, and no production formula is changed, without the owner's explicit yes.**

---

## 1. Project overview

**What it is.** Wateen (وتين) is a personal health app that reads the WHOOP 5.0 band directly over Bluetooth and works out everything on the phone: sleep, recovery, strain, stress, vitals, calories,
steps, VO₂ max and "Wateen Age". It also has nutrition, lab results, a journal, an AI Coach with the person's own key, Ramadan mode and Arabic. Bundle id `com.wateen.app` (must never change).

**Goal.** The closest measurable match to WHOOP's visible numbers that the evidence supports, without inventing formulas and without bending them to one person.

**Two apps, one set of rules.**

| | iPhone | Android |
|---|---|---|
| Interface | Swift, SwiftUI: `Wateen/` | Kotlin, Compose: `wateen-android/app` |
| Calculations | Swift package `Packages/WateenCore` | Kotlin Multiplatform `wateen-android/shared` |
| Band link and storage | `Wateen/Bluetooth/` | `wateen-android/app`, decoding in `shared/.../band` |
| State | Published, in daily use | Built and tested on a computer; **nothing has been proven on a real Android phone** |

The Kotlin core is a line-by-line twin of the Swift one. `wateen-android/parity/run.sh` runs the same made-up days through both in two time zones and compares more than 5,000 results: shown scores and
times must be equal, the rest within 0.000001. The Kotlin twin is why research can run the real code in a Linux container, where there is no Swift compiler. `Today.kt` (which puts today's page together) is
outside that comparison.

**From band to screen.**

```
Band, each second: heart rate, beat gaps, movement, step counter, skin temperature, flags, oxygen byte
  -> live notifications, and stored history the band hands over in frames
  -> BandRecord (RecordCodec.swift)  -> records-YYYYMMDD.bin           RAW
  -> Epoch, 30 seconds (Epochs.swift)                                  derived, never stored
  -> SleepAnalyzer -> SleepNight -> nights.json                        derived, stored
  -> Baseline: the last 30 good nights
  -> HRV, resting rate, sleep score, recovery, strain, need, calories -> days.json    derived, stored
  -> screens
WHOOP export -> whoop-import.json -> WhoopTuning: a few constants fitted to the person
```

- **Listening mode** ("Benchmark", `band.benchmark`, on by default, `Wateen/Bluetooth/WhoopBLETransport.swift`): while the person still uses WHOOP, Wateen only copies history while the WHOOP app downloads it, so that
  WHOOP loses nothing. If Wateen isn't running at that moment, WHOOP confirms the data, the band deletes it and Wateen can never get it. This is the source of the missing hours.
- **Raw:** `records-*.bin`, `oxygen-past.bin`, the connection logs. **Derived:** everything else in `band/`. Raw records are never rewritten by a formula change; derived ones can be worked out again from them.

**Published state [V].** `main` = commit `d3baa417` = **Build 486**, published 31 December 2026. All calculations in this handoff are in Build 486. The branch adds unfinished app features (sharing with friends,
an "asleep now" reading) and research files; it changes no formula.

---

## 2. The data

All of 2.1 to 2.5 was read from the newest files for this handoff [V].

### 2.1 Files

| File the owner attaches | Format | Covers |
|---|---|---|
| `Wateen-backup-2027-01-02-compressed.zip` (31 MB) | zip: JSON, plist, packed binary | Band records 1 Dec 2026 19:59 UTC to 2 Jan 2027 03:26 UTC |
| `my_whoop_data_2027_01_01.zip` (6 KB) | zip: four CSV files | 26 Nov 2026 to 1 Jan 2027 |

Chat uploads get a random prefix before these names. Older copies existed for 22, 24, 27, 29 and 31 December (backups) and 21, 24, 27, 29 and 31 December (exports). They were in the old session only and are not needed:
each newer file holds everything in the older ones, and no older WHOOP value changed between the exports of 31 December and 1 January. An older backup is useful for one thing: seeing what the phone showed at that time.

### 2.2 WHOOP export

Times are **local without an offset**; the column `Cycle timezone` gives it (`UTC+03:00` in every row).

| File | Rows | What is in it |
|---|---|---|
| `physiological_cycles.csv` | 32; 30 with recovery and sleep; 30 with day numbers; 28 with consistency | Cycle start and end, recovery, resting rate, HRV, skin temperature, blood oxygen, day strain, calories, highest and average heart rate, sleep onset and wake, sleep performance, breathing, asleep, in bed, light, deep, REM, awake, need, debt, efficiency, consistency |
| `sleeps.csv` | 44, of which 14 naps | The same sleep columns per sleep, and `Nap` |
| `workouts.csv` | 23 | Start, end, minutes, name, strain, calories, highest and average heart rate, percent of time in zones 1-5, GPS |
| `journal_entries.csv` | 54 | Questions and yes/no. Personal; not used in any formula work |

**Not in the export:** steps, stress, VO₂ max, WHOOP Age, Pace of Aging, strain target, maximum heart rate, strain through the day. For those there are only numbers read off a few screens earlier (section 7).
WHOOP rounds: minutes, whole points, whole bpm and ms, strain and breathing to 0.1, temperature to 0.1 °C. Part of every small miss is rounding.

### 2.3 Wateen backup

| Path in the zip | What it is |
|---|---|
| `manifest.json` | `app`, `created`, `version` (1), `rawIncluded` (false: no raw Bluetooth frames) |
| `settings.plist` | 153 settings. Body profile: `profile.birthYear`, `profile.sex`, `profile.heightCm`, `profile.weightKg`. Also `hr.highestSeen`, `sleep.needHours`, `vo2.history`. **Read it, never print it or write it down** |
| `band/records-YYYYMMDD.bin` | 33 files, 83 MB, **raw**, one file per UTC day; format in 2.4 |
| `band/nights.json` | 31 nights, derived: `inBed`, `outOfBed`, `latencyMinutes`, `asleepMinutes`, `minutes` (awake, light, deep, REM), `stages`, `rmssd`, `restingHR`, `respiratoryRate`, `skinTemp`, `skinTempMean`, `efficiency`, `wakeups`, `coverage`, `hrvCoverage`, `oxygen`. 3 came from the WHOOP import (`source`) and aren't Wateen's |
| `band/days.json` | 32 days, derived: `day`, `strain`, `kcal`, `steps`, `recovery` (28) |
| `band/days-before-update.json` | 30 days: the list as it was before the last method change |
| `band/whoop-import.json` | The WHOOP export **to 27 December** that the phone tuned itself on: 27 days, 14 naps, 18 workouts |
| `band/healthspan-zones.json` | 32 days of zone minutes and the day's highest heart rate, keyed by time in seconds |
| `band/oxygen-past.bin` | 11,490 entries of 6 bytes: time u32, marker, value |
| `band/connection-log.txt`, `connection-log.old.txt` | When the app started and what iOS did; used to trace the missing hours |
| `intake.json`, `foods.json`, `extra/journal.json`, `extra/coach-chats.json` | Food, drink, journal, chats. Personal, not used here |

**JSON dates are seconds since 1 January 2001 UTC.** Add 978,307,200 for Unix time. The records use Unix time.

### 2.4 The raw record

`Packages/WateenCore/Sources/WateenCore/Band/RecordCodec.swift`, little-endian, one after another:

| Bytes | Meaning | Missing |
|---|---|---|
| u8 | Length | |
| u32 | Unix time, seconds | |
| u8 | Heart rate | 0 |
| u8, then u16 each | Number of beat gaps (at most 8), gaps in ms | |
| u16 | Running step counter | 0xFFFF |
| u8 | Activity flag, seen 0-2 | 0xFF |
| i16 | Skin temperature, 1/100 °C | Int16.min |
| u8 | Motion flag: 0 awake, 1 still, 2 asleep, 3 up | 0xFF |
| f32 | Movement in g with gravity removed | NaN |
| u8, newer files | Possible oxygen byte | not there |

Each second can appear twice: once live (no movement) and once from history (with it). Keep the history one. **4.57 million stored rows are 2,336,214 different seconds.**

### 2.5 Quality

| | |
|---|---|
| Hours with records | 649 of 751; 102 missing |
| Gaps over 10 minutes | 76, together 95 hours, the longest 13.4 hours |
| Seconds with a heart rate | 99.9 % |
| With movement, temperature, steps | 99.5 % |
| With beat gaps | 46.6 % (enough for 5-minute HRV in sleep) |
| Paired nights, days, activities | 26 nights; 19 days recorded 90 % or more and 7 below; 21 of 23 activities |

- The band was worn in the missing hours: WHOOP recorded activities and sleep inside them.
- No hard efforts. Almost no time in zones 4-5, so strain above about 18 and the top of the heart-rate range are untested.
- One wearer, one time zone, one band. Nothing here shows how any formula fits another person.
- One long night was broken by about two hours awake. WHOOP joined both parts, Wateen kept the first. It carries most of the newest sleep misses (section 5.3).

### 2.6 Private workspace and how records are matched

```
git fetch origin claude/affectionate-volta-6ppec5 && git checkout claude/affectionate-volta-6ppec5
pip install numpy scipy        # only if missing
Tools/analysis/parity/workspace.sh <backup.zip> <export.zip> <new folder OUTSIDE the repository>
```

It reads the two zips, makes the folder, puts a **separate copy of the app's code** in `<folder>/code`, runs it on the data and prints the baseline. About half a minute once Gradle has its files [V]. The output
matches section 5 exactly; if it doesn't, find out why before anything else.

**Matching rules** (`Tools/analysis/parity/scorecard.py`):
- Night: WHOOP's wake time within 90 minutes of Wateen's for the scores; the signal table is read over WHOOP's own sleep row.
- Day: WHOOP's cycle start to cycle end, not the calendar day. WHOOP's day runs from falling asleep to falling asleep.
- Activity strain, calories and heart rate: over WHOOP's start and end, so detection errors don't mix in.
- "Recorded 90 %": share of the cycle's time with records. Days under it are reported separately, never dropped.
- Clock check: sleep starts agree within half a minute and the highest heart rate of every day and activity is identical, so the clocks agree [V].
- What counts as close is in `CLOSE`, set before 28-31 December was opened. WHOOP publishes no tolerances.

---

## 3. Every algorithm in use

Swift paths are under `Packages/WateenCore/Sources/WateenCore/`. Kotlin twins are under `wateen-android/shared/src/commonMain/kotlin/com/wateen/shared/` (`health/Signals.kt` holds epochs and HRV, `age/Healthspan.kt` the age).
"Tuned" means constants were read off this wearer's WHOOP numbers. All read in the code for this handoff [V].

### 3.1 Half-minute steps: `Analytics/Epochs.swift` (`build` line 56, `stepIncrements` 92, `averageHR` 41)
- In: records. Out per 30 s: mean heart rate, highest heart rate, beat gaps, mean movement, steps, mean temperature, most common motion flag, oxygen bytes 70-100.
- **Steps:** rises of the running counter; wraps at 65,536; a fall means the band restarted; at most 4 steps a second since the counter last moved (60 s at most, or the gap up to 2 hours). Not tuned.
- **Average heart rate** = plain mean × 29/30. Tuned on 17 days. Why WHOOP's is lower is **[U]**.
- Limit: steps taken in a gap are added at its end, up to the cap.

### 3.2 HRV: `Analytics/HRV.swift`, `Analytics/Sleep.swift`
- Gaps 300-2000 ms, jumps over 20 % dropped, at least 20 beats. RMSSD for each 5-minute stretch of light or deep sleep (8 of 10 steps), averaged on the log scale; under 3 stretches the pooled RMSSD.
- Nothing fitted; window length 3-10 minutes gave 1.1-1.4 ms [R]. **Protected.**

### 3.3 Sleep: `Analytics/Sleep.swift` (654 lines)
| Step | Rule | Line |
|---|---|---|
| Find the sleep | Still (flag still or asleep, or movement under 0.03 g) and heart rate no more than 2 over the night's middle; longest run, breaks up to 20 min, a data gap over 20 min ends it, at least 3 h | `analyze` 101 |
| Flag "up" | With movement under 0.03 g it doesn't end a sleep; the sleep grows after it only once 10 minutes of sleep follow | 101 |
| End | The last real wake-up: under 20 minutes of dozing after 15 awake doesn't count | `lastWakeUp` 597 |
| Ends from stillness | Start and end move to the edges of 5 minutes without movement (under 0.012 g), up to an hour, while 40 % of it is still | `stillSleep` 412 |
| Awake | Movement over 0.03 g **and** heart rate more than 2 over the middle | 412 |
| Deep minutes | 31.5 + 0.673 × minutes with a steady heart rate (SD under 1.25 bpm over 7.5 min) | `deepMinutes` 456 |
| REM minutes | −28 + 0.319 × minutes asleep | `whoopSplit` 506 |
| Light | The rest | |
| Where stages go | Deep on the calmest, most vagal, earliest stretches; REM on the livelier later ones | `whoopSplit` 506 |
| Hours without records | 20 min to 6 h joined if the flag says asleep for 2 min on both sides and 100 steps or fewer were counted | `acrossHoles` 357 |
| First sleep | 45 min or more ending under 20 min before the night is part of it | `firstSleep` 463, `rejoined` 473 |

- **Resting heart rate:** mean of the lowest 90 % of the asleep steps (at least 120), `calmHR` 642. The middle value is kept as `middleHR`, and strain, zones, calories and activities use that one, because they were fitted on it.
- **Breathing:** 5-minute blocks with 120 beats or more, a 5-beat moving mean taken off, bumps over 3 ms counted, 6-30 allowed, middle block − 0.5, then a personal offset within ±1.5 from an import. `respiratoryRate` 557.
- **Skin temperature:** middle value of the night. `skinTemp` 484. Nothing fitted.
- HRV, resting rate, breathing and temperature are read over the sleep as **first found**, before the ends move, so sleep-time changes don't touch them.
- **Tuned:** the 0.012 g level, the 40 % share, the deep and REM lines. The deep line fits nights and naps differently: fitted on one it misses the other by 16-22 minutes [R].
- **Limits:** REM is a straight line on time asleep, so an unusual night can't show. Lying awake without moving counts as sleep. A sleep broken for more than 20 minutes is cut.

### 3.4 Naps and main sleep: `Analytics/SleepScore.swift` (`NapDetector`, `MainSleep`)
- At least 45 min asleep, at most 4.5 h in bed, 30 min clear of other sleep, only where movement is known, shown after 15 more minutes of history.
- Of two sleeps under 12 hours apart the shorter is a nap for the sleep need. Any limit from 9.6 to 14 h gave WHOOP's labels [R].

### 3.5 Consistency: `SleepConsistency`, same file
- The 24 hours to waking against each of the 4 days before, minute by minute, asleep or awake; weights 1, 0.7, 0.49, 0.343; the average cubed. Shape tuned (1.8 points left-one-out [R]); the idea is the published Sleep Regularity Index.

### 3.6 Sleep need and debt: `SleepDebt`, `Analytics/Recovery.swift` (`SleepNeed` 345, `strainHours` 374), `Wateen/Bluetooth/NightNeed.swift`
```
need   = base + strain part + debt − nap minutes asleep      (never under 1 h)
strain = 12.4 × (yesterday's strain / 10)^2.68 minutes
debt   = 9/14 of last night's shortfall, 1/2 if under 57 % of the need was slept, at most 127 min, chained over 4 nights
base   = middle of WHOOP's last 5 nights of (need − debt − strain part + naps), 6-10 h; else the person's setting
```
- 9/14, 1/2 and 127 come from the public whoop-formulas project and were confirmed here; the 57 % is only known to lie between 52 and 62 %. Debt and naps carry over a gap of up to 36 hours.

### 3.7 Sleep score: `WhoopTuning.sleepScore`, `Analytics/WhoopTuning.swift`
```
71 / (1 + e^(−8.35 (share − 0.449))) + 0.19 × consistency + 0.37 × efficiency − 33.8        share = asleep/need, at most 1; consistency 45 if none
```
- Shape and numbers from github.com/majcheradam/whoop-formulas (MIT licence), fitted there to another person. Not refitted here.

### 3.8 Recovery: `Analytics/Recovery.swift` (`Baseline` 29, `RecoveryScore` 153)
```
usual     = mean and SD of the last 30 good nights, at least 3; SD never under 0.15 (ln RMSSD), 2 bpm, 0.3 breaths
z         = 0.30 z(ln HRV) − 0.30 z(resting rate) − 0.30 z(breathing) + 0.50 × (sleep part − 70)/15
sleep part = sleep score − 0.19 × (consistency − 60)
recovery  = 100 / (1 + e^−(0.35 + 0.9 z)), 1 to 99
```
- An import refits the four weights and the 0.35, pulled toward these values (ridge), kept only if it gains more than 0.1 points **on its own training mornings**, so that "after" number is optimistic.
- Bands: 67 and up green, 34-66 yellow.

### 3.9 Strain: `StrainScore` (`Recovery.swift` 272), `WhoopTuning.strain(load:)`
```
x      = (heart rate − usual resting rate) / (maximum − usual resting rate)
load   = sum over minutes of e^(4 (x − 0.5)) where x ≥ 0.31
strain = 3.39 + 5.46 ln(1 + 0.027 load), at most 21
```
- Under a load of 5.42 the curve runs down to 0 as a power with the same slope. **That stretch is an assumption**, never measured. Tuned on this wearer; start and rise are refitted from an import with 6 or more points.
- Logged lifting never changes strain (owner's decision).

### 3.10 Maximum heart rate and zones: `Analytics/HeartZones.swift`
- Maximum: the person's own; else the highest seen, at most 8 over the formula; else 208 − 0.7 × age. Zones from 40, 60, 70, 80, 90 % of the range. WHOOP's zone minutes fit best with a maximum 5-9 lower than the formula's here [R].

### 3.11 Activities: `Analytics/Workouts.swift` (`detect` 79)
- At least 50 % of the range, dips up to 3 min, parts within 8 min joined, 12 min or more, TRIMP 10 or more, under 30 min split at quiet stretches. Run from 140 steps a minute, walk from 70. Limits tuned.

### 3.12 Calories: `Analytics/EnergyBurn.swift`
```
rest   = Harris-Benedict 1918, spread over the day
active = (VO₂ − 3.5) × kg × 5/1000 × 1.72 x^2.5 a minute, faded in from x = 0.30 to 0.40, never over the maximum; x above the usual resting rate
VO₂    = known, else ACSM norm by age and sex; scaled 0.5-1.5 to 3 or more imported WHOOP workouts
```
- 1.72, 2.5 and the fade are tuned.

### 3.13 Stress: `Analytics/Stress.swift`
- 0.5 + (heart rate − resting)/30 + (usual ln RMSSD − ln RMSSD now), 0-3, over 5 minutes, each minute; without beat gaps (heart rate − resting)/33. Fitted on 630 minutes of 13 Dec, 0.21 off on 153 unseen minutes of 14 Dec [R], read from screen recordings.

### 3.14 Blood oxygen: `Analytics/BloodOxygen.swift`
- Mean of the band's byte 82 where it is 70-100, during sleep, at least 30 values. Nothing fitted; the average was chosen on 12 nights and checked on 12. What the byte is, is inferred, not documented. Another project saw it follow WHOOP on one band and not on another.

### 3.15 VO₂ max: `Healthspan/VO2Max.swift`
- Nes 2011 (age, body mass index, resting rate, activity index 1-14.5). Uth 2004 (15.3 × maximum/resting) is mixed in only after a near-maximal effort. A lab result moves the estimate part of the way; a typed WHOOP value counts in full.

### 3.16 Wateen Age and Pace: `Healthspan/WateenAge.swift`
- Each habit: years = 10 ln(risk), added up; neutral points from WHOOP's Healthspan white paper (2025); weights from the studies WHOOP cites, **scaled to one WHOOP page**. 180 days, updated on Sundays; pace projects the last 30 days.

### 3.17 Day, saved days, asleep now
- **Day** (`TrackingDay.swift`): falling asleep to falling asleep, named after the day woken; a calendar day after 22 h awake.
- **Saved days** (`SavedDays.swift`): a finished day is worked out again when its records change.
- **Tuning store** (`Wateen/Bluetooth/WhoopTuningStore.swift`, method stamp 12): works saved days out again once after a method change.
- **Asleep now** (`AsleepNow.swift`, branch only, shown nowhere yet): still and heart rate within 20 of usual; 12 minutes to fall asleep, 10 to wake.

### 3.18 What depends on what

| Changing | Moves |
|---|---|
| Sleep start and end | Asleep, stages, efficiency, consistency, sleep score, debt, need, recovery, where the day starts, so strain, steps, calories |
| Resting rate | Recovery and its usual, Wateen Age, VO₂ max. Not strain |
| HRV, breathing | Recovery; HRV also stress |
| Strain | Next night's need, then its sleep score, then recovery |
| Naps | Need, debt, consistency, sleep score, recovery |
| Consistency | Sleep score; recovery no longer |
| Maximum heart rate | Strain, zones, calories, activities, Wateen Age |
| A new WHOOP import | Recovery's weights and middle, strain's start and rise, base need, breathing offset |

---

## 4. What has been tried, and what came of it

Full history: `docs/ALGORITHM_CHANGES.md`. Dated log: `MASTER_PROGRESS.md`. Causes: `DISCREPANCY_REPORT.md`. "Left-one-out" = each day judged by settings that didn't see it. "Earlier only" = judged by settings from earlier days.

### 4.1 Changes that worked

| Problem | Cause | Change | Miss before → after | Evidence |
|---|---|---|---|---|
| Strain off after bad nights | Measured from last night's resting rate; WHOOP uses an average of weeks | Usual resting rate and a new curve (27 Dec) | 0.85 → 0.24, left-one-out | Any window of 7-28 nights works. **[E]**, strong |
| Need off | Wrong debt share and strain part | 9/14, 57 %, 12.4(s/10)^2.68 | On WHOOP's own inputs 6.5 → **0.7 min** on 3 nights opened once | **[E]**, very strong |
| Consistency off | Compared windows, not minutes | Minute agreement, 0.7 fade, cubed | 11.7 → 2.7 points; 1.8 left-one-out | **[E]** |
| Calories high | Every small rise in heart rate counted | x^2.5, Harris-Benedict | 4.3 → 1.6 % | **[E]** |
| Sleep start and end | Waited for a low heart rate; WHOOP uses complete stillness | C5 `stillSleep` | Start 7.3 → 0.4, wake 4.4 → 1.9, asleep 12.2 → 5.0 min; asleep 6.4 with settings chosen without the sleep | **[E]** |
| Deep minutes | Followed total sleep | Steady heart rate | 17.1 → 8.1; left-one-out 9.0; earlier only 20.1 → 11.3. Shuffling the signal removes the gain | **[E]** |
| Saved steps low | A finished day was never updated when late data came | C1 `SavedDays` | 8,007 → 9,500 a day, within 0.5 % of the band's counter | Confirmed bug |
| Night cut by missing hours | App wasn't running | C6 `acrossHoles` | Asleep 316 → 523 (WHOOP 505) on the night that showed it | Pretend holes: 0 % wrong at 3-8 h, about 1 % at 30-60 min |
| Resting rate | Middle value | Lowest 90 % | 0.56 → 0.35 bpm; kept nights 0.49 → 0.36 | **[E]** |
| Average heart rate | Harmonic mean | × 29/30 | Activities 3.54 → 0.98; days 1.00 → 0.34; kept day passed, kept activities missed their limit (1.26 against 1.0) | **[E]**, reason **[U]** |
| Recovery | Sleep score carried consistency | Taken out | 4.87 → 4.43; left-one-out 5.17 → 4.83 | **[E]**, weak, see 4.3 |
| Skin temperature | Mean | Middle value | 0.13 → 0.02 °C, nothing fitted | **[E]** |
| Breathing | Filter | 5 beats, 3 ms | 0.28 → 0.13 on nights it wasn't tuned on | **[E]** |
| HRV | Pooled | 5-minute log mean | 1.7 → 1.2 ms, nothing fitted | **[E]** |
| Wateen Age low | Zone minutes counted all day | C7: in activities only; C8: white paper method | 3.4 → 1.9 years low; then +5.1 against +5.1 older with WHOOP's VO₂ typed in | The weights were set on that page, so **no test**. Four people in the white paper: 0.68 → 0.55 years |

C5 cost recovery 4.2 → 4.9 points on 20 mornings: the old sleep errors had partly cancelled recovery's own.

### 4.2 Tried and rejected

| Idea | Result | Why rejected |
|---|---|---|
| Fill missing hours with typical strain | Made-up gaps 1.95 → 0.63, **real days 1.04 → 1.36** | Real gaps are quieter than usual time |
| Recovery weights refitted (19, 20, 21 Dec) | 5.1 → 7.1 held out; 6.4 held out | Too few mornings |
| Short and long HRV windows (7 and 30) | No gain (21 Dec) | Same |
| One-sided breathing penalty; steeper curve above usual | No gain | Same |
| Skin temperature, yesterday's strain, deep + REM, oxygen in recovery | Worse or nothing | Same |
| Fixed usual, six sets of inputs | 5.4 today against 6.4-7.4 | |
| 200 meanings of "usual", again on 1 Jan | Best 5.94 against 6.43; choice held out 6.78 (WHOOP's inputs). Band: 6.55 against 6.64, held out 8.36 | The gain is the picking |
| Free-form models (Gaussian process), nearest mornings | 5.5-6.8, 11 | No gain that holds |
| **14-night usual, locked on 31 Dec** | 5.65 against 5.33 (25 mornings); earlier only 6.79 against 6.29 (17) | Scored once on the two new mornings: worse. **Rejected** |
| Sleep score one lower, refitted, other curves | 1.78 against 1.56 | Worse on the kept night |
| Deep from six signals | 16.6 → 13.8, later nights 18.3 → 17.9 | Replaced by C5 |
| REM from 6 and from 12 signals, time of night, SleepECG (a published model) | At best 7.3 against 7.7; shuffled copies reach 7.5. On 1 Jan all signals together 9.7-10.0 left-one-out, no better than the line | Chance |
| Ten steps in a minute end a nap | One nap 30 → 2 min late, another then 33 min short | |
| Wake no later than the "up" flag | 2.2 → 3.7 min | |
| Activities from 45 % with load 16 | 13 of 21 on the app's code, was 10 | Small changes swing it to 8 found or 9 extra; splits sessions |
| HRV from steady stretches, or scaled | 1.19 → 0.94, earlier only no change | Protected; not proven |
| Other averages for heart rate (15 kinds) | Worse than 29/30 | "Mean less 0.25 of the spread" fits activities better (0.71) but was found on them |
| Another wearer's published recovery equation, as it stands | 8.3 against 4.9 on the same days | Constants don't travel between people |
| A published strain curve (`3.76 + 8.53 ln(1+0.0106 load)`, e^(5.99(x−0.5)), maximum 190) | 0.35 days, 0.16 activities | Not rejected on quality: a good **independent reference** |

### 4.3 Recovery in detail, run again on 26 mornings [V]

Miss in points. All are refits of the same form; "WHOOP's inputs" means WHOOP's own HRV, resting rate, breathing and sleep score.

| | Left-one-out | Earlier only |
|---|---|---|
| WHOOP's inputs, whole sleep score | 6.47 | 7.60 |
| WHOOP's inputs, consistency taken out (published) | **5.39** (gain 1.08, 95 % 0.45 to 1.78; shuffled copies do as well 2.1 %) | **6.77** (gain −0.11 to 1.86; 3.0 %) |
| WHOOP's inputs, more taken out (0.30-0.40 instead of 0.19) | 5.16-5.35 | 6.39-6.41 |
| Band's inputs, whole | 6.33 | 7.60 |
| Band's inputs, consistency out | 6.28 (gain −0.62 to 0.78; 18.5 %) | 6.97 (4.0 %) |
| Control: another part taken out instead (WHOOP's inputs, gain) | need +0.79 and +0.66 (range touches 0), awake +0.47, efficiency +0.26, yesterday's strain −1.18 | |

| Usual window, consistency out, WHOOP's inputs | 7 | 10 | 14 | 21 | 30 (used) |
|---|---|---|---|---|---|
| Left-one-out | 6.03 | 5.36 | 5.88 | **5.17** | 5.39 |
| Earlier only | 7.82 | **6.59** | 7.09 | 6.71 | 6.77 |

**What this says.**
- *Verified on this data:* taking consistency out helps. The window hardly matters between 10 and 30 nights.
- *Verified:* the two newest mornings read far too high: 13 points on average with consistency out, 17 with the whole score, **the same with WHOOP's own inputs**.
- *Verified:* the closest pair of mornings by all four inputs differs by 18 WHOOP points. One pair; the next four pairs differ by 1 to 6.
- **New lead [H]:** the *level* of sleep consistency as its own term, with a minus sign, gains 2.45 points, where the best of a shuffled set reaches 0.95 one time in twenty (usually 0.23). It was found by looking through many signals on the
  same mornings. It might stand for something else that changes slowly (day-long rhythm, debt, time awake). A published fit from another wearer has the same sign.
- *From outside [R]:* that project needed 90-120 nights to get under 5 points, and its misses on neighbouring nights were still correlated.

### 4.4 Discoveries about WHOOP's numbers

| Finding | Class |
|---|---|
| Strain is measured from a resting rate averaged over weeks | **[E]**, strong |
| Need = base + strain part + debt − naps, nearly exact | **[E]**, very strong |
| WHOOP moved the base by about 18-20 minutes during December. When and why | **[U]** |
| A long sleep near a longer one is turned into a nap afterwards | Seen in the export |
| Sleep starts at the end of the last movement before five still minutes, whatever the heart rate (30 of 33 within a minute) | **[E]**, strong |
| Deep follows minutes with a steady heart rate (correlation 0.96) | **[E]** |
| WHOOP's average heart rate ≈ 29/30 of the plain mean | **[E]**; reason **[U]** |
| Nightly skin temperature is the middle value over the sleep | **[E]**, strong |
| WHOOP Age is a plain sum of habit years | Seen on its page |
| WHOOP can run one 35-hour day | One case |
| WHOOP can join two sleeps about two hours apart into one night | One case; on another day it called a sleep after 2.5 hours a nap |
| Sleep, recovery and strain are worked out on WHOOP's servers | Strongly inferred (pending states) |

### 4.5 Still open

1. What moves recovery besides HRV, resting rate, breathing and sleep? 2. What is "usual"? 3. Why 29/30? 4. How does WHOOP tell quiet rest from a nap? 5. When does it join two sleeps? 6. How does strain rise in the first hours?
7. When does the base need move? 8. What does REM follow? 9. Which activities did WHOOP find and which were started by hand? 10. Does WHOOP's daily step count equal the band's counter?
11. Why were 32 gaps (18 hours) missed while Wateen was running? 12. Does the band stop handing over history about 45 days after WHOOP last authorised it (a note in `UnlockWindow.swift`, source not recorded)?

---

## 5. Baseline to beat

**[V]** Build 486's rules, the app's own Kotlin code, run on the backup of 2 January against the export of 1 January, tuned as the phone was (on the import to 27 December). Made by `workspace.sh`.

**This is not independent validation.** Most nights helped shape the rules at some time. "Lean" is Wateen minus WHOOP. "Floor" is what you get by always guessing the middle of the other days: a formula must beat it clearly.

### 5.1 Table

| Metric | n | Average miss | RMSE | Lean | Worst | Close (limit) | Floor | To 27 Dec → from 28 Dec (n) |
|---|---|---|---|---|---|---|---|---|
| HRV, ms | 26 | **1.28** | 1.58 | −0.40 | 3.5 | 96 % (3) | 6.54 | 1.19 → 1.68 (5) |
| Resting rate, bpm | 26 | **0.43** | 0.63 | −0.15 | 2.3 | 92 % (1) | 2.65 | 0.33 → 0.84 (5) |
| Breathing, a minute | 26 | **0.16** | 0.19 | +0.10 | 0.5 | 92 % (0.3) | 0.35 | 0.16 → 0.14 (5) |
| Skin temperature, °C | 26 | **0.06** | 0.14 | 0.00 | 0.6 | 92 % (0.1) | 0.34 | 0.03 → 0.21 (5) |
| Blood oxygen, points (saved by the app) | 27 | 0.58 | 0.87 | −0.23 | 3.4 | - | - | - |
| Asleep, min | 26 | 12.9 | 35.9 | −6.2 | 179 | 88 % (15) | 112 | 5.0 → 46.1 (5) |
| Light, min | 26 | 13.8 | 20.8 | −7.0 | 72 | 77 % (20) | 45.7 | 10.6 → 27.6 (5) |
| Deep, min | 26 | 11.3 | 18.7 | −3.7 | 72 | 81 % (15) | 27.2 | 8.1 → 24.9 (5) |
| REM, min | 26 | 12.3 | 17.7 | +4.5 | 52 | 73 % (15) | 29.1 | 8.4 → 28.4 (5) |
| Awake, min | 26 | 9.2 | 20.4 | −5.1 | 96 | 81 % (10) | 12.7 | 4.4 → 29.2 (5) |
| Efficiency, points | 26 | 1.98 | 4.03 | +1.40 | 18 | 81 % (3) | 2.27 | |
| Sleep start, min | 26 | **0.35** | 0.82 | +0.12 | 3.9 | 100 % (10) | - | |
| Wake time, min | 26 | 13.0 | 55.7 | −11.8 | 284 | 92 % (10) | - | |
| Nap minutes | 11 | 3.4 | 4.4 | +0.5 | 9 | 100 % (10) | - | |
| Sleep need, min | 26 | 15.6 | 25.9 | −4.4 | 104; middle 8.3 | 65 % (15) | 64 | 17.3 → 5.8 (4) |
| Sleep debt, min | 26 | 5.4 | 13.1 | −2.0 | 61 | 88 % (10) | - | |
| Consistency, points | 25 | 2.2 | 3.2 | −0.7 | 9 | 76 % (3) | 12.8 | |
| Sleep score, points | 26 | 2.5 | 3.2 | +0.5 | 8 | 77 % (3) | 11.2 | 2.3 → 3.8 (4) |
| **Recovery, points** | 24 | **4.83** | 6.20 | +0.83 | 15 | 67 % (5) | 18.4 | 4.30 → 7.50 (4) |
| Day strain, recorded 90 % | 19 | **0.24** | 0.32 | −0.01 | 0.8 | 95 % (0.5) | 1.27 | |
| Day strain, under 90 % | 7 | 1.07 | 1.22 | −0.99 | 2.0 | 29 % (0.5) | - | |
| Calories, recorded 90 % | 19 | 78; middle 25 | 222 | −27 | 955 | 95 % (150) | 371 | |
| Calories, under 90 % | 7 | 81 | 102 | −78 | 177 | 86 % (150) | - | |
| Average heart rate, day, bpm | 19 | **0.38** | 0.50 | −0.09 | 1.05 | 89 % (1) | 2.47 | |
| Average heart rate, activity, bpm | 21 | 0.98 | 1.18 | +0.32 | 2.35 | 90 % (2) | 5.74 | 0.87 → 1.34 (5) |
| Highest heart rate, day and activity | 19, 21 | **0** | 0 | 0 | 0 | 100 % | - | |
| Activity strain, when found | 10 | 0.42 | 0.67 | −0.02 | 1.8 | 80 % (0.5) | - | |

Naps: 11 of 12 found, 1 extra. Activities: **10 of 21 found, 5 extra**. Nights missed: 0. The scorecard also prints the correlation, the 95 % range, 9-in-10 and first two thirds against last third.

### 5.2 Three readings of the same month
- **Formulas on full records:** the table above.
- **What the phone had saved:** recovery 5.1 off on 27 mornings, day strain 0.57 on 29 days. Worse, because older rules and missing hours are in it.
- **Everything refitted on the whole export** (`FIT=fresh`, so flattered): recovery 4.92, need 15.4, sleep score 2.50. **Refitting doesn't help.**

### 5.3 Data-quality limits
One broken night makes most of the newest sleep misses. Without it (25 nights; average, RMSE, worst):

| HRV | Resting rate | Breathing | Temperature | Asleep | Light | Deep | REM | Awake | Wake time |
|---|---|---|---|---|---|---|---|---|---|
| 1.19, 1.45, 2.6 | 0.35, 0.44, 1.2 | 0.16, 0.20, 0.5 | 0.04, 0.09, 0.4 | 6.3, 8.3, 21 | 11.5, 15.6, 41 | 8.9, 12.5, 33 | 11.4, 16.7, 52 | 5.7, 8.1, 27 | 2.1, 3.4, 11 |

Report **both** versions; don't drop the night quietly. Other known single causes: need's 104 minutes is one false nap, then 61 more as debt the next night; calories' 955 is one WHOOP day Wateen split in two; REM's 52 is the night with missing hours.
The broken night's morning isn't in the recovery, need and sleep score rows (the wake times are too far apart to match).

### 5.4 Protect

| Keep | Because |
|---|---|
| HRV, resting rate, breathing, skin temperature, oxygen | At or near what rounding and the sensor allow. The first two are protected by the owner |
| Day strain on well-recorded days; highest and average heart rate | Close, and checked on days that weren't used |
| Need's rule, sleep start | Nearly exact on WHOOP's own inputs, and passed on kept nights |
| Consistency, sleep score | Every alternative was worse held out |

---

## 6. REA

| Question | Answer |
|---|---|
| What | `rea-agents` 7.2.0 from npm, source github.com/morluto/rea, MIT licence. A tool server that opens apps and programs, follows their code and compares versions |
| How it was installed | At user level in the old cloud session, outside this repository, started as an MCP server (`rea mcp`) with Java 21. **Not in the repository and not in a new session**; install again only if needed |
| How it was checked | The server answered with 288 tools, and it inspected Wateen's own Android build correctly |
| What it gave | Proof that it can open and describe our own build |
| What it did **not** give | **None of the formulas, gains or findings in this file came from REA.** It can't fit formulas to data |
| WHOOP's app | Not touched. There was no copy, the iPhone app is encrypted, and search extracts of WHOOP's terms say they forbid decompiling (the full terms could not be read). Do not do it; a lawyer's question |
| Useful later for | Comparing two Wateen builds, checking what a release exposes, checking that a built app holds the expected constants |

---

## 7. Known issues

### 7.1 Recovery
Miss 4.83; 33 % of mornings more than 5 off; worst 15. Cause: the formula or a missing input (4.3). Proposed: treat it as a small-data problem. Few parameters, strong pulls toward known values, all choices inside the held-out loop, ranks and
directions as well as misses. Look at slow signals (consistency level, debt, time awake, training load over 7-28 days, time of waking). Honest expectation: telling forms 0.8 points apart needs about 125-250 mornings; here there are 26.

### 7.2 VO₂ max
Wateen 52, WHOOP 43: **one** WHOOP value. With no activity at all the formula still gives 49.7, so Nes 2011 can't reach 43 here. Two small causes: easy zone-1 minutes count as exercise (about +1.3); 5 beats are added to a resting rate that is
now the sleeping one (about −0.8). Nothing can be fitted to one number. Needs several WHOOP values or a real fitness test.

### 7.3 Sleep stages
Deep and light follow the night through one signal. REM is a line on total sleep. WHOOP itself agreed with a sleep lab on about 64 % of half-minutes [R], so its own stages carry error and the floor isn't zero. WHOOP's export has totals only, **no stage timeline**:
where Wateen puts the stages has never been checked. The unused parts: beat gaps and movement together, per-night normalising, light-deep-REM as one split with a fixed sum.

### 7.4 Naps
11 of 12 found, one extra (two hours of quiet rest). For the false one the band's own flag says "asleep" throughout, and heart rate and movement sit inside the real naps' range. WHOOP's way of refusing it is unknown. The missed one was a five-hour
evening sleep that Wateen counted as a night.

### 7.5 Days with missing hours
Strain 1 low on average, up to 2. The data never arrived. Filling in was tested and failed. What is fair: say that the day is incomplete (a display change, needs approval) or a lower bound. What prevents it: leave Wateen open in the background. **With the WHOOP
subscription over, turning listening mode off lets Wateen collect the history itself.** That is the owner's decision, not before the last export. Of the logged gaps, 23.4 hours in 14 gaps ended only when the app was opened by hand (most
likely swiped closed), 17.9 hours in 32 gaps happened while it was running, cause unknown [R].

### 7.6 Steps
Wateen uses the band's counter; counting rules lose under 1 %. WHOOP's 30-day average (about 9,000) against the band's 9,100 on well-recorded days [R]. No day-by-day WHOOP steps exist, so this can't be tested further without screenshots.

### 7.7 Calories
Middle miss 25 kcal. One day is 955 off because WHOOP ran it for 35 hours and Wateen started a new day at an evening sleep. C4, using `MainSleep` for finished days, is proposed, not built: it would remove a saved day, rests on one case and needs approval.

### 7.8 Synchronisation and working out the past again
- Late history now updates finished days (up to 30 days back, three in a pass).
- After a method change, saved days are worked out again once (method stamp), and the old list is kept in `days-before-update.json`.
- **Saved sleep stages and times of old nights are not redone** with new sleep rules, only resting rate, temperature, breathing and cut nights. So the phone's history mixes rules. In the newest backup no night carries `middleHR` yet: its saved resting rates were made before Build 486's rule.
- Imported WHOOP days are never changed. A saved recovery stays with its morning, except for the one pass after a method change.

### 7.9 Sleep broken by hours awake
One night: about two hours up in the middle. WHOOP joined the parts and counted the time between as awake; Wateen kept the first part. A joining rule is easy to write and impossible to test on one case. WHOOP's other behaviour (a nap after 2.5 hours) limits it. Needs more cases and approval.

---

## 8. How to do the next research

1. **Look at the data yourself first.** Open the CSVs and a few record files before reading section 4's conclusions closely. Plot, count, look for odd days.
2. **Verify, don't believe.** Run `workspace.sh`, compare with 5.1, then re-run the trials behind any claim you plan to rely on (8.1).
3. **Write your own baseline**, with your own matching code, at least for recovery, sleep and strain. Two independent implementations that agree are worth more than one.
4. **Question the targets too.** WHOOP's numbers are rounded, sometimes re-scored, and wrong in places. Is an average miss the right measure, or the direction of change, or the colour band?
5. **Try different kinds of models, not just new coefficients:**

| For | Kinds not tried, or hardly |
|---|---|
| Recovery | State that carries over days (Kalman filter, two-speed averages); ordering models on pairs of mornings; partial pooling toward the published equations (combine today's and whoop-formulas' instead of choosing); robust loss; monotone splines; symbolic search with a length penalty; a "strain yesterday × debt" interaction; HRV weighted toward deep sleep and the end of the night, as WHOOP's help page describes |
| Sleep | Hidden Markov or semi-Markov models on movement, heart rate and beat gaps together; change-point detection for ends and breaks; stage totals as shares that add up (compositional); frequency-domain heart rate variability |
| Naps, activities | Likelihood of "asleep" against "resting" from several signals over time; stating uncertainty instead of yes or no |
| Strain | The general published curve with only the maximum heart rate set; maximum estimated from zone percentages in `workouts.csv`; time-weighted resting rate |
| Calories | Fit with the day's length as WHOOP counts it |
| VO₂ max | Heart rate against walking or running speed from steps, if the data allows; otherwise leave it |

6. **Work only in the separate copy** (`<folder>/code`) or in Python outside the repository. Production code stays as it is.
7. **Prevent overfitting:**
   - Fix the question, the metric and the limit in writing before running.
   - Choose *everything* (features, window, form, penalty) inside the left-out loop. Report the held-out choice, not the best row.
   - Report left-one-out **and** earlier-only. Neighbouring days aren't independent: also leave out blocks of 3-5 days.
   - Compare with shuffled copies of the signal, and with the floor.
   - Count how many things were tried, and say so.
   - Give a 95 % range for the gain. A range across zero is not a gain.
   - Prefer a rule with a published basis and few constants. Test with the other wearer's published curve where there is one.
8. **Unseen data.** None is left from this wearer. Real tests now need: another person's export with consent (without the journal), a later short WHOOP subscription, or a lab measure. Don't call 28 December to 1 January "unseen" again.
   Do not go looking for other people's published exports: the owner's environment refused that, and it isn't consent.
9. **Interactions.** Any change to sleep, naps, resting rate or strain: score **everything** again with `score.sh` (3.18).
10. **Keep a leaderboard** in the private workspace, and add the averages to `MASTER_PROGRESS.md`:

| Date | Metric | Idea | Constants fitted | Tried in this family | Left-one-out | Earlier only | Shuffled | 95 % of gain | Other metrics moved | Decision |
|---|---|---|---|---|---|---|---|---|---|---|

**Why push back on the earlier work.** All of it came from one line of thinking on one person. Recovery has been "a weighted blend through an S-curve" since the first version, and every later trial changed its parts, not the idea. REM has always been a line with corrections.
The limits for stillness were found on the same sleeps they are praised on. Tuning coefficients again on 26 mornings will look like progress and won't be. A better answer is more likely to come from a different view of what WHOOP measures, from a missing
input, or from showing that the remaining gap is WHOOP's own noise, which would also be a real result.

### 8.1 Research scripts

All read the private workspace and print averages (some also print single mornings: keep the output private). Set `DATA=<folder> ZONE_SECONDS=10800`, and for the rows marked * also `RH=<usual resting rate> MAXHR=<maximum>`, taken from the workspace, never written down in the repository.

| Question | Where to run | Scripts, in order |
|---|---|---|
| Everything, one scorecard | repository | `Tools/analysis/parity/score.sh <folder> <name>` |
| Floors; before and after 28 December | `<folder>` | `floor.py` |
| Recovery: consistency, windows, 200 usuals, extra signals, free-form, swapped inputs | `<folder>` | `rec31.py`, `rec31b.py`, `rec31c.py`, `rec31d.py`, `rec31e.py`; `rec31f.py` after `im/lowjson.py` |
| The locked 14-night guess | `<folder>` | `lock14.py` |
| Sleep score, need | `<folder>` | `perf31.py`, `need31.py` |
| Activities * | `<folder>` | `act.py`, `act2.py`, `act3.py` |
| Holes in the records | `<folder>` | `holes.py`, `holes2.py`, `holes3.py` |
| Oxygen byte | `<folder>` | `ox2.py`, `ox3.py` |
| Asleep now * | `<folder>` | `asleep2.py` |
| Sleep ends, awake, stages, REM | `<folder>/im` | `data.py`, `app.py`, then `edge.py`, `edge2.py`, `awake4.py`, `full.py`, `bench.py`, `rem31.py` |
| Resting rate, HRV | `<folder>/im` | `vit3.py`, `lowjson.py`, `locked.py` |
| Average heart rate | `<folder>/im` | `c2.py`, `avghr.py`, `act_hr.py` |

Each finished in under two minutes on the newest data [V]. Not run again for this handoff **[R]**: `ecg.py` and `feat.py` (need `pip install sleepecg`), and in `Tools/analysis/parity`: `gaps`, `frozen_days`, `strain_gaps`, `strain_gaps_base`, `recovery_split`, `naps`, `vo2`, `relaunch`, `stages`,
`stages_signals`, `average_hr`, `finish`, `AgeTrial.kt`, `FinishTrial.kt`. Older scripts in `Tools/analysis/` and `Tools/analysis/study27/` copy rules from before 28 December.

**Known trap:** `im/app.py` is a Python copy of the sleep rules from **before** 28 December. It reports 25 nights that differ from the app. That is expected: its HRV agrees, its sleep times and resting rate don't. Use it as a test bench, never as "what Wateen says".

**To test a change in the real code:** edit `<folder>/code/wateen-android/shared/src/commonMain/...`, run `score.sh <folder> <new name>`, compare `im/card_new.txt` with `im/card_<new name>.txt`. Single nights are in `im/det_<name>.csv`.

---

## 9. Technical details

### 9.1 Repository

| Part | Path |
|---|---|
| iPhone app; project file made by XcodeGen | `Wateen/`, `project.yml` |
| Shared Swift calculations, tests | `Packages/WateenCore/Sources/WateenCore`, `Packages/WateenCore/Tests/WateenCoreTests` |
| Android app, shared Kotlin calculations | `wateen-android/app`, `wateen-android/shared` |
| Same-answers check | `wateen-android/parity` (`run.sh`, `make_input.py`, `compare.py`) |
| Old Android port, unused | `android/` |
| Research tools | `Tools/analysis/parity` |
| Research notes | `docs/research/parity`, `docs/research/Algorithm study 27 Dec 2026.md`, `docs/research/How WHOOP formulas work.md` |
| Every calculation change | `docs/ALGORITHM_CHANGES.md` |
| The owner's rules, how work is done | `CLAUDE.md`, `docs/handover/` |
| GitHub builds | `.github/workflows/build.yml` (iPhone), `.github/workflows/android-core.yml` (Android and same-answers) |

### 9.2 Commands

| What | Command | State |
|---|---|---|
| Kotlin calculation tests, no Android SDK needed | `cd wateen-android && ./gradlew :shared:jvmTest` | [V] |
| Baseline on the data | `Tools/analysis/parity/workspace.sh …`, `score.sh …` | [V] |
| The scorecard's own sums | `python3 -I Tools/analysis/parity/scorecard.py --test` | [V] |
| Swift tests | `swift test --package-path Packages/WateenCore` | On GitHub only; there is no Swift in the container. Passed on the last build |
| Swift against Kotlin | `wateen-android/parity/run.sh` (`KOTLIN_ONLY=1` skips Swift) | On GitHub; passed on the last build |
| Android app | `./gradlew :app:assembleDebug :app:testDebugUnitTest` in `wateen-android` | Needs an Android SDK; passed on GitHub |
| iPhone app | Only through GitHub (`build.yml`) | Passed |

Tools used: Java 21, Python 3 with numpy 2.5.3 and scipy 1.18.1.

**Pushing to `main` publishes a new iPhone build at once.** Never do it without the owner's yes for that exact change. Pushing to a working branch only runs the checks.

### 9.3 Tests
230 Swift and 174 shared Kotlin test functions, 389 in the Android app, all on made-up data. Any calculation change must go into **both** cores with the same test numbers and pass the same-answers check.

### 9.4 Backup and restore
- iPhone: `Wateen/Services/Backup.swift` (`export` line 50, `restore` 97). Restore reads everything first, puts the new data beside the old, then swaps, and goes back if anything fails.
- Android: `wateen-android/app/src/main/kotlin/com/wateen/app/backup/Backup.kt`. It can read an iPhone backup; the iPhone can't read an Android one [R].
- New fields in saved files must be optional, so older files still open. That is how `middleHR` and `oxygen` were added.
- Before any change that reworks saved days, keep the old list aside (`days-before-update.json` is the pattern).

### 9.5 Risks when building something
1. Changing sleep also changes the start of the day, so strain, steps and calories.
2. The saved history mixes rules (7.8). A new "usual" worked out over it can jump for a month.
3. The strain curve was fitted with the **middle** resting rate. Changing that input without refitting shifts every strain.
4. The fit from an import judges itself on its own days.
5. Age is the calendar year less the birth year unless the birthday is set, so maximum heart rate, calories and VO₂ max move a little every 1 January. The research script uses 2026 for the December data (`AGE_OVERRIDE` changes it).
6. New users have no WHOOP import: standard weights must work alone.
7. Arabic text and the design are out of scope here.

---

## 10. Rules that can't be broken

- Do not change Wateen's UI or design.
- Do not overwrite original datasets.
- Do not destroy historical records.
- Preserve working algorithms unless evidence supports changing them.
- Do not fabricate missing measurements.
- Do not claim exact WHOOP formulas without evidence.
- Do not overfit to the available personal dataset.
- **Do not publish or deploy without the owner's approval.**

Also standing: his health data never goes into the repository, GitHub's builds or any outside service. No getting around WHOOP's security, accounts or the band's locks. Logged lifting never changes strain. Ask before any change to calculations,
storage, privacy or cost. Write to him in short, plain words: he isn't a programmer; any approval question goes last, on its own.

---

## 11. What to do first

1. Read this file, then `CLAUDE.md`.
2. Look through the backup and the WHOOP export yourself.
3. Check the earlier findings: run `workspace.sh`, compare with section 5.1, re-run the recovery scripts against 4.3.
4. Make your own baseline.
5. Set up the separate research copy. The workspace folder is one; production code stays untouched.
6. Explore new approaches and combinations (section 8).
7. **Before any production change**, give the owner a prioritised roadmap: for each item the gap, the evidence, held-out results with sample size and range, what else it moves, the risk, and what data would settle it.

**Suggested order [H]:** recovery (slow signals, pooled models); how much of the remaining gap is WHOOP's own rounding and noise; REM as part of one joint sleep model; joining broken sleeps and days; activities; then VO₂ max, steps and stress once there is data.

### Not verified for this handoff
- Anything on a real Android phone.
- Stress, VO₂ max, steps and Wateen Age against WHOOP: older readings from screens, not in the two files.
- WHOOP's own pages and patents: mostly read through search extracts (`How WHOOP formulas work.md` says which).
- The 45-day history limit, the meaning of 29/30, and the meaning of the oxygen byte.
- How any of this fits a second person.
