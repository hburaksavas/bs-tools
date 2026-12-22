package com.brsvs.miragemanager.ui;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import javax.swing.*;
import java.awt.*;
import java.util.HashMap;
import java.util.Map;
import java.util.prefs.Preferences;

/**
 * Web-dashboard look on top of FlatLaf: soft page background, white rounded cards, indigo accent,
 * borderless tables with roomy rows. Colors are read from UIManager at paint time so the theme can switch live.
 */
final class Theme {
    private static final Preferences PREFS = Preferences.userRoot().node("com/brsvs/mirage-manager/ui");
    static final String FONT = pickFont("Segoe UI", "Inter", "SF Pro Text", Font.SANS_SERIF);
    private Theme() { }

    static boolean dark() { return "dark".equals(PREFS.get("theme", "light")); }

    static void install() { apply(dark()); }
    static void toggle() {
        boolean dark = !dark();
        PREFS.put("theme", dark ? "dark" : "light");
        apply(dark);
        FlatLaf.updateUI();
        for (Window w : Window.getWindows()) w.repaint();
    }

    private static void apply(boolean dark) {
        Map<String, String> d = new HashMap<>();
        d.put("@accentColor", dark ? "#818CF8" : "#4F46E5");
        d.put("@background", dark ? "#0B1120" : "#F4F6FB");
        d.put("@foreground", dark ? "#E2E8F0" : "#0F172A");
        d.put("@disabledForeground", dark ? "#64748B" : "#94A3B8");
        d.put("@selectionBackground", dark ? "#312E81" : "#E0E7FF");
        d.put("@selectionForeground", dark ? "#E0E7FF" : "#1E1B4B");
        d.put("@selectionInactiveBackground", dark ? "#1E293B" : "#EEF2FF");
        d.put("@selectionInactiveForeground", dark ? "#E2E8F0" : "#1E1B4B");
        FlatLaf.setGlobalExtraDefaults(d);
        if (dark) FlatDarkLaf.setup(); else FlatLightLaf.setup();

        put("Mirage.page", dark ? "#0B1120" : "#F4F6FB");
        put("Mirage.sidebar", dark ? "#0F172A" : "#FFFFFF");
        put("Mirage.card", dark ? "#111827" : "#FFFFFF");
        put("Mirage.cardBorder", dark ? "#1F2937" : "#E5E7EB");
        put("Mirage.muted", dark ? "#94A3B8" : "#64748B");
        put("Mirage.subtle", dark ? "#1E293B" : "#F1F5F9");
        put("Mirage.accent", dark ? "#818CF8" : "#4F46E5");
        put("Mirage.accentSoft", dark ? "#1E1B4B" : "#EEF2FF");
        put("Mirage.danger", dark ? "#F87171" : "#DC2626");
        put("Mirage.success", dark ? "#34D399" : "#059669");

        Font base = UIManager.getFont("defaultFont");
        if (base == null) base = new Font(FONT, Font.PLAIN, 13);
        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("TextComponent.arc", 10);
        UIManager.put("CheckBox.arc", 6);
        UIManager.put("Component.focusWidth", 2);
        UIManager.put("Component.innerFocusWidth", 0);
        UIManager.put("Button.borderWidth", 1);
        UIManager.put("Button.margin", new Insets(6, 14, 6, 14));
        UIManager.put("TextField.margin", new Insets(6, 10, 6, 10));
        UIManager.put("ComboBox.padding", new Insets(4, 8, 4, 8));
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.showButtons", false);
        UIManager.put("ScrollPane.border", BorderFactory.createEmptyBorder());
        UIManager.put("Table.rowHeight", 40);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("Table.intercellSpacing", new Dimension(0, 1));
        UIManager.put("Table.gridColor", color("Mirage.cardBorder"));
        UIManager.put("Table.background", color("Mirage.card"));
        UIManager.put("Table.cellMargins", new Insets(2, 12, 2, 12));
        UIManager.put("TableHeader.height", 36);
        UIManager.put("TableHeader.background", color("Mirage.card"));
        UIManager.put("TableHeader.foreground", color("Mirage.muted"));
        UIManager.put("TableHeader.font", new javax.swing.plaf.FontUIResource(base.deriveFont(Font.BOLD, base.getSize2D() - 1.5f)));
        UIManager.put("TableHeader.separatorColor", color("Mirage.card"));
        UIManager.put("TableHeader.bottomSeparatorColor", color("Mirage.cardBorder"));
        UIManager.put("TableHeader.cellMargins", new Insets(0, 12, 0, 12));
        UIManager.put("TabbedPane.tabHeight", 38);
        UIManager.put("TabbedPane.showTabSeparators", false);
        UIManager.put("TabbedPane.underlineColor", color("Mirage.accent"));
        UIManager.put("TabbedPane.inactiveUnderlineColor", color("Mirage.accent"));
        UIManager.put("TabbedPane.tabSelectionHeight", 2);
        UIManager.put("TabbedPane.contentSeparatorHeight", 1);
        UIManager.put("TabbedPane.background", color("Mirage.card"));
        UIManager.put("TabbedPane.selectedBackground", color("Mirage.card"));
        UIManager.put("TabbedPane.hoverColor", color("Mirage.subtle"));
        UIManager.put("SplitPane.background", color("Mirage.page"));
        UIManager.put("SplitPaneDivider.style", "plain");
        UIManager.put("SplitPane.dividerSize", 12);
        UIManager.put("TitlePane.unifiedBackground", true);
        UIManager.put("TitlePane.background", color("Mirage.sidebar"));
        UIManager.put("Panel.background", color("Mirage.page"));
        UIManager.put("OptionPane.background", color("Mirage.card"));
        put("ToolTip.background", dark ? "#1E293B" : "#0F172A");
        put("ToolTip.foreground", "#F8FAFC");
        UIManager.put("ToolTip.border", BorderFactory.createEmptyBorder(6, 10, 6, 10));
        JFrame.setDefaultLookAndFeelDecorated(false);
    }

    static Color color(String key) {
        Color c = UIManager.getColor(key);
        return c != null ? new javax.swing.plaf.ColorUIResource(c) : Color.GRAY;
    }
    private static void put(String key, String hex) { UIManager.put(key, new javax.swing.plaf.ColorUIResource(Color.decode(hex))); }

    private static String pickFont(String... names) {
        var available = java.util.Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String n : names) if (available.contains(n)) return n;
        return Font.SANS_SERIF;
    }
}
