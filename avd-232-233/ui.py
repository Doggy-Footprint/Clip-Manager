import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

def adb(*args, capture=True):
    return subprocess.run(["adb", *args], capture_output=capture, text=True).stdout

def dump(path=None):
    for _ in range(5):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        xml = adb("exec-out", "cat", "/sdcard/ui.xml")
        if xml.strip().startswith("<?xml"):
            if path:
                open(path, "w").write(xml)
            return ET.fromstring(xml)
        time.sleep(1)
    raise SystemExit("uiautomator dump failed")

def label(n):
    return n.get("text") or n.get("content-desc") or ""

def center(n):
    a, b, c, d = map(int, re.findall(r"\d+", n.get("bounds")))
    return (a + c) // 2, (b + d) // 2

def find(root, text, exact=True):
    out = []
    for n in root.iter("node"):
        v = label(n)
        if (v == text) if exact else (text in v):
            out.append(n)
    return out

def labels(root):
    return [label(n) for n in root.iter("node") if label(n)]

def main():
    cmd, *rest = sys.argv[1:]
    if cmd == "dump":
        root = dump(rest[0] if rest else None)
        print("\n".join(labels(root)))
    elif cmd in ("tap", "longtap", "tapsub"):
        text = rest[0]
        idx = int(rest[1]) if len(rest) > 1 else 0
        deadline = time.time() + 15
        while True:
            root = dump()
            hits = find(root, text, exact=(cmd != "tapsub"))
            if len(hits) > idx:
                break
            if time.time() > deadline:
                raise SystemExit(f"not found: {text}")
            time.sleep(1)
        x, y = center(hits[idx])
        if cmd == "longtap":
            adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "900")
        else:
            adb("shell", "input", "tap", str(x), str(y))
        print(f"{cmd} {text!r} at {x},{y}")
    elif cmd == "scrolltap":
        text = rest[0]
        for _ in range(20):
            hits = find(dump(), text)
            if hits and 150 < center(hits[0])[1] < 740:
                time.sleep(1)
                again = find(dump(), text)
                if again and center(again[0]) == center(hits[0]):
                    x, y = center(again[0])
                    adb("shell", "input", "tap", str(x), str(y))
                    print(f"scrolltap {text!r} at {x},{y}")
                    return
                continue
            adb("shell", "input", "swipe", "280", "600", "280", "350", "1500")
            time.sleep(1.5)
        raise SystemExit(f"not found after scrolling: {text}")
    elif cmd == "type":
        edits = [n for n in dump().iter("node") if n.get("class") == "android.widget.EditText"]
        if not edits:
            raise SystemExit("no text field")
        x, y = center(edits[0])
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.5)
        adb("shell", "input", "text", rest[0])
        print(f"typed into field at {x},{y}")
    elif cmd == "wait":
        text, timeout = rest[0], float(rest[1]) if len(rest) > 1 else 15
        deadline = time.time() + timeout
        while not find(dump(), text):
            if time.time() > deadline:
                raise SystemExit(f"timeout waiting for {text}")
            time.sleep(1)
        print(f"seen {text!r}")
    elif cmd == "has":
        root = dump()
        for t in rest:
            print(f"{t}: {'present' if find(root, t) else 'absent'}")
    else:
        raise SystemExit(f"unknown {cmd}")

main()
