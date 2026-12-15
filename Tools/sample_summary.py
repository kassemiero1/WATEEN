#!/usr/bin/env python3
"""Summarise macOS `sample` output for the app (profile CI job, lag hunt 15 Dec 2026).

Prints how busy the main thread was, Wateen's own functions with the most main-thread
samples (including what they call), the busiest SwiftUI/system functions under them,
and the hottest functions across all threads.

Usage: sample_summary.py sample.txt
"""
import re
import sys
from collections import Counter

LINE = re.compile(r"^(?P<indent>[\s+!:|]*?)(?P<count>\d+)\s+(?P<sym>.+?)\s+\(in (?P<bin>[^)]+)\)")
THREAD = re.compile(r"^\s{4}(\d+)\s+Thread_\S+(.*)$")


def main(path):
    text = open(path, errors="replace").read().splitlines()
    try:
        start = next(i for i, l in enumerate(text) if l.startswith("Call graph:"))
    except StopIteration:
        print("No call graph in", path)
        return
    end = next((i for i, l in enumerate(text) if i > start and l.startswith("Total number in stack")), len(text))

    threads = []  # (header, count, lines)
    for l in text[start + 1:end]:
        m = THREAD.match(l)
        if m:
            threads.append([m.group(2).strip(), int(m.group(1)), []])
        elif threads:
            threads[-1][2].append(l)

    print("== Threads (samples, 1 per ms) ==")
    for h, n, _ in sorted(threads, key=lambda t: -t[1])[:10]:
        print(f"{n:7d}  {h[:120]}")

    main_t = next((t for t in threads if "com.apple.main-thread" in t[0]), None)
    if main_t:
        header, total, lines = main_t
        incl, other = Counter(), Counter()
        idle = 0
        stack = []  # (depth, sym, binary) of the frames above this line
        for l in lines:
            m = LINE.match(l)
            if not m:
                continue
            depth = len(m.group("indent"))
            count, binary = int(m.group("count")), m.group("bin")
            sym = re.sub(r"\s+\+\s+\d+$", "", m.group("sym"))
            while stack and stack[-1][0] >= depth:
                stack.pop()
            ancestors = {s for _, s, _ in stack}
            under_wateen = any("Wateen" in b for _, _, b in stack)
            if ("mach_msg2_trap" in sym or "__CFRunLoopServiceMachPort" in sym) \
                    and not any("__CFRunLoopServiceMachPort" in a for a in ancestors):
                idle += count
            if sym not in ancestors:
                if "Wateen" in binary:
                    incl[sym] += count
                elif under_wateen:
                    other[sym] += count
            stack.append((depth, sym, binary))
        print(f"\n== Main thread: {total} samples, about {idle} waiting (idle), {total - idle} busy ==")
        print("\n== Main thread: Wateen functions, samples incl. what they call ==")
        for s, n in incl.most_common(70):
            print(f"{n:7d}  {s[:170]}")
        print("\n== Main thread: system functions called from Wateen code ==")
        for s, n in other.most_common(30):
            print(f"{n:7d}  {s[:170]}")

    top = next((i for i, l in enumerate(text) if l.startswith("Sort by top of stack")), None)
    if top is not None:
        print("\n== All threads: hottest functions (top of stack) ==")
        for l in text[top + 1:top + 41]:
            if l.strip():
                print(l.rstrip()[:200])


if __name__ == "__main__":
    main(sys.argv[1])
