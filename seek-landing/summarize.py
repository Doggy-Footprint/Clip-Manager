import re
import statistics
import sys
from pathlib import Path

LANDING = re.compile(r"first frame after seek (.*)")
FIELD = re.compile(r"(\w+)=([\w.\-]+)")


def landings(path):
    rows = []
    for line in Path(path).read_text().splitlines():
        m = LANDING.search(line)
        if not m:
            continue
        fields = dict(FIELD.findall(m.group(1)))
        if fields.get("decoder") is None or int(fields["position_ms"]) == 0:
            continue
        rows.append(fields)
    return rows


def frames(row):
    if row["decoder"] == "hw":
        return int(row["outputs_unrendered"])
    return int(row["frames_held"])


def fit(xs, ys):
    mx, my = statistics.fmean(xs), statistics.fmean(ys)
    sxx = sum((x - mx) ** 2 for x in xs)
    if sxx == 0:
        return my, 0.0
    b = sum((x - mx) * (y - my) for x, y in zip(xs, ys)) / sxx
    return my - b * mx, b


for path in sys.argv[1:]:
    rows = landings(path)
    if not rows:
        print(f"{Path(path).stem}: no landings")
        continue
    lat = [int(r["latency_ms"]) for r in rows]
    n = [frames(r) for r in rows]
    a, b = fit(n, lat)
    decoders = sorted({r["decoder"] for r in rows})
    line = (f"{Path(path).stem}: n={len(rows)} decoder={','.join(decoders)} "
            f"latency median={statistics.median(lat):.0f} min={min(lat)} max={max(lat)} "
            f"frames median={statistics.median(n):.0f} fit={a:.0f}ms+{b:.2f}ms/frame")
    if decoders == ["hw"]:
        def mean(key):
            return statistics.fmean(float(r[key]) for r in rows)
        line += (f" in_flight_max={max(int(r['max_in_flight']) for r in rows)}"
                 f" out_wait={mean('output_wait_ms'):.0f}ms in_wait={mean('input_wait_ms'):.0f}ms"
                 f" out_timeouts={mean('output_timeouts'):.1f} flush={mean('flush_ms'):.1f}ms")
    print(line)
