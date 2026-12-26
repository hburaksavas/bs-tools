package io.github.hburaksavas.batch.parallel;

import org.springframework.batch.core.step.builder.ChunkOrientedStepBuilder;

@FunctionalInterface
public interface BatchChunkCustomizer {
    void customize(String name, ChunkOrientedStepBuilder<?, ?> builder);
}
