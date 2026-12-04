import subprocess
import sys
from collections import Counter
from pathlib import Path

STEP = 2


def load(path):
    probe = subprocess.run(
        ["ffprobe", "-v", "error", "-show_entries", "stream=width,height", "-of", "csv=p=0", str(path)],
        capture_output=True, text=True, check=True,
    ).stdout.strip().split(",")
    width, height = int(probe[0]), int(probe[1])
    raw = subprocess.run(
        ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", str(path), "-f", "rawvideo", "-pix_fmt", "rgb24", "-"],
        capture_output=True, check=True,
    ).stdout
    return width, height, raw


def pane(path, area):
    left, top, bottom = area
    width, height, raw = load(path)
    pixels = []
    for y in range(top, height - bottom, STEP):
        row = y * width * 3
        for x in range(left, width, STEP):
            i = row + x * 3
            pixels.append((x, y, raw[i], raw[i + 1], raw[i + 2]))
    return pixels


def stats(path, area):
    pixels = pane(path, area)
    background = Counter((r, g, b) for _, _, r, g, b in pixels).most_common(1)[0][0]
    content = [p for p in pixels if max(abs(p[2] - background[0]), abs(p[3] - background[1]), abs(p[4] - background[2])) > 40]
    yellow = sum(1 for _, _, r, g, b in pixels if r > 200 and g > 200 and b < 100)
    box = None
    if content:
        xs = [p[0] for p in content]
        ys = [p[1] for p in content]
        box = (min(xs), min(ys), max(xs) + STEP, max(ys) + STEP)
    return {"background": background, "content": len(content) / len(pixels), "yellow": yellow / len(pixels), "box": box}


def differing(a, b, area):
    pa, pb = pane(a, area), pane(b, area)
    return sum(1 for p, q in zip(pa, pb) if p[2:] != q[2:]) / len(pa)


def describe(name, s):
    box = s["box"]
    if box is None:
        shape = "none"
    else:
        w, h = box[2] - box[0], box[3] - box[1]
        shape = f"{w}x{h} {'portrait' if h > w else 'landscape'}"
    return f"{name:11} background=rgb{s['background']} content={s['content']:.3f} yellow={s['yellow']:.3f} content_box={shape}"


def check_i3(d, area):
    shown = {name: stats(d / f"{name}-a.png", area) for name in ("gif", "webp", "png_device", "png_alpha")}
    for name, s in shown.items():
        print(describe(name, s))
    moved = differing(d / "gif-a.png", d / "gif-b.png", area)
    print(f"gif frames differ in {moved:.3f} of the pane")
    failures = []
    if shown["gif"]["content"] < 0.05 or moved < 0.001:
        failures.append("animated.gif is blank or frozen")
    if shown["webp"]["content"] < 0.05:
        failures.append("bars.webp is blank")
    if shown["png_alpha"]["yellow"] < 0.01:
        failures.append("alpha_ok.png lost its opaque yellow bar")
    if shown["png_device"]["content"] < 0.001:
        print("투명배경.png shows only the background color")
    print("RESULT " + ("FAIL: " + "; ".join(failures) if failures else "app renders GIF, WebP and alpha PNG"))
    return 1 if failures else 0


def main():
    mode = sys.argv[1]
    area = (int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]))
    target = Path(sys.argv[5])
    if mode == "i3":
        sys.exit(check_i3(target, area))
    print(describe(target.stem, stats(target, area)))


main()
