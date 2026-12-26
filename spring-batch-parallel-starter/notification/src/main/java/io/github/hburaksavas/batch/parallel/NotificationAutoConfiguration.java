package io.github.hburaksavas.batch.parallel;

import org.slf4j.LoggerFactory;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnProperty(name = "batch.notification.enabled", matchIfMissing = true)
public class NotificationAutoConfiguration {
    @Bean
    BatchJobListener failurePublisher(ApplicationEventPublisher publisher) {
        return new BatchJobListener() {
            @Override public void afterJob(JobExecution job) {
                if (job.getStatus() != BatchStatus.FAILED) return;
                var event = new BatchFailure(job.getJobInstance().getJobName(), job.getId(),
                        job.getAllFailureExceptions().stream().map(e -> e.getClass().getName()).distinct().toList());
                var log = LoggerFactory.getLogger(NotificationAutoConfiguration.class);
                log.warn("Batch job failed: {}", event);
                try {
                    publisher.publishEvent(event);
                } catch (RuntimeException e) {
                    log.error("Notification failed for execution {}", job.getId(), e);
                }
            }
        };
    }
}
