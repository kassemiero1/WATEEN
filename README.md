# Wateen (وتين)

*Understand your body. Own your day.*

Wateen is a personal, open-source iOS app for the Whoop 5.0 band. Everything is
computed and stored on the iPhone.

## What works now (no band needed)

- **Prayer times** calculated on device: 10 published methods, Standard or Hanafi Asr, high-latitude rules, midnight and last third of the night.
- **Sun**: sunrise, sunset, first and last light, golden hour, day length, drawn as a live sky arc.
- **Hijri date** from the Umm al-Qura calendar, with a ±2 day adjustment and the day rolling over at Maghrib.
- **Caffeine**: one-tap logging and an estimated "caffeine in body" curve (absorption + your half-life), with the time you'll drop below a sleep-friendly level.
- **Water**: quick logging, daily goal, 7-day history.
- **Band layer**: the `BandTransport` interface and a `MockBand`. The real Bluetooth transport is a placeholder until it can be verified on the band.

Sleep, Strain and Lab tabs are placeholders until the band is paired.

## Install on iPhone (no Mac build needed)

Every push to `main` builds an unsigned IPA in GitHub Actions.

1. Open the repo's **Releases** and download the IPA from **Latest build**
   (or open **Actions → Build → latest run → Artifacts**).
2. On the Mac, open **iLoader → Import IPA** and choose it. iLoader signs it with your Apple ID.
3. With a free Apple ID the install lasts 7 days. Re-import to renew; your data stays.

To build a new version by hand: **Actions → Build → Run workflow**.

## Project layout

```
project.yml                 XcodeGen spec (the .xcodeproj is generated, not committed)
Packages/WateenCore/        Pure logic, unit-tested with `swift test`
  Sky/                      Solar math, prayer times, sun times
  Calendar/                 Hijri date
  Intake/                   Caffeine model, hydration
  Band/                     BandTransport interface + MockBand
Wateen/                     The SwiftUI app
  DesignSystem/             Color tokens, type scale, components
  Features/                 Today, Nutrition, Settings, band-pending tabs
  Services/                 Location, settings, SwiftData model
  Bluetooth/                Placeholder for the Whoop BLE transport
```

## Design system

Views never use raw colors. They use semantic roles in
`Wateen/DesignSystem/ColorTokens.swift` (`background`, `surface`, `raised`,
`textPrimary`, `accentFill`, `accentInk`, data colors...). The palette is a
placeholder (dark-first, lime accent) and is swapped in that one file.

## Build locally (optional)

Needs a Mac with a recent Xcode:

```
brew install xcodegen
xcodegen generate
open Wateen.xcodeproj
```

Core logic tests run anywhere Swift runs: `swift test --package-path Packages/WateenCore`.

## License

MIT
