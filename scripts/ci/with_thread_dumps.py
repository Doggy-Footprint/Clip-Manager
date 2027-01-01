#!/usr/bin/env python3
import subprocess
import sys
import threading
import time
from pathlib import Path

SECONDS_PER_DUMP = 60


def output_of(*command):
    try:
        return subprocess.run(command, capture_output=True, text=True, timeout=SECONDS_PER_DUMP).stdout
    except (OSError, subprocess.TimeoutExpired) as problem:
        return f"{problem}\n"


def dump_threads(folder):
    folder.mkdir(parents=True, exist_ok=True)
    moment = time.strftime("%H%M%S")
    pids = [word for word in output_of("jps", "-q").split() if word.isdigit()]
    for pid in pids:
        (folder / f"{moment}-{pid}.txt").write_text(output_of("jstack", "-l", pid))
    print(f"with_thread_dumps.py: still running, wrote the threads of {len(pids)} JVMs to {folder}", flush=True)


def dump_until(finished, first_after, then_every, folder):
    wait = first_after
    while not finished.wait(wait):
        dump_threads(folder)
        wait = then_every


def main(first_after, then_every, folder, *command):
    finished = threading.Event()
    watcher = threading.Thread(
        target=dump_until, args=(finished, float(first_after), float(then_every), Path(folder)), daemon=True
    )
    watcher.start()
    try:
        return subprocess.run(command).returncode
    finally:
        finished.set()


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:]))
