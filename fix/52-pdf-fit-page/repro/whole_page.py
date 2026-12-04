import subprocess
import sys

WHOLE = 842 / 595


def rgb(png: str) -> tuple[int, int, bytes]:
    probe = subprocess.run(
        ["ffprobe", "-v", "error", "-select_streams", "v", "-show_entries", "stream=width,height", "-of", "csv=p=0", png],
        capture_output=True, text=True, check=True,
    ).stdout.strip().split(",")
    w, h = int(probe[0]), int(probe[1])
    raw = subprocess.run(
        ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", png, "-f", "rawvideo", "-pix_fmt", "rgb24", "-"],
        capture_output=True, check=True,
    ).stdout
    return w, h, raw


def blue(raw: bytes, w: int, x: int, y: int) -> bool:
    i = (y * w + x) * 3
    return raw[i] < 80 and raw[i + 1] < 80 and raw[i + 2] > 180


def horizontal_lines(w: int, h: int, raw: bytes) -> list[tuple[int, int, int]]:
    lines = []
    for y in range(h):
        run = best = start = best_start = 0
        for x in range(w):
            if blue(raw, w, x, y):
                if run == 0:
                    start = x
                run += 1
                if run > best:
                    best, best_start = run, start
            else:
                run = 0
        if best > 100:
            lines.append((y, best_start, best))
    merged = []
    last_y = -10
    for y, x, length in lines:
        if not (merged and y - last_y <= 3 and abs(length - merged[-1][2]) < 10):
            merged.append((y, x, length))
        last_y = y
    return merged


if __name__ == "__main__":
    w, h, raw = rgb(sys.argv[1])
    lines = horizontal_lines(w, h, raw)
    print("blue page edges (y, x, length):", lines)
    whole = any(
        abs((b[0] - a[0]) / a[2] - WHOLE) < 0.05 and abs(a[2] - b[2]) < 8
        for i, a in enumerate(lines) for b in lines[i + 1:]
    )
    print("WHOLE" if whole else "CUT")
    sys.exit(0 if whole else 1)
