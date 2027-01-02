#!/bin/bash
# Runs the code in <folder>/code on the folder's data and prints every metric's miss (averages only).
#   score.sh <folder made by workspace.sh> <name> [all]
# Tunes as the phone did: on the WHOOP import saved in the backup (FIT=24). FIT=fresh tunes on the whole export instead, which then isn't unseen.
# "all" also writes the plain tables for the Python scripts (trial/raw.csv, raw.npy, beats.csv).
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); D=$(realpath "$1"); name=$2; umask 077
# The body profile comes from the backup and is never printed.
eval "$(python3 -I - "$D/bk/settings.plist" <<'P'
import plistlib, sys
p = plistlib.load(open(sys.argv[1], 'rb'))
print(f"export AGE={2026 - int(p['profile.birthYear'])} KG={float(p['profile.weightKg'])} CM={float(p['profile.heightCm'])} FEMALE={int(p['profile.sex'] == 'female')} NEED={float(p.get('sleep.needHours', 8))} SEEN={float(p['hr.highestSeen'])}")
P
)"
export AGE=${AGE_OVERRIDE:-$AGE}
export TRIAL=$D/trial TRIAL_BK=$D/bk TRIAL_WH=$D/wh ZONE=${ZONE:-Asia/Riyadh} FIT=${FIT:-24} SLEEP=again OUT=$name.csv DATA=$D ZONE_SECONDS=${ZONE_SECONDS:-10800}
cat > "$D/heap.gradle" <<'G'
allprojects { tasks.withType(Test).configureEach { if (name == "jvmTest") { maxHeapSize = "5g"; outputs.upToDateWhen { false }; outputs.doNotCacheIf("trial") { true } } } }
G
tests=(--tests '*BaselineTrial*' --tests '*RealTrial*'); [ "${3:-}" = all ] && tests+=(--tests '*StepTrial*' --tests '*HeartTrial*')
cd "$D/code/wateen-android"
./gradlew -I "$D/heap.gradle" --no-configuration-cache :shared:jvmTest "${tests[@]}" --console=plain -i > "$D/trial/$name.log" 2>&1 || { grep -E '^e:|FAILED|went wrong|Exception' "$D/trial/$name.log" | head; echo "See $D/trial/$name.log"; exit 1; }
grep -E 'cover: [0-9]|nights [0-9]+ ->|BUILD' "$D/trial/$name.log" | cut -c1-200
[ "${3:-}" = all ] && python3 "$here/steps_raw.py" > "$D/im/steps.txt"
python3 -I "$here/scorecard.py" --test
python3 -I "$here/scorecard.py" "$D/wh" "$D/trial/baseline.csv" "$D/trial/$name.csv" "$D/im/det_$name.csv" "$name" | tee "$D/im/card_$name.txt"
