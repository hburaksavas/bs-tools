package com.brsvs.mirage.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.LinkedHashSet;
import java.util.Set;

@ConfigurationProperties("mirage")
public class MirageProperties {
    private long refreshIntervalMs = 10000;
    private boolean journalEnabled = true;
    private int journalCapacity = 1000;
    private String instanceId = java.util.UUID.randomUUID().toString();
    private Set<String> beanNames = new LinkedHashSet<>();
    public long getRefreshIntervalMs() { return refreshIntervalMs; }
    public void setRefreshIntervalMs(long value) { refreshIntervalMs = value; }
    public boolean isJournalEnabled() { return journalEnabled; }
    public void setJournalEnabled(boolean value) { journalEnabled = value; }
    public int getJournalCapacity() { return journalCapacity; }
    public void setJournalCapacity(int value) { journalCapacity = value; }
    public String getInstanceId() { return instanceId; }
    public void setInstanceId(String value) { instanceId = value; }
    public Set<String> getBeanNames() { return beanNames; }
    public void setBeanNames(Set<String> value) { beanNames = value; }
}
