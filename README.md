# LAN Persist

**开着的局域网存档，在你退出后继续运行；你随时能回到它。**

一个 Minecraft **26.3 Fabric** 客户端 mod。原版"对局域网开放"的流程一行没改，只是多了三件事：
让主机离开世界时服务器继续跑、在标题界面显示一个能看状态的入口、让你点存档或服务器列表就能回到这个
还在运行的存档。

## 功能

- **退出但保持服务器运行**：暂停菜单里多一个按钮（只在已对局域网开放时出现）。点了你回到标题界面，
  局域网服务器继续运行，朋友不受影响。
- **标题界面状态 Chip**：左下角一个小绿点 + 端口号。点它切到状态页（和"设置"一样的半透明背景），
  显示世界名、端口、在线人数，并有"停止运行"按钮。
- **三种方式回到存档**：点单人游戏列表里的这个世界、点多人游戏列表里这个局域网服务器、或直接连接
  `127.0.0.1:端口`。回来时自动恢复**主机身份和 OP**，背包、位置、权限都还在。

## 环境要求

| 项目 | 要求 |
| --- | --- |
| Minecraft | 26.3 |
| 模组加载器 | Fabric Loader ≥ 0.19.0 |
| Java | 25 |

**只有主机需要装。** 这个 mod 完全是客户端行为，不给世界添加任何内容，朋友用原版客户端即可加入；
他们只需要和你同一游戏版本、同一套整合包 mod（联机本身的常规要求）。

## 安装

把 `lanpersist-<version>.jar` 放进 `.minecraft/mods/`（整合包的话放进对应版本的 `mods/`）。
需要 Fabric API 吗？**不需要**。

## 用法

1. 进存档，按原版方式开局域网：暂停菜单 → 世界选项 → 局域网 开 → 应用。
2. 暂停菜单里，"保存并回到标题画面"下面会出现 **"退出但保持服务器运行"**，点它。
3. 回到标题界面，左下角出现绿点 Chip；朋友继续在线。
4. 想回来：点存档 / 点服务器列表里的这个服务器 / 直连端口。
5. 想停服：Chip → 停止运行，或者直接关游戏（都会先存档再停服）。

## 需要知道的

- **没人在线时世界会暂停**，这是原版局域网的行为，有人加入自动恢复。
- **回连后再次"保存并退出"不会停服**，只是回到后台运行（这就是本 mod 的用途）。要真正停止请用 Chip。
- 服务器运行期间去打开**另一个**世界会先弹确认，并先停掉当前局域网服务器——同时跑两个内置服务器会让
  Xaero 之类的 mod 直接崩溃。
- **主机回连后会自动获得 OP**，这样你才能改局域网设置；OP 会写入存档的 `ops.json`。不想要就在游戏里
  `/deop 你的名字`（下次回连会再给一次）。
- 只做了 26.3。别的版本不保证能用。

## 工作原理

| Mixin | 作用 |
| --- | --- |
| `MinecraftMixin` | 点按钮后，在原版 `disconnect` 开头把内置服务器交给 mod 保管，原版只清理客户端，不会停服 |
| `ServerCommonPacketListenerImplMixin` | 26.3 在"单人世界主人登出"时会自己停服；只在我们要求保持运行时跳过 |
| `WorldOpenFlowsMixin` / `ConnectScreenMixin` | 点存档、点自己的局域网服务器时改为回连 |
| `MinecraftAccessor` | 回连时把本地连接和服务器引用交还客户端，恢复主机身份 |
| `PauseScreenMixin` / `TitleScreenMixin` / `LanChipButton` | 暂停菜单按钮、标题界面 Chip、状态页 |
| `DirectoryLockMixin` | 让单人选世界列表不把运行中的世界丢掉（见下） |
| `CarpetServerMixin` + `CarpetCompat` | 可选，装了 Carpet 时使用 |

几个不那么直观的点：

- **回连走内存通道**，不是 TCP 回环。走回环时服务器端的 mod 会把你当成远程客户端，Carpet、
  Forge Config API Port、ViaVersion 等都会在这个场景下报错；内存通道就是原版单人进存档的那条路。
- **世界不会从列表消失**：原版 `LevelStorageSource.loadLevelSummaries` 对每个世界调用
  `DirectoryLock.isLocked`，同进程已持有该锁时会抛 `OverlappingFileLockException`，原版捕获后
  直接把这个世界从结果里丢掉。`DirectoryLockMixin` 对运行中的世界返回"未锁定"，条目就正常显示。
- **Carpet 的服务端状态会被重建**：Carpet 认为"客户端断开 = 服务器关闭"就清掉自己的脚本服务器，
  这在原版永远成立。服务器留存时 mod 会在脱离后（1/3/8/15 秒各一次）以及每次回连前检查并重建，
  这样你自己回连、或者朋友在你离开期间加入都不会撞上空指针。

## 构建

需要 JDK 25（Fabric Loom 之类的工具链都不需要，26.3 的 jar 未混淆，直接 javac）：

```powershell
# 默认从 G:\Minecraft\.minecraft 读取 26.3-Fabric 0.20.1
.\build.ps1

# 其他位置
.\build.ps1 -GameRoot 'C:\Users\me\AppData\Roaming\.minecraft' -ProfileDirName '26.3-Fabric 0.20.1' -JdkHome 'C:\Java\jdk-25'
```

JDK 放在 `tools\jdk-*` 下会被自动找到。若能在已安装的版本里找到 `fabric-carpet-*.jar`，会一并编译
Carpet 兼容补丁；找不到就跳过（mod 本体仍可用）。

## 自动化测试

`run-selftest.ps1` 会在一个独立的游戏目录里启动真实客户端，自动跑完整流程（原版退出照旧停服 →
开局域网 → 脱离 → Chip 与状态页 → 三条回连路径 → 再次离开 → 停止并存档），结果写进
`testgame\selftest-report.txt`。

```powershell
.\run-selftest.ps1                                        # 原版环境
.\run-selftest.ps1 -Profile 'XPlus PerioTable Modpack (Fabric)' -UseProfileMods -World '新的世界'   # 整合包
```

自测用的 `lanpersist-selftest-*.jar` **不要**装进正常游戏。

## License

[MIT](LICENSE)

---

## English summary

A client-side Fabric mod for Minecraft 26.3 that keeps an already published LAN world alive after the
host leaves. The vanilla "Open to LAN" flow is untouched; the mod only adds a *Quit & Keep Server
Running* button while LAN is open, a status chip on the title screen, and rejoin support (singleplayer
list, multiplayer list, or direct connect) that hands the host role and operator permissions back.
Only the host needs the mod.
