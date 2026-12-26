package io.github.hburaksavas.batch.parallel;

import java.util.ArrayList;
import java.util.List;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.step.Step;
import org.springframework.util.Assert;

/** A new independent chain is created for each sequential job. */
public record JobPipeline(BatchFlow batch) {
    public Chain job(String name) {
        Assert.hasText(name, "Job name is required");
        return new Chain(name);
    }

    public final class Chain {
        private final String name;
        private final List<Step> steps = new ArrayList<>();

        private Chain(String name) { this.name = name; }

        public Chain then(Step step) {
            Assert.notNull(step, "Step is required");
            Assert.isTrue(steps.stream().noneMatch(s -> s.getName().equals(step.getName())),
                    "Duplicate step in " + name + ": " + step.getName());
            steps.add(step);
            return this;
        }

        public Job build() {
            Assert.state(!steps.isEmpty(), "Empty job: " + name);
            return batch.job(name, steps.get(0), steps.stream().skip(1).toArray(Step[]::new));
        }
    }
}
