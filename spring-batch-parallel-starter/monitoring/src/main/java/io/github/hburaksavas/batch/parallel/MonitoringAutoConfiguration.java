package io.github.hburaksavas.batch.parallel;

import java.time.Duration;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.listener.StepExecutionListener;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.core.ExitStatus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnProperty(name = "batch.monitoring.enabled", matchIfMissing = true)
public class MonitoringAutoConfiguration {
    @Bean
    BatchJobListener jobMetrics(ObjectProvider<MeterRegistry> meters) {
        return new BatchJobListener() {
            @Override public void afterJob(JobExecution job) {
                var registry = meters.getIfUnique();
                if (registry == null || job.getStartTime() == null || job.getEndTime() == null) return;
                registry.timer("batch.framework.job.duration", "job", job.getJobInstance().getJobName(),
                        "status", job.getStatus().name()).record(Duration.between(job.getStartTime(), job.getEndTime()));
            }
        };
    }

    @Bean
    BatchStepCustomizer stepMetrics(ObjectProvider<MeterRegistry> meters) {
        return (name, builder) -> builder.listener(new StepExecutionListener() {
            @Override public ExitStatus afterStep(StepExecution step) {
                String job = step.getJobExecution().getJobInstance().getJobName();
                LoggerFactory.getLogger(MonitoringAutoConfiguration.class).info(
                        "job={} step={} status={} read={} written={} skipped={} rollbacks={}",
                        job, name, step.getStatus(), step.getReadCount(), step.getWriteCount(),
                        step.getSkipCount(), step.getRollbackCount());
                var registry = meters.getIfUnique();
                if (registry != null) {
                    count(registry, job, "read", step.getReadCount());
                    count(registry, job, "written", step.getWriteCount());
                    count(registry, job, "skipped", step.getSkipCount());
                    count(registry, job, "rollback", step.getRollbackCount());
                }
                return null;
            }

            private void count(MeterRegistry registry, String job, String kind, long value) {
                registry.counter("batch.framework.step.count", "job", job, "step", name, "kind", kind)
                        .increment(value);
            }
        });
    }
}
