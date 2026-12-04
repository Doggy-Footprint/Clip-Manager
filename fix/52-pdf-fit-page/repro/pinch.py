import os
import re
import subprocess
import sys
import tempfile

ADB = os.path.expanduser("~/Library/Android/sdk/platform-tools/adb")


def adb(*args: str) -> str:
    return subprocess.run([ADB, *args], capture_output=True, text=True, check=True).stdout


def touch_device() -> tuple[str, int, int]:
    out = adb("shell", "getevent", "-pl")
    device = None
    wanted = os.environ.get("HQA_TOUCH")
    for block in out.split("add device")[1:]:
        path = re.search(r"(/dev/input/event\d+)", block).group(1)
        if wanted and path != wanted:
            continue
        x = re.search(r"ABS_MT_POSITION_X\s*:.*?max (\d+)", block)
        y = re.search(r"ABS_MT_POSITION_Y\s*:.*?max (\d+)", block)
        if x and y:
            device = (path, int(x.group(1)), int(y.group(1)))
            break
    if device is None:
        raise SystemExit("no multi-touch device")
    return device


def display_size() -> tuple[int, int]:
    out = adb("shell", "wm", "size")
    w, h = re.findall(r"(\d+)x(\d+)", out)[-1]
    return int(w), int(h)


def rotation() -> int:
    out = adb("shell", "dumpsys", "input")
    m = re.search(r"Viewport INTERNAL:.*?orientation=(\d)", out)
    return int(m.group(1)) if m else 0


def uinput_pinch(points: list[list[tuple[str, str]]], max_x: int, max_y: int) -> None:
    import json

    def axis(code: int, maximum: int) -> dict:
        return {"code": code, "info": {"value": 0, "minimum": 0, "maximum": maximum, "fuzz": 0, "flat": 0, "resolution": 0}}

    cmds = [{
        "id": 7, "command": "register", "name": "hqa-pinch", "vid": 0x18D1, "pid": 0x7A01, "bus": "usb",
        "configuration": [
            {"type": 100, "data": [1, 3]},
            {"type": 101, "data": [330]},
            {"type": 103, "data": [47, 53, 54, 57]},
            {"type": 110, "data": [1]},
        ],
        "abs_info": [axis(47, 9), axis(53, max_x), axis(54, max_y), axis(57, 65535)],
    }, {"id": 7, "command": "delay", "duration": 1500}]
    first = points[0]
    down = []
    for slot, (px, py) in enumerate(first):
        down += [3, 47, slot, 3, 57, 900 + slot, 3, 53, int(px), 3, 54, int(py)]
    down += [1, 330, 1, 0, 0, 0]
    cmds.append({"id": 7, "command": "inject", "events": down})
    for step in points[1:]:
        cmds.append({"id": 7, "command": "delay", "duration": 16})
        move = []
        for slot, (px, py) in enumerate(step):
            move += [3, 47, slot, 3, 53, int(px), 3, 54, int(py)]
        cmds.append({"id": 7, "command": "inject", "events": move + [0, 0, 0]})
    cmds.append({"id": 7, "command": "delay", "duration": 16})
    cmds.append({"id": 7, "command": "inject", "events": [3, 47, 0, 3, 57, -1, 3, 47, 1, 3, 57, -1, 1, 330, 0, 0, 0, 0]})
    cmds.append({"id": 7, "command": "delay", "duration": 500})
    with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False) as f:
        f.write("\n".join(json.dumps(c) for c in cmds) + "\n")
        local = f.name
    adb("push", local, "/data/local/tmp/hqa_pinch.json")
    os.unlink(local)
    adb("shell", "uinput", "/data/local/tmp/hqa_pinch.json")


def main(cx: int, cy: int, start_half: int, end_half: int, steps: int = 16) -> None:
    width, height = display_size()
    if os.environ.get("HQA_UINPUT"):
        turn = rotation()

        def nat(x: float, y: float) -> tuple[str, str]:
            if turn == 1:
                return str(round(width - 1 - y)), str(round(x))
            if turn == 3:
                return str(round(y)), str(round(height - 1 - x))
            return str(round(x)), str(round(y))

        points = []
        for i in range(steps + 1):
            half = start_half + (end_half - start_half) * i / steps
            points.append([nat(cx - half, cy), nat(cx + half, cy)])
        uinput_pinch(points, width - 1, height - 1)
        return
    dev, max_x, max_y = touch_device()
    turn = rotation()

    def natural(x: float, y: float) -> tuple[float, float]:
        if turn == 1:
            return width - 1 - y, x
        if turn == 3:
            return y, height - 1 - x
        return x, y

    def pos(x: float, y: float) -> tuple[str, str]:
        nx, ny = natural(x, y)
        return str(round(nx * max_x / (width - 1))), str(round(ny * max_y / (height - 1)))
    lines = []
    ev = lambda t, c, v: lines.append(f"sendevent {dev} {t} {c} {v}")
    syn = lambda: ev(0, 0, 0)
    for slot, sign in ((0, -1), (1, 1)):
        ev(3, 47, slot)
        ev(3, 57, 900 + slot)
        px, py = pos(cx + sign * start_half, cy)
        ev(3, 53, px)
        ev(3, 54, py)
    ev(1, 330, 1)
    syn()
    for i in range(1, steps + 1):
        half = start_half + (end_half - start_half) * i / steps
        for slot, sign in ((0, -1), (1, 1)):
            px, py = pos(cx + sign * half, cy)
            ev(3, 47, slot)
            ev(3, 53, px)
            ev(3, 54, py)
        syn()
    for slot in (0, 1):
        ev(3, 47, slot)
        ev(3, 57, 4294967295)
    ev(1, 330, 0)
    syn()
    with tempfile.NamedTemporaryFile("w", suffix=".sh", delete=False) as f:
        f.write("\n".join(lines) + "\n")
        local = f.name
    adb("push", local, "/data/local/tmp/hqa_pinch.sh")
    os.unlink(local)
    adb("shell", "sh", "/data/local/tmp/hqa_pinch.sh")


if __name__ == "__main__":
    main(*[int(a) for a in sys.argv[1:]])
