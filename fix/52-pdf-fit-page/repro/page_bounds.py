import os
import re
import subprocess
import sys

ADB = os.path.expanduser("~/Library/Android/sdk/platform-tools/adb")


def bounds(desc: str) -> list[int] | None:
    out = subprocess.run([ADB, "exec-out", "uiautomator", "dump", "/dev/tty"], capture_output=True, text=True).stdout
    for node in re.findall(r"<node [^>]*>", out):
        if f'content-desc="{desc}"' in node:
            return [int(v) for v in re.findall(r"\d+", re.search(r'bounds="([^"]+)"', node).group(1))]
    return None


if __name__ == "__main__":
    b = bounds(sys.argv[1])
    if b is None:
        print("missing")
        sys.exit(1)
    left, top, right, bottom = b
    print(f"{left} {top} {right} {bottom} ratio={(bottom - top) / (right - left):.3f}")
