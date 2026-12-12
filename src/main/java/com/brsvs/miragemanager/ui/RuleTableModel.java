package com.brsvs.miragemanager.ui;

import com.brsvs.mirage.core.Rule;
import com.brsvs.mirage.core.RuleDefinition;
import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;

final class RuleTableModel extends AbstractTableModel {
    static final int STATE = 0, RULE = 1, TYPE = 2, TARGET = 3, PRIORITY = 4, ACTION = 5, REVISION = 6;
    private static final String[] COLUMNS = {"DURUM", "KURAL", "TİP", "HEDEF", "ÖNCELİK", "AKSİYON", "REV"};
    private List<RuleDefinition> rows = new ArrayList<>();

    void setRows(List<RuleDefinition> rows) { this.rows = new ArrayList<>(rows); fireTableDataChanged(); }
    RuleDefinition row(int modelIndex) { return rows.get(modelIndex); }
    List<RuleDefinition> rows() { return List.copyOf(rows); }
    int indexOf(long id) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).rule().id() == id) return i;
        return -1;
    }

    @Override public int getRowCount() { return rows.size(); }
    @Override public int getColumnCount() { return COLUMNS.length; }
    @Override public String getColumnName(int column) { return COLUMNS[column]; }
    @Override public Class<?> getColumnClass(int column) { return column == PRIORITY || column == REVISION ? Long.class : String.class; }
    @Override public Object getValueAt(int rowIndex, int column) {
        RuleDefinition d = rows.get(rowIndex); Rule r = d.rule();
        return switch (column) {
            case STATE -> d.enabled() ? "Aktif" : "Kapalı";
            case RULE -> r.code();
            case TYPE -> r.targetType().name();
            case TARGET -> r.targetName();
            case PRIORITY -> (long) r.priority();
            case ACTION -> r.action().name() + (r.delayMs() > 0 ? " +" + r.delayMs() + "ms" : "");
            case REVISION -> r.revision();
            default -> null;
        };
    }
    /** Primary/secondary lines for the two-line cells. */
    String[] lines(int modelIndex, int column) {
        RuleDefinition d = rows.get(modelIndex); Rule r = d.rule();
        return column == RULE ? new String[] {r.code(), "#" + r.id() + " · " + d.name()} : new String[] {r.targetName(), operation(r)};
    }
    static String operation(Rule r) {
        return switch (r.targetType()) {
            case BEAN -> r.methodName() == null ? "" : r.methodName() + "(…)";
            default -> ((r.httpMethod() == null ? "*" : r.httpMethod()) + " " + (r.pathPattern() == null ? "/**" : r.pathPattern())).trim();
        };
    }
}
