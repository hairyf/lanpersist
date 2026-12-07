# LAN Persist

**Your LAN world keeps running after you leave — and you can always come back to it.**

A client-side **Minecraft 26.3 Fabric** mod. The vanilla "Open to LAN" flow is untouched; the mod adds
three things: the host can leave while the server keeps running, the title screen shows a status chip,
and clicking the world in the singleplayer list (or the server in the multiplayer list) rejoins the
server that is still running.

**中文文档：[README.cn.md](README.cn.md)**

## Features

- **Quit & Keep Server Running** — one extra button in the pause menu, only shown while the world is
  open to LAN. Click it and you return to the title screen; the LAN server keeps running and your
  friends stay connected.
- **Status chip on the title screen** — a small green dot plus the port in the bottom-left corner.
  Clicking it opens a status page (same dimmed background as the vanilla options screen) with the
  world name, port, player count and a **Stop server** button.
- **Three ways back** — click the world in the singleplayer list, click the LAN entry in the
  multiplayer list, or connect to `127.0.0.1:<port>` directly. When you come back you are the host
  again and get operator permissions, with your inventory and position intact.

## Requirements

| | |
| --- | --- |
| Minecraft | 26.3 |
| Mod loader | Fabric Loader ≥ 0.19.0 |
| Java | 25 |

**Only the host needs the mod.** It is purely client-side and adds nothing to the world, so friends
can join with an unmodded client. They only need the same Minecraft version and the same set of mods
as the world — the usual requirements for playing together.

## Install

Drop `lanpersist-<version>.jar` into `.minecraft/mods/` (or the `mods` folder of the pack you play).
Fabric API is **not** required.

## Usage

1. Open a world and open it to LAN the vanilla way: pause menu → World Options → LAN → Apply.
2. A **Quit & Keep Server Running** button appears under "Save and Quit to Title" in the pause menu.
3. You are back at the title screen and the green chip appears in the bottom-left corner; friends
   stay online.
4. To come back: click the world in the singleplayer list, click the LAN server in the multiplayer
   list, or connect to the port directly.
5. To stop the server: chip → Stop server, or just close the game (both save and stop the server).

## Good to know

- **The world pauses while nobody is online**, which is vanilla LAN behaviour. It resumes as soon as
  someone joins.
- **Quitting again after rejoining does not stop the server**, it just goes back to running in the
  background — that is the point of this mod. Use the chip to stop it for real.
- Opening a **different** world while the server is running asks for confirmation first and stops the
  running server, because two integrated servers at once makes mods such as Xaero's crash.
- **The host is granted operator permissions on rejoining** so LAN settings, game mode and commands
  can be changed again. This is written to the world's `ops.json`; use `/deop <name>` if you do not
  want it (it is granted again on the next rejoin).
- Only 26.3 is supported.

## How it works

| Mixin | Purpose |
| --- | --- |
| `MinecraftMixin` | Intercepts the vanilla `disconnect` at HEAD and takes over the integrated server, so vanilla only tears down the client and never halts the server |
| `ServerCommonPacketListenerImplMixin` | 26.3 stops the integrated server when the singleplayer owner logs out; skipped only while we keep the server running |
| `WorldOpenFlowsMixin` / `ConnectScreenMixin` | Redirect clicking the world / your own LAN server to the rejoin path |
| `MinecraftAccessor` | Hands the local connection and the server reference back to the client on rejoin, restoring the host role |
| `PauseScreenMixin` / `TitleScreenMixin` / `LanChipButton` / `LanStatusScreen` | Pause menu button, title screen chip, status page |
| `DirectoryLockMixin` | Keeps the running world in the singleplayer list (see below) |
| `CarpetServerMixin` + `CarpetCompat` | Optional, only when Carpet is installed |

The less obvious parts:

- **Rejoining uses the in-process memory channel**, not a TCP loopback connection. Over loopback the
  server-side mods treat the host as a remote client, and Carpet, Forge Config API Port and
  ViaVersion all fail in that scenario. The memory channel is exactly how vanilla connects the host
  to a freshly started singleplayer world.
- **The world no longer disappears from the list.** Vanilla `LevelStorageSource.loadLevelSummaries`
  calls `DirectoryLock.isLocked` for every world; while the same process already holds that lock the
  call throws `OverlappingFileLockException`, and vanilla catches it returning `null`, which drops
  the world from the list. `DirectoryLockMixin` reports the running world as unlocked so the entry
  renders normally, and the click is handled by `WorldOpenFlowsMixin` instead.
- **Carpet's server state is rebuilt.** Carpet treats "the client disconnected" as "the server
  closed" and clears its script server, which is always correct in vanilla. While our server keeps
  running, the mod checks and rebuilds it after detaching (at 1, 3, 8 and 15 seconds) and again
  before every rejoin, so neither your own rejoin nor a friend joining while you are away hits the
  null pointer.

## Build

Needs JDK 25. No build tool (no Loom/Gradle) is required: the 26.3 jar is unobfuscated, so the mod is
compiled with plain `javac` against the installed game jar.

```powershell
# defaults to G:\Minecraft\.minecraft and the profile "26.3-Fabric 0.20.1"
.\build.ps1

# somewhere else
.\build.ps1 -GameRoot 'C:\Users\me\AppData\Roaming\.minecraft' -ProfileDirName '26.3-Fabric 0.20.1' -JdkHome 'C:\Java\jdk-25'
```

A JDK placed under `tools\jdk-*` is picked up automatically. If a `fabric-carpet-*.jar` is found in an
installed profile, the Carpet compatibility mixin is compiled and shipped too; otherwise it is skipped
and the mod still works.

## Automated test

`run-selftest.ps1` starts a real client in a throwaway game directory and drives the whole flow (vanilla
quit still stops the server → open to LAN → detach → chip and status page → all three rejoin paths →
leave again → stop and save). The result is written to `testgame\selftest-report.txt`.

```powershell
.\run-selftest.ps1                                        # vanilla environment
.\run-selftest.ps1 -Profile 'XPlus PerioTable Modpack (Fabric)' -UseProfileMods -World '新的世界'
```

The `lanpersist-selftest-*.jar` produced by the build is for this harness only — do not install it in a
normal game.

## License

[MIT](LICENSE)
