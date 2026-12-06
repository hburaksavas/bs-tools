package com.brsvs.jarstarter;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.*;

final class PackagedApps {
    record Definition(String id, String name, Path jar, Path directory, String vm, String args, String signature) { }
    record Snapshot(List<Definition> apps, Map<String, String> errors) { }

    static Path defaultRoot() {
        String override = System.getProperty("jarstarter.apps");
        if (override != null) return Path.of(override).toAbsolutePath().normalize();
        try {
            Path code = Path.of(Starter.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return (Files.isRegularFile(code) ? code.getParent() : Path.of(System.getProperty("user.dir"))).resolve("apps").toAbsolutePath().normalize();
        } catch (Exception e) { return Path.of(System.getProperty("user.dir"), "apps").toAbsolutePath().normalize(); }
    }

    static Snapshot scan(Path root) throws IOException {
        if (Files.notExists(root)) return new Snapshot(List.of(), Map.of());
        var apps = new ArrayList<Definition>(); var errors = new LinkedHashMap<String, String>();
        try (var folders = Files.list(root)) {
            for (Path folder : folders.sorted().toList()) {
                if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) continue;
                String id = folder.getFileName().toString();
                try { var app = read(folder); if (app != null) apps.add(app); }
                catch (Exception e) { errors.put(id, e.getMessage()); }
            }
        }
        return new Snapshot(List.copyOf(apps), Collections.unmodifiableMap(errors));
    }

    private static Definition read(Path folder) throws Exception {
        Path manifest = folder.resolve("app.properties"); var properties = new Properties();
        String configText = "";
        if (Files.exists(manifest)) {
            if (!manifest.toRealPath().startsWith(folder.toRealPath())) throw new IOException("app.properties klasör dışına çıkamaz.");
            configText = Files.readString(manifest, StandardCharsets.UTF_8); properties.load(new StringReader(configText));
        }
        String jarName = properties.getProperty("jar", "").strip();
        if (jarName.isEmpty()) {
            try (var files = Files.list(folder)) {
                var jars = files.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")).toList();
                if (jars.isEmpty() && configText.isEmpty()) return null;
                if (jars.size() != 1) throw new IOException("Tek bir JAR bulunmalı veya app.properties içinde jar belirtilmeli.");
                jarName = jars.get(0).getFileName().toString();
            }
        }
        Path jar = inside(folder, jarName), directory = inside(folder, properties.getProperty("workingDirectory", "."));
        if (!Files.isRegularFile(jar) || !jar.toString().toLowerCase(Locale.ROOT).endsWith(".jar")) throw new IOException("JAR dosyası bulunamadı: " + jarName);
        if (!Files.isDirectory(directory)) throw new IOException("Çalışma klasörü bulunamadı.");
        String name = properties.getProperty("name", jar.getFileName().toString().replaceFirst("(?i)\\.jar$", "")).strip();
        if (name.isEmpty()) throw new IOException("Uygulama adı boş olamaz.");
        String vm = properties.getProperty("jvmArgs", ""), args = properties.getProperty("args", "");
        JarSupport.arguments(vm); JarSupport.arguments(args);
        var attributes = Files.readAttributes(jar, BasicFileAttributes.class);
        String fingerprint = configText + "\n" + jarName + "\n" + attributes.size() + "\n" + attributes.lastModifiedTime();
        String signature = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(fingerprint.getBytes(StandardCharsets.UTF_8)));
        return new Definition(folder.getFileName().toString(), name, jar, directory, vm, args, signature);
    }

    private static Path inside(Path folder, String relative) throws IOException {
        Path value = Path.of(relative);
        if (value.isAbsolute()) throw new IOException("Apps yolları uygulama klasörüne göre göreli olmalı.");
        Path result = folder.toAbsolutePath().resolve(value).normalize();
        if (!result.startsWith(folder.toAbsolutePath().normalize())) throw new IOException("Yol uygulama klasörünün dışına çıkamaz.");
        if (!result.toRealPath().startsWith(folder.toRealPath())) throw new IOException("Bağlantı uygulama klasörünün dışına çıkamaz.");
        return result;
    }
}
