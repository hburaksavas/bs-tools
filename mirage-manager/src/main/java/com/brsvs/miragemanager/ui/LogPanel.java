package com.brsvs.miragemanager.ui;

import com.brsvs.miragemanager.LogRepository;
import com.brsvs.miragemanager.ManagerBackend;
import com.fasterxml.jackson.databind.ObjectMapper;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Recent MOCK_INVOCATION_LOG rows with their stored request/response bodies. */
final class LogPanel extends JPanel {
    interface Listener {
        /** Opens a new, unsaved rule built from the selected call; previewInput may be null. */
        void createFromLog(com.brsvs.miragemanager.RuleDraft draft, String previewInput);
        void openRule(long id);
    }
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss.SSS").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault());
    private final ManagerBackend backend;
    private final ObjectMapper mapper;
    private final JTextField ruleId = new JTextField(7), text = new JTextField(18);
    private final JComboBox<String> outcome = new JComboBox<>(new String[] {"Tüm sonuçlar", "MOCK_RETURN", "MOCK_THROW", "REAL_CALL", "NO_MATCH", "ENGINE_ERROR"});
    private final JSpinner limit = new JSpinner(new SpinnerNumberModel(200, 10, 5000, 50));
    private final Model model = new Model();
    private final JTable table = new JTable(model);
    private final JTabbedPane details = new JTabbedPane();
    private final JLabel count = Widgets.muted(" ");
    private final JLabel detailTitle = Widgets.title("Ayrıntı", 15);
    private final Listener listener;
    private final JButton createRule, openRule;
    private LogRepository.Entry selected;
    private Map<String, String> selectedContents = Map.of();

    LogPanel(ManagerBackend backend, ObjectMapper mapper, Listener listener) {
        super(new BorderLayout(0, 18));
        this.backend = backend; this.mapper = mapper; this.listener = listener;
        createRule = Widgets.primary("Bu çağrıdan kural", Widgets.ADD, this::createRule);
        createRule.setToolTipText("Hedef, işlem ve kayıtlıysa yanıt gövdesiyle yeni kural taslağı açar (kapalı, kaydedilmemiş)");
        openRule = Widgets.secondary("Kurala git", Widgets.RULES, () -> { if (selected != null && selected.ruleId() != null) listener.openRule(selected.ruleId()); });
        setOpaque(false);
        setBorder(new EmptyBorder(26, 28, 24, 28));

        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 4)); titles.setOpaque(false);
        titles.add(Widgets.title("Çağrı logları", 24)); titles.add(count);
        JPanel header = new JPanel(new BorderLayout()); header.setOpaque(false);
        header.add(titles, BorderLayout.WEST);
        JPanel headActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); headActions.setOpaque(false);
        headActions.add(Widgets.primary("Yenile", Widgets.REFRESH, this::refresh));
        header.add(headActions, BorderLayout.EAST);

        ruleId.putClientProperty("JTextField.placeholderText", "Kural ID");
        text.putClientProperty("JTextField.placeholderText", "Hedef, işlem veya trace ara…");
        text.putClientProperty("JTextField.showClearButton", true);
        Icon searchIcon = Widgets.icon(Widgets.SEARCH, 13);
        if (searchIcon != null) text.putClientProperty("JTextField.leadingIcon", searchIcon);
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); filters.setOpaque(false);
        filters.setBorder(new EmptyBorder(16, 16, 12, 16));
        filters.add(text); filters.add(ruleId); filters.add(outcome);
        filters.add(Widgets.muted("  En fazla")); filters.add(limit);
        ruleId.addActionListener(e -> refresh()); text.addActionListener(e -> refresh()); outcome.addActionListener(e -> refresh());

        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Widgets.styleTable(table);
        table.setRowHeight(52);
        int[] widths = {150, 140, 100, 300, 60, 60, 70, 100};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.getColumnModel().getColumn(0).setCellRenderer(new Widgets.StackRenderer(row -> model.lines(row, 0)));
        table.getColumnModel().getColumn(3).setCellRenderer(new Widgets.StackRenderer(row -> model.lines(row, 3)));
        table.getColumnModel().getColumn(1).setCellRenderer(new Widgets.PillRenderer(Object::toString));
        table.getColumnModel().getColumn(2).setCellRenderer(new Widgets.PillRenderer(Object::toString));
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showDetails(); });

        Widgets.Card listCard = new Widgets.Card(new BorderLayout(), 0);
        JScrollPane scroll = Widgets.scroll(table);
        scroll.setBorder(Widgets.line(1, 0, 0, 0));
        listCard.add(filters, BorderLayout.NORTH); listCard.add(scroll, BorderLayout.CENTER);

        details.putClientProperty("JTabbedPane.tabType", "underlined");
        details.putClientProperty("FlatLaf.style", "background:$Mirage.card");
        Widgets.Card detailCard = new Widgets.Card(new BorderLayout(0, 8), 20);
        JPanel detailHead = new JPanel(new BorderLayout(8, 0)); detailHead.setOpaque(false);
        JPanel detailButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0)); detailButtons.setOpaque(false);
        detailButtons.add(openRule); detailButtons.add(createRule);
        detailHead.add(detailTitle, BorderLayout.WEST); detailHead.add(detailButtons, BorderLayout.EAST);
        detailCard.add(detailHead, BorderLayout.NORTH); detailCard.add(details, BorderLayout.CENTER);
        empty();

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCard, detailCard);
        Widgets.proportional(split, 0.64); split.setBorder(null); split.setOpaque(false); split.setDividerSize(18);
        add(header, BorderLayout.NORTH); add(split, BorderLayout.CENTER);
    }

    int rowCount() { return model.getRowCount(); }
    JTabbedPane details() { return details; }
    JTable table() { return table; }

    void filterRule(long id) { ruleId.setText(String.valueOf(id)); outcome.setSelectedIndex(0); text.setText(""); refresh(); }

    void refresh() {
        Long rule = null;
        if (!ruleId.getText().isBlank()) {
            try { rule = Long.parseLong(ruleId.getText().trim()); }
            catch (NumberFormatException e) { count.setText("Kural ID sayı olmalı"); return; }
        }
        String result = outcome.getSelectedIndex() == 0 ? null : (String) outcome.getSelectedItem();
        var filter = new LogRepository.Filter(rule, result, text.getText(), (Integer) limit.getValue());
        Ui.async(this, () -> backend.logs().recent(filter), rows -> {
            model.set(rows);
            count.setText(rows.size() + " kayıt · en yeni üstte · içerik yalnızca LOG_BODY açık kurallarda saklanır");
            empty();
        });
    }

    private void empty() {
        details.removeAll(); detailTitle.setText("Ayrıntı");
        selected = null; selectedContents = Map.of();
        createRule.setVisible(false); openRule.setVisible(false);
        JLabel hint = Widgets.muted("Ayrıntıları görmek için soldan bir kayıt seçin.");
        hint.setHorizontalAlignment(SwingConstants.CENTER);
        details.addTab("Özet", hint);
    }
    private void showDetails() {
        int view = table.getSelectedRow();
        if (view < 0) return;
        LogRepository.Entry entry = model.rows.get(table.convertRowIndexToModel(view));
        Ui.async(this, () -> backend.logs().contents(entry.id()), contents -> render(entry, contents));
    }
    private void render(LogRepository.Entry e, Map<String, String> contents) {
        details.removeAll();
        detailTitle.setText("Log #" + e.id());
        selected = e; selectedContents = contents;
        createRule.setVisible(true);
        openRule.setVisible(e.ruleId() != null);
        JPanel summary = new JPanel(new GridBagLayout()); summary.setOpaque(false);
        summary.setBorder(new EmptyBorder(12, 2, 4, 2));
        int y = 0;
        y = fact(summary, y, "Zaman", e.createdAt() == null ? "" : TIME.format(e.createdAt()));
        y = fact(summary, y, "Sonuç", new Widgets.Pill().set(e.outcome(), Widgets.TONES.get(e.outcome())));
        y = fact(summary, y, "Hedef", new Widgets.Pill().set(e.targetType(), Widgets.TONES.get(e.targetType())), e.targetName());
        y = fact(summary, y, "İşlem", nz(e.operation()));
        y = fact(summary, y, "Kural", e.ruleId() == null ? "—" : "#" + e.ruleId() + " · rev " + e.ruleRevision());
        y = fact(summary, y, "HTTP durum", e.httpStatus() == null ? "—" : String.valueOf(e.httpStatus()));
        y = fact(summary, y, "Motor süresi", e.durationMs() + " ms");
        y = fact(summary, y, "Trace", nz(e.traceId()));
        y = fact(summary, y, "Instance", nz(e.instanceId()));
        if (e.errorMessage() != null) y = fact(summary, y, "Hata", e.errorMessage());
        if (contents.isEmpty()) y = fact(summary, y, "İçerik", "Kayıt yok (kuralın LOG_BODY = 'Y' olması gerekir)");
        GridBagConstraints filler = new GridBagConstraints(); filler.gridy = y; filler.weighty = 1; summary.add(Box.createGlue(), filler);
        details.addTab("Özet", Widgets.scroll(summary));
        for (String type : new String[] {"REQUEST", "RESPONSE", "ERROR_DETAIL"})
            if (contents.containsKey(type)) {
                JPanel tab = new JPanel(new BorderLayout()); tab.setOpaque(false); tab.setBorder(new EmptyBorder(10, 0, 0, 0));
                tab.add(Widgets.codeBox(area(prettyOrRaw(contents.get(type)))), BorderLayout.CENTER);
                details.addTab(type, tab);
            }
    }
    void createRule() {
        if (selected == null) return;
        var draft = com.brsvs.miragemanager.RuleTemplates.fromInvocation(selected, selectedContents.get("REQUEST"), selectedContents.get("RESPONSE"), mapper);
        listener.createFromLog(draft, com.brsvs.miragemanager.RuleTemplates.previewInput(selectedContents.get("REQUEST"), mapper));
    }

    private static int fact(JPanel panel, int y, String label, Object... values) {
        GridBagConstraints l = new GridBagConstraints(); l.gridx = 0; l.gridy = y; l.anchor = GridBagConstraints.NORTHWEST;
        l.insets = new Insets(5, 0, 5, 18);
        JLabel name = Widgets.muted(label); panel.add(name, l);
        JPanel cell = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); cell.setOpaque(false);
        for (Object v : values) {
            if (v instanceof JComponent c) cell.add(c);
            else { JLabel t = new JLabel("<html>" + String.valueOf(v).replace("&", "&amp;").replace("<", "&lt;") + "</html>"); cell.add(t); }
        }
        GridBagConstraints c = new GridBagConstraints(); c.gridx = 1; c.gridy = y; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST; c.insets = new Insets(2, 0, 2, 0);
        panel.add(cell, c);
        return y + 1;
    }
    private JTextArea area(String text) {
        JTextArea a = Ui.jsonArea(); a.setEditable(false); a.setText(text); a.setCaretPosition(0); return a;
    }
    private String prettyOrRaw(String text) {
        try { return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(text)); }
        catch (Exception ignored) { return text; }
    }
    private static String nz(String s) { return s == null || s.isBlank() ? "—" : s; }

    private static final class Model extends AbstractTableModel {
        private static final String[] COLUMNS = {"ZAMAN", "SONUÇ", "TİP", "HEDEF", "KURAL", "HTTP", "SÜRE", "TRACE"};
        List<LogRepository.Entry> rows = new ArrayList<>();
        void set(List<LogRepository.Entry> value) { rows = new ArrayList<>(value); fireTableDataChanged(); }
        String[] lines(int row, int column) {
            LogRepository.Entry e = rows.get(row);
            return column == 0 ? new String[] {e.createdAt() == null ? "" : CLOCK.format(e.createdAt()), (e.createdAt() == null ? "" : DAY.format(e.createdAt())) + " · #" + e.id()}
                : new String[] {e.targetName(), nz(e.operation())};
        }
        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int c) { return COLUMNS[c]; }
        @Override public Class<?> getColumnClass(int c) { return c == 4 ? Long.class : c == 5 ? Integer.class : String.class; }
        @Override public Object getValueAt(int r, int c) {
            LogRepository.Entry e = rows.get(r);
            return switch (c) {
                case 0 -> e.createdAt() == null ? "" : TIME.format(e.createdAt()); case 1 -> e.outcome(); case 2 -> e.targetType();
                case 3 -> e.targetName(); case 4 -> e.ruleId(); case 5 -> e.httpStatus(); case 6 -> e.durationMs() + " ms";
                case 7 -> e.traceId();
                default -> null;
            };
        }
    }
}
