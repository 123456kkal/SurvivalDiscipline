package dev.survivaldiscipline.runtime;

import java.io.IOException;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runtime class injected into the Minecraft client JAR.
 * Deliberately uses reflection so this helper has no compile-time Minecraft dependency.
 */
public final class CreativeModeGuard {
    private static final AtomicBoolean TRIGGERED = new AtomicBoolean(false);
    private CreativeModeGuard() {}

    public static void onGameModeChange(Object player, Object gameType) {
        if (player == null || gameType == null || !"CREATIVE".equalsIgnoreCase(String.valueOf(gameType))) return;
        try {
            Object server = invokeNoArg(player, "getServer");
            if (server == null) return;
            Object single = invokeNoArg(server, "isSingleplayer");
            if (!(single instanceof Boolean b) || !b) return;

            Path world = resolveWorldDirectory(server);
            if (world == null || !Files.isDirectory(world)) return;
            if (!TRIGGERED.compareAndSet(false, true)) return;

            Path marker = world.resolve(".survival-discipline-violation");
            Files.writeString(marker, "creative-mode violation\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            System.err.println("[SurvivalDiscipline] CREATIVE detected in singleplayer. World scheduled for deletion: " + world);

            Thread cleanup = new Thread(() -> deleteAfterShutdown(server, world), "SurvivalDiscipline-WorldDeletion");
            cleanup.setDaemon(true);
            cleanup.start();
        } catch (Throwable t) {
            System.err.println("[SurvivalDiscipline] Detection failed safely; no world was deleted: " + t);
        }
    }

    private static void deleteAfterShutdown(Object server, Path world) {
        try {
            // Wait until the integrated server reports stopped; do not delete an active world.
            long deadline = System.currentTimeMillis() + 10 * 60_000L;
            while (System.currentTimeMillis() < deadline) {
                Object stopped = invokeNoArg(server, "isStopped");
                if (Boolean.TRUE.equals(stopped)) break;
                Thread.sleep(500L);
            }
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    Thread.sleep(1500L);
                    deleteTree(world);
                    System.err.println("[SurvivalDiscipline] World deleted: " + world);
                } catch (Throwable e) {
                    System.err.println("[SurvivalDiscipline] World deletion failed; marker retained: " + e);
                }
            }, "SurvivalDiscipline-DeleteOnExit"));
            // If server is already stopped, request normal process exit path only via JVM shutdown.
        } catch (Throwable t) {
            System.err.println("[SurvivalDiscipline] Could not schedule deletion: " + t);
        }
    }

    private static Path resolveWorldDirectory(Object server) throws Exception {
        // Mojang-mapped server API: getWorldPath(LevelResource.ROOT).
        ClassLoader cl = server.getClass().getClassLoader();
        Class<?> lr = Class.forName("net.minecraft.world.level.storage.LevelResource", false, cl);
        Object root = null;
        for (Field f : lr.getFields()) {
            if (f.getName().equals("ROOT")) { root = f.get(null); break; }
        }
        if (root == null) for (Field f : lr.getDeclaredFields()) {
            if (f.getName().equals("ROOT")) { f.setAccessible(true); root = f.get(null); break; }
        }
        if (root == null) throw new NoSuchFieldException("LevelResource.ROOT");
        for (Method m : server.getClass().getMethods()) {
            if (m.getName().equals("getWorldPath") && m.getParameterCount() == 1) {
                Object result = m.invoke(server, root);
                if (result instanceof Path p) return p.toAbsolutePath().normalize();
            }
        }
        throw new NoSuchMethodException("getWorldPath(LevelResource)");
    }

    private static Object invokeNoArg(Object target, String name) throws Exception {
        for (Method m : target.getClass().getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == 0) return m.invoke(target);
        }
        throw new NoSuchMethodException(name);
    }

    private static void deleteTree(Path root) throws IOException {
        Path normalized = root.toAbsolutePath().normalize();
        if (!Files.isDirectory(normalized) || normalized.getParent() == null)
            throw new IOException("Refusing unsafe deletion path: " + normalized);
        try (var walk = Files.walk(normalized)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }
}
