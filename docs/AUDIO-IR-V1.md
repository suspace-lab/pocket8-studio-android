# Pixtridge Audio IR v1

`audio/sfx.json` and `audio/music.json` are the editable source of truth for
audio resources. Their public JSON Schemas are:

- `schemas/audio/pixtridge-sfx-v1.schema.json`
- `schemas/audio/pixtridge-music-v1.schema.json`

Both formats use stable numeric resource IDs, explicit target capabilities, and
semantic values. Platform cartridge bytes are produced only by the selected
target compiler. Projects remain bound to their declared runtime target, while
the editable authoring model and editor workflow are shared across targets.

SFX lanes use semantic amplitude (zero is silent), enabled stereo channels,
and named units. TIC-80's inverted volume/stereo bits are an encoder detail.
The authoritative authoring workflow is PICO-8-shaped: an SFX is a sequence of
pitch/waveform/volume/effect steps, and a music frame selects up to four SFX.
TIC-80 patterns, rows, macro lanes, and track packing are lowering products or
preserved import metadata; they are not a second editor model.

Unknown future or platform-specific data belongs in namespaced `extensions`
objects. Unknown cartridge chunks and sections remain in the platform carrier
and are retained across import/edit/export.

## Target profiles

| Profile | SFX | Music |
| --- | --- | --- |
| `pico8-compatible` | 64 sounds, 32 ticks, absolute note/waveform/volume/effect lanes, one playback loop | one sequence, 64 frames, four SFX sources, explicit loop-start/loop-end/stop flow |
| `tic80` | up to 8 banks, 64 sounds per bank, 30 editable steps, 16 shared waveforms | up to 8 banks, 8 sequences, 16 editable frames and four SFX sources; the compiler lowers these to native patterns/tracks |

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

Both targets use the same PICO-8-shaped SFX and music workflow. Capabilities
change counts, ranges, banks, tick length, frame length, palettes, and other
limits without changing the editor model. TIC-80 lowering is strict: an
unrepresentable pitch span, effect, loop, pattern capacity, or flow operation
produces a compile diagnostic instead of a silent approximation.

Imported native TIC-80 tracker data remains in the lossless carrier. The editor
projects it into the shared authoring model and reports complex patterns as a
projection. If a channel still selects the projected SFX, its original pattern
reference and every tracker row remain untouched. Changing the channel reuses a
compatible simple pattern or allocates a blank/generated pattern; it never
rewrites an imported complex pattern.

Imported `reverseChord`, `pitchScale`, and independent TIC-80 lane loops also
remain native baselines. Ordinary pitch, waveform, volume, and fine-pitch edits
patch only the fields they require. Choosing a shared Playback Loop is an
explicit destructive override of the independent lane loops and requires user
confirmation in the TIC-80 editor.
