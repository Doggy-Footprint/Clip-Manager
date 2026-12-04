import subprocess
import sys

path = sys.argv[1]
w, h = 1080, 2400
raw = subprocess.run(
    ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", path, "-f", "rawvideo", "-pix_fmt", "gray", "-"],
    capture_output=True, check=True,
).stdout


def bright(y0, y1):
    count = 0
    for y in range(y0, y1):
        row = raw[y * w:(y + 1) * w]
        count += sum(1 for v in row if v > 200)
    return count


top = bright(120, 330)
bottom = bright(2050, 2320)
shown = top > 2000 and bottom > 2000
print(f"top bright={top} bottom bright={bottom} -> controls {'shown' if shown else 'hidden'}")
