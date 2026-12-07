#!/usr/bin/env python3
from __future__ import annotations

import os
import shutil
import subprocess
import sys
from pathlib import Path


def git(cwd: Path, *args: str) -> str:
    return subprocess.run(["git", "-C", str(cwd), *args], check=True, stdout=subprocess.PIPE, text=True).stdout


def entries(top: Path) -> list[str]:
    include = top / ".worktreeinclude"
    lines = include.read_text(encoding="utf-8").splitlines() if include.is_file() else []
    return [line.strip().rstrip("/") for line in lines if line.strip()]


def module_tail(top: Path, entry: str) -> str | None:
    parts = entry.split("/")
    for depth in range(len(parts) - 1, 0, -1):
        if (top.joinpath(*parts[:depth]) / "build.gradle.kts").is_file():
            return "/".join(parts[depth:])
    return None


def ignored_paths(root: Path) -> list[str]:
    out = git(root, "--no-optional-locks", "status", "--porcelain", "-z", "--ignored=matching", "--untracked-files=normal")
    return [record[3:].rstrip("/") for record in out.split("\0") if record.startswith("!! ")]


def same_tail_paths(root: Path, tail: str | None, listed: set[str]) -> list[str]:
    if tail is None:
        return []
    return sorted(p for p in ignored_paths(root) if p.endswith("/" + tail) and p not in listed)


def main_worktree(top: Path) -> Path | None:
    first = git(top, "worktree", "list", "--porcelain").splitlines()[0]
    main = Path(first[len("worktree "):])
    return None if main.resolve() == top.resolve() else main


def sources(top: Path, main: Path | None, entry: str, listed: set[str]) -> tuple[Path, list[str]]:
    tail = module_tail(top, entry)
    here = same_tail_paths(top, tail, listed)
    if here or main is None:
        return top, here
    if os.path.lexists(main / entry):
        return main, [entry]
    return main, same_tail_paths(main, tail, listed)


def copy_into_place(src: Path, dst: Path) -> None:
    staging = dst.with_name(dst.name + ".worktree-sync")
    if src.is_dir():
        shutil.copytree(src, staging, symlinks=True, dirs_exist_ok=True)
    else:
        shutil.copy2(src, staging)
    os.replace(staging, dst)


def sync(top: Path, main: Path | None) -> None:
    names = entries(top)
    listed = set(names)
    missing = []
    for entry in names:
        dst = top / entry
        if os.path.lexists(dst):
            continue
        root, found = sources(top, main, entry, listed)
        if not found:
            if module_tail(top, entry) is not None:
                missing.append(entry)
            continue
        if len(found) > 1:
            choices = ", ".join(str(root / p) for p in found)
            print(f"worktree: {entry} is missing and more than one path could fill it: {choices}. Put the right one in place by hand.", file=sys.stderr)
            continue
        dst.parent.mkdir(parents=True, exist_ok=True)
        if root == top:
            os.replace(top / found[0], dst)
            print(f"worktree: moved {found[0]} to {entry}")
        else:
            copy_into_place(root / found[0], dst)
            print(f"worktree: copied {entry} from {root / found[0]}")
    if missing:
        print(f"worktree: missing {', '.join(missing)}. README.md says how to get each one.", file=sys.stderr)


def main() -> int:
    top = Path(git(Path.cwd(), "rev-parse", "--show-toplevel").strip())
    for name in git(top, "rev-parse", "--local-env-vars").split():
        os.environ.pop(name, None)
    sync(top, main_worktree(top))
    return 0


if __name__ == "__main__":
    sys.exit(main())
