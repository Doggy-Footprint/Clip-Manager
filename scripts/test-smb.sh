#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PATH="$PATH:/usr/sbin"

fail() {
    echo "test-smb.sh: $*" >&2
    exit 1
}

command -v smbd >/dev/null || fail "smbd is missing. Install Samba, for example: sudo apt-get install samba"
command -v pdbedit >/dev/null || fail "pdbedit is missing, so this smbd is not Samba's. Install Samba, for example: sudo apt-get install samba"

WORK="$(mktemp -d)"
SERVERS=()

clean_up() {
    local server
    for server in "${SERVERS[@]:-}"; do
        [ -n "$server" ] && kill "$server" 2>/dev/null || true
    done
    wait 2>/dev/null || true
    rm -rf "$WORK"
}
trap clean_up EXIT

free_port() {
    python3 -I -c 'import socket; s = socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1])'
}

random_word() {
    python3 -I -c 'import secrets; print("t" + secrets.token_hex(8))'
}

OWNER="$(id -un)"
TEST_USER="$(random_word)"
TEST_PASSWORD="$(random_word)"
SHARE="$WORK/share"
mkdir -p "$SHARE/여름 휴가"
head -c 3000000 /dev/urandom > "$SHARE/여름 휴가/clip.bin"
echo "hello" > "$SHARE/note.txt"
printf '%s = %s\n' "$OWNER" "$TEST_USER" > "$WORK/users.map"

start_server() {
    local name="$1" encryption="$2"
    local home="$WORK/$name" port
    port="$(free_port)"
    mkdir -p "$home"/{private,lock,state,cache,pid,ncalrpc}
    cat > "$home/smb.conf" <<CONF
[global]
server role = standalone server
interfaces = 127.0.0.1/8
bind interfaces only = yes
smb ports = $port
disable netbios = yes
server signing = mandatory
server smb encrypt = $encryption
map to guest = never
passdb backend = tdbsam
username map = $WORK/users.map
private dir = $home/private
lock directory = $home/lock
state directory = $home/state
cache directory = $home/cache
pid directory = $home/pid
ncalrpc dir = $home/ncalrpc
log file = $home/smbd.log
load printers = no
printing = bsd
disable spoolss = yes

[photos]
path = $SHARE
read only = yes
CONF
    printf '%s\n%s\n' "$TEST_PASSWORD" "$TEST_PASSWORD" |
        pdbedit --configfile="$home/smb.conf" --create --password-from-stdin --user="$OWNER" >/dev/null ||
        fail "the $name server did not take the made-up account"
    smbd --foreground --configfile="$home/smb.conf" >"$home/console.log" 2>&1 &
    SERVERS+=("$!")
    wait_for_server "$name" "$port" "$!"
    echo "$name.port=$port" >> "$WORK/servers.properties"
}

wait_for_server() {
    local name="$1" port="$2" server="$3" attempt
    for attempt in $(seq 1 100); do
        kill -0 "$server" 2>/dev/null || break
        if (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null; then return; fi
        sleep 0.1
    done
    show_logs
    fail "the $name server did not start on port $port after $attempt tries"
}

show_logs() {
    tail -n 60 "$WORK"/*/console.log "$WORK"/*/smbd.log 2>/dev/null >&2 || true
}

{
    echo "user=$TEST_USER"
    echo "password=$TEST_PASSWORD"
    echo "files=$SHARE"
} > "$WORK/servers.properties"
start_server signed off
start_server sealed required

count_tests() {
    python3 -I - "$1" <<'PY'
import glob
import sys
import xml.etree.ElementTree as tree

suites = [tree.parse(path).getroot() for path in glob.glob(sys.argv[1] + "/TEST-*SambaTest.xml")]
skipped = sum(int(suite.get("skipped")) for suite in suites)
ran = sum(int(suite.get("tests")) for suite in suites) - skipped
print(f"Samba tests: {ran} ran, {skipped} skipped")
sys.exit(0 if ran else 1)
PY
}

cd "$REPO_ROOT"
RESULTS="feature/network/build/test-results/testDebugUnitTest"
rm -f "$RESULTS"/TEST-*SambaTest.xml
if ! ./gradlew :feature:network:testDebugUnitTest "-Pclip.samba=$WORK/servers.properties"; then
    show_logs
    fail "the SMB tests against Samba failed"
fi
count_tests "$RESULTS" || fail "no test ran against Samba"
