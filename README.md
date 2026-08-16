# BabyBabble

Parent-facing Android app: record or import a short session, get a playable board of a child’s vocalizations, processed on-device. Nothing in the core product leaves the phone.

App source is not in the repo yet.

## Map

| Path | In git? | What it is |
|---|---|---|
| This README | yes | Workspace map |
| `.gitignore` | yes | Ignores planning docs, `/local/` audio, env files |
| `docs/planning/` | **no** (local only) | Product and tech spec |
| `local/` | **no** | Optional PC test recordings (never commit) |

If `docs/planning/` is missing, this clone does not have the spec. Get that folder from the machine where planning was done, or ask the maintainer. Do not invent product or stack choices.

## If `docs/planning/` is present

Start at [`docs/planning/README.md`](docs/planning/README.md).

- **Live:** `DECISIONS.md` (Locked vs Open), `PRODUCT_BRIEF.md`, `TECHNICAL_APPROACH.md`
- **Not the spec:** the other files in that folder (archive / parking lot)

If a live file and an old file disagree, the live file wins. Do not reopen **Locked** items without an explicit change there.

## For agents

1. Read the planning README, then the three live files.
2. Ask labeled questions only for gaps that are not in those docs.
3. Next implementation work is **spike 1** in `TECHNICAL_APPROACH.md`: Android project shell (`com.drparnassus.babybabble`, Kotlin, Compose, Room, `:app` + `:processing`). No ML in that spike.

## Status

Private GitHub remote exists. Planning is intentionally not pushed.
