package com.brsvs.mirage.oracle;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

public final class DataBlocks {
    private DataBlocks() { }
    /** For AL32UTF8 databases: never split a Unicode code point or exceed 4000 bytes. */
    public static List<String> split(String text) {
        List<String> blocks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int bytes = 0;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if (cp >= 0xD800 && cp <= 0xDFFF) throw new IllegalArgumentException("Unpaired surrogate");
            String value = new String(Character.toChars(cp));
            int size = value.getBytes(StandardCharsets.UTF_8).length;
            if (bytes + size > 4000) { blocks.add(current.toString()); current.setLength(0); bytes = 0; }
            current.append(value); bytes += size; i += Character.charCount(cp);
        }
        if (!current.isEmpty()) blocks.add(current.toString());
        return List.copyOf(blocks);
    }
    public static String hash(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
