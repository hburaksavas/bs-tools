package io.github.hburaksavas.batch.parallel;

import javax.sql.DataSource;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.context.annotation.Lazy;
import org.springframework.transaction.PlatformTransactionManager;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;

@AutoConfiguration
@EnableConfigurationProperties(ParallelProperties.class)
public class BatchCoreAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    SqlResources parallelSqlResources(ResourceLoader resources, ParallelProperties properties) {
        return new SqlResources(resources, properties);
    }

    @Bean
    @Lazy
    @ConditionalOnMissingBean
    BatchFlow batchFlow(JobRepository repository, PlatformTransactionManager transactions,
                        SqlResources resources, ObjectProvider<DataSource> sources,
                        ObjectProvider<BatchStepCustomizer> customizers,
                        ObjectProvider<BatchChunkCustomizer> chunks, ObjectProvider<BatchJobListener> listeners) {
        return new BatchFlow(repository, transactions, resources, sources, customizers.orderedStream().toList(),
                chunks.orderedStream().toList(), listeners.orderedStream().toList());
    }

}
