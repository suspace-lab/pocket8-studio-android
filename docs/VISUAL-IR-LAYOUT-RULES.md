# Visual IR v1 pinned target layouts

Pixtridge stores unpacked semantic values in Visual IR. The following packing
rules are pinned at the target-adapter boundary and must not appear in editor
state.

## PICO-8-compatible profile

- The independent sprite raster is 128×64 pixels: sprites 0–127.
- The logical map is 128×64 byte cells.
- Map rows 0–31 compile to `__map__` as two lowercase hex digits per cell.
- Map rows 32–63 compile to graphics rows 64–127. One map row owns 128 bytes,
  therefore it occupies two 128-nibble graphics text rows.
- Within each owned byte, the even-x pixel is the low nibble and the odd-x
  pixel is the high nibble.
- Logical sprites 128–255 are derived from those map bytes. Editing them writes
  the map raster; they are never stored independently.
- Flags are 256 unsigned bytes. The label is a 128×128 indexed raster with the
  16 normal indexes followed by the 16 extended indexes encoded as `g`–`v`.

## TIC-80 profile

- There are eight cartridge banks.
- Each bank has a 128×128 `tiles` raster and a 128×128 `sprites` raster,
  representing 256 8×8 items per sheet.
- Each packed target byte contains the even pixel in the low nibble and the odd
  pixel in the high nibble. Visual IR stores one unpacked palette index per
  byte.
- Each bank has 512 flag bytes and one 240×136 byte-cell map.
- Each bank has two 16-color video-bank palettes. Target colors are three-byte
  RGB values.
- Known visual chunk `temp` and supported suffix bytes are kept in
  `extensions["tic80.chunk"]`. Unknown and unrelated chunks stay in the
  platform carrier.

The characterization tests in `VisualResourcesTest` cover every PICO-8 shared
row and both halves, all TIC banks and visual resource kinds, reserved suffixes,
deterministic compilation, and semantic re-import.
