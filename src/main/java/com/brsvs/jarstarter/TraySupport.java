package com.brsvs.jarstarter;

import java.awt.*;
import java.awt.event.*;
import javax.swing.SwingUtilities;
import java.util.List;

/** Owns exactly one native tray icon and removes it when its window is disposed. */
final class TraySupport implements AutoCloseable {
    private final TrayIcon icon;
    private final MenuItem running = new MenuItem("Çalışan uygulama yok");
    private int lastCount = -1;
    private final Menu favorites = new Menu(I18n.t("Favoriler"));
    private final Menu recent = new Menu(I18n.t("Recent · Son eklenenler"));
    private List<ItemState> favoriteState, recentState;
    record Shortcut(String id, String title, boolean enabled, Runnable launch) { }
    private record ItemState(String id, String title, boolean enabled) { }

    private TraySupport(Runnable restore, Runnable jvms, Runnable exit) throws AWTException {
        var menu = new PopupMenu();
        item(menu, "JAR Starter'ı aç", restore);
        item(menu, "JVM süreçleri", jvms);
        menu.addSeparator(); menu.add(favorites); menu.add(recent);
        menu.addSeparator(); running.setEnabled(false); menu.add(running); menu.addSeparator();
        item(menu, "Çıkış", exit);
        icon = new TrayIcon(AppIcon.image(32), "JAR Starter", menu);
        icon.setImageAutoSize(true);
        icon.addActionListener(e -> SwingUtilities.invokeLater(restore));
        SystemTray.getSystemTray().add(icon);
        update(0, List.of(), List.of());
    }

    static TraySupport install(Runnable restore, Runnable jvms, Runnable exit) throws AWTException {
        return SystemTray.isSupported() ? new TraySupport(restore, jvms, exit) : null;
    }
    private static void item(PopupMenu menu, String title, Runnable action) {
        var item = new MenuItem(I18n.t(title)); item.addActionListener(e -> SwingUtilities.invokeLater(action)); menu.add(item);
    }
    void update(int count, List<Shortcut> favoriteItems, List<Shortcut> recentItems) {
        if (lastCount != count) {
            lastCount = count;
            running.setLabel(I18n.t(count == 0 ? "Çalışan uygulama yok" : count + " uygulama çalışıyor / başlatılıyor"));
            icon.setToolTip(I18n.t("JAR Starter · " + count + " uygulama çalışıyor / başlatılıyor"));
        }
        favoriteState = populate(favorites, favoriteItems, 5, favoriteState, "Henüz favori yok");
        recentState = populate(recent, recentItems, 4, recentState, "Henüz JAR eklenmedi");
    }
    private List<ItemState> populate(Menu menu, List<Shortcut> shortcuts, int limit, List<ItemState> previous, String empty) {
        var items = shortcuts.stream().limit(limit).toList();
        var state = items.stream().map(s -> new ItemState(s.id(), s.title(), s.enabled())).toList();
        if (state.equals(previous)) return state;
        menu.removeAll();
        if (items.isEmpty()) { var placeholder = new MenuItem(I18n.t(empty)); placeholder.setEnabled(false); menu.add(placeholder); }
        for (var shortcut : items) {
            var item = new MenuItem(shortcut.title()); item.setEnabled(shortcut.enabled());
            item.addActionListener(e -> SwingUtilities.invokeLater(shortcut.launch())); menu.add(item);
        }
        return state;
    }
    public void close() { SystemTray.getSystemTray().remove(icon); }
}
