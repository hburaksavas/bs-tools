package io.github.hburaksavas.batch.parallel;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;

@AutoConfiguration
public class PipelineAutoConfiguration {
    @Bean @Lazy
    JobPipeline jobPipeline(BatchFlow batch) { return new JobPipeline(batch); }
}
