package io.github.hburaksavas.batch.parallel;

import java.util.List;

/** No parameter values, raw exceptions or stack traces are included. */
public record BatchFailure(String job, long executionId, List<String> exceptionTypes) {
    public BatchFailure { exceptionTypes = List.copyOf(exceptionTypes); }
}
