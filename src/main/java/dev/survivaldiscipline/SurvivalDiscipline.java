package dev.survivaldiscipline;

import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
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
    private static final Set<Path> WORLDS_TO_DELETE = ConcurrentHashMap.newKeySet();

    private SurvivalDiscipline() {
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
        if (!isValidWorldDirectory(world)) {
            LOGGER.error("拒绝删除：当前世界路径未通过安全检查：{}", world);
            return;
        }

        if (WORLDS_TO_DELETE.add(world)) {
            LOGGER.error("检测到单人世界切换到创造模式。世界将在服务器正常关闭后永久删除：{}", world);
            // Ask the integrated server to stop cleanly. The deletion itself is
            // deferred until runServer has returned and world files are closed.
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
