package com.brsvs.miragemanager.ui;

import com.brsvs.mirage.core.Invocation;
import com.brsvs.mirage.core.Rule;
import com.brsvs.miragemanager.KnownTargets;
import com.brsvs.miragemanager.RuleDraft;
import com.brsvs.miragemanager.RuleGuide;
import com.brsvs.miragemanager.RuleGuide.Use;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Form + per-content JSON editors for one rule. Only fields and contents that the selected target type and action
 * actually use are shown (see {@link RuleGuide}); a live sentence explains what the rule will do.
 */
final class RuleEditor extends JPanel {
    interface Listener {
        void save(RuleDraft draft);
        void validate(RuleDraft draft);
        void preview(RuleDraft draft);
        void revert(RuleDraft draft);
    }

    private final ObjectMapper mapper;
    private final JLabel header = new JLabel();
    private final JTextField name = new JTextField(), code = new JTextField(), targetName = new JTextField(), methodName = new JTextField(),
        pathPattern = new JTextField(), priority = new JTextField(6), httpStatus = new JTextField(6), delayMs = new JTextField(6);
    private final JCheckBox enabled = new JCheckBox("Aktif"), logBody = new JCheckBox("İçeriği logla");
    private final JComboBox<Invocation.TargetType> targetType = new JComboBox<>(Invocation.TargetType.values());
    private final JComboBox<Rule.Action> action = new JComboBox<>(Rule.Action.values());
    private final JComboBox<String> httpMethod = new JComboBox<>(new String[] {"", "GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"});
    private final JTabbedPane contentTabs = new JTabbedPane();
    private final Map<String, JTextArea> contentAreas = new LinkedHashMap<>();
    private final Map<String, JPanel> tabPanels = new LinkedHashMap<>();
    private final Map<String, JTextArea> tabHelp = new LinkedHashMap<>();
    private final Map<String, JComponent> tabUnused = new LinkedHashMap<>();
    private final Map<String, JTextArea> tabUnusedText = new LinkedHashMap<>();
    private final JLabel problem = new JLabel(" ");
    private final JButton saveButton = new JButton("Kaydet");
    private final JLabel subtitle = new JLabel(" ");
    private final Widgets.Pill revisionPill = new Widgets.Pill(), dirtyPill = new Widgets.Pill();
    private final JTextArea summary = Widgets.paragraph(""), typeHelp = Widgets.paragraph(""), actionHelp = Widgets.paragraph("");
    private final JTextArea warnings = Widgets.paragraph("");
    private final JComponent summaryBox, warningBox;
    private JComponent methodField, httpMethodField, pathField, statusField, delayField;
    private JLabel targetNameLabel, pathLabel;
    private JComponent[] actionButtons = new JComponent[0];
    private JScrollPane formScroll;
    private KnownTargets known = KnownTargets.EMPTY;
    Autocomplete<?> targetSuggest, methodSuggest; // package-private for the window test
    private RuleDraft draft;
    private boolean dirty, loading;

    RuleEditor(ObjectMapper mapper, Listener listener) {
        super(new BorderLayout(0, 10));
        this.mapper = mapper;
        setOpaque(false);
        httpMethod.setEditable(true);
        name.putClientProperty("JTextField.placeholderText", "Ör. Ödeme onayı mock'u");
        code.putClientProperty("JTextField.placeholderText", "PAYMENT_APPROVED");
        methodName.putClientProperty("JTextField.placeholderText", "findCustomer");
        pathPattern.putClientProperty("JTextField.placeholderText", "/payments/**");
        code.setFont(Ui.MONO); pathPattern.setFont(Ui.MONO); methodName.setFont(Ui.MONO);
        for (JTextField f : new JTextField[] {name, code, targetName, methodName, pathPattern}) f.setColumns(8);
        targetType.setRenderer(described(v -> RuleGuide.typeTitle((Invocation.TargetType) v)));
        action.setRenderer(described(v -> RuleGuide.actionTitle((Rule.Action) v)));

        // Header: title + state pills.
        JPanel head = new JPanel(new BorderLayout(10, 0)); head.setOpaque(false);
        header.putClientProperty("FlatLaf.style", "font:bold +5");
        JPanel pills = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); pills.setOpaque(false);
        pills.add(revisionPill); pills.add(dirtyPill);
        JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0)); titleRow.setOpaque(false);
        titleRow.add(header); titleRow.add(pills);
        subtitle.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted");
        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 2)); titles.setOpaque(false);
        titles.add(titleRow); titles.add(subtitle);
        head.add(titles, BorderLayout.CENTER);
        enabled.putClientProperty("FlatLaf.style", "font:bold");
        enabled.setToolTipText("Kapalı kurallar host uygulamada hiç değerlendirilmez.");
        head.add(enabled, BorderLayout.EAST);

        // Live explanation of the rule, plus non-blocking warnings.
        summaryBox = Widgets.callout(summary, Widgets.INDIGO, '', "Bu kural ne yapar?");
        warningBox = Widgets.callout(warnings, Widgets.AMBER, '', "Dikkat");

        // Form: label-above-field, in the order the user thinks: what is mocked → what happens → naming.
        targetNameLabel = new JLabel();
        pathLabel = new JLabel();
        methodField = field("Bean metodu", methodName, 2, RuleGuide.METHOD_HELP);
        httpMethodField = field("HTTP metodu", httpMethod, 1, RuleGuide.HTTP_METHOD_HELP);
        pathField = field(pathLabel, "Path", pathPattern, 3, null);
        statusField = field("HTTP durum kodu", httpStatus, 1, "Yanıtın HTTP durum kodu (100–599), ör. 200, 404, 500.");
        delayField = field("Gecikme (ms)", delayMs, 1, RuleGuide.DELAY_HELP);

        JPanel form = new JPanel(); form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.add(left(Widgets.section("1 · Ne mock'lanacak?")));
        form.add(row(field("Hedef tipi", targetType, 2, null), field(targetNameLabel, "Hedef adı", targetName, 3, null), methodField));
        form.add(indent(typeHelp));
        form.add(row(httpMethodField, pathField));
        form.add(left(Widgets.section("2 · Ne olacak?")));
        form.add(row(field("Aksiyon", action, 2, null), statusField, delayField,
            field("Öncelik", priority, 1, RuleGuide.PRIORITY_HELP)));
        form.add(indent(actionHelp));
        form.add(left(Widgets.section("3 · Kural bilgileri")));
        form.add(row(field("Kural adı", name, 3, "Listede görünen açıklayıcı ad."),
            field("Kod", code, 2, "Benzersiz teknik ad (RULE_CODE); loglarda ve dışa aktarmada kullanılır."),
            field(" ", logBody, 1, RuleGuide.LOG_HELP)));

        contentTabs.putClientProperty("JTabbedPane.tabType", "underlined");
        contentTabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        contentTabs.putClientProperty("FlatLaf.style", "background:$Mirage.card");
        for (String type : RuleDraft.CONTENT_TYPES) buildTab(type);

        for (JTextComponent c : new JTextComponent[] {name, code, targetName, methodName, pathPattern, priority, httpStatus, delayMs,
            (JTextComponent) httpMethod.getEditor().getEditorComponent()}) watch(c);
        for (AbstractButton b : new AbstractButton[] {enabled, logBody}) b.addActionListener(e -> changed());
        targetType.addActionListener(e -> { changed(); updateRelevance(); });
        action.addActionListener(e -> { changed(); updateRelevance(); });
        httpMethod.addActionListener(e -> changed());

        attachSuggestions();

        JButton validate = Widgets.secondary("Doğrula", Widgets.CHECK, () -> withDraft(listener::validate));
        JButton preview = Widgets.secondary("Önizle", Widgets.PLAY, () -> withDraft(listener::preview));
        preview.setToolTipText("Yanıt gövdesini örnek bir girdiyle üretir; yalnızca 'Mock yanıt döndür' için.");
        JButton revert = Widgets.ghost("Vazgeç", Widgets.UNDO, () -> { if (draft != null) listener.revert(draft); });
        Icon saveIcon = Widgets.icon(Widgets.SAVE, 14); if (saveIcon != null) { saveButton.setIcon(saveIcon); saveButton.setIconTextGap(8); }
        saveButton.putClientProperty("FlatLaf.style", "background:$Mirage.accent; foreground:#FFFFFF; borderWidth:0; focusWidth:0; font:bold");
        saveButton.addActionListener(e -> withDraft(listener::save));
        actionButtons = new JComponent[] {validate, preview, revert};

        JPanel top = new JPanel(); top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        for (JComponent c : new JComponent[] {head, summaryBox, warningBox, form}) { c.setAlignmentX(0); top.add(c); top.add(Box.createVerticalStrut(8)); }
        JPanel center = new JPanel(new BorderLayout(0, 4)); center.setOpaque(false);
        center.add(left(Widgets.section("4 · Tanımlar")), BorderLayout.NORTH);
        center.add(contentTabs, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); actions.setOpaque(false);
        actions.add(revert); actions.add(validate); actions.add(preview); actions.add(saveButton);
        JPanel bottom = new JPanel(new BorderLayout(12, 0)); bottom.setOpaque(false);
        bottom.setBorder(BorderFactory.createCompoundBorder(Widgets.line(1, 0, 0, 0), new EmptyBorder(12, 0, 0, 0)));
        problem.putClientProperty("FlatLaf.style", "foreground:$Mirage.danger; font:bold");
        bottom.add(problem, BorderLayout.CENTER); bottom.add(actions, BorderLayout.EAST);

        // The whole form scrolls; the JSON editor keeps a usable height instead of being squeezed by the help texts.
        contentTabs.setPreferredSize(new Dimension(10, 340));
        JPanel scrollBody = new WidthTrackingPanel(new BorderLayout(0, 6));
        scrollBody.add(top, BorderLayout.NORTH); scrollBody.add(center, BorderLayout.CENTER);
        scrollBody.setBorder(new EmptyBorder(0, 0, 0, 8));
        formScroll = Widgets.scroll(scrollBody);
        add(formScroll, BorderLayout.CENTER); add(bottom, BorderLayout.SOUTH);
        show(null);
    }

    // ---- content tabs -------------------------------------------------------------------------------------------------

    private void buildTab(String type) {
        JTextArea area = Ui.jsonArea();
        contentAreas.put(type, area);
        watch(area);
        JTextArea help = Widgets.paragraph("");
        help.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted");
        tabHelp.put(type, help);

        JTextArea unusedText = Widgets.paragraph("");
        tabUnusedText.put(type, unusedText);
        JButton clear = Widgets.secondary("Temizle", Widgets.DELETE, () -> setContent(type, ""));
        JPanel unused = new JPanel(new BorderLayout(8, 0)); unused.setOpaque(false);
        unused.add(Widgets.callout(unusedText, Widgets.AMBER, '', "Bu kuralda kullanılmıyor"), BorderLayout.CENTER);
        JPanel clearWrap = new JPanel(new GridBagLayout()); clearWrap.setOpaque(false); clearWrap.add(clear);
        unused.add(clearWrap, BorderLayout.EAST);
        tabUnused.put(type, unused);

        JButton example = Widgets.ghost("Örnek ekle", Widgets.ADD, () -> insertExample(type));
        example.setToolTipText("Seçili hedef tipine uygun örnek tanımı ekler");
        JButton format = Widgets.ghost("Biçimlendir", Widgets.FORMAT, () -> format(type));
        JLabel technical = Widgets.muted(type);
        technical.setFont(Ui.MONO.deriveFont(11f));
        technical.setToolTipText("Veritabanındaki teknik içerik adı (MOCK_CONTENT.CONTENT_TYPE)");
        JPanel tools = new JPanel(new BorderLayout()); tools.setOpaque(false);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0)); buttons.setOpaque(false);
        buttons.add(example); buttons.add(format);
        tools.add(technical, BorderLayout.WEST); tools.add(buttons, BorderLayout.EAST);

        JPanel north = new JPanel(); north.setOpaque(false); north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        north.setBorder(new EmptyBorder(10, 0, 0, 0));
        for (JComponent c : new JComponent[] {unused, help, tools}) { c.setAlignmentX(0); north.add(c); north.add(Box.createVerticalStrut(6)); }
        JPanel tab = new JPanel(new BorderLayout(0, 2)); tab.setOpaque(false);
        tab.add(north, BorderLayout.NORTH); tab.add(Widgets.codeBox(area), BorderLayout.CENTER);
        tabPanels.put(type, tab);
    }

    /** Shows used contents, plus unused ones that still hold text (flagged), keeping the current tab if possible. */
    private void rebuildTabs() {
        Invocation.TargetType t = selectedType(); Rule.Action a = selectedAction();
        String selected = selectedContentType();
        contentTabs.removeAll();
        for (String type : RuleDraft.CONTENT_TYPES) {
            Use use = RuleGuide.content(type, t, a);
            boolean filled = !contentAreas.get(type).getText().isBlank();
            if (use == Use.UNUSED && !filled) continue;
            contentTabs.addTab(tabTitle(type, use, filled), tabPanels.get(type));
            contentTabs.setToolTipTextAt(contentTabs.getTabCount() - 1, type + " · " + (use == Use.REQUIRED ? "zorunlu" : use == Use.OPTIONAL ? "isteğe bağlı" : "kullanılmıyor"));
            tabHelp.get(type).setText(RuleGuide.contentHelp(type, t, a));
            tabUnused.get(type).setVisible(use == Use.UNUSED);
            tabUnusedText.get(type).setText(RuleGuide.unusedReason(type, t, a) + " Kaydedilirse veritabanında kalır ama çalışmaz.");
        }
        int index = selected == null ? -1 : contentTabs.indexOfComponent(tabPanels.get(selected));
        if (index < 0) index = contentTabs.indexOfComponent(tabPanels.get(preferredTab(t, a)));
        if (index >= 0) contentTabs.setSelectedIndex(index);
    }
    private static String tabTitle(String type, Use use, boolean filled) {
        return (use == Use.UNUSED ? "⚠ " : "") + RuleGuide.contentTitle(type) + (use == Use.REQUIRED ? " *" : "") + (filled ? "  ●" : "");
    }
    private void refreshTabTitles() {
        for (int i = 0; i < contentTabs.getTabCount(); i++) {
            String type = typeOf(contentTabs.getComponentAt(i));
            contentTabs.setTitleAt(i, tabTitle(type, RuleGuide.content(type, selectedType(), selectedAction()), !contentAreas.get(type).getText().isBlank()));
        }
    }
    private String selectedContentType() { Component c = contentTabs.getSelectedComponent(); return c == null ? null : typeOf(c); }
    private String typeOf(Component c) {
        for (var e : tabPanels.entrySet()) if (e.getValue() == c) return e.getKey();
        return null;
    }
    private static String preferredTab(Invocation.TargetType t, Rule.Action a) {
        if (a == Rule.Action.THROW) return "EXCEPTION";
        if (a == Rule.Action.PROCEED) return "MATCH";
        return "RESPONSE";
    }
    private void insertExample(String type) {
        JTextArea area = contentAreas.get(type);
        if (!area.getText().isBlank() && JOptionPane.showConfirmDialog(this, RuleGuide.contentTitle(type) + " içeriği örnekle değiştirilsin mi?",
            "Örnek ekle", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        setContent(type, RuleGuide.example(type, selectedType()));
        if (type.equals("DATASET") && !contentAreas.get("RESPONSE").getText().contains("$dataset"))
            showProblem("Veri seti eklendi. Yanıt gövdesinde {\"$dataset\":\"customers\", …} ile kullanın.");
    }
    private void format(String type) {
        JTextArea area = contentAreas.get(type);
        if (area.getText().isBlank()) return;
        try {
            JsonNode json = mapper.readTree(area.getText());
            area.setText(RuleDraft.pretty(mapper, json)); area.setCaretPosition(0); showProblem(null);
        } catch (Exception e) { showProblem(RuleGuide.contentTitle(type) + " geçerli JSON değil: " + Ui.message(e).lines().findFirst().orElse("")); }
    }

    // ---- relevance & live guide ---------------------------------------------------------------------------------------

    private Invocation.TargetType selectedType() { return (Invocation.TargetType) targetType.getSelectedItem(); }
    private Rule.Action selectedAction() { return (Rule.Action) action.getSelectedItem(); }

    private void updateRelevance() {
        Invocation.TargetType t = selectedType(); Rule.Action a = selectedAction();
        methodField.setVisible(RuleGuide.methodName(t) != Use.UNUSED);
        httpMethodField.setVisible(RuleGuide.httpRouting(t) != Use.UNUSED);
        pathField.setVisible(RuleGuide.httpRouting(t) != Use.UNUSED);
        statusField.setVisible(RuleGuide.httpStatus(t, a) != Use.UNUSED);
        delayField.setVisible(RuleGuide.delay(a) != Use.UNUSED);
        typeHelp.setText(RuleGuide.typeHelp(t));
        actionHelp.setText(RuleGuide.actionHelp(t, a));
        targetNameLabel.setToolTipText(RuleGuide.targetNameHelp(t));
        targetName.setToolTipText(RuleGuide.targetNameHelp(t));
        targetName.putClientProperty("JTextField.placeholderText", switch (t) {
            case BEAN -> "customerService"; case FEIGN -> "payment-service"; case HTTP_IN -> "customer-api"; });
        pathLabel.setToolTipText(RuleGuide.pathHelp(t));
        pathPattern.setToolTipText(RuleGuide.pathHelp(t));
        rebuildTabs();
        updateGuide();
        revalidate(); repaint();
    }
    private void updateGuide() {
        if (draft == null) { summaryBox.setVisible(false); warningBox.setVisible(false); return; }
        RuleDraft d = read();
        summary.setText(RuleGuide.summary(d));
        summaryBox.setVisible(true);
        List<String> w = RuleGuide.warnings(d);
        warnings.setText(String.join("\n", w.stream().map(s -> "• " + s).toList()));
        warningBox.setVisible(!w.isEmpty());
    }
    /** Visible state for tests. */
    List<String> visibleContentTabs() {
        List<String> r = new java.util.ArrayList<>();
        for (int i = 0; i < contentTabs.getTabCount(); i++) r.add(typeOf(contentTabs.getComponentAt(i)));
        return r;
    }
    boolean isFieldVisible(String field) {
        return switch (field) {
            case "methodName" -> methodField.isVisible(); case "path" -> pathField.isVisible();
            case "httpStatus" -> statusField.isVisible(); case "delay" -> delayField.isVisible();
            default -> true;
        };
    }
    String summaryText() { return summary.getText(); }
    String warningText() { return warningBox.isVisible() ? warnings.getText() : ""; }

    // ---- suggestions --------------------------------------------------------------------------------------------------

    /** Suggestions come from existing rules and recent invocation logs (see {@link KnownTargets}). */
    void setKnownTargets(KnownTargets value) { known = value == null ? KnownTargets.EMPTY : value; }

    private void attachSuggestions() {
        targetSuggest = Autocomplete.attach(targetName, "Bilinen hedefler", () -> {
            var current = selectedType();
            var items = new java.util.ArrayList<Autocomplete.Item<Invocation.TargetType>>();
            for (var t : known.targets(null)) items.add(new Autocomplete.Item<>(t.name(), t.detail(), t.type().name(), t.name(), t.type()));
            items.sort(java.util.Comparator.comparing(i -> i.payload() != current)); // current type first, usage order kept
            return items;
        }, item -> { if (targetType.getSelectedItem() != item.payload()) targetType.setSelectedItem(item.payload()); });

        methodSuggest = Autocomplete.attach(methodName, "Bu bean'in bilinen metotları", () -> {
            var items = new java.util.ArrayList<Autocomplete.Item<KnownTargets.Operation>>();
            for (var op : known.operations(Invocation.TargetType.BEAN, targetName.getText()))
                if (op.method() != null) items.add(new Autocomplete.Item<>(op.label(), op.detail(), op.source(), op.method(), op));
            return items;
        }, item -> {
            var signature = item.payload().signature();
            if (targetName.getText().isBlank()) targetName.setText(item.payload().target());
            if (signature != null) setContent("TARGET_SIGNATURE", RuleDraft.pretty(mapper, signature));
            else if (contentAreas.get("TARGET_SIGNATURE").getText().isBlank()) {
                setContent("TARGET_SIGNATURE", "[]");
                showProblem("Bu metodun parametre tipleri loglarda yok: Metot imzası sekmesine sınıf adlarını yazın.");
            }
        });

        Autocomplete.attach(pathPattern, "Bu hedefin bilinen çağrıları", () -> {
            var type = selectedType();
            var items = new java.util.ArrayList<Autocomplete.Item<KnownTargets.Operation>>();
            if (type == Invocation.TargetType.BEAN) return items;
            for (var op : known.operations(type, targetName.getText()))
                if (op.path() != null) items.add(new Autocomplete.Item<>(op.path(), op.detail(), op.method() == null ? "*" : op.method(), op.path(), op));
            items.sort(java.util.Comparator.comparing(i -> i.payload().path())); // OpenAPI adds many paths: keep them findable
            return items;
        }, item -> {
            if (item.payload().method() != null) httpMethod.setSelectedItem(item.payload().method());
            if (targetName.getText().isBlank()) targetName.setText(item.payload().target());
        });
    }
    private void setContent(String type, String text) {
        JTextArea area = contentAreas.get(type);
        area.setText(text); area.setCaretPosition(0);
        rebuildTabs(); updateGuide();
    }

    // ---- layout helpers -----------------------------------------------------------------------------------------------

    private static ListCellRenderer<Object> described(java.util.function.Function<Object, String> title) {
        DefaultListCellRenderer base = new DefaultListCellRenderer();
        return (list, value, index, selected, focus) -> {
            JLabel l = (JLabel) base.getListCellRendererComponent(list, value, index, selected, focus);
            if (value != null) l.setText(index < 0 ? title.apply(value)
                : "<html>" + title.apply(value) + " <span style='color:" + hex("Mirage.muted") + "'>· " + value + "</span></html>");
            return l;
        };
    }
    private static String hex(String key) { return String.format("#%06X", Theme.color(key).getRGB() & 0xFFFFFF); }
    private static JComponent left(JComponent c) {
        JPanel p = new JPanel(new BorderLayout()); p.setOpaque(false); p.add(c, BorderLayout.WEST);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, c.getPreferredSize().height));
        p.setAlignmentX(0);
        return p;
    }
    /** Fills the viewport width (so text wraps) and at least its height (so the JSON editor grows with the window). */
    private static final class WidthTrackingPanel extends JPanel implements Scrollable {
        WidthTrackingPanel(LayoutManager layout) { super(layout); setOpaque(false); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
        public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 32; }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport v && v.getHeight() > getPreferredSize().height;
        }
    }
    private static JComponent indent(JTextArea help) {
        help.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted; font:-1");
        JPanel p = new JPanel(new BorderLayout()) {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
        };
        p.setOpaque(false); p.setBorder(new EmptyBorder(4, 0, 8, 0)); p.setAlignmentX(0);
        p.add(help, BorderLayout.CENTER);
        return p;
    }
    private static JComponent field(String label, JComponent input, int weight, String help) { return field(new JLabel(), label, input, weight, help); }
    /** Label-above-field cell; an ⓘ on the label explains the field on hover. weight is its relative width in the row. */
    private static JComponent field(JLabel l, String label, JComponent input, int weight, String help) {
        JPanel p = new JPanel(new BorderLayout(0, 4)); p.setOpaque(false);
        l.setText(label);
        l.putClientProperty("FlatLaf.style", "font:-1; foreground:$Mirage.muted");
        Icon info = Widgets.icon('', 11);
        if (info != null && !label.isBlank()) { l.setIcon(info); l.setHorizontalTextPosition(SwingConstants.LEFT); l.setIconTextGap(4); }
        if (help != null) { l.setToolTipText(help); input.setToolTipText(help); }
        p.add(l, BorderLayout.NORTH); p.add(input, BorderLayout.CENTER);
        p.putClientProperty("weight", weight);
        if (input instanceof JCheckBox) input.setOpaque(false);
        return p;
    }
    private static JComponent row(JComponent... cells) {
        JPanel p = new JPanel(new GridBagLayout()); p.setOpaque(false);
        for (int i = 0; i < cells.length; i++) {
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = i; c.fill = GridBagConstraints.HORIZONTAL; c.anchor = GridBagConstraints.NORTHWEST;
            c.weightx = (Integer) cells[i].getClientProperty("weight"); c.insets = new Insets(0, 0, 0, 12);
            p.add(cells[i], c);
        }
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height + 4));
        p.setAlignmentX(0);
        return p;
    }
    private void watch(JTextComponent c) {
        c.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { changed(); }
            public void removeUpdate(DocumentEvent e) { changed(); }
            public void changedUpdate(DocumentEvent e) { changed(); }
        });
    }
    private void changed() {
        if (loading || draft == null) return;
        if (!dirty) { dirty = true; updateHeader(); }
        refreshTabTitles();
        updateGuide();
    }

    // ---- state --------------------------------------------------------------------------------------------------------

    /** Shows a draft; null shows the empty state. */
    void show(RuleDraft value) {
        loading = true;
        try {
            draft = value; dirty = false; problem.setText(" ");
            boolean has = value != null;
            setFieldsEnabled(has);
            RuleDraft d = has ? value : new RuleDraft();
            name.setText(d.name); code.setText(d.code); enabled.setSelected(d.enabled); targetType.setSelectedItem(d.targetType);
            targetName.setText(d.targetName); methodName.setText(d.methodName); httpMethod.setSelectedItem(d.httpMethod);
            pathPattern.setText(d.pathPattern); priority.setText(d.priority); action.setSelectedItem(d.action);
            httpStatus.setText(d.httpStatus); delayMs.setText(d.delayMs); logBody.setSelected(d.logBody);
            d.contents.forEach((type, text) -> { JTextArea a = contentAreas.get(type); a.setText(text); a.setCaretPosition(0); });
            for (JTextField f : new JTextField[] {name, code, targetName, methodName, pathPattern}) f.setCaretPosition(0);
            contentTabs.removeAll(); // let rebuildTabs pick the most useful tab for this rule
        } finally { loading = false; }
        updateHeader(); updateRelevance();
        if (value != null) {
            String first = firstFilled(value);
            int index = first == null ? -1 : contentTabs.indexOfComponent(tabPanels.get(first));
            if (index >= 0) contentTabs.setSelectedIndex(index);
        }
        // Start at the top, not wherever the carets scrolled the view.
        formScroll.getViewport().setViewPosition(new Point(0, 0));
    }
    RuleDraft current() { return draft; }
    boolean isDirty() { return draft != null && dirty; }
    void markClean() { dirty = false; updateHeader(); }
    void showProblem(String text) { problem.setText(text == null || text.isBlank() ? " " : text); }

    /** Reads the form into a fresh draft carrying the shown rule's id and revision. */
    RuleDraft read() {
        RuleDraft d = new RuleDraft();
        RuleDraft base = draft == null ? new RuleDraft() : draft;
        d.id = base.id; d.revision = base.revision;
        d.name = name.getText(); d.code = code.getText(); d.enabled = enabled.isSelected();
        d.targetType = selectedType(); d.targetName = targetName.getText();
        d.methodName = methodName.getText(); Object m = httpMethod.getEditor().getItem(); d.httpMethod = m == null ? "" : m.toString();
        d.pathPattern = pathPattern.getText(); d.priority = priority.getText(); d.action = selectedAction();
        d.httpStatus = httpStatus.getText(); d.delayMs = delayMs.getText(); d.logBody = logBody.isSelected();
        contentAreas.forEach((type, area) -> d.contents.put(type, area.getText()));
        return d;
    }

    /** Selects the tab or field mentioned by a draft error. */
    void focus(String field) {
        if (tabPanels.containsKey(field)) {
            int index = contentTabs.indexOfComponent(tabPanels.get(field));
            if (index >= 0) { contentTabs.setSelectedIndex(index); contentAreas.get(field).requestFocusInWindow(); }
            return;
        }
        JComponent c = switch (field) { case "priority" -> priority; case "httpStatus" -> httpStatus; case "delayMs" -> delayMs; default -> null; };
        if (c != null) c.requestFocusInWindow();
    }

    private void withDraft(java.util.function.Consumer<RuleDraft> consumer) {
        if (draft == null) return;
        showProblem(null);
        consumer.accept(read());
    }
    private void updateHeader() {
        if (draft == null) {
            header.setText("Kural seçilmedi"); subtitle.setText("Listeden bir kural seçin veya yeni kural oluşturun.");
            revisionPill.set("", null); dirtyPill.set("", null); return;
        }
        header.setText(draft.id == 0 ? "Yeni kural" : draft.code.isBlank() ? "#" + draft.id : draft.code);
        subtitle.setText(draft.id == 0 ? "Kaydedilene kadar veritabanına yazılmaz." : "#" + draft.id + " · " + draft.name);
        revisionPill.set(draft.id == 0 ? "taslak" : "rev " + draft.revision, Widgets.INDIGO);
        dirtyPill.set(dirty ? "kaydedilmedi" : "", Widgets.AMBER);
        revalidate(); repaint();
    }
    private void setFieldsEnabled(boolean on) {
        for (JComponent c : new JComponent[] {name, code, enabled, targetType, targetName, methodName, httpMethod, pathPattern, priority,
            action, httpStatus, delayMs, logBody, saveButton}) c.setEnabled(on);
        for (JComponent c : actionButtons) c.setEnabled(on);
        contentAreas.values().forEach(a -> a.setEditable(on));
    }
    private static String firstFilled(RuleDraft d) {
        String preferred = preferredTab(d.targetType, d.action);
        if (!d.contents.get(preferred).isBlank()) return preferred;
        for (String type : RuleDraft.CONTENT_TYPES)
            if (!d.contents.get(type).isBlank() && RuleGuide.content(type, d.targetType, d.action) != Use.UNUSED) return type;
        return preferred;
    }
}
