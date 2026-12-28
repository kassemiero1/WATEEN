# The public open-source copy

`WATEEN-OPEN-SOURCE-` is a cleaned copy of both apps under Apache 2.0. Mazen asked on 28 Dec 2026 for both to be kept
up to date there, with install instructions. It is updated by hand after each release, never mirrored automatically.

**In it now:** WATEEN `d19ab44` (Build 456), iPhone and Android, cleaned.

## Never in it

- Mazen's name, readings, dates of his days, backups or exports, also not as "samples" in tests and comments
- WHOOP pictures or clips (`Wateen/Resources/Pairing`, `wateen-android/app/src/main/assets/pairing`, the original band picture)
- Methods named after other projects in `Bakeoff` (their licences differ), signing keys, `docs/research`, `Tools/analysis`

## Updating it

1. Two exports with `Tools/open-source/export.py`: one of the commit named above, one of the new release. The difference
   between them is what changed. Apply only that to the public copy, so its hand-cleaned files stay clean.
2. Bring its own documents up to date: README, `docs/INSTALL.md`, `ALGORITHMS`, `VALIDATION`, `PRIVACY`.
3. `Tools/open-source/scan.py`, and `real.py` with a WHOOP export kept outside both repositories. Look at every hit, and
   look at the pictures too: on 28 Dec a real day was found in the Android test samples only by looking.
4. Android tests here, then push. Its `Checks` run the Swift tests, the comparison of both apps, and both builds.
5. Change the commit named above.

## Different there on purpose

- Setup pages show the drawn band when there are no clips.
- Coach and the Claude summary don't say where the person lives.
- No ready-made downloads. `Build an iPhone file` makes one in a person's own fork.
