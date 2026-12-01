#!/usr/bin/env bash
# $GIT_COMMON_DIR/hooks is not tracked, so a fresh clone starts without these hooks; the Gradle
# build calls this so no manual setup step can be skipped. Worktrees share the common dir and are
# therefore covered by a single install.
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"
hooks_dir="$(git rev-parse --git-common-dir)/hooks"
mkdir -p "$hooks_dir"

install_hook() {
  local name="$1" stub="$2"
  local target="$hooks_dir/$name"
  if [ -e "$target" ] && [ "$(cat "$target")" != "$stub" ]; then
    echo "install-git-hooks: $target exists and differs; leaving it alone" >&2
    return 0
  fi
  printf '%s\n' "$stub" > "$target"
  chmod +x "$target"
}

install_hook pre-commit '#!/usr/bin/env bash
set -euo pipefail
top="$(git rev-parse --show-toplevel)"
"$top/scripts/check-screenshot-config.sh"
exec python3 -I "$top/scripts/lint/clip_lint.py"'

# `git worktree add` runs post-checkout with an all-zero previous HEAD, whichever tool creates the
# worktree; gitignored build inputs (FFmpeg .so, keystore, .env) are copied in then.
install_hook post-checkout '#!/usr/bin/env bash
set -euo pipefail
if [ "${1:-}" = "0000000000000000000000000000000000000000" ]; then
  "$(git rev-parse --show-toplevel)/scripts/sync-worktree-files.sh" || echo "post-checkout: worktree file sync failed" >&2
fi'
