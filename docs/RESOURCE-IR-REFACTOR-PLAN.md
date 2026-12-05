# Pixtridge Resource IR review and refactor plan

## Implementation status

Implemented on 2026-07-26. Project format version 3 now stores typed Audio IR
and Visual IR as the editable source of truth. PICO-8 sections and TIC-80
chunks are confined to target adapters and the migration-only carrier path.
The editor bridge transfers schema-shaped `audio` and `visual` resources,
TIC-80 exposes all visual banks/sheets/palettes plus native SFX/tracker
editing, and code compilation provides deterministic file boundaries and
runtime source mapping.

The review below is retained as the design record and describes the
pre-refactor baseline where it says “current implementation.”

## 1. Review conclusion

Audio IR v1 established the correct boundary for project resources:

```text
semantic project data
    -> target validation
    -> target compiler
    -> PICO-8 section / TIC-80 chunk
```

The remaining resource pipeline does not consistently follow that boundary.
Code is already stored as ordinary source files, but visual resources are still
stored and edited as platform encodings.

The required refactors are:

| Resource | Current project truth | Decision | Priority |
| --- | --- | --- | --- |
| Sprites / Tiles | PICO-8 hex rows or TIC-80 Base64 chunks plus a bank-0 alias | Replace with public Visual IR | P0 |
| Map | PICO-8 hex rows or TIC-80 Base64 chunks plus a bank-0 alias | Replace with public Tilemap IR | P0 |
| Sprite Flags | PICO-8 hex rows or TIC-80 Base64 chunks | Move into Visual IR | P0 |
| Palette | Fixed UI colors or TIC-80 palette chunks | Add public Palette IR and native editor semantics | P0 |
| PICO-8 Label | PICO-8 section characters inside sprite metadata | Replace with Indexed Artwork IR | P1 |
| Code | Plain `.lua` files | Keep files; add target code adapter, validation and source maps | P1 |
| Project cover | Standard `cover.png` | Keep PNG; it is app metadata, not cartridge truth | No format rewrite |
| Platform carrier | PICO-8 header/extra sections or full TIC cartridge | Keep only as lossless round-trip carrier | Boundary cleanup |

The visual documents must be loaded as one typed `VisualResources` aggregate.
They cannot be treated as unrelated editor payloads because PICO-8 map rows
32–63 and the lower half of graphics memory are the same bytes.

## 2. Evidence from the current implementation

### 2.1 Platform encodings are still exposed to the editor

- `P8ProjectCodec.resourcesJson()` exposes `gfx`, `gff`, `map`, and `label` as
  arrays of cartridge text lines.
- `Tic80EditorResources.toJson()` exposes known chunks as Base64 and creates
  additional `gfx`, `map`, `gff`, and `paletteColors` aliases for bank 0.
- `cart-core.js` parses and writes PICO-8 hex rows directly from editor state.
- `ProjectStore.saveStructured()` accepts a generic `JSONObject`. Audio is
  fully parsed and validated, while the other resources are not.

This makes the editor responsible for target packing, creates two possible
truths for each TIC-80 bank-0 resource, and prevents strict schema validation.

### 2.2 The PICO-8 shared map/GFX mapping is currently unsafe

`app.js` treats one 128-byte map row as one 128-nibble graphics row:

```text
map row 32 -> gfx row 64
map row 33 -> gfx row 65
...
```

The real memory relationship is:

```text
one map row = 128 bytes
one PICO-8 text gfx row = 64 bytes = 128 nibbles
one shared map row = two gfx rows
```

The current reader consequently returns zero for the second half of each
shared map row, and the writer can place a 256-character value into a
128-character graphics row. It also interprets packed pixel nibble order as an
ordinary hexadecimal byte. The existing tests cover map bank 0 persistence but
do not characterize all 32 shared rows or the bidirectional sprite view.

This must be corrected by the PICO-8 Visual Adapter, not by adding more
target-specific branches to the map editor.

### 2.3 TIC-80 capabilities and editable data disagree

The target advertises 512 sprites, 8 banks, 512 flags, a 240×136 map, and a
16-color palette. The current UI and aliases expose:

- only the 256 tiles in `CHUNK_TILES`, bank 0;
- none of the 256 foreground sprites in `CHUNK_SPRITES`;
- only flags 0–255 because sprite selection is clamped to 255;
- only map bank 0;
- only the first 16-color vbank palette as read-only color choices;
- no editing for the second vbank palette;
- no visual editing for cartridge banks 1–7.

The original chunks remain in Base64, so most data round-trips, but it is not
represented as editable project semantics.

### 2.4 Known chunk metadata is not modeled

`Tic80EditorResources.apply()` recreates replacement chunks with `temp = 0`.
Exact-size, suffix, reserved-data, and duplicate-chunk behavior is not
validated by a visual adapter. Unknown chunks are preserved, but known visual
chunks do not yet have the same explicit preservation rules as Audio IR.

### 2.5 Visual history can cross projects and resources

Audio history is cleared when a project changes. Sprite, map, and label history
arrays are initialized once and are not cleared in `setProject()`. Their undo
entries contain the whole generic resource object. A sprite undo can therefore
restore map state, and a prior project's snapshot can survive a project switch.

PICO-8 shared memory makes this more than a UI issue: sprite and map mutations
must be one visual transaction with one consistent undo boundary.

### 2.6 Code storage is sound, but compilation is not target-owned

Keeping `src/*.lua` as plain files is preferable to creating a code JSON IR.
However, `ProjectStore.luaFromFiles()` inserts PICO-8 `-->8` separators for
both targets. They happen to be valid Lua comments in TIC-80, but compilation,
limits, source mapping, and runtime diagnostic mapping belong in a target code
adapter. TIC runtime errors currently do not reliably identify the original
source tab.

### 2.7 Capabilities are not structured enough

`TargetCapabilities` has flat counts and `toJson()` infers the target from the
cartridge extension. The editor still hardcodes sheet dimensions, sprite
limits, palette behavior, and bank assumptions. Audio has a structured
profile; visual and code resources need equivalent structured capabilities.

## 3. Locked design decisions

### 3.1 Project target remains fixed; authoring semantics are shared

A project keeps a fixed runtime target, but target profiles may only constrain
capabilities such as counts, dimensions, ranges, banks, and encodable effects.
They must not select a different editor or authoring model. Each compiler lowers
the shared authoring resources to its own cartridge representation and rejects
unrepresentable values explicitly.

### 3.2 Platform packing is forbidden in source documents

PICO-8 section strings, nibble packing, TIC-80 chunk headers, packed 4-bpp
pixels, and whole-chunk Base64 are importer/compiler concerns.

Binary values in the public IR use an explicitly documented neutral encoding:

```json
{
  "encoding": "base64-u8-rows",
  "width": 128,
  "height": 128,
  "rows": ["<128 unpacked palette indexes>", "..."]
}
```

Base64 here is only JSON transport. Every decoded byte is one semantic value;
it is not a PICO-8 memory image or TIC-80 chunk. Row-level strings keep the
document compact and make edits and diffs local.

### 3.3 Visual resources are one aggregate

```text
VisualResources
├── PaletteDocument
├── SpriteDocument
├── TilemapDocument
└── ArtworkDocument
```

The files remain independently writable, but Java validates them together so
cross-resource references and PICO-8 shared-memory projections cannot diverge.

### 3.4 Unknown fields remain forbidden

All schemas use `additionalProperties: false`. `extensions` is the only open
field and requires namespaced keys. Platform reserved data belongs in a
platform namespace such as `extensions["tic80.chunk"]`.

### 3.5 The carrier remains

- `platform/pico8.json` retains header, section order, unknown/duplicate
  sections, and future platform metadata.
- `platform/tic80.json` retains the original cartridge and unknown/future
  chunks.

Compilers replace every known resource owned by IR. They never read a known
visual or audio resource from the carrier as an alternative source of truth.

## 4. Public Visual IR v1

Use stable URNs:

```text
urn:pixtridge:visual:palettes:1
urn:pixtridge:visual:sprites:1
urn:pixtridge:visual:tilemaps:1
urn:pixtridge:visual:artwork:1
```

Suggested project paths:

```text
graphics/palettes.json
graphics/sprites.json
maps/maps.json
artwork/artwork.json
```

Every document contains:

```json
{
  "$schema": "urn:pixtridge:visual:...",
  "format": "pixtridge....",
  "version": 1,
  "profile": {"id": "pico8-compatible", "version": 1},
  "extensions": {}
}
```

### 4.1 PaletteDocument

Each palette contains:

- stable `bank` and `id`;
- a semantic role such as `display`, `sprite`, or `label`;
- an ordered array of `#rrggbb` colors;
- optional `transparentIndexes`;
- namespaced extensions.

Profiles:

- PICO-8: fixed 16-color display/sprite palette plus the 32-color label
  palette; the compiler does not emit a cartridge palette section.
- TIC-80: 8 cartridge banks × 2 video-bank palettes × 16 colors, all editable.

### 4.2 SpriteDocument

Each bank contains:

- stable bank ID;
- one or more sheets with stable IDs and roles;
- tile width/height and sheet columns/rows;
- unpacked palette-index raster rows;
- ordered flag values with a declared bit count;
- optional item names/tags in future versions;
- namespaced extensions.

Profiles:

- PICO-8: one logical 256-tile sheet, 8×8 tiles, 16×16 layout, and 256
  eight-bit flags.
- TIC-80: 8 cartridge banks. Each bank has a 256-tile `tiles` sheet and a
  256-tile `sprites` sheet, plus 512 eight-bit flags.

### 4.3 TilemapDocument

Each map contains:

- stable bank/map/layer IDs;
- width and height;
- tileset/sheet reference;
- neutral row-major cell values;
- optional layer visibility and semantic name;
- namespaced extensions.

Profiles:

- PICO-8: one logical 128×64 map referencing the shared PICO-8 sheet.
- TIC-80: 8 maps of 240×136 cells referencing the selected bank's tile sheet.

The schema supports multiple layers for future targets, but both v1 target
profiles accept exactly one layer.

### 4.4 ArtworkDocument

Artwork entries reuse the unpacked indexed-raster shape.

- PICO-8 accepts one 128×128 `cartridge-label` with indexes 0–31.
- TIC-80 has no cartridge label resource in v1.
- `cover.png` remains separate application metadata and is not compiled unless
  a future target explicitly defines such a resource.

### 4.5 PICO-8 shared-memory ownership

The lower sprite area and map rows 32–63 must not be stored as independent
truths.

Canonical ownership in Visual IR v1 is:

```text
map rows 32–63 own the shared bytes
sprites 128–255 are a derived editable projection of those cells
```

The PICO-8 Visual Profile exposes 256 logical sprites to the editor. Reads of
sprites 128–255 decode pixels from the map cells; edits to those sprites update
the corresponding map cells in the same immutable Visual IR transaction.

The sprite document therefore stores the independent top 128 sprites, while
the profile declares the derived range. Import and compile perform the exact
two-gfx-rows-per-map-row and nibble-order conversion. This stores each byte
once, keeps a full semantic map, and makes overwrites explicit.

## 5. Target APIs

Add:

```java
final class ProjectResources {
    final CodeResources code;
    final VisualResources visual;
    final AudioResources audio;
}

interface VisualTargetAdapter {
    VisualResources createDefault();
    VisualResources importVisual(String carrier);
    List<Diagnostic> validate(VisualResources resources);
    String compileIntoCarrier(String carrier, VisualResources resources);
    JSONObject editorProfile();
}

interface CodeTargetAdapter {
    CodeImport importCode(String carrier);
    List<Diagnostic> validate(CodeResources resources);
    CodeBuild compile(CodeResources resources);
    JSONObject editorProfile();
}
```

`CodeBuild` contains compiled source plus a source map from generated
line/column ranges to project file paths.

Each target owns a bundle:

```java
interface ConsoleTarget {
    ...
    TargetResourceAdapters resourceAdapters();
}
```

Compilation is read-only and deterministic:

```text
carrier
  -> CodeTargetAdapter.compileIntoCarrier
  -> VisualTargetAdapter.compileIntoCarrier
  -> AudioTargetAdapter.compileIntoCarrier
  -> target artifact
```

No target compiler may bypass `ProjectResources` and reuse known carrier data.

## 6. Structured capabilities

Stop deriving target identity from the cartridge extension. The target passes
its ID explicitly and publishes:

```json
{
  "code": {
    "language": "lua",
    "files": true,
    "callbacks": ["TIC"],
    "limits": {"sourceBytes": 524287}
  },
  "visual": {
    "palettes": {"banks": 8, "perBank": 2, "colors": 16, "editable": true},
    "sheets": [
      {"id": "tiles", "banks": 8, "count": 256, "tileWidth": 8, "tileHeight": 8},
      {"id": "sprites", "banks": 8, "count": 256, "tileWidth": 8, "tileHeight": 8}
    ],
    "flags": {"banks": 8, "count": 512, "bits": 8},
    "maps": {"banks": 8, "width": 240, "height": 136, "layers": 1},
    "artwork": []
  },
  "audio": {}
}
```

PICO-8 capabilities additionally identify the derived sprite range and shared
map projection so the editor can show a clear memory-sharing warning without
implementing the packing rule itself.

## 7. Importer and compiler behavior

### 7.1 PICO-8 Visual Adapter

Importer:

- decodes `__gfx__` into unpacked palette indexes;
- decodes `__map__` rows 0–31;
- derives map rows 32–63 from the lower graphics bytes;
- stores only independent sprites 0–127;
- decodes all 256 flags;
- decodes `__label__` into indexed artwork;
- preserves unknown and duplicate sections in the carrier.

Compiler:

- validates the profile and every raster/cell dimension and range;
- writes sprites 0–127 into the independent graphics area;
- encodes map rows 32–63 into the shared lower graphics area;
- deterministically emits `__gfx__`, `__map__`, `__gff__`, and `__label__`;
- never silently clamps, pads, truncates, or resolves a conflict.

### 7.2 TIC-80 Visual Adapter

Importer:

- decodes `TILES`, `SPRITES`, `MAP`, `FLAGS`, and `PALETTE` for all 8 banks;
- decodes both vbank palettes in every palette chunk;
- converts packed 4-bpp data into one-byte palette indexes;
- retains known-chunk `temp`, valid suffix/reserved data, and future fields in
  namespaced extensions where necessary;
- leaves all unrelated and unknown chunks in the carrier.

Compiler:

- validates every bank, sheet, flag, map, palette, and reference;
- replaces all known visual chunks from Visual IR;
- preserves unrelated chunks and explicitly supported reserved data;
- returns path-specific diagnostics for malformed or unrepresentable values;
- does not modify IR or the carrier object supplied by the caller.

## 8. Project format v3 migration

`project.json` advances to format version 3. Audio documents remain unchanged.

Migration:

1. Detect a format version 2 project.
2. Parse code files, current visual files, Audio IR, and platform carrier.
3. Import all known visual resources through the target Visual Adapter.
4. Write a complete version 3 project into a temporary directory.
5. Compile code, visual, and audio resources into the staged carrier.
6. Re-import the compiled artifact.
7. Compare code, every visual bank, audio, and supported extensions
   semantically.
8. Verify unknown sections/chunks and carrier metadata separately.
9. Atomically replace the original directory only after all comparisons pass.
10. Move the old directory to `legacy-backups/<id>-directory-v2`.
11. On failure or interruption, leave/restore the version 2 directory.
12. Repeated startup must be idempotent and clean abandoned staging paths.

Snapshots and `.pocket` archives also advance to v3. Version 1 and version 2
archives remain importable through sequential migration.

## 9. Editor refactor

Create:

```text
visual-ir.js
sprite-editor-core.js
map-editor-core.js
palette-editor-core.js
artwork-editor-core.js
```

The UI shell reads only Visual IR and structured capabilities.

Required changes:

- remove visual parsing/writing from `cart-core.js`;
- remove `Tic80EditorResources` Base64 payloads from the WebView contract;
- use dynamic bank, sheet, tile, flag, palette, map, and artwork counts;
- expose TIC-80 bank selection, `tiles`/`sprites` sheet selection, both vbank
  palettes, all flags, and all map banks;
- expose PICO-8 derived sprites 128–255 through Visual IR operations;
- show the PICO-8 shared-memory boundary before a derived sprite/map edit;
- use one immutable visual transaction history for sprite, map, palette,
  flags, and label changes;
- clear visual previews, selections, gestures, undo, and redo on project/target
  switch;
- retain the 700 ms autosave contract;
- parse and validate the complete Visual IR on the Java side before saving.

The disk object and bridge object use the same schemas. UI-only state such as
zoom, selected tool, selection rectangles, and open picker state remains
outside resource documents.

## 10. Code and diagnostics plan

Code remains in `src/*.lua`.

Add target-specific compilation:

- PICO-8 keeps tab separators and validates target-specific source/token or
  runtime limits that Pixtridge can determine reliably.
- TIC-80 concatenates Lua with deterministic file boundary comments that do
  not claim PICO-8 semantics.
- Both produce a generated-to-source line map.
- Runtime and compiler diagnostics carry the original file path and location.
- Unknown non-Lua project files remain preserved but are not silently compiled.

This work does not require project format v3 and can land after the Visual IR
foundation, but it must be complete before claiming multi-file diagnostics.

## 11. Delivery phases

### Phase 0 — Characterization and correctness containment

- Add failing characterization tests for all 32 PICO-8 shared map rows, both
  halves of every row, nibble order, and bidirectional sprite projection.
- Add TIC fixtures covering 8 banks, both sheets, 512 flags, 8 maps, both
  palettes, chunk `temp`, valid suffixes, and unknown chunks.
- Add tests proving visual history is cleared on project switch.
- Document the exact pinned PICO-8 and TIC-80 layout rules used by adapters.

Exit gate: tests demonstrate the current gaps and define exact expected
semantics without relying on editor screenshots.

### Phase 1 — Visual IR schemas and core model

- Add the four public schemas and legal examples.
- Implement neutral indexed-raster codecs in Java and JavaScript.
- Implement strict `VisualResources` parsing, canonical serialization,
  cross-document validation, and immutable operations.
- Add structured visual/code capabilities with explicit target identity.

Exit gate: schema, unknown-field, boundary, extension, and canonicalization
tests pass independently of either cartridge format.

### Phase 2 — Target adapters

- Implement `Pico8VisualAdapter`, including canonical map ownership and the
  derived sprite projection.
- Implement `Tic80VisualAdapter` for all visual banks and native semantics.
- Route both target compilers exclusively through typed project resources.
- Add deterministic, non-mutating, path-diagnostic tests.

Exit gate: cartridge → IR → cartridge → IR is semantically equal for every
known visual resource, while unknown carrier data remains equal.

### Phase 3 — Transactional v3 migration

- Stage, compile, re-import, compare, atomically swap, back up, and recover.
- Cover PICO-8 and TIC-80 v2 projects, corrupt resources, interrupted
  migrations, repeated startup, snapshots, duplicate, restore, and pocket
  archives.

Exit gate: no failed migration modifies the original project and every
successful migration passes semantic and carrier round-trip comparison.

### Phase 4 — Shared visual editor shell

- Move sprite, map, flags, palette, and artwork editors to Visual IR.
- Add complete TIC bank/sheet/palette/map controls.
- Add PICO-8 shared-memory UX and atomic cross-resource undo.
- Remove fixed 255/128/16/bank-0 assumptions from editor operations.

Exit gate: dynamic-capability UI tests, complete TIC native editing, PICO-8
shared-map edits, undo/redo, autosave, and project-switch isolation pass on
Android WebView.

### Phase 5 — Code adapter and artwork completion

- Add target code builders and source maps.
- Move PICO-8 label to Artwork IR.
- Keep `cover.png` separate and generate thumbnails from typed resources.

Exit gate: multi-file diagnostics open the correct file and line; label and
cover behavior round-trip without using cartridge text in the editor.

### Phase 6 — Remove legacy paths and final acceptance

- Delete visual read/write functions from `cart-core.js`.
- Retire `Tic80EditorResources` after v2 migration no longer depends on its
  runtime path.
- Assert that `saveStructured` rejects legacy visual aliases for v3 projects.
- Update compatibility documentation and export fixtures.

Exit gate: no editor or compiler reads known visual/audio data from a platform
carrier, all required tests pass, and a repository search finds platform
packing only inside importers, compilers, migrations, and carrier codecs.

## 12. Test and acceptance matrix

### Schemas and model

- valid PICO-8 and TIC-80 examples;
- all dimensions/ranges at boundaries;
- missing required fields;
- unknown field rejection;
- namespaced extension preservation;
- malformed or wrong-length raster rows;
- stable canonical serialization;
- cross-document reference validation.

### PICO-8

- all 256 sprites and flags;
- all 128×64 map cells;
- exact map/GFX shared-memory projection in both directions;
- all 32 label colors and 128×128 pixels;
- unknown/duplicate section preservation;
- semantic round-trip and deterministic output.

### TIC-80

- 8 banks;
- 256 tiles + 256 sprites per bank;
- 512 flags per bank;
- 240×136 map per bank;
- 2 palettes × 16 colors per bank;
- known chunk metadata and valid reserved suffix preservation;
- unknown chunk preservation;
- semantic round-trip and deterministic output.

### Compiler and migration

- no mutation of project resources or carrier input;
- precise diagnostic path for every invalid value/reference;
- no silent clamping, padding, truncation, bank dropping, or palette fallback;
- v2 migration success, rollback, interruption recovery, and idempotence;
- snapshot, duplicate, restore, pocket import/export, and project rename.

### Editor

- dynamic bank/sheet/count/range controls;
- target switch and project switch history isolation;
- one visual undo transaction across a PICO-8 alias edit;
- TIC palette editing for both vbanks;
- TIC full-bank sprite, flag, and map editing;
- autosave under rapid edits;
- bridge rejection leaves the last valid project unchanged.

### Runtime interoperability

- compiled PICO-8 fixtures render shared-map and lower-sheet data correctly in
  the existing compatible runtime;
- compiled TIC-80 fixtures render tiles, foreground sprites, every selected
  bank/map, and both vbank palettes in the pinned official core;
- repeated load/run/dispose does not leak or retain resources from another
  project.

## 13. Recommended execution order

The implementation order should be:

```text
PICO-8 overlap characterization
  -> Visual IR primitives and schemas
  -> PICO-8 Visual Adapter
  -> TIC-80 Visual Adapter
  -> project v3 migration
  -> shared visual editor
  -> code/source-map cleanup
  -> removal of legacy encodings
```

Do not begin by adding TIC bank selectors to the current Base64/hex editor
state. That would expand the legacy contract and make migration harder. The
first product-visible editor expansion should read and write Visual IR.
