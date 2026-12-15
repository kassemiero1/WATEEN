#!/usr/bin/env python3
"""Summarise an `xctrace export` of a Time Profiler table (schema time-profile).

Prints where the app's main thread spent its time: total busy time, the functions
with the most time of their own, and Wateen's own functions with the most time
including what they call. Used by the "profile" CI job (lag hunt, 15 Dec 2026).

Usage: profile_summary.py tp.xml
"""
import sys
import xml.etree.ElementTree as ET
from collections import Counter


def main(path):
    tree = ET.parse(path)
    root = tree.getroot()
    by_id = {}

    def resolve(el):
        if el is None:
            return None
        ref = el.get("ref")
        if ref is not None:
            return by_id.get(ref, el)
        i = el.get("id")
        if i is not None:
            by_id[i] = el
        return el

    # Register every element with an id first: refs can point to elements inside earlier rows.
    for el in root.iter():
        i = el.get("id")
        if i is not None and i not in by_id:
            by_id[i] = el

    self_main, incl_main, self_all = Counter(), Counter(), Counter()
    total_main = total_all = 0
    threads = Counter()

    for row in root.iter("row"):
        thread = resolve(row.find("thread"))
        weight_el = resolve(row.find("weight"))
        bt = resolve(row.find("backtrace"))
        try:
            w = int(weight_el.text) if weight_el is not None and weight_el.text else 1_000_000
        except ValueError:
            w = 1_000_000
        tname = thread.get("fmt", "") if thread is not None else ""
        threads[tname.split(" 0x")[0]] += w
        frames = []
        if bt is not None:
            for f in bt.findall("frame"):
                f = resolve(f)
                name = f.get("name") or f.get("addr") or "?"
                b = f.find("binary")
                b = resolve(b) if b is not None else None
                binary = b.get("name", "") if b is not None else ""
                frames.append((name, binary))
        total_all += w
        if frames:
            self_all[frames[0][0]] += w
        if "Main Thread" not in tname:
            continue
        total_main += w
        if frames:
            self_main[frames[0][0]] += w
        seen = set()
        for name, binary in frames:
            if "Wateen" in binary and name not in seen:
                seen.add(name)
                incl_main[name] += w

    ms = lambda ns: ns / 1e6
    print(f"Samples total {ms(total_all):.0f} ms, main thread {ms(total_main):.0f} ms")
    print("\n== Threads ==")
    for t, w in threads.most_common(12):
        print(f"{ms(w):9.0f} ms  {t[:110]}")
    print("\n== Main thread: own time ==")
    for n, w in self_main.most_common(40):
        print(f"{ms(w):9.0f} ms  {n[:160]}")
    print("\n== Main thread: Wateen functions incl. callees ==")
    for n, w in incl_main.most_common(80):
        print(f"{ms(w):9.0f} ms  {n[:160]}")
    print("\n== All threads: own time ==")
    for n, w in self_all.most_common(25):
        print(f"{ms(w):9.0f} ms  {n[:160]}")


if __name__ == "__main__":
    main(sys.argv[1])
