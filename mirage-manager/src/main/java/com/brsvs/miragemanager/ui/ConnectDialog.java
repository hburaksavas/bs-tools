package com.brsvs.miragemanager.ui;

import com.brsvs.miragemanager.ConnectionProfile;
import com.brsvs.miragemanager.DemoDatabase;
import com.brsvs.miragemanager.ManagerBackend;
import com.fasterxml.jackson.databind.ObjectMapper;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.Arrays;

/** Picks a saved profile (URL/user/schema) or demo mode; the password is only kept for this connection attempt. */
public final class ConnectDialog extends JDialog {
    private final ObjectMapper mapper;
    private final JComboBox<ConnectionProfile> profiles = new JComboBox<>();
    private final JTextField name = new JTextField(28);
    private final JTextField url = new JTextField("jdbc:oracle:thin:@//localhost:1521/FREEPDB1", 30);
    private final JTextField user = new JTextField(28);
    private final JPasswordField password = new JPasswordField(28);
    private final JTextField schema = new JTextField(28);
    private final JButton connect = new JButton("Bağlan");
    private final JButton demo = new JButton("Demo veritabanı");
    private final JLabel status = new JLabel(" ");
    private ManagerBackend result;

    public ConnectDialog(Window owner, ObjectMapper mapper) {
        super(owner, "Mirage Manager · Bağlantı", ModalityType.APPLICATION_MODAL);
        this.mapper = mapper;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        // Left: brand panel with gradient; right: the form, label-above-field like a web sign-in card.
        JPanel brand = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(new GradientPaint(0, 0, new Color(0x4F46E5), getWidth(), getHeight(), new Color(0x0EA5E9)));
                g2.fillRect(0, 0, getWidth(), getHeight()); g2.dispose();
            }
        };
        brand.setPreferredSize(new Dimension(290, 10));
        brand.setBorder(new EmptyBorder(32, 28, 28, 28));
        JLabel logo = new JLabel(new ImageIcon(MainFrame.icon().getScaledInstance(44, 44, Image.SCALE_SMOOTH)));
        JLabel name1 = new JLabel("Mirage Manager"); name1.setForeground(Color.WHITE);
        name1.putClientProperty("FlatLaf.style", "font:bold +9");
        JLabel blurb = new JLabel("<html><body style='width:190px'>Oracle'daki Mirage mock kurallarını oluşturun, düzenleyin, "
            + "açıp kapatın ve çağrı loglarını inceleyin.<br><br>Şifre hiçbir yere kaydedilmez.</body></html>");
        blurb.setForeground(new Color(0xE0E7FF));
        JPanel brandText = new JPanel(); brandText.setOpaque(false); brandText.setLayout(new BoxLayout(brandText, BoxLayout.Y_AXIS));
        for (JComponent c : new JComponent[] {logo, name1, blurb}) { c.setAlignmentX(0); brandText.add(c); brandText.add(Box.createVerticalStrut(14)); }
        brand.add(brandText, BorderLayout.NORTH);

        JPanel form = Widgets.surface(new GridBagLayout(), "Mirage.card");
        form.setBorder(new EmptyBorder(28, 28, 12, 28));
        int y = 0;
        var tc = cell(y++); form.add(Widgets.title("Veritabanına bağlan", 19), tc);
        var hc = cell(y++); hc.insets = new Insets(0, 0, 14, 0);
        form.add(Widgets.muted("Mirage tablolarının kurulu olduğu Oracle kullanıcısı / şeması"), hc);
        y = field(form, y, "Kayıtlı profil", profiles);
        y = field(form, y, "Profil adı", name);
        y = field(form, y, "JDBC URL", url);
        JPanel creds = new JPanel(new GridLayout(1, 2, 12, 0)); creds.setOpaque(false);
        creds.add(labeled("Kullanıcı", user)); creds.add(labeled("Şifre", password));
        var cc = cell(y++); form.add(creds, cc);
        y = field(form, y, "Şema (isteğe bağlı)", schema);
        var sc = cell(y++); form.add(status, sc);
        status.putClientProperty("FlatLaf.style", "foreground:$Mirage.muted");
        url.setFont(Ui.MONO);
        name.putClientProperty("JTextField.placeholderText", "Ör. Test ortamı");
        schema.putClientProperty("JTextField.placeholderText", "Boş: kullanıcının kendi şeması");
        password.putClientProperty("JTextField.showRevealButton", true);
        schema.setToolTipText("Tablolar bağlanan kullanıcıdan farklı bir şemadaysa: ALTER SESSION SET CURRENT_SCHEMA");

        JButton save = Widgets.ghost("Profili kaydet", Widgets.SAVE, this::saveProfile);
        JButton remove = Widgets.ghost("Sil", Widgets.DELETE, this::removeProfile);
        JButton cancel = Widgets.secondary("Kapat", (char) 0, this::dispose);
        connect.setText("Bağlan");
        connect.putClientProperty("FlatLaf.style", "background:$Mirage.accent; foreground:#FFFFFF; borderWidth:0; focusWidth:0; font:bold");
        connect.addActionListener(e -> connect());
        demo.setText("Demo ile dene");
        demo.putClientProperty("FlatLaf.style", "background:$Mirage.card; borderColor:$Mirage.cardBorder; focusWidth:0");
        demo.addActionListener(e -> openDemo());
        demo.setToolTipText("Bellek içi H2 (Oracle modu); Mirage şeması ve örnek kurallarla. Oracle'a yazmaz.");

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0)); left.setOpaque(false); left.add(save); left.add(remove);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); right.setOpaque(false);
        right.add(cancel); right.add(demo); right.add(connect);
        JPanel buttons = Widgets.surface(new BorderLayout(), "Mirage.card"); buttons.setBorder(new EmptyBorder(10, 22, 24, 28));
        buttons.add(left, BorderLayout.WEST); buttons.add(right, BorderLayout.EAST);

        JPanel main = Widgets.surface(new BorderLayout(), "Mirage.card");
        main.add(form, BorderLayout.CENTER); main.add(buttons, BorderLayout.SOUTH);
        getContentPane().add(brand, BorderLayout.WEST);
        getContentPane().add(main, BorderLayout.CENTER);
        getRootPane().setDefaultButton(connect);

        reloadProfiles(null);
        profiles.addActionListener(e -> {
            if (profiles.getSelectedItem() instanceof ConnectionProfile p) {
                name.setText(p.name()); url.setText(p.url()); user.setText(p.user()); schema.setText(p.schema());
                password.setText(""); password.requestFocusInWindow();
            }
        });
        if (profiles.getItemCount() > 0) profiles.setSelectedIndex(0);
        setSize(860, 560); setResizable(false); setLocationRelativeTo(owner);
    }

    private static GridBagConstraints cell(int y) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0; c.gridy = y; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 10, 0);
        return c;
    }
    private static int field(JPanel form, int y, String label, JComponent input) { form.add(labeled(label, input), cell(y)); return y + 1; }
    private static JComponent labeled(String label, JComponent input) {
        JPanel p = new JPanel(new BorderLayout(0, 5)); p.setOpaque(false);
        JLabel l = new JLabel(label); l.putClientProperty("FlatLaf.style", "font:-1 bold; foreground:$Mirage.muted");
        p.add(l, BorderLayout.NORTH); p.add(input, BorderLayout.CENTER);
        return p;
    }

    /** Shows the dialog; null when closed without connecting. */
    public ManagerBackend showDialog() { setVisible(true); return result; }

    private ConnectionProfile current() { return new ConnectionProfile(name.getText(), url.getText(), user.getText(), schema.getText()); }

    private void reloadProfiles(String select) {
        profiles.removeAllItems();
        for (ConnectionProfile p : ConnectionProfile.loadAll()) {
            profiles.addItem(p);
            if (p.name().equals(select)) profiles.setSelectedItem(p);
        }
    }
    private void saveProfile() {
        ConnectionProfile p = current();
        if (p.name().isEmpty()) { status.setText("Profil adı girin."); return; }
        ConnectionProfile.save(p); reloadProfiles(p.name()); status.setText("Profil kaydedildi: " + p.name());
    }
    private void removeProfile() {
        if (!(profiles.getSelectedItem() instanceof ConnectionProfile p)) return;
        if (JOptionPane.showConfirmDialog(this, "'" + p.name() + "' profili silinsin mi?", "Profil", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        ConnectionProfile.remove(p.name()); reloadProfiles(null); status.setText("Profil silindi.");
    }

    private void connect() {
        ConnectionProfile p = current();
        if (p.url().isEmpty() || p.user().isEmpty()) { status.setText("JDBC URL ve kullanıcı gerekli."); return; }
        char[] secret = password.getPassword();
        busy(true, "Bağlanılıyor…");
        Ui.async(this, () -> {
            try { return ManagerBackend.connect(p, secret, mapper); }
            finally { Arrays.fill(secret, '\0'); }
        }, this::finish, error -> { busy(false, " "); Ui.error(this, error); });
    }
    private void openDemo() {
        busy(true, "Demo veritabanı hazırlanıyor…");
        Ui.async(this, () -> DemoDatabase.open(mapper), this::finish, error -> { busy(false, " "); Ui.error(this, error); });
    }
    private void finish(ManagerBackend backend) {
        password.setText(""); result = backend; dispose();
    }
    private void busy(boolean busy, String text) {
        connect.setEnabled(!busy); demo.setEnabled(!busy); status.setText(text);
    }
}
