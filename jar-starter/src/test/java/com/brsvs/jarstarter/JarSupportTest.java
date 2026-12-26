package com.brsvs.jarstarter;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

public class JarSupportTest {
    public static void main(String[] args) throws Exception {
        check(JarSupport.arguments("--name \"hello world\" '' C:\\apps\\demo").equals(List.of("--name", "hello world", "", "C:\\apps\\demo")), "quoted arguments");
        try { JarSupport.arguments("\"unclosed"); throw new AssertionError("unclosed quote accepted"); } catch (IllegalArgumentException expected) { }
        Path jar = Files.createTempFile("starter-test", ".jar");
        try {
            var manifest = new Manifest(); manifest.getMainAttributes().putValue("Manifest-Version", "1.0"); manifest.getMainAttributes().putValue("Main-Class", "Example");
            try (var out = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
                out.putNextEntry(new JarEntry("Example.class"));
                var data = new DataOutputStream(out); data.writeInt(0xCAFEBABE); data.writeShort(0); data.writeShort(61); out.closeEntry();
                out.putNextEntry(new JarEntry("META-INF/versions/21/Example.class"));
                data.writeInt(0xCAFEBABE); data.writeShort(0); data.writeShort(65); out.closeEntry();
            }
            check(JarSupport.inspect(jar) == 17, "class version and multi-release filtering");
            try (var out = new JarOutputStream(Files.newOutputStream(jar))) { }
            try { JarSupport.inspect(jar); throw new AssertionError("non-executable accepted"); } catch (IOException expected) { }
        } finally { Files.deleteIfExists(jar); }
        var runtime = JarSupport.probe(Path.of(System.getProperty("java.home"), "bin", JarSupport.javaName()));
        check(runtime.version() == Runtime.version().feature(), "runtime detection");
        check(!JarSupport.discover().isEmpty(), "runtime discovery");
        var local17 = new JarSupport.Runtime(Path.of("java/jdk-17/bin/java").toAbsolutePath(), 17);
        var local21 = new JarSupport.Runtime(Path.of("java/jdk-21/bin/java").toAbsolutePath(), 21);
        var system11 = new JarSupport.Runtime(Path.of("java-other/jdk-11/bin/java").toAbsolutePath(), 11);
        var system25 = new JarSupport.Runtime(Path.of("system/jdk-25/bin/java").toAbsolutePath(), 25);
        var available = List.of(system11, local21, local17, system25);
        check(JarSupport.selectRuntime(available, 11).orElseThrow().equals(local17), "lowest compatible local Java");
        check(JarSupport.selectRuntime(available, 18).orElseThrow().equals(local21), "skip incompatible local Java");
        check(JarSupport.selectRuntime(available, 22).orElseThrow().equals(system25), "system fallback");
        check(JarSupport.selectRuntime(available, 26).isEmpty(), "no compatible Java");
        Path javaFolder = Files.createTempDirectory("starter-java-folder-");
        try {
            Path direct = javaFolder.resolve("bin").resolve(JarSupport.javaName());
            Path nested = javaFolder.resolve("vendor/jdk-17/bin").resolve(JarSupport.javaName());
            Files.createDirectories(direct.getParent()); Files.createFile(direct);
            Files.createDirectories(nested.getParent()); Files.createFile(nested);
            Files.createFile(javaFolder.resolve(JarSupport.javaName()));
            var candidates = new LinkedHashSet<Path>();
            JarSupport.scanJavaFolder(javaFolder, candidates);
            JarSupport.scanJavaFolder(javaFolder.resolve("missing"), candidates);
            check(candidates.equals(Set.of(direct, nested)), "direct and nested Java installations, bin filtering, absent folder");
        } finally {
            try (var paths = Files.walk(javaFolder)) {
                for (var file : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
        System.out.println("PASS: arguments, validation, class version, multi-release, runtime probe/discovery");
    }
    private static void check(boolean condition, String name) { if (!condition) throw new AssertionError(name); }
}
