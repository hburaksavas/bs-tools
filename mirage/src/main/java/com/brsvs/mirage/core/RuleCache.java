package com.brsvs.mirage.core;

import com.brsvs.mirage.matching.Conditions;
import com.brsvs.mirage.oracle.RuleRepository;
import com.brsvs.mirage.response.JsonResponseGenerator;
import org.slf4j.LoggerFactory;
import java.util.*;
import java.util.concurrent.*;

public final class RuleCache implements AutoCloseable {
    private final RuleRepository repository;
    private final Conditions conditions;
    private final JsonResponseGenerator generator;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "mirage-rule-refresh"); t.setDaemon(true); return t;
    });
    private volatile List<Rule> rules = List.of();
    private volatile String lastRefreshError;
    public RuleCache(RuleRepository repository, Conditions conditions, JsonResponseGenerator generator) {
        this.repository = repository; this.conditions = conditions; this.generator = generator;
    }
    public void start(long intervalMs) {
        if (intervalMs < 100) throw new IllegalArgumentException("Refresh interval must be >= 100ms");
        refresh(); // Startup fails if no valid initial snapshot can be loaded.
        scheduler.scheduleWithFixedDelay(() -> {
            try { refresh(); }
            catch (Exception e) { lastRefreshError = e.toString(); LoggerFactory.getLogger(RuleCache.class).error("Mirage refresh failed; retaining previous snapshot", e); }
        }, intervalMs, intervalMs, TimeUnit.MILLISECONDS);
    }
    public synchronized void refresh() {
        List<Rule> loaded = repository.load();
        RuleValidator validator = new RuleValidator(conditions, generator);
        loaded.forEach(validator::validate);
        rules = loaded.stream().sorted(Comparator.comparingInt(Rule::priority).thenComparingLong(Rule::id)).toList();
        lastRefreshError = null;
    }
    public List<Rule> snapshot() { return rules; }
    public String lastRefreshError() { return lastRefreshError; }
    @Override public void close() { scheduler.shutdownNow(); }
}
