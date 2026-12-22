package com.brsvs.jarstarter;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;

public final class Starter extends JFrame {
    private final List<Entry> entries = new ArrayList<>();
    private final DefaultListModel<Entry> visible = new DefaultListModel<>();
    private final JList<Entry> list = new JList<>(visible) {
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (!visible.isEmpty()) return;
            var g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int x = 12, y = 40, w = Math.max(200, getWidth() - 26), h = Math.min(270, Math.max(180, getHeight() - 80));
            g.setColor(Theme.PANEL); g.fillRoundRect(x, y, w, h, 20, 20); g.setColor(Theme.LINE); g.setStroke(new BasicStroke(1, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0, new float[]{5, 5}, 0)); g.drawRoundRect(x, y, w, h, 20, 20);
            g.setFont(new Font("Segoe UI", Font.PLAIN, 34)); g.setColor(Theme.ACCENT); g.drawString("+", x + w / 2 - 10, y + h / 2 - 25);
            g.setFont(new Font("Segoe UI", Font.PLAIN, 17)); g.setColor(Theme.TEXT);
            String title = entries.isEmpty() ? "İlk uygulamanızı ekleyin" : "Uygulama bulunamadı";
            g.drawString(I18n.t(title), x + (w - g.getFontMetrics().stringWidth(I18n.t(title))) / 2, y + h / 2 + 13);
            g.setFont(new Font("Segoe UI", Font.PLAIN, 12)); g.setColor(Theme.MUTED);
            String hint = entries.isEmpty() ? "Bir JAR dosyasını bu alana sürükleyin" : "Aramayı veya filtreyi değiştirin";
            g.drawString(I18n.t(hint), x + (w - g.getFontMetrics().stringWidth(I18n.t(hint))) / 2, y + h / 2 + 40); g.dispose();
        }
    };
    private final JTextField search = Theme.searchField();
    private final JLabel status = Theme.label("Java kurulumları aranıyor…", 12, Theme.MUTED);
    private final JLabel summary = Theme.label("", 13, Theme.MUTED);
    private final JLabel heading = Theme.label("Uygulama kütüphanesi", 28, Theme.TEXT);
    private final JLabel detailName = Theme.label("Bir uygulama seçin", 21, Theme.TEXT);
    private final JTextPane metadata = new JTextPane(), technicalMetadata = new JTextPane();
    private final JTextArea console = new JTextArea();
    private final JPanel pages = Theme.panel(new CardLayout(), Theme.BG);
    private final JPanel runtimeCards = Theme.panel(new GridLayout(0, 1, 0, 10), Theme.BG);
    private final Map<String, JButton> navigation = new LinkedHashMap<>();
    private final JButton run, stop, settings, favorite, openLog;
    private final Path home = Path.of(System.getProperty("user.home"), ".jar-starter");
    private final Path config = home.resolve("shortcuts.properties");
    private final Set<Path> customRuntimes = new LinkedHashSet<>();
    private List<JarSupport.Runtime> runtimes = List.of();
    private String filter = "Tüm uygulamalar";
    private Entry selected;
    private boolean scanning;
    private boolean readingLog;
    private boolean refreshing;
    private final javax.swing.Timer timer;
    private TraySupport tray;
    private JPanel languageChoices, themeChoices, headerActions;
    private final Path appsRoot = PackagedApps.defaultRoot();
    private final JLabel appsStatus = Theme.label("Apps klasörü taranıyor…", 11, Theme.MUTED);
    private final javax.swing.Timer appsTimer = new javax.swing.Timer(5000, e -> syncApps());
    private boolean syncingApps;
    private boolean closed;

    static final class Entry {
        String name, jar, java = "", vm = "", args = "", directory;
        boolean favorite, starting, sourceUnavailable;
        String bundledId = "", bundledSignature = "";
        Integer minimum, exitCode;
        long lastRun;
        String inspection = "Sürüm analizi bekleniyor";
        String runtime = "Otomatik Java seçimi";
        Process process;
        Path log;
        Entry(Path file) { jar = file.toAbsolutePath().normalize().toString(); name = file.getFileName().toString().replaceFirst("(?i)\\.jar$", ""); directory = file.toAbsolutePath().getParent().toString(); }
        boolean running() { return starting || process != null && process.isAlive(); }
    }

    Starter() {
        super("JAR Starter · Workspace");
        setIconImages(AppIcon.windowImages());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1180, 760)); setSize(1440, 920); setLocationRelativeTo(null);
        var shell = Theme.panel(new BorderLayout(), Theme.BG);
        shell.add(sidebar(), BorderLayout.WEST);
        var main = Theme.panel(new BorderLayout(0, 22), Theme.BG);
        main.setBorder(BorderFactory.createEmptyBorder(26, 28, 16, 28));
        var header = Theme.panel(new BorderLayout(20, 0), Theme.BG);
        var titles = Theme.panel(new GridLayout(2, 1, 0, 8), Theme.BG); titles.add(heading); titles.add(summary);
        header.add(titles); var addBox = Theme.panel(new FlowLayout(FlowLayout.RIGHT, 0, 6), Theme.BG);headerActions=addBox; addBox.add(Theme.button("+  JAR ekle", true, this::choose)); header.add(addBox, BorderLayout.EAST);
        main.add(header,BorderLayout.NORTH);

        var library = Theme.panel(new BorderLayout(0, 16), Theme.BG);
        search.setToolTipText("Ad veya dosya yoluna göre ara");
        var searchBox = Theme.panel(new BorderLayout(12, 0), Theme.BG);
        var searchIcon = new JLabel(Theme.icon("search", Theme.MUTED, 19)); searchBox.add(searchIcon, BorderLayout.WEST); searchBox.add(search);
        search.putClientProperty("JTextField.placeholderText", "Uygulamalarında ara…");
        searchBox.add(Theme.segmented(new String[]{"Ada göre", "Son kullanılan"},0,index -> {sortRecent=index==1;refresh();}),BorderLayout.EAST);
        library.add(searchBox, BorderLayout.NORTH);
        list.setCellRenderer(new AppRenderer()); list.setFixedCellHeight(164); list.setFixedCellWidth(310); list.setLayoutOrientation(JList.HORIZONTAL_WRAP); list.setVisibleRowCount(-1); list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.addListSelectionListener(e -> { if (!e.getValueIsAdjusting() && !refreshing) { selected = list.getSelectedValue(); showDetails(); } });
        var libraryBody = Theme.panel(new BorderLayout(), Theme.BG);
        var appScroll = Theme.scroll(list); libraryBody.add(appScroll);
        appScroll.getViewport().addComponentListener(new ComponentAdapter() {
            public void componentResized(ComponentEvent e) { int width = appScroll.getViewport().getWidth(); int columns = Math.max(1, width / 285); list.setFixedCellWidth(Math.max(220, width / columns)); }
        });

        run = Theme.button("Çalıştır", true, () -> { if (selected != null) launch(selected); });
        stop = Theme.button("Durdur", false, this::stopSelected);
        settings = Theme.button("Ayarlar", false, () -> { if (selected != null) options(selected); });
        favorite = Theme.button("Favoriye ekle", false, this::toggleFavorite);
        openLog = Theme.button("Log dosyası", false, () -> { if (selected != null && selected.log != null) open(selected.log); });
        var details = Theme.surface(new BorderLayout(0, 18));
        details.setBorder(BorderFactory.createEmptyBorder(22, 20, 20, 20));
        var detailTop = Theme.panel(new BorderLayout(0, 14), Theme.PANEL); detailTop.add(detailName, BorderLayout.NORTH);
        var actions = Theme.panel(new FlowLayout(FlowLayout.LEFT, 5, 0), Theme.PANEL); actions.add(run); actions.add(stop); actions.add(settings);
        detailTop.add(actions, BorderLayout.SOUTH); details.add(detailTop, BorderLayout.NORTH);
        metadata.setEditable(false); metadata.setFont(new Font("Segoe UI", Font.PLAIN, 13)); metadata.setBorder(BorderFactory.createEmptyBorder(10, 2, 10, 2));
        console.setEditable(false); console.setBackground(new Color(26, 31, 46)); console.setForeground(new Color(213, 222, 244)); console.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12)); console.setLineWrap(true); console.setWrapStyleWord(true); console.setBorder(BorderFactory.createEmptyBorder(12, 10, 12, 10));
        technicalMetadata.setEditable(false);technicalMetadata.setFont(metadata.getFont());technicalMetadata.setBorder(metadata.getBorder());
        var tabs = Theme.tabs(); tabs.addTab(I18n.t("Özet"), Theme.scroll(metadata)); tabs.addTab(I18n.t("Çıktı"), Theme.scroll(console)); tabs.addTab(I18n.t("Teknik"),Theme.scroll(technicalMetadata)); details.add(tabs);
        var detailBottom = Theme.panel(new FlowLayout(FlowLayout.LEFT, 6, 0), Theme.PANEL); detailBottom.add(favorite); detailBottom.add(openLog); details.add(detailBottom, BorderLayout.SOUTH);
        var split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, libraryBody, details); split.setBorder(null); split.setDividerSize(20); split.setResizeWeight(1); split.setDividerLocation(760);
        split.setUI(new javax.swing.plaf.basic.BasicSplitPaneUI() {
            public javax.swing.plaf.basic.BasicSplitPaneDivider createDefaultDivider() {
                return new javax.swing.plaf.basic.BasicSplitPaneDivider(this) {
                    public void setBorder(javax.swing.border.Border border) { }
                    public void paint(Graphics g) { g.setColor(Theme.BG); g.fillRect(0, 0, getWidth(), getHeight()); }
                };
            }
        });
        split.setBorder(BorderFactory.createEmptyBorder());split.setBackground(Theme.BG);
        libraryBody.setMinimumSize(new Dimension(290, 250)); details.setMinimumSize(new Dimension(340, 250)); details.setPreferredSize(new Dimension(350, 400)); library.add(split);
        pages.add(library, "library"); pages.add(runtimePage(), "runtimes");
        pages.add(new JvmPanel(() -> { var processes = new HashMap<Long, String>(); for (var entry : entries) if (entry.process != null && entry.process.isAlive()) processes.put(entry.process.pid(), entry.name); return processes; }), "jvms"); pages.add(preferencesPage(),"preferences"); main.add(pages);
        var footer = Theme.panel(new BorderLayout(), Theme.BG); footer.add(appsStatus, BorderLayout.NORTH); footer.add(status); appsStatus.setVisible(false); main.add(footer, BorderLayout.SOUTH);
        shell.add(main); setContentPane(shell);

        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { refresh(); } public void removeUpdate(DocumentEvent e) { refresh(); } public void changedUpdate(DocumentEvent e) { refresh(); }
        });
        installInteractions(libraryBody);
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                if (tray != null) { setVisible(false); }
                else requestExit();
            }
            public void windowClosed(WindowEvent e) { closed = true; appsTimer.stop(); timer.stop(); if (tray != null) { tray.close(); tray = null; } }
        });
        load(); refresh(); showDetails(); scanRuntimes(); entries.forEach(this::inspect);
        timer = new javax.swing.Timer(1000, e -> {
            if (isVisible()) { updateButtons(); readLog(); list.repaint(); }
            syncTray();
        }); timer.start();
        syncApps(); appsTimer.start();
        try {
            tray = TraySupport.install(this::restoreWindow,
                () -> { restoreWindow(); navigate("JVM süreçleri"); },
                this::requestExit);
            syncTray();
            setTitle("JAR Starter");
        } catch (AWTException | SecurityException e) { status.setText(I18n.t("Sistem tepsisi kullanılamıyor; pencere normal kapanacak.")); }
    }
    private JPanel preferencesPage() {
        var page=Theme.panel(new BorderLayout(),Theme.BG);var card=Theme.surface(new GridLayout(0,1,0,14));card.setBorder(BorderFactory.createEmptyBorder(26,26,26,26));
        card.add(Theme.label("Dil",15,Theme.TEXT));languageChoices=Theme.segmented(new String[]{"Türkçe","English"},UiPreferences.language.equals("en")?1:0,index->applyPreferences(index==0?"tr":"en",UiPreferences.theme));card.add(languageChoices);
        card.add(Theme.label("Tema",15,Theme.TEXT));themeChoices=Theme.segmented(new String[]{"Açık","Koyu"},UiPreferences.theme.equals("dark")?1:0,index->applyPreferences(UiPreferences.language,index==0?"light":"dark"));card.add(themeChoices);
        card.setPreferredSize(new Dimension(650,270));var wrapper=Theme.panel(new FlowLayout(FlowLayout.LEFT,0,0),Theme.BG);wrapper.add(card);page.add(wrapper,BorderLayout.NORTH);return page;
    }
    private void selectSegment(JPanel panel,int index) { for(int i=0;i<panel.getComponentCount();i++)if(panel.getComponent(i) instanceof JButton b){b.putClientProperty("selected",i==index);b.repaint();} }
    private void applyPreferences(String language,String theme) {
        try {
            UiPreferences.save(language,theme);selectSegment(languageChoices,language.equals("en")?1:0);selectSegment(themeChoices,theme.equals("dark")?1:0);var colors=Theme.change();Theme.restyle(getContentPane(),colors);I18n.apply(getContentPane());
            list.setCellRenderer(new AppRenderer());status.setText(I18n.t("Hazır"));
            for(var component:pages.getComponents())if(component instanceof JvmPanel panel)panel.appearanceChanged();
            if(tray!=null){tray.close();tray=TraySupport.install(this::restoreWindow,()->{restoreWindow();navigate("JVM süreçleri");},this::requestExit);}
            heading.setText(I18n.t(filter.equals("Tüm uygulamalar")?"Uygulama kütüphanesi":filter));refresh();revalidate();repaint();
        }catch(Exception error){error(error);}
    }
    private void syncApps() {
        if (closed || syncingApps) return;
        syncingApps = true;
        background(() -> PackagedApps.scan(appsRoot), snapshot -> {
            syncingApps = false; if (closed) return;
            boolean changed = false;
            var known = new HashSet<String>(snapshot.errors().keySet());
            for (var definition : snapshot.apps()) {
                known.add(definition.id());
                Entry entry = entries.stream().filter(e -> e.bundledId.equals(definition.id()) || e.bundledId.isBlank() && Path.of(e.jar).equals(definition.jar())).findFirst().orElse(null);
                if (entry == null) { entry = new Entry(definition.jar()); entries.add(entry); changed = true; }
                boolean revision = !entry.bundledSignature.equals(definition.signature());
                if (entry.running() && (revision || !entry.jar.equals(definition.jar().toString()))) continue;
                if (entry.sourceUnavailable) { entry.sourceUnavailable = false; changed = true; }
                if (revision || !entry.jar.equals(definition.jar().toString())) {
                    entry.jar = definition.jar().toString(); entry.directory = definition.directory().toString();
                    if (revision) { entry.name = definition.name(); entry.vm = definition.vm(); entry.args = definition.args(); }
                    entry.bundledId = definition.id(); entry.bundledSignature = definition.signature();
                    inspect(entry); changed = true;
                }
            }
            for (var iterator = entries.iterator(); iterator.hasNext();) {
                var entry = iterator.next(); if (entry.bundledId.isBlank()) continue;
                if (!known.contains(entry.bundledId)) {
                    if (entry.running()) { if (!entry.sourceUnavailable) { entry.sourceUnavailable = true; changed = true; } }
                    else { iterator.remove(); changed = true; }
                } else if (snapshot.errors().containsKey(entry.bundledId) && !entry.sourceUnavailable) { entry.sourceUnavailable = true; changed = true; }
            }
            appsStatus.setVisible(!snapshot.errors().isEmpty());
            appsStatus.setText(I18n.t("Apps: " + entries.stream().filter(e -> !e.bundledId.isBlank()).count() + " uygulama · 5 sn aralıkla eşitleniyor" + (snapshot.errors().isEmpty() ? "" : " · " + snapshot.errors().size() + " klasörde sorun")));
            appsStatus.setToolTipText(snapshot.errors().isEmpty() ? appsRoot.toString() : "<html>" + snapshot.errors().entrySet().stream().map(e -> Theme.html(e.getKey() + ": " + I18n.t(e.getValue()))).collect(java.util.stream.Collectors.joining("<br>")) + "</html>");
            if (changed) { save(); refresh(); }
        }, error -> { syncingApps = false; if (!closed) { appsStatus.setVisible(true); appsStatus.setText(I18n.t("Apps eşitlemesi yapılamadı · Önceki liste korundu")); appsStatus.setToolTipText(error.getMessage()); } });
    }
    private void syncTray() {
        if (tray == null) return;
        var favorites = entries.stream().filter(e -> e.favorite)
            .sorted(Comparator.comparing(e -> e.name.toLowerCase(Locale.ROOT))).limit(5).map(this::trayShortcut).toList();
        var recent = new ArrayList<TraySupport.Shortcut>();
        for (int i = entries.size() - 1; i >= 0 && recent.size() < 4; i--) recent.add(trayShortcut(entries.get(i)));
        tray.update((int) entries.stream().filter(Entry::running).count(), favorites, recent);
    }
    private TraySupport.Shortcut trayShortcut(Entry entry) {
        return new TraySupport.Shortcut(entry.jar, entry.name + (entry.running() ? I18n.t(" · çalışıyor") : ""),
            !entry.running() && !scanning && !entry.sourceUnavailable, () -> { if (entries.contains(entry)) launch(entry); });
    }
    private void restoreWindow() {
        setVisible(true); setExtendedState(getExtendedState() & ~Frame.ICONIFIED); toFront(); requestFocus();
    }
    private void requestExit() {
        if (entries.stream().anyMatch(Entry::running)) {
            restoreWindow();
            if (JOptionPane.showConfirmDialog(this, I18n.t("Çalışan uygulamalar açık kalacak. JAR Starter tamamen kapatılsın mı?"), I18n.t("Starter'dan çık"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        }
        appsTimer.stop(); timer.stop(); if (tray != null) { tray.close(); tray = null; } dispose(); System.exit(0);
    }
    private boolean sortRecent;

    private JPanel sidebar() {
        var side = Theme.panel(new BorderLayout(0, 36), Theme.PANEL); side.setPreferredSize(new Dimension(216, 0)); side.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,0,1,Theme.LINE), BorderFactory.createEmptyBorder(28, 18, 24, 18)));
        var brand = Theme.panel(new BorderLayout(10, 0), Theme.PANEL);
        var logo = new JLabel(new ImageIcon(AppIcon.image(36))); brand.add(logo, BorderLayout.WEST);
        var brandText = Theme.panel(new GridLayout(2,1,0,3), Theme.PANEL); brandText.add(Theme.label("jarspace", 23, Theme.TEXT)); brandText.add(Theme.label("JAVA APP WORKSPACE", 9, Theme.MUTED)); brand.add(brandText); side.add(brand, BorderLayout.NORTH);
        var nav = Theme.panel(new GridLayout(0, 1, 0, 10), Theme.PANEL); nav.add(Theme.label("KÜTÜPHANE", 10, Theme.MUTED));
        String[] icons = {"grid", "star", "play", "java", "java"}; int index=0;
        for (String name : List.of("Tüm uygulamalar", "Favoriler", "Çalışanlar", "Java kurulumları", "JVM süreçleri")) {
            var b = Theme.button(name, false, () -> navigate(name)); b.setIcon(Theme.icon(icons[index++], Theme.MUTED, 18)); b.setIconTextGap(10); b.putClientProperty("nav", true); b.setHorizontalAlignment(SwingConstants.LEFT); navigation.put(name, b); nav.add(b);
        }
        var center = Theme.panel(new BorderLayout(), Theme.PANEL); center.add(nav, BorderLayout.NORTH); side.add(center);
        var bottom = Theme.panel(new GridLayout(2,1,0,8),Theme.PANEL);
        bottom.add(Theme.button("Klasörler",false,() -> {var menu=new JPopupMenu();item(menu,"Apps klasörü",()->{try{Files.createDirectories(appsRoot);open(appsRoot);}catch(IOException e){error(e);}});item(menu,"Veri klasörü",()->{try{Files.createDirectories(home);open(home);}catch(IOException e){error(e);}});menu.show(bottom,0,-85);}));
        bottom.add(Theme.button("Görünüm ve dil",false,()->navigate("Görünüm ve dil")));side.add(bottom,BorderLayout.SOUTH);return side;
    }

    private void navigate(String name) {
        filter = name; if(headerActions!=null)headerActions.setVisible(!Set.of("Java kurulumları","JVM süreçleri","Görünüm ve dil").contains(name));summary.setVisible(!Set.of("Java kurulumları","JVM süreçleri","Görünüm ve dil").contains(name)); heading.setText(I18n.t(name.equals("Tüm uygulamalar") ? "Uygulama kütüphanesi" : name));
        ((CardLayout) pages.getLayout()).show(pages, name.equals("Java kurulumları") ? "runtimes" : name.equals("JVM süreçleri") ? "jvms" : name.equals("Görünüm ve dil") ? "preferences" : "library"); refresh();
    }
    private JPanel runtimePage() {
        var page = Theme.panel(new BorderLayout(0, 20), Theme.BG);
        var toolbar = Theme.panel(new FlowLayout(FlowLayout.LEFT, 10, 0), Theme.BG);
        toolbar.add(Theme.button("Yeniden tara", false, this::scanRuntimes));
        toolbar.add(Theme.button("+ Java kurulumu ekle", true, () -> {
            var c = new JFileChooser(); c.setDialogTitle(I18n.t("Java executable seçin (java.exe / java)"));
            if (c.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
            Path path = c.getSelectedFile().toPath();
            background(() -> JarSupport.probe(path), runtime -> { customRuntimes.add(runtime.executable()); save(); scanRuntimes(); }, this::error);
        }));
        page.add(toolbar, BorderLayout.NORTH);
        var wrapper = Theme.panel(new BorderLayout(), Theme.BG); wrapper.add(runtimeCards, BorderLayout.NORTH); page.add(Theme.scroll(wrapper));
        page.add(Theme.label("Otomatik seçim, JAR için yeterli en düşük Java sürümünü kullanır. Kurulumlar indirilmez.", 12, Theme.MUTED), BorderLayout.SOUTH); return page;
    }
    private void scanRuntimes() {
        if (scanning) return; scanning = true; status.setText(I18n.t("Java kurulumları aranıyor…"));
        var custom = List.copyOf(customRuntimes);
        background(() -> {
            var found = new ArrayList<>(JarSupport.discover());
            for (var path : custom) try { var runtime = JarSupport.probe(path); if (found.stream().noneMatch(r -> r.executable().equals(runtime.executable()))) found.add(runtime); } catch (IOException ignored) { }
            found.sort(Comparator.comparingInt(JarSupport.Runtime::version)); return List.copyOf(found);
        }, result -> {
            scanning = false; runtimes = result; runtimeCards.removeAll();
            for (var runtime : result) {
                var card = Theme.panel(new BorderLayout(8, 8), Theme.CARD); card.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
                card.add(Theme.label("Java " + runtime.version(), 20, Theme.TEXT), BorderLayout.NORTH);
                card.add(Theme.dataLabel(runtime.executable().toString(), 12, Theme.MUTED));
                card.add(Theme.label("KULLANILABİLİR", 11, Theme.GREEN), BorderLayout.EAST); runtimeCards.add(card);
            }
            if (result.isEmpty()) runtimeCards.add(Theme.label("Java bulunamadı. Bir kurulum ekleyin.", 16, Theme.MUTED));
            runtimeCards.revalidate(); runtimeCards.repaint(); status.setText(I18n.t(result.size() + " Java kurulumu hazır")); refresh(); showDetails();
        }, e -> { scanning = false; error(e); });
    }

    private void installInteractions(JPanel dropTarget) {
        var transfer = new TransferHandler() {
            public boolean canImport(TransferSupport s) { return s.isDataFlavorSupported(DataFlavor.javaFileListFlavor); }
            public boolean importData(TransferSupport s) {
                if (!canImport(s)) return false;
                try { for (Object file : (List<?>) s.getTransferable().getTransferData(DataFlavor.javaFileListFlavor)) addJar(((File) file).toPath()); return true; }
                catch (Exception e) { error(e); return false; }
            }
        };
        list.setTransferHandler(transfer); dropTarget.setTransferHandler(transfer);
        list.addMouseListener(new MouseAdapter() {
            private void popup(MouseEvent e) {
                if (!e.isPopupTrigger()) return; int i = list.locationToIndex(e.getPoint());
                if (i < 0 || !list.getCellBounds(i, i).contains(e.getPoint())) return; list.setSelectedIndex(i); Entry entry = visible.get(i);
                var menu = new JPopupMenu(); item(menu, "Çalıştır", () -> launch(entry)); item(menu, "Çalıştırma ayarları…", () -> options(entry));
                item(menu, entry.favorite ? "Favorilerden çıkar" : "Favoriye ekle", Starter.this::toggleFavorite);
                item(menu, "Dosya konumunu aç", () -> open(Path.of(entry.jar).getParent()));
                item(menu, "JAR'ı yeniden analiz et", () -> inspect(entry)); menu.addSeparator(); item(menu, "Kısayolu kaldır", () -> remove(entry)); menu.show(list, e.getX(), e.getY());
            }
            public void mousePressed(MouseEvent e) { popup(e); } public void mouseReleased(MouseEvent e) { popup(e); }
            public void mouseClicked(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                if (SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == 2 && i >= 0 && list.getCellBounds(i, i).contains(e.getPoint())) launch(visible.get(i));
            }
        });
        list.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "run"); list.getActionMap().put("run", new AbstractAction() { public void actionPerformed(ActionEvent e) { if (selected != null) launch(selected); } });
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("control O"), "add");
        getRootPane().getActionMap().put("add", new AbstractAction() { public void actionPerformed(ActionEvent e) { choose(); } });
    }
    private void item(JPopupMenu menu, String name, Runnable action) { menu.add(I18n.t(name)).addActionListener(e -> action.run()); }
    private void choose() {
        var c = new JFileChooser(); c.setMultiSelectionEnabled(true); c.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(I18n.t("Java uygulaması (*.jar)"), "jar"));
        if (c.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) for (var f : c.getSelectedFiles()) addJar(f.toPath());
    }
    private void addJar(Path file) {
        try {
            if (!Files.isRegularFile(file) || !file.toString().toLowerCase(Locale.ROOT).endsWith(".jar")) throw new IOException("Bir .jar dosyası seçin: " + file);
            Path real = file.toRealPath();
            for (var e : entries) if (Files.exists(Path.of(e.jar)) && Files.isSameFile(Path.of(e.jar), real)) { selected = e; navigate("Tüm uygulamalar"); return; }
            var e = new Entry(real); entries.add(e); selected = e; search.setText(""); navigate("Tüm uygulamalar"); save(); inspect(e); status.setText(I18n.t(e.name + " kütüphaneye eklendi"));
        } catch (Exception e) { error(e); }
    }
    private void inspect(Entry entry) {
        background(() -> JarSupport.inspect(Path.of(entry.jar)), version -> { entry.minimum = version; entry.inspection = "Bytecode analizi · bağımlılıklar ayrıca sürüm gerektirebilir"; refresh(); if (selected == entry) showDetails(); }, e -> { entry.minimum = null; entry.inspection = e.getMessage(); refresh(); if (selected == entry) showDetails(); });
    }
    private void toggleFavorite() { if (selected == null) return; selected.favorite = !selected.favorite; save(); refresh(); showDetails(); }
    private void remove(Entry entry) {
        if (!entry.bundledId.isBlank()) { error(new IOException("Bu uygulama apps klasöründen eşitleniyor. Kaldırmak için ilgili uygulama klasörünü apps dışına taşıyın veya silin.")); return; }
        if (entry.running()) { error(new IOException("Kısayolu kaldırmadan önce çalışan uygulamayı durdurun.")); return; }
        if (JOptionPane.showConfirmDialog(this, I18n.t(entry.name + " kütüphaneden kaldırılsın mı? JAR dosyası korunur."), I18n.t("Kısayolu kaldır"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        entries.remove(entry); if (selected == entry) selected = null; save(); refresh(); showDetails();
    }
    private void refresh() {
        if (refreshing) return; refreshing = true;
        try {
            var previous = selected; visible.clear(); String q = search.getText().toLowerCase(Locale.ROOT).trim();
            entries.stream().filter(e -> (!filter.equals("Favoriler") || e.favorite) && (!filter.equals("Çalışanlar") || e.running()))
                .filter(e -> (e.name + " " + e.jar).toLowerCase(Locale.ROOT).contains(q))
                .sorted(sortRecent ? Comparator.comparingLong((Entry e) -> e.lastRun).reversed() : Comparator.comparing(e -> e.name.toLowerCase(Locale.ROOT))).forEach(visible::addElement);
            if (previous != null && visible.contains(previous)) list.setSelectedValue(previous, true);
            else { selected = visible.isEmpty() ? null : visible.firstElement(); if (selected != null) list.setSelectedValue(selected, true); }
            long active=Collections.list(visible.elements()).stream().filter(Entry::running).count();
            summary.setText(I18n.t(visible.size()+" uygulama"+(active>0?" · "+active+" çalışıyor":"")));
            navigation.forEach((name, b) -> { b.setForeground(name.equals(filter) ? Theme.ACCENT : Theme.MUTED); b.putClientProperty("selected", name.equals(filter)); b.repaint(); });
        } finally { refreshing = false; }
        showDetails(); syncTray();
    }
    private void showDetails() {
        detailName.setText(selected == null ? "Başlamak için JAR ekleyin" : selected.name);
        detailName.setToolTipText(selected == null ? null : selected.name);detailName.putClientProperty("i18n.skip",selected!=null);
        if (selected == null) { metadata.setText(I18n.t("Bir uygulama seçin veya JAR ekleyin.")); technicalMetadata.setText(""); console.setText(I18n.t("Henüz bir çalıştırma yok.")); }
        else {
            var e = selected;
            String last = e.lastRun == 0 ? I18n.t("Henüz çalıştırılmadı") : DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").format(Instant.ofEpochMilli(e.lastRun).atZone(ZoneId.systemDefault()));
            overview(e, last);
            if (e.log == null) console.setText(I18n.t("Uygulamayı çalıştırdığınızda çıktı burada görünecek.")); else { console.setText(I18n.t("Log yükleniyor…")); readLog(); }
        }
        metadata.setCaretPosition(0); updateButtons();
    }
    private void overview(Entry entry, String last) {
        var document = metadata.getStyledDocument();
        try {
            document.remove(0, document.getLength());
            section(document, "Durum", I18n.t(state(entry)));
            section(document, "Java", entry.minimum == null ? I18n.t("Belirlenemedi") : "Java " + entry.minimum + "+");
            section(document,"Son çalıştırma",last);
            var technical=technicalMetadata.getStyledDocument();technical.remove(0,technical.getLength());
            if(!entry.bundledId.isBlank())section(technical,"Kaynak","apps/"+entry.bundledId);
            section(technical,"JAR dosyası",entry.jar);section(technical,"Çalışma klasörü",entry.directory);
            section(technical,"Java seçimi",entry.java.isBlank()?I18n.t("Otomatik"):entry.java);
            section(technical,"JVM seçenekleri",entry.vm.isBlank()?"—":entry.vm);section(technical,"Uygulama argümanları",entry.args.isBlank()?"—":entry.args);
            section(technical,"Analiz notu",I18n.t(entry.inspection));
            if(entry.process!=null)section(technical,"Çalıştırılan Java",entry.runtime);
            technicalMetadata.setCaretPosition(0);
        } catch (javax.swing.text.BadLocationException error) { throw new IllegalStateException(error); }
    }
    private void section(javax.swing.text.StyledDocument document, String name, String value) throws javax.swing.text.BadLocationException {
        var labelStyle = new javax.swing.text.SimpleAttributeSet(); javax.swing.text.StyleConstants.setForeground(labelStyle, Theme.MUTED); javax.swing.text.StyleConstants.setFontSize(labelStyle, 11);
        var valueStyle = new javax.swing.text.SimpleAttributeSet(); javax.swing.text.StyleConstants.setForeground(valueStyle, Theme.TEXT); javax.swing.text.StyleConstants.setFontSize(valueStyle, 13);
        document.insertString(document.getLength(), I18n.t(name) + "\n", labelStyle);
        document.insertString(document.getLength(), value + "\n\n", valueStyle);
    }
    private String state(Entry e) { return e.sourceUnavailable ? (e.running() ? "Apps kaynağı kaldırıldı / geçersiz · süreç takip ediliyor" : "Apps kaynağı kullanılamıyor") : e.starting ? "Başlatılıyor…" : e.running() ? "Çalışıyor · PID " + e.process.pid() : e.exitCode != null ? "Tamamlandı · çıkış kodu " + e.exitCode : Files.exists(Path.of(e.jar)) ? "Başlatılmaya hazır" : "JAR dosyası bulunamadı"; }
    private void updateButtons() {
        boolean has = selected != null; run.setEnabled(has && !selected.running() && !scanning && !selected.sourceUnavailable); stop.setEnabled(has && selected.process != null && selected.process.isAlive());
        settings.setEnabled(has && !selected.running()); favorite.setEnabled(has); favorite.setText(I18n.t(has && selected.favorite ? "Favorilerden çıkar" : "Favoriye ekle")); openLog.setEnabled(has && selected.log != null);
    }
    private void readLog() {
        if (selected == null || selected.log == null || readingLog) return;
        Entry entry = selected; Path log = entry.log; readingLog = true;
        background(() -> {
            try (var channel = java.nio.channels.FileChannel.open(log, StandardOpenOption.READ)) {
                long size = channel.size(), start = Math.max(0, size - 128 * 1024); channel.position(start);
                var buffer = java.nio.ByteBuffer.allocate((int) (size - start)); while (buffer.hasRemaining() && channel.read(buffer) > 0) { }
                return (start > 0 ? "[Son 128 KB gösteriliyor]\n" : "") + new String(buffer.array(), 0, buffer.position(), StandardCharsets.UTF_8);
            }
        }, text -> { readingLog = false; if (selected == entry && Objects.equals(entry.log, log)) { if (!console.getText().equals(text)) { console.setText(I18n.t(text)); console.setCaretPosition(console.getDocument().getLength()); } } }, e -> { readingLog = false; if (selected == entry) console.setText(I18n.t("Log okunamadı: " + e.getMessage())); });
    }

    private void options(Entry entry) {
        if (entry.running()) return;
        var name = Theme.textField(entry.name); var vm = Theme.textField(entry.vm); var args = Theme.textField(entry.args); var directory = Theme.textField(entry.directory);
        var java = Theme.textField(entry.java);
        var javaRow = Theme.panel(new BorderLayout(8, 0), Theme.BG); javaRow.add(java); var runtimePicker=Theme.button("Java seç",false,()->{var menu=new JPopupMenu();item(menu,"Otomatik",()->java.setText(""));for(var runtime:runtimes)item(menu,"Java "+runtime.version()+" · "+runtime.executable(),()->java.setText(runtime.executable().toString()));menu.show(java,0,java.getHeight());});javaRow.add(runtimePicker,BorderLayout.WEST);javaRow.add(Theme.button("Gözat", false, () -> { var c = new JFileChooser(); if (c.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) java.setText(c.getSelectedFile().getAbsolutePath()); }), BorderLayout.EAST);
        var dirRow = Theme.panel(new BorderLayout(8, 0), Theme.BG); dirRow.add(directory); dirRow.add(Theme.button("Gözat", false, () -> { var c = new JFileChooser(directory.getText()); c.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY); if (c.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) directory.setText(c.getSelectedFile().getAbsolutePath()); }), BorderLayout.EAST);
        var form = Theme.panel(new GridLayout(0, 1, 0, 5), Theme.BG); form.setPreferredSize(new Dimension(620, 460));
        form.add(Theme.label("Uygulama adı", 12, Theme.MUTED)); form.add(name);
        form.add(Theme.label("Java · boş bırakılırsa otomatik", 12, Theme.MUTED)); form.add(javaRow);
        form.add(Theme.label("JVM seçenekleri", 12, Theme.MUTED)); form.add(vm);
        form.add(Theme.label("Uygulama argümanları", 12, Theme.MUTED)); form.add(args);
        form.add(Theme.label("Çalışma klasörü", 12, Theme.MUTED)); form.add(dirRow);
        var dialog = new JDialog(this, I18n.t("Çalıştırma ayarları"), true);
        var content = Theme.panel(new BorderLayout(0, 22), Theme.BG); content.setBorder(BorderFactory.createEmptyBorder(26,28,24,28));
        var intro = Theme.panel(new GridLayout(3,1,0,5), Theme.BG); intro.add(Theme.label("UYGULAMA AYARLARI",10,Theme.ACCENT)); intro.add(Theme.label("Başlatmayı özelleştir",24,Theme.TEXT)); intro.add(Theme.dataLabel(entry.name,13,Theme.MUTED)); content.add(intro,BorderLayout.NORTH);
        content.add(form);
        var footer = Theme.panel(new BorderLayout(0,12),Theme.BG); var validation = Theme.label("Değişiklikler sonraki çalıştırmada uygulanır.",11,Theme.MUTED); footer.add(validation,BorderLayout.NORTH);
        var actions = Theme.panel(new FlowLayout(FlowLayout.RIGHT,8,0),Theme.BG); actions.add(Theme.button("Vazgeç",false,dialog::dispose));
        var saveButton = Theme.button("Değişiklikleri kaydet",true,() -> {
            try {
                String executable = java.getText().trim();
                JarSupport.arguments(vm.getText()); JarSupport.arguments(args.getText());
                if (name.getText().isBlank()) throw new IOException("Uygulama adı boş olamaz.");
                if (!Files.isDirectory(Path.of(directory.getText()))) throw new IOException("Çalışma klasörü bulunamadı.");
                if (!executable.isBlank() && !Files.isRegularFile(Path.of(executable))) throw new IOException("Java executable bulunamadı.");
                entry.name = name.getText().trim(); entry.java = executable; entry.vm = vm.getText(); entry.args = args.getText(); entry.directory = directory.getText(); save(); refresh(); dialog.dispose();
            } catch (Exception error) { validation.setForeground(new Color(193,63,72)); validation.setText(I18n.t(error.getMessage())); }
        });
        actions.add(saveButton); footer.add(actions); content.add(footer,BorderLayout.SOUTH); dialog.setContentPane(content); dialog.getRootPane().setDefaultButton(saveButton);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE,0),JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.pack(); dialog.setResizable(false); dialog.setLocationRelativeTo(this); dialog.setVisible(true);
    }

    private void launch(Entry entry) {
        if (entry.sourceUnavailable) { error(new IOException("Uygulamanın apps kaynağı kullanılamıyor; klasör ve app.properties dosyasını kontrol edin.")); return; }
        if (entry.running()) { status.setText(I18n.t(entry.name + " zaten çalışıyor")); return; }
        if (scanning) { status.setText(I18n.t("Java taraması tamamlandıktan sonra tekrar deneyin")); return; }
        String jar = entry.jar, java = entry.java, vm = entry.vm, args = entry.args, directory = entry.directory;
        var available = runtimes; entry.starting = true; entry.exitCode = null; refresh(); status.setText(I18n.t(entry.name + " başlatılıyor…"));
        background(() -> {
            int minimum = JarSupport.inspect(Path.of(jar));
            var runtime = java.isBlank() ? available.stream().filter(r -> r.version() >= minimum).findFirst().orElseThrow(() -> new IOException("En az Java " + minimum + " gerekli. Java kurulumları bölümünden uygun bir kurulum ekleyin.")) : JarSupport.probe(Path.of(java));
            if (runtime.version() < minimum) throw new IOException("Seçilen Java " + runtime.version() + ", gereken alt sınır Java " + minimum + ".");
            var command = new ArrayList<String>(); command.add(runtime.executable().toString()); command.addAll(JarSupport.arguments(vm)); command.add("-jar"); command.add(jar); command.addAll(JarSupport.arguments(args));
            Files.createDirectories(home.resolve("logs")); Path log = Files.createTempFile(home.resolve("logs"), "run-", ".log");
            var process = new ProcessBuilder(command).directory(Path.of(directory).toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            return new Started(process, log, runtime);
        }, started -> {
            entry.process = started.process(); entry.log = started.log(); entry.runtime = "Java " + started.runtime().version() + " · " + started.runtime().executable(); entry.starting = false; entry.lastRun = System.currentTimeMillis(); save(); refresh(); status.setText(I18n.t(entry.name + " çalışıyor"));
            started.process().onExit().thenAccept(process -> SwingUtilities.invokeLater(() -> { if (entry.process != process) return; entry.exitCode = process.exitValue(); refresh(); status.setText(I18n.t(entry.name + " tamamlandı · çıkış kodu " + entry.exitCode)); }));
        }, e -> { entry.starting = false; refresh(); error(e); });
    }
    private record Started(Process process, Path log, JarSupport.Runtime runtime) { }
    private void stopSelected() {
        if (selected == null || selected.process == null || !selected.process.isAlive()) return;
        Entry entry = selected;
        if (JOptionPane.showConfirmDialog(this, I18n.t(entry.name + " durdurulsun mu? Kaydedilmemiş veriler kaybolabilir."), I18n.t("Uygulamayı durdur"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        Process process = entry.process; status.setText(I18n.t(entry.name + " durduruluyor…"));
        background(() -> { var children = process.descendants().toList(); children.forEach(ProcessHandle::destroy); process.destroy(); if (!process.waitFor(3, TimeUnit.SECONDS)) { children.stream().filter(ProcessHandle::isAlive).forEach(ProcessHandle::destroyForcibly); process.destroyForcibly(); } return true; }, ignored -> refresh(), this::error);
    }
    private void open(Path path) { background(() -> { if (!Desktop.isDesktopSupported()) throw new IOException("Dosya açma bu ortamda desteklenmiyor."); Desktop.getDesktop().open(path.toFile()); return true; }, ignored -> {}, this::error); }

    private void save() {
        try {
            Files.createDirectories(home); var p = new Properties(); p.setProperty("count", "" + entries.size());
            for (int i = 0; i < entries.size(); i++) {
                var e = entries.get(i); String k = i + ".";
                p.setProperty(k + "bundledId", e.bundledId); p.setProperty(k + "bundledSignature", e.bundledSignature);
                p.setProperty(k + "name", e.name); p.setProperty(k + "jar", e.jar); p.setProperty(k + "java", e.java); p.setProperty(k + "vm", e.vm); p.setProperty(k + "args", e.args); p.setProperty(k + "directory", e.directory); p.setProperty(k + "favorite", "" + e.favorite); p.setProperty(k + "lastRun", "" + e.lastRun);
                if (e.log != null) p.setProperty(k + "log", e.log.toString());
            }
            p.setProperty("java.count", "" + customRuntimes.size()); int i = 0; for (var path : customRuntimes) p.setProperty("java." + i++, path.toString());
            Path temp = Files.createTempFile(home, "shortcuts-", ".tmp");
            try { try (var out = Files.newOutputStream(temp)) { p.store(out, "JAR Starter"); } try { Files.move(temp, config, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); } catch (AtomicMoveNotSupportedException e) { Files.move(temp, config, StandardCopyOption.REPLACE_EXISTING); } } finally { Files.deleteIfExists(temp); }
        } catch (Exception e) { error(e); }
    }
    private void load() {
        if (!Files.exists(config)) return;
        try (var in = Files.newInputStream(config)) {
            var p = new Properties(); p.load(in);
            for (int i = 0; i < Integer.parseInt(p.getProperty("count", "0")); i++) {
                String k = i + "."; var e = new Entry(Path.of(p.getProperty(k + "jar")));
                e.bundledId = p.getProperty(k + "bundledId", ""); e.bundledSignature = p.getProperty(k + "bundledSignature", ""); e.sourceUnavailable = !e.bundledId.isBlank();
                e.name = p.getProperty(k + "name", e.name); e.java = p.getProperty(k + "java", ""); e.vm = p.getProperty(k + "vm", ""); e.args = p.getProperty(k + "args", ""); e.directory = p.getProperty(k + "directory", e.directory); e.favorite = Boolean.parseBoolean(p.getProperty(k + "favorite", "false")); e.lastRun = Long.parseLong(p.getProperty(k + "lastRun", "0"));
                String log = p.getProperty(k + "log"); if (log != null && Files.isRegularFile(Path.of(log))) e.log = Path.of(log); entries.add(e);
            }
            for (int i = 0; i < Integer.parseInt(p.getProperty("java.count", "0")); i++) customRuntimes.add(Path.of(p.getProperty("java." + i)));
        } catch (Exception e) { error(e); }
    }
    private <T> void background(Callable<T> task, java.util.function.Consumer<T> done, java.util.function.Consumer<Throwable> fail) {
        new SwingWorker<T, Void>() {
            protected T doInBackground() throws Exception { return task.call(); }
            protected void done() { try { done.accept(get()); } catch (Exception e) { fail.accept(e.getCause() == null ? e : e.getCause()); } }
        }.execute();
    }
    private void error(Throwable e) { if (!isVisible()) restoreWindow(); status.setText(I18n.t("İşlem tamamlanamadı")); JOptionPane.showMessageDialog(this, I18n.t(e.getMessage()), I18n.t("JAR Starter"), JOptionPane.ERROR_MESSAGE); }

    private final class AppRenderer extends JPanel implements ListCellRenderer<Entry> {
        private final JLabel icon = new JLabel(Theme.icon("java", Theme.ACCENT, 32)), title = Theme.label("", 17, Theme.TEXT), subtitle = Theme.label("", 12, Theme.MUTED), badge = Theme.label("", 11, Theme.GREEN);
        private boolean active;
        AppRenderer() {
            super(new BorderLayout(0, 14)); setOpaque(false); setBorder(BorderFactory.createEmptyBorder(24, 22, 22, 25));
            var top = Theme.panel(new BorderLayout(), Theme.PANEL); top.setOpaque(false); top.add(icon,BorderLayout.WEST); top.add(badge,BorderLayout.EAST); add(top,BorderLayout.NORTH);
            var text = Theme.panel(new GridLayout(2, 1, 0, 6), Theme.CARD); text.setOpaque(false); text.add(title); text.add(subtitle); add(text);

        }
        public Component getListCellRendererComponent(JList<? extends Entry> l, Entry e, int i, boolean selected, boolean focused) {
            active = selected; title.putClientProperty("i18n.skip",true);title.setText(e.name); title.setToolTipText(e.jar);
            subtitle.setText(I18n.t(e.minimum == null ? "Sürüm analizi bekleniyor" : "Java " + e.minimum + "+  ·  " + (e.java.isBlank() ? "Otomatik seçim" : "Özel kurulum")));
            badge.setText(I18n.t(e.sourceUnavailable ? "Kaynak yok" : e.starting ? "Başlatılıyor" : e.running() ? "● Çalışıyor" : e.exitCode != null && e.exitCode != 0 ? "Hata · " + e.exitCode : "● Hazır"));
            badge.setForeground(e.running() ? Theme.GREEN : e.exitCode != null && e.exitCode != 0 ? new Color(198, 70, 70) : Theme.MUTED); return this;
        }
        protected void paintComponent(Graphics graphics) {
            var g = (Graphics2D) graphics.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            g.setColor(active ? Theme.SELECTED : Theme.PANEL); g.fillRoundRect(4,4,getWidth()-12,getHeight()-12,20,20);
            g.setColor(active ? Theme.ACCENT : Theme.LINE); g.setStroke(new BasicStroke(active ? 1.5f : 1f)); g.drawRoundRect(4,4,getWidth()-13,getHeight()-13,20,20); g.dispose(); super.paintComponent(graphics);
        }
    }
    public static void main(String[] args) { SwingUtilities.invokeLater(() -> { Theme.install(); new Starter().setVisible(true); }); }
}
