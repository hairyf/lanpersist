Your LAN world keeps running after you leave — and you can always come back to it.

**Requires** Minecraft 26.3 · Fabric Loader ≥ 0.19.0 · Java 25. **Only the host needs the mod.**

### Features
- **Quit & Keep Server Running** button in the pause menu, shown only while the world is open to LAN
- **Status chip** in the bottom-left of the title screen (green dot + port); it opens a status page with world name, port, player count and a stop button
- **Three ways back** to the running world: the singleplayer list, the multiplayer LAN entry, or a direct connection to `127.0.0.1:<port>`. You get the host role and operator permissions back, with inventory and position intact.

### Notes
- The vanilla "Open to LAN" flow is untouched: no automatic LAN, no forced port, no permission changes
- Rejoining uses the in-process memory channel (the same path vanilla uses for singleplayer), avoiding the loopback-TCP failures seen with Carpet, Forge Config API Port and ViaVersion
- Carpet support: its server-side script server is rebuilt while the LAN server keeps running
- Fixed: the running world no longer disappears from the singleplayer list (vanilla drops worlds whose lock check throws `OverlappingFileLockException`)
- Only the host needs this mod; friends can join with an unmodded client

Install: put `lanpersist-1.3.0.jar` into `mods`. Fabric API is not required.

---

开着的局域网存档，在你退出后继续运行；随时能从存档列表或服务器列表回到它。

**需要**：Minecraft 26.3 · Fabric Loader ≥ 0.19.0 · Java 25 · **只有主机需要装**。

### 功能
- 暂停菜单新增 **“退出但保持服务器运行”**（仅在已对局域网开放时出现）
- 标题界面左下角 **状态 Chip**（绿点 + 端口），点开是状态页：世界名、端口、在线人数、停止运行
- **三种方式回到存档**：单人列表点该存档 / 多人列表点该局域网服务器 / 直连 `127.0.0.1:端口`，回来时自动恢复主机身份与 OP，背包和位置不变

### 说明
- 原版局域网流程完全不变：不自动开局域网、不强制端口、不改权限
- 回连走内存通道（等同原版单人进存档），避免 TCP 回环在 Carpet / Forge Config API Port / ViaVersion 下报错
- 兼容 Carpet：服务器留存期间会重建其被清空的脚本服务器
- 修复运行中的世界从单人列表消失的问题（原版锁检测抛 `OverlappingFileLockException` 后丢弃该世界）
- 只有主机需要装，朋友用原版客户端即可加入

安装：把 `lanpersist-1.3.0.jar` 放进 `mods`。不需要 Fabric API。
