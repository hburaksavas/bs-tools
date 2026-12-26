package io.github.hburaksavas.batch.parallel;

import java.util.List;
import org.springframework.batch.core.job.parameters.JobParameters;

@FunctionalInterface
public interface PartitionProvider {
    List<String> load(JobParameters parameters) throws Exception;
}
