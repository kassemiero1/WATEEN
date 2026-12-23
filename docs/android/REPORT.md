# Wateen for Android: review report

23 Dec 2026. What is built, how it was checked, and what is not proven. The plan is `PLAN.md`.

**In one line:** every iPhone page and feature that can exist on Android is built and tested on a computer. Nothing here has been proven on a real phone with a real band yet.

## 1. What counts as proven

| Level | Meaning | What is there today |
|---|---|---|
| Same calculation as the iPhone | GitHub feeds the same made-up days to the Swift and the Kotlin calculations and compares every result | All calculations in `shared/` that the iPhone keeps in WateenCore |
| Tested on a computer | Automatic tests on a simulated Android phone | Storage, backup, setup, pages, links, food, journal, strength, cycle, alarm, alerts, imports, widgets, connector |
| Looks like the iPhone | Page pictures compared by eye with iPhone pictures | Most pages in English. Arabic and dark were mostly checked by eye alone |
| Works on a real phone | Used on Mazen's S21 FE with the band | **Nothing yet** |

Matching the iPhone does not prove accuracy. Wateen has been compared with WHOOP on one person for about 16 nights.

## 2. Features

Built: setup, pairing, Home with earlier days and insight cards, Sleep, Recovery, Strain, activities and live workouts with a route line, Health, vitals, trends, Stress and breathing, Wateen Age, alarm with the wake-up check, sleep planner, Nutrition with barcode and AI photo, Journal, Strength, lab results, cycle, Ramadan, Coach with memory and chats, the Lab scoreboard, patterns and experiments, profile, levels, streaks and achievements, WHOOP import, Apple Health export import, Health Connect, Claude summary and connector, notifications, band alerts, backup and restore, demo mode, seven home-screen widgets and the app icon's press-and-hold menu.

Different from the iPhone, on purpose:

- Arabic uses Android's Arabic font, and icons are redrawn, because Apple's may only be used on Apple devices.
- Health Connect stands in for Apple Health.
- The Ramadan countdown is a lasting notification instead of a Live Activity.
- A workout's route is a line without a map behind it.
- Turning demo mode on or off starts the app again. The band keeps saving to the real data meanwhile.
- An iPhone backup can be restored on Android. An Android backup can't be opened on the iPhone.
- The widgets are drawn as pictures, with the text given to screen readers, because Android's widgets can't use the app's fonts or draw a ring.
- Weather and prayer times are left out.

## 3. The band

- The heart rate broadcast, battery and device details are standard Bluetooth. Stored history is **unofficial**: the same messages the iPhone app uses, worked out by the community. WHOOP can block them at any time.
- Wateen doesn't forge, copy or bypass WHOOP's own sign-in. Blood oxygen comes only from a WHOOP export.
- Listen-only is on until the person turns it off. History is acknowledged only after it is saved. When Android downloads history the band deletes it, so the iPhone won't get those hours.
- Android may stop the app in the background, Samsung especially. Wateen catches up from the band's memory; it doesn't promise constant syncing.

## 4. Privacy and safety

- Band data, logs, profile and AI keys are sealed with AES-256-GCM. The key is locked by the Android Keystore. Ordinary settings, such as switches and goals, are not sealed. Android's cloud backup is off.
- A backup file made by the person is **not** encrypted: whoever has the file can read it. AI keys and the connector's key are never in it.
- No analytics and no crash service. The connection log has no health readings and leaves the phone only when shared.
- The internet is used only for: the person's own AI, food barcode lookups, and their own Claude connector server if they set one up.
- Location is asked for a workout's route (and by Android 11 and older to find a band). The camera is used for barcodes, meal photos and lab reports. The microphone is used only while talking to the Journal or Coach.
- Health Connect is off until turned on. Then food, water and caffeine are saved there, and weight, height, steps, distance, floors, calories and workouts are read.
- No signing key, password or API key is in the repository.

## 5. Not tested, needs a real phone

1. Finding, pairing and one full night with the band.
2. The alarm: sound, full screen, repeat until the wake-up check is done. After an overnight restart the phone's own alarm can't ring until the phone is unlocked; the band still buzzes.
3. Notifications, permission windows, Health Connect, camera, microphone, GPS, widgets on Samsung's home screen.
4. Speed: opening, the scoreboard, a large restore, turning on demo mode.
5. Battery use over a day, and a week without the app being stopped.

## 6. Found in the iPhone app

Fixed in both apps on 23 Dec, not yet in an iPhone release: the shading under the weekly lines left out a corner; the legend of the weekly Sleep stress chart sat on its numbers.

Waiting for Mazen, copied as they are:

- "Usual" under Sleep debt is last night's debt divided by 7, not an average.
- The cards about minutes "this week" in heart rate zones count today only.
- "First green" looks only at the last 30 days.
- Two of the band's movement flags tying inside 30 seconds are settled at random, so a night can read slightly differently on two launches. Android takes the first.

## 7. Risks

1. **Legal:** the look follows WHOOP's app, and history uses unofficial messages. Both need a lawyer before any public release. Nothing here is legal advice.
2. **Two calculation cores** can drift. The GitHub check runs whenever either changes. The step that puts a day together (`Today.kt`) is outside it, because on the iPhone it sits in the app.
3. **Installing outside Google Play** will need Google's developer verification. Google Play asks for a health-apps declaration and a privacy policy. That is a separate decision.
4. **The signing key** is kept by Mazen. Without it a new version can't replace an installed one.

## 8. Next

1. One night on the S21 FE with the test app.
2. Fix what that shows, then a week of normal use.
3. After that: copy the cleaned version to the open-source repository, and decide about the old `android/` folder.
