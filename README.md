# OrbisVehicleConverter

An Android/Kotlin prototype for inspecting GTA V vehicle packages and selected game asset formats.

## Current capabilities

- Android document picker for local files.
- ZIP vehicle-package inventory without extracting files to disk.
- Safe ZIP extraction into a user-selected Android folder using the Storage Access Framework.
- ZIP path traversal checks, duplicate-path and overwrite protection, and bounded extraction: 5,000 entries, 32 MiB per entry, and 128 MiB total expanded data.
- Inventory of vehicle model files (`.yft`, `.ydr`), textures (`.ytd`), META/XML files, and other entries.
- Background archive/file inspection and extraction so long operations do not run on the Android UI thread.
- RPF7 signature/header validation and structural listing of supported unencrypted archive tables.
- Bounded extraction of supported unencrypted RPF7 binary entries and raw resource payloads.
- RSC7 header validation and bounded decompression of system/graphics segments.
- Read-only legacy YFT v162 structural inspection, including selected drawable, LOD, geometry and buffer metadata checks.
- Read-only legacy YTD v13 texture-dictionary inspection: texture names, dimensions, known block-compression formats, mip counts and graphics-data pointer bounds.
- Lightweight read-only META text scanning.
- A bounded linear BC1/DXT1 block decoder that outputs RGBA8888 pixels, with edge-block clipping and transparent-index handling. This is a codec primitive only; it does not untile PS4 Orbis texture payloads.
- Synthetic unit tests for ZIP inventory/extraction, traversal protection, overwrite refusal, RPF/RSC parsing, YTD metadata/pointer bounds, META scanning and selected YFT structures.
- GitHub Actions workflow for unit tests and a debug APK build.

## Important limitations

**This project is not yet a PC-to-PS4 vehicle converter.** ZIP intake and extraction are implemented, and some asset metadata can be inspected, but the app does not convert PC models/textures/materials into PS4-compatible resources, build a working vehicle DLC, or install anything on a console.

RAR and 7Z archives are not supported yet. Selected non-ZIP files are currently read into memory with a 32 MiB limit. The RPF7 reader supports only unencrypted/open archive tables and does not decrypt encrypted game archives or payloads. RSC7/YFT support is partial and read-only; it does not decode complete geometry, shaders, skeletons or physics. YTD support reports legacy dictionary metadata and selected pointer bounds only. The standalone BC1 decoder accepts linear block data, but Orbis PS4 payloads are tiled and are not yet untiled or exported by the app. None of these parsers has yet been validated against a representative set of real vehicle mods and known-good PS4 assets.

Synthetic fixtures verify parser behavior against constructed examples only. They do not prove compatibility with arbitrary real-world vehicle mods or a real PS4 game installation. ZIP extraction intentionally refuses entries above the safety limits.

## Third-party converter evaluation

A more complete upstream vehicle-conversion toolchain has been evaluated:
[GTAV Menu](https://github.com/RaringM/ps5-gtav-menu). Its MIT license is preserved in
`THIRD_PARTY_GTAV_MENU_LICENSE.txt`, and the integration/compatibility assessment is in
[`docs/THIRD_PARTY_CONVERTER.md`](docs/THIRD_PARTY_CONVERTER.md).

It is not embedded as a working Android converter: upstream currently documents a PS4 target of
CUSA00411 / 01.57, while this app is intended for CUSA00419 / 01.56. Its converter also depends on
Python 3.11+, NumPy, PowerShell/CodeWalker components and matching retail templates. Until those
dependencies and the requested target are independently validated, the app must not claim that
upstream output is compatible with CUSA00419 / 01.56.

## Build

The GitHub Actions workflow uses JDK 17, Android SDK 35 and Gradle 8.9:

- `gradle :app:testDebugUnitTest`
- `gradle :app:assembleDebug`

A Gradle wrapper is not included yet. Open the project in Android Studio with Android SDK 35 installed, or use the GitHub Actions build artifact.

## Roadmap

1. Add broader archive-format support for RAR/7Z after selecting and validating suitable Android libraries.
2. Validate parsers against legally obtained real-world sample assets.
3. Extend read-only parsing for additional resource versions and formats.
4. Decode model geometry, vertex attributes, materials and skeleton data.
5. Implement and validate PS4 Orbis texture untile layouts, then connect the linear BC1 decoder for supported formats and export previews.
6. Research and implement PS4-specific resource conversion only where the formats are understood.
7. Build a vehicle DLC layout and validate it against known-good PS4 examples.
8. Add export validation and round-trip tests before claiming a generated DLC is usable.

## Format references

- [RPF7 archive format notes](https://blancodagoat.dev/gtav-rage-formats/rpf-archives/)
- [RSC7/YTD/YFT resource structure notes](https://blancodagoat.dev/gtav-rage-formats/resources/)
- [RPF7 parser implementation notes](https://github.com/Bobrokus/rpf7-docs)
- [RPF7 archive parsing source](https://github.com/Neodymium146/gta-toolkit)

Only inspect game files and assets you are authorized to use.
