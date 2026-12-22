package com.brsvs.miragemanager;

import com.brsvs.miragemanager.ui.ConnectDialog;
import com.brsvs.miragemanager.ui.MainFrame;
import com.brsvs.miragemanager.ui.Ui;
import com.fasterxml.jackson.databind.ObjectMapper;
import javax.swing.*;

/** Entry point: {@code java -jar mirage-manager.jar [--demo]}. */
public final class MirageManager {
    private MirageManager() { }

    public static void main(String[] args) {
        boolean demo = java.util.Arrays.asList(args).contains("--demo");
        ObjectMapper mapper = new ObjectMapper();
        SwingUtilities.invokeLater(() -> {
            Ui.installLookAndFeel();
            if (demo) {
                Ui.async(null, () -> DemoDatabase.open(mapper), backend -> new MainFrame(backend, mapper).setVisible(true),
                    error -> { Ui.error(null, error); System.exit(1); });
                return;
            }
            ManagerBackend backend = new ConnectDialog(null, mapper).showDialog();
            if (backend == null) { System.exit(0); return; }
            new MainFrame(backend, mapper).setVisible(true);
        });
    }
}
