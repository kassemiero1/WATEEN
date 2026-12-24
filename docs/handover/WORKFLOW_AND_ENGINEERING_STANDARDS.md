# Wateen: workflow and engineering standards

How work on Wateen should be done from 22 Dec 2026 on. It is written from what went well and what
went wrong in the sessions up to #378. Improve it when you find a better way, and note the change
at the bottom.

## 0. What went wrong before (the reasons for these rules)

| Problem seen | Example | Rule that prevents it |
|---|---|---|
| Good averages, bad days | 2-20 Dec recovery averaged 5.3 points off, yet 21 Dec was 28 off | Scorecard shows worst days, not only the mean (section 3) |
| Fixing one metric while the cause is upstream | Recovery tuned while sleep need was wrong | Trace a bad day end to end before fixing (section 2) |
| Rules invented without checking WHOOP's behaviour | Naps shown while ongoing; mosque walks counted as activities | Check WHOOP's screenshots or recordings for the behaviour first |
| Python copies drifting from Swift | Harness scripts re-implement Swift by hand | Parity tests (section 5) |
| Checks spread over 40+ scripts with hard-coded folder names | `bk21`, `wh20` paths | One scorecard command |
| Context lost between chats | Re-deriving facts each session | Handover docs updated at the end of each task (section 8) |
| Simulator flakes mistaken for bugs | "Timed out while launching application via Xcode" | Rerun failed jobs once before investigating |
| Mazen approving things he couldn't evaluate | Technical summaries | Plain before/after tables and one clear question |

## 1. Stages of every task

Each task goes through these stages. Small tasks can pass through quickly, but not skip any.

1. **Understand.** Restate the goal in one sentence. Gather evidence: Mazen's screenshots, WHOOP
   reference (the Mac library or the recordings), his data. Write down what "done" looks like and
   how it will be measured.
2. **Inspect.** Read the code involved and its callers (`grep` for every use). Read the relevant
   sections of `ALGORITHM_CHANGES.md` and `WATEEN_REPAIRED_ISSUES.md` so you don't undo a past fix.
3. **Diagnose** (bugs and accuracy). Reproduce on data first. Find the root cause and show it with
   numbers or a trace. Keep "observed" and "suspected" apart.
4. **Plan.** List the change, the files, the risk, what could regress, and how it will be verified.
   For anything in section 6's "ask first" list, show Mazen the plan in plain words and wait.
5. **Implement.** Smallest change that fixes the root cause. Comments say *why*, with the evidence
   (date, nights, before/after error). No drive-by rewrites.
6. **Verify.** Unit tests, scorecard (held out), CI audits of affected screens in Arabic and
   English, check the screenshots against WHOOP's. Data migrations tested on a copy of a real backup.
7. **Review.** Re-read the diff as a reviewer: edge cases (no data, first day, demo mode, Arabic,
   midnight, missed night, imported vs band days), performance on the main thread, saved data.
8. **Report and publish.** Plain summary with a before/after table. Publish only after Mazen says
   yes. Update docs (section 8).

## 2. Debugging and root cause

- Start from the user-visible symptom on a specific day (his screenshot), then walk the pipeline:
  band records → epochs → sleep detection → stages → HRV/RHR/breathing → need/debt → sleep score →
  recovery → Health Monitor; and records → activity detection → strain → calories.
- At each step compare with WHOOP's value for that day (export CSV or screenshot). The first step
  that differs is where the fix belongs.
- Write the trace into the task notes. If you can't reproduce it, say so; don't guess-fix.
- Keep the confirmed examples Mazen gives (e.g. 21 Dec 3:11-3:32 PM = mosque walk + prayer, not an
  activity; 21 Dec 7:17-7:50 PM = awake on bed, not a nap) as test cases.

## 3. Measuring accuracy (the scorecard)

**Built in part** (22 Dec): `Tools/analysis/scorecard.py` has need, sleep score, recovery, asleep, HRV,
RHR, breathing, skin temp, naps and activities, with bias, worst nights and `--json`. Still to add: sleep
times, stages, strain, calories, Health Monitor flags, held-out runs. The goal: it takes a Wateen
backup folder and a WHOOP export folder and prints, for every metric (sleep times, asleep, stages,
HRV, RHR, breathing, skin temp, need, sleep score, recovery, day strain, activities matched/extra/
missed, calories, Health Monitor flags):
- per-day Wateen vs WHOOP and the difference;
- mean absolute error, the 3 worst days, and the bias (Wateen higher or lower);
- a held-out version for anything fitted (fit on half the days, score on the other half; also
  leave-one-out where cheap);
- a JSON output so two runs can be diffed (before vs after a change).

Standards:
- **Every calculation change reports before/after from the scorecard** in the commit message and in
  `ALGORITHM_CHANGES.md`. Held-out numbers decide; in-sample improvements alone don't count.
- A change that improves the mean but makes any single day more than 5 points worse (scores) needs
  a stated reason.
- Never tune on the days used to report the result. If there are too few days to avoid it, say so next to
  the numbers and check again on nights recorded afterwards.
- Look at the result without the best-improved day too: one day can carry the whole average.
- Data stays in `Tools/analysis/data/` (git-ignored) or the scratchpad. Never in commits, CI, issues.

## 4. UI work against WHOOP

- Evidence first: find the WHOOP screen in `WHOOP-REFERENCE` (Mac) by its SCR number, or a frame
  from a recording. Measure (points, colours, font size/weight, spacing, radius) from the image;
  `design-system/design-system.md` has measured values.
- Note in the code comment which screenshot/recording a size came from.
- Verify with the CI screen audit for that screen in **both** `english-western` and
  `arabic-western`; put WHOOP's image and Wateen's next to each other and compare region by region
  (header, cards, chart, text). Check right-to-left layout and that numbers stay left-to-right where
  WHOOP's do.
- Don't restyle onboarding/pairing. Keep Nutrition/Lab in WHOOP's language, not a different one.

## 5. Code quality standards

- **Health logic lives in WateenCore**, not in views, so it can be unit-tested (see audit A4: the
  Health Monitor rule sits in `VitalsView.swift`). New rules: pure functions with tests.
- **Tests:** every bug fix adds a test that fails before the fix. Every calculation constant change
  updates the tests that pin it. Every data migration gets a test on synthetic saved data,
  including running twice (must be idempotent) and missing files.
- **Python/Swift parity:** when Swift changes, update the Python copy in the same commit, and add a
  small fixture (made-up night) whose result both must produce.
- **Saved data:** never silently drop or truncate it. Writes that can fail are logged
  (`connection-log.txt` or a diagnostics log) rather than `try?` and forget.
- **Main thread:** heavy work (epoch building, retuning) off the main thread; the CI `profile` job
  checks scrolling and tab switches.
- **Strings:** every user-facing English string gets simple modern فصحى in `Localizable.xcstrings`
  (edit with Python `json` and write `json.dumps(d, ensure_ascii=False, indent=2) + "\n"`).
- **Size:** files over ~800 lines are split when touched for other reasons (TodayView 1,720,
  SleepPage 1,464), never in a standalone big-bang refactor without approval.
- No force-unwrap crashes on data paths, no `try!`, no `fatalError` (currently zero; keep it so).

## 6. Decisions and approvals

**Ask Mazen first (plain words, question last):** publishing to `main`; calculation changes
reaching his phone; changes to saved data/migrations; privacy/security; costs; deleting anything;
architecture changes (new persistence, new dependencies, moving logic between targets at scale).

**Safe without asking (still reported):** docs, tests, analysis scripts, CI-only changes that don't
publish, investigation, branches other than `main`.

For architecture decisions write a short decision note (problem, options, choice, why, how to
undo) at the end of `MASTER_HANDOVER.md` section 8 or a new `docs/decisions/` file.

## 7. Build, test, publish (commands)

```bash
# Dispatch checks on a branch (core tests + build + screen audits)
gh api -X POST repos/kassemiero1/wateen/actions/workflows/build.yml/dispatches \
  -f ref=<branch> -f 'inputs[jobs]=audit' \
  -f 'inputs[audit_variants]=arabic-western,english-western' \
  -f 'inputs[audit_only]=today,todayWhoop,todayPast,health,sleep,recovery,vitals'
gh api "repos/kassemiero1/wateen/actions/runs?branch=<branch>&per_page=1"
gh api repos/kassemiero1/wateen/actions/runs/<run id>/jobs
gh api repos/kassemiero1/wateen/actions/jobs/<job id>/logs
gh api -X POST repos/kassemiero1/wateen/actions/runs/<run id>/rerun-failed-jobs

# Publish, only after Mazen's yes and green checks (fast-forward only)
git fetch origin main && git merge-base --is-ancestor origin/main HEAD \
  && git push origin <branch>:main
gh api "repos/kassemiero1/wateen/releases?per_page=1"    # "Latest build (#N)" is a prerelease
```

Notes: a new dispatch on the same ref cancels the running one; simulator launch timeouts are
flakes (rerun once); `gh pr` and GraphQL don't work from cloud chats; a Stop hook requires work to
be committed and pushed before a turn ends.

## 8. Documentation and context across chats

- **End of every task:** update `MASTER_HANDOVER.md` section 7 (state) and 10 (priorities), add the
  `ALGORITHM_CHANGES.md` entry for calculation changes, add repaired bugs to
  `WATEEN_REPAIRED_ISSUES.md`, mark audit items fixed in `PROJECT_AUDIT.md` with the commit.
- **Large tasks across chats:** keep a short `docs/handover/CURRENT_TASK.md` (goal, done so far,
  next step, open questions, data used). Delete it when the task ends.
- Claude Code memory notes: only durable rules and approvals (one fact per note). Details go in the
  repo docs, which every chat can read.
- When a chat ends, Mazen's uploaded data is gone. Say so and list exactly what to re-upload.

## 9. Communicating with Mazen

- Lead with what changes for him. Then a small before/after table. Then one question, last, alone.
- Say plainly when something isn't verified ("I haven't seen this on your phone yet").
- Never claim WHOOP's formula is known: it's estimated from his data and public research.

## Change log of this document

- 22 Dec 2026: first version.
- 22 Dec 2026: scorecard state; say when a result isn't held out; check without the best day.
