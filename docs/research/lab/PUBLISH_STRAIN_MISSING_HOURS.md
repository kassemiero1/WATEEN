# For the publishing chat: strain and calories on days with missing hours

One change only. Written 2 January 2027 by the algorithm chat. Read `CLAUDE.md` first.
Evidence: `docs/research/lab/LEADERBOARD.md` on branch `claude/laughing-dijkstra-l10lb4`.

**Permission.** This file is not approval. Build and test it on a working branch. Push to `main` only after Mazen says yes to publishing this change, in your chat.

## What changes

When 10 % or more of a **finished** day has no band records, add an estimate for those hours, worked out from the steps the band counted through them.
The band's step counter keeps running while nothing reaches Wateen, so the steps are measured, not guessed.

| Days with missing hours (7) | Now | New |
|---|---|---|
| Strain, average miss from WHOOP | 1.07 | 0.50 |
| Calories, average miss | 81 | 42 |

Full days (19) stay exactly as they are: 0.24. One person, one month, and the same month was used to find it: promising, not proven.

## The rule

A **hole** is 2 minutes or more between two half-minute epochs (or between a day's edge and the nearest epoch) with **no records at all**.
Records without a heart rate are a band that was taken off. That is not a hole.

```
hours = length of the hole inside the day
rate  = steps counted through the hole / hours

strain load added     = hours x (0.777  + 0.0672 x rate^0.8)
active calories added = (BurnModel's perReserve) x 1.72 x hours x (0.1527 + 0.0005 x rate^1.2)
```

- Steps through a hole = the `steps` of the first epoch after it. `Epoch.build` already puts them there, with its limits for restarts and 4 a second.
- To see holes at the day's edges, build a second list of epochs from 12 hours before the day to 24 hours after it. Use it **only** to find holes.
- A hole that crosses the day's start or end counts only for the part inside, with the same share of its steps.
- No record after the last hole: 0 steps.
- Use it only if the day is finished (`span.end` is set), the day is `measured` / has 20 or more heart rates, and the holes add up to 10 % or more of the day.
- New strain = `StrainScore.fromLoad(load + added load)`. Keep the new load in `load` too. `trimp` and zone minutes stay as measured.
- Calories: add to active only. Resting calories already cover the whole day.

Check numbers (give both cores the same tests):

| Hole | Load added | Calories part, before perReserve |
|---|---|---|
| 6 h, 0 steps | 4.662000 | 1.575864 |
| 5 h, 1,000 steps | 27.174667 | 3.794664 |
| 2 h, 3,000 steps | 48.249204 | 11.664077 |

Also test: 9.9 % missing changes nothing; a full day changes nothing; a band off the wrist changes nothing; the day still running changes nothing; a hole across midnight sleep start is split.

## Where

| | iPhone | Android |
|---|---|---|
| New file with the rule | `Packages/WateenCore/Sources/WateenCore/Analytics/HoleFill.swift` | `wateen-android/shared/.../health/HoleFill.kt` |
| Used for a finished day | `Wateen/Bluetooth/DayHistory.swift`, at `StrainScore(epochs:` (line 114) and `EnergyBurn(epochs:` (line 128) | `health/PastDay.kt`, the same two places |
| Work saved days out again once | `Wateen/Bluetooth/WhoopTuningStore.swift`, `days`: `.0` to `.1`, with a dated comment | `WhoopTuner.kt`, `DAYS`: `.0` to `.1` |

- Add to the base `StrainScore` before `choice.strain(...)` gets it.
- **Do not raise `method`.** Nothing is fitted again.
- Don't touch the day in progress (`BandInsights.swift`, `Today.kt`): its missing hours may still arrive.
- Don't touch `strainPoints`, `StrainScore.init`, activities, steps, sleep or zones. Logged lifting still never changes strain.
- When missing records arrive later, `SavedDays` works the day out again and the estimate shrinks by itself.

The tested Kotlin:

```kotlin
object HoleFill {
    data class Hole(val hours: Double, val steps: Double)
    private const val SHORTEST = 120.0

    /** Holes in [from, to). [records] may run past both ends, so a hole there has its steps too; it counts for its share. */
    fun holes(epochs: List<Epoch>, from: Moment, to: Moment): List<Hole> {
        val e = epochs; val out = mutableListOf<Hole>()
        fun add(a: Moment, b: Moment, steps: Double) {
            val whole = b.since(a); val part = minOf(b.t, to.t) - maxOf(a.t, from.t)
            if (part >= SHORTEST && whole > 0) out += Hole(part / 3600, steps * part / whole)
        }
        if (e.isEmpty()) return out
        if (e.first().start > from) add(from, e.first().start, e.first().steps.toDouble())
        for ((a, b) in e.zipWithNext()) add(a.start + Epoch.LENGTH, b.start, b.steps.toDouble())
        val last = e.last().start + Epoch.LENGTH; if (last < to) add(last, to, 0.0)
        return out
    }
    fun load(h: List<Hole>) = h.sumOf { it.hours * (L0 + L1 * (it.steps / it.hours).pow(LP)) }
    /** In minutes at the model's full effort. */
    fun effort(h: List<Hole>) = h.sumOf { it.hours * (C0 + C1 * (it.steps / it.hours).pow(CP)) } * 1.72
    const val LP = 0.8; const val L0 = 0.777; const val L1 = 0.0672
    const val CP = 1.2; const val C0 = 0.1527; const val C1 = 0.0005
}
```

## What to expect on his saved days

- Strain and calories rise on about 8 of 28 days, never fall. The largest rises are 2.6 strain and 252 calories.
- Sleep need rises by up to 10 minutes on the nights after those days. Sleep score and recovery drop by 1 point on two or three days.
- Everything else must be identical. If a day with all its records changes, something is wrong: stop.

## Before asking him to publish

1. Same change in Swift and Kotlin, same tests, `wateen-android/parity/run.sh` passes. Add a made-up day with a hole to it.
2. The list of saved days is kept aside before the days are worked out again (`days-before-update.json`). Imported WHOOP days and all raw records stay untouched.
3. A dated entry in `docs/ALGORITHM_CHANGES.md`. Averages only: the repository is public and his health data never goes in.
4. No change to the design. A filled day is partly an estimate; **ask him** whether the app should say so. Don't add it unasked.
5. Ask him for a fresh backup before he installs it.

## Do NOT include

- **The new recovery formula.** The gain is small and could be luck, and it ignores resting heart rate and breathing.
- **The sleep score idea** (rests on 3 nights), and anything for REM, naps or activities.
- **Turning listening mode off.** Not before his last WHOOP export.
