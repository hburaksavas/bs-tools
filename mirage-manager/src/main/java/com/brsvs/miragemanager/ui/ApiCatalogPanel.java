package com.brsvs.miragemanager.ui;

import com.brsvs.miragemanager.ManagerBackend;
import com.brsvs.miragemanager.RuleDraft;
import com.brsvs.miragemanager.RuleGuide;
import com.brsvs.miragemanager.openapi.ApiIndex;
import com.brsvs.miragemanager.openapi.ApiSpec;
import com.brsvs.miragemanager.openapi.SpecCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * OpenAPI catalog: several documents, each bound to one Mirage target. Lists every operation of every document
 * (or of one), marks calls that already have a rule, are defined by two documents, or cannot be mocked, and turns
 * the chosen response of an operation into an unsaved rule draft.
 */
final class ApiCatalogPanel extends JPanel {
    interface Listener {
        void createFromApi(RuleDraft draft, String previewInput);
        void openRule(long id);
    }
    static final char API = '';
    private static final String ALL = "Tüm tanımlar";

    private final ManagerBackend backend;
    private final ObjectMapper mapper;
    private final Listener listener;
    private final DefaultListModel<Object> specs = new DefaultListModel<>();
    private final JList<Object> specList = new JList<>(specs);
    private final Model model = new Model();
    private final JTable table = new JTable(model);
    private final JTextField search = new JTextField(18);
    private final JComboBox<String> methodFilter = new JComboBox<>(new String[] {"Tüm metotlar", "GET", "POST", "PUT", "PATCH", "DELETE"});
    private final JCheckBox onlySupported = new JCheckBox("Yalnızca mock'lanabilenler");
    private final JLabel count = Widgets.muted(" ");
    private final JLabel detailTitle = Widgets.title("Endpoint seçin", 15);
    private final JTextArea detailLine = Widgets.paragraph("");
    private final JTextArea stateText = Widgets.paragraph("");
    private final JComponent stateBox;
    private final JComboBox<ApiSpec.Resp> responses = new JComboBox<>();
    private final JTextArea bodyPreview = Ui.jsonArea();
    private final JTextArea responseNote = Widgets.paragraph("");
    private final JButton createDraft, openRule, editSpec, refetchSpec, removeSpec;
    private final JPanel detailBody = new JPanel(new BorderLayout(0, 10));
    private final JLabel emptyHint = Widgets.muted(" ");
    private ApiIndex index = ApiIndex.EMPTY;
    private ApiIndex.Row selected;

    ApiCatalogPanel(ManagerBackend backend, ObjectMapper mapper, Listener listener) {
        super(new BorderLayout(0, 18));
        this.backend = backend; this.mapper = mapper; this.listener = listener;
        setOpaque(false);
        setBorder(new EmptyBorder(26, 28, 24, 28));

        // Header
        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 4)); titles.setOpaque(false);
        titles.add(Widgets.title("API kataloğu", 24)); titles.add(count);
        JPanel header = new JPanel(new BorderLayout()); header.setOpaque(false);
        header.add(titles, BorderLayout.WEST);
        JPanel headActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); headActions.setOpaque(false);
        headActions.add(Widgets.secondary("Yenile", Widgets.REFRESH, this::refresh));
        headActions.add(Widgets.primary("Tanım ekle", Widgets.ADD, this::addSpec));
        header.add(headActions, BorderLayout.EAST);

        // Left: documents
        specList.setCellRenderer(new SpecRenderer());
        specList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        specList.putClientProperty("FlatLaf.style", "background:$Mirage.card; selectionBackground:$Mirage.accentSoft; selectionForeground:$Label.foreground");
        specList.addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) { updateSpecButtons(); applyFilter(); } });
        editSpec = Widgets.ghost("Düzenle", (char) 0, this::editSpec);
        refetchSpec = Widgets.ghost("Yeniden oku", Widgets.REFRESH, this::refetchSpec);
        refetchSpec.setToolTipText("Dosyayı / URL'i yeniden okur; katalogdaki kopyayı günceller");
        removeSpec = Widgets.danger("Kaldır", Widgets.DELETE, this::removeSpec);
        JPanel specActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0)); specActions.setOpaque(false);
        specActions.setBorder(BorderFactory.createCompoundBorder(Widgets.line(1, 0, 0, 0), new EmptyBorder(10, 6, 10, 6)));
        specActions.add(editSpec); specActions.add(refetchSpec); specActions.add(removeSpec);
        JLabel specCaption = Widgets.section("Tanımlar"); specCaption.setBorder(new EmptyBorder(14, 16, 8, 16));
        Widgets.Card specCard = new Widgets.Card(new BorderLayout(), 0);
        JScrollPane specScroll = Widgets.scroll(specList);
        specCard.add(specCaption, BorderLayout.NORTH); specCard.add(specScroll, BorderLayout.CENTER); specCard.add(specActions, BorderLayout.SOUTH);
        specCard.setPreferredSize(new Dimension(320, 10));

        // Right: operations
        search.putClientProperty("JTextField.placeholderText", "Path, özet, operationId veya hedef ara…");
        search.putClientProperty("JTextField.showClearButton", true);
        Icon searchIcon = Widgets.icon(Widgets.SEARCH, 13);
        if (searchIcon != null) search.putClientProperty("JTextField.leadingIcon", searchIcon);
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
        });
        methodFilter.addActionListener(e -> applyFilter());
        onlySupported.setOpaque(false);
        onlySupported.addActionListener(e -> applyFilter());
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0)); filters.setOpaque(false);
        filters.setBorder(new EmptyBorder(16, 16, 12, 16));
        filters.add(search); filters.add(methodFilter); filters.add(onlySupported);

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        Widgets.styleTable(table);
        table.setRowHeight(52);
        int[] widths = {90, 380, 220, 120};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.getColumnModel().getColumn(0).setCellRenderer(new Widgets.PillRenderer(Object::toString));
        table.getColumnModel().getColumn(1).setCellRenderer(new Widgets.StackRenderer(row -> model.lines(row, 1)));
        table.getColumnModel().getColumn(2).setCellRenderer(new Widgets.StackRenderer(row -> model.lines(row, 2)));
        table.getColumnModel().getColumn(3).setCellRenderer(new Widgets.PillRenderer(Object::toString));
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showRow(); });
        JScrollPane tableScroll = Widgets.scroll(table);
        tableScroll.setBorder(Widgets.line(1, 0, 0, 0));
        Widgets.Card opsCard = new Widgets.Card(new BorderLayout(), 0);
        opsCard.add(filters, BorderLayout.NORTH); opsCard.add(tableScroll, BorderLayout.CENTER);

        // Detail
        createDraft = Widgets.primary("Kural taslağı oluştur", Widgets.ADD, this::createDraft);
        createDraft.setToolTipText("Seçilen yanıtla kapalı, kaydedilmemiş bir kural açar; kaydetmeden veritabanına yazılmaz");
        openRule = Widgets.secondary("Kurala git", Widgets.RULES, () -> {
            if (selected != null && !selected.exactRules().isEmpty()) listener.openRule(selected.exactRules().get(0).rule().id());
        });
        responses.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                super.getListCellRendererComponent(l, v, i, s, f);
                if (v instanceof ApiSpec.Resp r) setText(r.label());
                return this;
            }
        });
        responses.addActionListener(e -> showResponse());
        bodyPreview.setEditable(false);
        stateBox = Widgets.callout(stateText, Widgets.AMBER, '', "Dikkat");
        detailLine.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted");
        responseNote.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted; font:-1");

        JPanel head = new JPanel(new BorderLayout(8, 4)); head.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0)); buttons.setOpaque(false);
        buttons.add(openRule); buttons.add(createDraft);
        head.add(detailTitle, BorderLayout.CENTER); head.add(buttons, BorderLayout.EAST); head.add(detailLine, BorderLayout.SOUTH);
        JPanel responseRow = new JPanel(new BorderLayout(10, 0)); responseRow.setOpaque(false);
        JLabel responseLabel = new JLabel("Yanıt"); responseLabel.putClientProperty("FlatLaf.style", "font:-1; foreground:$Mirage.muted");
        responseRow.add(responseLabel, BorderLayout.WEST); responseRow.add(responses, BorderLayout.CENTER);
        JPanel north = new JPanel(); north.setOpaque(false); north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        for (JComponent c : new JComponent[] {stateBox, responseRow, responseNote}) {
            c.setAlignmentX(0); north.add(c); north.add(Box.createVerticalStrut(8));
            if (c != stateBox) c.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height + 40));
        }
        detailBody.setOpaque(false);
        detailBody.add(north, BorderLayout.NORTH); detailBody.add(Widgets.codeBox(bodyPreview), BorderLayout.CENTER);
        Widgets.Card detailCard = new Widgets.Card(new BorderLayout(0, 12), 18);
        detailCard.add(head, BorderLayout.NORTH); detailCard.add(detailBody, BorderLayout.CENTER);
        emptyHint.setHorizontalAlignment(SwingConstants.CENTER);

        JSplitPane right = new JSplitPane(JSplitPane.VERTICAL_SPLIT, opsCard, detailCard);
        Widgets.proportional(right, 0.5); right.setBorder(null); right.setOpaque(false); right.setDividerSize(14);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, specCard, right);
        split.setBorder(null); split.setOpaque(false); split.setDividerSize(18); split.setDividerLocation(320);
        add(header, BorderLayout.NORTH); add(split, BorderLayout.CENTER);
        showRow();
        updateSpecButtons();
    }

    // ---- test hooks ---------------------------------------------------------------------------------------------------
    JTable table() { return table; }
    JList<Object> specList() { return specList; }
    int rowCount() { return model.getRowCount(); }
    ApiIndex.Row selectedRow() { return selected; }
    JComboBox<ApiSpec.Resp> responses() { return responses; }

    // ---- data ---------------------------------------------------------------------------------------------------------

    void refresh() {
        String keep = selectedEntryId();
        Ui.async(this, () -> backend.apiIndex(backend.list()), fresh -> {
            index = fresh;
            specs.clear(); specs.addElement(ALL);
            for (ApiIndex.Loaded l : fresh.loaded()) specs.addElement(l);
            int select = 0;
            for (int i = 1; i < specs.size(); i++) if (((ApiIndex.Loaded) specs.get(i)).entry().id().equals(keep)) select = i;
            specList.setSelectedIndex(select);
            long supported = fresh.rows().stream().filter(r -> r.op().supported()).count();
            count.setText(fresh.loaded().size() + " tanım · " + fresh.rows().size() + " endpoint · " + supported
                + " mock'lanabilir · tanımlar yalnızca bu bilgisayarda saklanır (" + backend.catalog().dir() + ")");
            applyFilter();
        });
    }
    private String selectedEntryId() {
        Object v = specList.getSelectedValue();
        return v instanceof ApiIndex.Loaded l ? l.entry().id() : null;
    }
    private ApiIndex.Loaded selectedLoaded() {
        Object v = specList.getSelectedValue();
        return v instanceof ApiIndex.Loaded l ? l : null;
    }
    private void applyFilter() {
        String text = search.getText().trim().toLowerCase(Locale.ROOT);
        String method = methodFilter.getSelectedIndex() == 0 ? null : (String) methodFilter.getSelectedItem();
        List<ApiIndex.Row> rows = new ArrayList<>();
        for (ApiIndex.Row r : index.rows(selectedEntryId())) {
            if (method != null && !method.equals(r.op().method())) continue;
            if (onlySupported.isSelected() && !r.op().supported()) continue;
            if (!text.isEmpty() && !(contains(r.pattern(), text) || contains(r.op().summary(), text) || contains(r.op().operationId(), text)
                || contains(r.entry().targetName(), text) || contains(r.entry().name(), text) || r.op().tags().stream().anyMatch(t -> contains(t, text)))) continue;
            rows.add(r);
        }
        ApiIndex.Row keep = selected;
        model.set(rows);
        int again = keep == null ? -1 : rows.indexOf(keep);
        if (again >= 0) table.setRowSelectionInterval(again, again); else { selected = null; showRow(); }
    }
    private static boolean contains(String s, String text) { return s != null && s.toLowerCase(Locale.ROOT).contains(text); }

    // ---- detail -------------------------------------------------------------------------------------------------------

    private void showRow() {
        int view = table.getSelectedRow();
        selected = view < 0 ? null : model.rows.get(view);
        boolean has = selected != null;
        detailBody.setVisible(has);
        createDraft.setVisible(has); openRule.setVisible(has && !selected.exactRules().isEmpty());
        if (!has) {
            ApiIndex.Loaded l = selectedLoaded();
            detailTitle.setText(index.loaded().isEmpty() ? "Henüz tanım yok" : "Endpoint seçin");
            detailLine.setText(index.loaded().isEmpty()
                ? "\"Tanım ekle\" ile bir OpenAPI 3 veya Swagger 2.0 dosyası / URL'i ekleyin. Her tanım bir Mirage hedefine bağlanır; "
                  + "aynı anda birden fazla servis için tanım tutabilirsiniz."
                : l != null && l.error() != null ? "Bu tanım okunamadı: " + l.error()
                : "Bir endpoint seçin; yanıtını seçip kural taslağı oluşturun.");
            return;
        }
        ApiSpec.Op op = selected.op();
        detailTitle.setText(op.title());
        detailLine.setText(RuleGuide.typeTitle(selected.entry().targetType()) + " · " + selected.entry().targetName() + " · "
            + op.method() + " " + selected.pattern() + " · öncelik " + ApiIndex.priority(selected.pattern())
            + (op.operationId() == null ? "" : " · " + op.operationId()) + " · tanım: " + selected.entry().name());
        String detail = selected.stateDetail();
        stateText.setText(detail);
        stateBox.setVisible(!detail.isBlank());
        createDraft.setEnabled(op.supported() && !selected.entry().targetName().isBlank());
        createDraft.setToolTipText(selected.entry().targetName().isBlank() ? "Önce tanıma bir hedef adı verin (Düzenle)" : null);
        responses.removeAllItems();
        for (ApiSpec.Resp r : op.responses()) responses.addItem(r);
        if (op.defaultResponse() != null) responses.setSelectedItem(op.defaultResponse());
        showResponse();
        revalidate(); repaint();
    }
    private void showResponse() {
        ApiSpec.Resp r = (ApiSpec.Resp) responses.getSelectedItem();
        if (selected == null) return;
        if (r == null) { bodyPreview.setText(""); responseNote.setText("Tanımda yanıt yok; taslak boş yanıtla açılır."); return; }
        RuleDraft d = ApiIndex.draft(selected, r, mapper);
        String body = d.contents.get("RESPONSE");
        bodyPreview.setText(body.isBlank() ? "// gövde yok" : body); bodyPreview.setCaretPosition(0);
        List<String> notes = new ArrayList<>();
        notes.add("HTTP " + d.httpStatus + (r.media() == null ? " · gövdesiz" : " · " + r.media()));
        if (!r.supported()) notes.add("Bu yanıt JSON değil; Mirage üretemez.");
        else if (r.media() != null) notes.add(r.fromExample() ? "Gövde tanımdaki örnekten alındı." : "Gövde şemadan üretilen bir iskelet; test verisiyle düzenleyin.");
        if (!d.contents.get("HEADERS").isBlank()) notes.add("Yanıt başlıkları da eklenecek.");
        if (!r.success()) notes.add("Hata yanıtı: eşleşme koşulu eklemezseniz bu hedefe gelen tüm " + selected.op().method() + " çağrılarına uygulanır.");
        responseNote.setText(String.join(" ", notes));
        createDraft.setEnabled(selected.op().supported() && r.supported() && !selected.entry().targetName().isBlank());
    }
    void createDraft() {
        ApiSpec.Resp r = (ApiSpec.Resp) responses.getSelectedItem();
        if (selected == null) return;
        listener.createFromApi(ApiIndex.draft(selected, r, mapper), ApiIndex.previewInput(selected, mapper));
    }

    // ---- documents ----------------------------------------------------------------------------------------------------

    private void updateSpecButtons() {
        ApiIndex.Loaded l = selectedLoaded();
        editSpec.setEnabled(l != null); removeSpec.setEnabled(l != null);
        refetchSpec.setEnabled(l != null && !l.entry().source().startsWith("demo:"));
    }
    private void addSpec() {
        SpecCatalog.Entry added = new SpecDialog(SwingUtilities.getWindowAncestor(this), backend.catalog(), null).showDialog();
        if (added != null) { Widgets.toast(getRootPane(), "Tanım eklendi: " + added.name(), false); selectAfterRefresh(added.id()); }
    }
    private void editSpec() {
        ApiIndex.Loaded l = selectedLoaded();
        if (l == null) return;
        SpecCatalog.Entry changed = new SpecDialog(SwingUtilities.getWindowAncestor(this), backend.catalog(), l.entry()).showDialog();
        if (changed != null) { Widgets.toast(getRootPane(), "Tanım güncellendi", false); selectAfterRefresh(changed.id()); }
    }
    private void refetchSpec() {
        ApiIndex.Loaded l = selectedLoaded();
        if (l == null) return;
        Ui.async(this, () -> {
            String text = SpecCatalog.read(l.entry().source());
            ApiSpec.parse(text); // refuse to replace a working copy with something unreadable
            return backend.catalog().replaceText(l.entry().id(), text);
        }, e -> { Widgets.toast(getRootPane(), "Kaynaktan yeniden okundu: " + e.name(), false); selectAfterRefresh(e.id()); });
    }
    private void removeSpec() {
        ApiIndex.Loaded l = selectedLoaded();
        if (l == null) return;
        int answer = JOptionPane.showConfirmDialog(this, "\"" + l.entry().name() + "\" katalogdan kaldırılsın mı?\n"
            + "Bu tanımdan oluşturulmuş kurallar silinmez; yalnızca bu bilgisayardaki kopya kaldırılır.", "Tanımı kaldır",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) return;
        backend.catalog().remove(l.entry().id());
        refresh();
    }
    private void selectAfterRefresh(String id) {
        specList.clearSelection();
        specs.clear(); specs.addElement(new ApiIndex.Loaded(backend.catalog().find(id).orElseThrow(), null, null));
        specList.setSelectedIndex(0);
        refresh();
    }

    // ---- renderers & model --------------------------------------------------------------------------------------------

    private final class SpecRenderer implements ListCellRenderer<Object> {
        private final JPanel cell = new JPanel(new BorderLayout(0, 3));
        private final JLabel name = new JLabel(), meta = new JLabel(), source = new JLabel();
        SpecRenderer() {
            cell.setBorder(new EmptyBorder(10, 16, 10, 12));
            name.putClientProperty("FlatLaf.style", "font:bold");
            meta.putClientProperty("FlatLaf.style", "font:-1");
            source.putClientProperty("FlatLaf.style", "font:-2");
            JPanel lines = new JPanel(new GridLayout(0, 1, 0, 2)); lines.setOpaque(false);
            lines.add(name); lines.add(meta); lines.add(source);
            cell.add(lines, BorderLayout.CENTER);
        }
        @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selectedCell, boolean focus) {
            cell.setOpaque(true);
            cell.setBackground(selectedCell ? Theme.color("Mirage.accentSoft") : Theme.color("Mirage.card"));
            Color muted = Theme.color("Mirage.muted");
            meta.setForeground(muted); source.setForeground(muted); name.setForeground(UIManager.getColor("Label.foreground"));
            if (value instanceof ApiIndex.Loaded l) {
                name.setText(l.entry().name().isBlank() ? "(adsız)" : l.entry().name());
                if (l.error() != null) { meta.setText("Okunamadı: " + l.error()); meta.setForeground(Theme.color("Mirage.danger")); }
                else meta.setText(l.entry().targetType() + " · " + (l.entry().targetName().isBlank() ? "hedef adı yok" : l.entry().targetName())
                    + " · " + l.operationCount() + " endpoint" + (l.spec() != null && !l.spec().version().isBlank() ? " · v" + l.spec().version() : ""));
                String src = l.entry().source();
                source.setText(src.length() > 46 ? "…" + src.substring(src.length() - 45) : src);
                source.setVisible(true);
            } else {
                name.setText(ALL);
                meta.setText(ApiCatalogPanel.this.index.loaded().size() + " tanım · " + ApiCatalogPanel.this.index.rows().size() + " endpoint");
                source.setText(""); source.setVisible(false);
            }
            cell.setToolTipText(value instanceof ApiIndex.Loaded l ? l.entry().source() : null);
            return cell;
        }
    }

    private static final class Model extends AbstractTableModel {
        private static final String[] COLUMNS = {"METOT", "ENDPOINT", "HEDEF", "DURUM"};
        private List<ApiIndex.Row> rows = List.of();
        void set(List<ApiIndex.Row> value) { rows = List.copyOf(value); fireTableDataChanged(); }
        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int c) { return COLUMNS[c]; }
        @Override public Object getValueAt(int row, int column) {
            ApiIndex.Row r = rows.get(row);
            return switch (column) {
                case 0 -> r.op().method();
                case 1 -> r.pattern();
                case 2 -> r.entry().targetName();
                default -> r.state();
            };
        }
        String[] lines(int row, int column) {
            ApiIndex.Row r = rows.get(row);
            if (column == 1) return new String[] {r.pattern(), (r.op().deprecated() ? "(deprecated) " : "") + (r.op().summary() == null ? "" : r.op().summary())};
            return new String[] {r.entry().targetName().isBlank() ? "—" : r.entry().targetName(), r.entry().targetType() + " · " + r.entry().name()};
        }
    }
}
