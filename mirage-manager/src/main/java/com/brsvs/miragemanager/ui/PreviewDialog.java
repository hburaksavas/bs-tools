package com.brsvs.miragemanager.ui;

import com.brsvs.mirage.core.Invocation;
import com.brsvs.mirage.core.RuleDefinition;
import com.brsvs.miragemanager.ManagerBackend;
import com.brsvs.miragemanager.RuleDraft;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.HashMap;
import java.util.Map;

/** Runs Mirage's preview (no DB write, no delay, counters untouched) against a sample input. */
final class PreviewDialog extends JDialog {
    private static final Map<String, String> LAST_INPUT = new HashMap<>();

    /** Seeds the input shown next time a preview opens for this rule code (e.g. the request of a logged call). */
    static void rememberInput(String code, String input) { if (code != null && input != null) LAST_INPUT.put(code, input); }

    PreviewDialog(Window owner, ManagerBackend backend, ObjectMapper mapper, RuleDefinition definition) {
        super(owner, "Önizleme · " + definition.rule().code(), ModalityType.MODELESS);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JTextArea input = Ui.jsonArea(), output = Ui.jsonArea();
        output.setEditable(false);
        String key = definition.rule().code();
        input.setText(LAST_INPUT.getOrDefault(key, sample(definition, mapper)));
        input.setCaretPosition(0);
        JLabel status = new JLabel(" ");

        JPanel left = new JPanel(new BorderLayout(0, 4));
        JLabel inputLabel = Widgets.section("Girdi");
        inputLabel.setToolTipText(definition.rule().targetType() == Invocation.TargetType.BEAN
            ? "{\"arguments\":[…],\"parameterTypes\":[…]}" : "{\"body\":…,\"headers\":{…},\"query\":{…},\"path\":…,\"pathParams\":{…}}");
        left.add(inputLabel, BorderLayout.NORTH);
        left.add(Widgets.codeBox(input), BorderLayout.CENTER); left.setOpaque(false);
        JPanel right = new JPanel(new BorderLayout(0, 4));
        right.add(Widgets.section("Üretilen yanıt"), BorderLayout.NORTH);
        right.add(Widgets.codeBox(output), BorderLayout.CENTER); right.setOpaque(false);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setResizeWeight(0.5); split.setBorder(null); split.setOpaque(false); split.setDividerSize(16);

        JButton run = Widgets.primary("Çalıştır", Widgets.PLAY, () -> {
            final JsonNode json;
            try { json = mapper.readTree(input.getText()); }
            catch (Exception e) { status.setText("Girdi geçerli JSON değil: " + Ui.message(e).lines().findFirst().orElse("")); return; }
            LAST_INPUT.put(key, input.getText());
            status.setText("Çalışıyor…");
            Ui.async(this, () -> backend.preview(definition, json), result -> {
                output.setText(RuleDraft.pretty(mapper, result)); output.setCaretPosition(0);
                status.setText("Tamam — MATCH koşulu önizlemede değerlendirilmez; yalnızca RESPONSE üretilir.");
            }, error -> { output.setText(""); status.setText(Ui.message(error).replace('\n', ' ')); });
        });
        JPanel bottom = new JPanel(new BorderLayout(8, 0)); bottom.setOpaque(false); bottom.setBorder(new EmptyBorder(14, 0, 0, 0));
        bottom.add(status, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); buttons.setOpaque(false);
        buttons.add(Widgets.secondary("Kapat", (char) 0, this::dispose)); buttons.add(run);
        bottom.add(buttons, BorderLayout.EAST);

        JPanel content = Widgets.surface(new BorderLayout(0, 10), "Mirage.card"); content.setBorder(new EmptyBorder(20, 24, 20, 24));
        content.add(Widgets.title("Yanıt önizleme · " + definition.rule().code(), 17), BorderLayout.NORTH);
        content.add(split, BorderLayout.CENTER); content.add(bottom, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().setDefaultButton(run);
        setSize(980, 560); setLocationRelativeTo(owner);
    }

    static String sample(RuleDefinition definition, ObjectMapper mapper) {
        ObjectNode root = mapper.createObjectNode();
        if (definition.rule().targetType() == Invocation.TargetType.BEAN) {
            ArrayNode args = root.putArray("arguments");
            ArrayNode types = root.putArray("parameterTypes");
            JsonNode signature = definition.rule().content("TARGET_SIGNATURE");
            if (signature != null && signature.isArray()) signature.forEach(t -> { types.add(t.asText()); args.addNull(); });
        } else {
            root.putObject("body"); root.putObject("headers"); root.putObject("query");
            // Mirage adds path and the pattern's {variables} at runtime; preview needs them in the input explicitly.
            String pattern = definition.rule().pathPattern() == null ? "/" : definition.rule().pathPattern();
            ObjectNode params = mapper.createObjectNode();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\{([^}:]+)(:[^}]*)?}").matcher(pattern);
            while (m.find()) params.put(m.group(1), "1");
            String path = pattern.replaceAll("\\{[^}]*}", "1").replace("/**", "").replace("**", "").replace("*", "x");
            root.put("path", path.isEmpty() ? "/" : path);
            root.set("pathParams", params);
        }
        return RuleDraft.pretty(mapper, root);
    }
}
