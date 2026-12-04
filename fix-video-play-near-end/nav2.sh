#!/usr/bin/env bash
set -uo pipefail
: "${ANDROID_SERIAL:?}"
A="$HOME/Library/Android/sdk/platform-tools/adb"
tap() { "$A" shell input tap $1; sleep "${2:-1.5}"; }
"$A" shell am force-stop com.doggy.clip_manager
"$A" shell monkey -p com.doggy.clip_manager -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 2.5
tap "101 165" 1.2
"$A" shell input swipe 600 1100 600 500 400; sleep 1
tap "600 900"
tap "600 600"
for _ in 1 2 3 4; do "$A" shell input swipe 600 1100 600 300 300; sleep 0.6; done; sleep 0.8
tap "600 690"
tap "600 600"
"$A" exec-out screencap -p > "$(dirname "$0")/out/nav2.png"
