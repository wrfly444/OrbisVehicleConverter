# OrbisVehicleConverter

An Android/Kotlin research tool for inspecting GTA V vehicle-mod archives and metadata, with a staged workflow toward PS4-oriented asset analysis.

> **Current status:** early scaffold. This project does not yet convert PC vehicle assets into PS4-ready assets. RPF7 reading and metadata inspection are being implemented incrementally; YFT/YTD parsing and platform-specific conversion require format research and validation against real files.

## Goals
- Inspect RPF7 archive headers and directory metadata.
- Identify common GTA V vehicle asset files (YFT, YTD, META).
- Parse selected vehicle metadata safely and report unsupported structures.
- Provide an Android interface for selecting and inspecting local files.
- Add repeatable unit tests and CI builds.

## Build
Open this project in Android Studio with a compatible Android SDK, or run:

```bash
./gradlew test
./gradlew assembleDebug
```

The Gradle wrapper will be added when a verified wrapper distribution is available.

## Scope and limitations
This tool is an asset-inspection foundation, not a game patcher. It will not modify a console, bypass platform protections, or claim compatibility without tests on documented sample files. Never use copyrighted game assets in test fixtures unless you have permission; tests should use synthetic fixtures.

## Roadmap
1. Project skeleton and metadata parser.
2. RPF7 header/directory inspection with malformed-input tests.
3. Android document picker and inspection screens.
4. YFT/YTD structure research and explicit support matrix.
5. Validate each conversion step against known-good PS4 samples before calling it a converter.
