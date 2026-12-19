package com.example.jobscheduler;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable summary produced by {@link DependencyJobScheduler#run()}.
 */
public final class ExecutionReport {

    private final Map<String, JobStatus> statuses;
    private final Map<String, Throwable> errors;
    private final List<String> executionOrder;
    private final Map<String, Long> startTimesNanos;
    private final Map<String, Long> endTimesNanos;
    private final long totalDurationNanos;
    private final int maxObservedParallelism;

    ExecutionReport(
            Map<String, JobStatus> statuses,
            Map<String, Throwable> errors,
            List<String> executionOrder,
            Map<String, Long> startTimesNanos,
            Map<String, Long> endTimesNanos,
            long totalDurationNanos,
            int maxObservedParallelism) {
        this.statuses = Collections.unmodifiableMap(new LinkedHashMap<>(statuses));
        this.errors = Collections.unmodifiableMap(new LinkedHashMap<>(errors));
        this.executionOrder = List.copyOf(executionOrder);
        this.startTimesNanos = Collections.unmodifiableMap(new LinkedHashMap<>(startTimesNanos));
        this.endTimesNanos = Collections.unmodifiableMap(new LinkedHashMap<>(endTimesNanos));
        this.totalDurationNanos = totalDurationNanos;
        this.maxObservedParallelism = maxObservedParallelism;
    }

    public Map<String, JobStatus> getStatuses() {
        return statuses;
    }

    public JobStatus getStatus(String jobId) {
        return statuses.get(jobId);
    }

    public Map<String, Throwable> getErrors() {
        return errors;
    }

    public Throwable getError(String jobId) {
        return errors.get(jobId);
    }

    public List<String> getExecutionOrder() {
        return executionOrder;
    }

    public Map<String, Long> getStartTimesNanos() {
        return startTimesNanos;
    }

    public Map<String, Long> getEndTimesNanos() {
        return endTimesNanos;
    }

    public long getTotalDurationNanos() {
        return totalDurationNanos;
    }

    public int getMaxObservedParallelism() {
        return maxObservedParallelism;
    }

    public boolean isAllSucceeded() {
        return statuses.values().stream().allMatch(status -> status == JobStatus.SUCCEEDED);
    }
}
