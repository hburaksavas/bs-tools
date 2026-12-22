package com.brsvs.jarstarter;

import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.swing.*;

final class I18n {
    private static final Map<String,String> EN = new LinkedHashMap<>();
    private static final java.util.List<String> KEYS;
    static {
        try (var input = I18n.class.getResourceAsStream("/messages-en.tsv")) {
            if (input != null) new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8)).lines().forEach(line -> {
                int tab = line.indexOf('\t'); if (tab>0) EN.put(line.substring(0,tab).replace("\\n","\n"),line.substring(tab+1).replace("\\n","\n"));
            });
        } catch(IOException e) { throw new ExceptionInInitializerError(e); }
        KEYS=EN.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed()).toList();
    }
    static String t(String text) {
        if (text==null || !UiPreferences.language.equals("en")) return text;
        if (EN.containsKey(text)) return EN.get(text);
        // Status templates combine application names, paths and translated fragments.
        for (var key:KEYS) if(key.length()>=5) text=text.replace(key,EN.get(key));
        return text;
    }
    private static String switchText(String text) {
        if(text==null)return null;
        if(UiPreferences.language.equals("en"))return t(text);
        for(var entry:EN.entrySet())if(entry.getValue().equals(text))return entry.getKey();
        var entries=new ArrayList<>(EN.entrySet());entries.sort(Comparator.comparingInt((Map.Entry<String,String> e)->e.getValue().length()).reversed());
        for(var entry:entries)if(entry.getValue().length()>=5)text=text.replace(entry.getValue(),entry.getKey());
        return text;
    }
    static void apply(Component component) {
        if(component instanceof JComponent c && Boolean.TRUE.equals(c.getClientProperty("i18n.skip")))return;
        if(component instanceof JLabel label)label.setText(switchText(label.getText()));
        if(component instanceof AbstractButton button)button.setText(switchText(button.getText()));
        if(component instanceof JTabbedPane tabs)for(int i=0;i<tabs.getTabCount();i++)tabs.setTitleAt(i,switchText(tabs.getTitleAt(i)));
        if(component instanceof JComponent c)c.setToolTipText(switchText(c.getToolTipText()));
        if(component instanceof Container container)for(var child:container.getComponents())apply(child);
    }
}
