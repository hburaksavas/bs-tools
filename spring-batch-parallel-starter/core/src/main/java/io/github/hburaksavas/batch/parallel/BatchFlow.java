package io.github.hburaksavas.batch.parallel;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.ItemReader;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterUtils;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.Assert;

/** Stateless factory for sequential jobs and transaction-managed Spring Batch steps. */
public final class BatchFlow {
    private final JobRepository repository;
    private final PlatformTransactionManager transactions;
    private final SqlResources resources;
    private final ObjectProvider<DataSource> sources;
    private final List<BatchStepCustomizer> customizers;

    private final List<BatchChunkCustomizer> chunks;
    private final List<BatchJobListener> listeners;

    public BatchFlow(JobRepository repository, PlatformTransactionManager transactions,
                     SqlResources resources, ObjectProvider<DataSource> sources,
                     List<BatchStepCustomizer> customizers) {
        this(repository, transactions, resources, sources, customizers, List.of(), List.of());
    }

    public BatchFlow(JobRepository repository, PlatformTransactionManager transactions,
                     SqlResources resources, ObjectProvider<DataSource> sources,
                     List<BatchStepCustomizer> customizers, List<BatchChunkCustomizer> chunks,
                     List<BatchJobListener> listeners) {
        this.chunks = List.copyOf(chunks);
        this.listeners = List.copyOf(listeners);
        this.repository = repository;
        this.transactions = transactions;
        this.resources = resources;
        this.sources = sources;
        this.customizers = List.copyOf(customizers);
    }

    public Job job(String name, Step first, Step... remaining) {
        var builder = new JobBuilder(name, repository);
        listeners.forEach(builder::listener);
        var job = builder.start(first);
        for (Step next : remaining) job.next(next);
        return job.build();
    }

    private StepBuilder step(String name) {
        var builder = new StepBuilder(name, repository);
        customizers.forEach(plugin -> plugin.customize(name, builder));
        return builder;
    }

    public Step tasklet(String name, Tasklet tasklet) {
        return step(name).tasklet(tasklet, transactions).build();
    }

    public <I, O> Step chunk(String name, int size, ItemReader<I> reader,
                             ItemProcessor<I, O> processor, ItemWriter<O> writer) {
        Assert.isTrue(size > 0, "Chunk size must be positive");
        var builder = step(name).<I, O>chunk(size).transactionManager(transactions)
                .reader(reader).processor(processor).writer(writer);
        chunks.forEach(plugin -> plugin.customize(name, builder));
        return builder.build();
    }

    /** Execute one parameter-free DML statement. */
    public Step sql(String name, String resource) throws IOException {
        String sql = resources.read(resource);
        var jdbc = new NamedParameterJdbcTemplate(sources.getObject());
        return tasklet(name, (contribution, chunk) -> {
            jdbc.update(sql, Map.of());
            return RepeatStatus.FINISHED;
        });
    }

    /** Bind the current partition value to the SQL parameter of the same name. */
    public Step partitionSql(String name, String resource, String contextKey) throws IOException {
        Assert.hasText(contextKey, "Partition context key is required");
        String sql = resources.read(resource);
        var parsed = NamedParameterUtils.parseSqlStatement(sql);
        var parameters = NamedParameterUtils.buildSqlParameterList(parsed, new MapSqlParameterSource());
        if (parameters.isEmpty() || parameters.stream().anyMatch(p -> !contextKey.equals(p.getName()))) {
            throw new IllegalArgumentException(resource + " must use only the named parameter :" + contextKey);
        }
        var jdbc = new NamedParameterJdbcTemplate(sources.getObject());
        return tasklet(name, (contribution, chunk) -> {
            var context = contribution.getStepExecution().getExecutionContext();
            if (!context.containsKey(contextKey)) {
                throw new IllegalStateException("Missing partition key " + contextKey + " for step " + name);
            }
            jdbc.update(sql, Map.of(contextKey, context.getString(contextKey)));
            return RepeatStatus.FINISHED;
        });
    }
}
