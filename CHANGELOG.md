# Changelog

## 0.2.0 — 2026-12-26

- Added bounded RAR and 7Z archive import alongside ZIP.
- Added automatic vehicle asset grouping and package completeness assessment.
- Added nested archive detection in extracted package inventories.
- Added read-only structural inspection of up to 12 extracted YFT, YTD, YDR, YDD, YBN and OTD assets, with per-file and total memory limits.
- Hardened ZIP, RAR and 7Z extraction against unsafe paths, duplicate names and output collisions.
- Added tests for case-insensitive duplicate ZIP paths and archive traversal protection.
- Clarified Orbx Engine v1.4 loader profile and remaining conversion limitations.

### Not yet implemented

- PC resource geometry/material/skeleton conversion into PS4 resource formats.
- Full PS4 texture tiling/encoding conversion.
- A verified PS4-compatible encrypted RPF/DLC builder.
- Real-console validation of generated vehicle add-ons.

