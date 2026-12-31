# SideStore: sign-in and pairing file (worked 31 Dec 2026)

What got SideStore working again on Mazen's iPhone (iOS 27.2.1), and Build 484 installed through it
with his data kept. "Worked" means he reported each step done; which single setting mattered was
not tested separately.

## The build
`SideStore-health-a6cb0e7.ipa`, from the workflow `.github/workflows/sidestore-healthkit.yml`
(patches in `tools/sidestore-healthkit/`), in the draft release `sidestore-health-login`. It has
Apple Health, the app name Apple now asks for, and SideStore's own pairing fix (#1799).
Do not use the `4f3d18d` build: it ignores the pairing file iLoader places.
Install it over the old one with iLoader, Import IPA. iLoader's own SideStore buttons install a
copy without these patches.

## Errors, in the order they came
| Code | Meaning (as far as known) | What was done |
|---|---|---|
| -20970 | Since about 25 Dec Apple refuses sign-ins that do not name the app | The build above |
| -22410 | General "try again"; cause not known | On-Device Anisette off, server Jkcoxson, auto rotation off, Reset adi.pb with headers kept |
| -29004 | "Environment mismatch": since about 20 Dec Apple refuses most sign-in helpers set up without a serial number (user reports, not confirmed by SideStore) | User Customizations, Anisette Client Configuration, Serial Number `C02000000000`, Save Overrides, then Reset adi.pb with headers kept, reopen, sign in once |

## Pairing file
"Select the pairing file": use the cable, VPN off. In iLoader: Delete Stored Pairing, reconnect and
Trust, Manage Pairing File, Place next to SideStore. Then close and reopen SideStore. Settings,
Pairing File Management should say "Configured".
Not needed so far: SideStore's own Wireless Pairing on the same page.

## Rules
- Never delete Wateen or SideStore to fix this; deleting Wateen deletes his data.
- One sign-in per change: many attempts could lock the Apple account.
- Stop at any "revoke certificate" question.
- Unplug the cable before turning the VPN on (it crashed his Mac before).
- Install Wateen through SideStore; the normal iLoader can switch Apple Health off.
