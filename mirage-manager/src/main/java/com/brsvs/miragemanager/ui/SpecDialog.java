package com.brsvs.miragemanager.ui;

import com.brsvs.mirage.core.Invocation.TargetType;
import com.brsvs.miragemanager.RuleGuide;
import com.brsvs.miragemanager.openapi.ApiSpec;
import com.brsvs.miragemanager.openapi.SpecCatalog;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.util.Locale;

/** Adds an OpenAPI document to the catalog (or edits one): source, then the Mirage target its calls belong to. */
final class SpecDialog extends JDialog {
    private final SpecCatalog catalog;
    private final SpecCatalog.Entry editing;
    private final JTextField source = new JTextField(), name = new JTextField(), targetName = new JTextField(), basePath = new JTextField();
    private final JComboBox<TargetType> targetType = new JComboBox<>(new TargetType[] {TargetType.FEIGN, TargetType.HTTP_IN});
    private final JTextArea loadInfo = Widgets.paragraph(""), typeHelp = Widgets.paragraph(""), baseHelp = Widgets.paragraph("");
    private final JButton load = Widgets.secondary("Oku", Widgets.IMPORT, this::load);
    private final JButton save = Widgets.primary("Kaydet", Widgets.SAVE, this::save);
    private String loadedText;
    private ApiSpec loadedSpec;
    private SpecCatalog.Entry result;

    SpecDialog(Window owner, SpecCatalog catalog, SpecCatalog.Entry editing) {
        super(owner, editing == null ? "OpenAPI tanımı ekle" : "Tanımı düzenle", ModalityType.APPLICATION_MODAL);
        this.catalog = catalog; this.editing = editing;
        source.putClientProperty("JTextField.placeholderText", "C:\\specs\\payment.yaml  veya  https://servis/v3/api-docs");
        name.putClientProperty("JTextField.placeholderText", "Ör. Payment Service");
        targetName.putClientProperty("JTextField.placeholderText", "payment-service");
        basePath.putClientProperty("JTextField.placeholderText", "/api (boş: önek yok)");
        source.setFont(Ui.MONO); basePath.setFont(Ui.MONO); targetName.setFont(Ui.MONO);
        targetType.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                super.getListCellRendererComponent(l, v, i, s, f);
                if (v instanceof TargetType t) setText(RuleGuide.typeTitle(t) + "  ·  " + t);
                return this;
            }
        });
        targetType.addActionListener(e -> updateHelp());
        for (JTextArea a : new JTextArea[] {typeHelp, baseHelp, loadInfo}) a.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted; font:-1");

        JButton browse = Widgets.secondary("Dosya seç…", (char) 0, this::browse);
        JPanel sourceRow = new JPanel(new BorderLayout(8, 0)); sourceRow.setOpaque(false);
        JPanel sourceButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0)); sourceButtons.setOpaque(false);
        sourceButtons.add(browse); sourceButtons.add(load);
        sourceRow.add(source, BorderLayout.CENTER); sourceRow.add(sourceButtons, BorderLayout.EAST);
        source.addActionListener(e -> load());

        JPanel form = new JPanel(); form.setOpaque(false); form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.add(caption("1 · Kaynak"));
        form.add(field("OpenAPI 3.x veya Swagger 2.0 — JSON ya da YAML dosyası veya URL", sourceRow));
        form.add(loadInfo);
        form.add(caption("2 · Hangi Mirage hedefi?"));
        form.add(field("Ad (katalogda görünür)", name));
        JPanel typeRow = new JPanel(new GridLayout(1, 2, 12, 0)); typeRow.setOpaque(false);
        typeRow.add(field("Hedef tipi", targetType)); typeRow.add(field("Hedef adı", targetName));
        form.add(typeRow);
        form.add(typeHelp);
        form.add(Box.createVerticalStrut(8));
        form.add(field("Path ön eki", basePath));
        form.add(baseHelp);
        for (Component c : form.getComponents()) ((JComponent) c).setAlignmentX(0);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); actions.setOpaque(false);
        actions.add(Widgets.ghost("İptal", (char) 0, this::dispose)); actions.add(save);
        JPanel root = Widgets.surface(new BorderLayout(0, 16), "Mirage.card");
        root.setBorder(new EmptyBorder(22, 24, 18, 24));
        JLabel title = Widgets.title(getTitle(), 19);
        root.add(title, BorderLayout.NORTH); root.add(form, BorderLayout.CENTER); root.add(actions, BorderLayout.SOUTH);
        setContentPane(root);
        getRootPane().setDefaultButton(save);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);

        if (editing != null) {
            source.setText(editing.source()); name.setText(editing.name()); targetType.setSelectedItem(editing.targetType());
            targetName.setText(editing.targetName()); basePath.setText(editing.basePath());
            source.setEditable(false); browse.setVisible(false);
            load.setText("Kaynaktan yeniden oku"); load.setVisible(!editing.source().startsWith("demo:"));
            loadInfo.setText("Kaynak değiştirilemez; farklı bir dosya için yeni tanım ekleyin.");
            try { describe(catalog.spec(editing)); } catch (RuntimeException ignored) { /* shown in the catalog */ }
        } else loadInfo.setText("Önce kaynağı okuyun: ad ve path ön eki tanımdan önerilir.");
        updateHelp();
        setSize(720, 640); setLocationRelativeTo(owner);
    }

    /** Shows the dialog; returns the saved entry, or null when cancelled. */
    SpecCatalog.Entry showDialog() { setVisible(true); return result; }

    private void browse() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("OpenAPI / Swagger (json, yaml)", "json", "yaml", "yml"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) { source.setText(chooser.getSelectedFile().getAbsolutePath()); load(); }
    }
    private void load() {
        String src = source.getText().trim();
        if (src.isEmpty()) { loadInfo.setText("Bir dosya yolu veya URL girin."); return; }
        load.setEnabled(false); loadInfo.setText("Okunuyor…");
        Ui.async(this, () -> {
            String text = SpecCatalog.read(src);
            return java.util.Map.entry(text, ApiSpec.parse(text));
        }, loaded -> {
            load.setEnabled(true);
            loadedText = loaded.getKey(); loadedSpec = loaded.getValue();
            describe(loadedSpec);
            if (editing == null) {
                if (name.getText().isBlank()) name.setText(loadedSpec.title());
                if (targetName.getText().isBlank()) targetName.setText(slug(loadedSpec.title()));
                if (basePath.getText().isBlank()) basePath.setText(loadedSpec.serverBasePath());
            }
        }, error -> { load.setEnabled(true); loadedText = null; loadedSpec = null; loadInfo.setText("Okunamadı: " + Ui.message(error)); });
    }
    private void describe(ApiSpec spec) {
        long supported = spec.operations().stream().filter(ApiSpec.Op::supported).count();
        String info = "✓ " + (spec.title().isBlank() ? "Adsız tanım" : spec.title()) + (spec.version().isBlank() ? "" : " v" + spec.version())
            + " · " + spec.operations().size() + " endpoint, " + supported + " tanesi mock'lanabilir"
            + (spec.serverBasePath().isBlank() ? "" : " · servers path: " + spec.serverBasePath());
        if (!spec.warnings().isEmpty()) info += "\n" + spec.warnings().size() + " uyarı: " + spec.warnings().get(0);
        loadInfo.setText(info);
    }
    private void updateHelp() {
        TargetType t = (TargetType) targetType.getSelectedItem();
        typeHelp.setText(RuleGuide.typeHelp(t) + " " + RuleGuide.targetNameHelp(t));
        baseHelp.setText(t == TargetType.FEIGN
            ? "Feign istemcisinin adresinde path varsa onu yazın (ör. url = http://payments/api → /api). Mirage, Feign'in çağırdığı tam path'i "
              + "görür; kural path'i = önek + tanımdaki path. Tanımdaki servers adresinin path'i önerilir."
            : "Uygulamanın context path'i (server.servlet.context-path) yazılmaz: Mirage gelen path'i context path olmadan görür. "
              + "Controller'lar ortak bir önek altındaysa (ör. /api) onu yazın.");
        revalidate();
    }
    private void save() {
        if (editing == null && loadedSpec == null) { load(); return; }
        TargetType t = (TargetType) targetType.getSelectedItem();
        if (name.getText().isBlank()) { name.requestFocusInWindow(); loadInfo.setText("Ad boş olamaz."); return; }
        if (targetName.getText().isBlank()) { targetName.requestFocusInWindow(); loadInfo.setText("Hedef adı boş olamaz: kurallar bu hedefe yazılır."); return; }
        try {
            if (editing == null) {
                result = catalog.add(name.getText(), source.getText(), loadedText, t, targetName.getText(), basePath.getText());
            } else {
                SpecCatalog.Entry e = loadedText != null ? catalog.replaceText(editing.id(), loadedText) : editing;
                result = e.with(name.getText(), t, targetName.getText(), basePath.getText());
                catalog.update(result);
            }
            dispose();
        } catch (RuntimeException ex) { Ui.error(this, ex); }
    }

    private static String slug(String title) {
        String s = title.toLowerCase(new Locale("tr")).replace('ı', 'i').replace('ş', 's').replace('ğ', 'g').replace('ü', 'u')
            .replace('ö', 'o').replace('ç', 'c').replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return s.isEmpty() ? "service" : s;
    }
    private static JComponent caption(String text) {
        JLabel l = Widgets.section(text); l.setBorder(new EmptyBorder(14, 0, 6, 0));
        JPanel p = new JPanel(new BorderLayout()); p.setOpaque(false); p.add(l, BorderLayout.WEST);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, l.getPreferredSize().height));
        return p;
    }
    private static JComponent field(String label, JComponent input) {
        JPanel p = new JPanel(new BorderLayout(0, 4)); p.setOpaque(false);
        JLabel l = new JLabel(label); l.putClientProperty("FlatLaf.style", "font:-1; foreground:$Mirage.muted");
        p.add(l, BorderLayout.NORTH); p.add(input, BorderLayout.CENTER);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
        return p;
    }
}
