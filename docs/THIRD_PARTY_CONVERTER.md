# Third-party vehicle conversion engine research

## Candidate project

- Project: [GTAV Menu](https://github.com/RaringM/ps5-gtav-menu)
- Upstream author: Miles Richey
- License: MIT (see [GTAV Menu LICENSE](https://github.com/RaringM/ps5-gtav-menu/blob/main/LICENSE))
- Relevant public tools: `tools/convert_vehicle.py`, `tools/convert_vehicle_replace.py`,
  and `tools/ps4_fragment_convert.ps1`.
- Upstream pack-author guide: [docs/pack-author-guide.md](https://github.com/RaringM/ps5-gtav-menu/blob/main/docs/pack-author-guide.md).

The upstream project is substantially more complete than this Android prototype for PC vehicle
conversion. Its vehicle pipeline handles model resources, texture conversion, metadata and pack
validation. The PS4 fragment helper uses CodeWalker to load and re-save Legacy YFT v162 fragments,
with checks that serialized geometry and vertex/index payloads are preserved.

## Why it is not copied wholesale into this Android app yet

The upstream converter is a host-side Python 3.11+ toolchain (with NumPy and a large set of
companion modules), and its PS4 fragment helper is PowerShell plus CodeWalker.Core.dll. It also
requires verified retail templates from the matching game build. These are not drop-in Android
Kotlin libraries; copying only one script would leave its imports, format helpers, templates and
validation chain missing.

Most importantly, the upstream published PS4 profile is **CUSA00411 / 01.57**. This app's intended
target is **CUSA00419 / 01.56**. A converter profile for another title ID/build is not evidence of
compatibility. The upstream profile must not be silently relabelled or used as a template for this
target.

## Integration policy

1. Preserve upstream copyright and MIT terms for any source file actually imported or adapted.
2. Port or wrap complete, independently testable components; do not copy isolated functions with
   hidden dependencies.
3. Keep the upstream CUSA00411/01.57 profile separate from the requested CUSA00419/01.56 profile.
4. Require matching, user-supplied/authorized retail templates and real sample assets before
   enabling conversion output.
5. Keep the app in inspection-only mode for unsupported resources. Never emit a file labelled as a
   PS4-ready vehicle pack unless the target-specific validators pass.

## Current status

This commit records the evaluated upstream engine and its license. No upstream conversion code has
been embedded yet, and this app still does not produce a working PS4 vehicle DLC. The next viable
integration step is to isolate the portable asset parsing/repair components and determine which
parts can be run or replaced on Android without the Python/PowerShell host toolchain.
