from __future__ import annotations

import os
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
HOOK_SCRIPTS = ("scripts/install-git-hooks.sh", "scripts/sync-worktree-files.sh", "scripts/worktree/sync_worktree_files.py")
NEW_WORKTREE_ONLY_POST_CHECKOUT = """#!/usr/bin/env bash
set -euo pipefail
if [ "${1:-}" = "0000000000000000000000000000000000000000" ]; then
  "$(git rev-parse --show-toplevel)/scripts/sync-worktree-files.sh" || echo "post-checkout: worktree file sync failed" >&2
fi
"""
ENGINE_INCLUDE = "core/engine/src/main/jniLibs/\ncore/engine/src/main/cpp/include/\n.env\n"
PLAYER_INCLUDE = "feature/player/src/main/jniLibs/\nfeature/player/src/main/cpp/include/\n.env\n"
ENV = {
    **{k: v for k, v in os.environ.items() if not k.startswith("GIT_")},
    "GIT_CONFIG_GLOBAL": os.devnull,
    "GIT_CONFIG_NOSYSTEM": "1",
    "GIT_AUTHOR_NAME": "test",
    "GIT_AUTHOR_EMAIL": "test@example.com",
    "GIT_COMMITTER_NAME": "test",
    "GIT_COMMITTER_EMAIL": "test@example.com",
}


def payload(module: str) -> dict[str, str]:
    return {
        f"{module}/src/main/jniLibs/arm64-v8a/libavcodec.so": "ffmpeg codec library",
        f"{module}/src/main/cpp/include/libavcodec/avcodec.h": "ffmpeg codec header",
    }


class Checkout:
    def __init__(self, root: Path):
        self.root = root

    def run(self, *cmd: str) -> str:
        r = subprocess.run(cmd, cwd=self.root, env=ENV, capture_output=True, text=True)
        if r.returncode:
            raise AssertionError(f"{' '.join(cmd)} exited {r.returncode}\n{r.stdout}{r.stderr}")
        return r.stdout + r.stderr

    def git(self, *args: str) -> str:
        return self.run("git", *args)

    def write(self, files: dict[str, str]) -> None:
        for rel, body in files.items():
            path = self.root / rel
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(body, encoding="utf-8")

    def commit(self, message: str) -> None:
        self.git("add", "-A")
        self.git("commit", "-q", "--no-verify", "-m", message)

    def sync(self) -> str:
        return self.run("scripts/sync-worktree-files.sh")

    def files(self) -> dict[str, str]:
        out = {}
        for dirpath, dirnames, filenames in os.walk(self.root):
            here = Path(dirpath)
            if here == self.root:
                dirnames[:] = [d for d in dirnames if d != ".git"]
                filenames = [f for f in filenames if f != ".git"]
            for name in filenames:
                out[(here / name).relative_to(self.root).as_posix()] = (here / name).read_text(encoding="utf-8")
        return out

    def payload(self) -> dict[str, str]:
        return {rel: body for rel, body in self.files().items() if "/src/main/" in rel}


class SyncWorktreeFilesTest(unittest.TestCase):
    def setUp(self) -> None:
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.base = Path(tmp.name).resolve()
        self.main = Checkout(self.base / "main")
        self.main.root.mkdir()
        self.main.git("init", "-q", "-b", "master")
        for rel in (*HOOK_SCRIPTS, ".gitignore"):
            (self.main.root / rel).parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(REPO / rel, self.main.root / rel)
        self.main.write({"build.gradle.kts": "", "core/engine/build.gradle.kts": "", ".worktreeinclude": ENGINE_INCLUDE})
        self.main.commit("engine module with native payload")
        self.main.git("checkout", "-q", "-b", "move")
        self.main.write({"feature/player/build.gradle.kts": "", ".worktreeinclude": PLAYER_INCLUDE})
        self.main.commit("copy the engine into the player feature")
        self.main.git("checkout", "-q", "-b", "drop")
        (self.main.root / "core/engine/build.gradle.kts").unlink()
        self.main.commit("delete the engine module")
        self.main.git("checkout", "-q", "master")
        self.main.write({**payload("core/engine"), ".env": "KEY=1"})

    def install_hooks(self) -> None:
        self.main.run("scripts/install-git-hooks.sh")

    def add_worktree(self, name: str, commit: str) -> tuple[Checkout, str]:
        out = self.main.git("worktree", "add", "-q", "-b", name, str(self.base / name), commit)
        return Checkout(self.base / name), out

    def test_new_worktree_gets_payload_copied_from_main(self) -> None:
        self.install_hooks()
        before = self.main.files()
        wt, _ = self.add_worktree("topic", "master")
        self.assertEqual(wt.payload(), payload("core/engine"))
        self.assertEqual(wt.files()[".env"], "KEY=1")
        self.assertEqual(self.main.files(), before)

    def test_new_worktree_on_moved_branch_copies_from_mains_old_path_and_leaves_main_alone(self) -> None:
        self.install_hooks()
        before = self.main.files()
        wt, _ = self.add_worktree("topic", "move")
        self.assertEqual(wt.payload(), payload("feature/player"))
        self.assertEqual(self.main.files(), before)

    def test_branch_checkout_moves_payload_to_where_the_include_list_says(self) -> None:
        self.install_hooks()
        self.main.git("checkout", "-q", "move")
        self.assertEqual(self.main.payload(), payload("feature/player"))
        self.main.git("checkout", "-q", "master")
        self.assertEqual(self.main.payload(), payload("core/engine"))

    def test_checkout_moves_payload_out_of_a_deleted_module(self) -> None:
        self.install_hooks()
        self.main.git("checkout", "-q", "drop")
        self.assertEqual(self.main.payload(), payload("feature/player"))

    def test_merge_moves_payload_to_where_the_include_list_says(self) -> None:
        self.install_hooks()
        self.main.git("merge", "-q", "--ff-only", "move")
        self.assertEqual(self.main.payload(), payload("feature/player"))

    def test_copy_cut_off_midway_is_finished_by_the_next_run(self) -> None:
        wt, _ = self.add_worktree("topic", "master")
        wt.write({"core/engine/src/main/jniLibs.worktree-sync/arm64-v8a/libavcodec.so": "ffmpeg"})
        wt.sync()
        self.assertEqual(wt.payload(), payload("core/engine"))

    def test_two_candidate_paths_leave_the_entry_missing_and_name_both(self) -> None:
        self.main.write(payload("core/other"))
        self.main.git("checkout", "-q", "move")
        out = self.main.sync()
        self.assertEqual(self.main.payload(), {**payload("core/engine"), **payload("core/other")})
        for module in ("core/engine", "core/other"):
            self.assertIn(f"{module}/src/main/jniLibs", out)
            self.assertIn(f"{module}/src/main/cpp/include", out)

    def test_payload_listed_for_another_entry_is_never_taken(self) -> None:
        self.main.write({
            "feature/player/build.gradle.kts": "",
            ".worktreeinclude": "core/engine/src/main/jniLibs/\nfeature/player/src/main/jniLibs/\n",
        })
        out = self.main.sync()
        self.assertEqual(self.main.payload(), payload("core/engine"))
        self.assertIn("missing feature/player/src/main/jniLibs", out)

    def test_module_entry_found_nowhere_is_reported_with_the_readme(self) -> None:
        shutil.rmtree(self.main.root / "core/engine/src/main/jniLibs")
        self.install_hooks()
        _, out = self.add_worktree("topic", "master")
        self.assertIn("missing core/engine/src/main/jniLibs", out)
        self.assertIn("README.md", out)

    def test_root_entry_found_nowhere_stays_quiet(self) -> None:
        (self.main.root / ".env").unlink()
        self.install_hooks()
        wt, out = self.add_worktree("topic", "master")
        self.assertEqual(wt.payload(), payload("core/engine"))
        self.assertNotIn(".env", out)

    def test_second_run_changes_nothing(self) -> None:
        self.install_hooks()
        self.main.git("checkout", "-q", "move")
        wt, _ = self.add_worktree("topic", "master")
        self.assertEqual(wt.payload(), payload("core/engine"))
        for checkout in (self.main, wt):
            before = checkout.files()
            self.assertEqual(checkout.sync(), "")
            self.assertEqual(checkout.files(), before)

    def test_installer_replaces_its_new_worktree_only_hook_and_keeps_user_hooks(self) -> None:
        hooks = self.main.root / ".git" / "hooks"
        user_hook = "#!/bin/sh\necho mine\n"
        self.main.write({".git/hooks/post-checkout": NEW_WORKTREE_ONLY_POST_CHECKOUT, ".git/hooks/post-merge": user_hook})
        (hooks / "post-checkout").chmod(0o755)
        (hooks / "post-merge").chmod(0o755)
        self.install_hooks()
        self.assertEqual((hooks / "post-merge").read_text(encoding="utf-8"), user_hook)
        self.main.git("checkout", "-q", "move")
        self.assertEqual(self.main.payload(), payload("feature/player"))


if __name__ == "__main__":
    unittest.main()
