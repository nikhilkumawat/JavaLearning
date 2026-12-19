package com.example.jobscheduler;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable definition of a runnable unit of work with optional upstream dependencies,
 * priority, and estimated duration (used for critical-path scheduling).
 */
public final class Job {

    private final String id;
    private final Runnable task;
    private final Set<String> dependencies;
    private final int priority;
    private final long estimatedDurationMs;

    public Job(String id, Runnable task, Set<String> dependencies) {
        this(id, task, dependencies, 0, 1L);
    }

    public Job(String id, Runnable task, Set<String> dependencies, int priority, long estimatedDurationMs) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Job id must not be null or blank");
        }
        Objects.requireNonNull(task, "task must not be null");
        Objects.requireNonNull(dependencies, "dependencies must not be null");
        if (estimatedDurationMs < 0) {
            throw new IllegalArgumentException(
                    "estimatedDurationMs must not be negative, got: " + estimatedDurationMs);
        }

        Set<String> copy = new LinkedHashSet<>();
        for (String dep : dependencies) {
            if (dep == null || dep.isBlank()) {
                throw new IllegalArgumentException("Dependency id must not be null or blank in job: " + id);
            }
            copy.add(dep);
        }

        this.id = id;
        this.task = task;
        this.dependencies = Collections.unmodifiableSet(copy);
        this.priority = priority;
        this.estimatedDurationMs = estimatedDurationMs;
    }

    public static Job of(String id, Runnable task) {
        return new Job(id, task, Set.of());
    }

    public static Job of(String id, Runnable task, String... dependencies) {
        Set<String> deps = new LinkedHashSet<>();
        Collections.addAll(deps, dependencies);
        return new Job(id, task, deps);
    }

    public String getId() {
        return id;
    }

    public Runnable getTask() {
        return task;
    }

    public Set<String> getDependencies() {
        return dependencies;
    }

    public int getPriority() {
        return priority;
    }

    public long getEstimatedDurationMs() {
        return estimatedDurationMs;
    }

    @Override
    public String toString() {
        return "Job{id='" + id + "', deps=" + dependencies
                + ", priority=" + priority
                + ", estimatedDurationMs=" + estimatedDurationMs + "}";
    }
}
