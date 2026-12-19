package com.example.jobscheduler;

/**
 * Lifecycle status of a {@link Job} during a scheduler run.
 */
public enum JobStatus {
    PENDING,
    READY,
    RUNNING,
    SUCCEEDED,
    FAILED,
    SKIPPED
}
