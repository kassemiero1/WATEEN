# Wateen traceability matrix

Requirement → screen → UI → logic → service/integration → data → test → result. Baseline `c780dba`.
Paths: `F/` = `Wateen/Features/`, `C/` = `Packages/WateenCore/Sources/WateenCore/`, `B/` = `Wateen/Bluetooth/`, `S/` = `Wateen/Services/`.
Result: PASS (unit) = CI unit test; CRAWL = simulator tap crawl; DEVICE = Mazen's phone; NOT RUN.

| Feature (register) | Req | Screen / journey | UI component | Logic | Service / integration | Data | Test | Result |
|---|---|---|---|---|---|---|---|---|
| Pair and connect band (A1) | REQ-001 | Onboarding pairing, Health > Band | `F/Onboarding/PairingFlow`, `F/Health/BandView` | `B/WhoopBLETransport` | CoreBluetooth | `band.peripheralID`, connection-log | BAND-1..4 | DEVICE on 158; NOT RUN on 189 |
| Benchmark mode (A2) | REQ-020 | Band | `BandView` toggle | `WhoopBLETransport.benchmark` | BLE | `band.benchmark` | BAND-2 | DEVICE on 158 |
| History offload (A4) | REQ-001 | Band > Sync | `BandView` | `C/Band/HistoryOffload`, `tick()` | BLE | `band/records-*.bin` | BAND-7 | NOT RUN |
| Sleep (A6) | REQ-001 | Today Sleep dial → Sleep | `WDial`, `F/Health/HealthViews` SleepView | `C/Analytics/Sleep`, `SleepScore`, `Wear` | `B/BandInsights` | `band/nights.json` | BandAnalyticsTests, SCORE-1 | PASS (unit); DEVICE close except deep |
| Recovery (A7) | REQ-001 | Today Recovery dial → Recovery | `WDial`, `F/Health/RecoveryView` | `C/Analytics/Recovery`, `HRV` | `BandInsights` | nights, baseline | unit, SCORE-2 | PASS (unit); device calibrating |
| Strain (A8) | REQ-022 | Today Strain dial → Strain | `WDial`, StrainView, `StrainPlanSheet` | `C/Analytics/HeartZones`, `EnergyBurn`, `StrainPlanner` | `BandInsights`, HealthKit steps | `band/days.json` | unit, SCORE-3 | PASS (unit); DEVICE low before fix |
| Live HR (A3) | REQ-001 | Vitals, Band, Live workout | `F/Vitals/VitalsView` | `WhoopBLETransport.live` | BLE | in memory | BAND-1 | DEVICE on 158 |
| Stress (A10) | REQ-029 | Today tile → Stress | `StressHomeCard`, `F/Stress/StressView` | `C/Analytics/Stress` | `BandInsights` | `stress.eveningSummary` | crawl | CRAWL |
| Health monitor (A14) | REQ-029 | Today tile → Vitals | Today `healthTile` | `vitalsInRange` | `BandInsights` | baseline | TODAY-5 | CRAWL |
| Band alarm (A11) | REQ-014 | Today Tonight → Sleep planner | `F/Health/SleepPlannerView`, `F/Alarm/AlarmView` | `BandAlarmSync.apply/smartFire`, `C/Band/BandAlarm` | BLE cmd 66/69/19/122 | `alarm.*` | ALARM-1..4 | NOT RUN on 189 |
| Wake ritual (A12) | REQ-015 | Phone alarm → breathing check | `F/Alarm/BreathingCheckView` | `F/Alarm/PhoneAlarm` | AlarmKit, notifications | `pendingBreathCheck` | ALARM-5 | NOT RUN |
| Band alerts (A13) | REQ-032 | Settings > Band alerts | `F/BandAlerts/BandAlertsView` | `C/Band/BandAlerts`, `BandAlertCenter` | BLE | alert keys | BandAlertsTests, ALARM-6 | PASS (unit); NOT RUN device |
| Coach (B1) | REQ-016 | Dock و → Coach | `F/Coach/CoachView` | `F/Coach/CoachContext` | `C/AI/AIClient` (Claude/OpenAI/Gemini/compat) | Keychain keys | COACH-1..3 | CRAWL (no key) |
| Page coach (B3) | build 158 | 8 pages (not Today) | `F/Coach/PageCoach` | — | AI | `coach.*` | COACH-4 | PARTIAL |
| AI food logging (B4) | REQ-016 | Add food > Describe/Photo | `F/Nutrition/AddFoodSheet` | — | AIClient | `IntakeEntry` | NUTR-5 | NOT RUN |
| Caffeine (B5) | REQ-011 | Nutrition, Today + menu, Siri | `IntakeViews`, Today menu | `C/Intake/Caffeine` | — | `IntakeEntry` | CoreTests, NUTR-3 | PASS (unit), CRAWL |
| Hydration (B6) | | Nutrition, Today Fuel, Siri | `NutritionView`, Fuel card | `C/Intake/Hydration` | HealthKit write | `IntakeEntry` | CoreTests, NUTR-4 | PASS (unit), CRAWL |
| Instant response (B7) | directive B | Today Timeline (hidden) | Today `Timeline` | `C/Analytics/InstantResponse` | `B/ResponseCenter` | live HR + logs | TODAY-13 | **FAIL (hidden by default)** |
| Patterns, experiments (C2) | directive C | Lab > Patterns | `F/Lab/PatternViews` | `C/Analytics/Patterns` | — | logs, nights | unit, LAB-2 | PASS (unit), CRAWL |
| Bake-off (C3) | REQ-019 | Lab > Scores | `F/Lab/ScoreboardView` | `C/Bakeoff/*` | `B/BakeoffStore` | `reference-stages.json`, picks | SweepTests, LAB-3 | PASS (unit), CRAWL |
| Learn, articles (C6) | REQ-029 | Lab > Learn, (i) sheets | `F/Learn/*` | — | Safari links | — | crawl | CRAWL |
| Lab results (C7) | build 158 | Health > Lab results | `F/Labs/LabResults` | — | AIClient | `labs.json` | DATA-2 | **FAIL (not in backup)** |
| Sleep planner (D1) | REQ-029 | Today Tonight → planner | `SleepPlannerView`, `SleepPlanViews` | `C/Sleep/SleepPlan` | notifications | `sleep.*` | CoreTests | PASS (unit), CRAWL |
| Hijri / Gregorian date (F2) | REQ-010 | Today | (none in 189) | `C/Calendar/HijriDate` | — | `feature.hijri`, `hijri.adjustment` | CoreTests, TODAY-12 | PASS (unit); **FAIL (not shown)** |
| Ramadan (F4) | REQ-011 | Today card, Settings | `F/Ramadan/RamadanViews` | `C/Ramadan/Ramadan` | Live Activity | ramadan keys | TODAY-11 | NOT RUN |
| Journal (F5) | build 158 | Today + menu | `F/Journal/JournalView` | `JournalStore` | — | `journal.json` | DATA-2 | **FAIL (not in backup)** |
| Cycle (G) | REQ-012 | Health > Cycle calendar | `F/Cycle/*` | `C/Cycle/CycleModel` | — | `cycle.*` | unit (cycle baselines) | PASS (unit) |
| Backup (H7) | REQ-025 | Settings > Backup | `F/Settings/BackupSection` | `S/Backup` | Files | zip v1 | DATA-1/2 | PARTIAL |
| Whoop import (H6) | REQ-017 | Setup, Settings | `F/Import/WhoopImportView` | `C/Import/WhoopExport` | Files | `whoop-import.json` | CoreTests, DATA-4 | PASS (unit) |
| Apple Health (H5) | REQ-018 | Settings > Apple Health | `F/Settings/AppleHealthSection` | `S/HealthSync` | HealthKit | sync IDs | DATA-5 | install DEVICE-verified |
| Claude connector (B9) | PR 8 | Settings > Claude | `F/Settings/ClaudeSection` | `S/ClaudeExport` | Cloudflare Worker | 90 days upload | — | NOT RUN |
| Widgets / Live Activities (F7) | 27 Nov | Home/Lock Screen | `WateenWidget/*` | `S/WidgetSync`, `S/LiveActivities` | App Group | snapshot | WIDGET-1/2 | NOT RUN |
| Siri (F8) | 28 Nov | Shortcuts | `Wateen/Intents` | — | App Intents | `IntakeEntry` | SIRI-1 | NOT RUN |
| Weather / environmental (E) | REQ-007 | — | — | — | — | — | — | REMOVED (Mazen 5 Dec) |
