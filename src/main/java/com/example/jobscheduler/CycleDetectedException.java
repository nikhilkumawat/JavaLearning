package com.example.jobscheduler;

import java.util.Collections;
import java.util.List;

/**
 * Thrown when the registered job graph contains a dependency cycle.
 */
public class CycleDetectedException extends RuntimeException {

    private final List<String> cycle;

    public CycleDetectedException(List<String> cycle) {
        super("Dependency cycle detected: " + String.join(" -> ", cycle));
        this.cycle = Collections.unmodifiableList(List.copyOf(cycle));
    }

    public List<String> getCycle() {
        return cycle;
    }
}
