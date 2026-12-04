import subprocess
import sys


def gray(path, x, y, w, h):
    return subprocess.run(
        ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", path, "-vf", f"crop={w}:{h}:{x}:{y}",
         "-f", "rawvideo", "-pix_fmt", "gray", "-"],
        capture_output=True, check=True,
    ).stdout


cmd = sys.argv[1]
if cmd == "luma":
    path, x, y, w, h = sys.argv[2], *map(int, sys.argv[3:7])
    px = gray(path, x, y, w, h)
    print(round(sum(px) / len(px)))
elif cmd == "diff":
    a, b, x, y, w, h = sys.argv[2], sys.argv[3], *map(int, sys.argv[4:8])
    pa, pb = gray(a, x, y, w, h), gray(b, x, y, w, h)
    print(round(sum(abs(p - q) for p, q in zip(pa, pb)) / len(pa), 1))
elif cmd == "rows":
    path, rows = sys.argv[2], int(sys.argv[3])
    out = []
    for r in range(rows):
        px = gray(path, 0, r * 25, 1080, 25)
        out.append(str(round(sum(px) / len(px))))
    print(" ".join(out))
