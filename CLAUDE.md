# Wateen

Start with `docs/handover/MASTER_HANDOVER.md`, then the workflow standards, audit and
next-session prompt in the same folder (where everything is, the owner's rules, how to build and
publish through GitHub CI, open problems). Calculation history: `docs/ALGORITHM_CHANGES.md`.

Never-break rules (details in the handover):
- Never push to `main` without Mazen's explicit go for that change (it publishes a release).
- Never break or wipe stored data; keep bundle id `com.wateen.app`.
- Ask before calculation, storage, privacy or paid changes; test calculation changes on his
  data against WHOOP's numbers, held out, before changing Swift.
- His health data (backups, WHOOP exports) never goes into the repo, CI or outside services.
- Logged lifting never changes Strain. Arabic is simple modern فصحى (not
  dialect) with Western digits; see `docs/arabic-style.md`.
- Mazen isn't technical: short, plain replies; approval questions last, on their own.
