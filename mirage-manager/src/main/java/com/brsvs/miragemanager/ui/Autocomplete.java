package com.brsvs.miragemanager.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Web-style suggestion dropdown under a text field: opens on focus or typing, filters as you type,
 * arrow keys + Enter pick, Escape closes. Picking calls {@code onPick} so it can fill related fields.
 */
final class Autocomplete<T> {
    /** One row: main text, muted detail on the right, small tag pill on the left, and the value written into the field. */
    record Item<T>(String text, String detail, String tag, String value, T payload) { }

    private final JTextField field;
    private final Supplier<List<Item<T>>> source;
    private final Consumer<Item<T>> onPick;
    private final DefaultListModel<Item<T>> model = new DefaultListModel<>();
    private final JList<Item<T>> list = new JList<>(model);
    private final JPopupMenu popup = new JPopupMenu();
    private final JLabel header = new JLabel();
    private boolean picking;

    private Autocomplete(JTextField field, String title, Supplier<List<Item<T>>> source, Consumer<Item<T>> onPick) {
        this.field = field; this.source = source; this.onPick = onPick;
        list.setCellRenderer(new Renderer<>());
        list.setFocusable(false);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.putClientProperty("FlatLaf.style", "selectionBackground:$Mirage.accentSoft; selectionForeground:$List.foreground");
        list.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { int i = list.locationToIndex(e.getPoint()); if (i >= 0) pick(model.get(i)); }
        });
        list.addMouseMotionListener(new MouseMotionAdapter() {
            @Override public void mouseMoved(MouseEvent e) { int i = list.locationToIndex(e.getPoint()); if (i >= 0) list.setSelectedIndex(i); }
        });
        header.setText(title.toUpperCase(new Locale("tr")));
        header.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted; font:bold -2");
        header.setBorder(new EmptyBorder(8, 12, 4, 12));
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        JPanel content = new JPanel(new BorderLayout()); content.setOpaque(false);
        content.add(header, BorderLayout.NORTH); content.add(scroll, BorderLayout.CENTER);
        popup.setFocusable(false);
        popup.setLayout(new BorderLayout());
        popup.setBorder(BorderFactory.createCompoundBorder(Widgets.line(1, 1, 1, 1), new EmptyBorder(0, 0, 6, 0)));
        popup.add(content);

        field.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { typed(); }
            public void removeUpdate(DocumentEvent e) { typed(); }
            public void changedUpdate(DocumentEvent e) { }
        });
        field.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { if (field.isEditable() && field.isEnabled()) SwingUtilities.invokeLater(() -> show(false)); }
            @Override public void focusLost(FocusEvent e) { popup.setVisible(false); }
        });
        field.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { if (!popup.isVisible() && field.isEnabled()) show(false); }
        });
        key("DOWN", () -> { if (!popup.isVisible()) show(false); else move(1); });
        key("UP", () -> move(-1));
        key("ESCAPE", () -> popup.setVisible(false));
        key("ENTER", () -> {
            if (popup.isVisible() && list.getSelectedValue() != null) pick(list.getSelectedValue());
            else for (ActionListener l : field.getActionListeners()) l.actionPerformed(new ActionEvent(field, ActionEvent.ACTION_PERFORMED, ""));
        });
        Icon chevron = Widgets.icon('', 10);
        if (chevron != null) field.putClientProperty("JTextField.trailingIcon", chevron);
    }

    static <T> Autocomplete<T> attach(JTextField field, String title, Supplier<List<Item<T>>> source, Consumer<Item<T>> onPick) {
        return new Autocomplete<>(field, title, source, onPick);
    }

    private void key(String stroke, Runnable action) {
        String id = "autocomplete-" + stroke;
        field.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(stroke), id);
        field.getActionMap().put(id, new AbstractAction() { public void actionPerformed(ActionEvent e) { action.run(); } });
    }
    private void typed() { if (!picking && field.isFocusOwner()) SwingUtilities.invokeLater(() -> show(true)); }
    private void move(int delta) {
        if (model.isEmpty()) return;
        int i = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + delta));
        list.setSelectedIndex(i); list.ensureIndexIsVisible(i);
    }

    /** filter=false shows everything (on focus), true narrows by the typed text. */
    void show(boolean filter) {
        if (!field.isShowing() || !field.isEnabled() || !field.isEditable()) return;
        String query = filter ? field.getText().trim().toLowerCase(Locale.ROOT) : "";
        model.clear();
        for (Item<T> item : source.get()) {
            if (query.isEmpty() || item.text().toLowerCase(Locale.ROOT).contains(query)
                || (item.detail() != null && item.detail().toLowerCase(Locale.ROOT).contains(query))) model.addElement(item);
            if (model.size() >= 50) break;
        }
        if (model.isEmpty() || model.size() == 1 && model.get(0).value().equals(field.getText())) { popup.setVisible(false); return; }
        list.setVisibleRowCount(Math.min(8, model.size()));
        list.setSelectedIndex(0);
        int width = Math.max(field.getWidth(), 320);
        popup.setPopupSize(width, Math.min(8, model.size()) * 40 + 40);
        if (!popup.isVisible()) popup.show(field, 0, field.getHeight() + 4);
        else { popup.pack(); popup.setPopupSize(width, Math.min(8, model.size()) * 40 + 40); popup.revalidate(); }
    }
    boolean isOpen() { return popup.isVisible(); }
    List<String> visibleTexts() { var r = new java.util.ArrayList<String>(); for (int i = 0; i < model.size(); i++) r.add(model.get(i).text()); return r; }

    private void pick(Item<T> item) {
        popup.setVisible(false);
        picking = true;
        try { field.setText(item.value()); } finally { picking = false; }
        if (onPick != null) onPick.accept(item);
    }

    private static final class Renderer<T> implements ListCellRenderer<Item<T>> {
        private final JPanel cell = new JPanel(new BorderLayout(10, 0));
        private final Widgets.Pill tag = new Widgets.Pill();
        private final JLabel text = new JLabel(), detail = new JLabel();
        Renderer() {
            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); left.setOpaque(false);
            left.add(tag); left.add(text);
            cell.add(left, BorderLayout.CENTER); cell.add(detail, BorderLayout.EAST);
            cell.setBorder(new EmptyBorder(8, 6, 8, 12));
            text.setFont(Ui.MONO);
            detail.putClientProperty("FlatLaf.style", "font:-1");
        }
        @Override public Component getListCellRendererComponent(JList<? extends Item<T>> list, Item<T> value, int index, boolean selected, boolean focus) {
            tag.set(value.tag() == null ? "" : value.tag(), value.tag() == null ? null : Widgets.TONES.getOrDefault(value.tag(), Widgets.GRAY));
            tag.setVisible(value.tag() != null);
            text.setText(value.text());
            text.setForeground(list.getForeground());
            detail.setText(value.detail() == null ? "" : value.detail());
            detail.setForeground(Theme.color("Mirage.muted"));
            cell.setBackground(selected ? list.getSelectionBackground() : list.getBackground());
            cell.setOpaque(true);
            return cell;
        }
    }
}
