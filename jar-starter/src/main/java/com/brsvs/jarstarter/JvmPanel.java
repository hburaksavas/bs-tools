package com.brsvs.jarstarter;

import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.HierarchyEvent;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.function.Supplier;

final class JvmPanel extends JPanel {
    private List<JvmProcesses.Info> rows = List.of();
    private Map<Long, String> managed = Map.of();
    private final Supplier<Map<Long, String>> managedSource;
    private final JLabel status = Theme.label("Süreçler henüz taranmadı", 12, Theme.MUTED);
    private final JLabel metrics = Theme.label("", 13, Theme.TEXT);
    private final JTextField search = Theme.searchField();
    private final JToggleButton auto = Theme.toggle("Otomatik yenile", true);
    private final JTextArea details = area(), command = area();
    private final AbstractTableModel model = new AbstractTableModel() {
        private final String[] titles = {"PID", "Uygulama", "Kaynak", "RAM (MiB)", "CPU (sn)"};
        public int getRowCount() { return rows.size(); } public int getColumnCount() { return titles.length; }
        public String getColumnName(int col) { return I18n.t(titles[col]); }
        public Class<?> getColumnClass(int col) { return col == 0 ? Long.class : col >= 3 ? Double.class : String.class; }
        public Object getValueAt(int row, int col) {
            var info = rows.get(row);
            return switch(col) {
                case 0 -> info.pid(); case 1 -> application(info); case 2 -> origin(info);
                case 3 -> info.workingSetBytes() < 0 ? null : Math.round(info.workingSetBytes() / 104857.6) / 10.0;
                default -> info.cpuSeconds() < 0 ? null : Math.round(info.cpuSeconds() * 10) / 10.0;
            };
        }
    };
    private final JTable table = new JTable(model);
    private final TableRowSorter<AbstractTableModel> sorter = new TableRowSorter<>(model);
    private final javax.swing.Timer timer = new javax.swing.Timer(5000, e -> { if (auto.isSelected() && isShowing()) refresh(); });
    private boolean busy;

    JvmPanel(Supplier<Map<Long, String>> managedSource) {
        super(new BorderLayout(0, 14)); this.managedSource = managedSource; setBackground(Theme.BG);
        var toolbar = Theme.panel(new BorderLayout(14, 0), Theme.BG); toolbar.add(search);
        search.setToolTipText("PID, uygulama, Java yolu veya komut satırına göre ara");
        search.putClientProperty("placeholder", "PID, uygulama veya Java yoluyla ara…");
        var actions = Theme.panel(new FlowLayout(FlowLayout.RIGHT, 10, 0), Theme.BG); auto.setBackground(Theme.BG); auto.setForeground(Theme.MUTED); auto.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        actions.add(auto); actions.add(Theme.button("Yenile", true, this::refresh)); toolbar.add(actions, BorderLayout.EAST);
        var top = Theme.panel(new BorderLayout(0, 14), Theme.BG); top.add(toolbar, BorderLayout.NORTH); top.add(metrics); add(top, BorderLayout.NORTH);
        table.setRowSorter(sorter); table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION); table.setRowHeight(48); table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.setForeground(Theme.TEXT); table.setBackground(Theme.PANEL); table.setSelectionBackground(Theme.SELECTED); table.setSelectionForeground(Theme.ACCENT); table.setShowGrid(false); table.setIntercellSpacing(new Dimension(0,0)); table.setFillsViewportHeight(true);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 11)); table.getTableHeader().setForeground(Theme.MUTED); table.getTableHeader().setBackground(Theme.PANEL); table.getTableHeader().setPreferredSize(new Dimension(0,40));
        var cellRenderer = new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused, int row, int col) {
                super.getTableCellRendererComponent(table,value,selected,false,row,col);
                setBorder(BorderFactory.createEmptyBorder(0,14,0,14)); setHorizontalAlignment(col>=3?SwingConstants.RIGHT:SwingConstants.LEFT);
                if(value instanceof Double number)setText(String.format(Locale.ROOT,"%.1f",number));
                return this;
            }
        };
        table.setDefaultRenderer(String.class,cellRenderer);table.setDefaultRenderer(Long.class,cellRenderer);table.setDefaultRenderer(Double.class,cellRenderer);
        table.getColumnModel().getColumn(0).setPreferredWidth(75); table.getColumnModel().getColumn(1).setPreferredWidth(220);
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showSelected(); });
        var inspector = Theme.surface(new BorderLayout(0, 12)); inspector.setPreferredSize(new Dimension(360, 0)); inspector.setBorder(BorderFactory.createEmptyBorder(18,18,18,18));
        inspector.add(Theme.label("JVM ayrıntıları",20,Theme.TEXT),BorderLayout.NORTH);
        var tabs = Theme.tabs(); tabs.addTab(I18n.t("Süreç"),Theme.scroll(details)); tabs.addTab(I18n.t("Komut satırı"),Theme.scroll(command)); inspector.add(tabs);
        inspector.add(Theme.button("Komut satırını kopyala",false,() -> { var info=selected(); if(info!=null && !info.command().isBlank()) Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(info.command()),null); }),BorderLayout.SOUTH);
        var body = Theme.panel(new BorderLayout(16,0),Theme.BG); body.add(Theme.scroll(table)); body.add(inspector,BorderLayout.EAST); add(body);
        status.setToolTipText(I18n.t("RAM süreç belleğidir; heap değildir. CPU toplam işlemci süresidir."));add(status,BorderLayout.SOUTH);
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e){filter();} public void removeUpdate(DocumentEvent e){filter();} public void changedUpdate(DocumentEvent e){filter();}
        });
        addHierarchyListener(e -> { if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED)!=0) { if(isShowing()){ refresh(); timer.start(); } else timer.stop(); } });
        appearanceChanged();
    }
    private static JTextArea area() { var a=new JTextArea();a.setEditable(false);a.setLineWrap(true);a.setWrapStyleWord(true);a.setFont(new Font("Segoe UI",Font.PLAIN,12));a.setBorder(BorderFactory.createEmptyBorder(10,2,10,2));return a; }
    private String origin(JvmProcesses.Info info) { return I18n.t(info.pid()==ProcessHandle.current().pid() ? "Bu Starter" : managed.containsKey(info.pid()) ? "Starter ile" : "Harici"); }
    private String application(JvmProcesses.Info info) {
        if (info.pid()==ProcessHandle.current().pid()) return "JAR Starter";
        if (managed.containsKey(info.pid())) return managed.get(info.pid());
        if (info.command().isBlank()) return info.name();
        // Windows command lines can contain backslash escapes; preserve the original in details.
        var match=java.util.regex.Pattern.compile("(?:^|\\s)-jar\\s+(?:\"([^\"]+)\"|(\\S+))").matcher(info.command());
        if(match.find()){String jar=match.group(1)!=null?match.group(1):match.group(2);int i=Math.max(jar.lastIndexOf('\\'),jar.lastIndexOf('/'));return jar.substring(i+1);}
        return info.name() + " · classpath / JVM";
    }
    private JvmProcesses.Info selected() { int row=table.getSelectedRow();return row<0?null:rows.get(table.convertRowIndexToModel(row)); }
    private void showSelected() {
        var info=selected();
        if(info==null){details.setText(I18n.t("Listeden bir JVM seçin.\n\nStarter dışında başlatılan java.exe ve javaw.exe süreçleri de burada görünür."));command.setText("");return;}
        String start=info.started()==null?I18n.t("Erişilemiyor"):DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss").format(info.started().atZone(ZoneId.systemDefault()));
        String uptime=info.started()==null?I18n.t("Erişilemiyor"):Duration.between(info.started(),Instant.now()).toHours()+(UiPreferences.language.equals("en")?" h ":" sa ") +Duration.between(info.started(),Instant.now()).toMinutesPart()+(UiPreferences.language.equals("en")?" min":" dk");
        details.setText(application(info)+"\n\n"+infoField("PID / ÜST SÜREÇ",info.pid()+" / "+info.parentPid())+infoField("KAYNAK",origin(info))+infoField("BAŞLANGIÇ",start)+infoField("ÇALIŞMA SÜRESİ",uptime)
            +infoField("JAVA EXECUTABLE",info.executable().isBlank()?I18n.t("Erişilemiyor"):info.executable())
            +infoField("BELLEK (ÇALIŞMA KÜMESİ)",info.workingSetBytes()<0?I18n.t("Erişilemiyor"):String.format(Locale.ROOT,"%.1f MiB",info.workingSetBytes()/1048576.0))
            +infoField("TOPLAM CPU SÜRESİ",info.cpuSeconds()<0?I18n.t("Erişilemiyor"):String.format(Locale.ROOT,"%.2f s",info.cpuSeconds())));
        command.setText(info.command().isBlank()?I18n.t("Komut satırına erişilemiyor."):info.command());details.setCaretPosition(0);command.setCaretPosition(0);
    }
    private String infoField(String key,String value){return I18n.t(key)+"\n"+value+"\n\n";}

    private void filter() {
        String q=search.getText().strip().toLowerCase(Locale.ROOT);
        sorter.setRowFilter(new RowFilter<>() { public boolean include(Entry<? extends AbstractTableModel,? extends Integer> entry){var info=rows.get(entry.getIdentifier());return (info.pid()+" "+application(info)+" "+origin(info)+" "+info.executable()+" "+info.command()).toLowerCase(Locale.ROOT).contains(q);} });
        showSelected();
    }
    void appearanceChanged() {
        table.setBackground(Theme.PANEL);table.setForeground(Theme.TEXT);table.setSelectionBackground(Theme.SELECTED);table.setSelectionForeground(Theme.ACCENT);
        for(int i=0;i<model.getColumnCount();i++)table.getColumnModel().getColumn(i).setHeaderValue(model.getColumnName(i));
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer(){public Component getTableCellRendererComponent(JTable t,Object value,boolean selected,boolean focused,int row,int col){super.getTableCellRendererComponent(t,value,false,false,row,col);setBackground(Theme.PANEL);setForeground(Theme.MUTED);setFont(new Font("Segoe UI",Font.BOLD,11));setBorder(BorderFactory.createEmptyBorder(10,14,10,14));return this;}});
        table.getTableHeader().repaint();showSelected();
    }
    void refresh() {
        if(busy)return;busy=true;status.setText(I18n.t("Windows JVM süreçleri okunuyor…"));
        var currentManaged=Map.copyOf(managedSource.get());var previous=selected();
        new SwingWorker<List<JvmProcesses.Info>,Void>() {
            protected List<JvmProcesses.Info> doInBackground() throws Exception { return JvmProcesses.snapshot(); }
            protected void done() {
                busy=false;
                try {
                    rows=get();managed=currentManaged;table.clearSelection();model.fireTableDataChanged();filter();
                    if(previous!=null)for(int i=0;i<rows.size();i++)if(rows.get(i).pid()==previous.pid()){int view=table.convertRowIndexToView(i);if(view>=0)table.setRowSelectionInterval(view,view);break;}
                    if(table.getSelectedRow()<0 && table.getRowCount()>0)table.setRowSelectionInterval(0,0);
                    long external=rows.stream().filter(i->origin(i).equals(I18n.t("Harici"))).count();
                    metrics.setText(I18n.t(rows.size()+" JVM   ·   "+external+" harici süreç   ·   "+String.format(Locale.ROOT,"%.0f MiB",rows.stream().mapToLong(i->Math.max(0,i.workingSetBytes())).sum()/1048576.0)+" toplam çalışma kümesi"));
                    status.setText(I18n.t("Son güncelleme: "+java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))+" · Windows CIM · Salt okunur"));
                } catch(Exception e){status.setText(I18n.t("Güncellenemedi: "+(e.getCause()==null?e.getMessage():e.getCause().getMessage())+" · Önceki veriler korunuyor"));}
            }
        }.execute();
    }
}
