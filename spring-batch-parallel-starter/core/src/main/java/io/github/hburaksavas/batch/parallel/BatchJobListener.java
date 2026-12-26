package io.github.hburaksavas.batch.parallel;

import org.springframework.batch.core.listener.JobExecutionListener;

/** Opt-in listener for every job built through BatchFlow. */
public interface BatchJobListener extends JobExecutionListener {}
