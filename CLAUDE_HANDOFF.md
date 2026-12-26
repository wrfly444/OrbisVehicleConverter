# Claude handoff — OrbisVehicleConverter

Continue implementation only where format behavior can be verified. Do not claim it converts PC vehicle mods to PS4 until conversion is implemented and tested with known-good PS4 fixtures.

## Implemented
- Android file picker for local files.
- ZIP inventory with entry, per-file and total expanded-size limits.
- ZIP extraction to a user-selected Android folder through the Storage Access Framework.
- ZIP path traversal checks, duplicate-path checks, existing-file refusal and bounded streaming writes.
- Background scanning/extraction on a single worker executor.
- RPF7 signature/header and TOC parsing for unencrypted/open tables.
- Directory, binary-file and resource-entry identification.
- Bounded extraction of unencrypted binary entries, including raw DEFLATE (128 MiB output cap).
- Bounded copying of raw resource-entry bytes (not resource decoding).
- RSC7 header parser, RAGE page-size flag decoding, and bounded raw-DEFLATE decompression into system and graphics segments.
- Bounds-checked RSC7 system/graphics virtual pointer resolver with integer and bounded system-string reads.
- Read-only legacy YFT v162 FragType root metadata inspection and selected drawable/LOD/model/geometry/buffer pointer checks.
- Read-only legacy YTD v13 dictionary metadata inspection: texture name, dimensions, FourCC formats, mip count and graphics-data pointer bounds.
- Read-only scanning of common vehicle META text fields.
- Synthetic JUnit tests for archive safety, RPF/RSC parsing, YTD metadata, pointer bounds, META scanning and selected YFT structures.
- GitHub Actions workflow for unit tests and debug APK build.

## Not implemented
- PC-to-PS4 resource conversion or output generation.
- Vehicle DLC/RPF assembly and in-game validation.
- AES/NG RPF table decryption or encrypted payload decryption.
- Full YFT drawable geometry, skeleton, shader or physics decoding.
- YTD texture pixel decoding, image preview or export.
- Full META schema validation.
- RAR/7Z support.
- Validation against a representative collection of real PC mods and known-good PS4 assets.

## Required next steps
1. Run CI and report actual build/test status for the latest commit.
2. Validate parsers against legally obtained known-good real-world fixtures.
3. Extend YFT/ydr/ytd parsing only with confirmed layouts and tests.
4. Decode textures and geometry in bounded, testable stages.
5. Investigate PS4-specific resource conversion using known-good console samples.
6. Keep unverified assumptions separate; never present synthetic tests as proof of in-game compatibility.

## Format references
- https://blancodagoat.dev/gtav-rage-formats/rpf-archives/
- https://blancodagoat.dev/gtav-rage-formats/resources/
- https://github.com/Bobrokus/rpf7-docs
- https://github.com/Neodymium146/gta-toolkit
