package com.example.workfloworchestrator;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class WorkflowOrchestratorDemoTest {

    @Test
    void executesTaskRetryChoiceAndSucceedPath() {
        AtomicInteger attempts = new AtomicInteger(0);
        WorkflowOrchestratorDemo wf = new WorkflowOrchestratorDemo("charge")
                .addStep(new WorkflowOrchestratorDemo.TaskStep("charge", state -> {
                    if (attempts.incrementAndGet() < 2) {
                        throw new RuntimeException("transient timeout");
                    }
                    return Map.of("charged", true, "amount", 100);
                }, "checkAmount", 2))
                .addStep(new WorkflowOrchestratorDemo.ChoiceStep(
                        "checkAmount",
                        state -> (Integer) state.get("amount") >= 50,
                        "notify",
                        "reject"))
                .addStep(new WorkflowOrchestratorDemo.TaskStep("notify",
                        state -> Map.of("notified", true), "done", 0))
                .addStep(new WorkflowOrchestratorDemo.SucceedStep("done"))
                .addStep(new WorkflowOrchestratorDemo.FailStep("reject", "Amount too low"));

        WorkflowOrchestratorDemo.ExecutionResult result = wf.execute(Map.of("orderId", "O1"));
        assertEquals(WorkflowOrchestratorDemo.Status.SUCCEEDED, result.status());
        assertEquals(true, result.finalState().get("charged"));
        assertEquals(true, result.finalState().get("notified"));
        assertEquals(2, attempts.get());
        assertTrue(result.history().size() >= 4);
    }

    @Test
    void failsWhenRetriesAreExhausted() {
        WorkflowOrchestratorDemo wf = new WorkflowOrchestratorDemo("flaky")
                .addStep(new WorkflowOrchestratorDemo.TaskStep("flaky", state -> {
                    throw new IllegalStateException("permanent error");
                }, null, 1));

        WorkflowOrchestratorDemo.ExecutionResult result = wf.execute(Map.of());
        assertEquals(WorkflowOrchestratorDemo.Status.FAILED, result.status());
        assertEquals("permanent error", result.errorMessage());
    }
}
