package io.github.hburaksavas.batch.parallel;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@EnableConfigurationProperties(ChunkPolicies.class)
public class ResilienceAutoConfiguration {
    @Bean
    BatchChunkCustomizer chunkPoliciesCustomizer(ChunkPolicies policies) {
        return (name, builder) -> {
            var policy = policies.steps().get(name);
            if (policy == null || (policy.retryLimit() == 0 && policy.skipLimit() == 0)) return;
            builder.faultTolerant();
            if (policy.retryOn() != null) builder.retry(policy.retryOn()).retryLimit(policy.retryLimit());
            if (policy.skipOn() != null) {
                builder.skip(policy.skipOn()).skipLimit(policy.skipLimit());
            } else {
                builder.skipPolicy(new org.springframework.batch.core.step.skip.NeverSkipItemSkipPolicy());
            }
        };
    }
}
