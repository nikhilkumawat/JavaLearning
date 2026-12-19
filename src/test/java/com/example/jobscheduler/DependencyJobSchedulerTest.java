package com.example.jobscheduler;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class DependencyJobSchedulerTest {

    @Test
    void validatesEmptyAndInvalidGraphs() throws Exception {
        DependencyJobScheduler empty = new DependencyJobScheduler(2);
        ExecutionReport emptyReport = empty.run();
        assertTrue(emptyReport.isAllSucceeded());
        assertTrue(emptyReport.getStatuses().isEmpty());
        assertTrue(empty.getExecutionLevels().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> new DependencyJobScheduler(0));
        assertThrows(NullPointerException.class, () -> new DependencyJobScheduler(2, null));
        assertThrows(IllegalArgumentException.class, () -> Job.of(" ", () -> {}));

        DependencyJobScheduler duplicate = new DependencyJobScheduler(2);
        duplicate.addJob(Job.of("A", () -> {}));
        assertThrows(IllegalArgumentException.class, () -> duplicate.addJob(Job.of("A", () -> {})));

        DependencyJobScheduler missingDep = new DependencyJobScheduler(2);
        missingDep.addJob(Job.of("B", () -> {}, "MISSING"));
        assertThrows(IllegalArgumentException.class, missingDep::validateAndGetTopologicalOrder);
    }

    @Test
    void detectsSelfCycleAndMultiNodeCycle() {
        DependencyJobScheduler selfCycle = new DependencyJobScheduler(2);
        selfCycle.addJob(Job.of("A", () -> {}, "A"));
        CycleDetectedException selfEx = assertThrows(CycleDetectedException.class, selfCycle::run);
        assertEquals(List.of("A", "A"), selfEx.getCycle());

        DependencyJobScheduler cycle = new DependencyJobScheduler(2);
        cycle.addJob(Job.of("A", () -> {}, "C"));
        cycle.addJob(Job.of("B", () -> {}, "A"));
        cycle.addJob(Job.of("C", () -> {}, "B"));
        CycleDetectedException ex = assertThrows(CycleDetectedException.class, cycle::run);
        assertTrue(ex.getCycle().size() >= 4);
        assertEquals(ex.getCycle().get(0), ex.getCycle().get(ex.getCycle().size() - 1));
    }

    @Test
    void executesLinearChainInDependencyOrder() throws Exception {
        List<String> order = new CopyOnWriteArrayList<>();
        DependencyJobScheduler scheduler = new DependencyJobScheduler(4);
        scheduler.addJob(Job.of("C", () -> order.add("C"), "B"));
        scheduler.addJob(Job.of("A", () -> order.add("A")));
        scheduler.addJob(Job.of("B", () -> order.add("B"), "A"));

        assertEquals(List.of("A", "B", "C"), scheduler.validateAndGetTopologicalOrder());
        assertEquals(List.of(List.of("A"), List.of("B"), List.of("C")), scheduler.getExecutionLevels());

        ExecutionReport report = scheduler.run();
        assertTrue(report.isAllSucceeded());
        assertEquals(List.of("A", "B", "C"), order);
        assertEquals(List.of("A", "B", "C"), report.getExecutionOrder());
    }

    @Test
    void runsDiamondDagMiddleLayerInParallel() throws Exception {
        List<String> order = new CopyOnWriteArrayList<>();
        CountDownLatch bothStarted = new CountDownLatch(2);
        AtomicBoolean overlapped = new AtomicBoolean(false);

        DependencyJobScheduler scheduler = new DependencyJobScheduler(2);
        scheduler.addJob(Job.of("A", () -> order.add("A")));
        scheduler.addJob(Job.of("B", () -> {
            bothStarted.countDown();
            try {
                overlapped.set(bothStarted.await(2, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            order.add("B");
        }, "A"));
        scheduler.addJob(Job.of("C", () -> {
            bothStarted.countDown();
            try {
                overlapped.set(bothStarted.await(2, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            order.add("C");
        }, "A"));
        scheduler.addJob(Job.of("D", () -> order.add("D"), "B", "C"));

        ExecutionReport report = scheduler.run();
        assertTrue(report.isAllSucceeded());
        assertTrue(overlapped.get(), "B and C should execute concurrently");
        assertEquals(2, report.getMaxObservedParallelism());
        assertEquals("A", order.get(0));
        assertEquals("D", order.get(3));
        List<List<String>> levels = scheduler.getExecutionLevels();
        assertEquals(3, levels.size());
        assertEquals(List.of("A"), levels.get(0));
        assertEquals(Set.of("B", "C"), Set.copyOf(levels.get(1)));
        assertEquals(List.of("D"), levels.get(2));
    }

    @Test
    void dispatchesDependentWithoutWaitingForUnrelatedSlowLevelZeroJob() throws Exception {
        CountDownLatch bStarted = new CountDownLatch(1);
        AtomicBoolean bStartedBeforeCSlowEnded = new AtomicBoolean(false);

        DependencyJobScheduler scheduler = new DependencyJobScheduler(2);
        scheduler.addJob(Job.of("A_fast", () -> sleepQuietly(20)));
        scheduler.addJob(Job.of("B_fast", bStarted::countDown, "A_fast"));
        scheduler.addJob(Job.of("C_slow", () -> {
            try {
                bStartedBeforeCSlowEnded.set(bStarted.await(1, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            sleepQuietly(30);
        }));

        ExecutionReport report = scheduler.run();
        assertTrue(report.isAllSucceeded());
        assertTrue(bStartedBeforeCSlowEnded.get(),
                "Event-driven scheduler must start B_fast without waiting for unrelated C_slow");
    }

    @Test
    void prioritizesCriticalPathWhenWorkersAreLimited() throws Exception {
        List<String> started = new CopyOnWriteArrayList<>();
        CountDownLatch gate = new CountDownLatch(1);

        DependencyJobScheduler scheduler = new DependencyJobScheduler(1);
        // Short job inserted first, long critical chain inserted second
        scheduler.addJob(new Job("short", () -> started.add("short"), Set.of(), 0, 10));
        scheduler.addJob(new Job("chain1", () -> {
            started.add("chain1");
            awaitQuietly(gate);
        }, Set.of(), 0, 100));
        scheduler.addJob(new Job("chain2", () -> started.add("chain2"), Set.of("chain1"), 0, 100));
        scheduler.addJob(new Job("chain3", () -> started.add("chain3"), Set.of("chain2"), 0, 100));

        gate.countDown();
        ExecutionReport report = scheduler.run();
        assertTrue(report.isAllSucceeded());
        assertEquals(List.of("chain1", "chain2", "chain3", "short"), started);
    }

    @Test
    void respectsMaxParallelismCap() throws Exception {
        AtomicInteger active = new AtomicInteger(0);
        AtomicInteger peak = new AtomicInteger(0);

        DependencyJobScheduler scheduler = new DependencyJobScheduler(3);
        for (int i = 0; i < 15; i++) {
            scheduler.addJob(Job.of("J" + i, () -> {
                int now = active.incrementAndGet();
                peak.accumulateAndGet(now, Math::max);
                sleepQuietly(20);
                active.decrementAndGet();
            }));
        }

        ExecutionReport report = scheduler.run();
        assertTrue(report.isAllSucceeded());
        assertEquals(3, peak.get());
        assertTrue(report.getMaxObservedParallelism() <= 3);
    }

    @Test
    void skipDependentsAllowsUnrelatedBranchesToSucceed() throws Exception {
        DependencyJobScheduler scheduler = new DependencyJobScheduler(2, FailureStrategy.SKIP_DEPENDENTS);
        scheduler.addJob(Job.of("A", () -> {}));
        scheduler.addJob(Job.of("B_fail", () -> {
            throw new IllegalStateException("boom");
        }, "A"));
        scheduler.addJob(Job.of("C_ok", () -> {}, "A"));
        scheduler.addJob(Job.of("D_skip", () -> {}, "B_fail"));
        scheduler.addJob(Job.of("E_skip", () -> {}, "D_skip"));

        ExecutionReport report = scheduler.run();
        assertFalse(report.isAllSucceeded());
        assertEquals(JobStatus.SUCCEEDED, report.getStatus("A"));
        assertEquals(JobStatus.FAILED, report.getStatus("B_fail"));
        assertInstanceOf(IllegalStateException.class, report.getError("B_fail"));
        assertEquals(JobStatus.SUCCEEDED, report.getStatus("C_ok"));
        assertEquals(JobStatus.SKIPPED, report.getStatus("D_skip"));
        assertEquals(JobStatus.SKIPPED, report.getStatus("E_skip"));
    }

    @Test
    void failFastSkipsRemainingUnstartedJobs() throws Exception {
        DependencyJobScheduler scheduler = new DependencyJobScheduler(1, FailureStrategy.FAIL_FAST);
        // Give first_fail the largest critical-path weight so it executes first on the single worker.
        scheduler.addJob(new Job("first_fail", () -> {
            throw new RuntimeException("stop now");
        }, Set.of(), 10, 100));
        scheduler.addJob(new Job("second_never", () -> {}, Set.of(), 0, 10));
        scheduler.addJob(new Job("third_never", () -> {}, Set.of("second_never"), 0, 10));

        ExecutionReport report = scheduler.run();
        assertFalse(report.isAllSucceeded());
        assertEquals(JobStatus.FAILED, report.getStatus("first_fail"));
        assertEquals(JobStatus.SKIPPED, report.getStatus("second_never"));
        assertEquals(JobStatus.SKIPPED, report.getStatus("third_never"));
    }

    @Test
    void schedulerCanBeRunMoreThanOnce() throws Exception {
        AtomicInteger runs = new AtomicInteger(0);
        DependencyJobScheduler scheduler = new DependencyJobScheduler(2);
        scheduler.addJob(Job.of("A", runs::incrementAndGet));
        scheduler.addJob(Job.of("B", runs::incrementAndGet, "A"));

        assertTrue(scheduler.run().isAllSucceeded());
        assertTrue(scheduler.run().isAllSucceeded());
        assertEquals(4, runs.get());
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
