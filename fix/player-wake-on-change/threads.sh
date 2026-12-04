#!/usr/bin/env bash
set -uo pipefail
A="$HOME/Library/Android/sdk/platform-tools/adb"
PKG=com.doggy.clip_manager
SECS="${1:-30}"
HERE="$(cd "$(dirname "$0")" && pwd)"
snap() {
  "$A" shell run-as $PKG sh -c "'for t in /proc/$1/task/*; do echo \"\${t##*/}|\$(cat \$t/comm)|\$(cat \$t/stat)|\$(grep ^voluntary_ctxt \$t/status)\"; done'" 2>/dev/null
}
pid="$("$A" shell pidof $PKG | tr -d '\r')"
[ -n "$pid" ] || { echo "no pid"; exit 1; }
snap "$pid" > "$HERE/.before"
sleep "$SECS"
snap "$pid" > "$HERE/.after"
python3 -I "$HERE/threads.py" "$SECS" "$HERE/.before" "$HERE/.after"
