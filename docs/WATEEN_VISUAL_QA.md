# Wateen visual QA against WHOOP (per screen)

Method: WHOOP reference (Mazen's full-res screenshot) left, Wateen simulator
screenshot from the CI audit (same 1206 x 2622 px) right, compared at the same
scale. Status: MATCH / CLOSE / DIFFERENT. Simulator only; nothing here is
verified on the iPhone.

## Round 1: stage 1 tokens (commit 4eba788, audit run 47560331684, EN + AR, 0 findings)

Stage 1 changed only shared pieces (buttons, cards, rings, caps, page fade).
The pages below still have build 189's structure, which stages 2-4 rebuild.

| Wateen screen | WHOOP ref | Visual | Functional | What still differs |
|---|---|---|---|---|
| Today / Home | IMG_6525, 6380 | not checked | – | Audit screenshot is covered by the streak pop-up; audit must dismiss it first (fix in stage 2) |
| Sleep | IMG_6539-6556 | DIFFERENT | partial | Big left title instead of centred "TODAY" nav title with back + info; ring ≈ 140 pt vs WHOOP's ≈ 260 pt hero ring with logo + caption; summary tiles instead of contributor rows (hours vs needed, consistency, efficiency, sleep stress) with legend; purple "Wateen noticed" card has no WHOOP counterpart on this page |
| Recovery | IMG_6534-6538 | DIFFERENT | partial | Same title issue; ring ≈ 140 pt vs 260 pt; "What moved it" bars instead of the 4 contributor rows (HRV, RHR, resp, sleep perf) with baseline + arrow; no "Today vs last 30 days" pill; no Behaviour insights chips; weekly trend cards missing |
| Stress | STRESS-top | DIFFERENT | partial | Gauge closer but has no day pager or ticks, colours differ; Today's line chart lacks the sleep band and zoom button; total-day split shows tiles instead of the 3-colour bar with durations |
| Trends | IMG_6386 | DIFFERENT | partial | Dropdown picker + W/M/6M segmented + date pager + "Average" headline + one-line explanation + bar chart with AVG line; Wateen shows a purple multi-bar chart with Week/Month/6 months and a Highlights list |

Stage 1 items now matching the spec: card radius 12, card fill gradient, page
fade, inner buttons 40 pt, rings 88/6 (Home only), lighter tracked caps.

## Round 2 (6 Dec, handover)

| Wateen screen | WHOOP ref | Visual | Functional | Notes |
|---|---|---|---|---|
| Today / Home | IMG_6525 | CLOSE (EN shot at 69824cc) | yes | Fixed after that shot: check button 24x45, cards under My Day, equal ring columns, centred pill. Date line stays (Mazen's M1 ask); "Demo" badge is CI-only |
| Recovery | IMG_6534-6538 | rebuilt, not yet compared | yes | |
| Sleep | IMG_6539-6556 | rebuilt, not yet compared | yes | "Sufficient" colour is an estimate |
| Strain | Night 3.MP4 0:47-0:56 | rebuilt, not yet compared | yes | Strength activity time row left out until the strength trainer exists |
| Stress Monitor | STRESS-top, -totalday | rebuilt, not yet compared | yes | No day pager (only today's data), no zoom, no gear (Mazen: no settings) |
| Trend view | IMG_6386, 6444 | rebuilt, not yet compared | yes | |
| Health Monitor | HEALTH-MONITOR-top.png | rebuilt, not yet compared | yes | |
