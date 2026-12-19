#!/usr/bin/env python3
"""Summarise the app's own main-thread recording (Wateen/App/MainThreadSampler.swift).

Usage: stacks_summary.py stacks.txt [marks.txt]
Runs on the CI Mac: names addresses with `atos` (app code) or the in-app nearest name.
Prints, for the main thread: busy time per test step, the app functions that the busy
time sits under, and what the busy time is spent on at the top of the stack.
"""
import collections
import os
import re
import subprocess
import sys

IDLE = ("mach_msg", "__CFRunLoopServiceMachPort", "__CFRunLoopRun", "semaphore_wait",
        "__psynch_cvwait", "kevent")


SELF_MARKS, LATE = [], []


def load(path):
    addrs, stacks, samples, start = {}, {}, [], 0.0
    with open(path, errors="replace") as f:
        for line in f:
            line = line.rstrip("\n")
            if line.startswith("NOTE "):
                print(line)
            elif line.startswith("M "):
                _, ms, label = line.split(" ", 2)
                SELF_MARKS.append((int(ms), label))
            elif line.startswith("F "):
                _, ms, dur = line.split()
                LATE.append((int(ms), int(dur)))
            elif line.startswith("START "):
                start = float(line.split()[1])
            elif line.startswith("A "):
                head, _, name = line.partition("\t")
                parts = head.split(" ", 3)
                addrs[int(parts[1], 16)] = (int(parts[2], 16), parts[3], name)
            elif line.startswith("S "):
                parts = line.split()
                stacks[int(parts[1])] = [int(x, 16) for x in parts[2:]]
            elif line.startswith("T "):
                _, ms, sid = line.split()
                samples.append((int(ms), int(sid)))
    return addrs, stacks, samples, start


def symbolicate(addrs):
    """Address -> (image short name, function name)."""
    names = {}
    by_image = collections.defaultdict(list)
    for a, (base, path, sname) in addrs.items():
        names[a] = (os.path.basename(path), sname)
        if path != "?" and os.path.exists(path):
            by_image[(path, base)].append(a)
    for (path, base), lst in by_image.items():
        short = os.path.basename(path)
        # atos only for the app's own code: system names come from the app (dladdr).
        if "Wateen" not in path:
            continue
        for i in range(0, len(lst), 400):
            chunk = lst[i:i + 400]
            try:
                out = subprocess.run(["xcrun", "atos", "-o", path, "-l", hex(base)] + [hex(a - 1) for a in chunk],
                                     capture_output=True, text=True, timeout=300).stdout.splitlines()
            except Exception as e:  # noqa: BLE001
                print("atos failed:", e)
                continue
            for a, line in zip(chunk, out):
                fn = re.sub(r"\s+\(in [^)]*\).*$", "", line.strip())
                names[a] = (short, fn)
    return names


def clean(fn):
    fn = re.sub(r"\(.*\)$", "", fn) if len(fn) > 160 else fn
    return fn[:170]


def main():
    addrs, stacks, samples, start = load(sys.argv[1])
    names = symbolicate(addrs)
    marks = list(SELF_MARKS)
    if len(sys.argv) > 2 and os.path.exists(sys.argv[2]):
        for line in open(sys.argv[2]):
            t, _, label = line.strip().partition(" ")
            marks.append(((float(t) - start) * 1000, label))

    def is_app(a):
        # The app's own code, not its entry point (on every stack).
        img, fn = names[a]
        return "Wateen" in img and not re.search(r"(^|\s|\$)main\b|entry_point", fn)

    def idle(sid):
        top = names[stacks[sid][0]][1]
        return any(k in top for k in IDLE)

    total = len(samples)
    busy = [(ms, sid) for ms, sid in samples if not idle(sid)]
    print(f"Main thread: {total} samples (~1 ms each), busy {len(busy)}, idle {total - len(busy)}")

    print("\n== Busy main thread per test step (ms busy / ms elapsed) ==")
    if marks:
        edges = [(0.0, "launch + loading")] + marks
        for i, (t, label) in enumerate(edges):
            end = edges[i + 1][0] if i + 1 < len(edges) else float("inf")
            b = sum(1 for ms, _ in busy if t <= ms < end)
            span = (end - t) if end != float("inf") else 0
            print(f"  {t/1000:7.1f}s  {label:24s} busy {b:6d} ms over {span:8.0f} ms")
    print("\n== Busy main thread per second ==")
    per = collections.Counter(ms // 1000 for ms, _ in busy)
    print("  " + " ".join(f"{s}:{per[s]}" for s in sorted(per)))

    def report(title, rows, limit=60):
        print(f"\n== {title} ==")
        for name, c in rows.most_common(limit):
            print(f"  {c:7d}  {name}")

    # Busy samples counted once under every app function on the stack (inclusive).
    inclusive = collections.Counter()
    deepest = collections.Counter()   # the app function nearest the top: what "owns" the work
    top = collections.Counter()       # what the CPU is literally running
    top_under = collections.defaultdict(collections.Counter)
    for ms, sid in busy:
        st = stacks[sid]
        seen = set()
        first = None
        for a in st:
            if is_app(a):
                fn = clean(names[a][1])
                if fn not in seen:
                    seen.add(fn); inclusive[fn] += 1
                if first is None:
                    first = fn
        owner = first or "(no app frame: SwiftUI/UIKit drawing, layout, animation)"
        deepest[owner] += 1
        t = f"{names[st[0]][0]}: {clean(names[st[0]][1])}"
        top[t] += 1
        top_under[owner][t] += 1

    if LATE:
        print("\n== Late frames (stutters) per step: count, total ms late, worst ms ==")
        edges = [(0, "launch + loading")] + sorted(marks)
        for i, (t, label) in enumerate(edges):
            end = edges[i + 1][0] if i + 1 < len(edges) else 10**12
            fs = [d for ms, d in LATE if t <= ms < end]
            print(f"  {t/1000:7.1f}s  {label:24s} {len(fs):4d} late, {sum(fs):6d} ms, worst {max(fs) if fs else 0} ms")
        print("\n== The 25 worst stutters: when, how long, what the main thread ran ==")
        for ms, dur in sorted(LATE, key=lambda x: -x[1])[:25]:
            inside = [sid for t, sid in busy if ms <= t < ms + dur]
            owners = collections.Counter()
            for sid in inside:
                st = stacks[sid]
                app = [clean(names[a][1])[:90] for a in st if is_app(a)]
                owners[app[0] if app else "(no app frame) " + clean(names[st[min(6, len(st)-1)]][1])[:70]] += 1
            print(f"  at {ms/1000:7.2f}s  {dur:4d} ms late; busy {len(inside)} ms: " +
                  "; ".join(f"{n} {o}" for o, n in owners.most_common(4)))
        # All work inside stutters, whole stack, once per stack.
        hit = collections.Counter()
        appin = collections.Counter()
        windows = sorted(LATE)
        for t, sid in busy:
            if any(ms <= t < ms + d for ms, d in windows):
                st = stacks[sid]
                for f in set(clean(names[a][1])[:110] for a in st):
                    hit[f] += 1
                for f in set(clean(names[a][1])[:110] for a in st if is_app(a)):
                    appin[f] += 1
        report("App functions inside stutters (whole stack)", appin, 60)
        report("All functions inside stutters (whole stack)", hit, 80)

    report("Busy time owned by the nearest app function (top of app code)", deepest, 70)
    report("Busy time inclusive under app functions", inclusive, 70)
    report("Busy time at the very top of the stack", top, 40)
    print("\n== For the 12 biggest owners, what runs above them ==")
    for owner, c in deepest.most_common(12):
        print(f"  [{c}] {owner}")
        for t, n in top_under[owner].most_common(6):
            print(f"        {n:6d}  {t}")
    # For work with no app frame, the system frames a few levels down tell what kind it is.
    mid = collections.Counter()
    for ms, sid in busy:
        st = stacks[sid]
        if not any(is_app(a) for a in st):
            chain = " < ".join(clean(names[a][1])[:60] for a in st[:8])
            mid[chain] += 1
    report("No-app-frame busy stacks (top 8 frames)", mid, 25)

    # Whole-stack view, all code: busy samples under each function (once per stack).
    # The UI test's own queries run on the app's main thread too (XCT...); shown apart.
    xct = 0
    sysinc = collections.Counter()
    for ms, sid in busy:
        st = stacks[sid]
        fns = [clean(names[a][1])[:110] for a in st]
        if any("XCT" in f or "XCElement" in f for f in fns):
            xct += 1
            continue
        for f in set(fns):
            sysinc[f] += 1
    print(f"\nBusy samples that are the UI test reading the screen (not the app): {xct}")
    report("Busy time under each function, whole stack (test work left out)", sysinc, 90)


if __name__ == "__main__":
    main()
