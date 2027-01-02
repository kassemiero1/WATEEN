#!/bin/bash
# The Android app's own Friends code against the real worker, run on this computer.
cd "$(dirname "$0")/.." || exit 1
node serve.js & server=$!
trap 'kill $server' EXIT
for _ in $(seq 40); do curl -s -o /dev/null http://127.0.0.1:8791/ && break; sleep 0.25; done
cd "${WATEEN_ANDROID:-../wateen-android}" && WATEEN_FRIENDS_URL=http://127.0.0.1:8791 ./gradlew :shared:jvmTest --tests '*FriendsTest*' --rerun --console=plain -q
