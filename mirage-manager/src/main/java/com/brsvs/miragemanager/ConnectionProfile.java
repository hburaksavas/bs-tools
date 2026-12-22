package com.brsvs.miragemanager;

import java.util.ArrayList;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** Saved connection; the password is never persisted. */
public record ConnectionProfile(String name, String url, String user, String schema) {
    private static final String NODE = "com/brsvs/mirage-manager/profiles";

    public ConnectionProfile {
        name = name == null ? "" : name.trim();
        url = url == null ? "" : url.trim();
        user = user == null ? "" : user.trim();
        schema = schema == null ? "" : schema.trim();
    }

    @Override public String toString() { return name.isEmpty() ? url : name; }

    public static List<ConnectionProfile> loadAll() { return loadAll(Preferences.userRoot().node(NODE)); }
    public static void save(ConnectionProfile profile) { save(Preferences.userRoot().node(NODE), profile); }
    public static void remove(String name) { remove(Preferences.userRoot().node(NODE), name); }

    static List<ConnectionProfile> loadAll(Preferences root) {
        List<ConnectionProfile> result = new ArrayList<>();
        try {
            for (String child : root.childrenNames()) {
                Preferences p = root.node(child);
                result.add(new ConnectionProfile(p.get("name", child), p.get("url", ""), p.get("user", ""), p.get("schema", "")));
            }
        } catch (BackingStoreException ignored) { }
        result.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        return result;
    }
    static void save(Preferences root, ConnectionProfile profile) {
        if (profile.name().isEmpty()) throw new IllegalArgumentException("Profil adı gerekli");
        Preferences p = root.node(key(profile.name()));
        p.put("name", profile.name()); p.put("url", profile.url()); p.put("user", profile.user()); p.put("schema", profile.schema());
        try { root.flush(); } catch (BackingStoreException ignored) { }
    }
    static void remove(Preferences root, String name) {
        try { if (root.nodeExists(key(name))) { root.node(key(name)).removeNode(); root.flush(); } }
        catch (BackingStoreException ignored) { }
    }
    private static String key(String name) {
        // Preference node names cannot contain '/' and are limited to 80 characters.
        String key = name.replace('/', '_');
        return key.length() > 80 ? key.substring(0, 80) : key;
    }
}
