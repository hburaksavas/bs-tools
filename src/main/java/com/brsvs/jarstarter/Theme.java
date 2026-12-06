package com.brsvs.jarstarter;

import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;

final class Theme {
    static Color BG = new Color(246, 247, 251), PANEL = Color.WHITE, CARD = Color.WHITE;
    static Color LINE = new Color(228, 231, 240), TEXT = new Color(31, 36, 57), MUTED = new Color(119, 127, 148);
    static Color ACCENT = new Color(108, 87, 231), GREEN = new Color(26, 145, 106);
    static Color SELECTED = new Color(240,236,255), DISABLED = new Color(239,240,246), HOVER = new Color(242,240,253), THUMB = new Color(190,196,214);
    static void install() {
        UiPreferences.load();
        boolean dark=UiPreferences.theme.equals("dark");
        BG=dark?new Color(17,20,29):new Color(246,247,251); PANEL=dark?new Color(26,31,44):Color.WHITE; CARD=PANEL;
        LINE=dark?new Color(49,57,76):new Color(228,231,240); TEXT=dark?new Color(231,235,246):new Color(31,36,57); MUTED=dark?new Color(153,165,188):new Color(119,127,148);
        ACCENT=dark?new Color(164,144,255):new Color(108,87,231); GREEN=dark?new Color(104,218,175):new Color(26,145,106);
        SELECTED=dark?new Color(52,43,83):new Color(240,236,255);DISABLED=dark?new Color(35,40,54):new Color(239,240,246);HOVER=dark?new Color(43,47,67):new Color(242,240,253);THUMB=dark?new Color(75,87,111):new Color(190,196,214);
        JComponent.setDefaultLocale(UiPreferences.language.equals("en")?java.util.Locale.ENGLISH:java.util.Locale.forLanguageTag("tr"));
        UIManager.put("Panel.background", BG);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("Label.font", new Font("Segoe UI", Font.PLAIN, 13));
        UIManager.put("Button.font", new Font("Segoe UI", Font.BOLD, 12));
        UIManager.put("ComboBox.font", new Font("Segoe UI", Font.PLAIN, 12));
        UIManager.put("TabbedPane.font", new Font("Segoe UI", Font.BOLD, 12));
        UIManager.put("TextArea.font", new Font("Segoe UI", Font.PLAIN, 13));
        UIManager.put("Button.disabledText", MUTED);
        UIManager.put("TextField.selectionBackground",SELECTED);UIManager.put("TextField.selectionForeground",TEXT);
        UIManager.put("Button.background", CARD); UIManager.put("Button.foreground", TEXT);
        UIManager.put("TextField.background", CARD); UIManager.put("TextField.foreground", TEXT);
        UIManager.put("TextField.caretForeground", TEXT); UIManager.put("TextField.font", new Font("Segoe UI", Font.PLAIN, 13));
        UIManager.put("TextField.border", BorderFactory.createCompoundBorder(new LineBorder(LINE), new EmptyBorder(11, 14, 11, 14)));
        UIManager.put("TextArea.background", PANEL); UIManager.put("TextArea.foreground", TEXT);
        UIManager.put("TextPane.background", PANEL); UIManager.put("TextPane.foreground", TEXT);
        UIManager.put("TextPane.font", new Font("Segoe UI", Font.PLAIN, 13));
        UIManager.put("List.background", BG); UIManager.put("List.foreground", TEXT);
        UIManager.put("List.selectionBackground", CARD); UIManager.put("List.selectionForeground", TEXT);
        UIManager.put("ScrollPane.background", BG); UIManager.put("Viewport.background", BG);
        UIManager.put("OptionPane.background", BG); UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("TabbedPane.background", PANEL); UIManager.put("TabbedPane.foreground", TEXT);
        UIManager.put("TabbedPane.selected", CARD);
        UIManager.put("PopupMenu.background", CARD); UIManager.put("MenuItem.background", CARD); UIManager.put("MenuItem.foreground", TEXT);
        UIManager.put("ComboBox.background", CARD); UIManager.put("ComboBox.foreground", TEXT);
        UIManager.put("ScrollBar.thumb", LINE); UIManager.put("ScrollBar.track", BG);
    }
    static JPanel panel(LayoutManager layout, Color color) { var p = new JPanel(layout); p.setBackground(color); return p; }
    static JTextField searchField() {
        var field = new JTextField() {
            protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(PANEL); g.fillRoundRect(0, 0, getWidth()-1, getHeight()-1, 12, 12);
                g.setColor(hasFocus() ? ACCENT : LINE); g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,12,12); g.dispose();
                super.paintComponent(graphics);
                if (getText().isEmpty() && !hasFocus()) { graphics.setColor(MUTED); graphics.setFont(getFont()); graphics.drawString(I18n.t(java.util.Objects.toString(getClientProperty("placeholder"), "Uygulama adı veya dosya yoluyla ara…")),14,(getHeight()+getFontMetrics(getFont()).getAscent())/2-2); }
            }
        };
        field.setOpaque(false); field.setBorder(new EmptyBorder(12,14,12,14)); return field;
    }
    static JTextField textField(String value) { var field=searchField();field.putClientProperty("placeholder","");field.setText(value);return field; }
    static JLabel label(String text, int size, Color color) { var l = new JLabel(I18n.t(text)); l.setFont(new Font("Segoe UI", Font.PLAIN, size)); l.setForeground(color); return l; }
    static JLabel dataLabel(String text,int size,Color color){var label=label("",size,color);label.setText(text);label.putClientProperty("i18n.skip",true);return label;}
    static JButton button(String text, boolean primary, Runnable action) {
        var b = new JButton(I18n.t(text)) {
            protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean nav = Boolean.TRUE.equals(getClientProperty("nav"));
                Color base = primary ? new Color(108,87,231) : Boolean.TRUE.equals(getClientProperty("selected")) ? SELECTED : CARD;
                g.setColor(!isEnabled() ? DISABLED : getModel().isRollover() ? (primary ? base.darker() : HOVER) : base);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                if (!primary && !nav) { g.setColor(LINE); g.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 14, 14); }
                if (isFocusOwner()) { g.setColor(ACCENT); g.drawRoundRect(1, 1, getWidth()-3, getHeight()-3, 12, 12); }
                g.dispose(); super.paintComponent(graphics);
            }
        };
        b.putClientProperty("primary",primary); b.setForeground(primary ? Color.WHITE : TEXT); b.setContentAreaFilled(false); b.setBorder(new EmptyBorder(11, 16, 11, 16));
        b.setFocusPainted(false); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); b.addActionListener(e -> action.run()); return b;
    }
    static JScrollPane scroll(Component component) {
        var s = new JScrollPane(component); s.setBorder(BorderFactory.createEmptyBorder()); s.setViewportBorder(BorderFactory.createEmptyBorder());
        for (var bar : new JScrollBar[]{s.getVerticalScrollBar(), s.getHorizontalScrollBar()}) {
            bar.setPreferredSize(bar.getOrientation() == JScrollBar.VERTICAL ? new Dimension(9, 0) : new Dimension(0, 9));
            bar.setUnitIncrement(20);
            bar.setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
                protected JButton createDecreaseButton(int orientation) { return emptyButton(); }
                protected JButton createIncreaseButton(int orientation) { return emptyButton(); }
                private JButton emptyButton() { var b = new JButton(); b.setPreferredSize(new Dimension(0, 0)); b.setMinimumSize(new Dimension(0, 0)); b.setMaximumSize(new Dimension(0, 0)); return b; }
                protected void paintTrack(Graphics g, JComponent c, Rectangle r) { g.setColor(PANEL); g.fillRect(r.x, r.y, r.width, r.height); }
                protected void paintThumb(Graphics graphics, JComponent c, Rectangle r) { var g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setColor(THUMB); g.fillRoundRect(r.x + 1, r.y + 1, Math.max(2, r.width - 2), Math.max(2, r.height - 2), 8, 8); g.dispose(); }
            });
        }
        return s;
    }
    static JTabbedPane tabs() {
        var tabs = new JTabbedPane();
        tabs.setUI(new javax.swing.plaf.basic.BasicTabbedPaneUI() {
            protected void installDefaults() { super.installDefaults(); tabInsets = new Insets(10, 12, 10, 12); contentBorderInsets = new Insets(12, 0, 0, 0); }
            protected void paintContentBorder(Graphics g, int placement, int selected) { }
            protected void paintFocusIndicator(Graphics g, int placement, Rectangle[] rectangles, int index, Rectangle icon, Rectangle text, boolean selected) { }
            protected void paintTabBorder(Graphics g, int placement, int index, int x, int y, int w, int h, boolean selected) { if (selected) { g.setColor(ACCENT); g.fillRect(x, y + h - 3, w, 2); } }
            protected void paintTabBackground(Graphics g, int placement, int index, int x, int y, int w, int h, boolean selected) { g.setColor(PANEL); g.fillRect(x, y, w, h); }
        });
        return tabs;
    }
    static JPanel surface(LayoutManager layout) {
        var panel = new JPanel(layout) {
            protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                g.setColor(PANEL); g.fillRoundRect(0, 0, getWidth()-1, getHeight()-1, 20, 20);
                g.setColor(LINE); g.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 20, 20); g.dispose();
            }
        };
        panel.setOpaque(false); return panel;
    }
    static Icon icon(String type, Color color, int size) {
        String role=color.equals(ACCENT)?"accent":color.equals(MUTED)?"muted":"text";
        return new Icon() {
            public int getIconWidth() { return size; } public int getIconHeight() { return size; }
            public void paintIcon(Component c, Graphics graphics, int x, int y) {
                var g = (Graphics2D) graphics.create(); g.translate(x, y); g.scale(size / 24.0, size / 24.0);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setColor(role.equals("accent")?ACCENT:role.equals("muted")?MUTED:TEXT); g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                switch (type) {
                    case "brand" -> { g.setColor(ACCENT);g.fillRoundRect(0,0,24,24,7,7);g.setColor(Color.WHITE);g.setFont(new Font("Segoe UI",Font.BOLD,17));g.drawString("J",8,18); }
                    case "grid" -> { for(int row=0;row<2;row++) for(int col=0;col<2;col++) g.drawRoundRect(3+col*10,3+row*10,7,7,2,2); }
                    case "star" -> { var p = new java.awt.geom.Path2D.Double(); for(int i=0;i<10;i++){ double angle=-Math.PI/2+i*Math.PI/5, r=i%2==0?9:4.4; double px=12+Math.cos(angle)*r,py=12+Math.sin(angle)*r; if(i==0)p.moveTo(px,py);else p.lineTo(px,py); } p.closePath();g.draw(p); }
                    case "play" -> { var p=new java.awt.geom.Path2D.Double();p.moveTo(8,4);p.lineTo(20,12);p.lineTo(8,20);p.closePath();g.draw(p); }
                    case "java" -> { g.drawRoundRect(3,5,18,14,3,3);g.drawLine(8,9,5,12);g.drawLine(5,12,8,15);g.drawLine(16,9,19,12);g.drawLine(19,12,16,15);g.drawLine(13,9,11,15); }
                    case "folder" -> { g.drawRoundRect(3,7,18,13,3,3);g.drawLine(3,7,3,4);g.drawLine(3,4,10,4);g.drawLine(10,4,13,7); }
                    case "search" -> { g.drawOval(3,3,12,12);g.drawLine(14,14,21,21); }
                    default -> { g.drawRoundRect(4,3,16,18,3,3);g.drawLine(8,9,16,9);g.drawLine(8,14,14,14); }
                } g.dispose();
            }
        };
    }
    static JPanel segmented(String[] labels, int selected, java.util.function.IntConsumer action) {
        var row=panel(new FlowLayout(FlowLayout.LEFT,4,3),BG); row.setOpaque(false); var buttons=new java.util.ArrayList<JButton>();
        for(int i=0;i<labels.length;i++){final int index=i;var b=button(labels[i],false,()->{for(int n=0;n<buttons.size();n++){buttons.get(n).putClientProperty("selected",n==index);buttons.get(n).repaint();}action.accept(index);});b.putClientProperty("selected",i==selected);buttons.add(b);row.add(b);}
        return row;
    }
    static JToggleButton toggle(String title, boolean selected) {
        var toggle=new JToggleButton(I18n.t(title),selected){
            protected void paintComponent(Graphics graphics){var g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);int x=getWidth()-43,y=(getHeight()-22)/2;g.setColor(isSelected()?ACCENT:LINE);g.fillRoundRect(x,y,38,22,22,22);g.setColor(Color.WHITE);g.fillOval(x+(isSelected()?19:3),y+3,16,16);if(hasFocus()){g.setColor(ACCENT);g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,10,10);}g.dispose();super.paintComponent(graphics);}
        };
        toggle.setOpaque(false);toggle.setContentAreaFilled(false);toggle.setBorder(new EmptyBorder(10,6,10,52));toggle.setForeground(TEXT);toggle.setFont(new Font("Segoe UI",Font.PLAIN,12));toggle.setFocusPainted(false);return toggle;
    }
    static java.util.Map<Color,Color> change() {
        Color[] old={BG,PANEL,LINE,TEXT,MUTED,ACCENT,GREEN,SELECTED,DISABLED,HOVER,THUMB};install();Color[] next={BG,PANEL,LINE,TEXT,MUTED,ACCENT,GREEN,SELECTED,DISABLED,HOVER,THUMB};var map=new java.util.HashMap<Color,Color>();for(int i=0;i<old.length;i++)map.put(old[i],next[i]);return map;
    }
    static void restyle(Component c,java.util.Map<Color,Color> colors){
        if(colors.containsKey(c.getBackground()))c.setBackground(colors.get(c.getBackground()));
        if(colors.containsKey(c.getForeground()))c.setForeground(colors.get(c.getForeground()));
        if(c instanceof JComponent jc){jc.setBorder(recolor(jc.getBorder(),colors));if(Boolean.TRUE.equals(jc.getClientProperty("primary")))jc.setForeground(Color.WHITE);}
        if(c instanceof JTable table){table.setSelectionBackground(SELECTED);table.setSelectionForeground(ACCENT);}
        if(c instanceof Container container)for(var child:container.getComponents())restyle(child,colors);c.repaint();
    }
    private static javax.swing.border.Border recolor(javax.swing.border.Border border,java.util.Map<Color,Color> colors){
        if(border instanceof LineBorder line)return new LineBorder(colors.getOrDefault(line.getLineColor(),line.getLineColor()),line.getThickness(),line.getRoundedCorners());
        if(border instanceof CompoundBorder compound)return new CompoundBorder(recolor(compound.getOutsideBorder(),colors),recolor(compound.getInsideBorder(),colors));return border;
    }
    static String html(String text) { return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }
}
