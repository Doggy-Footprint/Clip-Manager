import subprocess
import sys

path, x0, y0, x1, y1 = sys.argv[1], *(int(v) for v in sys.argv[2:6])
w = 1080
raw = subprocess.run(
    ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", path, "-f", "rawvideo", "-pix_fmt", "gray", "-"],
    capture_output=True, check=True,
).stdout
print(sum(1 for y in range(y0, y1) for v in raw[y * w + x0:y * w + x1] if v > 200))
