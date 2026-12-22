package com.brsvs.miragemanager.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;

/** Dashboard-style building blocks: cards, pills, icon buttons, toasts. */
final class Widgets {
    private Widgets() { }

    // ---- icons: Windows 11 "Segoe Fluent Icons" / Windows 10 "Segoe MDL2 Assets"; text-only elsewhere ----------------
    static final String ICON_FONT = iconFont();
    static final char ADD = '', SEARCH = '', REFRESH = '', DELETE = '', COPY = '', POWER = '',
        RULES = '', LOGS = '', SAVE = '', CHECK = '', PLAY = '', MORE = '', MOON = '',
        DB = '', IMPORT = '', EXPORT = '', UNDO = '', FORMAT = '', FILTER = '';

    private static String iconFont() {
        var names = java.util.Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String n : new String[] {"Segoe Fluent Icons", "Segoe MDL2 Assets"}) if (names.contains(n)) return n;
        return null;
    }
    /** Glyph icon that follows the component's foreground color; null when no icon font is installed. */
    static Icon icon(char glyph, float size) {
        if (ICON_FONT == null) return null;
        Font font = new Font(ICON_FONT, Font.PLAIN, Math.round(size));
        int box = Math.round(size + 2);
        return new Icon() {
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setFont(font);
                g2.setColor(c == null ? Color.GRAY : c.isEnabled() ? c.getForeground() : UIManager.getColor("Label.disabledForeground"));
                FontMetrics fm = g2.getFontMetrics();
                String s = String.valueOf(glyph);
                g2.drawString(s, x + (box - fm.stringWidth(s)) / 2, y + (box - fm.getHeight()) / 2 + fm.getAscent());
                g2.dispose();
            }
            public int getIconWidth() { return box; }
            public int getIconHeight() { return box; }
        };
    }

    // ---- buttons -----------------------------------------------------------------------------------------------------
    static JButton primary(String text, char glyph, Runnable action) {
        JButton b = button(text, glyph, action);
        b.putClientProperty("FlatLaf.style", "background:$Mirage.accent; foreground:#FFFFFF; borderWidth:0; focusWidth:0; font:bold; "
            + "hoverBackground:darken($Mirage.accent,6%); pressedBackground:darken($Mirage.accent,12%)");
        return b;
    }
    static JButton secondary(String text, char glyph, Runnable action) {
        JButton b = button(text, glyph, action);
        b.putClientProperty("FlatLaf.style", "background:$Mirage.card; borderColor:$Mirage.cardBorder; focusWidth:0");
        return b;
    }
    static JButton danger(String text, char glyph, Runnable action) {
        JButton b = button(text, glyph, action);
        b.putClientProperty("FlatLaf.style", "background:$Mirage.card; foreground:$Mirage.danger; borderColor:$Mirage.cardBorder; focusWidth:0");
        return b;
    }
    static JButton ghost(String text, char glyph, Runnable action) {
        JButton b = button(text, glyph, action);
        b.putClientProperty("JButton.buttonType", "borderless");
        return b;
    }
    private static JButton button(String text, char glyph, Runnable action) {
        JButton b = new JButton(text);
        Icon icon = glyph == 0 ? null : icon(glyph, 14);
        if (icon != null) { b.setIcon(icon); b.setIconTextGap(8); }
        if (action != null) b.addActionListener(e -> action.run());
        b.setFocusable(true);
        return b;
    }

    // ---- surfaces ----------------------------------------------------------------------------------------------------
    /** Rounded white card with a hairline border, like a dashboard panel. */
    static class Card extends JPanel {
        Card(LayoutManager layout) { this(layout, 16); }
        Card(LayoutManager layout, int padding) {
            super(layout); setOpaque(false); setBorder(new EmptyBorder(padding, padding, padding, padding));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            var shape = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, 16, 16);
            g2.setColor(Theme.color("Mirage.card")); g2.fill(shape);
            g2.setColor(Theme.color("Mirage.cardBorder")); g2.draw(shape);
            g2.dispose();
        }
    }
    /** Panel painted with a UIManager color key on every paint, so theme switches apply. */
    static JPanel surface(LayoutManager layout, String colorKey) {
        JPanel p = new JPanel(layout) {
            @Override protected void paintComponent(Graphics g) { g.setColor(Theme.color(colorKey)); g.fillRect(0, 0, getWidth(), getHeight()); }
        };
        p.setOpaque(true);
        return p;
    }
    static JComponent transparent(JComponent c) { c.setOpaque(false); return c; }

    /** Hairline border in the current theme's card border color (re-read on every paint). */
    static javax.swing.border.Border line(int top, int left, int bottom, int right) {
        return new javax.swing.border.AbstractBorder() {
            @Override public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
                g.setColor(Theme.color("Mirage.cardBorder"));
                if (top > 0) g.fillRect(x, y, w, top);
                if (bottom > 0) g.fillRect(x, y + h - bottom, w, bottom);
                if (left > 0) g.fillRect(x, y, left, h);
                if (right > 0) g.fillRect(x + w - right, y, right, h);
            }
            @Override public Insets getBorderInsets(Component c) { return new Insets(top, left, bottom, right); }
        };
    }

    /** Puts the divider at a proportion once the split has its real size (resizeWeight only splits extra space). */
    static JSplitPane proportional(JSplitPane split, double location) {
        split.setResizeWeight(location);
        split.addComponentListener(new java.awt.event.ComponentAdapter() {
            boolean done;
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                if (done || split.getWidth() <= 0) return;
                done = true; split.setDividerLocation(location);
            }
        });
        return split;
    }

    static JLabel title(String text, float size) {
        JLabel l = new JLabel(text); l.putClientProperty("FlatLaf.style", "font:bold +" + Math.round(size - 13)); return l;
    }
    static JLabel muted(String text) {
        JLabel l = new JLabel(text); l.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted"); return l;
    }
    /** Small uppercase section caption. */
    static JLabel section(String text) {
        JLabel l = new JLabel(text.toUpperCase(new java.util.Locale("tr")));
        l.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted; font:bold -2");
        l.setBorder(new EmptyBorder(10, 0, 4, 0));
        return l;
    }
    /** Read-only wrapping text that looks like a label (JLabel cannot wrap without HTML widths). */
    static JTextArea paragraph(String text) {
        JTextArea a = new JTextArea(text) {
            // Track the parent's width so wrapped text reports a sensible preferred height in Box/Border layouts.
            @Override public Dimension getPreferredSize() {
                Container p = getParent();
                int w = p == null ? 0 : p.getWidth() - p.getInsets().left - p.getInsets().right;
                if (w > 0 && getWidth() != w) setSize(w, Short.MAX_VALUE);
                return super.getPreferredSize();
            }
        };
        a.setLineWrap(true); a.setWrapStyleWord(true); a.setEditable(false); a.setFocusable(false);
        a.setOpaque(false); a.setBorder(null); a.setFont(UIManager.getFont("Label.font"));
        a.putClientProperty("FlatLaf.style", "foreground:$Label.foreground");
        return a;
    }
    /** Tinted rounded box with an icon and a bold caption above the text (info / warning). */
    static JComponent callout(JTextArea text, Tone tone, char glyph, String caption) {
        JPanel box = new JPanel(new BorderLayout(10, 2)) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(tone.bg()); g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g2.dispose();
            }
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
        };
        box.setOpaque(false); box.setBorder(new EmptyBorder(10, 12, 10, 12));
        JLabel head = new JLabel(caption) { @Override public Color getForeground() { return tone.fg(); } };
        head.putClientProperty("FlatLaf.style", "font:bold");
        Icon icon = icon(glyph, 14);
        if (icon != null) { head.setIcon(icon); head.setIconTextGap(8); }
        JTextArea body = text;
        JPanel inner = new JPanel(new BorderLayout(0, 4)); inner.setOpaque(false);
        inner.add(head, BorderLayout.NORTH); inner.add(body, BorderLayout.CENTER);
        box.add(inner, BorderLayout.CENTER);
        return box;
    }
    static JScrollPane scroll(Component c) {
        JScrollPane s = new JScrollPane(c);
        s.setBorder(BorderFactory.createEmptyBorder());
        s.getViewport().setOpaque(false); s.setOpaque(false);
        s.getVerticalScrollBar().setUnitIncrement(16);
        return s;
    }
    /** Text area inside a rounded, bordered field (like a code editor box on a web page). */
    static JComponent codeBox(JTextArea area) {
        JScrollPane s = new JScrollPane(area);
        s.setBorder(new com.formdev.flatlaf.ui.FlatRoundBorder()); s.putClientProperty("FlatLaf.style", "background:$Mirage.subtle");
        area.putClientProperty("FlatLaf.style", "background:$Mirage.subtle");
        s.getViewport().putClientProperty("FlatLaf.style", "background:$Mirage.subtle");
        return s;
    }

    // ---- pills -------------------------------------------------------------------------------------------------------
    record Tone(String bgLight, String fgLight, String bgDark, String fgDark) {
        Color bg() { return Color.decode(Theme.dark() ? bgDark : bgLight); }
        Color fg() { return Color.decode(Theme.dark() ? fgDark : fgLight); }
    }
    static final Tone GREEN = new Tone("#DCFCE7", "#166534", "#052E16", "#86EFAC"), GRAY = new Tone("#F1F5F9", "#475569", "#1E293B", "#94A3B8"),
        INDIGO = new Tone("#E0E7FF", "#3730A3", "#1E1B4B", "#A5B4FC"), SKY = new Tone("#E0F2FE", "#075985", "#082F49", "#7DD3FC"),
        AMBER = new Tone("#FEF3C7", "#92400E", "#422006", "#FCD34D"), ROSE = new Tone("#FFE4E6", "#9F1239", "#4C0519", "#FDA4AF"),
        VIOLET = new Tone("#F3E8FF", "#6B21A8", "#2E1065", "#D8B4FE"), TEAL = new Tone("#CCFBF1", "#115E59", "#042F2E", "#5EEAD4");
    static final Map<String, Tone> TONES = Map.ofEntries(
        Map.entry("BEAN", VIOLET), Map.entry("FEIGN", SKY), Map.entry("HTTP_IN", TEAL),
        Map.entry("RETURN", INDIGO), Map.entry("THROW", ROSE), Map.entry("PROCEED", GRAY),
        Map.entry("MOCK_RETURN", INDIGO), Map.entry("MOCK_THROW", ROSE), Map.entry("REAL_CALL", GRAY),
        Map.entry("NO_MATCH", AMBER), Map.entry("ENGINE_ERROR", ROSE), Map.entry("Aktif", GREEN), Map.entry("Kapalı", GRAY),
        Map.entry("kural", INDIGO), Map.entry("log", AMBER), Map.entry("GET", GREEN), Map.entry("POST", SKY), Map.entry("PUT", AMBER),
        Map.entry("PATCH", AMBER), Map.entry("DELETE", ROSE), Map.entry("HEAD", GRAY), Map.entry("OPTIONS", GRAY),
        Map.entry("Kural", INDIGO), Map.entry("Çakışma", AMBER), Map.entry("Kapsanıyor", SKY), Map.entry("JSON", ROSE));

    /** A rounded label; used standalone and inside table cells. */
    static class Pill extends JLabel {
        private Tone tone = GRAY;
        Pill() { setBorder(new EmptyBorder(3, 10, 3, 10)); setOpaque(false); putClientProperty("FlatLaf.style", "font:bold -1"); }
        Pill set(String text, Tone tone) { setText(text); this.tone = tone == null ? GRAY : tone; return this; }
        @Override protected void paintComponent(Graphics g) {
            if (getText() == null || getText().isEmpty()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Dimension pref = getPreferredSize();
            int h = Math.min(getHeight(), pref.height), w = Math.min(getWidth(), pref.width), y = (getHeight() - h) / 2;
            g2.setColor(tone.bg()); g2.fillRoundRect(0, y, w, h, h, h);
            g2.dispose();
            setForeground(tone.fg());
            Graphics clip = g.create(0, y, w, h);
            super.paintComponent(clip); clip.dispose();
        }
        @Override public Dimension getMaximumSize() { return getPreferredSize(); }
    }

    /** Table cell renderer that draws the cell value as a pill, keeping selection background. */
    static final class PillRenderer extends DefaultTableCellRenderer {
        private final JPanel cell = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        private final Pill pill = new Pill();
        private final java.util.function.Function<Object, String> label;
        PillRenderer(java.util.function.Function<Object, String> label) {
            this.label = label; cell.add(pill); cell.setBorder(new EmptyBorder(0, 12, 0, 8));
        }
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean selected, boolean focus, int row, int col) {
            String text = v == null ? "" : label.apply(v);
            String key = text.contains(" ") ? text.substring(0, text.indexOf(' ')) : text;
            pill.set(text, TONES.get(key));
            cell.setBackground(selected ? t.getSelectionBackground() : t.getBackground());
            ((FlowLayout) cell.getLayout()).setVgap(Math.max(0, (t.getRowHeight() - pill.getPreferredSize().height) / 2));
            return cell;
        }
    }
    /** Two-line cell: bold primary text with a muted secondary line. */
    static final class StackRenderer extends DefaultTableCellRenderer {
        private final JPanel cell = new JPanel(new GridLayout(2, 1));
        private final JLabel top = new JLabel(), bottom = new JLabel();
        private final java.util.function.Function<Integer, String[]> lines;
        StackRenderer(java.util.function.Function<Integer, String[]> lines) {
            this.lines = lines; cell.add(top); cell.add(bottom); cell.setBorder(new EmptyBorder(4, 12, 4, 8));
            top.putClientProperty("FlatLaf.style", "font:bold"); bottom.putClientProperty("FlatLaf.style", "font:-1");
        }
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean selected, boolean focus, int row, int col) {
            String[] text = lines.apply(t.convertRowIndexToModel(row));
            top.setText(text[0]); bottom.setText(text[1]);
            top.setForeground(selected ? t.getSelectionForeground() : t.getForeground());
            bottom.setForeground(Theme.color("Mirage.muted"));
            cell.setBackground(selected ? t.getSelectionBackground() : t.getBackground());
            cell.setToolTipText(text[0] + " · " + text[1]);
            return cell;
        }
    }
    static final class PaddedRenderer extends DefaultTableCellRenderer {
        private final boolean muted;
        PaddedRenderer(boolean muted, int align) { this.muted = muted; setHorizontalAlignment(align); }
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean selected, boolean focus, int row, int col) {
            super.getTableCellRendererComponent(t, v, selected, false, row, col);
            setBorder(new EmptyBorder(0, 12, 0, 12));
            if (muted && !selected) setForeground(Theme.color("Mirage.muted"));
            return this;
        }
    }

    static void styleTable(JTable table) {
        table.setShowVerticalLines(false);
        table.setFillsViewportHeight(true);
        table.setRowHeight(44);
        table.getTableHeader().setReorderingAllowed(false);
        table.putClientProperty("FlatLaf.style", "selectionBackground:$Mirage.accentSoft; selectionForeground:$Table.foreground; "
            + "selectionInactiveBackground:$Mirage.accentSoft; selectionInactiveForeground:$Table.foreground");
        ((DefaultTableCellRenderer) table.getTableHeader().getDefaultRenderer()).setHorizontalAlignment(SwingConstants.LEFT);
        table.setDefaultRenderer(Object.class, new PaddedRenderer(false, SwingConstants.LEFT));
        table.setDefaultRenderer(String.class, new PaddedRenderer(false, SwingConstants.LEFT));
        table.setDefaultRenderer(Long.class, new PaddedRenderer(true, SwingConstants.LEFT));
        table.setDefaultRenderer(Integer.class, new PaddedRenderer(true, SwingConstants.LEFT));
    }

    // ---- toast -------------------------------------------------------------------------------------------------------
    /** Snackbar in the bottom-right corner of a frame, fades after a few seconds. */
    static void toast(JRootPane root, String text, boolean error) {
        if (root == null) return;
        JLayeredPane layers = root.getLayeredPane();
        for (Component c : layers.getComponentsInLayer(JLayeredPane.POPUP_LAYER)) if ("toast".equals(c.getName())) layers.remove(c);
        JLabel label = new JLabel(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(error ? new Color(0x991B1B) : new Color(0x0F172A)); g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g2.dispose(); super.paintComponent(g);
            }
        };
        label.setName("toast");
        Icon icon = icon(error ? '' : CHECK, 14);
        if (icon != null) { label.setIcon(icon); label.setIconTextGap(10); }
        label.setForeground(Color.WHITE); label.setOpaque(false);
        label.setBorder(new EmptyBorder(10, 16, 10, 18));
        label.putClientProperty("FlatLaf.style", "font:bold");
        Dimension size = label.getPreferredSize();
        size.width = Math.min(size.width, layers.getWidth() - 48);
        label.setBounds(layers.getWidth() - size.width - 24, layers.getHeight() - size.height - 24, size.width, size.height);
        layers.add(label, JLayeredPane.POPUP_LAYER);
        layers.repaint();
        Timer timer = new Timer(error ? 6000 : 3200, e -> { layers.remove(label); layers.repaint(); });
        timer.setRepeats(false); timer.start();
    }
}
