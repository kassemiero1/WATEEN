# Algorithm study, 27 December 2026

An independent look at every Wateen score against WHOOP's, starting from the data and not from the
current code. Steps 1 and 2 of the plan were built the same day (see "Built" below). Averages only; the raw data stays out of the repo.

## What was used

- WHOOP exports to 27 Dec: 25 scored nights, 14 naps, 18 activities.
- Wateen backup to 24 Dec: about three weeks of second-by-second heart rate, beat-to-beat, motion and
  temperature. 18 nights, 13 full days and 16 activities had enough band data to compare.
- Screens: WHOOP Age on 23 and 27 Dec.
- Published work already collected in `How WHOOP formulas work.md`.

## How it was judged

- **Held out**: each night or day is scored by a formula that never saw it.
- **Sealed**: 25-27 Dec were opened once, after the formulas were locked.
- **One wearer**: nothing here shows how well it fits other people, except where an outside curve is named.

## Results

| Score | Now, average miss | Proposed, average miss | Verdict |
|---|---|---|---|
| Day strain (0-21) | 0.85 | 0.24 held out | Replace |
| Activity strain | 0.22 | 0.16 held out | Replace with it |
| Sleep need, on WHOOP's own sleep and strain | 6.5 min | 0.7 min, sealed nights | Replace |
| Sleep need, from the band | 31 min (middle night 16) | 27 min (middle night 10) | Naps are the rest |
| Sleep score, on WHOOP's own parts | 1.5 (sealed 2.1) | 1.2 held out (sealed 1.8) | Too close to call, keep |
| Recovery, on WHOOP's own inputs | 6.4 on 21-27 Dec | 3.8 on 21-27 Dec | Promising, not proven |
| Recovery, from the band | 5.0 | 6.6 | Keep the current one for now |
| HRV | 1.2 ms | nothing tried beat it | Keep |
| Resting heart rate | 0.5 bpm | the same | Keep |
| Breathing rate | 0.15 a minute | not retested | Keep |
| Deep / REM / light sleep | 16 / 11 / 25 min | about the same | Keep |
| WHOOP Age | 4.6 years older | WHOOP says 5.1 | Total close, parts differ |

"Now" for strain and recovery was partly tuned on the same days, so it is flattered.

## What was found

### Strain: the wrong resting heart rate

WHOOP measures effort above the **average resting heart rate of the last few weeks**. Wateen uses last
night's. After a bad night Wateen's strain came out too low. Any window from 7 to 28 nights works (0.23-0.30);
last night alone gives 0.81 with the same curve.

A curve fitted by someone else on a different WHOOP wearer lands within 0.35 on days and 0.16 on activities
here with only the maximum heart rate set, so the curve itself looks general:
`3.76 + 8.53 ln(1 + 0.0106 load)`, load = the sum over minutes of `e^(5.99 (x - 0.5))` where x, the share of
heart-rate reserve, is over 0.31.

It needs a maximum heart rate of 190. WHOOP's zone minutes, a separate measurement, fit best at 186-190.
Wateen's age formula gives 5-9 more.

Open: the curve starts near 3.4-3.8 with no load at all, so the first hours of a day need WHOOP's
readings before it can drive the live number.

### Sleep need: the rule is nearly exact

`need = base + strain part + debt - naps`

- **Debt** is 9/14 of last night's shortfall. After a night with roughly under 57 % of the need slept it is
  half. Never over 127 minutes. Wateen carries 0.8 of it.
- The 57 % is only known to lie between 52 and 62 %.
- **Strain part**: `12.4 (s / 10)^2.68` minutes, s the strain of the day before. Wateen's curve climbs too fast above a strain of about 14.
- **Base** rose by about 18 minutes on 13 Dec, after the first 11 scored nights. When WHOOP moves it is unknown.

From the band, most of what is left comes from one long rest on 10 Dec that Wateen counts as a nap.

### Recovery: two inputs explain it, but the proof isn't there yet

- On WHOOP's own numbers, HRV against your usual and sleep % explain nearly all of it. Resting heart rate,
  breathing, skin temperature, blood oxygen, yesterday's strain and sleep debt each made held-out nights
  slightly worse once those two were in.
- The first candidate, a running baseline, looked best on the older nights (4.1) and then missed the sealed
  ones by 8.3, where the current formula missed by 4.9. It was dropped.
- The next, HRV against the last 14 nights plus sleep %, is better on WHOOP's inputs and worse from the band.
  Its gain over the current formula is 0.8 points, give or take about 1.8. That is not a result.

### WHOOP Age

- WHOOP's parts add up exactly to its total, with no visible cut for overlap.
- Wateen charges too much for sleep consistency (2.2 years, WHOOP 0.9) and too little for strength
  (0.5, WHOOP 1.5) and sleep hours (0.7, WHOOP 1.1).
- Two nearly identical screens can't show the curves between the points, so nothing should be refitted.

## Plan

1. **Strain**: recent-weeks resting heart rate, the general curve, personal maximum heart rate. Settle the
   first hours of the day. Saved days worked out again, originals recoverable.
2. **Sleep need**: the debt rule and strain part above; base from the latest nights of an import.
3. **Recovery**: lock the current formula and the 14-night one, score both on the nights from 28 Dec, and
   change only if the new one wins from the band's own data.
4. **Naps**: use the band's long-rest mistakes to tighten detection.
5. **Keep**: HRV, resting heart rate, breathing, sleep stages, sleep score.

Each step in both apps, with the same test numbers, after Mazen's yes.

## Built, 27 December 2026

Strain, sleep need, nap minutes and the night cut in two, in both apps. The app's own code was then run on the
backup of 27 Dec, tuned only on the WHOOP export of 24 Dec, and compared with the export of 27 Dec:

| Average miss | Before, 25-27 Dec | After, 25-27 Dec | Before, all nights | After, all nights |
|---|---|---|---|---|
| Day strain (band worn 90 % of the day) | 0.70 (2 days) | 0.05 | 0.76 (16) | 0.24 |
| Sleep need | 72 min (3 nights) | 20 min | 32 min (22) | 21 min |
| HRV | 2.4 ms | 1.5 ms | 1.5 ms | 1.4 ms |
| Resting heart rate | 0.9 | 0.6 | 0.6 | 0.5 |
| Sleep score | 6.0 | 6.7 | 4.2 | 4.0 |
| Recovery | 2.7 | 2.7 | 4.7 | 4.6 |
| Activity strain | none those days | | 0.52 (9) | 0.41 |

- 25-27 Dec had no part in the tuning. The rule's own constants were settled on nights to 24 Dec, except joining a
  cut night, which was found on 27 Dec itself: its HRV and resting heart rate gains are not independent.
- Three nights and two days are few. The direction is clear for strain and need, the exact figures aren't.
- A day the band is worn for less than about 90 % still reads low, up to 2 strain points.
- Recovery and the sleep score did not really move, so their distance from WHOOP lies elsewhere.
- Maximum heart rate stayed at the age formula's, with a curve fitted for it.

## Second round, 27 December 2026

Built in both apps after the first. Same test: the app's own code on the backup of 27 Dec, tuned only on the WHOOP
export of 24 Dec.

| Average miss | Before, 25-27 Dec | After, 25-27 Dec | Before, all | After, all |
|---|---|---|---|---|
| Sleep consistency | 17.8 (3 nights) | 2.4 | 11.7 (21) | 2.7 |
| Sleep score | 6.7 | 3.0 | 4.0 (22) | 2.2 |
| Recovery | 2.7 | 3.3 | 4.6 (20) | 3.9 |
| Calories (band worn 90 %, WHOOP day under 30 h) | 2.6 % (2 days) | 1.2 % | 4.3 % (14) | 1.6 % |
| Sleep need | 19.5 min | 19.5 min | 20.8 min | 20.9 min |

- **These are kinder than new days will be.** The shapes of consistency and calories were chosen on all of these
  nights. Choosing them again without the night or day being judged gave 1.8 points for consistency (on WHOOP's own
  sleep times) and 1.4 % for calories.
- Recovery's level: with each morning left out of its own fit, 5.4 to 4.7; fitting only on earlier mornings, 5.8 to
  5.4. Its last three nights got slightly worse, too few to say more.
- Consistency on the band's sleep times is only as good as the times: naps start and end about 6 minutes off, nights 13.
- Refitting the sleep score's own curve gained nothing (2.6 both ways), so it stayed.
- Harris-Benedict fitted better than Mifflin-St Jeor with every active curve tried. WHOOP hasn't said which it uses.

**Tried and left out**: recovery without its own sleep-consistency part (gain 0.07, could be 0); recovery from HRV alone
(worse from the band); new start and end rules for sleep (within WHOOP's own rounding).

**Still off**: the false nap of 10-11 Dec, whose signals look like sleep; the 26 Dec nap, 199 minutes against WHOOP's
155, which is most of that night's need miss; 19 Dec, where WHOOP split the day elsewhere; days the band was partly off.

## Not looked at again

Stress and VO2 max. The export holds neither, and one or two screenshots are too few to fit anything to.

## Data still needed

- A Wateen backup and a WHOOP export from the last possible day.
- The maximum heart rate WHOOP shows.
- WHOOP's strain a few times in one morning, with the time.
- Another wearer's export and backup: without one, nothing here is known to hold for other people.
