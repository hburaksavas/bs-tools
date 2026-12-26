package io.github.hburaksavas.demo;

import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = DemoApplication.class, properties = {
        "spring.batch.job.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:tasklet;MODE=Oracle;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("h2")
class SqlCustomerJobTest {
    @Test void completesBothSqlStepsForAllBranches(@Autowired JobOperator operator,
                                                    @Autowired Job customerJob,
                                                    @Autowired JdbcTemplate jdbc) throws Exception {
        var execution = operator.start(customerJob, new JobParametersBuilder().addLong("run", 1L).toJobParameters());
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(execution.getStepExecutions()).filteredOn(step -> step.getStepName().contains(":")).hasSize(6);
        assertThat(jdbc.queryForList("SELECT STATUS FROM DEMO_BATCH_ITEM", String.class))
                .containsExactly("DONE", "DONE", "DONE", "DONE");
    }
}
