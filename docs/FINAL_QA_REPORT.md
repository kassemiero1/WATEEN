# Wateen final QA report

Not started. Filled in at milestone M8. Until then this file records the QA baseline only.

## Baseline (5 Dec 2026, `c780dba`, build 189)
| Area | Result | Evidence |
|---|---|---|
| Core unit tests | PASS | CI run 47523692246 |
| IPA build | PASS | same run |
| Render audit EN + AR | PASS | dispatch on `3c300de` (last audited commit before the merge) |
| Tap crawl EN | PASS (0 serious) | `ui-crawl-en-*` |
| Tap crawl AR | PASS WITH LIMITATIONS (2 known false positives on shard 0; shards 1-2 last run on `5b7cbc4`) | `ui-crawl-ar-*` |
| Device: band, alarm, haptics, backup, widgets, Siri | NOT TESTED on 189 | needs Mazen |
| Design acceptance | FAIL | rejected by Mazen 5 Dec |
| Feature preservation vs 158 | FAIL | O1, O3 |

## M1 (5 Dec 2026, `32572d6` + audit filter `470e39d`)

- CI build and core tests: pass.
- Audit arabic-western (every screen rendered): 0 findings.
- Tap-every-control crawl: en 0-2 clean, ar 1 clean. ar 0 had 2 iOS system texts (Apple Health prompt, URL), filtered in `470e39d`; re-run clean. ar 2: first run failed to launch the simulator (infrastructure); re-run found 2 texts from iOS's own keyboard tip ("slide to type" + Continue), not app text, filtered in `04638ce`. No app crashes, no app text problems.
- Not yet verified on Mazen's iPhone.
