package com.example.jobscheduler;

/**
 * Defines how {@link DependencyJobScheduler} reacts when a job throws an exception.
 */
public enum FailureStrategy {
    /**
     * Marks all transitive dependents of the failed job as {@link JobStatus#SKIPPED},
     * while allowing unrelated branches to keep running.
     */
    SKIP_DEPENDENTS,

    /**
     * Stops dispatching any new jobs after the first failure and marks all remaining
     * unstarted jobs as {@link JobStatus#SKIPPED}.
     */
    FAIL_FAST
}
