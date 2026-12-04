#!/usr/bin/env bash
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
H=/Users/hwansu/orca/workspaces/clip-manager/self-iter/.wt/viewer-explorer
FLOW=R32; source "$H/flows/lib.sh"
A="$HOME/Library/Android/sdk/platform-tools/adb"
OUT="${OUT:-/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/shots}"; mkdir -p "$OUT"
FIX=/private/tmp/claude-501/s/711121420236/scratchpad/browser-lane/fixtures
shot() { "$A" exec-out screencap -p > "$OUT/$1.png"; echo "$OUT/$1.png"; }
trap '"$A" shell rm -rf /sdcard/test/r32 >/dev/null 2>&1 || true' EXIT
mkdir -p "$FIX"
[ -s "$FIX/big.tar.gz" ] || python3 -I - "$FIX/big.tar.gz" <<'PY'
import io, sys, tarfile

class Zeros(io.RawIOBase):
    def __init__(self, size):
        self.left = size
    def readable(self):
        return True
    def readinto(self, buf):
        n = min(len(buf), self.left)
        buf[:n] = bytes(n)
        self.left -= n
        return n

size = 20 * 1024 * 1024 * 1024
with tarfile.open(sys.argv[1], "w:gz", compresslevel=1, format=tarfile.GNU_FORMAT) as tar:
    info = tarfile.TarInfo("zeros.bin")
    info.size = size
    tar.addfile(info, io.BufferedReader(Zeros(size), 1 << 20))
    note = b"inside"
    info = tarfile.TarInfo("inside-the-archive.txt")
    info.size = len(note)
    tar.addfile(info, io.BytesIO(note))
PY
ls -la "$FIX/big.tar.gz"
"$A" shell 'rm -rf /sdcard/test/r32; mkdir -p /sdcard/test/r32/Music; echo m > /sdcard/test/r32/Music/song-note.txt'
"$A" push "$FIX/big.tar.gz" /sdcard/test/r32/big.tar.gz >/dev/null
bad=0
check() { if [ "$($U has "$2")" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1"; bad=1; fi; }
$U clearlogs
$U goto test/r32
start=$(date +%s)
$U tap =big.tar.gz; sleep 1.2
shot "R32-$TAG-1-opening"
check "says the archive is opening" "big.tar.gz 여는 중" yes
check "offers to cancel the opening" "=열기 취소" yes
$U tap =Music || echo "Music not on screen"; sleep 1
shot "R32-$TAG-2-moved-to-music"
until [ "$($U has =inside-the-archive.txt)" = yes ] || [ $(( $(date +%s) - start )) -ge 90 ]; do sleep 1; done
echo "waited $(( $(date +%s) - start ))s after tapping the archive"
shot "R32-$TAG-3-after-the-listing-would-finish"
check "still in Music" "=song-note.txt" yes
check "not pulled into the archive" "=inside-the-archive.txt" no
$U goto test/r32
start=$(date +%s)
$U tap =big.tar.gz; sleep 1.2
if $U wait =열기\ 취소 5 >/dev/null 2>&1; then $U tap =열기\ 취소; else echo "no cancel action to tap"; fi
sleep 1
shot "R32-$TAG-4-cancelled"
until [ "$($U has =inside-the-archive.txt)" = yes ] || [ $(( $(date +%s) - start )) -ge 90 ]; do sleep 1; done
echo "waited $(( $(date +%s) - start ))s after tapping the archive again"
shot "R32-$TAG-5-after-cancel-settled"
check "cancel keeps the folder" "=Music" yes
check "cancel keeps out of the archive" "=inside-the-archive.txt" no
[ "$bad" = 0 ] || fail "archive opening ignored the user"
pass
