package com.brsvs.jarstarter;

import javax.swing.*;
import javax.imageio.ImageIO;
import javax.tools.ToolProvider;
import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

/** Headful integration test, isolated from the user's workspace and shortcuts. */
public class WorkspaceTest {
    private static Starter window;
    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("jar-starter-workspace-test-");
        String previousHome = System.getProperty("user.home");
        String previousApps = System.getProperty("jarstarter.apps");
        System.setProperty("jarstarter.apps",temp.resolve("apps").toString());
        System.setProperty("user.home", temp.toString());
        try {
            Path source = temp.resolve("Demo.java");
            Files.writeString(source, "public class Demo { public static void main(String[] args) throws Exception { System.out.println(\"READY \" + args[0] + \" \" + System.getProperty(\"demo.flag\")); System.out.println(System.getProperty(\"user.dir\")); Thread.sleep(args.length > 1 ? Long.parseLong(args[1]) : 3000); } }");
            if (ToolProvider.getSystemJavaCompiler().run(null, null, null, "--release", "17", "-d", temp.toString(), source.toString()) != 0) throw new AssertionError("Fixture compilation");
            Path jar = temp.resolve("Workspace Demo.jar");
            var manifest = new Manifest(); manifest.getMainAttributes().putValue("Manifest-Version", "1.0"); manifest.getMainAttributes().putValue("Main-Class", "Demo");
            try (var out = new JarOutputStream(Files.newOutputStream(jar), manifest)) { out.putNextEntry(new JarEntry("Demo.class")); Files.copy(temp.resolve("Demo.class"), out); out.closeEntry(); }
            edt(() -> { Theme.install(); window = new Starter(); window.setVisible(true); });
            await(() -> !(boolean) field("scanning"));
            edt(() -> capture("workspace-empty.png"));
            edt(() -> call("addJar", Path.class, jar));
            await(() -> ((Starter.Entry) field("selected")).minimum != null);
            edt(() -> {
                var entry = (Starter.Entry) field("selected"); entry.name = "Workspace Demo"; entry.vm = "-Ddemo.flag=enabled"; entry.args = "\"hello world\"";
                call("toggleFavorite");
                call("navigate", String.class, "Favoriler"); check(((DefaultListModel<?>) field("visible")).size() == 1, "favorites filter");
                ((JTextField) field("search")).setText("no-match"); check(((DefaultListModel<?>) field("visible")).isEmpty(), "search filter");
                ((JTextField) field("search")).setText(""); call("navigate", String.class, "Tüm uygulamalar");
                call("launch", Starter.Entry.class, entry); call("launch", Starter.Entry.class, entry);
            });
            await(() -> { var entry = (Starter.Entry) field("selected"); return entry.process != null && entry.log != null; });
            edt(() -> capture("workspace-running.png"));
            await(() -> ((Starter.Entry) field("selected")).exitCode != null);
            await(() -> ((JTextArea) field("console")).getText().contains("READY hello world enabled"));
            edt(() -> {
                var entry = (Starter.Entry) field("selected");
                check(entry.exitCode == 0, "exit code");
                try { check(Files.readString(entry.log).contains("READY hello world enabled"), "real process arguments and output"); } catch (Exception e) { throw new RuntimeException(e); }
                try (var logs = Files.list(entry.log.getParent())) { check(logs.count() == 1, "duplicate launch guard"); } catch (Exception e) { throw new RuntimeException(e); }
                call("launch", Starter.Entry.class, entry);
            });
            await(() -> { var entry = (Starter.Entry) field("selected"); return !entry.starting && entry.process.isAlive(); });
            edt(() -> {
                var acceptDialog = new javax.swing.Timer(100, e -> {
                    for (var w : java.awt.Window.getWindows()) if (w instanceof JDialog dialog && dialog.isVisible()) {
                        acceptOption(dialog.getContentPane());
                    }
                });
                acceptDialog.start();
                try { call("stopSelected"); } finally { acceptDialog.stop(); }
            });
            await(() -> !((Starter.Entry) field("selected")).process.isAlive());
            edt(() -> {
                call("navigate", String.class, "Java kurulumları"); capture("workspace-runtimes.png");
                ((javax.swing.Timer) field("timer")).stop(); window.dispose(); window = new Starter(); window.setVisible(true);
                var entry = (Starter.Entry) field("selected"); check(entry.favorite && entry.vm.equals("-Ddemo.flag=enabled") && entry.lastRun > 0 && entry.log != null, "workspace persistence");
            });
            await(() -> !(boolean) field("scanning"));
            for (String name : List.of("Rapor Merkezi", "API Gateway", "Veri Aktarımı", "Görev Yöneticisi")) {
                Path copy = temp.resolve(name + ".jar"); Files.copy(jar, copy); edt(() -> call("addJar", Path.class, copy));
            }
            await(() -> ((Starter.Entry) field("selected")).minimum != null);
            edt(() -> capture("workspace-library.png"));
            edt(() -> window.setSize(1180, 760));
            Thread.sleep(300);
            edt(() -> { window.validate(); capture("workspace-compact.png"); check(((JList<?>) field("list")).getFixedCellWidth() > 0, "responsive card width"); });
            edt(() -> {
                var closeDialog = new javax.swing.Timer(300, e -> {
                    for (var w : java.awt.Window.getWindows()) if (w instanceof JDialog dialog && dialog.isVisible()) {
                        try { var image = new BufferedImage(dialog.getWidth(),dialog.getHeight(),BufferedImage.TYPE_INT_RGB); var g=image.createGraphics(); dialog.paint(g);g.dispose();ImageIO.write(image,"png",Path.of("build/workspace-settings.png").toFile()); } catch (Exception ex) { throw new RuntimeException(ex); }
                        dialog.dispose();
                    }
                });
                closeDialog.start(); try { call("options",Starter.Entry.class,field("selected")); } finally { closeDialog.stop(); }
            });
            if (System.getProperty("os.name").startsWith("Windows")) {
                edt(() -> { window.setSize(1440,920);call("navigate",String.class,"JVM süreçleri"); });
                await(() -> {
                    var panel=jvmPanel();
                    return !(boolean) panelField(panel,"busy") && ((JTable)panelField(panel,"table")).getRowCount()>0;
                });
                edt(() -> {
                    var panel=jvmPanel();var query=(JTextField)panelField(panel,"search");
                    query.setText(""+ProcessHandle.current().pid());
                    check(((JTable)panelField(panel,"table")).getRowCount()==1,"JVM PID filtering");
                    query.setText("");capture("workspace-jvms.png");
                });
            }
            if (java.awt.SystemTray.isSupported()) {
                var trayLaunches = new java.util.concurrent.atomic.AtomicInteger();
                edt(() -> {
                    call("syncTray");
                    var popup = java.awt.SystemTray.getSystemTray().getTrayIcons()[0].getPopupMenu();
                    var favorites = submenu(popup,"Favoriler"); var recent = submenu(popup,"Recent");
                    check(favorites.getItemCount()==1 && favorites.getItem(0).getLabel().equals("Workspace Demo"),"persistent tray favorite");
                    check(recent.getItemCount()==4 && recent.getItem(0).getLabel().equals("Görev Yöneticisi") && recent.getItem(3).getLabel().equals("Rapor Merkezi"),"recent means last added, newest first");
                    for(int i=0;i<popup.getItemCount();i++)check(!popup.getItem(i).getLabel().startsWith("JAR ekle"),"add JAR removed from tray");
                    var many = new java.util.ArrayList<TraySupport.Shortcut>();
                    for(int i=0;i<8;i++)many.add(new TraySupport.Shortcut("id"+i,"App "+i,i!=1,trayLaunches::incrementAndGet));
                    ((TraySupport)field("tray")).update(1,many,many);
                    check(favorites.getItemCount()==5 && recent.getItemCount()==4,"tray submenu limits");
                    check(!favorites.getItem(1).isEnabled(),"running item disabled");
                    var launch=favorites.getItem(0);
                    for(var listener:launch.getActionListeners())listener.actionPerformed(new java.awt.event.ActionEvent(launch,0,"launch"));
                });
                edt(() -> {
                    check(trayLaunches.get()==1,"tray launch callback");
                    ((TraySupport)field("tray")).update(0,List.of(),List.of());
                    var popup=java.awt.SystemTray.getSystemTray().getTrayIcons()[0].getPopupMenu();
                    check(!submenu(popup,"Favoriler").getItem(0).isEnabled() && !submenu(popup,"Recent").getItem(0).isEnabled(),"empty submenus");
                    call("syncTray");
                });
                edt(() -> {
                    check(field("tray") != null, "native tray icon installed");
                    window.dispatchEvent(new java.awt.event.WindowEvent(window, java.awt.event.WindowEvent.WINDOW_CLOSING));
                    check(!window.isVisible() && window.isDisplayable(), "close hides without disposing");
                    var icons = java.awt.SystemTray.getSystemTray().getTrayIcons();
                    check(icons.length == 1, "one tray icon for this application");
                    var restore = icons[0].getPopupMenu().getItem(0);
                    for (var listener : restore.getActionListeners()) listener.actionPerformed(new java.awt.event.ActionEvent(restore,0,"restore"));
                });
                edt(() -> check(window.isVisible(), "tray menu restores window"));
            }
            // Exercise the actual five-second timer while the window is hidden.
            edt(() -> window.setVisible(false));
            Path bundledFolder=Files.createDirectories(temp.resolve("apps/sync-demo"));
            Files.copy(jar,bundledFolder.resolve("demo.jar"));
            String descriptor="name=Sync Demo\njar=demo.jar\nargs=\"hello world\" 12000\njvmArgs=-Ddemo.flag=enabled\n";
            Files.writeString(bundledFolder.resolve("app.properties"),descriptor);
            await(() -> bundled("sync-demo")!=null && bundled("sync-demo").minimum!=null);
            edt(() -> { var entry=bundled("sync-demo");check(entry.process==null,"discovery never auto-launches");entry.favorite=true;call("save"); });
            Files.writeString(bundledFolder.resolve("app.properties"),descriptor.replace("Sync Demo","Updated Demo"));
            await(() -> bundled("sync-demo").name.equals("Updated Demo"));
            edt(() -> { check(bundled("sync-demo").favorite,"favorite preserved after manifest update");call("launch",Starter.Entry.class,bundled("sync-demo")); });
            await(() -> bundled("sync-demo").process!=null && bundled("sync-demo").process.isAlive());
            Files.writeString(bundledFolder.resolve("app.properties"),"jar=missing.jar\n");
            await(() -> bundled("sync-demo").sourceUnavailable);
            edt(() -> { var entry=bundled("sync-demo");check(entry.process.isAlive(),"invalid/deleted source does not kill process");
                try { check(Files.readString(entry.log).contains(bundledFolder.toString()),"bundled working directory"); } catch(Exception error){throw new RuntimeException(error);} entry.process.destroy(); });
            await(() -> !bundled("sync-demo").running());
            deleteTree(bundledFolder);
            await(() -> bundled("sync-demo")==null);
            edt(() -> check(((List<?>)field("entries")).size()==5,"only managed shortcuts removed"));
            edt(() -> {
                call("restoreWindow");call("navigate",String.class,"Tüm uygulamalar");
                ((JButton)((JPanel)field("languageChoices")).getComponent(1)).doClick();
                ((JButton)((JPanel)field("themeChoices")).getComponent(1)).doClick();
                check(((JButton)field("run")).getText().equals("Run"),"English actions applied live");
                check(Theme.BG.getRed()<40,"dark theme applied live");
                check(noLegacyControls(window),"no native checkbox or combo boxes");
                capture("workspace-dark-en.png");call("navigate",String.class,"Görünüm ve dil");capture("workspace-preferences.png");
                call("navigate",String.class,"JVM süreçleri");capture("workspace-jvms-dark.png");
                UiPreferences.language="tr";UiPreferences.theme="light";UiPreferences.load();check(UiPreferences.language.equals("en") && UiPreferences.theme.equals("dark"),"preferences persisted");
                invoke("applyPreferences",new Class<?>[]{String.class,String.class},new Object[]{"tr","light"});call("navigate",String.class,"Tüm uygulamalar");
                check(((JButton)field("run")).getText().equals("Çalıştır") && Theme.BG.getRed()>200,"language and theme restored");capture("workspace-clean-light.png");
            });
            System.out.println("PASS: live language/theme switching, preference persistence, modern controls, light/dark screenshots");
            System.out.println("PASS: hidden background apps sync, manifest update, favorites, working directory, live process retention and removal");
            System.out.println("PASS: UI search, favorites, real JAR launch, duplicate guard, arguments, live logs, exit status, process stop, persistence, screenshots");
        } finally {
            if (window != null) edt(() -> { ((javax.swing.Timer) field("timer")).stop(); window.dispose(); });
            if (java.awt.SystemTray.isSupported()) edt(() -> check(java.awt.SystemTray.getSystemTray().getTrayIcons().length == 0, "tray icon removed on dispose"));
            System.setProperty("user.home", previousHome);
            if(previousApps==null)System.clearProperty("jarstarter.apps");else System.setProperty("jarstarter.apps",previousApps);
            // Keep screenshots under build; remove only this test's uniquely created temp tree.
            deleteTree(temp);
        }
    }
    @SuppressWarnings("unchecked")
    private static Starter.Entry bundled(String id) { return ((List<Starter.Entry>)field("entries")).stream().filter(e->e.bundledId.equals(id)).findFirst().orElse(null); }
    private static boolean noLegacyControls(java.awt.Component component) { if(component instanceof JComboBox<?> || component instanceof JCheckBox)return false;if(component instanceof java.awt.Container container)for(var child:container.getComponents())if(!noLegacyControls(child))return false;return true; }
    private static void deleteTree(Path root) throws Exception {
        for(int attempt=0;;attempt++)try(var paths=Files.walk(root)){for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);return;}catch(java.io.IOException error){if(attempt>=40)throw error;Thread.sleep(100);}
    }
    private static Object field(String name) { try { var f = Starter.class.getDeclaredField(name); f.setAccessible(true); return f.get(window); } catch (Exception e) { throw new RuntimeException(e); } }
    private static JvmPanel jvmPanel() { for(var component:((JPanel)field("pages")).getComponents())if(component instanceof JvmPanel panel)return panel;throw new AssertionError("JVM panel missing"); }
    private static Object panelField(JvmPanel panel,String name) { try{var field=JvmPanel.class.getDeclaredField(name);field.setAccessible(true);return field.get(panel);}catch(Exception e){throw new RuntimeException(e);} }
    private static void call(String name) { invoke(name, new Class<?>[0], new Object[0]); }
    private static void call(String name, Class<?> type, Object value) { invoke(name, new Class<?>[]{type}, new Object[]{value}); }
    private static void invoke(String name, Class<?>[] types, Object[] values) { try { var m = Starter.class.getDeclaredMethod(name, types); m.setAccessible(true); m.invoke(window, values); } catch (Exception e) { throw new RuntimeException(e); } }
    private static void edt(Runnable action) throws Exception { SwingUtilities.invokeAndWait(action); }
    private static void check(boolean value, String name) { if (!value) throw new AssertionError(name); }
    private static java.awt.Menu submenu(java.awt.PopupMenu popup,String prefix) { for(int i=0;i<popup.getItemCount();i++)if(popup.getItem(i) instanceof java.awt.Menu menu && menu.getLabel().startsWith(prefix))return menu;throw new AssertionError("Missing menu: "+prefix); }
    private static void acceptOption(java.awt.Container container) {
        for (var c : container.getComponents()) {
            if (c instanceof JOptionPane pane) { pane.setValue(JOptionPane.OK_OPTION); return; }
            if (c instanceof java.awt.Container nested) acceptOption(nested);
        }
    }
    private static void await(java.util.function.BooleanSupplier test) throws Exception {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(25); boolean[] passed = {false};
        while (System.nanoTime() < deadline) { edt(() -> passed[0] = test.getAsBoolean()); if (passed[0]) return; Thread.sleep(100); }
        throw new AssertionError("Timed out waiting for workspace state");
    }
    private static void capture(String name) {
        try {
            var image = new BufferedImage(window.getWidth(), window.getHeight(), BufferedImage.TYPE_INT_RGB); var g = image.createGraphics(); window.paint(g); g.dispose();
            Path target = Path.of("build", name); ImageIO.write(image, "png", target.toFile());
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
