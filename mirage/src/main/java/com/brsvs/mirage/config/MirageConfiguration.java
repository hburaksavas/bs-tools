package com.brsvs.mirage.config;

import com.brsvs.mirage.core.*;
import com.brsvs.mirage.matching.Conditions;
import com.brsvs.mirage.oracle.*;
import com.brsvs.mirage.response.JsonResponseGenerator;
import com.brsvs.mirage.response.ValueGenerator;
import com.brsvs.mirage.management.RuleManagementService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import javax.sql.DataSource;
import java.time.Clock;

/** Explicit opt-in: no auto-configuration, schema mutation, endpoint registration or component scan. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MirageProperties.class)
public class MirageConfiguration {
    @Bean public Conditions mirageConditions(ObjectMapper mapper) { return new Conditions(mapper); }
    @Bean public JsonResponseGenerator mirageGenerator(Conditions conditions, java.util.Map<String, ValueGenerator> extensions) {
        return new JsonResponseGenerator(conditions, Clock.systemUTC(), extensions);
    }
    @Bean public OracleRuleRepository mirageRepository(DataSource dataSource, ObjectMapper mapper) { return new OracleRuleRepository(new JdbcTemplate(dataSource), mapper); }
    @Bean public RuleValidator mirageRuleValidator(Conditions conditions, JsonResponseGenerator generator) { return new RuleValidator(conditions, generator); }
    @Bean public RuleManagementService mirageRuleManagement(DataSource dataSource, OracleRuleRepository repository,
                                                          RuleValidator validator, JsonResponseGenerator generator) {
        return new RuleManagementService(new JdbcTemplate(dataSource), new DataSourceTransactionManager(dataSource), repository, validator, generator);
    }
    @Bean(destroyMethod = "close") public RuleCache mirageCache(RuleRepository repository, Conditions conditions,
                                                               JsonResponseGenerator generator, MirageProperties properties) {
        RuleCache cache = new RuleCache(repository, conditions, generator);
        try { cache.start(properties.getRefreshIntervalMs()); return cache; }
        catch (RuntimeException e) { cache.close(); throw e; }
    }
    @Bean public InvocationJournal mirageJournal(DataSource dataSource, MirageProperties properties) {
        if (!properties.isJournalEnabled()) return InvocationJournal.noop();
        return new OracleInvocationJournal(new JdbcTemplate(dataSource), new DataSourceTransactionManager(dataSource),
            properties.getInstanceId(), properties.getJournalCapacity());
    }
    @Bean public MockEngine mirageEngine(RuleCache cache, Conditions conditions, JsonResponseGenerator generator, InvocationJournal journal) {
        return new MockEngine(cache, conditions, generator, journal);
    }
}
