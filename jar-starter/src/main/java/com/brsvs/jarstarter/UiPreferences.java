package com.brsvs.jarstarter;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

final class UiPreferences {
    static String language = "tr", theme = "light";
    static void load() {
        var file = file(); if (!Files.isRegularFile(file)) return;
        try (var in = Files.newInputStream(file)) {
            var p = new Properties(); p.load(in);
            language = p.getProperty("language", "tr").equals("en") ? "en" : "tr";
            theme = p.getProperty("theme", "light").equals("dark") ? "dark" : "light";
        } catch (IOException ignored) { }
    }
    static void save(String languageValue, String themeValue) throws IOException {
        var p = new Properties(); p.setProperty("language", languageValue); p.setProperty("theme", themeValue);
        Path target = file(); Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), "appearance-", ".tmp");
        try {
            try (var out = Files.newOutputStream(temp)) { p.store(out, "JAR Starter appearance"); }
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
        language = languageValue; theme = themeValue;
    }
    private static Path file() { return Path.of(System.getProperty("user.home"), ".jar-starter", "appearance.properties"); }
}
