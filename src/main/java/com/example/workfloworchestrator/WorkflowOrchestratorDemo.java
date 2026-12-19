package com.example.workfloworchestrator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Lightweight state-machine executor modeled after AWS Step Functions.
 * Supports {@code TASK} (with retries), {@code CHOICE}, {@code SUCCEED}, and {@code FAIL} states,
 * recording an immutable execution history log for durability and auditing.
 */
public class WorkflowOrchestratorDemo {

    public enum Status {
        SUCCEEDED,
        FAILED
    }

    public sealed interface Step permits TaskStep, ChoiceStep, SucceedStep, FailStep {
        String name();
    }

    public record TaskStep(
            String name,
            Function<Map<String, Object>, Map<String, Object>> action,
            String next,
            int maxRetries) implements Step {
    }

    public record ChoiceStep(
            String name,
            Predicate<Map<String, Object>> condition,
            String whenTrueNext,
            String whenFalseNext) implements Step {
    }

    public record SucceedStep(String name) implements Step {
    }

    public record FailStep(String name, String reason) implements Step {
    }

    public record HistoryEvent(String stepName, String eventType, String detail) {
    }

    public record ExecutionResult(
            Status status,
            Map<String, Object> finalState,
            List<HistoryEvent> history,
            String errorMessage) {
    }

    private final Map<String, Step> steps = new LinkedHashMap<>();
    private final String startAt;

    public WorkflowOrchestratorDemo(String startAt) {
        if (startAt == null || startAt.isBlank()) {
            throw new IllegalArgumentException("startAt must not be null or blank");
        }
        this.startAt = startAt;
    }

    public WorkflowOrchestratorDemo addStep(Step step) {
        Objects.requireNonNull(step, "step must not be null");
        if (steps.containsKey(step.name())) {
            throw new IllegalArgumentException("Duplicate step: " + step.name());
        }
        steps.put(step.name(), step);
        return this;
    }

    public ExecutionResult execute(Map<String, Object> initialInput) {
        Objects.requireNonNull(initialInput, "initialInput must not be null");
        Map<String, Object> state = new LinkedHashMap<>(initialInput);
        List<HistoryEvent> history = new ArrayList<>();
        String currentName = startAt;
        int guard = 0;
        final int maxTransitions = 1000;

        while (currentName != null) {
            if (++guard > maxTransitions) {
                history.add(new HistoryEvent(currentName, "WORKFLOW_FAILED", "Exceeded max transitions"));
                return new ExecutionResult(Status.FAILED, Collections.unmodifiableMap(state),
                        List.copyOf(history), "Exceeded max transitions");
            }
            Step step = steps.get(currentName);
            if (step == null) {
                String msg = "Unknown step: " + currentName;
                history.add(new HistoryEvent(currentName, "WORKFLOW_FAILED", msg));
                return new ExecutionResult(Status.FAILED, Collections.unmodifiableMap(state),
                        List.copyOf(history), msg);
            }

            if (step instanceof SucceedStep) {
                history.add(new HistoryEvent(step.name(), "SUCCEED", "Workflow completed"));
                return new ExecutionResult(Status.SUCCEEDED, Collections.unmodifiableMap(state),
                        List.copyOf(history), null);
            } else if (step instanceof FailStep fail) {
                history.add(new HistoryEvent(step.name(), "FAIL", fail.reason()));
                return new ExecutionResult(Status.FAILED, Collections.unmodifiableMap(state),
                        List.copyOf(history), fail.reason());
            } else if (step instanceof ChoiceStep choice) {
                boolean branch = choice.condition().test(state);
                currentName = branch ? choice.whenTrueNext() : choice.whenFalseNext();
                history.add(new HistoryEvent(choice.name(), "CHOICE", "branch=" + branch + " -> " + currentName));
            } else if (step instanceof TaskStep task) {
                boolean ok = false;
                Throwable lastError = null;
                for (int attempt = 1; attempt <= task.maxRetries() + 1; attempt++) {
                    try {
                        Map<String, Object> output = task.action().apply(state);
                        if (output != null) {
                            state.putAll(output);
                        }
                        history.add(new HistoryEvent(task.name(), "TASK_SUCCEEDED", "attempt=" + attempt));
                        ok = true;
                        break;
                    } catch (Throwable t) {
                        lastError = t;
                        history.add(new HistoryEvent(task.name(), "TASK_RETRY_OR_FAIL",
                                "attempt=" + attempt + ", err=" + t.getMessage()));
                    }
                }
                if (!ok) {
                    String msg = lastError == null ? "Task failed" : lastError.getMessage();
                    return new ExecutionResult(Status.FAILED, Collections.unmodifiableMap(state),
                            List.copyOf(history), msg);
                }
                currentName = task.next();
            }
        }

        history.add(new HistoryEvent("END", "SUCCEED", "Reached null next"));
        return new ExecutionResult(Status.SUCCEEDED, Collections.unmodifiableMap(state),
                List.copyOf(history), null);
    }
}
