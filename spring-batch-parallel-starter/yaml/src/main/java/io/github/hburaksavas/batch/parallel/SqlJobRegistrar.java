package io.github.hburaksavas.batch.parallel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.step.Step;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.handler.NoUnboundElementsBindHandler;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.util.Assert;

public final class SqlJobRegistrar implements ImportBeanDefinitionRegistrar, EnvironmentAware, BeanFactoryAware {
    private BeanFactory beans;
    private Environment environment;

    public record SqlStep(String name, String sql) {}
    public record Partition(String contextKey, @DefaultValue("") String valuesResource,
                            List<String> values, @DefaultValue("") String provider,
                            @DefaultValue("4") int concurrency) {}
    public record SqlJob(String name, List<SqlStep> steps, Partition partition) {}

    @Override public void setBeanFactory(BeanFactory beans) { this.beans = beans; }
    @Override public void setEnvironment(Environment environment) { this.environment = environment; }

    @Override public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
        var jobs = Binder.get(environment).bind("batch.sql-jobs", Bindable.listOf(SqlJob.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT)).orElse(List.of());
        for (SqlJob job : jobs) {
            Assert.hasText(job.name(), "Missing SQL job name");
            Assert.notEmpty(job.steps(), "Missing steps for " + job.name());
            Partition p = job.partition();
            if (p != null) {
                Assert.hasText(p.contextKey(), "Missing partition context-key for " + job.name());
                var spec = new PartitionSpec(job.name(), job.steps().stream().map(SqlStep::name).toList(),
                        p.contextKey(), p.valuesResource(), p.values() == null ? List.of() : p.values(),
                        p.provider(), p.concurrency());
                PartitionedStepsRegistrar.register(registry, "yaml:" + job.name(), spec);
            }
            for (SqlStep step : job.steps()) {
                Assert.hasText(step.sql(), "Missing SQL resource for " + step.name());
                register(registry, step.name(), new RootBeanDefinition(Step.class, () -> {
                    var batch = beans.getBean(BatchFlow.class);
                    try {
                        return p == null ? batch.sql(step.name(), step.sql())
                                : batch.partitionSql(step.name(), step.sql(), p.contextKey());
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }));
            }
            register(registry, job.name(), new RootBeanDefinition(Job.class, () -> {
                var chain = beans.getBean(JobPipeline.class).job(job.name());
                job.steps().forEach(step -> chain.then(beans.getBean(step.name(), Step.class)));
                return chain.build();
            }));
        }
    }

    private void register(BeanDefinitionRegistry registry, String name, RootBeanDefinition definition) {
        Assert.hasText(name, "Missing SQL bean name");
        Assert.isTrue(!registry.isBeanNameInUse(name), "Duplicate SQL bean name: " + name);
        registry.registerBeanDefinition(name, definition);
    }
}
