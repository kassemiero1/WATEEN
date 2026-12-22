# Wateen for Android: audit and plan

22 Dec 2026. Phases A (research) and B (plan) of Mazen's Android brief. Approved by Mazen on 22 Dec 2026, with weather left out and an Android phone available for testing.

How sure: **[code]** read in the source, **[run]** run here, **[web]** from official or news pages, **[open]** still to be proven.

**Look (Mazen, 22 Dec 2026): "The android app need to look exactly the same as th iOS one."** Same screens, order, colours, bundled fonts, sizes, rings, charts and motion. No Material styling. Each screen is finished only after its picture is compared side by side with the iPhone's, in English and Arabic, light and dark. Only what Android itself controls differs: the back gesture, permission windows, status bar and keyboard.

## 1. What exists today

**iPhone app [code].** `Packages/WateenCore` (about 8,800 lines of plain Swift, 168 tests) holds decoding and calculations. `Wateen/` holds SwiftUI screens, Bluetooth, storage and services. No third-party packages.

**An Android app already exists in `android/`, paused since 1 Dec [code].** It isn't only a band test, as the handover says:

- `core/`: a Kotlin port of the calculations as they were in early December. 46 of its 48 tests passed here [run]. The other 2 look up the food list, which sits outside the folder I tested in.
- `app/`: Jetpack Compose with Today, Nutrition, Health, Lab, Coach, setup, pairing, Room database, Bluetooth, a background band service, alarms, widgets, Health Connect, backup, Arabic.
- Its last GitHub build succeeded on 1 Dec.

**It is out of date [code]:**

| | iPhone now | Old Android |
|---|---|---|
| Recovery | S-curve, 4 inputs including breathing | Straight line `55 + 20 z` |
| Strain | `3.1 ln(1 + TRIMP/3)` | `21 (1 - e^(-TRIMP/250))` |
| Personal tuning, sleep debt chain | Yes | No |
| Look | WHOOP-style (rebuilt since 5 Dec) | The older Wateen look |

**Decision proposed:** reuse its Bluetooth, storage, widgets, alarms and language code after review; replace its calculations; rebuild its screens in the current look.

## 2. Architecture

```
WATEEN/
  wateen-android/
    shared/        Kotlin Multiplatform library: models, decoding, calculations, validation
    androidApp/    Compose screens, Bluetooth, storage, notifications, background work
    fixtures/      made-up input + expected output, read by the Swift AND Kotlin tests
  Packages/WateenCore   (unchanged) the reference
  Wateen/               (unchanged) the iPhone app
```

- One `shared` library plus a separate Android app module is the layout JetBrains now recommends [web].
- `shared` starts as **one** module with packages (`band`, `sleep`, `recovery`, `strain`, ...). Splitting it into six modules, as the brief suggests, adds upkeep without a benefit at this size.
- `shared` may not use Java-only parts. The old core uses `java.time` and `org.json` in places; these become `kotlinx-datetime` and `kotlinx-serialization`.
- Dependencies are created by hand in one place (constructor injection). No Hilt or Koin until it's needed.
- **iPhone stays Swift.** Kotlin's direct Swift export is still described as alpha [web], and the Swift core works. Both platforms are held together by shared fixtures. Moving iPhone to the Kotlin core would be a separate decision, later.
- App id: `com.wateen.app`, as the paused app used. The signing key must be new and kept in GitHub secrets: the old test key and its password are public. A phone with the old test app must uninstall it first.

## 3. Shared or native

| Shared Kotlin | Android only |
|---|---|
| Band message decoding, history rules | Bluetooth connection, permissions |
| 30-second blocks, HRV, resting HR, breathing | Compose screens, animation, haptics |
| Sleep, stages, naps, score, need, debt | Room database, encrypted files, Keystore |
| Recovery, strain, zones, workouts, stress, calories | Foreground service, alarms, notifications, WorkManager |
| Baselines, tuning, Wateen Age, VO2 max | Health Connect, widgets, camera, microphone, GPS |
| Food, caffeine, Hijri and Ramadan rules, backup format | Sharing, app updates |

## 4. Feature parity

"Old" means present in the paused app and needing an update.

| Feature | iPhone | Android now | Android plan |
|---|---|---|---|
| Home, date browsing, dashboard | Yes | Old | Rebuild |
| Sleep, stages, score, need | Yes | Old | New core + rebuild |
| Naps, sleep debt chain | Yes | No | Build |
| Recovery, strain, HRV, resting HR, breathing | Yes | Old | New core + rebuild |
| Workouts | Yes | Detection only | Build; GPS route later |
| Health Monitor, trends | Yes | No | Build |
| Stress, guided breathing | Yes | Breathing check only | Build |
| Wateen Age, VO2 max | Yes | Old | Update |
| Nutrition, water, caffeine, barcode, AI photo | Yes | Old | Rebuild look |
| Coach, memory, chat history | Yes | Chat only | Extend |
| Journal, lab results, strength, achievements, intro cards | Yes | No | Build |
| Lab scoreboard, patterns | Yes | Old | Update |
| Cycle tracking, Ramadan | Yes | Old | Update |
| Alarm | Band buzz + AlarmKit | Old | Native exact alarm |
| Widgets | Yes | Old | Update |
| Live Activity | Yes | No | Ongoing notification |
| Apple Health | Yes | Health Connect | Update |
| Backup | Yes | Old | Update; test moving a backup between iPhone and Android |
| Setup and pairing | Yes | Old | Update; own artwork |
| Claude connector | Yes | No | Later |
| Weather and environment | **Removed by Mazen** | No | Leave out unless he changes this |
| Prayer times | Not in the app | No | Leave out |

## 5. Moving the calculations

Order: decoding → 30-second blocks → HRV, resting HR, breathing → sleep → need and score → recovery → strain and workouts → stress, calories → Wateen Age.

For each one: write the spec from the Swift source (inputs, formula, limits, rounding) → create fixtures from the Swift code → port → compare → explain every difference. No formula is changed during the port.

| Result | Largest difference allowed from Swift, same input |
|---|---|
| Stage of each 30-second block, sleep start and end | None |
| HRV, resting HR, breathing, baselines | 0.000001 |
| Strain, sleep need (minutes) | 0.000001 before rounding |
| Shown scores | None |

Fixtures are **made-up only**: Mazen's data never enters the repository. They cover gaps, short nights, naps, midnight, time-zone changes, daylight saving, missing beats and band restarts.

Matching the iPhone doesn't prove accuracy: Wateen has been compared with WHOOP on one person for about 16 nights.

## 6. WHOOP 5.0 on Android

| What | Status |
|---|---|
| Live heart rate through the band's broadcast setting | Offered by WHOOP; standard Bluetooth service |
| Battery and device details | Standard Bluetooth services |
| Stored history: beats, movement, temperature | **Unofficial.** Same messages the iPhone app uses |
| Blood oxygen | Not sent to Wateen; only from a WHOOP export |
| Full history on some firmware | Withheld without WHOOP's own token. Wateen doesn't forge, copy or bypass it |

**Feasibility:** likely, since the paused app already has the connection and history code [code]. **No record was found here of a full night on a real Android phone with this band [open]**, so it comes early in the plan.

**Background:** Android offers a companion-device service or a `connectedDevice` foreground service with a visible notification [web]. Try the companion route first, keep the foreground service as the fallback. Samsung and others may still stop apps, so Wateen catches up from the band's own memory and never promises constant syncing.

**WHOOP's app:** listen-only stays the default, so Wateen never takes the history WHOOP's app needs.

## 7. Privacy and security

- Health files and database encrypted with a key held in the Android Keystore; health data kept out of Android's cloud backup. Library to be chosen in phase 2.
- API keys: the user's own, in the Keystore, never in the app.
- **No crash-reporting or analytics service.** A local report without health data, shared only by the user.
- Delete everything from Settings.

## 8. Testing

| Kind | How |
|---|---|
| Calculations | Shared fixtures on GitHub, Swift and Kotlin |
| Bluetooth logic | Replayed made-up sessions: drop, restart, half-finished sync |
| Database | Every upgrade tested from each older version |
| Screens | Pictures in English and Arabic, light and dark, small and large phones, large text |
| Real phone | One full week with the band, on Mazen's Android phone |

Android builds run on GitHub's Linux machines. This cloud session can't reach Google's Android downloads at the moment, so app builds happen on GitHub.

## 9. Risks

1. **Real phone testing** depends on Mazen's Android phone; a Galaxy S21 FE (Android version not noted yet).
2. **WHOOP's firmware** can block the unofficial history at any time.
3. **Legal:** the look follows WHOOP's app. A second platform increases exposure. Needs a lawyer.
4. **Installing outside Google Play:** Google's developer verification started in four countries in September 2026 and is due worldwide in 2027 [web].
5. **Google Play** requires a health-apps declaration and privacy policy [web]. Publishing there is a separate decision.
6. **Two calculation cores** can drift. The shared fixtures must block a change that only touches one.

## 10. Phases

Each phase opens with a short explanation and ends with evidence, not with "the screen exists".

| Phase | Result | Finished when |
|---|---|---|
| 1. Audit | This document | Approved |
| 2. Foundation | New project, new signing key, GitHub build | An empty app builds and installs |
| 3. Calculations | Shared core | Fixtures match Swift |
| 4. **Band proof** (moved up from 6) | Connect and sync on a real phone | One full night arrives complete |
| 5. Design system | Colours, type, cards, rings | Side-by-side with iPhone approved |
| 6. Home and navigation | Home, days, dashboard | Works on band data |
| 7. Health screens | Sleep, recovery, strain, stress, trends | Same numbers as iPhone for the same input |
| 8. Coach and extras | Coach, food, journal, strength, achievements | Tested one by one |
| 9. Reliability | Background, restarts, battery | One week on a real phone |
| 10-11. Final checks | Comparison report, release | Mazen approves |

The band proof moves up because everything else depends on it.

## 11. Two copies

- **Personal, exact:** `WATEEN`, folder `wateen-android/`. The old `android/` folder stays until Mazen agrees to remove it.
- **Open source, cleaned:** `WATEEN-OPEN-SOURCE-`, folder `wateen-android/`, updated after each finished phase. No WHOOP pictures or videos, signing keys, personal details or real readings. Apache 2.0.

## Progress

- **Phase 3, part 1:** heart signals, sleep, naps, need, recovery, strain, activities, stress, calories, cycle, tuning, band messages, band alarms and alerts, caffeine, water, food, sleep plan, calorie target, Wateen Age, VO2 max, patterns, experiments, Hijri dates and Ramadan are ported to `wateen-android/shared`. `parity/run.sh` runs the same 10 made-up days through both cores in two time zones; the `Android core` check on GitHub compares every result whenever either side changes.
- **Found in the iPhone app:** when two of the band's movement flags tie within a 30-second block, `Epoch.build` picks one at random, so the same night can be read slightly differently on two launches. Kotlin takes the flag seen first. The iPhone fix changes a calculation and waits for Mazen.
- **Calculations:** Swift and Kotlin gave the same 84,307 results on GitHub (22 Dec), in Riyadh and New York time.
- **App:** `wateen-android/app` builds (`com.wateen.app`, Android 10 and up). Its words and fonts come from the iPhone's own files at build time. The first part of Home is drawn and matches the iPhone picture in light and dark, English; Arabic has no iPhone picture to compare with yet. Buttons don't open anything yet.
- **Pictures:** `./gradlew :app:testDebugUnitTest -Proborazzi.test.record=true`, then `parity/side.py iphone.png android.png out.png`.
- **Known difference:** Arabic uses Android's Arabic font, because Apple's may only be used on Apple devices. The icons are redrawn for the same reason.
- **Phase 4, band proof (built, not proven):** connect, pair, sync, encrypted storage, the background service and the Device settings screen. Tested only with made-up frames and Android's simulated Bluetooth (Android 10, 12 and 16). **No real band or phone has been tried yet.** The phase ends when one full night arrives whole; the temporary "Test night" card shows it, and goes afterwards.
- **What the band is told:** as on the iPhone, history is acknowledged only after it is saved to disk; listen-only is on until the person turns it off. When Wateen on Android downloads history, the band deletes it, so the iPhone won't get those hours.
- **Storage:** `files/band/*.sealed`, append-only blocks under AES-256-GCM. The key is locked by the Android Keystore; if it can't be opened nothing is saved or replaced, and the band keeps its data. Uninstalling removes everything; there's no backup on Android yet.
- **Background:** a `connectedDevice` foreground service with a quiet notice. The companion route in section 6 was not used, because it shows Android's own pairing window instead of the iPhone's look.
- **Signing key:** new, kept by Mazen, not in the repository. Builds read `WATEEN_KEY_FILE` and `WATEEN_KEY_PASSWORD`. Without the same key a new version can't be installed over the old one.
- **Found in the iPhone app:** when a band has nothing new for 45 seconds, `tick()` noted it as locked even if it gave history that day. The next history then read as a new WHOOP membership and switched the iPhone to listening mode. Neither app notes it now within three days of history (iPhone fixed 22 Dec, approved by Mazen).
- **Device settings, still missing:** device guide, band alerts, membership calendar, exporting and replaying raw files, nights recorded. Not yet compared with an iPhone picture, because the picture run hasn't delivered one.
- **Home, part 2:** Tonight's sleep, My Journal, Looking Ahead and the My Dashboard rows are drawn, and compared with the iPhone's English light pictures; Arabic and dark were checked by eye only. On a phone the rows stay empty until scores are worked out on it. Tonight's sleep uses the starting settings (wake 7:00, 8 hours). The buttons don't open anything yet.
- **Home, scores from the band:** the day is worked out on the phone from the band's records: sleep, recovery, strain, stress, health, activities and the dashboard. Nights and days are saved encrypted. A list that can't be opened is never saved over, and a damaged one is copied aside first. The Stress and Strain & recovery charts and the pinned small rings are drawn and compared with the iPhone's English light picture; Arabic and dark were checked by eye only.
- **Not checked against the iPhone automatically:** the step that puts the day together (`Today.kt`). On the iPhone it sits in the app, not in WateenCore, so there is no fixture for it. It is tested on made-up days; the single calculations it calls are the ones already matched. No real band has fed it yet.
- **From setup:** birth year, man or woman, weight and height now feed Strain, calories and heart rate zones, as on the iPhone. Until setup is done they are the iPhone's starting values (born 1995, not a woman, 75 kg, 175 cm). Sleep need is still 8 hours until Android has that setting.
- **Known difference:** Android files zone minutes under the Wateen day. The iPhone uses the calendar date, which can count minutes twice when awake past midnight.
- **Found in the iPhone app, not changed:** the usual value under Sleep debt is last night's debt divided by 7, not an average of the week (`SleepDebt.hours` ignores `count`). Android copies it until Mazen decides.
- **Home, part 3:** earlier days with the calendar, the daily insight cards, the day streak, Get Started, pull to refresh with the "Data caught up" banner, and the bottom bar. Earlier days and the new-account page are compared with the iPhone's English light pictures. The bottom bar, the calendar and the pull have no iPhone picture yet; they follow the Swift sizes. In the bottom bar only Today is built; the other tabs and Coach don't open.
- **Insight cards:** 39 of the iPhone's 41. The water and protein cards wait for Nutrition. On Android the "spotted a workout" card stays for the whole day; on the iPhone it goes at the next refresh. Which cards were shown is saved encrypted.
- **Found in the iPhone app, not changed:** the insight cards about minutes "this week" in heart rate zones count today only. Android copies it until Mazen decides.
- **Home, still missing:** More from Wateen (the date, missed night, briefing, body and fuel cards), and the pages behind the buttons.
- **Setup:** built (22 Dec) as a copy of the iPhone's new setup: welcome with language and digits, about you, features, body basics, daily goals, five band pages with the clips, done. The answers are sealed in their own folder, so erasing band data keeps them; language and digits are plain settings. Someone who already used a test version sees setup once and keeps their band and data.
  - Left out until Android can do them, not faked: Apple Health's page (Health Connect), your own AI, the WHOOP import. So the ring counts 5 steps, not 8.
  - Saved but not used yet, because those screens aren't built: caffeine, cycle, Hijri and Ramadan switches, and the calorie, protein and water goals.
  - Setup can't be opened again until Settings is built.
  - Not tested on a real phone: the clips playing, the permission question, finding a band from setup.
- **Next:** the night on Mazen's phone; More from Wateen; then the Sleep, Recovery and Strain pages.

## Sources

- https://blog.jetbrains.com/kotlin/2026/05/new-kmp-default-structure/
- https://kotlinlang.org/docs/multiplatform/shipathon-starter-guide.html
- https://developer.android.com/develop/connectivity/bluetooth/ble/background
- https://developer.android.com/develop/background-work/services/fgs/service-types
- https://developer.android.com/developer-verification/guides
- https://developer.android.com/health-and-fitness/health-connect/publish
