package dev.survivaldiscipline.patcher;

import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;

public final class PatcherMain {
    private static final String GUARD = "dev/survivaldiscipline/runtime/CreativeModeGuard";
    private static final String DEFAULT_CLASS = "net/minecraft/server/level/ServerPlayer";
    private static final String DEFAULT_METHOD = "setGameMode";
    private static final String GAME_TYPE = "net/minecraft/world/level/GameType";
    private static final String HOOK_DESC = "(Ljava/lang/Object;Ljava/lang/Object;)V";

    public static void main(String[] args) throws Exception {
        Map<String,String> opt = parse(args);
        if (opt.containsKey("--verify")) {
            verify(Path.of(opt.get("--verify")), opt.getOrDefault("--class", DEFAULT_CLASS),
                    opt.getOrDefault("--method", DEFAULT_METHOD));
            return;
        }
        if (!opt.containsKey("--input") || !opt.containsKey("--output")) {
            usage(); System.exit(2);
        }
        Path input = Path.of(opt.get("--input"));
        Path output = Path.of(opt.get("--output"));
        String targetClass = opt.getOrDefault("--class", DEFAULT_CLASS).replace('.', '/');
        String targetMethod = opt.getOrDefault("--method", DEFAULT_METHOD);
        if (!Files.isRegularFile(input)) throw new FileNotFoundException(input.toString());
        if (Files.exists(output)) throw new FileAlreadyExistsException(output.toString());

        Path parent = output.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temp = output.resolveSibling(output.getFileName() + ".tmp");
        boolean foundClass = false, patched = false, guardPresent = false;
        try (JarFile jar = new JarFile(input.toFile());
             JarOutputStream out = new JarOutputStream(Files.newOutputStream(temp))) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry e = entries.nextElement();
                byte[] data;
                try (InputStream in = jar.getInputStream(e)) { data = in.readAllBytes(); }
                if (e.getName().equals(GUARD + ".class")) guardPresent = true;
                if (e.getName().equals(targetClass + ".class")) {
                    foundClass = true;
                    PatchResult r = patchClass(data, targetMethod);
                    data = r.bytes;
                    patched = r.patched;
                }
                JarEntry ne = new JarEntry(e.getName());
                ne.setTime(e.getTime());
                out.putNextEntry(ne);
                out.write(data);
                out.closeEntry();
            }
            if (!foundClass) throw new IllegalStateException("Target class not found: " + targetClass);
            if (!patched) throw new IllegalStateException("Target method not found or already patched: " + targetMethod);
            if (!guardPresent) {
                try (InputStream in = PatcherMain.class.getResourceAsStream("/dev/survivaldiscipline/runtime/CreativeModeGuard.class")) {
                    if (in == null) throw new FileNotFoundException("Bundled runtime/CreativeModeGuard.class missing");
                    JarEntry ge = new JarEntry(GUARD + ".class");
                    out.putNextEntry(ge); out.write(in.readAllBytes()); out.closeEntry();
                }
            }
        } catch (Throwable t) {
            Files.deleteIfExists(temp);
            throw t;
        }
        try { Files.move(temp, output, StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException e) { Files.move(temp, output); }
        System.out.println("PATCH_OK " + output + " sha256=" + sha256(output));
        System.out.println("NOTE: bytecode patch created; runtime behavior still requires in-game verification.");
    }

    private record PatchResult(byte[] bytes, boolean patched) {}
    private static PatchResult patchClass(byte[] bytes, String methodName) {
        ClassNode cn = new ClassNode();
        new ClassReader(bytes).accept(cn, 0);
        boolean changed = false;
        for (MethodNode m : cn.methods) {
            if (!m.name.equals(methodName) || (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) continue;
            Type mt = Type.getMethodType(m.desc);
            Type[] args = mt.getArgumentTypes();
            if (args.length != 1 || !args[0].getClassName().equals(GAME_TYPE.replace('/', '.'))) continue;
            boolean already = false;
            for (AbstractInsnNode n : m.instructions) {
                if (n instanceof MethodInsnNode mi && mi.owner.equals(GUARD) && mi.name.equals("onGameModeChange")) already = true;
            }
            if (already) continue;
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
            hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GUARD, "onGameModeChange", HOOK_DESC, false));
            m.instructions.insert(hook);
            changed = true;
        }
        if (!changed) return new PatchResult(bytes, false);
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cn.accept(cw);
        return new PatchResult(cw.toByteArray(), true);
    }

    private static void verify(Path jarPath, String className, String methodName) throws Exception {
        String internal = className.replace('.', '/');
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            if (jar.getJarEntry(GUARD + ".class") == null) throw new IllegalStateException("Guard class missing");
            JarEntry target = jar.getJarEntry(internal + ".class");
            if (target == null) throw new IllegalStateException("Target class missing");
            ClassNode cn = new ClassNode();
            try (InputStream in = jar.getInputStream(target)) { new ClassReader(in).accept(cn, 0); }
            for (MethodNode m : cn.methods) if (m.name.equals(methodName)) {
                for (AbstractInsnNode n : m.instructions)
                    if (n instanceof MethodInsnNode mi && mi.owner.equals(GUARD) && mi.name.equals("onGameModeChange")) {
                        System.out.println("VERIFY_OK: guard class and hook call found in " + internal + "." + methodName);
                        return;
                    }
            }
            throw new IllegalStateException("Hook call not found in target method");
        }
    }

    private static Map<String,String> parse(String[] args) {
        Map<String,String> m = new HashMap<>();
        for (int i=0;i<args.length;i++) {
            String k=args[i];
            if (k.equals("--verify")) { if (++i>=args.length) throw new IllegalArgumentException("Missing verify path"); m.put(k,args[i]); }
            else if (Set.of("--input","--output","--class","--method").contains(k)) {
                if (++i>=args.length) throw new IllegalArgumentException("Missing value for "+k);
                m.put(k,args[i]);
            } else throw new IllegalArgumentException("Unknown option: "+k);
        }
        return m;
    }
    private static String sha256(Path p) throws Exception {
        var md=java.security.MessageDigest.getInstance("SHA-256");
        try(InputStream in=Files.newInputStream(p)){ byte[] b=new byte[65536]; int n; while((n=in.read(b))>0)md.update(b,0,n);}
        return HexFormat.of().formatHex(md.digest());
    }
    private static void usage() {
        System.out.println("Usage: --input in.jar --output out.jar [--class internal/name] [--method name]");
        System.out.println("   or: --verify patched.jar [--class internal/name] [--method name]");
    }
}
