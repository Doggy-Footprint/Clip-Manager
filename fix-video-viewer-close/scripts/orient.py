import subprocess
import sys

path = sys.argv[1]
crop = sys.argv[2] if len(sys.argv) > 2 else None
probe = subprocess.run(
    ["ffprobe", "-v", "error", "-show_entries", "stream=width,height", "-of", "csv=p=0", path],
    capture_output=True, text=True, check=True,
).stdout.strip().split(",")
w, h = int(probe[0]), int(probe[1])
vf = []
if crop:
    cw, ch, _, _ = (int(v) for v in crop.split(":"))
    w, h = cw, ch
    vf = ["-vf", "crop=" + crop]
raw = subprocess.run(
    ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", path, *vf, "-f", "rawvideo", "-pix_fmt", "rgb24", "-"],
    capture_output=True, check=True,
).stdout


def bbox(test):
    xs, ys = [], []
    for y in range(0, h, 2):
        row = y * w * 3
        for x in range(0, w, 2):
            i = row + x * 3
            if test(raw[i], raw[i + 1], raw[i + 2]):
                xs.append(x)
                ys.append(y)
    if not xs:
        return None
    return min(xs), min(ys), max(xs), max(ys)


yellow = bbox(lambda r, g, b: r > 200 and g > 200 and b < 90)
red = bbox(lambda r, g, b: r > 200 and g < 70 and b < 70)
if yellow is None or red is None:
    print(f"{path}: pattern not found yellow={yellow} red={red}")
    sys.exit(2)
red_vertical = (red[3] - red[1]) > (red[2] - red[0])
yellow_top_left = yellow[1] <= red[1] + 4 and abs(yellow[0] - red[0]) <= 6
verdict = "upright" if red_vertical and yellow_top_left else "NOT upright"
print(f"{path}: red bar {'vertical' if red_vertical else 'horizontal'} {red}, yellow {yellow} -> {verdict}")
sys.exit(0 if verdict == "upright" else 1)
