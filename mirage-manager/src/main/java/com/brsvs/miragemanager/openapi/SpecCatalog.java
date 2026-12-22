package com.brsvs.miragemanager.openapi;

import com.brsvs.mirage.core.Invocation.TargetType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Several OpenAPI documents, each bound to one Mirage target. Kept on the user's machine, never in the Mirage database:
 * {@code catalog.json} lists the entries and {@code specs/<id>.txt} holds a copy of each document, so a catalog keeps
 * working when the original file moves or the service is down. "Yenile" reads the source again.
 */
public final class SpecCatalog {
    /** One OpenAPI document and the Mirage target its operations become rules for. */
    public record Entry(String id, String name, String source, TargetType targetType, String targetName, String basePath, Instant fetchedAt) {
        public Entry {
            Objects.requireNonNull(id); Objects.requireNonNull(targetType);
            name = name == null ? "" : name.trim();
            source = source == null ? "" : source.trim();
            targetName = targetName == null ? "" : targetName.trim();
            basePath = normalizeBase(basePath);
        }
        public Entry with(String name, TargetType type, String targetName, String basePath) {
            return new Entry(id, name, source, type, targetName, basePath, fetchedAt);
        }
        public boolean remote() { return isUrl(source); }
    }

    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).enable(SerializationFeature.INDENT_OUTPUT);
    private final Path dir;
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Map.Entry<Instant, ApiSpec>> parsed = new HashMap<>();

    public SpecCatalog(Path dir) {
        this.dir = dir;
        Path index = dir.resolve("catalog.json");
        if (Files.isRegularFile(index)) {
            try { entries.addAll(JSON.readValue(index.toFile(), new TypeReference<List<Entry>>() { })); }
            catch (IOException e) { throw new UncheckedIOException("API kataloğu okunamadı: " + index, e); }
        }
    }
    /** ~/.mirage-manager/openapi, or the mirage.manager.home system property's openapi folder. */
    public static SpecCatalog userDefault() {
        String home = System.getProperty("mirage.manager.home", Path.of(System.getProperty("user.home"), ".mirage-manager").toString());
        return new SpecCatalog(Path.of(home, "openapi"));
    }
    public Path dir() { return dir; }

    public synchronized List<Entry> entries() { return List.copyOf(entries); }
    public synchronized Optional<Entry> find(String id) { return entries.stream().filter(e -> e.id().equals(id)).findFirst(); }

    /** Adds a document already read from {@code source}; returns the stored entry. */
    public synchronized Entry add(String name, String source, String text, TargetType type, String targetName, String basePath) {
        Entry e = new Entry(UUID.randomUUID().toString().substring(0, 8), name, source, type, targetName, basePath, Instant.now());
        writeText(e.id(), text);
        entries.add(e); save();
        return e;
    }
    public synchronized void update(Entry changed) {
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).id().equals(changed.id())) { entries.set(i, changed); save(); return; }
        throw new NoSuchElementException(changed.id());
    }
    /** Replaces the stored copy with freshly read text from the entry's source. */
    public synchronized Entry replaceText(String id, String text) {
        Entry old = find(id).orElseThrow();
        writeText(id, text);
        Entry fresh = new Entry(old.id(), old.name(), old.source(), old.targetType(), old.targetName(), old.basePath(), Instant.now());
        update(fresh);
        return fresh;
    }
    public synchronized void remove(String id) {
        if (entries.removeIf(e -> e.id().equals(id))) {
            save();
            try { Files.deleteIfExists(textFile(id)); } catch (IOException ignored) { /* copy only */ }
        }
    }
    /** Parsed document, cached until the entry is fetched again; throws IllegalArgumentException when it cannot be parsed. */
    public ApiSpec spec(Entry e) {
        synchronized (parsed) {
            var cached = parsed.get(e.id());
            if (cached != null && Objects.equals(cached.getKey(), e.fetchedAt())) return cached.getValue();
        }
        ApiSpec spec = ApiSpec.parse(text(e.id()));
        synchronized (parsed) { parsed.put(e.id(), Map.entry(e.fetchedAt() == null ? Instant.EPOCH : e.fetchedAt(), spec)); }
        return spec;
    }
    public String text(String id) {
        try { return Files.readString(textFile(id), StandardCharsets.UTF_8); }
        catch (IOException e) { throw new UncheckedIOException("Tanımın kopyası okunamadı: " + textFile(id), e); }
    }

    /** Reads a file path or an http(s) URL. */
    public static String read(String source) throws IOException {
        String s = source == null ? "" : source.trim();
        if (s.isEmpty()) throw new IOException("Kaynak boş");
        if (!isUrl(s)) return Files.readString(Path.of(s), StandardCharsets.UTF_8);
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(s)).timeout(Duration.ofSeconds(20))
            .header("Accept", "application/json, application/yaml;q=0.9, */*;q=0.5").GET().build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) throw new IOException("HTTP " + response.statusCode() + ": " + s);
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("İndirme kesildi", e);
        }
    }
    static boolean isUrl(String s) { return s != null && (s.startsWith("http://") || s.startsWith("https://")); }

    /** "/api/" → "/api", "" → "", "api" → "/api". */
    public static String normalizeBase(String base) {
        if (base == null) return "";
        String b = base.trim();
        if (b.isEmpty() || b.equals("/")) return "";
        if (!b.startsWith("/")) b = "/" + b;
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        return b;
    }

    private Path textFile(String id) { return dir.resolve("specs").resolve(id + ".txt"); }
    private void writeText(String id, String text) {
        try {
            Files.createDirectories(dir.resolve("specs"));
            Path tmp = Files.createTempFile(dir.resolve("specs"), id, ".tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            Files.move(tmp, textFile(id), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { throw new UncheckedIOException("Tanım kaydedilemedi", e); }
    }
    private void save() {
        try {
            Files.createDirectories(dir);
            Path tmp = Files.createTempFile(dir, "catalog", ".tmp");
            JSON.writeValue(tmp.toFile(), entries);
            Files.move(tmp, dir.resolve("catalog.json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { throw new UncheckedIOException("API kataloğu kaydedilemedi", e); }
    }
}
