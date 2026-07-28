# TIC-80 interoperability fixtures

## `minimal-lua.tic.b64`

This is a self-contained standard TIC-80 Lua cartridge encoded as Base64 so it
can be reviewed and transported as text. Its source is:

```lua
function TIC()
 cls(12)
 print("fixture",96,64,0)
end
```

Expected behavior: a 240×136 frame with palette color 12 as its background and
the word `fixture` near the center.

Decode and open it in the pinned official TIC-80 build:

```sh
base64 --decode test-fixtures/tic80/minimal-lua.tic.b64 > /tmp/minimal-lua.tic
path/to/tic80 /tmp/minimal-lua.tic
```

The same bytes are packaged as an Android test asset. The instrumentation test
imports them, expands them into a project, recompiles them byte-for-byte, then
loads the result into the official embedded TIC-80 core and verifies video,
audio bounds, and the runtime error channel.

For release sign-off, also export the default TIC-80 project from the Android
app and open the resulting `.tic` in an unmodified official desktop TIC-80
`v1.1.2837`. Confirm movement with the directional inputs, visible sprite and
text output, and absence of load/runtime errors.
