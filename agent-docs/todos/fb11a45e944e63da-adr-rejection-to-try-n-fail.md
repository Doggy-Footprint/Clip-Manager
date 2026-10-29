---
commit: cb95b2ce5dd59e05663def57da79a37cb3f801ae
---

# Migrate ADR and rejection records to try-n-fail

## User Query
Harness 0.29.0 replaced the ADR and rejection record rules with the try-n-fail rule. Review the ADR and rejection records below and move what a later task still needs into `agent-docs/try-n-fail/`. How each record is handled depends on the repository's current state and the user's choices.

## State
Written by `harness.py update` (migration 0.29.0); no code or record was changed. Records to review (`stale/` entries are history):
- `agent-docs/adr/41ebb0749f7b1300-ui-values-in-resources.md`
- `agent-docs/adr/4c31127c8ad17a51-room-database.md`
- `agent-docs/adr/53e73c46f4984a4c-ffmpeg-native-player.md`
- `agent-docs/adr/87ecd598db2d116a-roborazzi-screenshot-test.md`
- `agent-docs/adr/9d4b2e71a0c83f56-three-layer-single-screen.md`
- `agent-docs/adr/c2cd0adce6a4bcea-multi-module.md`
- `agent-docs/adr/c3ff15cc5c14f11f-emulator-device-testing.md`
- `agent-docs/adr/e5d20995f1647023-hilt-di.md`
- `agent-docs/adr/fd4b110cca047a16-compile-time-extension-modules.md`
- `agent-docs/rejections/f5e171488f5c4bca-agent-screenshot-inspection-as-test.md`

## Failed Attempts
| attempt | failure evidence | cause |
| --- | --- | --- |
| none | none | none |

## Next Step
1. Read each record and check its claims against the current code.
2. Per record, propose one of these to the user, with the reason: convert the rejected alternatives or failed approaches a later task could try again into try-n-fail attempts (cause `user rejected: <reason>` or `verified`/`hypothesis`) with a Revisit Condition; otherwise recommend deleting it. A decision the code already shows needs no record.
3. Write and delete only what the user confirms, following the Try-n-Fail Rule in `AGENTS.md`. When no record is left, recommend deleting `agent-docs/adr/` and `agent-docs/rejections/` with their `index.md`, `stale.md`, and `stale/`. The harness does not manage these directories after this step; whatever the user keeps stays as it is.
4. Mark this handoff stale under the Index & Staleness Management rule.

## Open Questions
- Which records the user wants converted or deleted, and whether to delete the emptied directories.

## Spec
none — not a workflow-approach task.

## Execution Ledger
none
