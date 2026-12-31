package dev.survivaldiscipline;

import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class SurvivalDiscipline {
    private static final Logger LOGGER = LoggerFactory.getLogger("SurvivalDiscipline");
    private static final Set<Path> ELIGIBLE_WORLDS = ConcurrentHashMap.newKeySet();
    private static final Set<Path> WORLDS_TO_DELETE = ConcurrentHashMap.newKeySet();

    private SurvivalDiscipline() {
    }

    /**
     * Snapshot the world's configured default mode after level data has loaded.
     * A world whose original default mode is Creative is permanently exempt for
     * this server session, even if the player later switches away and back.
     */
    public static void captureInitialWorldMode(MinecraftServer server) {
        if (!(server instanceof IntegratedServer)) {
            return;
        }

        Path world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        if (!isValidWorldDirectory(world)) {
            LOGGER.warn("未能验证单人世界目录，暂不启用创造模式惩罚：{}", world);
            return;
        }

        if (server.getDefaultGameType() == GameType.CREATIVE) {
            ELIGIBLE_WORLDS.remove(world);
            LOGGER.info("当前世界初始默认模式为创造，已永久豁免本次运行中的创造模式检测：{}", world);
        } else {
            ELIGIBLE_WORLDS.add(world);
            LOGGER.info("当前世界初始默认模式不是创造，已启用创造模式检测：{}", world);
        }
    }

    /**
     * Called only after ServerPlayer#setGameMode successfully changes the mode.
     * The IntegratedServer type check excludes dedicated multiplayer servers.
     */
    public static void punishCreativeMode(MinecraftServer server) {
        if (!(server instanceof IntegratedServer)) {
            return;
        }

        Path world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        if (!ELIGIBLE_WORLDS.contains(world)) {
            return;
        }

        if (!isValidWorldDirectory(world)) {
            LOGGER.error("拒绝删除：当前世界路径未通过安全检查：{}", world);
            return;
        }

        if (WORLDS_TO_DELETE.add(world)) {
            LOGGER.error("检测到符合条件的单人世界切换到创造模式。世界将在服务器正常关闭后永久删除：{}", world);
            server.halt(false);
        }
    }

    /**
     * Invoked at the tail of MinecraftServer#runServer, after normal shutdown.
     */
    public static void deleteFlaggedWorldAfterShutdown(MinecraftServer server) {
        if (!(server instanceof IntegratedServer)) {
            return;
        }

        Path world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        if (!WORLDS_TO_DELETE.remove(world)) {
            return;
        }

        if (!isValidWorldDirectory(world)) {
            LOGGER.error("拒绝删除：服务器关闭后世界路径未通过安全检查：{}", world);
            return;
        }

        try {
            Files.walkFileTree(world, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
                    if (error != null) {
                        throw error;
                    }
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
            LOGGER.error("Survival Discipline：当前单人世界存档已永久删除：{}", world);
        } catch (IOException exception) {
            LOGGER.error("删除单人世界存档失败：{}", world, exception);
        } finally {
            ELIGIBLE_WORLDS.remove(world);
        }
    }

    private static boolean isValidWorldDirectory(Path world) {
        if (world == null || world.getParent() == null || world.getFileName() == null) {
            return false;
        }
        if (!Files.isDirectory(world, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(world)) {
            return false;
        }
        return Files.isRegularFile(world.resolve("level.dat"), LinkOption.NOFOLLOW_LINKS);
    }
}
