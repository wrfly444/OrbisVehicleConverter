# Claude handoff — OrbisVehicleConverter

Review this Android/Kotlin repository and continue implementation only where format behavior can be verified. Do not claim it converts PC vehicle mods to PS4 until conversion is implemented and tested with known-good PS4 fixtures.

## Implemented
- Android file picker and read-only inspection UI.
- RPF7 signature/header and TOC parsing for unencrypted/open tables.
- Directory, binary-file and resource-entry identification.
- Name-table decoding and basic directory-range checks.
- Bounded extraction of unencrypted binary entries, including raw DEFLATE (128 MiB output cap).
- Bounded copying of raw resource-entry bytes (not resource decoding).
- RSC7 header parser, RAGE page-size flag decoding, and bounded raw-DEFLATE decompression into system and graphics segments.
- Bounds-checked RSC7 system/graphics virtual pointer resolver with integer and bounded system-string reads.
- YFT/YTD container summary in the Android inspector.
- Read-only legacy YFT v162 FragType root metadata inspection: name when available, bounds center/radius, main drawable pointer presence, extra drawable count, and guarded physics child count.
- Recursive indexing of nested RPF7 archives with depth, aggregate extraction and node-count limits.
- Read-only scanning of common vehicle META text fields.
- Synthetic JUnit tests including malformed input, encrypted-table rejection, decompression, pointer bounds, META scanning and YFT root metadata.
- GitHub Actions workflow for unit tests and debug APK build.

## Not implemented
- AES/NG RPF table decryption or encrypted payload decryption.
- YFT drawable geometry, skeleton, shader or full physics decoding.
- YTD texture dictionary parsing and texture decoding.
- PS4-specific resource conversion or output generation.
- Full META schema validation.
- Streaming support for large archives; current Android picker path reads at most 32 MiB into memory.

## Required review / next steps
1. Run CI and report actual build/test status.
2. Validate RPF7/RSC7 parsing against legally obtained known-good fixtures.
3. Extend YFT parsing from root metadata into drawable/geometry structures only after confirming layouts from authoritative references and fixtures.
4. Add read-only YTD dictionary parsing with synthetic and real fixtures.
5. Audit zip-bomb/resource-exhaustion protections and malformed offset handling.
6. Investigate PS4 compatibility using known-good console samples. Keep unverified assumptions separate.
7. Prioritize fixes with exact paths, reproducible failures and test results.

## Format references
- https://blancodagoat.dev/gtav-rage-formats/rpf-archives/
- https://github.com/Bobrokus/rpf7-docs
- https://github.com/Neodymium146/gta-toolkit
