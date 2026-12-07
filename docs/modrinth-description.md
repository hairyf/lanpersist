# LAN Persist

Keep your LAN world running after you leave — and come back to it whenever you want.

LAN Persist adds one missing piece to vanilla singleplayer hosting: the ability to step away from a
world you have opened to LAN **without shutting it down for everyone**. The host goes back to the
title screen, the integrated server keeps running, and everyone else stays connected. Later, the host
rejoins through the singleplayer list, the multiplayer LAN entry, or a direct connection, and gets
the host role and operator permissions back.

The vanilla "Open to LAN" flow is untouched: nothing opens automatically, no port is forced, no
permission is changed.

**Only the host needs the mod.** It is purely client-side and adds no content to the world, so
friends can join with an unmodded client.

## Features

- **Quit & Keep Server Running** — an extra button in the pause menu, shown only while the world is
  open to LAN. You return to the title screen, the server keeps running, friends keep playing.
- **Status chip on the title screen** — a small green dot and the port in the bottom-left corner.
  Clicking it opens a status page with the world name, port, player count and a **Stop server**
  button, on the same dimmed background as the vanilla options screen.
- **Three ways back** — click the world in the singleplayer list, click the LAN entry in the
  multiplayer list, or connect to `127.0.0.1:<port>`. Your inventory, position and permissions are
  preserved, and you are the host again with operator permissions.
- **Stops cleanly** — stopping from the status page, or closing the game, saves the world and shuts
  the server down properly.

## Requirements

| | |
| --- | --- |
| Minecraft | 26.3 |
| Mod loader | Fabric Loader 0.19.0 or newer |
| Java | 25 |
| Fabric API | not required |

## Installation

1. Install Fabric Loader 0.19.0 or newer for Minecraft 26.3.
2. Drop the jar into your `mods` folder.
3. Launch the game. Friends do not need it installed.

## Usage

1. Open a world and open it to LAN the vanilla way: pause menu → World Options → LAN → Apply.
2. A **Quit & Keep Server Running** button appears under "Save and Quit to Title".
3. Click it. You are back at the title screen and the green chip appears in the bottom-left corner.
4. To come back: click the world in the singleplayer list, click the LAN server in the multiplayer
   list, or connect to the port directly.
5. To stop the server: chip → **Stop server**, or close the game.

## Things you should know

- **The world pauses while nobody is online.** That is vanilla LAN behaviour; it resumes as soon as
  someone joins.
- **Quitting again after rejoining does not stop the server.** It goes back to running in the
  background, which is the point of this mod. Use the chip to stop it for real.
- **Opening a different world** while the server is running asks for confirmation first and stops the
  running server, because two integrated servers at once makes mods such as Xaero's crash.
- **The host is granted operator permissions on rejoining**, so LAN settings, game mode and commands
  can be changed again. This is written to the world's `ops.json`; use `/deop <name>` if you do not
  want that (it is granted again on the next rejoin).
- Only Minecraft 26.3 is supported.

## How it works (for the curious)

- Rejoining uses the in-process memory channel, exactly the path vanilla uses to connect the host to
  a freshly started singleplayer world — not a TCP loopback connection. Over loopback, server-side
  mods treat the host as a remote client, and Carpet, Forge Config API Port and ViaVersion all fail
  in that scenario.
- Minecraft 26.3 stops the integrated server when the singleplayer owner logs out. LAN Persist skips
  that rule only while it is intentionally keeping the server alive.
- The singleplayer world list used to drop the running world: vanilla calls `DirectoryLock.isLocked`
  for every world, and when the same process already holds the lock it throws
  `OverlappingFileLockException`, which vanilla handles by discarding the world. LAN Persist reports
  the running world as unlocked and handles the click itself.
- Carpet treats "the client disconnected" as "the server closed" and clears its server-side script
  server. LAN Persist rebuilds it after detaching and before every rejoin, so neither the host nor a
  friend joining while the host is away hits a null pointer.

## License

MIT.
