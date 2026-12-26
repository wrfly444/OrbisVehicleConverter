# أداة ورفلي — Orbx Vehicle Pack Builder

An Android/Kotlin prototype for inspecting GTA V vehicle packages and preparing assets for the Orbx Engine PS4 loader.

## Current capabilities

- Android document picker for local files.
- ZIP, RAR and 7Z vehicle-package intake and bounded extraction into a user-selected Android folder using the Storage Access Framework.
- Automatic grouping and completeness assessment of likely vehicle assets, including nested archive detection.
- Bounded read-only structural inspection of a sample of extracted YFT/YTD/YDR/YDD/YBN/OTD resources.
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

## Orbx Engine v1.4 target

The target is **Orbx Engine v1.4**, not an Orbis/PS4 file-format converter. The public v1.4 description lists GTA V updates 1.00, 1.32, 1.38, 1.46–1.53, 1.55 and 1.56, and loader support for main RPF, RPF, DLC RPF, XML, OMT, META, DAT, GXT2 and GFX files. It also mentions `dlclist.xml` support. This describes the loader's accepted package/file categories; it does **not** prove that arbitrary PC `.yft`/`.ytd` assets can be copied unchanged into a PS4 DLC. The converter must still transform and validate model, texture, metadata and package contents.

## Important limitations

**This project is not yet a PC-to-Orbx vehicle converter.** ZIP intake and extraction are implemented, and some asset metadata can be inspected, but the app does not convert PC models/textures/materials into PS4-compatible resources, build a working vehicle DLC, or install anything on a console.

RAR and 7Z import is implemented using Junrar and Apache Commons Compress, with a 256 MiB compressed-input cap, 5,000-entry cap, 32 MiB per-file cap and 128 MiB expanded-data cap. Encrypted archives and unsupported RAR variants may fail. Real-world RAR/7Z extraction still needs validation with representative files. The RPF7 reader supports only unencrypted/open archive tables and does not decrypt encrypted game archives or payloads. RSC7/YFT support is partial and read-only; it does not decode complete geometry, shaders, skeletons or physics. YTD support reports legacy dictionary metadata and selected pointer bounds only. The standalone BC1 decoder accepts linear block data, but Orbis PS4 payloads are tiled and are not yet untiled or exported by the app. None of these parsers has yet been validated against a representative set of real vehicle mods and known-good PS4 assets.

Synthetic fixtures verify parser behavior against constructed examples only. They do not prove compatibility with arbitrary real-world vehicle mods or a real PS4 game installation. ZIP extraction intentionally refuses entries above the safety limits.

## Previous unrelated converter research

Earlier research into a separate PS4 converter was based on a mistaken interpretation of the target and is not part of the Orbx integration. Do not use that converter as evidence of Orbx compatibility.

## Build

The GitHub Actions workflow uses JDK 17, Android SDK 35 and Gradle 8.9:

- `gradle :app:testDebugUnitTest`
- `gradle :app:assembleDebug`

A Gradle wrapper is not included yet. Open the project in Android Studio with Android SDK 35 installed, or use the GitHub Actions build artifact.

## Roadmap

1. Validate RAR/7Z extraction with representative real archives, including RAR5 and solid 7Z files.
2. Validate PC vehicle parsers against real Legacy vehicle mods and broaden structural inspection.
3. Decode model geometry, vertex attributes, materials, skeletons and physics.
4. Decode and convert texture payloads into the exact formats expected by the target game build.
5. Build an Orbx-compatible DLC RPF layout and required metadata files from verified format specifications.
6. Generate or update the Orbx-supported DLC list/configuration entry where required.
7. Validate every generated archive and asset against known-good PS4/Orbx samples before claiming in-game compatibility.

## Format references

- [RPF7 archive format notes](https://blancodagoat.dev/gtav-rage-formats/rpf-archives/)
- [RSC7/YTD/YFT resource structure notes](https://blancodagoat.dev/gtav-rage-formats/resources/)
- [RPF7 parser implementation notes](https://github.com/Bobrokus/rpf7-docs)
- [RPF7 archive parsing source](https://github.com/Neodymium146/gta-toolkit)

Only inspect game files and assets you are authorized to use.
