#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/files"
rm -rf src && mkdir -p src/comic/ch1 src/comic/ch2 src/mixed
n=0
for ch in ch1 ch2; do
  for p in 1 2 3; do
    n=$((n+1))
    ffmpeg -loglevel error -y -f lavfi -i "testsrc=size=600x900:rate=1:duration=8" -vf "select=eq(n\,$n)" -frames:v 1 -q:v 3 "src/comic/$ch/page$(printf %02d $p).jpg"
  done
done
cp src/comic/ch1/page01.jpg src/mixed/photo.jpg
printf 'plain text entry for the selection bar check\n' > src/mixed/note.txt
rm -f locked_comic.zip plain_comic.zip plain_mixed.zip
(cd src/comic && 7zz a -bso0 -tzip -pclip1234 -mem=AES256 ../../locked_comic.zip ch1 ch2)
(cd src/comic && zip -qr ../../plain_comic.zip ch1 ch2)
(cd src/mixed && zip -q ../../plain_mixed.zip note.txt photo.jpg)
7zz l -slt locked_comic.zip | grep -E '^(Path|Encrypted|Method) ' | paste - - - 
unzip -l plain_comic.zip; unzip -l plain_mixed.zip
