# Pixtridge Audio IR v1

`audio/sfx.json` and `audio/music.json` are the editable source of truth for
audio resources. Their public JSON Schemas are:

- `schemas/audio/pixtridge-sfx-v1.schema.json`
- `schemas/audio/pixtridge-music-v1.schema.json`

Both formats use stable numeric resource IDs, explicit target profiles, and
semantic values. Platform cartridge bytes are produced only by the selected
target compiler. A project remains bound to its declared target; the common
schema does not imply automatic PICO-8/TIC-80 conversion.

SFX lanes use semantic amplitude (zero is silent), enabled stereo channels,
and named units. TIC-80's inverted volume/stereo bits are an encoder detail.
Music channel sources are tagged as either `sfx` or `pattern`, allowing the
PICO-8 frame model and TIC-80 tracker model to coexist without flattening
either one.

Unknown future or platform-specific data belongs in namespaced `extensions`
objects. Unknown cartridge chunks and sections remain in the platform carrier
and are retained across import/edit/export.

## Target profiles

| Profile | SFX | Music |
| --- | --- | --- |
| `pico8-compatible` | 64 sounds, 32 ticks, absolute note/waveform/volume/effect lanes, one playback loop | one sequence, 64 frames, four SFX sources, explicit loop-start/loop-end/stop flow |
| `tic80` | up to 8 banks, 64 sounds per bank, 30 ticks, 16 shared waveforms, base note, stereo, reverse chord, pitch scale, four independently looped lanes | up to 8 banks, 8 sequences, 16 frames, 60 patterns, 64 rows, four pattern sources and all native tracker commands |

Every rate is stored as an exact `numerator`/`denominator` pair in
`steps-per-second`. Adapters reject rates that their target cannot encode;
they never round them silently.

Optional SFX fields such as `baseNote`, `stereo`, `reverseChord`,
`pitchScale`, `playbackLoop`, and lane `loop` remain optional in the public
IR. A target profile may require a subset of them during validation.

## Import and compile boundary

`AudioTargetAdapter` is the only platform audio boundary:

- `createDefault()` builds a complete target-native IR.
- `importAudio(carrier)` decodes PICO-8 sections or all TIC-80 audio banks.
- `validate(audio)` returns path-aware diagnostics for shape, range,
  reference, loop, command, and exact-rate failures.
- `compileIntoCarrier(carrier, audio)` deterministically replaces known audio
  resources while preserving unrelated carrier data.
- `previewProfile()` describes the target Web Audio scheduler.

`Project.audio` is therefore authoritative. `Project.source` is retained only
as a carrier for code, graphics, unknown sections/chunks, and platform data.
Both target compilers require `Project.audio`; they do not read legacy
hex/Base64 audio as an alternate source.

TIC-80 encoding follows upstream v1.1.2837
(`be42d6f146cfa520b9b1050feba10cc8c14fb3bd`). The adapter translates
TIC-80's attenuation values into increasing semantic amplitude and its mute
bits into enabled left/right channel booleans.

## Project format and migration

New and imported projects use `project.json` format version 3. Version 2
introduced Audio IR; version 3 makes typed Visual IR authoritative as well.
Opening a version-1 or version-2 split project performs a transactional
migration:

1. Decode the old PICO-8 section JSON or TIC-80 Base64 chunks into Audio IR.
2. Write and validate a staged version-3 project.
3. Compile and re-import it, then compare semantic audio.
4. Atomically swap the staged directory into place.
5. Retain the original under
   `legacy-backups/<project>-directory-v<old-version>`.

Any failure restores or leaves the original version-1 directory untouched.
Abandoned staging directories are recovered safely, and reopening an already
migrated project is idempotent.

## Editor contract

The Editor Bridge transfers the same SFX and Music objects that are stored on
disk. Java parses and validates the complete documents before saving. The
editor keeps immutable whole-audio snapshots for Undo/Redo and its 700 ms
autosave.

PICO-8 keeps its existing frame workflow. TIC-80 exposes native 30-tick SFX,
waveform editing, lane loops, stereo/reverse/pitch-scale controls, and the full
track/frame/pattern/row tracker. Preview scheduling is profile-specific and is
an editing aid; compiled playback in the target runtime remains the
compatibility authority.
