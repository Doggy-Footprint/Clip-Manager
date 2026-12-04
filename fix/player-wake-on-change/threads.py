import sys

secs = float(sys.argv[1])


def parse(path):
    out = {}
    for line in open(path).read().strip().splitlines():
        parts = line.split("|", 3)
        if len(parts) < 4:
            continue
        tid, name, stat, vol = parts
        rest = stat[stat.rfind(")") + 2 :].split()
        if len(rest) < 13 or not vol.strip():
            continue
        out[tid] = (name, int(rest[11]) + int(rest[12]), int(vol.split()[-1]))
    return out


b = parse(sys.argv[2])
a = parse(sys.argv[3])
rows = sorted(
    ((vol - b[tid][2], cpu - b[tid][1], tid, name) for tid, (name, cpu, vol) in a.items() if tid in b),
    reverse=True,
)
wakeups = sum(r[0] for r in rows)
ticks = sum(r[1] for r in rows)
print(f"window {secs:.0f}s threads={len(rows)} total_wakeups={wakeups} ({wakeups / secs:.1f}/s) total_cpu_ticks={ticks}")
for w, c, tid, name in rows[:8]:
    print(f"  tid={tid:>6} {name:<16} wakeups={w:>6} ({w / secs:6.1f}/s) cpu_ticks={c}")
