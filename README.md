# BabyBabble

Parent-facing Android app: record or import a short session, get a playable board of a child’s vocalizations, processed on-device. Nothing in the core product leaves the phone.

Android app source is in `:app` and `:processing`.

## Map

| Path | In git? | What it is |
|---|---|---|
| This README | yes | Workspace map |
| `.gitignore` | yes | Ignores planning docs, `/local/` audio, env files, Android build output |
| `app/` | yes | Android UI module (`com.drparnassus.babybabble`) |
| `processing/` | yes | JVM analysis module (no Android UI) |
| `docs/planning/` | **no** (local only) | Product and tech spec |
| `local/` | **no** | Optional PC test recordings (never commit) |

If `docs/planning/` is missing, this clone does not have the spec. Get that folder from the machine where planning was done, or ask the maintainer. Do not invent product or stack choices.

## If `docs/planning/` is present

Start at [`docs/planning/README.md`](docs/planning/README.md).

- **Live:** `DECISIONS.md` (Locked vs Open), `PRODUCT_BRIEF.md`, `TECHNICAL_APPROACH.md`
- **Not the spec:** the other files in that folder (archive / parking lot)

If a live file and an old file disagree, the live file wins. Do not reopen **Locked** items without an explicit change there.

## For agents

1. Read [`docs/planning/README.md`](docs/planning/README.md) (includes the doc protocol), then the three live files.
2. Ask **labeled** questions (`**A.**` …) only for gaps that are not in those docs. Do not fill gaps by guessing.
3. Keep the doc system current as you work (see protocol below). Do not create new markdown files unless the user asks.
4. Spikes 4–5 are in the tree. Next: more **listen** on short household takes (not the 6-minute video). YAMNet is not enough for Accept. Heavy encoders wait.

### Doc protocol (also in `docs/planning/README.md`)

- **Locked** lives only in `DECISIONS.md`. Changing a lock means editing that list, then the matching live spec. Detail stays in `PRODUCT_BRIEF.md` (product/UX) or `TECHNICAL_APPROACH.md` (stack/pipeline/spikes). Keep `DECISIONS.md` short.
- After a spike or implementation that **answers an unknown**, move it to Locked (or record the result in the technical approach) and drop it from Open / Unknowns.
- This **README** (git): update the map, status, or “next work” line when those change. Do not paste the full spec here.
- **Never** commit `docs/planning/` or `local/` (child audio). Never `git add -f` those paths.
- Archive/parking-lot files: do not update as if they were the spec. Optional: add an idea to `IDEAS.md` only if the user wants it parked.

## Status

Private GitHub remote exists. Planning is intentionally not pushed.

**Spike 2 ingest is verified** for video import (Pixel 7 emulator API 36 and Galaxy A15) and in-app record (A15). Same ~6-minute video: decode 59539 ms (emulator) vs 88733 ms (A15). A15 record: decode 4 ms (already PCM). Audio-file import not reported.

**Spike 3 cut and play is listen-tested** on Galaxy A15 in-app record (developer voice). Energy/pause cuts → source-rate WAVs in `Documents/BabyBabble` via MediaStore → debug playlist. PoC accepted; segmenter fine-tuning not locked. Child / household / import listen tests not reported. No filter. No ML.

**Spike 4 session board is in the tree.** Ungrouped pads, Accept, Edit (rename/delete/restore drops). Session list is the front door; Accept does not pin a home board. Starred board + Star-pads mode. Default Material 3; visual design still open.

**Spike 5 first-pass filter is in the tree.** YAMNet TFLite in the APK; board shows kept pads; Debug cuts still plays drops. First household listen (long video): speech drops were mostly adult talk, with a few real baby false drops; the board still had junk (door, pans, some Speech-named keeps). Gate not locked. Not the final child-vs-junk method.

Next: more listen on **short household takes**. Accept is still embarrassing. If that holds, a tiny owned classifier is the next filter try — not voc2vec.
