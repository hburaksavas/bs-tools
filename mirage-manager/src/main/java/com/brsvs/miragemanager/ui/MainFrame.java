package com.brsvs.miragemanager.ui;

import com.brsvs.mirage.core.Invocation;
import com.brsvs.mirage.core.Rule;
import com.brsvs.mirage.core.RuleDefinition;
import com.brsvs.miragemanager.ManagerBackend;
import com.brsvs.miragemanager.RuleDraft;
import com.brsvs.miragemanager.RuleTemplates;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Rule list on the left, editor on the right, invocation logs in a second tab. */
public final class MainFrame extends JFrame implements RuleEditor.Listener {
    private final ManagerBackend backend;
    private final ObjectMapper mapper;
    private final RuleTableModel model = new RuleTableModel();
    private final JTable table = new JTable(model);
    private final TableRowSorter<RuleTableModel> sorter = new TableRowSorter<>(model);
    private final JTextField search = new JTextField(18);
    private final JComboBox<String> typeFilter = new JComboBox<>(new String[] {"Tüm tipler", "BEAN", "FEIGN", "HTTP_IN"});
    private final JComboBox<String> stateFilter = new JComboBox<>(new String[] {"Tüm durumlar", "Aktif", "Kapalı"});
    private final RuleEditor editor;
    private final LogPanel logs;
    private final ApiCatalogPanel apis;
    private final CardLayout pages = new CardLayout();
    private final JPanel pageHost = new JPanel(pages);
    private final JLabel summary = Widgets.muted(" ");
    private final Widgets.Pill ruleCount = new Widgets.Pill();
    private final Map<String, JToggleButton> nav = new LinkedHashMap<>();
    private String page = "rules";
    private JButton newRuleButton;
    private long selectedId = -1;
    private com.brsvs.miragemanager.KnownTargets known = com.brsvs.miragemanager.KnownTargets.EMPTY;
    private boolean selecting;

    public MainFrame(ManagerBackend backend, ObjectMapper mapper) {
        super("Mirage Manager");
        this.backend = backend; this.mapper = mapper;
        editor = new RuleEditor(mapper, this);
        logs = new LogPanel(backend, mapper, new LogPanel.Listener() {
            @Override public void createFromLog(RuleDraft draft, String previewInput) { openDraft(draft, previewInput); }
            @Override public void openRule(long id) { openExisting(id); }
        });
        apis = new ApiCatalogPanel(backend, mapper, new ApiCatalogPanel.Listener() {
            @Override public void createFromApi(RuleDraft draft, String previewInput) { openDraft(draft, previewInput); }
            @Override public void openRule(long id) { openExisting(id); }
        });
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { exit(); } });
        setIconImage(icon());
        getRootPane().putClientProperty("JRootPane.titleBarBackground", Theme.color("Mirage.sidebar"));

        pageHost.setOpaque(false);
        pageHost.add(rulesPage(), "rules");
        pageHost.add(logs, "logs");
        pageHost.add(apis, "apis");
        JPanel root = Widgets.surface(new BorderLayout(), "Mirage.page");
        root.add(sidebar(), BorderLayout.WEST);
        root.add(pageHost, BorderLayout.CENTER);
        setContentPane(root);
        shortcuts();
        setSize(1480, 900); setMinimumSize(new Dimension(1100, 680)); setLocationRelativeTo(null);
        reload(-1);
    }

    // ---- layout -------------------------------------------------------------------------------------------------------

    private JComponent sidebar() {
        JPanel side = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(Theme.color("Mirage.sidebar")); g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(Theme.color("Mirage.cardBorder")); g.fillRect(getWidth() - 1, 0, 1, getHeight());
            }
        };
        side.setPreferredSize(new Dimension(236, 10));
        side.setBorder(new EmptyBorder(20, 14, 16, 15));

        JLabel logo = new JLabel(new ImageIcon(icon().getScaledInstance(34, 34, Image.SCALE_SMOOTH)));
        JLabel brand = Widgets.title("Mirage", 17);
        JLabel tagline = Widgets.muted("Mock kural yöneticisi");
        tagline.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted; font:-1");
        JPanel names = new JPanel(new GridLayout(2, 1)); names.setOpaque(false); names.add(brand); names.add(tagline);
        JPanel head = new JPanel(new BorderLayout(10, 0)); head.setOpaque(false);
        head.setBorder(new EmptyBorder(0, 6, 22, 0));
        head.add(logo, BorderLayout.WEST); head.add(names, BorderLayout.CENTER);

        JPanel menu = new JPanel(); menu.setOpaque(false); menu.setLayout(new BoxLayout(menu, BoxLayout.Y_AXIS));
        JLabel caption = Widgets.section("Yönetim"); caption.setBorder(new EmptyBorder(0, 10, 6, 0));
        menu.add(alignLeft(caption));
        ButtonGroup group = new ButtonGroup();
        menu.add(navItem(group, "rules", "Kurallar", Widgets.RULES, ruleCount));
        menu.add(Box.createVerticalStrut(4));
        menu.add(navItem(group, "logs", "Çağrı logları", Widgets.LOGS, null));
        menu.add(Box.createVerticalStrut(4));
        menu.add(navItem(group, "apis", "API kataloğu", ApiCatalogPanel.API, null));
        nav.get("rules").setSelected(true);

        Widgets.Card connection = new Widgets.Card(new BorderLayout(0, 6), 12);
        JLabel connCaption = Widgets.section("Bağlantı"); connCaption.setBorder(null);
        JLabel connText = new JLabel("<html><body style='width:150px'>" + escape(backend.description()) + "</body></html>");
        connText.putClientProperty("FlatLaf.style", "font:-1");
        Icon dbIcon = Widgets.icon(Widgets.DB, 13); if (dbIcon != null) { connCaption.setIcon(dbIcon); connCaption.setIconTextGap(6); }
        connection.add(connCaption, BorderLayout.NORTH); connection.add(connText, BorderLayout.CENTER);
        JButton theme = Widgets.ghost(Theme.dark() ? "Açık tema" : "Koyu tema", Widgets.MOON, null);
        theme.addActionListener(e -> { Theme.toggle(); theme.setText(Theme.dark() ? "Açık tema" : "Koyu tema"); restyle(); });
        theme.setHorizontalAlignment(SwingConstants.LEFT);
        JPanel bottom = new JPanel(new BorderLayout(0, 8)); bottom.setOpaque(false);
        bottom.add(connection, BorderLayout.CENTER); bottom.add(theme, BorderLayout.SOUTH);

        side.add(head, BorderLayout.NORTH); side.add(menu, BorderLayout.CENTER); side.add(bottom, BorderLayout.SOUTH);
        return side;
    }
    private JComponent navItem(ButtonGroup group, String key, String text, char glyph, JComponent badge) {
        JToggleButton b = new JToggleButton(text);
        Icon icon = Widgets.icon(glyph, 15); if (icon != null) { b.setIcon(icon); b.setIconTextGap(12); }
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.putClientProperty("JButton.buttonType", "borderless");
        b.setFocusable(false);
        b.putClientProperty("FlatLaf.style", "toolbar.selectedBackground:$Mirage.accentSoft; selectedForeground:$Mirage.accent; "
            + "toolbar.hoverBackground:$Mirage.subtle; toolbar.pressedBackground:$Mirage.accentSoft; margin:9,12,9,12; font:bold; arc:10");
        b.addActionListener(e -> showPage(key));
        group.add(b); nav.put(key, b);
        JPanel row = new JPanel(new BorderLayout()); row.setOpaque(false);
        row.add(b, BorderLayout.CENTER);
        if (badge != null) {
            JPanel overlay = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0)); overlay.setOpaque(false); overlay.add(badge);
            JLayeredPane layered = new JLayeredPane() {
                @Override public void doLayout() { for (Component c : getComponents()) c.setBounds(0, 0, getWidth(), getHeight());
                    overlay.setBounds(0, (getHeight() - badge.getPreferredSize().height) / 2, getWidth(), badge.getPreferredSize().height); }
                @Override public Dimension getPreferredSize() { return b.getPreferredSize(); }
            };
            layered.add(b, JLayeredPane.DEFAULT_LAYER); layered.add(overlay, JLayeredPane.PALETTE_LAYER);
            row.removeAll(); row.add(layered, BorderLayout.CENTER);
        }
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, b.getPreferredSize().height));
        return row;
    }
    private static JComponent alignLeft(JComponent c) {
        JPanel p = new JPanel(new BorderLayout()); p.setOpaque(false); p.add(c, BorderLayout.WEST);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height)); return p;
    }

    void showPage(String key) {
        page = key; pages.show(pageHost, key);
        JToggleButton b = nav.get(key); if (b != null && !b.isSelected()) b.setSelected(true);
        if (key.equals("logs")) logs.refresh();
        if (key.equals("apis")) apis.refresh();
    }

    private JComponent rulesPage() {
        JPanel pageBody = new JPanel(new BorderLayout(0, 18)); pageBody.setOpaque(false);
        pageBody.setBorder(new EmptyBorder(26, 28, 24, 28));

        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 4)); titles.setOpaque(false);
        titles.add(Widgets.title("Kurallar", 24)); titles.add(summary);
        JButton more = Widgets.secondary("", Widgets.MORE, null);
        more.setToolTipText("İçe / dışa aktar");
        if (more.getIcon() == null) more.setText("⋯");
        more.addActionListener(e -> {
            JPopupMenu m = new JPopupMenu();
            m.add(item("İçe aktar (JSON)…", Widgets.IMPORT, this::importRules));
            m.add(item("Seçili kuralı dışa aktar…", Widgets.EXPORT, this::exportSelected));
            m.add(item("Tüm kuralları dışa aktar…", Widgets.EXPORT, this::exportAll));
            m.show(more, 0, more.getHeight() + 4);
        });
        JPanel headActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); headActions.setOpaque(false);
        headActions.add(Widgets.secondary("Yenile", Widgets.REFRESH, () -> reload(selectedId)));
        headActions.add(more);
        newRuleButton = Widgets.primary("Yeni kural", Widgets.ADD, this::newRule);
        headActions.add(newRuleButton);
        JPanel header = new JPanel(new BorderLayout()); header.setOpaque(false);
        header.add(titles, BorderLayout.WEST); header.add(headActions, BorderLayout.EAST);

        Widgets.Card editorCard = new Widgets.Card(new BorderLayout(), 22);
        editorCard.add(editor, BorderLayout.CENTER);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard(), editorCard);
        Widgets.proportional(split, 0.5); split.setBorder(null); split.setOpaque(false); split.setContinuousLayout(true);
        split.setDividerSize(18);

        pageBody.add(header, BorderLayout.NORTH); pageBody.add(split, BorderLayout.CENTER);
        return pageBody;
    }

    private JComponent listCard() {
        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Widgets.styleTable(table);
        var columns = table.getColumnModel();
        int[] widths = {96, 230, 100, 230, 70, 120, 50};
        for (int i = 0; i < widths.length; i++) columns.getColumn(i).setPreferredWidth(widths[i]);
        for (int i : new int[] {RuleTableModel.STATE, RuleTableModel.TYPE, RuleTableModel.PRIORITY, RuleTableModel.REVISION}) {
            columns.getColumn(i).setMinWidth(widths[i]); columns.getColumn(i).setMaxWidth(widths[i] + 20);
        }
        columns.getColumn(RuleTableModel.ACTION).setMinWidth(widths[RuleTableModel.ACTION]);
        columns.getColumn(RuleTableModel.RULE).setMinWidth(150); columns.getColumn(RuleTableModel.TARGET).setMinWidth(150);
        columns.removeColumn(columns.getColumn(RuleTableModel.REVISION)); // shown as a pill in the editor
        columns.getColumn(RuleTableModel.STATE).setCellRenderer(new Widgets.PillRenderer(Object::toString));
        columns.getColumn(RuleTableModel.TYPE).setCellRenderer(new Widgets.PillRenderer(Object::toString));
        columns.getColumn(RuleTableModel.ACTION).setCellRenderer(new Widgets.PillRenderer(Object::toString));
        columns.getColumn(RuleTableModel.RULE).setCellRenderer(new Widgets.StackRenderer(row -> model.lines(row, RuleTableModel.RULE)));
        columns.getColumn(RuleTableModel.TARGET).setCellRenderer(new Widgets.StackRenderer(row -> model.lines(row, RuleTableModel.TARGET)));
        table.setRowHeight(52);
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) selectionChanged(); });
        table.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { popup(e); }
            @Override public void mouseReleased(MouseEvent e) { popup(e); }
            private void popup(MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                int row = table.rowAtPoint(e.getPoint());
                if (row >= 0) table.setRowSelectionInterval(row, row);
                JPopupMenu menu = new JPopupMenu();
                menu.add(item("Aktif / kapalı yap", Widgets.POWER, MainFrame.this::toggle));
                menu.add(item("Kopyala", Widgets.COPY, MainFrame.this::duplicate));
                menu.add(item("Dışa aktar…", Widgets.EXPORT, MainFrame.this::exportSelected));
                menu.add(item("Logları göster", Widgets.LOGS, MainFrame.this::showLogs));
                menu.addSeparator();
                menu.add(item("Sil…", Widgets.DELETE, MainFrame.this::delete));
                menu.show(table, e.getX(), e.getY());
            }
        });

        search.putClientProperty("JTextField.placeholderText", "Kod, ad, hedef veya path ara…");
        search.putClientProperty("JTextField.showClearButton", true);
        Icon searchIcon = Widgets.icon(Widgets.SEARCH, 13);
        if (searchIcon != null) search.putClientProperty("JTextField.leadingIcon", searchIcon);
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { applyFilter(); }
            public void removeUpdate(DocumentEvent e) { applyFilter(); }
            public void changedUpdate(DocumentEvent e) { applyFilter(); }
        });
        typeFilter.addActionListener(e -> applyFilter());
        stateFilter.addActionListener(e -> applyFilter());

        JPanel filters = new JPanel(new BorderLayout(8, 0)); filters.setOpaque(false);
        JPanel combos = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); combos.setOpaque(false);
        combos.add(typeFilter); combos.add(stateFilter);
        filters.add(search, BorderLayout.CENTER); filters.add(combos, BorderLayout.EAST);
        filters.setBorder(new EmptyBorder(16, 16, 12, 16));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); actions.setOpaque(false);
        actions.setBorder(new EmptyBorder(12, 16, 14, 16));
        actions.add(Widgets.secondary("Aç / Kapat", Widgets.POWER, this::toggle));
        actions.add(Widgets.secondary("Kopyala", Widgets.COPY, this::duplicate));
        actions.add(Widgets.secondary("Loglar", Widgets.LOGS, this::showLogs));
        actions.add(Widgets.danger("Sil", Widgets.DELETE, this::delete));

        Widgets.Card card = new Widgets.Card(new BorderLayout(), 0);
        JScrollPane scroll = Widgets.scroll(table);
        scroll.setBorder(Widgets.line(1, 0, 1, 0));
        card.add(filters, BorderLayout.NORTH); card.add(scroll, BorderLayout.CENTER); card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    private void shortcuts() {
        int mod = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_N, mod), this::newRule);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_S, mod), () -> save(editor.current() == null ? null : editor.read()));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_D, mod), this::duplicate);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_T, mod), this::toggle);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_R, mod), () -> reload(selectedId));
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), () -> { if (page.equals("logs")) logs.refresh(); else reload(selectedId); });
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_F, mod), () -> { showPage("rules"); search.requestFocusInWindow(); });
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_O, mod), this::importRules);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_L, mod), this::showLogs);
    }
    private void bind(KeyStroke key, Runnable action) {
        String id = key.toString();
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, id);
        getRootPane().getActionMap().put(id, new AbstractAction() { public void actionPerformed(ActionEvent e) { action.run(); } });
    }
    private static JMenuItem item(String text, char glyph, Runnable action) {
        JMenuItem item = new JMenuItem(text);
        Icon icon = Widgets.icon(glyph, 13); if (icon != null) item.setIcon(icon);
        item.addActionListener(e -> action.run());
        return item;
    }
    private void restyle() {
        getRootPane().putClientProperty("JRootPane.titleBarBackground", Theme.color("Mirage.sidebar"));
        SwingUtilities.updateComponentTreeUI(this);
        repaint();
    }
    private void notify(String text) { Widgets.toast(getRootPane(), text, false); }
    private void notifyError(String text) { Widgets.toast(getRootPane(), text, true); }
    private static String escape(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

    private void applyFilter() {
        String text = search.getText().trim().toLowerCase(Locale.ROOT);
        String type = typeFilter.getSelectedIndex() == 0 ? null : (String) typeFilter.getSelectedItem();
        int state = stateFilter.getSelectedIndex();
        sorter.setRowFilter(new RowFilter<>() {
            @Override public boolean include(Entry<? extends RuleTableModel, ? extends Integer> entry) {
                RuleDefinition d = entry.getModel().row(entry.getIdentifier()); Rule r = d.rule();
                if (type != null && !r.targetType().name().equals(type)) return false;
                if (state == 1 && !d.enabled() || state == 2 && d.enabled()) return false;
                if (text.isEmpty()) return true;
                String haystack = String.join(" ", r.code(), d.name(), r.targetName(), RuleTableModel.operation(r), String.valueOf(r.id()))
                    .toLowerCase(Locale.ROOT);
                return haystack.contains(text);
            }
        });
    }

    // Test hooks (package-private).
    JTable table() { return table; }
    RuleEditor editor() { return editor; }
    RuleTableModel model() { return model; }
    LogPanel logs() { return logs; }
    ApiCatalogPanel apis() { return apis; }

    // ---- selection & loading ------------------------------------------------------------------------------------------

    private void reload(long select) {
        Ui.async(this, () -> {
            var rows = backend.list();
            known = backend.knownTargets(rows);
            return rows;
        }, rows -> {
            editor.setKnownTargets(known);
            // Unsaved edits are never replaced by a reload; the list still refreshes around them.
            boolean keep = editor.isDirty();
            long target = keep ? editor.current().id : select;
            selecting = true;
            try {
                model.setRows(rows);
                selectedId = -1;
                int index = target > 0 ? model.indexOf(target) : -1;
                int view = index < 0 ? -1 : table.convertRowIndexToView(index);
                if (index >= 0) selectedId = target;
                if (view >= 0) { table.setRowSelectionInterval(view, view); table.scrollRectToVisible(table.getCellRect(view, 0, true)); }
                else table.clearSelection();
            } finally { selecting = false; }
            if (!keep) editor.show(selectedId > 0 ? RuleDraft.from(model.row(model.indexOf(selectedId)), mapper) : null);
            long enabled = rows.stream().filter(RuleDefinition::enabled).count();
            summary.setText(rows.size() + " kural · " + enabled + " aktif · değişiklikler host uygulamalarda bir sonraki periyodik yenilemede devreye girer");
            ruleCount.set(String.valueOf(rows.size()), Widgets.INDIGO);
        });
    }

    private void selectionChanged() {
        if (selecting) return;
        int view = table.getSelectedRow();
        long id = view < 0 ? -1 : model.row(table.convertRowIndexToModel(view)).rule().id();
        if (id == selectedId) return;
        if (!confirmDiscard()) { restoreSelection(); return; }
        selectedId = id;
        editor.show(id < 0 ? null : RuleDraft.from(model.row(table.convertRowIndexToModel(view)), mapper));
    }
    private void restoreSelection() {
        selecting = true;
        try {
            int index = selectedId > 0 ? model.indexOf(selectedId) : -1;
            int view = index < 0 ? -1 : table.convertRowIndexToView(index);
            if (view >= 0) table.setRowSelectionInterval(view, view); else table.clearSelection();
        } finally { selecting = false; }
    }
    private boolean confirmDiscard() {
        if (!editor.isDirty()) return true;
        int answer = JOptionPane.showConfirmDialog(this, "Kaydedilmemiş değişiklikler kaybolacak. Devam edilsin mi?",
            "Kaydedilmemiş değişiklik", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        return answer == JOptionPane.OK_OPTION;
    }
    private RuleDefinition selected() {
        int view = table.getSelectedRow();
        return view < 0 ? null : model.row(table.convertRowIndexToModel(view));
    }

    // ---- actions ------------------------------------------------------------------------------------------------------

    /** Shows an unsaved draft in the editor (rules page), keeping the user's unsaved edits safe. */
    private void openDraft(RuleDraft draft, String previewInput) {
        if (!confirmDiscard()) return;
        selecting = true; try { table.clearSelection(); } finally { selecting = false; }
        selectedId = -1;
        if (model.rows().stream().anyMatch(r -> r.rule().code().equals(draft.code))) draft.code = uniqueCode(draft.code);
        PreviewDialog.rememberInput(draft.code, previewInput);
        showPage("rules"); // first, so the editor lays out on a visible page and starts scrolled to the top
        editor.show(draft);
        notify("Taslak hazır — alanları kontrol edip Kaydet'e basın. Kural kapalı başlar.");
    }
    private String uniqueCode(String code) {
        for (int i = 2; ; i++) {
            String candidate = code + "_" + i;
            if (model.rows().stream().noneMatch(r -> r.rule().code().equals(candidate))) return candidate;
        }
    }
    private void openExisting(long id) {
        showPage("rules");
        search.setText(""); typeFilter.setSelectedIndex(0); stateFilter.setSelectedIndex(0);
        int index = model.indexOf(id);
        if (index < 0) { notifyError("Kural #" + id + " artık yok."); return; }
        int view = table.convertRowIndexToView(index);
        if (view >= 0) { table.setRowSelectionInterval(view, view); table.scrollRectToVisible(table.getCellRect(view, 0, true)); }
    }

    /** Template picker under the "Yeni kural" button; each template opens an unsaved, disabled draft. */
    void newRule() {
        showPage("rules");
        JPopupMenu menu = new JPopupMenu();
        JLabel caption = Widgets.section("Şablondan başla"); caption.setBorder(new EmptyBorder(8, 14, 4, 14));
        menu.add(caption);
        for (RuleTemplates.Template t : RuleTemplates.all()) {
            String muted = String.format("#%06X", Theme.color("Mirage.muted").getRGB() & 0xFFFFFF);
            JMenuItem item = new JMenuItem("<html><b>" + t.title() + "</b><br><span style='font-size:92%; color:" + muted + "'>"
                + t.description() + "</span></html>");
            item.setBorder(new EmptyBorder(6, 8, 6, 8));
            item.addActionListener(e -> openDraft(t.draft().get(), null));
            menu.add(item);
        }
        menu.addSeparator();
        JMenuItem fromApi = new JMenuItem("<html><b>OpenAPI tanımından…</b><br><span style='font-size:92%; color:"
            + String.format("#%06X", Theme.color("Mirage.muted").getRGB() & 0xFFFFFF) + "'>API kataloğundan bir endpoint seçin</span></html>");
        fromApi.setBorder(new EmptyBorder(6, 8, 6, 8));
        fromApi.addActionListener(e -> showPage("apis"));
        menu.add(fromApi);
        JButton anchor = newRuleButton;
        if (anchor != null && anchor.isShowing()) menu.show(anchor, anchor.getWidth() - menu.getPreferredSize().width, anchor.getHeight() + 6);
        else menu.show(this, getWidth() / 2, 120);
    }
    private void duplicate() {
        RuleDraft source = editor.current() == null ? null : editor.read();
        if (source == null) return;
        if (!confirmDiscard()) return;
        selecting = true; try { table.clearSelection(); } finally { selecting = false; }
        selectedId = -1;
        editor.show(source.duplicate());
        notify("Kopya oluşturuldu (kapalı). Kodunu değiştirip kaydedin.");
    }
    private void toggle() {
        RuleDefinition d = selected();
        if (d == null) return;
        if (editor.isDirty() && editor.current() != null && editor.current().id == d.rule().id()) {
            notifyError("Önce editördeki değişiklikleri kaydedin veya vazgeçin.");
            return;
        }
        boolean target = !d.enabled();
        Ui.async(this, () -> backend.setEnabled(d.rule().id(), d.rule().revision(), target), rev -> {
            notify(d.rule().code() + (target ? " etkinleştirildi" : " kapatıldı") + " · revizyon " + rev);
            reload(d.rule().id());
        }, error -> { Ui.error(this, error); reload(d.rule().id()); });
    }
    private void delete() {
        RuleDefinition d = selected();
        if (d == null) return;
        String message = "'" + d.rule().code() + "' (#" + d.rule().id() + ") kalıcı olarak silinsin mi?\n"
            + "İçerikleri ve blokları da silinir; çağrı logları korunur. Bu işlem geri alınamaz.";
        if (JOptionPane.showConfirmDialog(this, message, "Kuralı sil", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        Ui.async(this, () -> { backend.delete(d.rule().id(), d.rule().revision()); return true; }, ok -> {
            editor.show(null); selectedId = -1; notify(d.rule().code() + " silindi."); reload(-1);
        }, error -> { Ui.error(this, error); reload(d.rule().id()); });
    }
    private void showLogs() {
        RuleDefinition d = selected();
        if (d == null) return;
        showPage("logs");
        logs.filterRule(d.rule().id());
    }

    private RuleDefinition toDefinition(RuleDraft draft) {
        try { return draft.toDefinition(mapper); }
        catch (RuleDraft.DraftException e) { editor.showProblem(e.getMessage()); editor.focus(e.field()); return null; }
    }

    @Override public void save(RuleDraft draft) {
        if (draft == null) return;
        RuleDefinition definition = toDefinition(draft);
        if (definition == null) return;
        boolean create = draft.id == 0;
        Ui.async(this, () -> create ? backend.create(definition) : backend.update(definition, draft.revision), saved -> {
            editor.markClean();
            notify(saved.rule().code() + (create ? " oluşturuldu" : " kaydedildi") + " · #" + saved.rule().id() + " rev " + saved.rule().revision());
            selectedId = -1;
            reload(saved.rule().id());
        }, error -> editor.showProblem(Ui.message(error).replace('\n', ' ')));
    }
    @Override public void validate(RuleDraft draft) {
        RuleDefinition definition = toDefinition(draft);
        if (definition == null) return;
        try { backend.validate(definition); editor.showProblem(null); notify("Doğrulama başarılı: " + definition.rule().code()); }
        catch (RuntimeException e) { editor.showProblem(Ui.message(e).replace('\n', ' ')); }
    }
    @Override public void preview(RuleDraft draft) {
        RuleDefinition definition = toDefinition(draft);
        if (definition == null) return;
        if (definition.rule().action() != Rule.Action.RETURN) { editor.showProblem("Önizleme yalnızca RETURN aksiyonu için çalışır."); return; }
        try { backend.validate(definition); }
        catch (RuntimeException e) { editor.showProblem(Ui.message(e).replace('\n', ' ')); return; }
        new PreviewDialog(this, backend, mapper, definition).setVisible(true);
    }
    @Override public void revert(RuleDraft draft) {
        if (draft.id == 0) { if (confirmDiscard()) { editor.show(null); } return; }
        if (!confirmDiscard()) return;
        Ui.async(this, () -> backend.find(draft.id), found -> {
            if (found.isEmpty()) { editor.show(null); notify("Kural artık yok."); reload(-1); }
            else { editor.show(RuleDraft.from(found.get(), mapper)); notify("Veritabanındaki hali yüklendi."); }
        });
    }

    // ---- import / export ----------------------------------------------------------------------------------------------

    private JFileChooser chooser() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("JSON (*.json)", "json"));
        return chooser;
    }
    private void importRules() {
        JFileChooser chooser = chooser();
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File file = chooser.getSelectedFile();
        List<RuleDefinition> definitions = new ArrayList<>();
        try {
            JsonNode root = mapper.readTree(Files.readString(file.toPath(), StandardCharsets.UTF_8));
            if (root.isArray()) for (JsonNode n : root) definitions.add(mapper.treeToValue(n, RuleDefinition.class));
            else definitions.add(mapper.treeToValue(root, RuleDefinition.class));
        } catch (Exception e) { Ui.error(this, new IllegalArgumentException("RuleDefinition JSON okunamadı: " + file.getName(), e)); return; }
        if (definitions.isEmpty()) return;
        if (definitions.size() == 1) {
            if (!confirmDiscard()) return;
            RuleDraft draft = RuleDraft.from(definitions.get(0), mapper);
            draft.id = 0; draft.revision = 0;
            selecting = true; try { table.clearSelection(); } finally { selecting = false; }
            selectedId = -1;
            editor.show(draft);
            notify("İçe aktarıldı — incelemek için düzenleyin, oluşturmak için Kaydet'e basın.");
            return;
        }
        String message = definitions.size() + " kural yeni kural olarak oluşturulsun mu? (ID/revizyon değerleri yok sayılır; her biri ayrı transaction.)";
        if (JOptionPane.showConfirmDialog(this, message, "İçe aktar", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        Ui.async(this, () -> {
            for (RuleDefinition d : definitions) backend.validate(d);
            List<String> created = new ArrayList<>();
            for (RuleDefinition d : definitions) created.add(backend.create(d).rule().code());
            return created;
        }, created -> { notify(created.size() + " kural oluşturuldu."); reload(-1); }, error -> { Ui.error(this, error); reload(-1); });
    }
    private void exportSelected() {
        RuleDefinition d = selected();
        if (d == null) return;
        write(d.rule().code() + ".json", d);
    }
    private void exportAll() { write("mirage-rules.json", model.rows()); }
    private void write(String suggested, Object value) {
        JFileChooser chooser = chooser();
        chooser.setSelectedFile(new File(suggested));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File file = chooser.getSelectedFile();
        if (!file.getName().contains(".")) file = new File(file.getParentFile(), file.getName() + ".json");
        if (file.exists() && JOptionPane.showConfirmDialog(this, file.getName() + " üzerine yazılsın mı?", "Dışa aktar",
            JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            Files.writeString(file.toPath(), mapper.writerWithDefaultPrettyPrinter().writeValueAsString(value), StandardCharsets.UTF_8);
            notify("Dışa aktarıldı: " + file.getAbsolutePath());
        } catch (Exception e) { Ui.error(this, e); }
    }

    private void exit() {
        if (!confirmDiscard()) return;
        dispose();
        backend.close();
        System.exit(0);
    }

    static Image icon() {
        int size = 64;
        var image = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0, 0, new Color(0x6C57E7), size, size, new Color(0x22B8CF)));
        g.fillRoundRect(2, 2, size - 4, size - 4, 18, 18);
        g.setColor(Color.WHITE); g.setFont(new Font("SansSerif", Font.BOLD, 38));
        FontMetrics fm = g.getFontMetrics();
        g.drawString("M", (size - fm.stringWidth("M")) / 2, (size + fm.getAscent() - fm.getDescent()) / 2);
        g.dispose();
        return image;
    }
}
