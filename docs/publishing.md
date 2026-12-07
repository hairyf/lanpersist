# Publishing notes

Copy-paste material for Modrinth and CurseForge, plus the exact fields each platform asks for.
Repository: <https://github.com/hairyf/lanpersist>

- Description body: [`docs/modrinth-description.md`](modrinth-description.md)
- Changelog / release notes: [`docs/release-notes-v1.3.0.md`](release-notes-v1.3.0.md)
- File to upload: `lanpersist-1.3.0.jar` (built by `build.ps1`, also attached to the GitHub release)

## Shared facts

| Field | Value |
| --- | --- |
| Project type | Mod |
| Name | LAN Persist |
| Summary | Keep your LAN world running after you leave, and rejoin it from the world or server list. Client-side; only the host needs it. |
| Environment | Client only (server not required, not supported) |
| Mod loader | Fabric |
| Minecraft version | 26.3 |
| Loader requirement | Fabric Loader ≥ 0.19.0 |
| Java | 25 |
| Dependencies | none (Fabric API not needed) |
| License | MIT |
| Source | https://github.com/hairyf/lanpersist |
| Issues | https://github.com/hairyf/lanpersist/issues |

## Modrinth

Create the project in the web UI first (the API has no project-creation endpoint), then upload the
version by hand or with a personal access token that has the *Create versions* scope.

| Field | Value |
| --- | --- |
| Project type | Mod |
| Slug | `lanpersist` |
| Summary (≤ 256 chars) | Keep your LAN world running after the host leaves. Rejoin from the world or server list with the host role back. Client-side; only the host needs it. |
| Categories | `utility` |
| Additional categories | `management` (optional, if you want it grouped with server tools) |
| Client side | Required |
| Server side | Unsupported |
| Game versions | 26.3 |
| Loaders | Fabric |
| License | MIT |
| Links | Source → the GitHub repo, Issues → the GitHub issues page |

Version fields for `1.3.0`:

| Field | Value |
| --- | --- |
| Version number | `1.3.0` |
| Name | LAN Persist 1.3.0 |
| Release channel | Release |
| Game versions | 26.3 |
| Loaders | Fabric |
| Changelog | contents of `docs/release-notes-v1.3.0.md` |
| File | `lanpersist-1.3.0.jar` |

Optional after publishing: set the project icon (a 128×128 PNG named as the mod icon) and add the
GitHub release as an external link.

## CurseForge

Upload through the web UI ("Upload File") or the CurseForge API with an API key.

| Field | Value |
| --- | --- |
| Project name | LAN Persist |
| Summary | Keep your LAN world running after you leave, and rejoin it from the world or server list. Client-side; only the host needs it. |
| Game | Minecraft |
| Category (primary) | Server Utility |
| Category (secondary) | Utility & QoL |
| Mod loader | Fabric |
| Game version | 26.3 |
| License | MIT |
| Environment | Client only |
| Links | Source and Issues → the GitHub repo |

File upload for `lanpersist-1.3.0.jar`:

| Field | Value |
| --- | --- |
| Release type | Release |
| Game version | 26.3 |
| Mod loader | Fabric |
| Changelog | contents of `docs/release-notes-v1.3.0.md` |
| Dependencies | none |

## Checklist before publishing

- [x] `README.md` in English, `README.cn.md` linked from it
- [x] MIT `LICENSE` present
- [x] Source builds from a clean checkout (`build.ps1` only needs a JDK 25 and an installed 26.3 jar)
- [x] Automated self-test passes (`run-selftest.ps1`, see `selftest-report.txt`)
- [x] Jar contains `fabric.mod.json`, both mixin configs and the language files
- [x] No decompiled Minecraft code, JDK or build output in the repository
- [ ] Project icon (128×128 PNG)
- [ ] Screenshots: pause menu button, title-screen chip, status page
- [ ] Modrinth / CurseForge project created and the jar uploaded

## Honest limitations to mention in the listing

- Verified end to end on vanilla 26.3 + Fabric; large modpacks were not verified by the author.
  Carpet compatibility exists and is exercised by a conditionally applied mixin, but should be
  treated as best effort.
- Only Minecraft 26.3 is supported.
- The world pauses while nobody is online (vanilla LAN behaviour).
