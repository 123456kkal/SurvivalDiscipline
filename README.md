# Survival Discipline — Minecraft 26.4

目标：把检测逻辑直接注入 Minecraft 客户端版本 JAR，不依赖 `mods/` 中的普通模组。
目标环境：Minecraft 26.4 / Fabric Loader 0.20.1 / Java 25。

## 当前实现边界

本项目提供可编译的 Java ASM 注入器、注入到游戏 JAR 的运行时守卫、校验器和构建脚本。
注入器会在 `net/minecraft/server/level/ServerPlayer#setGameMode` 的入口插入检测调用。
运行时守卫只处理集成单人世界；当目标游戏模式为 `CREATIVE` 时写入违规标记，并在 JVM 退出钩子中尝试删除该世界目录。

**重要：** 这是针对指定 26.4 客户端 JAR 字节码布局的源码工程。尚未在你的实际 26.4 JAR 和 Zalith Launcher 中执行端到端验证。不同 26.4 构建若改变类名、方法名或描述符，注入器会明确失败，不会静默输出“成功”。JVM 关闭钩子无法对断电、强制杀进程或系统崩溃提供绝对保证；也无法阻止用户替换整个版本 JAR、恢复备份或使用外部编辑器修改存档。不要把它视为防篡改/反作弊安全边界。

## 目录

- `patcher/`：ASM 9.8 JAR 注入器
- `runtime/`：注入目标 JAR 的纯反射运行时守卫（不依赖 Fabric API）
- `scripts/`：备份、注入、校验脚本

## 构建

需要 JDK 25 和 Gradle 9.8。

```bash
./gradlew clean build
```

## 注入

先备份你自己的目标 JAR。不要覆盖唯一原件。

```bash
java -jar patcher/build/libs/survival-discipline-patcher-1.0.0.jar \
  --input /path/to/26.4-client.jar \
  --output /path/to/26.4-client-survival-discipline.jar
```

默认目标：
- 类：`net/minecraft/server/level/ServerPlayer`
- 方法名：`setGameMode`
- 参数类型：`net/minecraft/world/level/GameType`
- 守卫类：`dev/survivaldiscipline/runtime/CreativeModeGuard`

如果官方/发行版 JAR 的类名不匹配，使用 `--class` / `--method` 调整；但守卫运行时仍要求传入玩家对象和 GameType 对象。

## 验证

```bash
java -jar patcher/build/libs/survival-discipline-patcher-1.0.0.jar \
  --verify /path/to/26.4-client-survival-discipline.jar
```

校验器检查守卫类是否存在，以及目标方法中是否存在注入调用。

## 行为说明

- 只对 `server.isSingleplayer() == true` 的集成服务器触发。
- 目标模式通过 GameType 的 `toString()` 比较 `CREATIVE`。
- 触发后在世界目录写入 `.survival-discipline-violation` 标记。
- JVM 退出钩子等待一段时间后递归删除世界目录。
- 删除失败时保留标记，下一次游戏启动时不会自动补删；需要人工检查标记并处理。
- 不会扫描或删除其他世界。
- 不干预多人服务器。

## 为什么不是“删模组也永远有效”

代码位于版本 JAR 中，删除普通 Mod 不会移除它；但任何本地客户端补丁都能被拥有文件访问权的人替换、反编译或绕过。要实现强制规则，需要由可信服务器控制存档，而不是由玩家控制的客户端执行。
