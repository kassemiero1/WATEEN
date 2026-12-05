# Wateen design spec, measured from WHOOP screenshots (stage 1)

Every value here was sampled from Mazen's full-resolution WHOOP screenshots
(1206 x 2622 px, 3 px = 1 pt; the Stress set is 1184 px wide and was scaled to
match). **M** = measured from pixels (±0.5 pt, ±2 in each colour channel).
**E** = estimate (font size from cap height using SF Pro's 0.705 cap ratio;
weight from stroke/ink comparison, which is unreliable at 3 px per pt).
Estimates are to be confirmed against Wateen simulator screenshots of the same
element, side by side, in the per-screen visual QA.

Rule (Mazen, 5 Dec): the reference wins. Never bigger, bolder or more colourful
than WHOOP. Exceptions: Wateen's logo and identity, and WHOOP's own assets.

## 1. Page

| Token | Value | Source | |
|---|---|---|---|
| Page background | vertical linear gradient, no horizontal change | IMG_6380, 6539 | M |
| stops (pt from top of screen) | 57 #272F34 · 157 #22282E · 257 #1D2328 · 357 #181D21 · 457 #14181C · 557 #131619 · 657 #111517 · 757 #0F1314 · 850 #0F1213 | IMG_6380, 6539 | M |
| Side margin | 16 pt for cards (x 16–386), 20 pt for text and full-width buttons | 6534, 6535, 6301 | M |
| Section title ("Weekly Trends", "My Workouts", "My Day") | ≈ 22 pt semibold, white | 6535 (cap+asc 17 pt), 6301 (15 pt) | E |

## 2. Navigation bar

| Element | Value | Source | |
|---|---|---|---|
| Title (TODAY, TREND VIEW, STRESS MONITOR) | centred caps, cap height 8.7–9.0 pt → ≈ 12.5 pt semibold, tracking ≈ 1.2, white | 6539, STRESS | M/E |
| Title baseline | ≈ 90 pt from top (status bar 0–54) | 6539 | M |
| Back chevron / close X | thin stroke, ≈ 20 pt tall, white, x ≈ 20 | 6534 | E |
| Info button | 26 pt circle outline, 1 pt stroke, "i" inside, grey #A4A9AE, x 363–389 | 6539 | M |
| Day pager under title ("< TODAY >") | caps 7.7 pt cap → ≈ 11 pt semibold; chevrons grey, disabled one dim | STRESS | M/E |
| Home date pill | 138 × 28 pt, fill #31383E, selected TODAY inner #464C51 | 6380 | M |

## 3. Cards

| Element | Value | Source | |
|---|---|---|---|
| Radius | 12 pt (measured 9–12 on anti-aliased corners) | 6380, 6535 | M/E |
| Standard card fill | top-to-bottom gradient #32363A → #2E3135 (Home); trend card #2B2F32 → #292B2D | 6380, 6535 | M |
| Lifted card (insights, chips area) | #363C41 → #313538 | 6535 | M |
| Contributor block under hero ring | darker: #1B1F22 → #111417, full width 16–386 | 6534 | M |
| Inner padding | 16 pt (header text x 32 inside card at x 16) | 6535 | M |
| Card header (HEALTH MONITOR, BEHAVIOR INSIGHTS, RECOVERY) | cap 8.0 pt → ≈ 11 pt semibold, tracking ≈ 1.0, white; chevron grey at right | 6380, 6535 | M/E |
| Gap between cards | 16 pt | 6535 | M |

## 4. Buttons and controls

| Element | Height | Width / radius | Fill / stroke | Label | |
|---|---|---|---|---|---|
| Inner card button (ADD ACTIVITY, START ACTIVITY) | **40 pt** | ≈ 167 pt each, gap 12, radius ≈ 6 | #3F4143 | caps ≈ 10.5 pt semibold, white | M (6380) |
| Primary white pill (QUICK START, GENERATE WITH…) | 47 pt | full width 20–381, capsule | #FFFFFF | caps ≈ 10.5 pt semibold, black | M (6301) |
| Secondary dark button (BUILD MANUALLY) | 48 pt | 20–382, radius ≈ 8 | #292C2E | caps 7.3 cap → ≈ 10.5 pt semibold | M (6301) |
| Outlined pill (START EXERCISE) | 50 pt | 35–367, capsule, ≈ 1 pt stroke | stroke/label #67AEE6 | caps 8.7 cap → ≈ 12 pt semibold | M (6413) |
| Dropdown metric picker (Trend view) | 56 pt | 16–386, radius ≈ 10 | #383F43 | caps ≈ 10.5 pt semibold + chevron | M (6386) |
| Segmented W / M / 6M | 42 pt | 186–378 (192 pt), 3 segments | track #15191D, selected #2C3033 | caps ≈ 10.5 pt semibold | M (6386) |
| Filter chips (All / Sleep / Recovery) | 34 pt | capsule, padding ≈ 12 | selected #FFFFFF (black text), others #384044 | ≈ 14 pt regular | M (6506) |
| Behaviour chips (Caffeine…) | 31 pt | radius ≈ 6, 1 pt border #474C50 | #33383C | ≈ 13 pt regular, #C1C3C4 | M (6535) |
| Toggle | 30 × 60 pt | capsule | on #00F19F, knob white | | M (6518) |
| Settings row (Breathing rate, Duration) | 60 pt, gap 8 | 20–382, radius ≈ 10 | #2B2F33 | caps label + value right | M (6413) |
| "Customize" row | 55 pt | 16–386 | #3D464C | | M (6518) |
| Top tabs (PROGRESS / MY WORKOUTS) | caps ≈ 10.5 pt semibold; selected has 1.5 pt white underline | | | | M (6301) |
| + button (Home) | 36 × 36 pt, radius ≈ 8, white | | | | M (6380) |

## 5. Rings and dials

| Element | Value | Source | |
|---|---|---|---|
| Home small rings | 88 pt outer, 6 pt stroke, round caps, track tinted ≈ #3A4348 | 6380 | M |
| Hero ring (Recovery/Sleep/Strain page) | ≈ 260 pt outer (x 71–331), stroke 16 pt, track #34393C | 6534 | M |
| Hero number ("70%") | cap 50 pt → ≈ 70 pt bold, percent ≈ 40% size | 6534 | M/E |
| Hero label (RECOVERY) | cap 8.7 → ≈ 12 pt semibold caps | 6534 | M/E |
| Stress gauge | ≈ 220 pt, open at the bottom, gradient blue → green → yellow → orange, 1.5 = ≈ 44 pt bold | STRESS | M/E |
| Small number in ring (Home) | cap 9.3 → ≈ 13 pt | 6380 | E |

## 6. Rows and text

| Element | Value | Source | |
|---|---|---|---|
| Contributor row (HRV, RHR…) | 66 pt tall, 1 pt divider #3A3E41 | 6534 | M |
| Row label | caps cap 7.3 → ≈ 10.5 pt semibold, tracking ≈ 1.0, white | 6534 | M/E |
| Row value | cap 15 → ≈ 21 pt semibold, white | 6534 | M/E |
| Row baseline under value | cap 7.7 → ≈ 11 pt, #8F9192 | 6534 | M/E |
| "Today vs. last 30 days" pill | 32 pt tall, 32–370, fill #080A0B | 6534 | M |
| Body text in cards | ≈ 15 pt regular, #C2C4C5 | 6535 | E |
| Secondary text | #97999B – #A4A9AE | 6380 | M |
| Big trend value ("1:03 hr") | cap 23.7 → ≈ 33 pt bold, unit ≈ 13 pt | 6386 | M/E |
| Small caps over values (AVERAGE) | 10.5 pt semibold, #BCBEBF | 6386 | M/E |

## 7. Charts

| Element | Value | Source | |
|---|---|---|---|
| Weekly bars | 15 pt wide, 35 pt pitch, square tops; past days #DCDCDC, today in metric colour (recovery #6EE847) | 6535 | M |
| Selected day column | #414447 behind bar, full chart height | 6535 | M |
| Grid lines | 1 pt #414447, 4 lines evenly spaced | 6535 | M |
| Bar value label | cap 9.3 → ≈ 13 pt semibold white | 6535 | M/E |
| Day labels | cap 7.3 → ≈ 10 pt, #949697 | 6535 | M/E |

## 8. Colours

| Use | Value | |
|---|---|---|
| Recovery green | #6EE847 (ring 6534); Home ring #16EC06-ish at full saturation | M |
| Medium/stress green text | #6EEDA5 – #82EFAF | M |
| Sleep | #83A0B8 (chip/arc), hero number #8F9FB8 | M |
| Strain / activity blue | #0093E7; outlined button #67AEE6 | M |
| Toggle | #00F19F | M |
| Coach / AI | #C04BE0 (unchanged) | – |

## 9. Dock and Coach bar

| Element | Value | Source | |
|---|---|---|---|
| Floating tab bar | 64 pt tall (782–846), from x 12, fill ≈ #21272D | 6380 | M |
| Coach round button | 64 pt, fill ≈ #2E3347 → #2A2C3D | 6380 | M |
| Coach message bar (on detail pages) | 64 pt tall, x 11–390, radius 32, fill #40424B → #2D2E39 | 6539 | M |
| Coach floating button on Trend/Strength | ≈ 48 pt circle at bottom right | 6386 | E |

## 10. What changes in Wateen (stage 1)

| Wateen today | Measured WHOOP | Change |
|---|---|---|
| Inner buttons 44 pt, radius 10, 12 pt bold | 40 pt, radius 6, ≈ 10.5 pt semibold | smaller, lighter |
| Card radius 14, padding 14, fill #2E3338 → #222529 | 12, 16, #32363A → #2E3135 | flatter fill, smaller radius |
| Page gradient ends at 60% height | runs the full height to #0F1213 | longer fade |
| Rings 96 / 8 | 88 / 6 | smaller, thinner |
| Tracked caps 12 pt bold | ≈ 10.5–11 pt semibold | smaller, lighter |
| Section title 26 semibold | ≈ 22 semibold | smaller |
| Dial numbers bold 25 | ≈ 13 pt in small ring | lighter |
