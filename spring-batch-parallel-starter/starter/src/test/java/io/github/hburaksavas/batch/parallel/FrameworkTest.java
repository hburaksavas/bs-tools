package io.github.hburaksavas.batch.parallel;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.infrastructure.item.support.ListItemReader;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.context.annotation.*;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import static io.github.hburaksavas.batch.parallel.ParallelIntegrationTest.*;
import static org.assertj.core.api.Assertions.*;

class FrameworkTest {
    @Configuration(proxyBeanMethods = false)
    @Import({PipelineAutoConfiguration.class, SqlJobsAutoConfiguration.class,
            NotificationAutoConfiguration.class, MonitoringAutoConfiguration.class})
    static class SqlConfig {
        final AtomicInteger loads = new AtomicInteger();
        final List<BatchFailure> failures = new ArrayList<>();

        @Bean PartitionProvider branchSource() {
            return parameters -> {
                loads.incrementAndGet();
                return List.of("001", "003", "003");
            };
        }

        @EventListener void failed(BatchFailure event) { failures.add(event); }
    }

    @Test void yamlRestartUsesSnapshotAndReportsOneFailure() throws Exception {
        try (var c = new AnnotationConfigApplicationContext()) {
            new YamlPropertySourceLoader().load("jobs", new ClassPathResource("framework.yml"))
                    .forEach(c.getEnvironment().getPropertySources()::addLast);
            c.register(Infrastructure.class, SqlConfig.class);
            c.refresh();
            var config = c.getBean(SqlConfig.class);
            var jdbc = c.getBean(JdbcTemplate.class);
            var failed = run(c, 31);
            assertThat(failed.getStatus()).isEqualTo(BatchStatus.FAILED);
            jdbc.execute("create table archive(branch_code varchar(10))");
            assertThat(run(c, 31).getStatus()).isEqualTo(BatchStatus.COMPLETED);
            assertThat(config.loads.get()).isOne();
            assertThat(config.failures).singleElement().satisfies(f -> {
                assertThat(f.job()).isEqualTo("customerJob");
                assertThat(f.executionId()).isEqualTo(failed.getId());
                assertThat(f.exceptionTypes()).isNotEmpty();
            });
            assertThat(jdbc.queryForList("select branch_code from archive", String.class))
                    .containsExactlyInAnyOrder("001", "003", "003");
            assertThat(jdbc.queryForList("select branch_code from branches", String.class)).containsExactly("002");
            var meters = c.getBean(SimpleMeterRegistry.class);
            for (String status : List.of("FAILED", "COMPLETED")) {
                assertThat(meters.get("batch.framework.job.duration").tags("job", "customerJob", "status", status)
                        .timer().count()).isOne();
            }
            var cleanup = c.getBean(JobOperator.class).start(c.getBean("cleanupJob", Job.class),
                    new JobParametersBuilder().toJobParameters());
            assertThat(cleanup.getStatus()).isEqualTo(BatchStatus.COMPLETED);
            assertThat(jdbc.queryForObject("select count(*) from archive", Integer.class)).isZero();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @Import({ResilienceAutoConfiguration.class, PipelineAutoConfiguration.class, MonitoringAutoConfiguration.class})
    static class ChunkConfig {
        final AtomicInteger attempts = new AtomicInteger();
        final List<String> written = new ArrayList<>();

        @Bean Job customerJob(JobPipeline jobs, Step load) {
            return jobs.job("customerJob").then(load).build();
        }

        @Bean Step load(BatchFlow batch) {
            return batch.<String, String>chunk("load", 1, new ListItemReader<>(List.of("retry", "skip", "ok")),
                    item -> {
                        if (item.equals("retry") && attempts.incrementAndGet() == 1) throw new IllegalStateException();
                        if (item.equals("skip")) throw new IllegalArgumentException();
                        return item;
                    }, items -> written.addAll(items.getItems()));
        }
    }

    @Test void retryAndSkipAreAppliedToSelectedChunk() throws Exception {
        try (var c = context(ChunkConfig.class, Map.of(
                "batch.resilience.steps.load.retry-limit", 2,
                "batch.resilience.steps.load.retry-on", "java.lang.IllegalStateException",
                "batch.resilience.steps.load.skip-limit", 1,
                "batch.resilience.steps.load.skip-on", "java.lang.IllegalArgumentException"))) {
            assertThat(run(c, 42).getStatus()).isEqualTo(BatchStatus.COMPLETED);
            var config = c.getBean(ChunkConfig.class);
            assertThat(config.written).containsExactly("retry", "ok");
            assertThat(config.attempts.get()).isEqualTo(2);
            assertThat(c.getBean(SimpleMeterRegistry.class).get("batch.framework.step.count")
                    .tags("step", "load", "kind", "skipped").counter().count()).isEqualTo(1);
            var chain = c.getBean(JobPipeline.class).job("invalid");
            assertThatThrownBy(chain::build).isInstanceOf(IllegalStateException.class);
            Step load = c.getBean(Step.class);
            assertThatThrownBy(() -> chain.then(load).then(load)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test void retryDoesNotSilentlySkipUnrelatedErrors() throws Exception {
        try (var c = context(ChunkConfig.class, Map.of(
                "batch.resilience.steps.load.retry-limit", 1,
                "batch.resilience.steps.load.retry-on", "java.lang.IllegalStateException"))) {
            assertThat(run(c, 43).getStatus()).isEqualTo(BatchStatus.FAILED);
            assertThat(c.getBean(ChunkConfig.class).written).containsExactly("retry");
        }
    }

    @Test void rejectsUnknownSqlConfigurationAndIncompletePolicies() {
        assertThatThrownBy(() -> context(SqlConfig.class, Map.of(
                "batch.sql-jobs[0].name", "badJob", "batch.sql-jobs[0].steps[0].name", "badStep",
                "batch.sql-jobs[0].steps[0].sql", "classpath:cleanup.sql",
                "batch.sql-jobs[0].partiton.context-key", "bad")))
                .hasStackTraceContaining("partiton");
        assertThatThrownBy(() -> context(ChunkConfig.class, Map.of("batch.resilience.steps.load.skip-limit", 1)))
                .hasStackTraceContaining("skip requires");
    }

    @Test void textAndHttpProvidersKeepLeadingZeros() throws Exception {
        var params = new JobParametersBuilder().toJobParameters();
        var keys = new ClassPathResource("keys.txt");
        assertThat(PartitionProviders.lines(keys).load(params)).containsExactly("001", "002");
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/keys", exchange -> {
            byte[] data = "001\n002".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, data.length);
            try (var body = exchange.getResponseBody()) { body.write(data); }
        });
        server.start();
        try {
            var uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/keys");
            var client = HttpClient.newHttpClient();
            assertThat(PartitionProviders.http(client, HttpRequest.newBuilder(uri).build()).load(params))
                    .containsExactly("001", "002");
            assertThatThrownBy(() -> PartitionProviders.http(client, HttpRequest.newBuilder(uri.resolve("/missing"))
                    .build()).load(params)).hasMessageContaining("404");
        } finally { server.stop(0); }
    }
}
