package com.brsvs.miragemanager.ui;

import com.brsvs.miragemanager.DemoDatabase;
import com.brsvs.miragemanager.ManagerBackend;
import com.brsvs.miragemanager.RuleDraft;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;

/** Opens the real window on the demo database and drives it. Run with: mvnw verify -Dui.test=true */
@EnabledIfSystemProperty(named = "mirage.uiTest", matches = "true")
class WindowSmokeTest {
    final ObjectMapper mapper = new ObjectMapper();

    @Test void selectEditSaveToggleAndLogs() throws Exception {
        ManagerBackend backend = DemoDatabase.open(mapper);
        MainFrame frame = edt(() -> { Ui.installLookAndFeel(); MainFrame f = new MainFrame(backend, mapper); f.setVisible(true); return f; });
        try {
            await(() -> edt(() -> frame.model().getRowCount()) == 3);
            snapshot(frame, "01-list.png");

            // Selecting a row loads the editor.
            edt(() -> { frame.table().setRowSelectionInterval(0, 0); return null; });
            String code = edt(() -> frame.editor().current().code);
            long id = edt(() -> frame.editor().current().id);
            assertFalse(edt(() -> frame.editor().isDirty()));
            snapshot(frame, "02-selected.png");

            // Editing through the form and saving bumps the revision in the DB.
            edt(() -> { RuleDraft d = frame.editor().read(); d.name = "UI ile düzenlendi"; frame.save(d); return null; });
            await(() -> backend.find(id).orElseThrow().rule().revision() == 2);
            assertEquals("UI ile düzenlendi", backend.find(id).orElseThrow().name());
            await(() -> edt(() -> frame.editor().current().revision) == 2);

            // Invalid JSON is reported and nothing is written.
            edt(() -> { RuleDraft d = frame.editor().read(); d.contents.put("RESPONSE", "{oops"); frame.save(d); return null; });
            assertEquals(2, backend.find(id).orElseThrow().rule().revision());

            // A new rule created from the form appears in the list.
            edt(() -> {
                RuleDraft d = new RuleDraft(); d.code = "SMOKE_NEW"; d.name = "Smoke"; d.targetName = "svc"; d.httpMethod = "GET"; d.pathPattern = "/s";
                d.contents.put("RESPONSE", "{\"ok\":true}");
                frame.editor().show(d); frame.save(frame.editor().read()); return null;
            });
            await(() -> edt(() -> frame.model().getRowCount()) == 4);
            snapshot(frame, "03-created.png");

            // Logs tab loads demo invocations and their stored bodies.
            edt(() -> { frame.showPage("logs"); return null; });
            await(() -> edt(() -> frame.logs().rowCount()) == 8);
            edt(() -> { int last = frame.logs().table().getRowCount() - 1; frame.logs().table().setRowSelectionInterval(last, last); return null; });
            await(() -> edt(() -> frame.logs().details().getTabCount()) >= 2);
            snapshot(frame, "04-logs.png");

            // A logged call becomes an unsaved, disabled rule draft in the editor.
            edt(() -> { frame.logs().createRule(); return null; });
            assertEquals("PAYMENT_SERVICE_POST_PAYMENTS", edt(() -> frame.editor().current().code));
            assertEquals(0L, (long) edt(() -> frame.editor().current().id));
            assertTrue(edt(() -> frame.editor().current().contents.get("RESPONSE")).contains("APPROVED"));
            snapshot(frame, "04b-from-log.png");

            // Suggestions: bean methods known from rules and logs.
            edt(() -> { RuleDraft d = new RuleDraft(); d.targetType = com.brsvs.mirage.core.Invocation.TargetType.BEAN; d.targetName = "customerService";
                frame.editor().show(d); frame.editor().methodSuggest.show(false); return null; });
            assertTrue(edt(() -> frame.editor().methodSuggest.isOpen()));
            assertEquals(List.of("findCustomer(String)", "listOrders(?)"), edt(() -> frame.editor().methodSuggest.visibleTexts()));
            edt(() -> { frame.editor().methodSuggest.show(false); return null; }); // re-open is idempotent
            edt(() -> { frame.editor().targetSuggest.show(false); return null; });
            assertEquals("customerService", edt(() -> frame.editor().targetSuggest.visibleTexts().get(0)));
            edt(() -> { for (var m : javax.swing.MenuSelectionManager.defaultManager().getSelectedPath()) m.getComponent().setVisible(false);
                frame.editor().show(null); frame.newRule(); return null; });
            assertTrue(edt(() -> javax.swing.MenuSelectionManager.defaultManager().getSelectedPath().length > 0
                || java.util.Arrays.stream(Window.getWindows()).anyMatch(w -> w.isVisible() && w != frame && w.getClass().getName().contains("Popup"))
                || frame.getLayeredPane().getComponentsInLayer(javax.swing.JLayeredPane.POPUP_LAYER).length > 0), "template menu is open");
            edt(() -> { javax.swing.MenuSelectionManager.defaultManager().clearSelectedPath(); return null; });

            // The editor only shows what the chosen type/action uses, and explains the rule in one sentence.
            edt(() -> { frame.showPage("rules"); int r = rowOf(frame, "CUSTOMER_NOT_FOUND"); frame.table().setRowSelectionInterval(r, r); return null; });
            assertEquals(List.of("MATCH", "EXCEPTION", "TARGET_SIGNATURE"), edt(() -> frame.editor().visibleContentTabs()));
            assertFalse(edt(() -> frame.editor().isFieldVisible("path")));
            assertFalse(edt(() -> frame.editor().isFieldVisible("httpStatus")));
            assertTrue(edt(() -> frame.editor().isFieldVisible("methodName")));
            assertTrue(edt(() -> frame.editor().summaryText()).startsWith("customerService.findCustomer(String) çağrıldığında"));
            snapshot(frame, "05a-bean-throw.png");
            edt(() -> { frame.table().setRowSelectionInterval(rowOf(frame, "PAYMENT_DATASET"), rowOf(frame, "PAYMENT_DATASET")); return null; });
            assertEquals(List.of("MATCH", "RESPONSE", "HEADERS", "DATASET"), edt(() -> frame.editor().visibleContentTabs()));
            assertTrue(edt(() -> frame.editor().isFieldVisible("httpStatus")));
            assertFalse(edt(() -> frame.editor().isFieldVisible("methodName")));
            assertEquals("", edt(() -> frame.editor().warningText()));
            snapshot(frame, "05b-feign-dataset.png");
            // Switching an HTTP rule to THROW keeps filled contents visible but flagged, and warns.
            edt(() -> { RuleDraft d = frame.editor().read(); d.action = com.brsvs.mirage.core.Rule.Action.THROW; frame.editor().show(d); return null; });
            assertTrue(edt(() -> frame.editor().visibleContentTabs()).containsAll(List.of("RESPONSE", "DATASET", "EXCEPTION")));
            assertTrue(edt(() -> frame.editor().warningText()).contains("Yanıt gövdesi doldurulmuş ama bu kuralda kullanılmıyor"));
            snapshot(frame, "05c-unused-warning.png");

            // API catalog: two demo documents (OpenAPI 3 YAML + Swagger 2 JSON) listed together, with state markers.
            edt(() -> { frame.showPage("apis"); return null; });
            await(() -> edt(() -> frame.apis().rowCount()) == 8);
            assertEquals(3, (int) edt(() -> frame.apis().specList().getModel().getSize()), "'Tüm tanımlar' + 2 documents");
            List<String> states = edt(() -> { var r = new java.util.ArrayList<String>();
                for (int i = 0; i < frame.apis().table().getRowCount(); i++) r.add(String.valueOf(frame.apis().table().getValueAt(i, 3))); return r; });
            assertTrue(states.contains("Kural var") && states.contains("JSON değil") && states.contains("Kapsanıyor"), states.toString());
            int getPayment = edt(() -> { for (int i = 0; i < frame.apis().table().getRowCount(); i++)
                if ("/payments/{paymentId}".equals(frame.apis().table().getValueAt(i, 1)) && "GET".equals(frame.apis().table().getValueAt(i, 0))) return i; return -1; });
            edt(() -> { frame.apis().table().setRowSelectionInterval(getPayment, getPayment); return null; });
            assertEquals("200", edt(() -> ((com.brsvs.miragemanager.openapi.ApiSpec.Resp) frame.apis().responses().getSelectedItem()).code()));
            snapshot(frame, "08-api-catalog.png");
            edt(() -> { frame.apis().specList().setSelectedIndex(2); return null; });
            await(() -> edt(() -> frame.apis().rowCount()) == 3);
            edt(() -> { frame.apis().specList().setSelectedIndex(0); return null; });
            await(() -> edt(() -> frame.apis().rowCount()) == 8);
            edt(() -> { frame.apis().table().setRowSelectionInterval(getPayment, getPayment); frame.apis().createDraft(); return null; });
            assertEquals("PAYMENT_SERVICE_GETPAYMENT", edt(() -> frame.editor().current().code));
            assertEquals("/payments/{paymentId}", edt(() -> frame.editor().current().pathPattern));
            assertTrue(edt(() -> frame.editor().read().contents.get("RESPONSE")).contains("$.pathParams.paymentId"));
            snapshot(frame, "08b-api-draft.png");
            // The add dialog renders (not shown modally in the test).
            SpecDialog dialog = edt(() -> { SpecDialog d = new SpecDialog(frame, backend.catalog(), null); d.pack(); d.setSize(720, 640); return d; });
            edt(() -> { dialog.setModalityType(java.awt.Dialog.ModalityType.MODELESS); dialog.setVisible(true); return null; });
            Thread.sleep(300);
            snapshot(dialog, "08c-spec-dialog.png");
            edt(() -> { dialog.dispose(); return null; });

            // Preview dialog renders a response.
            edt(() -> { frame.showPage("rules"); frame.table().clearSelection(); int r = rowOf(frame, "PAYMENT_DATASET"); frame.table().setRowSelectionInterval(r, r); return null; });
            edt(() -> { frame.preview(frame.editor().read()); return null; });
            Thread.sleep(500);
            snapshot(frame, "05-editor.png");
            JDialog preview = edt(() -> {
                for (Window w : Window.getWindows()) if (w instanceof PreviewDialog p && p.isVisible()) return p;
                return null;
            });
            assertNotNull(preview);
            edt(() -> { preview.getRootPane().getDefaultButton().doClick(); return null; });
            Thread.sleep(800);
            snapshot(preview, "06-preview.png");
            edt(() -> { preview.dispose(); return null; });

            // Dark theme renders without errors.
            edt(() -> { Theme.toggle(); SwingUtilities.updateComponentTreeUI(frame); return null; });
            snapshot(frame, "07-dark.png");
            edt(() -> { Theme.toggle(); return null; });

            ConnectDialog connect = edt(() -> { ConnectDialog d = new ConnectDialog(null, mapper); d.setModal(false); d.setVisible(true); return d; });
            snapshot(connect, "00-connect.png");
            edt(() -> { connect.dispose(); return null; });
        } finally {
            edt(() -> { frame.dispose(); return null; });
            backend.close();
        }
    }

    static <T> T edt(Callable<T> work) throws Exception {
        AtomicReference<T> result = new AtomicReference<>(); AtomicReference<Exception> error = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> { try { result.set(work.call()); } catch (Exception e) { error.set(e); } });
        if (error.get() != null) throw error.get();
        return result.get();
    }
    interface Check { boolean ok() throws Exception; }
    /** View row of the rule with this code. */
    static int rowOf(MainFrame frame, String code) {
        for (int v = 0; v < frame.table().getRowCount(); v++)
            if (code.equals(frame.model().row(frame.table().convertRowIndexToModel(v)).rule().code())) return v;
        throw new AssertionError("no row " + code);
    }
    static void await(Check check) throws Exception {
        long end = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < end) { if (check.ok()) return; Thread.sleep(50); }
        int i = 0;
        for (Window w : Window.getWindows()) if (w.isVisible()) snapshot(w, "failure-" + (i++) + ".png");
        fail("Condition not reached within 10s");
    }
    static void snapshot(Window window, String name) throws Exception {
        Thread.sleep(300);
        BufferedImage image = edt(() -> {
            BufferedImage img = new BufferedImage(window.getWidth(), window.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics(); window.paint(g); g.dispose(); return img;
        });
        File dir = new File("target/ui-snapshots"); dir.mkdirs();
        ImageIO.write(image, "png", new File(dir, name));
    }
}
