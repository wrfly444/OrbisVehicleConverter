# Third-party converter research — scope and compatibility

## Current project target

The app targets **Orbx Engine v1.4** for GTA V on PS4. It is not an Orbis file-system converter and it must not infer console compatibility from a different title ID or game update.

The public Orbx v1.4 description lists support for GTA V update 1.56 and loader inputs such as RPF, DLC RPF, XML, OMT, META, DAT, GXT2 and GFX, including `dlclist.xml` support. These are loader/package capabilities only. They do not establish that arbitrary PC `.yft`, `.ydr` or `.ytd` assets can be copied unchanged into an Orbx package.

## Previously evaluated upstream project

The repository previously evaluated [GTAV Menu](https://github.com/RaringM/ps5-gtav-menu) and its vehicle conversion scripts as a possible source of ideas. Its published tooling uses a host-side Python/PowerShell toolchain and supporting libraries/templates; it is not a drop-in Android/Kotlin converter.

That research concerned a separate target profile and is **not evidence of compatibility with Orbx Engine v1.4**. Do not relabel another project's profile, templates, output files or validation results as Orbx-compatible.

## Integration requirements

1. Keep third-party code and its license notices intact if any component is ever imported or adapted.
2. Port or wrap complete, independently testable components; do not copy isolated functions with unresolved dependencies.
3. Require format documentation and known-good, authorized Orbx/PS4 reference assets before implementing target-specific serialization.
4. Validate geometry, vertex attributes, indices, skeletons, materials, shaders, textures and metadata independently before assembling a package.
5. Keep unsupported or unverified resources in inspection-only mode.
6. Never label generated output as PS4/Orbx-ready until target-specific structural validation and an in-game test both pass.

## Current status

The Android app currently supports archive intake/extraction, asset discovery, and partial read-only inspection of selected RPF7/RSC7/YFT/YTD structures. It includes a linear BC1 decoder primitive, but does not yet implement the full PS4 texture untile/rebuild path.

**PC-to-Orbx conversion, Orbx DLC/RPF assembly, and in-game validation remain unimplemented.** Synthetic unit tests validate constructed parser fixtures only; they are not proof of compatibility with real vehicle mods or Orbx.

## References

- [Orbx Engine v1.4](https://www.mediafire.com/file/gsiqvku2x06bo4n/Orbx+Engine+v1.4.7z/file) — user-provided target package; inspect its documentation and sample structure locally.
- [GTAV Menu upstream research project](https://github.com/RaringM/ps5-gtav-menu) — separate project, not an Orbx compatibility profile.
- [RPF7 archive format notes](https://blancodagoat.dev/gtav-rage-formats/rpf-archives/)
- [RSC7/YTD/YFT resource structure notes](https://blancodagoat.dev/gtav-rage-formats/resources/)
- [RPF7 parser implementation notes](https://github.com/Bobrokus/rpf7-docs)
- [RPF7 archive parsing source](https://github.com/Neodymium146/gta-toolkit)

Only inspect game files and assets you are authorized to use.
