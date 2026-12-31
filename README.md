# Survival Discipline — Fabric 26.4

真正的 Fabric 客户端模组，目标环境：Minecraft 26.4、Fabric Loader 0.20.1、Java 25。

## 功能与判定规则

- 仅监控集成单人世界，不对多人服务器生效。
- 在世界数据加载完成后，读取并记录该世界的初始默认游戏模式。
- **初始默认模式为创造：整个世界会话永久豁免，不会因创造 → 生存 → 创造而触发删除。**
- 初始默认模式为生存、冒险或旁观：之后玩家成功切换到创造模式时触发删除。
- 触发后请求集成服务器正常停止；服务器退出后递归删除当前世界存档目录。
- 不扫描、不删除其他世界。

## 安装

1. 使用 Minecraft 26.4 和 Fabric Loader 0.20.1。
2. 将构建产物 `survival-discipline-1.0.0.jar` 放入游戏的 `mods` 目录。
3. 删除旧的 `SurvivalDiscipline-patcher` JAR；它是旧版注入器，不是真正的 Fabric 模组。

本模组不依赖 Fabric API。

## 极其重要：永久删除行为

**对于初始默认模式不是创造的单人世界，成功切换到创造模式会导致当前世界被永久删除，不会弹出确认框，也没有撤销功能。** 请只在专门创建的测试世界中验证。正式使用前备份所有重要存档。

删除在集成服务器停止并完成正常关闭流程后执行，避免服务器仍在写入时直接删除目录。若游戏进程被系统强制杀死、设备断电或发生崩溃，Java 代码无法保证清理回调一定执行；因此“永久删除”不是防取证或防恢复机制。玩家仍可能通过备份、文件管理器或替换客户端绕过本地规则。

## 构建

仓库启用了 GitHub Actions。推送到 main 或手动运行 Actions 的 Build workflow 后，会构建并上传 `SurvivalDiscipline-Fabric-26.4` artifact。

本地构建命令：

```sh
./gradlew clean build
```

需要 JDK 25 和 Gradle 9.8（仓库的 gradlew 引导脚本会下载 Gradle 9.8）。

## 实现说明

Mixin 在 `MinecraftServer#loadLevel` 返回后记录初始默认游戏模式；`ServerPlayer#setGameMode(GameType)` 成功设置为 `CREATIVE` 时，仅对初始默认模式非创造的集成世界标记待删除并请求正常停止；`MinecraftServer#runServer` 返回时执行存档目录清理。路径必须是有效世界目录且包含 `level.dat`，不会按猜测路径删除目录。

**注意：当前仓库构建的是运行时 Fabric 模组，不会永久修改原版 Minecraft JAR。** 若要删除模组后仍生效，需要额外开发独立的原版 JAR 离线补丁器，并针对实际使用的原版 JAR 版本进行验证。
