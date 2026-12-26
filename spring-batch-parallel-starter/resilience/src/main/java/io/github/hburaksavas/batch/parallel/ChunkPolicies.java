package io.github.hburaksavas.batch.parallel;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "batch.resilience", ignoreUnknownFields = false)
public record ChunkPolicies(Map<String, Policy> steps) {
    public ChunkPolicies {
        steps = steps == null ? Map.of() : Map.copyOf(steps);
    }

    public record Policy(int retryLimit, Class<? extends Exception> retryOn,
                         int skipLimit, Class<? extends Exception> skipOn) {
        public Policy {
            check("retry", retryLimit, retryOn);
            check("skip", skipLimit, skipOn);
        }

        private static void check(String action, int limit, Class<?> type) {
            if (limit < 0 || (limit > 0) != (type != null)
                    || (type != null && !Exception.class.isAssignableFrom(type))) {
                throw new IllegalArgumentException(action + " requires a positive limit and an Exception class together");
            }
        }
    }
}
