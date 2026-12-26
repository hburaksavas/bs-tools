package io.github.hburaksavas.batch.parallel;

import org.springframework.batch.core.step.builder.StepBuilder;

/** Applied in Spring order when BatchFlow creates a worker or ordinary step. */
@FunctionalInterface
public interface BatchStepCustomizer {
    void customize(String name, StepBuilder builder);
}
