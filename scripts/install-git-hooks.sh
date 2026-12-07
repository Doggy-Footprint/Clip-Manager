#!/usr/bin/env bash
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"
hooks_dir="$(git rev-parse --git-common-dir)/hooks"
mkdir -p "$hooks_dir"

is_one_of() {
  local text="$1" known
  shift
  for known in "$@"; do
    [ "$text" = "$known" ] && return 0
  done
  return 1
}

install_hook() {
  local name="$1" stub="$2"
  shift 2
  local target="$hooks_dir/$name"
  if [ -e "$target" ] && ! is_one_of "$(cat "$target")" "$stub" "$@"; then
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

new_worktree_only_post_checkout='#!/usr/bin/env bash
set -euo pipefail
if [ "${1:-}" = "0000000000000000000000000000000000000000" ]; then
  "$(git rev-parse --show-toplevel)/scripts/sync-worktree-files.sh" || echo "post-checkout: worktree file sync failed" >&2
fi'

install_hook post-checkout '#!/usr/bin/env bash
set -euo pipefail
[ "${3:-}" = 1 ] || exit 0
sync="$(git rev-parse --show-toplevel)/scripts/sync-worktree-files.sh"
[ -x "$sync" ] || exit 0
"$sync" || echo "post-checkout: worktree file sync failed" >&2' "$new_worktree_only_post_checkout"

install_hook post-merge '#!/usr/bin/env bash
set -euo pipefail
sync="$(git rev-parse --show-toplevel)/scripts/sync-worktree-files.sh"
[ -x "$sync" ] || exit 0
"$sync" || echo "post-merge: worktree file sync failed" >&2'
