# OrbisVehicleConverter

An Android/Kotlin prototype for inspecting GTA V RPF7 archives and vehicle assets.

## Current capabilities
- Android document picker for selecting local files.\n- Safe ZIP vehicle-package inventory: scans archive entries without extracting them to disk, identifies `.yft`/`.ydr`, `.ytd`, META/XML files, rejects traversal paths, and enforces entry and expanded-size limits. RAR and 7Z are not supported yet.
- RPF7 signature and header validation.
- Structural listing of unencrypted RPF7 TOC entries (directories, binary entries and resource entries).
- Name-table decoding and basic directory-range checks.
- Safe extraction of unencrypted binary entries, including raw DEFLATE payloads, capped at 128 MiB.
- Bounded recursive indexing of nested RPF7 archives (up to five levels, 128 MiB aggregate extraction budget and 20,000 indexed-node cap).
- Bounded raw-byte extraction for resource entries.
- RSC7 header validation, page-flag size decoding, and bounded raw-DEFLATE decompression into system and graphics segments.
- Bounds-checked RSC7 virtual pointer resolver for system/graphics segments, little-endian integers and bounded system strings.
- YFT/YTD container inspection reports version and segment sizes.
- **Read-only legacy YFT v162 FragType inspection**: fragment name when available, bounding center/radius, main drawable pointer validation, bounds-checked extra-drawable pointer-array inspection, and a cautiously resolved physics child count.
- **Preliminary YFT geometry-buffer inspection**: validates VertexBuffer and IndexBuffer headers, verifies vertex/index payload byte ranges, checks vertex count/stride and VertexDeclaration channel layout, and scans 16-bit index values to report the maximum index and reject indices outside each geometry's vertex range.
- Read-only scanning of common vehicle META fields such as modelName, txdName, handlingId and gameName.
- Unit tests for synthetic RPF7 parsing, malformed headers, encrypted-table rejection, raw DEFLATE extraction, resource bounds, RSC7 header/segment decoding, virtual-pointer bounds, META scanning, legacy YFT root metadata, drawable-pointer validation, synthetic LOD/model/geometry list fixtures, resolved buffer ranges, VertexBuffer/IndexBuffer metadata, VertexDeclaration stride validation, and out-of-range 16-bit index detection.
- GitHub Actions workflow for unit tests and a debug APK build.

## Important limitations
This is **not yet a PC-to-PS4 vehicle converter**. ZIP support currently inventories files only; it does not extract a complete working mod, convert assets, or create a DLC.RPF. The current RPF7 reader only handles unencrypted/open archive tables. It detects AES/NG-encrypted tables and stops rather than pretending to parse them. It does not decrypt file payloads, decode YFT drawable geometry, shaders, skeletons or textures, rebuild console-specific resource layouts, or install anything on a console.

The YFT inspector currently supports only legacy resource version 162 and reads top-level FragType metadata. It validates the main drawable pointer and enumerates the extra-drawable pointer array when those addresses fall inside the decompressed RSC7 segments. For the main FragDrawable it now inspects the four LOD list headers, model pointer arrays, and per-model geometry pointer arrays. This is structural inspection only: it validates VertexBuffer/IndexBuffer metadata, checks every 16-bit index against the geometry's vertex count, and validates VertexDeclaration stride but does not yet decode vertex attributes into positions/normals/UVs or rebuild mesh data; shaders, skeletons, and material parameters are also not decoded. YTD texture dictionaries are not structurally parsed; their RSC7 container segments are only summarized. Physics information is limited to a guarded child-count read and is not a physics decoder.

The META scanner is a lightweight text scan, not a complete Rockstar schema validator. Resource entries can only be copied as raw bytes. The Android prototype currently limits selected files to 32 MiB in memory. Large archives need a streaming/random-access implementation before they can be handled safely.

## Build
The GitHub Actions workflow uses JDK 17 and Gradle 8.9:
- `gradle :app:testDebugUnitTest`
- `gradle :app:assembleDebug`

A Gradle wrapper is not included yet. Open the project in Android Studio with Android SDK 35 installed, or use the CI workflow.

## Roadmap
1. Validate the current parser against legally obtained, known-good sample archives.
2. Add streaming/random-access input so archives larger than the current 32 MiB Android picker limit can be inspected safely.
3. Validate RPF7 and RSC7 parsing against real-world fixtures, including malformed and boundary cases.
4. Extend read-only YFT parsing from FragType metadata into drawable and geometry structures, with fixture-based tests.
5. Add read-only YTD texture dictionary parsing and META schema validation.
6. Determine what PS4-specific resource conversion is technically possible and validate it against known-good PS4 samples.
7. Only then add conversion output, export packaging and round-trip tests.

## Format references
- [RPF7 archive format notes](https://blancodagoat.dev/gtav-rage-formats/rpf-archives/)
- [RPF7 parser implementation notes](https://github.com/Bobrokus/rpf7-docs)
- [RPF7 archive parsing source](https://github.com/Neodymium146/gta-toolkit)

Use synthetic fixtures for tests. Only inspect game files you are authorized to use.
