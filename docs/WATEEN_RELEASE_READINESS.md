# Wateen release readiness

Final assessment happens at M8. Current snapshot for build 189 (`c780dba`), 5 Dec 2026.

| Area | Result | Note |
|---|---|---|
| Build success | PASS | CI IPA built |
| Stability | NOT TESTED | no device crash reports collected |
| Feature completeness | FAIL | Today lost dates, briefing, responses, live HR, page coach |
| Integration reliability (band) | NOT TESTED | PR 9 reconnect unproven on device |
| Data integrity | PASS WITH LIMITATIONS | install-over keeps data; backup misses journal and lab results |
| Regression results | PASS WITH LIMITATIONS | CI green; device checks not run |
| UI consistency | FAIL | two design systems; owner rejected |
| Light and dark | NOT TESTED | light mode of new kit not reviewed |
| Arabic and English | PASS | render audit |
| Accessibility | PASS WITH LIMITATIONS | VoiceOver labels audited; Dynamic Type not reviewed on new kit |
| Performance | NOT TESTED | Today main-thread freeze fixed (R22) |
| Privacy | PASS | audit §10 |
| Error handling | NOT TESTED | |

## Build and install (Mazen's environment)
1. Push a `claude/…` branch / merge a PR to `main` only when approved; CI builds `Wateen.ipa` (+ `-nohealth`, `-nohealth-nowidget`) on release "latest".
2. On the iPhone: SideStore → + → pick the IPA (LocalDevVPN on). Installs over the existing app and keeps data.
3. Before installing: Settings > Backup (note: Journal and Lab results are not in the backup yet).
4. The Mac is not needed for building (Xcode does not run on it). Backup install path: patched iloader-health.
