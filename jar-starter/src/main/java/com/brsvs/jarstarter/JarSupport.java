package com.brsvs.jarstarter;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.regex.Pattern;

final class JarSupport {
    record Runtime(Path executable, int version) {
        public String toString() { return "Java " + version + " — " + executable; }
    }

    static int inspect(Path path) throws IOException {
        int required = 0;
        try (var jar = new JarFile(path.toFile())) {
            if (jar.getManifest() == null || jar.getManifest().getMainAttributes().getValue("Main-Class") == null)
                throw new IOException("JAR manifestinde Main-Class bulunamadı. Bu dosya doğrudan çalıştırılamıyor.");
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (!entry.getName().endsWith(".class") || entry.getName().startsWith("META-INF/versions/")) continue;
                try (var in = new DataInputStream(jar.getInputStream(entry))) {
                    if (in.readInt() != 0xCAFEBABE) throw new IOException("Geçersiz class: " + entry.getName());
                    int minor = in.readUnsignedShort();
                    int major = in.readUnsignedShort();
                    if (minor == 65535) throw new IOException("Preview class içeriyor; bu ilk sürüm preview bytecode çalıştırmayı desteklemiyor.");
                    required = Math.max(required, major - 44);
                }
            }
        }
        return required;
    }

    static Runtime probe(Path executable) throws IOException, InterruptedException {
        var output = Files.createTempFile("jar-starter-java-", ".txt");
        try {
            var p = new ProcessBuilder(executable.toString(), "-version").redirectErrorStream(true).redirectOutput(output.toFile()).start();
            if (!p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)) { p.destroyForcibly(); throw new IOException("Java yanıt vermedi"); }
            var matcher = Pattern.compile("version\\s+\"(\\d+)(?:\\.(\\d+))?").matcher(Files.readString(output));
            if (p.exitValue() != 0 || !matcher.find()) throw new IOException("Java sürümü okunamadı: " + executable);
            int version = Integer.parseInt(matcher.group(1));
            if (version == 1) version = Integer.parseInt(matcher.group(2));
            return new Runtime(executable.toAbsolutePath().normalize(), version);
        } finally { Files.deleteIfExists(output); }
    }

    static String javaName() { return System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java"; }

    static void scanJavaFolder(Path root, Set<Path> candidates) {
        if (!Files.isDirectory(root)) return;
        try {
            Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption.class), 5, new SimpleFileVisitor<Path>() {
                public FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs) {
                    if (attrs.isRegularFile() && file.getFileName().toString().equalsIgnoreCase(javaName())
                            && file.getParent().getFileName().toString().equalsIgnoreCase("bin")) candidates.add(file);
                    return FileVisitResult.CONTINUE;
                }
                public FileVisitResult visitFileFailed(Path file, IOException error) { return FileVisitResult.CONTINUE; }
                public FileVisitResult postVisitDirectory(Path directory, IOException error) { return FileVisitResult.CONTINUE; }
            });
        } catch (IOException | SecurityException ignored) { }
    }

    static final Path LOCAL_JAVA = Path.of("java").toAbsolutePath().normalize();

    static Optional<Runtime> selectRuntime(List<Runtime> available, int minimum) {
        return available.stream().filter(r -> r.version() >= minimum)
                .min(Comparator.comparing((Runtime r) -> !r.executable().startsWith(LOCAL_JAVA))
                        .thenComparingInt(Runtime::version));
    }

    static List<Runtime> discover() {
        var paths = new LinkedHashSet<Path>();
        paths.add(Path.of(System.getProperty("java.home"), "bin", javaName()));
        scanJavaFolder(LOCAL_JAVA, paths);
        for (String env : List.of("JAVA_HOME", "JDK_HOME")) {
            String home = System.getenv(env);
            if (home != null && !home.isBlank()) paths.add(Path.of(home, "bin", javaName()));
        }
        String path = System.getenv("PATH");
        if (path != null) for (String dir : path.split(Pattern.quote(File.pathSeparator))) {
            try { paths.add(Path.of(dir, javaName())); } catch (InvalidPathException ignored) { }
        }
        var roots = new ArrayList<Path>(List.of(Path.of("/usr/lib/jvm"), Path.of(System.getProperty("user.home"), ".jdks")));
        String programFiles = System.getenv("ProgramFiles");
        if (programFiles != null) for (String vendor : List.of("Java", "Eclipse Adoptium", "Microsoft", "Amazon Corretto")) roots.add(Path.of(programFiles, vendor));
        for (var root : roots) if (Files.isDirectory(root)) {
            try (var dirs = Files.list(root)) { dirs.filter(Files::isDirectory).forEach(d -> paths.add(d.resolve("bin").resolve(javaName()))); }
            catch (IOException ignored) { }
        }
        if (System.getProperty("os.name").startsWith("Windows")) {
            // Limit scanning to Java-related folders directly under C:.
            scanJavaFolder(Path.of("C:\\Java"), paths);
            try (var folders = Files.list(Path.of("C:\\"))) {
                folders.filter(Files::isDirectory).filter(folder -> {
                    String name = folder.getFileName().toString().toLowerCase(Locale.ROOT);
                    return !name.equals("java") && (name.contains("java") || name.startsWith("jdk") || name.startsWith("jre"));
                }).forEach(folder -> scanJavaFolder(folder, paths));
            } catch (IOException | SecurityException ignored) { }
        }
        var result = new ArrayList<Runtime>();
        var seen = new HashSet<Path>();
        for (var candidate : paths) if (Files.isRegularFile(candidate)) {
            try { var real = candidate.toRealPath(); if (seen.add(real)) result.add(probe(real)); }
            catch (IOException ignored) { } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        result.sort(Comparator.comparingInt(Runtime::version));
        return result;
    }

    static List<String> arguments(String text) {
        var result = new ArrayList<String>();
        var token = new StringBuilder();
        char quote = 0;
        boolean started = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '\"' || c == '\'') && (quote == 0 || quote == c)) { quote = quote == 0 ? c : 0; started = true; }
            else if (Character.isWhitespace(c) && quote == 0) { if (started) { result.add(token.toString()); token.setLength(0); started = false; } }
            else { token.append(c); started = true; }
        }
        if (quote != 0) throw new IllegalArgumentException("Argümanlarda kapatılmamış tırnak var.");
        if (started) result.add(token.toString());
        return result;
    }
}
