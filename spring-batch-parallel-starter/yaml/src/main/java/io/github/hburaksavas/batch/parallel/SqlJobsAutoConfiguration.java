package io.github.hburaksavas.batch.parallel;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

@AutoConfiguration
@Import(SqlJobRegistrar.class)
public class SqlJobsAutoConfiguration {}
