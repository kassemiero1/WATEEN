#!/usr/bin/env python3
"""Explain quick swipes that left the page where it was (WateenUITests/SwipeTrace.swift).

Usage: stuck_swipes.py stacks.txt
For each stuck swipe: the touch as the app got it, which gestures took it, and what the main thread
ran from a second before to half a second after. Then the same figures for the swipes that worked.
"""
import collections
import re
import sys

import stacks_summary as ss

addrs, stacks, samples, _ = ss.load(sys.argv[1])
names = ss.symbolicate(addrs)
marks = sorted(ss.SELF_MARKS)


def is_app(a):
    img, fn = names[a]
    return "Wateen" in img and not re.search(r"(^|\s|\$)main\b|entry_point", fn)


def idle(sid):
    return any(k in names[stacks[sid][0]][1] for k in ss.IDLE)


touches = collections.defaultdict(list)
for ms, label in marks:
    m = re.match(r"touch (\d+) (.*)", label)
    if m:
        touches[int(m.group(1))].append((ms, m.group(2)))

rows = []
for n, ev in touches.items():
    res = next((t for _, t in ev if t.startswith("result")), "")
    m = re.search(r"finger (-?\d+) pt, page (-?\d+) pt", res)
    end = next((t for _, t in ev if t.startswith("ended") or t.startswith("cancelled")), "")
    e = re.search(r"in (-?\d+) ms, (\d+) moves, (-?\d+) ms late", end)
    b = re.search(r"(-?\d+) ms late", ev[0][1])
    if m and e and b:
        rows.append(dict(n=n, finger=int(m.group(1)), page=int(m.group(2)), took=int(e.group(1)), moves=int(e.group(2)),
                         late=int(b.group(1)), endlate=int(e.group(3)), at=ev[0][0], ev=ev))

# The test's own quick swipes: 180 pt up. (The positioning drags are longer or hold at the end.)
quick = [r for r in rows if -200 < r["finger"] < -160 and r["took"] < 450]
stuck = [r for r in quick if r["page"] < 60]
print(f"touches {len(rows)}, quick swipes {len(quick)}, stuck {len(stuck)}")
for label, group in (("worked", [r for r in quick if r["page"] >= 60]), ("stuck", stuck)):
    for r in group if label == "stuck" else sorted(group, key=lambda r: -r["late"])[:12]:
        print(f"  {label}: touch {r['n']} at {r['at']/1000:.2f}s began {r['late']} ms late, ended {r['endlate']} ms late, "
              f"{r['took']} ms, {r['moves']} moves, page {r['page']} pt")

for r in stuck:
    print(f"\n==== stuck touch {r['n']} ====")
    for ms, t in r["ev"]:
        print(f"  {ms/1000:8.3f}s {t[:6000]}")
    a, z = r["at"] - 1000, r["ev"][-1][0]
    owners, chains = collections.Counter(), collections.Counter()
    for ms, sid in samples:
        if a <= ms <= z and not idle(sid):
            st = stacks[sid]
            app = [ss.clean(names[x][1])[:110] for x in st if is_app(x)]
            owners[" < ".join(app[:3]) if app else "(no app frame)"] += 1
            if not app:
                chains[" < ".join(ss.clean(names[x][1])[:50] for x in st[3:12])] += 1
    print(f"  main thread busy {sum(owners.values())} samples in {z - a} ms:")
    for o, c in owners.most_common(14):
        print(f"    {c:5d}  {o}")
    for o, c in chains.most_common(5):
        print(f"    system {c:5d}  {o}")
    print("  late frames: " + ", ".join(f"{ms/1000:.2f}s+{d}ms" for ms, d in ss.LATE if a <= ms <= z))
for r in [r for r in quick if r["page"] >= 60][:8]:
    print("\nA swipe that worked, to compare:")
    for ms, t in r["ev"]:
        print(f"  {ms/1000:8.3f}s {t[:6000]}")
