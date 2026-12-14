#!/usr/bin/env bash
set -uo pipefail
label=$1
apk=$2
E="$(cd "$(dirname "$0")" && pwd)"
OUT="$E/$label"
export ANDROID_SERIAL=emulator-5554
PKG=com.doggy.clip_manager
PW=clip1234
ui() { python3 -I "$E/ui.py" "$@"; }
mkdir -p "$OUT"
[ -z "${FLOWS:-}" ] && : > "$OUT/results.txt"
note() { echo "$*" | tee -a "$OUT/results.txt"; }

shot() {
  sleep 1
  adb exec-out screencap -p > "$OUT/$1.png"
  ui dump "$OUT/$1.xml" > "$OUT/$1.labels.txt"
}

check() {
  local name=$1; shift
  ui has "$@" | sed "s/^/$name /" | tee -a "$OUT/results.txt"
}

fresh_app() {
  adb shell am force-stop $PKG
  adb shell pm clear $PKG > /dev/null
  adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow
}

launch() {
  fresh_app
  adb shell am start -W -n $PKG/.MainActivity > /dev/null
  ui wait "내장 저장소" 60 > /dev/null
}

flow_begin() {
  adb logcat -b crash -c
  adb shell ls /data/anr > "$OUT/$1-anr-before.txt"
  note "== $1"
}

flow_end() {
  adb logcat -b crash -d > "$OUT/$1-crash.txt"
  adb shell ls /data/anr > "$OUT/$1-anr-after.txt"
  local crashes anrs
  crashes=$(grep -c . "$OUT/$1-crash.txt")
  anrs=$(comm -13 <(sort "$OUT/$1-anr-before.txt") <(sort "$OUT/$1-anr-after.txt") | tr '\n' ' ')
  note "$1 crash-lines=$crashes app-crash-lines=$(grep -c "$PKG" "$OUT/$1-crash.txt") new-anr=[${anrs}]"
}

nav_fail() { note "$1 NAVIGATION FAILED: $2"; shot "$1-nav-failed"; flow_end "$1"; }

open_zip() {
  ui scrolltap test > /dev/null || return 1
  ui wait archives > /dev/null || return 1
  ui scrolltap "$1" > /dev/null || return 1
}

in_zip() {
  local zip=$1 entry=$2
  ui wait "$entry" 30 > /dev/null || return 1
  ui has "$zip" test | grep -q ': absent' && return 1
  return 0
}

enter_password() {
  ui wait 암호 > /dev/null || return 1
  ui type $PW > /dev/null || return 1
  ui tap 확인 > /dev/null || return 1
}

flow1() {
  flow_begin f1
  launch
  open_zip locked_comic.zip || { nav_fail f1 "open locked_comic.zip"; return; }
  enter_password || { nav_fail f1 "password dialog"; return; }
  in_zip locked_comic.zip ch1 || { nav_fail f1 "inside locked_comic.zip"; return; }
  shot f1-locked-inside
  check f1 만화로\ 보기
  if grep -qx '만화로 보기' "$OUT/f1-locked-inside.labels.txt"; then
    ui tap 만화로\ 보기 > /dev/null
    sleep 3
    shot f1-comic-opened
    check f1 1/6 암호 2/6
    adb shell input tap 1200 300
    sleep 2
    shot f1-comic-next
    check f1-next 1/6 2/6
    adb shell input keyevent KEYCODE_BACK
    sleep 2
    shot f1-after-back
    check f1-back 1/6 2/6 ch1 locked_comic.zip
  fi
  flow_end f1
}

select_entry_and_read_bar() {
  local tag=$1 entry=$2
  ui tap 선택 > /dev/null || return 1
  ui tap "$entry" > /dev/null || return 1
  ui wait "선택 해제 (1)" > /dev/null || return 1
  shot "$tag-selected"
  check "$tag" 공유 복사 이동 삭제 ZIP 정보 더보기
  if grep -qx '더보기' "$OUT/$tag-selected.labels.txt"; then
    ui tap 더보기 > /dev/null
    shot "$tag-more-menu"
    check "$tag-more" 이동 삭제 ZIP 정보
    adb shell input keyevent KEYCODE_ESCAPE
  fi
}

flow2() {
  flow_begin f2
  launch
  open_zip locked_comic.zip || { nav_fail f2 "open locked_comic.zip"; return; }
  enter_password || { nav_fail f2 "password dialog"; return; }
  in_zip locked_comic.zip ch1 || { nav_fail f2 "inside locked_comic.zip"; return; }
  select_entry_and_read_bar f2 ch1 || { nav_fail f2 "select ch1"; return; }
  if grep -qx '이동' "$OUT/f2-selected.labels.txt"; then
    ui tap 이동 > /dev/null
    ui wait "읽기 전용 압축 파일이라 옮기거나 지울 수 없습니다" 5 > /dev/null
    sleep 0.5
    adb exec-out screencap -p > "$OUT/f2-move-tapped.png"
    ui dump "$OUT/f2-move-tapped.xml" > "$OUT/f2-move-tapped.labels.txt"
    check f2-move-tapped 붙여넣기 읽기\ 전용\ 압축\ 파일이라\ 옮기거나\ 지울\ 수\ 없습니다
  fi
  flow_end f2
}

flow3() {
  flow_begin f3
  launch
  open_zip plain_mixed.zip || { nav_fail f3 "open plain_mixed.zip"; return; }
  in_zip plain_mixed.zip note.txt || { nav_fail f3 "inside plain_mixed.zip"; return; }
  select_entry_and_read_bar f3-mixed note.txt || { nav_fail f3 "select note.txt"; return; }
  launch
  open_zip plain_comic.zip || { nav_fail f3 "open plain_comic.zip"; return; }
  in_zip plain_comic.zip ch1 || { nav_fail f3 "inside plain_comic.zip"; return; }
  shot f3-plain-comic-inside
  check f3-comic 만화로\ 보기
  if grep -qx '만화로 보기' "$OUT/f3-plain-comic-inside.labels.txt"; then
    ui tap 만화로\ 보기 > /dev/null
    sleep 3
    shot f3-plain-comic-opened
    check f3-comic-opened 1/6 암호
    adb shell input keyevent KEYCODE_BACK
  fi
  flow_end f3
}

media_id() {
  adb shell content query --uri content://media/external/file --projection _id:_data \
    --where "_data\ LIKE\ \'%/test/$1\'" | sed -n 's/.*_id=\([0-9]*\),.*/\1/p' | head -1
}

flow4_mediastore() {
  flow_begin f4m
  adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null
  local id
  id=$(media_id plain_mixed.zip)
  note "f4m uri=content://media/external/file/$id"
  fresh_app
  adb shell am start -W -a android.intent.action.VIEW -t application/zip \
    -d "content://media/external/file/$id" -n $PKG/.MainActivity > "$OUT/f4m-am-start.txt" 2>&1
  ui wait note.txt 30 > /dev/null || { nav_fail f4m "entries of the MediaStore zip"; return; }
  shot f4m-opened
  check f4m-breadcrumb test 내장\ 저장소
  flow_end f4m
}

SHELL_FILES=/data/user_de/0/com.android.shell/files/bugreports
RECEIVED_URI=content://com.android.shell/bugreports/received_mixed.zip

flow4() {
  flow_begin f4
  adb shell "mkdir -p $SHELL_FILES && cp /sdcard/test/plain_mixed.zip $SHELL_FILES/received_mixed.zip && chown -R shell:shell $SHELL_FILES && chmod 664 $SHELL_FILES/received_mixed.zip && restorecon -R $SHELL_FILES" > /dev/null 2>&1
  note "f4 uri=$RECEIVED_URI sent as uid 2000 with --grant-read-uri-permission"
  fresh_app
  adb shell su 2000 am start -W -a android.intent.action.VIEW -t application/zip --grant-read-uri-permission \
    -d "$RECEIVED_URI" -n $PKG/.MainActivity > "$OUT/f4-am-start.txt" 2>&1
  ui wait note.txt 30 > /dev/null || { nav_fail f4 "entries of the received zip"; return; }
  shot f4-received-opened
  check f4-breadcrumb received_mixed.zip test 내장\ 저장소
  select_entry_and_read_bar f4 note.txt || { nav_fail f4 "select note.txt"; return; }
  flow_end f4
}

flow5() {
  flow_begin f5
  adb shell settings put system font_scale 3.0
  sleep 2
  fresh_app
  adb shell su 2000 am start -W -a android.intent.action.VIEW -t application/zip --grant-read-uri-permission \
    -d "$RECEIVED_URI" -n $PKG/.MainActivity > "$OUT/f5-am-start.txt" 2>&1
  if ui wait note.txt 30 > /dev/null && select_entry_and_read_bar f5 note.txt; then
    adb shell settings put system font_scale 1.0
    flow_end f5
  else
    nav_fail f5 "received zip at font scale 3.0"
    adb shell settings put system font_scale 1.0
  fi
}

adb install -r "$apk" | tail -1 | tee -a "$OUT/results.txt"
adb shell dumpsys package $PKG | grep -m1 versionName | tee -a "$OUT/results.txt"
for f in ${FLOWS:-flow1 flow2 flow3 flow4_mediastore flow4 flow5}; do $f; done
