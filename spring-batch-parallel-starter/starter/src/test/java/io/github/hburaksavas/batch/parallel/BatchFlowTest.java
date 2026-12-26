package io.github.hburaksavas.batch.parallel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.step.Step;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.*;
import static io.github.hburaksavas.batch.parallel.ParallelIntegrationTest.*;

class BatchFlowTest {
    @Configuration(proxyBeanMethods = false)
    @EnablePartitionedSteps(job = "customerJob", steps = "deleteStep", contextKey = "branchCode",
            values = {"001", "003"})
    static class PipelineConfig {
        final List<String> calls = new ArrayList<>();

        @Bean @Order(2) BatchStepCustomizer second() {
            return (name, builder) -> calls.add("second:" + name);
        }

        @Bean @Order(1) BatchStepCustomizer first() {
            return (name, builder) -> calls.add("first:" + name);
        }

        @Bean Step deleteStep(BatchFlow batch) throws IOException {
            return batch.partitionSql("deleteStep", "classpath:delete-branch.sql", "branchCode");
        }

        @Bean Job customerJob(BatchFlow batch, Step deleteStep) {
            return batch.job("customerJob", deleteStep);
        }
    }

    @Test void bindsEachPartitionAndCustomizesWorkerOnceInOrder() throws Exception {
        try (var c = context(PipelineConfig.class, Map.of())) {
            assertThat(run(c, 1).getStatus()).isEqualTo(BatchStatus.COMPLETED);
            assertThat(c.getBean(JdbcTemplate.class).queryForList("select branch_code from branches", String.class))
                    .containsExactly("002");
            assertThat(c.getBean(PipelineConfig.class).calls).containsExactly("first:deleteStep", "second:deleteStep");
        }
    }

    @Test void rejectsMissingOrWrongSqlParameterBeforeExecution() {
        try (var c = context(PipelineConfig.class, Map.of())) {
            var batch = c.getBean(BatchFlow.class);
            for (String file : List.of("classpath:find-branches.sql", "classpath:delete-branch.sql")) {
                assertThatThrownBy(() -> batch.partitionSql("invalid", file, "wrongKey"))
                        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(":wrongKey");
            }
        }
    }
}
