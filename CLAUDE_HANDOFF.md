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
- Recursive indexing of nested RPF7 archives with a configurable depth limit, 128 MiB aggregate extraction budget and 20,000-node cap.
- Read-only scanning of common vehicle META text fields.
- Synthetic JUnit tests for parser, malformed input, encrypted-table rejection, raw DEFLATE, raw-resource bounds and META scanning.
- GitHub Actions workflow for unit tests and debug APK build.

## Not implemented
- AES/NG RPF table decryption or encrypted payload decryption.
- Resource decompression/reconstruction, RSC7 decoding, YFT/YTD parsing/editing.
- PS4-specific resource conversion or output generation.
- Full META schema validation.
- Streaming support for large archives; current Android picker path reads at most 32 MiB into memory.

## Required review
1. Run the CI workflow and report actual build/test status.
2. Audit RPF7 bit fields, offsets, size semantics and compression flags against authoritative references.
3. Add fixtures from legally obtained archives and edge-case tests.
4. Audit zip-bomb/resource-exhaustion protections and malformed offset handling.
5. Research RSC7/YFT/YTD structures; implement read-only parsing first with fixture-based tests.
6. Investigate PS4 compatibility using known-good console samples. Keep unverified assumptions separate.
7. Prioritize fixes with exact paths, reproducible failures and test results.

## Format references
- https://blancodagoat.dev/gtav-rage-formats/rpf-archives/
- https://github.com/Bobrokus/rpf7-docs
- https://github.com/Neodymium146/gta-toolkit
