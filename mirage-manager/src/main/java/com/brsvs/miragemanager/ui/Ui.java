package com.brsvs.miragemanager.ui;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** Small Swing helpers shared by all panels. */
public final class Ui {
    public static final Font MONO = monoFont();
    private Ui() { }

    public static void installLookAndFeel() { Theme.install(); }
    public static boolean isDark() { return Theme.dark(); }

    private static Font monoFont() {
        var names = java.util.Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String n : new String[] {"Cascadia Code", "Cascadia Mono", "JetBrains Mono", "Consolas", "Menlo"})
            if (names.contains(n)) return new Font(n, Font.PLAIN, 13);
        return new Font(Font.MONOSPACED, Font.PLAIN, 13);
    }

    public static JTextArea jsonArea() {
        JTextArea area = new JTextArea();
        area.setFont(MONO); area.setTabSize(2); area.setLineWrap(false);
        area.setBorder(new EmptyBorder(10, 12, 10, 12));
        return area;
    }
    public static JScrollPane scroll(Component c) {
        JScrollPane pane = new JScrollPane(c);
        pane.getVerticalScrollBar().setUnitIncrement(16);
        return pane;
    }
    public static JLabel muted(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(UIManager.getColor("Label.disabledForeground"));
        return label;
    }
    public static JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> action.run());
        return b;
    }

    /** Runs work off the EDT, shows a busy cursor, reports failures in a dialog. */
    public static <T> void async(Component owner, Callable<T> work, Consumer<T> done) { async(owner, work, done, null); }
    public static <T> void async(Component owner, Callable<T> work, Consumer<T> done, Consumer<Throwable> failed) {
        Window window = owner == null ? null : SwingUtilities.getWindowAncestor(owner);
        Component cursorTarget = window != null ? window : owner;
        if (cursorTarget != null) cursorTarget.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }
            @Override protected void done() {
                if (cursorTarget != null) cursorTarget.setCursor(Cursor.getDefaultCursor());
                try { T value = get(); if (done != null) done.accept(value); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                catch (ExecutionException e) {
                    if (failed != null) failed.accept(e.getCause()); else error(owner, e.getCause());
                }
            }
        }.execute();
    }

    public static void error(Component owner, Throwable error) {
        JTextArea text = new JTextArea(message(error), 0, 60);
        text.setEditable(false); text.setLineWrap(true); text.setWrapStyleWord(true); text.setOpaque(false);
        text.setBorder(null);
        JOptionPane.showMessageDialog(owner, text, "Mirage Manager", JOptionPane.ERROR_MESSAGE);
    }

    /** User-facing message: known Mirage/Spring failures get a plain explanation, the rest the root cause chain. */
    public static String message(Throwable error) {
        if (error instanceof OptimisticLockingFailureException)
            return "Kural bu arada başka biri tarafından değiştirildi veya silindi. Listeyi yenileyip değişikliğinizi tekrar uygulayın.";
        if (error instanceof DuplicateKeyException)
            return "Bu kural kodu zaten kullanılıyor. RULE_CODE benzersiz olmalı.";
        StringBuilder text = new StringBuilder();
        Throwable current = error; int depth = 0;
        while (current != null && depth++ < 6) {
            String m = current.getMessage();
            if (m != null && !m.isBlank() && text.indexOf(m) < 0) {
                if (text.length() > 0) text.append("\n← ");
                text.append(m);
            }
            if (current.getCause() == current) break;
            current = current.getCause();
        }
        return text.length() == 0 ? error.getClass().getSimpleName() : text.toString();
    }

    public static GridBagConstraints gbc(int x, int y) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = x; c.gridy = y; c.insets = new Insets(5, 0, 5, 12); c.anchor = GridBagConstraints.WEST;
        c.fill = x == 0 ? GridBagConstraints.NONE : GridBagConstraints.HORIZONTAL; c.weightx = x == 0 ? 0 : 1;
        return c;
    }
}
