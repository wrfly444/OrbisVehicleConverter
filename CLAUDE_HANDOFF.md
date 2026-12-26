# Claude handoff — OrbisVehicleConverter

Please review this repository as an Android/Kotlin engineering project. Do not claim that it converts PC vehicle mods to PS4 unless you implement and test that capability with legally obtained, known-good fixtures.

## What exists
- Android app module and a document picker.
- RPF7 header and TOC parser for unencrypted/open tables.
- Directory, binary-file and resource-entry identification.
- Name-table decoding and directory entry-range checks.
- Extraction of unencrypted binary entries, including raw DEFLATE, with a 128 MiB output cap.
- Read-only scanner for common vehicle META text fields.
- Synthetic unit tests and GitHub Actions workflow.

## Known limitations
- AES/NG-encrypted RPF7 TOCs are detected but not decrypted.
- Encrypted binary payloads are rejected.
- Resource payload extraction and RSC7 reconstruction are not implemented.
- YFT/YTD decoding, editing, PS4-specific rebuilding and actual conversion are not implemented.
- The Android UI reads at most 32 MiB into memory.
- No Gradle wrapper is committed yet; CI currently invokes Gradle 8.9 directly.

## Review tasks
1. Check Kotlin compilation, Android Gradle Plugin compatibility and all tests.
2. Audit RPF7 parsing against authoritative format references and synthetic edge cases.
3. Add tests for malformed lengths, bad name offsets, invalid directory ranges, truncated compressed streams and output-size limits.
4. Review raw DEFLATE extraction for correctness and resource exhaustion.
5. Propose a streaming/random-access design for large archives.
6. Research RSC7/YFT/YTD support and document what can be validated without game keys or platform-specific samples.
7. Do not add guessed conversion logic. Separate verified support from hypotheses in documentation.
8. Return a prioritized review with exact file paths, defects, fixes and test results.

## Format references
- https://blancodagoat.dev/gtav-rage-formats/rpf-archives/
- https://github.com/Bobrokus/rpf7-docs
- https://github.com/Neodymium146/gta-toolkit
