#!/usr/bin/env bash
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"

if [ $# -eq 0 ]; then
  echo "usage: $0 <gradle test task> [more tasks or gradle args]" >&2
  echo "example: $0 :feature:media-grid:testDebugUnitTest --tests '*MediaGridScreenScreenshotTest*'" >&2
  exit 2
fi

./gradlew "$@" -Proborazzi.test.record=true -Pclip.goldens.record=true

echo
echo "Goldens rewritten. Review them before committing:"
git status --porcelain -- '*src/test/screenshots/*'
