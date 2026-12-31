# Survival Discipline — Fabric 26.4

真正的 Fabric 客户端模组，目标环境：Minecraft 26.4、Fabric Loader 0.20.1、Java 25。

## 功能

- 仅监控集成单人世界，不对多人服务器生效。
- 检测单人世界玩家成功切换到创造模式。
- 触发后请求集成服务器正常停止。
- 服务器退出后递归删除当前世界存档目录。
- 不扫描、不删除其他世界。

## 安装

1. 使用 Minecraft 26.4 和 Fabric Loader 0.20.1。
2. 安装 Fabric API（本模组本身不依赖 Fabric API）。
3. 将构建产物 `survival-discipline-1.0.0.jar` 放入游戏的 `mods` 目录。
4. 删除旧的 `SurvivalDiscipline-patcher` JAR；它是旧版注入器，不是本模组。

## 极其重要：永久删除行为

**进入创造模式会导致当前单人世界被永久删除，不会弹出确认框，也没有撤销功能。** 请只在专门创建的测试世界中验证。正式使用前备份所有重要存档。

删除在集成服务器停止并完成正常关闭流程后执行，避免服务器仍在写入时直接删除目录。若游戏进程被系统强制杀死、设备断电或发生崩溃，Java 代码无法保证清理回调一定执行；因此“永久删除”不是防取证或防恢复机制。玩家仍可能通过备份、文件管理器或替换客户端绕过本地规则。

## 构建

仓库启用了 GitHub Actions。推送到 main 或手动运行 Actions 的 Build workflow 后，会构建并上传 `SurvivalDiscipline-Fabric-26.4` artifact。

本地构建命令：

```sh
./gradlew clean build
```

需要 JDK 25 和 Gradle 9.8（仓库的 gradlew 引导脚本会下载 Gradle 9.8）。

## 实现说明

Mixin 在 `ServerPlayer#setGameMode(GameType)` 成功设置为 `CREATIVE` 时标记当前集成世界；`MinecraftServer#runServer` 返回时执行存档目录清理。路径必须是有效世界目录且包含 `level.dat`，不会按猜测路径删除目录。
