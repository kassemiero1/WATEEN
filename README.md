# Wateen (وتين)

*Understand your body. Own your day.*

Wateen is a personal, open-source iOS app for the Whoop 5.0 band. Everything is
computed and stored on the iPhone. No account and no cloud. The AI features use
your own API key.

## What it does

- **Today**: recovery, sleep and strain at a glance, plus the day's timeline (logs, sleep, workouts), a short briefing and the Gregorian and Hijri dates.
- **Band (Whoop 5.0)**: CoreBluetooth pairing, live heart rate, history offload (each chunk is saved before it is acknowledged), battery, and firmware lock detection.
  - Benchmark mode only listens, so the Whoop app keeps scoring nights during the membership month.
  - Live-only recording works when the firmware holds back history.
  - Raw frames are logged; hello replies and diagnostics are never stored.
- **Sleep**: detection, stages, hypnogram, sleep need and debt, and a 7-night trend. Patchy nights are marked rather than scored.
- **Recovery and strain**: baselines (cycle-aware for women), recovery from HRV, resting HR and sleep, heart-rate strain on a 0-21 scale, heart-rate zones and detected workouts. Every number is labelled measured, estimate or pattern.
- **Lab**:
  - 30-day trends.
  - Patterns tested with permutation tests and labelled "not proven".
  - Two-week N-of-1 experiments.
  - Wateen vs Whoop comparison.
  - **Scoreboard**: every metric in the Whoop export is worked out with several method versions (Wateen's own, plus NOOP-style, OpenStrap-style and published methods) and scored against Whoop's numbers. The closest version is picked after 10 nights.
- **Nutrition**: meals with macros, Saudi and Arabic dishes, barcode lookup (Open Food Facts), AI estimates from a photo or a description, caffeine-in-body curve, water and Ramadan mode.
- **Coach**: answers questions about your own data, with each claim tagged by how certain it is. Uses your own Claude, ChatGPT, Gemini or OpenAI-compatible key.
- **Claude**: Settings > Claude sends a 7- or 30-day summary to the Claude app, and an optional connector on your own free Cloudflare account lets Claude read your data in any chat (see [connector/](connector/README.md)).
- **Alarm**: a silent band vibration alarm, plus an iPhone alarm with a breathing check to stop it.
- **Imports**: the Whoop data export (cycles, sleeps, naps, workouts and zones), Apple Health export.zip/export.xml, and Whoop sleep stage screenshots read by your AI.
- **Siri and Shortcuts**: log water, caffeine and meals, ask for today's recovery, and get a text summary of the last days to send to Claude or any app. There is also an optional "recovery ready" morning notification.
- **Arabic**: full Arabic UI with right-to-left layout. Choose the language and the digits (Western or Arabic-Indic) in Settings.
- **Backup**: one file with everything, saved to Files, and restore from it.
- **Demo mode** (Settings): three weeks of made-up band data and a matching Whoop export, so every screen can be reviewed without a band. It's kept apart from real data and deleted when turned off.

## Install on iPhone (no Mac build needed)

Every push to `main` builds unsigned IPAs in GitHub Actions. The repo is private, so you need to sign in to GitHub to download them.

1. Open **Releases → Latest build** and download `Wateen.ipa`. If it won't install, try `-nohealth`, then `-nohealth-nowidget`.
2. On the Mac, open **iLoader → Import IPA** and choose the file. iLoader signs it with your Apple ID.
3. With a free Apple ID the install lasts 7 days. Re-import to renew; your data stays. Make a backup (Settings → Backup) before you reinstall.

## Test band on the Mac

`fakeband` (in `Tools/FakeBand`, built by CI into the latest release as `fakeband-macos.zip`) makes a Mac look like a band, so pairing and live heart rate can be tested without one.

```
unzip fakeband-macos.zip && xattr -d com.apple.quarantine fakeband
./fakeband              # resting heart rate
./fakeband --workout    # ramps up to about 150 bpm and back
./fakeband --replay raw-20261207.bin --speed 10
```

Allow Terminal under System Settings → Privacy & Security → Bluetooth, then in Wateen go to Band → Search for bands. Wateen recognises the test band and saves nothing from it. It has no Whoop token and doesn't answer commands, so it behaves like a band that only shares live heart rate.

## Project layout

```
project.yml                 XcodeGen spec (the .xcodeproj is generated, not committed)
Packages/WateenCore/        Pure logic, unit-tested with `swift test`
  Band/                     Whoop 5.0 frames, decoders, history offload, replay harness
  Analytics/                Epochs, HRV, sleep, recovery, strain, workouts, wear, patterns
  Bakeoff/                  Method versions per metric, scoreboard, reference stages
  Import/                   ZIP read/write, Whoop export, Apple Health export
  Intake/ Nutrition/ Cycle/ Calendar/ AI/
Wateen/                     The SwiftUI app
  Bluetooth/                CoreBluetooth transport, band store, insights, bake-off store
  Features/                 Today, Nutrition, Health (Sleep, Strain, Band), Lab, Coach, Alarm, Settings
  Intents/                  Siri and Shortcuts
  Resources/                String catalogs (English, Arabic), fonts, pairing media
WateenWidget/               Home and Lock Screen widgets, Live Activities
Tools/FakeBand/             Mac command-line test band
connector/                  Claude connector: one-file Cloudflare Worker (MCP) and setup guide
```

## Algorithms

All methods are open and cited in the source. These are estimates, not medical
measurements. Whoop's own algorithms are proprietary, so Wateen doesn't
reproduce them. Instead, the Scoreboard measures how close each open method
gets to Whoop's numbers on your own nights.

## Build locally (optional)

Needs a Mac with a recent Xcode:

```
brew install xcodegen
xcodegen generate
open Wateen.xcodeproj
```

Core logic tests run anywhere Swift runs: `swift test --package-path Packages/WateenCore`.

## License

MIT for Wateen's own code. The bundled pairing clips are Whoop's media, kept
for personal use only, which is why the repository is private.
