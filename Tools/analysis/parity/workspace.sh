#!/bin/bash
# Makes a private research folder from a Wateen backup and a WHOOP export, and runs the app's own code on them.
#   Tools/analysis/parity/workspace.sh <backup.zip> <whoop-export.zip> <new folder OUTSIDE the repo>
# The originals are only read. The app's code is a separate copy in <folder>/code: change it there, then run score.sh again.
# Everything in the folder is health data: never commit it. ZONE sets the time zone (default Asia/Riyadh).
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); repo=$(git -C "$here" rev-parse --show-toplevel)
[ $# -eq 3 ] || { sed -n 2,6p "$0"; exit 1; }
bk=$(realpath "$1"); wh=$(realpath "$2"); D=$(realpath -m "$3")
case "$D/" in "$repo"/*) echo "Choose a folder outside the repo: it will hold health data."; exit 1;; esac
[ ! -e "$D" ] || { echo "$D is already there; give a new folder."; exit 1; }
umask 077; mkdir -p "$D/bk" "$D/wh" "$D/trial" "$D/im"
unzip -q "$bk" -d "$D/bk"; unzip -q "$wh" -d "$D/wh"
for x in bk wh; do in=("$D/$x"/*); [ ${#in[@]} -eq 1 ] && [ -d "${in[0]}" ] && { mv "${in[0]}"/* "$D/$x"/; rmdir "${in[0]}"; }; done
[ -f "$D/bk/band/nights.json" ] && [ -f "$D/wh/physiological_cycles.csv" ] || { echo "These don't look like a Wateen backup and a WHOOP export."; exit 1; }
(cd "$D" && python3 -I "$here/dec31/conv.py")
cp "$here"/dec31/*.py "$D"/; cp "$here"/dec31/im/*.py "$here"/sleep/*.py "$D/im"/
git clone -q "file://$repo" "$D/code"
# Uncommitted work in the repo isn't copied; say so.
git -C "$repo" diff --quiet HEAD -- wateen-android/shared || echo "Note: the shared code has uncommitted changes that this copy doesn't have."
cp "$here"/{Step,Baseline,Real,Heart}Trial.kt "$D/code/wateen-android/shared/src/jvmTest/kotlin/com/wateen/shared/"
"$here/score.sh" "$D" new all
