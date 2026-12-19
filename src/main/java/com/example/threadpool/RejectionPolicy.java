package com.example.threadpool;

/**
 * Policy applied when a task is submitted to {@link CustomThreadPool}
 * and its bounded task queue is full.
 */
public enum RejectionPolicy {
    /**
     * Blocks the submitting thread until queue space becomes available
     * or the pool is shut down.
     */
    BLOCK,

    /**
     * Immediately throws {@link java.util.concurrent.RejectedExecutionException}.
     */
    ABORT,

    /**
     * Runs the task directly on the calling thread.
     */
    CALLER_RUNS,

    /**
     * Silently discards the submitted task.
     */
    DISCARD
}
