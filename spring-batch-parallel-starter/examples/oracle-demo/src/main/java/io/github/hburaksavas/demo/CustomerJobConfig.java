package io.github.hburaksavas.demo;

import io.github.hburaksavas.batch.parallel.*;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.step.Step;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods = false)
@Profile("!chunk & !yaml")
@EnablePartitionedSteps(job = "customerJob", steps = {"prepareStep", "processStep"},
        contextKey = "branchCode", valuesResource = "find-branches.sql", concurrency = 3)
public class CustomerJobConfig {
    @Bean Job customerJob(BatchFlow batch, @Qualifier("prepareStep") Step prepare,
                          @Qualifier("processStep") Step process) {
        return batch.job("customerJob", prepare, process);
    }
    @Bean Step prepareStep(BatchFlow batch) throws IOException {
        return batch.partitionSql("prepareStep", "prepare.sql", "branchCode");
    }

    @Bean Step processStep(BatchFlow batch) throws IOException {
        return batch.partitionSql("processStep", "process.sql", "branchCode");
    }
}
