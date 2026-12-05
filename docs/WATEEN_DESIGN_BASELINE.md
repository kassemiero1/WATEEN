# Wateen design baseline

Baseline: `c780dba` (build 189), 5 Dec 2026. This file separates the **visual layer** (what changed in the
redesign) from the **features underneath** (which must not change). Feature status lives in the register.

## 1. Design direction history (owner decisions, newest wins)

| Date | Decision |
|---|---|
| 27 Nov | Colourful "Atmosphere" palette (Oura-led), category colours, Liquid Glass neutral buttons. Light + dark required. |
| 2 Dec | Redesign to look like the WHOOP app ("99% like the screen recordings"): WHOOP layout, spacing, sizes, dials, dark data-first look, **WHOOP colours**. Wateen keeps its own logo, wordmark, icons, wording. |
| 4 Dec | Dock: Today, Nutrition, Health, Lab + round Coach (و) button. Lab stays a tab. Logo I1 approved: thin ring + و, black and white. |
| 5 Dec 10:48 | Buttons: 44 pt tall, 12 pt bold tracked caps, radius 10; no 16-radius pills, no 56 pt. Article scale ring must look like WHOOP's. |
| 5 Dec 17:00 | **Build 189 rejected**: Sleep/Recovery/Strain/Health kept the old layout; everything ~20-25% too large; glass pill buttons too heavy; intro art blurry. Rule: measure every size from the full-res WHOOP screenshots and compare side by side per screen before shipping. |
| 5 Dec (directive) | Identity: intelligent premium health tech, references WHOOP + Apple Health + Oura, restrained, avoid excessive green gradients, **light and dark mode**, Arabic RTL, no copied proprietary logos/assets/illustrations. |

Open conflicts (need owner decision, see roadmap): WHOOP is dark-only but light mode is required; "look
exactly like WHOOP" vs "maintain Wateen's own identity / no proprietary assets" for the intro artwork.

## 2. What the redesign changed (visual layer only)

### 2.1 Tokens (`Wateen/DesignSystem/ColorTokens.swift`)
- Background now a WHOOP-style vertical gradient: dark `#232C30 → #101113`, light `#EEF0F2 → #F9FAFB`.
- Cards: dark `#2E3338 → #222529`, light white; radius 14.
- Data colours: recovery `#16EC06` (high) / `#FFDE00` (mid) / `#FF0026` (low); sleep `#7097B5`; strain/activity `#0093E7`; brand blue `#2E9BFF`; AI `#C04BE0`; HRV `#A99CFF`; heart rate `#FF8A00`; nutrition `#FFD84A`.
- Every token has a light and dark value. Old Atmosphere gradients (`CategoryGradient`, `AtmosphereGlow`) still exist and are still used by old-layout screens.

### 2.2 New component kit (`Wateen/Features/Home/HomeKit.swift`)
| Component | Spec in code |
|---|---|
| `WDial` (rings on Today) | 96 pt diameter, 8 pt line, animated fill, optional target band and tick |
| `WCard` | padding 14, radius 14, gradient fill |
| `WCardHeader` | 12 pt bold tracked caps + chevron 13 pt |
| `WellButtonStyle` (`.wWell`, `.wSolid`) | min height 44, 12 pt bold tracked caps (13 pt Arabic, no tracking), radius 10, 8% tint or ink fill, press squash |
| `trackedCaps` | uppercase, tracking 12% of size; Arabic +1.5 pt, no tracking |
| `whoopPage()` | page gradient background |
| Dock | floating capsule, ultra-thin material, items min 50 pt tall, 19 pt icons, 10 pt labels; Coach circle 62 pt with و 34 pt |
| Wordmark | ring + و 26 pt, "وتين" El Messiri Bold 24 pt, always left-to-right |

### 2.3 Old kit still in use (`DesignSystem/Components.swift`, `HealthComponents.swift`, `Typography.swift`)
- `Screen` (large navigation title, 16 pt gutter, 22 pt section spacing), `Card`, `CardTitle`, `GradientRing`, `RingSummary`, `Meter`, `ClaimChip`.
- `PrimaryButtonStyle` (ink capsule, min 44) and `SecondaryButtonStyle` (Liquid Glass capsule on iOS 26, min 44): 15 and 29 uses. These are the "heavy glass pill buttons" the owner rejected.
- Metric sizes: hero 46 pt, card 28 pt; section title 22 pt.

### 2.4 Which screens use which kit
| New WHOOP kit | Old Atmosphere kit |
|---|---|
| Today, Dashboard and customize, home charts, Streak pages, Sleep planner, Band alerts (partly), Intros, Learn articles (partly), workout type confirm | Health hub, Sleep, Recovery, Strain, Stress, Vitals, Trends, Calibration, Band, Activities, Nutrition, Add food, Lab (all segments), Coach, Onboarding, Profile, Settings (system List), Cycle, Ramadan, Alarm (legacy), Breathing, Live workout, Wateen Age, Lab results, Imports |

Commit `1296a83` gave Sleep/Recovery/Strain/Health a bigger ring hero and caps headers, but they still sit in
the old `Screen`/`Card` structure. This is the "half redesigned" look the owner rejected.

### 2.5 Size baseline (for the 20-25% reduction)
Measured in code; WHOOP targets must come from the reference library (`~/Desktop/WATEEN/WHOOP-REFERENCE`,
screenshots 1206x2622 = 402x874 pt at 3x). Nothing below has been compared to WHOOP yet.

| Element | Wateen now | WHOOP target |
|---|---|---|
| Today dials | 96 pt, line 8 | to measure |
| Dial number | 25 pt bold (`DialNumber`) | to measure |
| Card header caps | 12 pt | to measure |
| Card padding / radius | 14 / 14 | to measure |
| Well buttons | 44 pt, 12 pt caps, radius 10 | owner rule 44 / 12 / 10 (keep) |
| Glass capsule buttons | 44 pt min, 15 pt semibold, capsule | to replace with well style |
| Dock | 50 pt items + 10 padding, Coach 62 pt | to measure |
| Page gutter | 14 (Today) / 16 (old screens) | to measure |
| Big metric (old screens) | 46 pt hero, 28 pt card | to measure |
| Intro art | 700x903 JPEG crops of recordings | full-res 1206 px frames or own art |

## 3. Button and interaction audit (screens touched by the redesign)

Legend for Verified: CRAWL = tapped in the simulator crawl without error; NO-EFFECT = crawl saw no visible
change (often expected: sheet closes, toggles, test buzz without a band); DEVICE = needs the iPhone.

### 3.1 Root and dock
| Control | Before (build 158) | Now | Action / destination | State / data | Verified |
|---|---|---|---|---|---|
| Today / Nutrition / Health / Lab | System tab bar, 5 tabs incl. Coach | Floating capsule dock, 4 tabs | Switch tab, each keeps its stack | `@SceneStorage("tab")` | CRAWL |
| Coach | Coach was a tab | Round و button | Opens `CoachView` sheet | none | CRAWL |

### 3.2 Today
| Control | Before | Now | Action / destination | Data | Verified |
|---|---|---|---|---|---|
| Profile | toolbar icon | Menu > Profile | `ProfileView` sheet | none | CRAWL |
| Settings | toolbar gear | Menu > Settings | `SettingsView` sheet (scene storage, survives language switch) | none | CRAWL |
| Streak pill | — (new) | pill | Streak info sheet | none | CRAWL |
| Demo badge | badge menu | same | menu with Turn off demo | `demo.on` | CRAWL |
| Day pager ‹ › | — (new) | capsule | Shows previous days (max 6 back) | local state | CRAWL |
| Battery | — (new) | icon + % | Health > Band | none | CRAWL |
| Recovery hero / dials | Recovery ring → **Sleep page** | Sleep, Recovery, Strain dials | Sleep, Recovery, Strain pages | none | CRAWL |
| Insight Read | — (new) | button | Marks today's insight read | UserDefaults | NO-EFFECT (expected) |
| Health monitor tile | — (new) | card | Vitals | none | CRAWL |
| Stress monitor tile | — (new) | card | Stress | none | CRAWL |
| Calibration card | in Health only | card | Calibration | none | CRAWL |
| Quick log Journal / Meal / Water / Caffeine | 4 coloured buttons | **+ menu** in My day | Journal sheet / Add food / log 250 ml / caffeine presets + custom sheet | writes `IntakeEntry`, haptic | CRAWL |
| Add activity / Start activity | — (new) | well buttons + menu | Add activity sheet / Live workout full screen | `activities.manual` | CRAWL |
| Ask bar | Coach tab | bar | Opens Coach sheet | none | crawl cannot see (env default no-op); DEVICE |
| Detected workout row | timeline only | row | Confirm workout sheet (type) | `activities.types` | CRAWL |
| Manual activity row | — | row | Workout detail | none | CRAWL |
| Tonight's sleep | briefing line | card | Sleep planner | none | CRAWL |
| Fuel Log / +250 ml | "Log" link + glass "+250 ml" | well "Meal" + "250 ml" | Add food / log water | `IntakeEntry` | CRAWL |
| Dashboard Customize | — (new) | caps link | Customize sheet: add, remove, reorder, Save, Cancel | `dashboard.metrics` | CRAWL (Save/Cancel NO-EFFECT, expected) |
| Dashboard stress / strain-recovery charts | — (new) | cards | Stress / Strain pages | none | CRAWL |
| Briefing card | card | **removed** | — | — | regression O3 |
| How your body responded | card | **removed** (only in hidden Timeline) | — | — | regression O3 |
| Body card (live HR, usual range) | card | **removed** | — | — | regression O3 |
| Page coach bar + tip | on Today | **removed** | — | — | regression O3 |
| Date line (Gregorian · Hijri) | header | **removed** | — | — | regression O1 |

### 3.3 Sleep planner (new screen, replaces Health > Alarm as the entry)
| Control | Action | Data | Verified |
|---|---|---|---|
| Sleep goal | goal sheet | `sleep.goal` | CRAWL |
| Alarm mode | mode sheet (Exact / Sleep goal / In the green; smart modes locked until 2 nights) | `alarm.mode` | CRAWL |
| Alarm on switch | arms band alarm + reminder (`BandAlarmSync.apply`) | `alarm.on` | CRAWL; DEVICE for band |
| Wake time | time wheel sheet, Done arms | `alarm.minutes` | CRAWL |
| Test buzz / Stop buzz | buzz on band, then stop 122 | none | NO-EFFECT without band; DEVICE |
| Schedule (calendar icon) | weekly wake times, Save / Cancel | `sleep.wakeSchedule` | CRAWL |
| (i) | replays Sleep planner intro | none | CRAWL |
| "Alarm settings" row | legacy `AlarmView` (strength, repeat, iPhone alarm; days, Gentle/Strong, Test on band) | alarm keys | CRAWL |

### 3.4 Intros, streak, articles
| Control | Action | Verified |
|---|---|---|
| Intro Next (round, progress ring) / Back / Close | page forward/back, close marks `intro.seen.<set>` | CRAWL |
| Intro last-page button (e.g. "Add first entry") | closes intro | CRAWL |
| Streak popup Learn more / Keep my streak / ✕ | info sheet / close | CRAWL (NO-EFFECT on close, expected) |
| Article links and video row | open whoop.com in Safari | CRAWL |

### 3.5 Old-layout screens
Buttons on Health, Sleep, Recovery, Strain, Nutrition, Lab, Coach, Settings, Onboarding are unchanged by the
redesign apart from tokens. Their full control list is in the crawl reports (`ui-crawl-*` branches) and must be
re-audited screen by screen when each is rebuilt (roadmap M3-M5).

## 4. What is good and should stay
- Data colours and their meaning (green/yellow/red recovery, blue strain, sleep blue-grey).
- Dock structure and Coach button (owner decision 4 Dec).
- Well button spec (owner rule 5 Dec).
- Today's information order (rings, insight, monitors, My day, dashboard), minus the lost functions.
- I1 logo; wordmark never mirrors.
- Light and dark values exist for every token.

## 5. Needs improvement / inconsistent / missing
- Two design systems; old screens look like a different app.
- Sizes ~20-25% too large (owner); not yet measured against WHOOP.
- Glass capsule buttons on old screens.
- Intro art low resolution; replay button only on Sleep planner.
- Empty, loading and error states differ between kits (`PendingNote` vs WHOOP-style).
- Light mode of the new kit never reviewed by the owner (WHOOP has none).
- Arabic: tracked caps fall back to bold text; check every new header in RTL.
