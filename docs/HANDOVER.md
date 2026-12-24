# Wateen handover (21 Dec 2026)

> **Superseded by `docs/handover/` (22 Dec 2026).** Start with `docs/handover/MASTER_HANDOVER.md`;
> this shorter first version is kept for reference.

For the next Claude session working on Wateen. Read this whole file first, then
`docs/ALGORITHM_CHANGES.md` (every calculation change, with the evidence) and
`docs/WATEEN_REPAIRED_ISSUES.md` (past bugs and how they were verified).

The owner is **Mazen**. He is not a programmer: explain things simply and briefly, with
no technical words where plain ones work. Put any question that needs his approval at
the very end, in its own short paragraph, naming exactly what would be done.

---

## 1. What Wateen is

An iPhone app (SwiftUI, iOS) that reads Mazen's **WHOOP 5.0 band** over Bluetooth and
works out its own sleep, recovery, strain, stress, vitals, etc. on the phone. The goal
set by Mazen: **look and behave exactly like the WHOOP app, and give numbers as close as
possible to WHOOP's**, while keeping Wateen's own features (Nutrition, Lab, Coach,
Arabic, Ramadan, prayer times, backups). His words: "Make everything like whoop",
"I need you to be accurate... Don't compromise, I want the best quality", "as close as
possible to whoops data".

He wears the band with the WHOOP app as well, so every day there is a WHOOP number to
compare against. He sends screenshots of both apps side by side.

## 2. Where everything lives

| What | Where |
|---|---|
| Code (the only thing a cloud chat needs) | GitHub **`kassemiero1/wateen`** (private) |
| Published app | `main` branch. Every push to `main` builds a release "Latest build (#N)" on GitHub (a *prerelease*: list with `releases?per_page=1`, not `/releases/latest`). Last one: **#377** (commit `892ac4c`). |
| This session's work branch | `claude/brave-gauss-2pllkh` (= main + this handover, the analysis tools and CLAUDE.md) |
| iOS app | `Wateen/` (App, Bluetooth, DesignSystem, Features/*, Resources, Services) |
| Calculations | `Packages/WateenCore/Sources/WateenCore/Analytics/` (Sleep.swift, SleepScore.swift, Recovery.swift, WhoopTuning.swift, Workouts.swift, ...) and `Bakeoff/` (Lab method versions) |
| Tests | `Packages/WateenCore/Tests/WateenCoreTests/` (CoreTests, BandAnalyticsTests, WhoopTuningTests, ...), UI audits in `WateenUITests/` |
| Arabic text | `Wateen/Resources/Localizable.xcstrings` (see section 5) |
| Analysis scripts (Python copies of the algorithms) | `Tools/analysis/` (see its README) |
| WHOOP formula research | `docs/research/How WHOOP formulas work.md` |
| WHOOP reference notes, screenshots, evidence reports | Mazen's Mac: `~/Desktop/WATEEN` (incl. `research/evidence/reports`: stage1_report.md, stage2_report.md, screen_inventory.md). Only reachable if he connects his Mac. |
| WHOOP screen recordings | Mazen's Mac, iCloud Drive: `~/Library/Mobile Documents/com~apple~CloudDocs/Wateen records` ("the cloud drive" means this, not Google Drive) |
| Mazen's health data (Wateen backups, WHOOP exports) | **Not in the repo, ever.** He uploads them to the chat. The copies used in this session were in a temporary folder that is gone after this chat. Ask him for fresh ones. |

## 3. Mazen's standing rules (keep all of them)

- **Never push to `main` without his explicit go** for that change. A push to main publishes a release to his phone.
- Ask before: calculation changes (he has broadly asked for "closer to WHOOP", but still show results and get a yes before publishing), data storage changes or migrations, privacy/security, anything that costs money, destructive actions.
- **Never break or wipe stored data.** He installs each build as an update over the old app. Keep bundle id `com.wateen.app`. Any change to saved data must be a careful one-time migration that keeps everything.
- **No mock/fake data in the app's screens** (demo mode is separate and OK).
- **Logged lifting must never change Strain.** Strain stays heart-rate based.
- Arabic is **simple modern فصحى with Western digits** (123). Brand wordmark "وتين". The ring+و logo never mirrors in right-to-left.
- **Nutrition and Lab are Wateen-only**, styled like WHOOP.
- Weather stays removed. Light mode stays available.
- Dock (bottom bar): **Today, Nutrition, Health, Lab, plus the Coach button**.
- "Wateen old setup is good, leave it": don't restyle onboarding or band pairing.
- Use **GitHub CI only** to build and test. Don't use his Mac for builds.
- His personal health data stays out of the repo, out of CI and out of any outside service.
- Approved earlier (6 Dec): non-activity stress excluding logged activities, VO2 max history, "My memory" tabs, Coach chat history saved on the phone; WHOOP's Strain Target screen with on/off and "set your own goal".
- Settings > Privacy, Language, Tutorials, About: Claude designs them in WHOOP's settings-list style (no recording exists).
- WHOOP has no in-app podcast player: a podcast card opens the article, which links to Spotify/YouTube.
- PR #3 is marked "keep separate, do not merge". Don't merge PRs he didn't ask for.
- No model names/identifiers in commits, code or docs.

## 4. How to build, test and publish

There is no Mac in the cloud: Swift can't be compiled in the chat's container. Everything
goes through the GitHub Actions workflow `build.yml`.

```bash
# Run checks on the work branch (core tests + build + screen audits in Arabic and English).
gh api -X POST repos/kassemiero1/wateen/actions/workflows/build.yml/dispatches \
  -f ref=<branch> -f 'inputs[jobs]=audit' \
  -f 'inputs[audit_variants]=arabic-western,english-western' \
  -f 'inputs[audit_only]=today,todayWhoop,todayPast,health,sleep,recovery,vitals'
# (audit_only empty = every screen. jobs can also be crawl, responsive, profile.)

gh api "repos/kassemiero1/wateen/actions/runs?branch=<branch>&per_page=1"   # find the run
gh api repos/kassemiero1/wateen/actions/runs/<id>/jobs                     # job results
gh api repos/kassemiero1/wateen/actions/jobs/<job id>/logs                 # logs
gh api -X POST repos/kassemiero1/wateen/actions/runs/<id>/rerun-failed-jobs

# Publish (only after Mazen says yes, and only after every check passed):
git fetch origin main && git merge-base --is-ancestor origin/main HEAD \
  && git push origin <branch>:main
# then wait for the main run and check the release "Latest build (#N)".
```

Known quirks:
- A new dispatch on the same branch **cancels** the one running.
- The audits sometimes fail with "Timed out while launching application via Xcode". That's the simulator, not the code: rerun the failed jobs.
- `gh pr ...` and GraphQL don't work; use `gh api` (REST).
- A Stop hook requires everything to be committed and pushed before ending a turn.

## 5. Conventions

- Comments in the Swift code record **why** a number is what it is, with the evidence (dates, how many nights, error before/after). Keep doing that; it's how the next session knows what's safe to change.
- Every calculation change gets a section in `docs/ALGORITHM_CHANGES.md`.
- When calculation results change for saved days, bump `WhoopTuningStore.method` (now **8**) so every phone retunes and reworks saved days.
- Arabic strings: edit `Localizable.xcstrings` with Python, `d = json.load(...)`, then write `json.dumps(d, ensure_ascii=False, indent=2) + "\n"` (round-trips the file exactly). Every new user-facing English string needs its Arabic (simple modern فصحى).
- Test changes **on Mazen's real data against WHOOP's numbers first** (section 7), with held-out checks (tune on some days, test on the others). Only then change Swift. A change that only looks better on the days it was tuned on is overfitting; don't ship it.

## 6. Where the numbers stand (Mazen's data, 2-20 Dec 2026)

Average distance from WHOOP:

| Metric | Now | Notes |
|---|---|---|
| Sleep start / end | 6 / 5.5 min | |
| Time asleep | ~10 min | |
| Deep / REM / light | 16 / 7.5 / 15 min | WHOOP-style split ("whoopSplit"), #370 |
| HRV / resting HR | 1.2 ms / 0.6 bpm | already very close |
| Breathing rate | 0.13 /min night to night | new steadier method, #377 |
| Sleep need | ~39 min (17 with WHOOP's naps) | errors mostly from nap detection |
| Sleep score | ~4 points (1.2 on WHOOP's own inputs) | new S-curve, #377 |
| Recovery | ~5.3 points (6.1 before #377) | 4.9 is the floor with WHOOP's own inputs: the rest is WHOOP's secret formula |
| Day strain / activity strain | 0.6 / 0.3 | |
| Calories | ~4 % | |

Recent releases: #370 stage split; #375 recovery S-curve, sleep need without floor and
0.8 debt, all naps counted, night ends at real wake-up, Health Monitor "very elevated"
states; **#377 steadier breathing on WHOOP's scale (saved nights redone once) and the
sleep score S-curve** (from github.com/majcheradam/whoop-formulas, MIT).
**Mazen has NOT installed #377 yet** (as of 21 Dec evening).

## 7. Open problems (do these first, in order)

Mazen needs to upload a **new Wateen backup with raw band data** (made before he installs
#377) and a **new WHOOP export including 21 Dec**. Ask for both at the start.

**Update:** 1, 2, 3 and 5 are fixed on branch `claude/affectionate-volta-6ppec5`, not published
(needs Mazen's go); see the last section of ALGORITHM_CHANGES. 5 was checked in his phone's log.
4 waits for his test of the band; 6 needs more weeks of data. Run `Tools/analysis/scorecard.py` first.

1. **21 Dec, big gaps** (app #375): WHOOP sleep 76 / recovery 77 / strain 11.4, Health
   Monitor 5/5 in range; Wateen 57 / 49 / 12.3 and "High skin temperature". Sleep times
   match (WHOOP 4:25-10:17 AM, 5:48 asleep; Wateen 4:23-10:17, 5:33). Main suspect:
   **sleep need after an evening sleep**. On 20 Dec he slept 5:22-10:37 PM, then again
   from 4:25 AM. WHOOP probably counts the evening sleep toward the next need; Wateen
   likely carries a big debt. Check need, debt, consistency, the skin-temp flag (why
   "High" when WHOOP says in range) and how recovery follows.
2. **Mosque trips counted as activities.** 21 Dec 3:11-3:32 PM "Activity, strain 5.7":
   really a 5-minute walk to the mosque, prayer, 5-minute walk back. WHOOP logged nothing.
   He goes to the mosque several times a day. On 2-20 Dec Wateen logged 6 activities WHOOP
   didn't. In band data they overlap with WHOOP's real short activities on heart rate,
   steps and movement, so look at the shape (walk, then still/prayer movements with HR
   coming down, then walk) using 21 Dec as the confirmed example. Rules: `WorkoutDetector`
   in `Analytics/Workouts.swift` (50 % of HR reserve, dips 3 min, join 8 min, 12 min,
   TRIMP 10). Also: a real walk should be labelled "Walking", not "Activity".
3. **Resting awake on the bed shown as a nap.** 21 Dec 7:17-7:50 PM "Nap" while he was
   awake resting on his bed, and the nap ended "now", so it was shown while still going.
   Fix: (a) never show a nap until it has ended with clear wake after it (WHOOP waits);
   (b) separate quiet rest from sleep (heart rate/HRV/movement patterns), checked against
   every real WHOOP nap so none are lost. Code: `NapDetector` in `Analytics/SleepScore.swift`
   (`detect`, `all`), used from `Wateen/Bluetooth/BandInsights.swift` and `NightNeed.swift`.
4. **Band vibration "Max" alarm.** Band strength is fixed by the motor; Wateen can only buzz
   longer/denser. Waiting for Mazen to try in Settings > Band alerts > effect tester (Repeats 7):
   `47, 152` (today), `47,47,47,47,47,47,47,47`, `118`, `14 x8`, `52 x8`, and say which is
   strongest. "Max" (`47 x8`) is now an option in `AlarmStrength`, still unfelt on a real band; while
   waking someone, `WakeLoop.swift` alternates it with Strong.
   The band command also has a per-slot loop field (`HapticPattern.loopControl`, 2 bits per
   slot, now always 0) that can stretch each buzz; test it on the band before using it. The
   effect numbers look like a common vibration chip's library (47 = buzz 100 %, values 128+
   = pause in 10 ms steps), but that is a guess, not a published spec.
5. **Missed night of 15 Dec** (old task): find why iOS stopped Wateen in the background that
   night and fix it. Not verified on the phone yet.
6. **Recovery's last gap.** On days like 20 Dec (WHOOP 51, Wateen ~40) even WHOOP's own inputs
   give ~43 with Wateen's formula. Tried and rejected (worse on held-out days): reweighting,
   HRV last-week-vs-last-month, one-sided breathing penalty, steeper rise above baseline.
   The whoop-formulas recovery equation needs months of history (it was 7 points off with 30
   nights); revisit when Mazen has ~90 nights of both (around March 2027).

## 8. How to work better than this session did (suggested)

- **One "scorecard" command.** Turn `Tools/analysis` into a single script that takes a backup
  and a WHOOP export and prints every metric's distance from WHOOP, per day and on average,
  plus a held-out version. Run it before and after every algorithm change and paste the
  before/after table in the commit and in ALGORITHM_CHANGES. (Right now the checks are spread
  over many small scripts with hard-coded folder names like `bk21`, `wh20`.)
- **Keep the Python copies in step with Swift.** Every Swift calculation change should change
  the matching Python, or the next comparison silently tests old logic. Better still, add a
  Swift test that replays a small, made-up night through both and checks they agree.
- **Look at the whole day, not one metric.** Today's sleep-need problem drags down sleep score
  and recovery; the mosque walk adds strain. Trace a bad day from start to finish before fixing.
- **Check WHOOP's behaviour from his screenshots and recordings** before inventing rules (naps
  shown only after waking, walks labelled "Walking", etc.).
- **Short replies to Mazen**: what changed for him, numbers in a small table, one question at the end.

## 9. Memory

This repository also has Claude Code memory notes (project rules and approvals). They say the
same as section 3. If anything here disagrees with what Mazen says now, what he says now wins.
