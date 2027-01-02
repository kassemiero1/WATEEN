#!/bin/bash
# The iPhone app's own Friends code against the real worker, run on this Mac.
cd "$(dirname "$0")/.." || exit 1
node serve.js & server=$!
trap 'kill $server' EXIT
for _ in $(seq 40); do curl -s -o /dev/null http://127.0.0.1:8791/ && break; sleep 0.25; done
log=$(mktemp)
WATEEN_FRIENDS_URL=http://127.0.0.1:8791 swift test --package-path ../Packages/WateenCore --filter testAgainstTheRealServer 2>&1 | tee "$log"
grep -q "Executed 1 test, with 0 failures" "$log" && ! grep -q "skipped" "$log"
