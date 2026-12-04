import subprocess
import sys


def frames(video: str, crop: str):
    w, h = [int(v) for v in crop.split(":")[:2]]
    raw = subprocess.run(
        ["ffmpeg", "-hide_banner", "-loglevel", "error", "-i", video, "-vf", f"crop={crop},scale=160:-2", "-f", "rawvideo", "-pix_fmt", "rgb24", "-"],
        capture_output=True,
        check=True,
    ).stdout
    sh = round(h * 160 / w / 2) * 2
    size = 160 * sh * 3
    for i in range(0, len(raw) - size + 1, size):
        yield raw[i : i + size]


def kind(frame: bytes) -> str:
    n = len(frame) // 3
    red = green = 0
    for i in range(0, len(frame), 3):
        r, g, b = frame[i], frame[i + 1], frame[i + 2]
        if r > 200 and g < 60 and b < 60:
            red += 1
        elif g > 200 and r < 60 and b < 60:
            green += 1
    if red / n > 0.01:
        return "R"
    if green / n > 0.01:
        return "G"
    return "."


if __name__ == "__main__":
    series = "".join(kind(f) for f in frames(sys.argv[1], sys.argv[2]))
    print(series)
    collapsed = "".join(c for i, c in enumerate(series) if i == 0 or series[i - 1] != c)
    print("runs:", collapsed)
    stale = "R.R" in collapsed or ("RG" in collapsed)
    print("STALE" if stale else "CLEAN")
