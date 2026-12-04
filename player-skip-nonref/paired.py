import re
import statistics
import sys
from pathlib import Path

FIELD = re.compile(r"(\w+)=([\w.\-]+)")
measure = Path(sys.argv[1])


def landings(path):
    rows = []
    for line in path.read_text().splitlines():
        m = re.search(r"first frame after seek (.*)", line)
        if m:
            f = dict(FIELD.findall(m.group(1)))
            if int(f["position_ms"]) != 0:
                rows.append(f)
    return rows


print("file round  target_pos(B)  pos(D)  lat B->D ms  frames B->D  skipped D")
summary = {}
for name in ["4k", "1080p", "h264gop6"]:
    for rnd in ["r1", "r2"]:
        b = landings(measure / f"s21-{name}-B-{rnd}.log")
        d = landings(measure / f"s21-{name}-D-{rnd}.log")
        assert len(b) == len(d), (name, rnd, len(b), len(d))
        for rb, rd in zip(b, d):
            same = "same" if rb["position_ms"] == rd["position_ms"] else "DIFF"
            print(f"{name:8} {rnd}  {rb['position_ms']:>6} {rd['position_ms']:>6} {same}  "
                  f"{rb['latency_ms']:>5} -> {rd['latency_ms']:>4}  "
                  f"{rb['inputs_queued']:>4} -> {rd['inputs_queued']:>3}  {rd.get('disposable_skipped')}")
            summary.setdefault(name, {"B": [], "D": [], "Bf": [], "Df": [], "skip": []})
            s = summary[name]
            s["B"].append(int(rb["latency_ms"]))
            s["D"].append(int(rd["latency_ms"]))
            s["Bf"].append(int(rb["inputs_queued"]))
            s["Df"].append(int(rd["inputs_queued"]))
            s["skip"].append(int(rd["disposable_skipped"]))
print()
print("| file | landings per build | B median (min-max) ms | D median (min-max) ms | B inputs median | D inputs median | D skipped median |")
print("|---|---|---|---|---|---|---|")
for name, s in summary.items():
    print(f"| {name} | {len(s['B'])} | {statistics.median(s['B']):.0f} ({min(s['B'])}-{max(s['B'])}) | "
          f"{statistics.median(s['D']):.0f} ({min(s['D'])}-{max(s['D'])}) | {statistics.median(s['Bf']):.0f} | "
          f"{statistics.median(s['Df']):.0f} | {statistics.median(s['skip']):.0f} |")
