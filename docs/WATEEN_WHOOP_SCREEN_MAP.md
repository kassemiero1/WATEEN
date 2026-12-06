# Wateen ↔ WHOOP screen map and rebuild plan

Audit only. No app source was changed for this document. 5 Dec 2026, branch `claude/project-thread-5iaeg8`.

## What was inspected (and what was not)
- 5 Dec, 27 more screenshots from Mazen (IMG_6525, 6534…6556 and the Stress set) (Recovery, Sleep, Stress in full), saved in `/mnt/project-files/wateen-ui/whoop-refs-5dec/`.
- **All 140 WHOOP screenshots** (WHOOP-001…140), looked at one by one on the library's 7 contact sheets, plus Mazen's 3 new uploads (Home IMG_6525, Stress Monitor, Sleep TODAY).
- Library notes on the Mac (`~/Desktop/WATEEN/WHOOP-REFERENCE`): 45 screen documents (SCR-01…45), 140 per-screenshot notes, navigation map, interactions list, recording timelines.
- **Recordings:** the 42 recording-only screens (RSC-01…42) are taken from the library's frame classification and recording notes. I did not replay the 19 videos myself for this audit; each of those rows says "from recording notes". Before building any of them I will open the frames for that segment.
- Wateen: current code on this branch (build 189 + M1), every screen file under `Wateen/Features`.

## Ground rules for the rebuild
- Match WHOOP's **structure**: order of sections, sizes, type scale, controls, charts, states and where every tap goes.
- Wateen keeps its **own** logo, icons, illustrations, wording and Saudi Arabic. WHOOP's article text, explainer copy, photos, coach videos and expert bios are not copied into the app: Wateen writes its own explainers, and WHOOP articles/videos are linked out (The Locker), as agreed on 5 Dec.
- Real data only. Where Wateen has no source for a WHOOP metric, the screen shows the honest empty state, never invented numbers.
- No calculation, persistence, permission or band behaviour changes without Mazen's OK (master directive).

Status: **Implemented** (structure and taps match) · **Partial** (exists, structure or taps differ) · **Missing** · **N/A** (WHOOP-only service; Wateen equivalent noted).


## Progress, 6 Dec 2026 (branch `claude/brave-gauss-2pllkh`)
Rebuilt in WHOOP's layout, Wateen's data and calculations unchanged, Arabic added for every new string:
- **Home:** rings, insights stack, Tonight, Journal card, My Dashboard (rows now open their Trend view; HR zones and strength rows their zone trends; VO₂ max the Wateen Age page), sticky mini rings, Hide metrics.
- **Sleep, Recovery, Strain, Stress Monitor, Health Monitor:** full pages, (i) sheets, Weekly Trends, Trend views. **Sleep debt** added as a Trend view metric (same per-night formula as Today's row).
- **Sleep planner** (WHOOP-084), **Breathwork session details** (WHOOP-036…040, no WHOOP video or bio).
- **Health tab** (orb, Lab results, Health and Stress Monitor cards), **Wateen Age / Healthspan** (orb, ruler, Pace of Aging gauge, Wateen's own explainers), **Calibration timeline**.
- **Journal** (day pills, smart log Text/Talk, Behaviors, Done), **Coach chat** (WHOOP-002), **My memory**.
- **Profile, Levels, Achievements.**
- **Settings:** hub, App settings, Privacy, Tutorials, Journal settings, Hide metrics, Notifications (SCR-43), Data export (SCR-41), Heart rate settings (SCR-38), Device settings (Status/Advanced), Device & battery guide (SCR-30). Every sub-page (My account, Integrations, Claude and its connector, Apple Health and its import, Language, Appearance and Today, Customise Today, Sleep goal, Nutrition goals, Ramadan and Hijri, Backup, About, Hormonal insights SCR-44) now uses WHOOP's settings pieces: caps switch rows, filled value boxes, −/+ steppers, menus, choice chips and outlined pills (`WhoopSettingsKit.swift`).
- **Nutrition and Lab:** restyled in the WHOOP look (Wateen-only, no WHOOP reference).
- **New features (approved):** Strength Trainer (logged lifting never changes Strain), smart journal log, off-wrist reminder, Hide metrics.
- **From the screen recordings (approved 6 Dec):** VO₂ max Trend view from a stored daily history; non-activity stress leaves out logged activities; My memory with Timeline / Goals / Supplements tabs and saved Coach chat history; Add activity and Select activity with WHOOP's All / Strain / Recovery / Sleep tabs (REC-07); Day streak page; Lab results like Advanced Labs; Home while calibrating with Get Started, Looking Ahead and "Personalization in progress" (REC-07, REC-08); Hormonal insights setup (REC-10: intro, pregnancy question, five steps with the ring NEXT button); Strength Trainer first-open pages, Start a Workout, main lifts in Personal records, 3-2-1 countdown, Live session / Exercises tabs and Select exercises (REC-13); Trend view tap-a-bar day selection (REC-08).

Still open: the Trend view metric picker sheet (no reference yet), typical cycle length as the fallback for predictions (a calculation change: needs Mazen's OK), Arabic VoiceOver for chart digits, and the reference gaps in section 11.

---

## 1. Home / Today (SCR-01, RSC-12, RSC-22, RSC-29, RSC-40)
| Reference | What it shows | Wateen now | Action |
|---|---|---|---|
| IMG_6525, WHOOP-004 | Top row (avatar+streak, `< TODAY >` pill, band %), wordmark, 3 rings with value inside and chevron labels, insight card stack (✕ + count), Health/Stress monitor half cards, My Day + white +, Ask bar, Today's activities (sleep chip, Add/Start), Tonight's sleep | Partial: same blocks exist, but sizes, rings (value below), top controls (glass circles), insight card look and dock differ | Rebuild layout to the measured grid; ring values inside; insight stack with dismiss/next; each block's tap below |
| WHOOP-005 | Tonight's sleep card (bedtime, alarm on, Edit alarm), My Journal week strip with ticks + Behavior insights, Welcome/Calibration timeline card | Partial: Tonight card exists; no journal week strip card; calibration card differs | Add My Journal card (7-day ticks, opens Journal); calibration card with 4/7 ring opens Calibration timeline |
| WHOOP-005/006 sticky header | Small Sleep/Recovery/Strain rings pin to top on scroll | Missing | Add sticky mini-ring header |
| WHOOP-006/007 | My Dashboard + Customize, 60 pt rows (HRV, RHR, Steps, HR zones 1-3/4-5, Strength time, VO₂ max, Calories) with baseline + trend glyph | Partial: rows exist (64 pt), not all metrics, taps go to generic Trends | Rows → that metric's Trend view (section 6); add missing metrics where data exists |
| WHOOP-007/008 | Stress monitor 24 h chart card; Strain & Recovery weekly chart (i); Sleep debt row | Partial: stress and strain/recovery cards exist; no sleep-debt row | Match charts; add Sleep debt row → Trend view Sleep debt; (i) → Strain vs Recovery explainer |
| RSC-12, RSC-22, RSC-40 (recording notes) | Day-1 "Get started" state, "Looking ahead / personalization", coaching-card stack | Partial (calibration strip only) | Day-1 and calibrating states of Home |
| RSC-29 | Discover more (Advanced Labs promo) | N/A | Wateen: link to Lab results upload |

## 2. Sleep
| Reference | What it shows | Wateen now | Action |
|---|---|---|---|
| IMG_6539 (5 Dec) | Sleep TODAY top: ring "80% sleep performance" + 3-dot pager, contributors card (Hours vs needed, Consistency, Efficiency, High sleep stress, 3-segment bars, Poor/Sufficient/Optimal legend) | Partial | Rebuild (stage 3) |
| IMG_6540, IMG_6541 | Last Night's Sleep (Today vs prior 30 days, EDIT): Hours of sleep with heart-rate line over the night (in/out times), stages with typical-range bars: Awake, Light, SWS (deep), REM with % and duration; Restorative sleep | Partial: stages exist as a simple bar | Rebuild with night HR chart and range bars per stage |
| IMG_6544 | Hours vs needed card (hours of sleep vs sleep needed, Healthy minimum, Recent strain add-on), Sleep consistency (% + bed/wake bars vs optimal), Sleep efficiency | Partial: values exist, cards missing | Add the three cards from existing sleep-need / consistency / efficiency calcs |
| IMG_6542, IMG_6543 | (i) sheets: "What is Hours of Sleep?", "What is Hours vs Needed?" with High/Moderate/Low ranges | Missing | Bottom sheets with Wateen's own text |
| IMG_6546, IMG_6549 | Sleep efficiency card (asleep vs awake bars, wake events), Sleep stress card (0-3 night chart, High/Medium/Low times) | Partial: efficiency number only; no sleep-stress card | Add both cards from stored night data |
| IMG_6545, IMG_6547, IMG_6548 | (i) sheets: Sleep consistency, Sleep efficiency, Sleep stress | Missing | Bottom sheets, Wateen's own text |
| IMG_6549…6556 | Sleep Weekly Trends: Sleep performance, Hours vs needed (hours: two lines; %: bars), Restorative sleep (deep + REM stacked), Sleep consistency, Time in bed (floating bed→wake bars), Sleep efficiency (line), Sleep debt, Sleep stress (stacked H/M/L); each → Trend view | Missing | Add 8 weekly cards from stored nights |
| Mazen upload "TODAY" (sleep), RSC-41 | Nav `< TODAY (i)`, big ring "80% Sleep performance" with 3-dot pager, contributors card: Hours vs needed, Sleep consistency, Sleep efficiency, High sleep stress, each with 3-segment bar + %, legend Poor/Sufficient/Optimal; Last Night's Sleep + EDIT; 8:34 with trend | Partial: SleepView is a short generic page (last night, stages) | Rebuild SleepView to this structure. Ring pager pages 2-3 and everything below "Last Night's Sleep" are **uncertain** (not in any still): need a scroll recording or screenshots |
| RSC-42, RSC-23 | Trend view Sleep performance; "What is sleep performance" explainer | Partial (Trends has sleep score) | Trend view metric + Wateen explainer |
| WHOOP-009/010/011 (SCR-05) | Trend view Sleep debt: average, W/M/6M, date pager, bar chart with AVG chip, breakdown (high/moderate/low days), Learn more carousel, "What is sleep debt" | Missing (no sleep-debt trend) | Add metric from existing sleep-debt calc |
| WHOOP-084 (SCR-24), RSC-02…08 | Sleep planner: goal sentence, Improve my sleep, suggested bed / wake time, time-in-bed bar, Alarm toggle, alarm mode + wake time; onboarding, goal sheet, My schedule, repeat days, wheel picker, Saved overlay | Partial: SleepPlannerView, goals and schedule built in 189; looks differ | Visual match + check each sheet against frames |

## 3. Recovery
| Reference | What it shows | Wateen now | Action |
|---|---|---|---|
| IMG_6534 (5 Dec) | Recovery TODAY top: big ring "70% recovery", contributors HRV, RHR, Resp rate, Sleep performance with baseline + trend glyph, "Today vs last 30 days" | Partial | Rebuild (fills the old "no reference" gap) |
| IMG_6535, IMG_6536, IMG_6537, IMG_6538 | Behavior insights chips; Weekly Trends: Recovery bars (coloured today), HRV line, RHR line, Resp rate line, Sleep performance bars, each card → its Trend view | Missing (only a 30-day mini chart) | Add Weekly Trends cards from stored nights |
| WHOOP-003 (SCR-04) | Calibration note, contributors: HRV, RHR, Respiratory rate, Sleep performance (value + baseline), Today vs last 30 days legend, Behavior insights chips (caffeine, late meal…) | Partial: RecoveryView = ring + 30-day trend | Rebuild with contributors list (each → its Trend view) and behaviour insights from Journal/Lab patterns |
| — | Top of Recovery page (ring area) | **No reference** (top cut off) | Use Sleep TODAY layout as closest pattern; flagged as not exact |
| WHOOP-012…018 (SCR-06) | Strain vs Recovery explainer: Recovery ring scale, Strain scale with zone markers, strain levels, Balancing chart, Daily strain recommendation rings, Training decoded chart, Restorative/Optimal/Overreaching | Partial: StrainRecoveryGuide exists | Match visuals; Wateen's own text (no photos) |

## 4. Strain and activities
| Reference | What it shows | Wateen now | Action |
|---|---|---|---|
| — | Strain detail page | **No reference** | Ask for screenshots; until then keep StrainView, restyled only |
| RSC-20 | Strain target (light theme) + activity picker | Partial: StrainPlanSheet | Match after frames checked |
| RSC-15/16 | Add activity modal (+ location), Select activity list | Partial: AddActivitySheet | Match |
| WHOOP-001 (SCR-02), RSC-35…38 | Strength trainer: Progress / My workouts / library tabs, Quick start, create workout, countdown + live session, select exercises, personal records | Missing (LiveWorkout covers cardio only) | New feature: decide scope (plan step 6) |
| RSC-30 | Activity detection settings | Partial | Match |

## 5. Stress and breathwork
| Reference | What it shows | Wateen now | Action |
|---|---|---|---|
| STRESS-top, STRESS-totalday-nonactivity, STRESS-sleep-sessions-howitworks (5 Dec) | Gauge 1.5 Medium with time, 24 h chart; Total day / Non activity / Sleep cards (stress vs previous 7 days, Low/Medium/High times with % change, See trends); Sessions; How it works carousel with Hide | Partial | Rebuild (stage 4) |
| STRESS-what-is-stress-article | "What is Stress?" article with photo, text, Stress score scale | **Missing**: Wateen only has the 4 stress intro cards | Wateen-written article with our own illustration (not WHOOP's photo or text) |
| Mazen upload, WHOOP-026…035 (SCR-08) | Nav `< STRESS MONITOR ⚙`, `< TODAY >`, 0-3 gauge (Calculating state), (i), 24 h chart with sleep band and zoom, Total day / Non-activity / Sleep cards "vs previous 7 days" with 3 bars and Low/Medium/High times + % change + See trends, Sessions (Increase relaxation / alertness), How it works carousel with Hide | Partial: StressView = chart + breathing rows (preview showed a 3-row sheet) | Rebuild fully; See trends → Trend view stress metrics; ⚙ → stress settings; How it works → Wateen cards |
| WHOOP-019…025 (SCR-07), RSC-25 | Stress explainer + 6-page onboarding | Partial (intro exists) | Wateen text, own art |
| WHOOP-036…040 (SCR-09/10), RSC-26 | Session details: rate/duration or reps/rounds, preview video, Start exercise | Partial: BreathSessionView | Details page + start; no WHOOP video/bio |
| WHOOP-041…050 (SCR-11/12/13) | Trend view Total-day / Non-activity / Sleep stress: avg high stress, 100% stacked bars | Missing metrics | Add from existing stress data |

## 6. Trend view (one template, many metrics)
| Reference | Metric | Wateen now | Action |
|---|---|---|---|
| WHOOP-041 etc. | Template: metric dropdown, AVERAGE + value + unit, W/M/6M, date pager, summary sentence, chart (bar / stacked / line with typical range), AVG chip, "Average does not include today", breakdown, Learn more carousel, "What is…" | Partial: TrendsView has 1M/3M/All, picker, average | Rebuild template to match; selected-day and empty states (RSC-24) |
| 009 / 041 / 045 / 048 | Sleep debt, Total day stress, Non-activity stress, Sleep stress | Missing | Add |
| 051 / 068 / 071 / 074 | Calories, Steps, RHR, HRV | Partial (exist) | Match chart type |
| 055…058 | VO₂ max (empty state, add manual value, update weight, age chart) | Partial (Wateen Age/VO₂ page) | Add as Trend metric |
| 059…061 / 062…067 | Strength activity time, HR zones 4-5 and 1-3 (weekly, empty state "Log an activity") | Missing | Add from zone minutes + logged activities |

## 7. Health tab, Health Monitor, Labs, Healthspan
| Reference | What it shows | Wateen now | Action |
|---|---|---|---|
| WHOOP-085/089 (SCR-25) | Healthspan orb + unlock bar, Advanced labs card, Health monitor card (5 vitals, calibration bar), Stress monitor mini chart | Partial: HealthView is a list of links | Rebuild Health tab to this layout (Wateen dock keeps Today · Nutrition · Health · Lab) |
| WHOOP-090/140 (SCR-27) | Health monitor: live heart rate strip + zone, calibration bar, tiles Resp rate, SpO₂, RHR, HRV, Skin temp with calibrating range | Partial: VitalsView | Rebuild; SpO₂ shows honest "not available" if the band doesn't give it |
| WHOOP-091…095 (SCR-28) | Per-tile info modal + Open trend view | Missing | Add |
| WHOOP-086…088 (SCR-26), RSC-27 | Advanced labs: upload results, waitlist, privacy, 100-biomarker summary | Partial: Lab results upload exists; buying tests N/A | Match upload flow; summary of uploaded markers |
| WHOOP-111…120 (SCR-33) | Healthspan: orb, explainers, age trend chart, pace of aging scale, metrics by Sleep/Strain/Fitness with year impacts, unlock/updates | Partial: Wateen Age pages | Restructure to this flow |
| RSC-33/34 | Hormonal insights setup (7 steps), cycle calendar | Partial: Cycle views | Match |

## 8. Journal and Coach
| Reference | What it shows | Wateen now | Action |
|---|---|---|---|
| WHOOP-082/083 (SCR-23), RSC-09…11 | Journal: day pager + week strip with ticks, "What's happening today", smart log Text/Talk, behaviours with ✕/✓, Done; onboarding, Select behaviours sheet, follow-ups | Partial: JournalView | Rebuild; smart log uses the user's own AI key only |
| WHOOP-002 (SCR-03), RSC-01 | AI chat: version chip, Memory, message, feedback icons, suggestion chips, + / Ask / mic | Partial: CoachView | Match layout; no data leaves the phone beyond today's approved AI path |
| WHOOP-121/122 (SCR-34), RSC-39 | My memory: share something new (text/talk), chat history, snapshot, Timeline/Goals/Supplements tabs | Partial: CoachMemoryView | Rebuild with tabs |
| Mazen upload bars | Floating Coach bar with page line on detail pages | Implemented (pageCoach) | Restyle |

## 9. Profile, levels, streaks, achievements
| Reference | What it shows | Wateen now | Action |
|---|---|---|---|
| WHOOP-106/123/127…129 (SCR-31) | Profile: avatar, name, Edit, Level card, Age card, Day streak, My memory, Achievements row, Data highlights (1M/3M/All: best sleep, peak recovery, max strain, streaks, notable stats), Activity summary | Partial: ProfileView | Rebuild; referrals/membership N/A |
| WHOOP-107…110 (SCR-32) | Levels grid with lock icons and counts | Partial: LevelsView | Match |
| WHOOP-124…126 (SCR-35), RSC-13 | Achievements with filter chips by category | Partial | Match |
| RSC-14 | Day streak page | Partial: StreakView | Match |

## 10. Band, settings, calibration
| Reference | What it shows | Wateen now | Action |
|---|---|---|---|
| WHOOP-096…099 (SCR-29), RSC-18 | Device settings: Status/Advanced tabs, band image + battery, broadcast HR, device ID/firmware, pair/unpair, firmware check, reboot, erase | Partial: BandView | Rebuild as two tabs; keep every existing band action (Benchmark mode, exports, connection log) |
| NOTIF-off-body.png (Mazen, 5 Dec) | Lock-screen notification when the band is off the wrist: bold title saying the band is off-body, one line asking to wear it consistently for uninterrupted data and better insights | Missing (Wateen detects off-wrist from band data, Wear.onWrist, but sends no reminder) | Add as a phone notification in Settings > Band alerts (on by default, own words EN + AR, e.g. "Wateen can't feel your pulse" / "Put your band back on so tonight's sleep and tomorrow's recovery stay complete"); fire once after the band reads off-wrist for a set time while connected and not charging; no repeat until it is worn again; quiet hours respected. WHOOP's exact delay unknown (estimate 30 min) |
| DEVICE-charging-animation.mp4 (Mazen, 5 Dec, 7 s) | Charging state on Device settings: thin vertical battery bar right of the band image (green fill to the %, dark track above), small charger icon at its top, blue dots drop from the charger into the bar on a ~1 s loop and fade as they reach the fill; big "78%" + model name beside it. Home top bar shows a bolt + % while charging | Missing | Build with Wateen's own band picture; real battery % and charging flag from the band; dots stop when not charging; Reduce Motion = static bar |
| WHOOP-100…105 (SCR-30) | Device & battery guide (WHOOP chargers) | N/A hardware | Wateen battery/charging guide in own words |
| WHOOP-130 (SCR-36), RSC-17/19 | Settings: Account & settings rows, Support, version | Partial: one long list | Split into WHOOP-style groups |
| WHOOP-131…139 (SCR-37…45) | App settings → Activity, AI, Data export, Integrations, Journal, Notifications, Language, Hormonal insights, Hide metrics | Partial: most exist in one list; **Hide metrics missing** | Re-group; add Hide metrics (only after Mazen's OK: it changes what Home shows) |
| WHOOP-077…081 (SCR-22) | Calibration timeline: purple header 4/7, milestones with links, more to explore, beyond 7 days | Partial: CalibrationView | Rebuild |
| RSC-28 | Humans tab (community) | N/A | Dock keeps Lab (Mazen's decision) |

## 11. Gaps in the references (cannot be exact yet)
- Covered now (5 Dec screenshots): Recovery top to bottom with Weekly Trends; Sleep detail top to bottom with all info sheets and 8 Weekly Trends; Stress Monitor in full and its article.
- Settled by Mazen, 6 Dec: the Strain page is covered (IMG_6644-6661 and the 6 Dec strain set); the Sleep ring has **no** pager, it only shows how well you slept; the Stress Monitor gear opens **Notifications** (Daily stress summary … Device off-body, X to close).
- Still no reference: a breathing exercise in progress; the Trend view metric picker sheet. More tab and Humans are not needed (Wateen's dock differs).
- Library list: `quality-reports/missing-and-unreadable.md`. Each of these is built from the closest evidenced pattern and marked "not exact" until screenshots arrive.

---

## Implementation plan (after approval)
Each screen follows the 8 steps of Mazen's rule: open the reference at full size (and the recording segment), list taps, inspect Wateen code, build, connect real data, tap-test, compare side by side, record result in this file's tracking columns.

1. **Foundation (no visible screen yet):** one token file from the measured values (type scale, 12 pt radii, card fills, gradient, colours), shared pieces: nav bar with tracked caps title, day pager pill, ring with inside value, half card, 60 pt metric row, 3-segment contributor bar, Trend-view chart kit (bar, 100% stacked, line with typical range, AVG chip), sheet header, sticky mini-ring header, floating dock + Coach button.
2. **Home** (section 1) with every tap wired.
3. **Sleep, Recovery, Strain vs Recovery explainer** (sections 2-3).
4. **Stress monitor + sessions + Trend view template with all metrics** (sections 5-6).
5. **Health tab, Health monitor, info modals, Labs, Healthspan** (section 7).
6. **Journal, Coach, My memory, Profile, Levels, Achievements, Streak** (sections 8-9).
7. **Band and Settings regroup, Calibration timeline** (section 10).
8. **New features needing a yes first:** Strength trainer (section 4), Hide metrics.
9. Per stage: CI build + tests, full audit + tap-through EN/AR, side-by-side comparison table, build handed to Mazen to install over the current app.

Tracking columns per Wateen screen (filled as each is built): WHOOP reference · Visual match (Verified / Needs work) · Functional match (Verified / Needs work).
