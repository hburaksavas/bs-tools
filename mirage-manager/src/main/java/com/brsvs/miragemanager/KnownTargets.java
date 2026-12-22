package com.brsvs.miragemanager;

import com.brsvs.mirage.core.Invocation;
import com.brsvs.mirage.core.Rule;
import com.brsvs.mirage.core.RuleDefinition;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.*;

/**
 * Targets and operations the user has already touched: from existing rules and from invocation logs.
 * Logs reveal every called method of beans listed in {@code mirage.bean-names} (calls without a rule are logged as NO_MATCH),
 * but for FEIGN/HTTP_IN only calls of targets that already have a rule, because Mirage skips calls with no HTTP candidate.
 * The OpenAPI catalog fills that gap for HTTP targets.
 */
public final class KnownTargets {
    /** One operation: BEAN method (with signature when known) or HTTP method + path. */
    public record Operation(Invocation.TargetType type, String target, String method, String path, JsonNode signature,
                            int ruleCount, long callCount, Instant lastSeen, int apiCount) {
        public String label() {
            if (type == Invocation.TargetType.BEAN) return method + (signature == null ? "(?)" : "(" + params(signature) + ")");
            return ((method == null ? "*" : method) + " " + (path == null ? "/**" : path)).trim();
        }
        public String detail() {
            List<String> parts = new ArrayList<>();
            if (ruleCount > 0) parts.add(ruleCount + " kural");
            if (callCount > 0) parts.add(callCount + " çağrı");
            if (apiCount > 0) parts.add("OpenAPI");
            return String.join(" · ", parts);
        }
        /** Short source tag for suggestion lists. */
        public String source() { return ruleCount > 0 ? "kural" : callCount > 0 ? "log" : "api"; }
        private static String params(JsonNode signature) {
            List<String> names = new ArrayList<>();
            signature.forEach(t -> { String s = t.asText(); names.add(s.substring(s.lastIndexOf('.') + 1)); });
            return String.join(", ", names);
        }
    }
    public record Target(Invocation.TargetType type, String name, int ruleCount, long callCount, int apiCount) {
        public String detail() {
            List<String> parts = new ArrayList<>();
            if (ruleCount > 0) parts.add(ruleCount + " kural");
            if (callCount > 0) parts.add(callCount + " çağrı");
            if (apiCount > 0) parts.add(apiCount + " OpenAPI endpoint");
            return String.join(" · ", parts);
        }
    }

    public static final KnownTargets EMPTY = new KnownTargets(List.of());
    private final List<Operation> operations;

    private KnownTargets(List<Operation> operations) { this.operations = List.copyOf(operations); }

    public static KnownTargets build(List<RuleDefinition> rules, List<LogRepository.OperationStat> stats) {
        return build(rules, stats, List.of());
    }
    /** Also lists operations of the OpenAPI catalog, so targets without any rule or call yet are suggested too. */
    public static KnownTargets build(List<RuleDefinition> rules, List<LogRepository.OperationStat> stats,
                                     List<com.brsvs.miragemanager.openapi.ApiIndex.Row> api) {
        Map<String, Operation> merged = new LinkedHashMap<>();
        for (RuleDefinition d : rules) {
            Rule r = d.rule();
            boolean bean = r.targetType() == Invocation.TargetType.BEAN;
            JsonNode signature = bean ? r.content("TARGET_SIGNATURE") : null;
            Operation op = new Operation(r.targetType(), r.targetName(), bean ? r.methodName() : r.httpMethod(),
                bean ? null : r.pathPattern(), signature, 1, 0, null, 0);
            merged.merge(key(op), op, KnownTargets::combine);
        }
        for (LogRepository.OperationStat s : stats) {
            Invocation.TargetType type;
            try { type = Invocation.TargetType.valueOf(s.targetType()); } catch (RuntimeException e) { continue; }
            String method, path = null;
            String operation = s.operation() == null ? "" : s.operation().trim();
            if (type == Invocation.TargetType.BEAN) method = operation;
            else {
                int space = operation.indexOf(' ');
                method = space < 0 ? operation : operation.substring(0, space);
                path = space < 0 ? null : operation.substring(space + 1).trim();
            }
            if (method != null && method.isBlank()) method = null;
            Operation op = new Operation(type, s.targetName(), method, path, null, 0, s.count(), s.lastSeen(), 0);
            merged.merge(key(op), op, KnownTargets::combine);
        }
        for (var row : api) {
            if (!row.op().supported() || row.entry().targetName().isBlank()) continue;
            Operation op = new Operation(row.entry().targetType(), row.entry().targetName(), row.op().method(), row.pattern(), null, 0, 0, null, 1);
            merged.merge(key(op), op, KnownTargets::combine);
        }
        // Logs carry no bean signature: fold such calls into a rule entry of the same method, which knows the signature.
        List<Operation> result = new ArrayList<>();
        Map<String, Integer> beanWithSignature = new HashMap<>();
        for (Operation op : merged.values())
            if (op.type() == Invocation.TargetType.BEAN && op.signature() != null) {
                beanWithSignature.putIfAbsent(op.target() + "|" + op.method(), result.size()); result.add(op);
            }
        for (Operation op : merged.values()) {
            if (op.type() == Invocation.TargetType.BEAN && op.signature() != null) continue;
            Integer sibling = op.type() == Invocation.TargetType.BEAN ? beanWithSignature.get(op.target() + "|" + op.method()) : null;
            if (sibling != null) result.set(sibling, combine(result.get(sibling), op));
            else result.add(op);
        }
        result.sort(Comparator.comparingLong((Operation o) -> -(o.callCount() + o.ruleCount() * 1_000L)).thenComparing(Operation::label));
        return new KnownTargets(result);
    }

    private static String key(Operation o) {
        return o.type() + "|" + o.target() + "|" + o.method() + "|" + o.path() + "|" + (o.signature() == null ? "" : o.signature().toString());
    }
    private static Operation combine(Operation a, Operation b) {
        Instant last = a.lastSeen() == null ? b.lastSeen() : b.lastSeen() == null ? a.lastSeen() : a.lastSeen().isAfter(b.lastSeen()) ? a.lastSeen() : b.lastSeen();
        return new Operation(a.type(), a.target(), a.method(), a.path(), a.signature() != null ? a.signature() : b.signature(),
            a.ruleCount() + b.ruleCount(), a.callCount() + b.callCount(), last, a.apiCount() + b.apiCount());
    }

    public List<Target> targets(Invocation.TargetType type) {
        Map<String, Target> byName = new LinkedHashMap<>();
        for (Operation o : operations) {
            if (type != null && o.type() != type) continue;
            byName.merge(o.type() + "|" + o.target(), new Target(o.type(), o.target(), o.ruleCount(), o.callCount(), o.apiCount()),
                (a, b) -> new Target(a.type(), a.name(), a.ruleCount() + b.ruleCount(), a.callCount() + b.callCount(), a.apiCount() + b.apiCount()));
        }
        List<Target> result = new ArrayList<>(byName.values());
        result.sort(Comparator.comparingLong((Target t) -> -(t.callCount() + t.ruleCount() * 1_000L)).thenComparing(Target::name));
        return result;
    }
    public List<Operation> operations(Invocation.TargetType type, String target) {
        return operations.stream().filter(o -> o.type() == type && (target == null || target.isBlank() || o.target().equals(target.trim()))).toList();
    }
    public boolean isEmpty() { return operations.isEmpty(); }
}
