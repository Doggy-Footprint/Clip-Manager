# Project Definition

All-in-one file exploring and managing app for android. Target files are videos, images, sounds, and with plugins. An user can assign tag-system for each files for convinient management. This app supports viewers for each type of files and editing features.

## Docs & Comments

Code and its tests are the source of truth. Docs hold only what code cannot show, such as the environment.

- Comments are banned in every file type. `scripts/lint/clip_lint.py` fails on any comment, and comments can never be baselined. Say it in names, types and tests, or in the commit message.
- Change a doc (`*.md`) only when the user asks for that change. When code work makes a doc wrong or incomplete, do not edit the doc. Open a GitHub issue that names the doc, the section and what changed, and leave it for the user.

## Codebase Isolation

Each `feature/<name>` module is one isolation unit. Two units never affect each other, so they can be built in parallel by different agents.

- A feature depends on `core/*` only, never on another feature. Features talk through contracts in `core/*` and register themselves through Hilt multibindings.
- `app` and `settings.gradle.kts` never name a feature. Adding a feature module must not edit either.
- `core` never depends on a feature. A `core` module that only one feature uses moves into that feature.
- Metadata keyed by a file fingerprint lives in `core/database`, so a rekey moves all of it in one transaction. State that only one feature reads stays in that feature.
- `scripts/lint/clip_lint.py` is the source of truth for these rules and the fail-pattern rules. Its `RULES` table holds the current list and the reason for each. It runs in the pre-commit hook and in CI. Per-module `lint-baseline.txt` counts may only go down. Fix the code. Never raise a baseline, suppress a warning or skip a test.
- When you add a rule here, add it to `clip_lint.py` with a test in the same change. A rule that only lives in this file will drift.

Parallel work:

- Give each agent one unit and its own worktree and branch. It edits only `feature/<its unit>/`.
- A change under `core/` can touch every unit. Land it alone first, then branch the feature work from it.
- If a feature needs something from another feature, move the contract down into `core` instead of importing across.

## Verifying Behavior on the AVD

Unit and Roborazzi tests do not cover playback, gestures, permissions or real file I/O. After a change that users can see, install the app on the AVD and check the flows it touches. README.md explains how to set up the AVD, the FFmpeg `.so` files and the storage permission.

- Run only one heavy job at a time: a Gradle build or the emulator.
- Build and install with `./gradlew :app:installDebug`. Push test files under `/sdcard/test/`. Generate them with `ffmpeg` (video, audio, images) and small scripts (pdf, zip, cbz), never with real user files.
- Drive the app from scripts so every run can be repeated: `adb shell uiautomator dump` to find nodes, `adb shell input tap|swipe|keyevent` to act, `adb exec-out screencap -p` to capture.
- Each flow passes when it shows the expected screen and `adb logcat -b crash` and the ANR traces stay empty.
- Seek latency and hardware decoding differ on the emulator's `c2.goldfish` decoders. The emulator also cannot route audio to Bluetooth or wired headphones. Confirm seek latency, hardware decoding, audio output switching and Bluetooth audio latency on a real device.

When you find a defect:

1. Write a repro script that fails the same way every time.
2. Run it on `master` to learn whether the defect is a regression or was already there. Report which.
3. Turn it into a failing unit or Roborazzi test where possible, then fix the root cause.
4. Rerun the repro and the flows you checked before. Attach before and after screenshots to the PR.

## Automation
This rules applies when user requests automated self QA & improvement iteration loop. You don't need to read unless your requests.
See `SELF-ITERATION-LOOP.md`.
