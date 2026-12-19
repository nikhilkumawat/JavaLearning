package com.example.jobscheduler;

import com.example.threadpool.CustomThreadPool;
import com.example.threadpool.RejectionPolicy;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Event-driven, dependency-aware DAG job scheduler that maximizes parallel execution.
 *
 * <p>Key design choices:
 * <ul>
 *   <li>Runs directly on {@link CustomThreadPool} (no standard {@code java.util.concurrent} executors).</li>
 *   <li>Dispatches jobs immediately when their remaining dependency count hits {@code 0}
 *       (no level-by-level barrier), so fast branches never wait for slow unrelated branches.</li>
 *   <li>Prioritizes ready jobs by critical-path length (longest remaining dependency chain),
 *       then explicit priority, then insertion order, to minimize total makespan.</li>
 *   <li>Holds excess ready jobs in a scheduler-managed {@link PriorityQueue} and keeps
 *       {@code inFlight <= maxParallelism}, eliminating queue-full worker deadlocks.</li>
 * </ul>
 */
public class DependencyJobScheduler {

    private final int maxParallelism;
    private final FailureStrategy failureStrategy;
    private final Map<String, Job> jobs = new LinkedHashMap<>();
    private final Map<String, Integer> insertionOrder = new LinkedHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean(false);

    public DependencyJobScheduler(int maxParallelism) {
        this(maxParallelism, FailureStrategy.SKIP_DEPENDENTS);
    }

    public DependencyJobScheduler(int maxParallelism, FailureStrategy failureStrategy) {
        if (maxParallelism <= 0) {
            throw new IllegalArgumentException("maxParallelism must be positive, got: " + maxParallelism);
        }
        Objects.requireNonNull(failureStrategy, "failureStrategy must not be null");
        this.maxParallelism = maxParallelism;
        this.failureStrategy = failureStrategy;
    }

    /**
     * Registers a job with the scheduler.
     */
    public DependencyJobScheduler addJob(Job job) {
        Objects.requireNonNull(job, "job must not be null");
        if (running.get()) {
            throw new IllegalStateException("Cannot add jobs while scheduler is running");
        }
        if (jobs.containsKey(job.getId())) {
            throw new IllegalArgumentException("Duplicate job id: " + job.getId());
        }
        insertionOrder.put(job.getId(), jobs.size());
        jobs.put(job.getId(), job);
        return this;
    }

    /**
     * Validates that all declared dependencies exist and that the graph is acyclic,
     * returning a valid topological ordering.
     */
    public List<String> validateAndGetTopologicalOrder() {
        GraphPlan plan = buildGraphPlan();
        return plan.topologicalOrder;
    }

    /**
     * Groups jobs into their earliest possible parallel execution waves.
     * Useful for inspection and visualization; actual execution does <em>not</em>
     * block between levels.
     */
    public List<List<String>> getExecutionLevels() {
        GraphPlan plan = buildGraphPlan();
        Map<String, Integer> depth = new HashMap<>();
        int maxDepth = -1;

        for (String jobId : plan.topologicalOrder) {
            int jobDepth = 0;
            for (String dep : jobs.get(jobId).getDependencies()) {
                jobDepth = Math.max(jobDepth, depth.get(dep) + 1);
            }
            depth.put(jobId, jobDepth);
            maxDepth = Math.max(maxDepth, jobDepth);
        }

        List<List<String>> levels = new ArrayList<>();
        for (int i = 0; i <= maxDepth; i++) {
            levels.add(new ArrayList<>());
        }
        for (String jobId : plan.topologicalOrder) {
            levels.get(depth.get(jobId)).add(jobId);
        }
        return levels;
    }

    /**
     * Validates the DAG and executes all jobs with maximum safe parallelism.
     */
    public ExecutionReport run() throws InterruptedException {
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("Scheduler is already running");
        }
        try {
            GraphPlan plan = buildGraphPlan();
            if (jobs.isEmpty()) {
                return new ExecutionReport(
                        Map.of(), Map.of(), List.of(), Map.of(), Map.of(), 0L, 0);
            }
            return executePlan(plan);
        } finally {
            running.set(false);
        }
    }

    private ExecutionReport executePlan(GraphPlan plan) throws InterruptedException {
        final long runStartNanos = System.nanoTime();
        final ReentrantLock lock = new ReentrantLock();
        final Condition allDone = lock.newCondition();

        final Map<String, JobStatus> statuses = new LinkedHashMap<>();
        final Map<String, Throwable> errors = new LinkedHashMap<>();
        final Map<String, Integer> remainingDeps = new HashMap<>(plan.inDegree);
        final List<String> executionOrder = new ArrayList<>(jobs.size());
        final Map<String, Long> startTimesNanos = new LinkedHashMap<>();
        final Map<String, Long> endTimesNanos = new LinkedHashMap<>();

        final PriorityQueue<String> readyQueue = new PriorityQueue<>(
                Comparator.<String>comparingLong(plan.criticalPathWeight::get).reversed()
                        .thenComparing(Comparator.<String>comparingInt(id -> jobs.get(id).getPriority()).reversed())
                        .thenComparingInt(insertionOrder::get));

        for (String jobId : jobs.keySet()) {
            statuses.put(jobId, JobStatus.PENDING);
        }

        final int[] unresolvedCount = {jobs.size()};
        final int[] inFlight = {0};
        final int[] maxObservedParallelism = {0};
        final boolean[] halting = {false};

        // Queue capacity equals maxParallelism with ABORT policy: since we only submit when
        // inFlight < maxParallelism, a slot is guaranteed to be available (no worker deadlock).
        CustomThreadPool pool = new CustomThreadPool(
                maxParallelism, maxParallelism, RejectionPolicy.ABORT, "dag-scheduler-worker-");

        try {
            List<Job> initialBatch = new ArrayList<>();
            lock.lock();
            try {
                for (Map.Entry<String, Integer> entry : remainingDeps.entrySet()) {
                    if (entry.getValue() == 0) {
                        String id = entry.getKey();
                        statuses.put(id, JobStatus.READY);
                        readyQueue.offer(id);
                    }
                }
                collectDispatchableLocked(
                        readyQueue, statuses, inFlight, maxObservedParallelism, halting[0], initialBatch);
            } finally {
                lock.unlock();
            }

            submitBatch(pool, initialBatch, plan, runStartNanos, lock, allDone,
                    statuses, errors, remainingDeps, executionOrder,
                    startTimesNanos, endTimesNanos, readyQueue,
                    unresolvedCount, inFlight, maxObservedParallelism, halting);

            lock.lockInterruptibly();
            try {
                while (unresolvedCount[0] > 0) {
                    allDone.await();
                }
            } finally {
                lock.unlock();
            }

            long totalDurationNanos = System.nanoTime() - runStartNanos;
            return new ExecutionReport(
                    statuses, errors, executionOrder,
                    startTimesNanos, endTimesNanos,
                    totalDurationNanos, maxObservedParallelism[0]);
        } catch (InterruptedException e) {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
            throw e;
        } finally {
            if (!pool.isShutdown()) {
                pool.shutdown();
            }
            if (!pool.isTerminated()) {
                boolean terminated = false;
                try {
                    terminated = pool.awaitTermination(5, TimeUnit.SECONDS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
                if (!terminated) {
                    pool.shutdownNow();
                }
            }
        }
    }

    private void submitBatch(
            CustomThreadPool pool,
            List<Job> batch,
            GraphPlan plan,
            long runStartNanos,
            ReentrantLock lock,
            Condition allDone,
            Map<String, JobStatus> statuses,
            Map<String, Throwable> errors,
            Map<String, Integer> remainingDeps,
            List<String> executionOrder,
            Map<String, Long> startTimesNanos,
            Map<String, Long> endTimesNanos,
            PriorityQueue<String> readyQueue,
            int[] unresolvedCount,
            int[] inFlight,
            int[] maxObservedParallelism,
            boolean[] halting) {
        for (Job job : batch) {
            try {
                pool.execute(() -> {
                    long start = System.nanoTime() - runStartNanos;
                    Throwable failure = null;
                    try {
                        job.getTask().run();
                    } catch (Throwable t) {
                        failure = t;
                    }
                    long end = System.nanoTime() - runStartNanos;
                    onJobComplete(job.getId(), failure, start, end,
                            pool, plan, runStartNanos, lock, allDone,
                            statuses, errors, remainingDeps, executionOrder,
                            startTimesNanos, endTimesNanos, readyQueue,
                            unresolvedCount, inFlight, maxObservedParallelism, halting);
                });
            } catch (Throwable submissionFailure) {
                long now = System.nanoTime() - runStartNanos;
                onJobComplete(job.getId(), submissionFailure, now, now,
                        pool, plan, runStartNanos, lock, allDone,
                        statuses, errors, remainingDeps, executionOrder,
                        startTimesNanos, endTimesNanos, readyQueue,
                        unresolvedCount, inFlight, maxObservedParallelism, halting);
            }
        }
    }

    private void onJobComplete(
            String jobId,
            Throwable failure,
            long startNanos,
            long endNanos,
            CustomThreadPool pool,
            GraphPlan plan,
            long runStartNanos,
            ReentrantLock lock,
            Condition allDone,
            Map<String, JobStatus> statuses,
            Map<String, Throwable> errors,
            Map<String, Integer> remainingDeps,
            List<String> executionOrder,
            Map<String, Long> startTimesNanos,
            Map<String, Long> endTimesNanos,
            PriorityQueue<String> readyQueue,
            int[] unresolvedCount,
            int[] inFlight,
            int[] maxObservedParallelism,
            boolean[] halting) {
        List<Job> nextBatch = new ArrayList<>();
        lock.lock();
        try {
            inFlight[0]--;
            unresolvedCount[0]--;
            startTimesNanos.put(jobId, startNanos);
            endTimesNanos.put(jobId, endNanos);
            executionOrder.add(jobId);

            if (failure == null) {
                statuses.put(jobId, JobStatus.SUCCEEDED);
                for (String childId : plan.dependents.get(jobId)) {
                    if (statuses.get(childId) != JobStatus.PENDING) {
                        continue;
                    }
                    int left = remainingDeps.merge(childId, -1, Integer::sum);
                    if (left == 0) {
                        if (halting[0]) {
                            statuses.put(childId, JobStatus.SKIPPED);
                            unresolvedCount[0]--;
                        } else {
                            statuses.put(childId, JobStatus.READY);
                            readyQueue.offer(childId);
                        }
                    }
                }
            } else {
                statuses.put(jobId, JobStatus.FAILED);
                errors.put(jobId, failure);
                if (failureStrategy == FailureStrategy.FAIL_FAST) {
                    halting[0] = true;
                    skipAllUnstartedLocked(statuses, readyQueue, unresolvedCount);
                } else {
                    skipTransitiveDependentsLocked(jobId, plan, statuses, unresolvedCount);
                }
            }

            collectDispatchableLocked(
                    readyQueue, statuses, inFlight, maxObservedParallelism, halting[0], nextBatch);

            if (unresolvedCount[0] == 0) {
                allDone.signalAll();
            }
        } finally {
            lock.unlock();
        }

        if (!nextBatch.isEmpty()) {
            submitBatch(pool, nextBatch, plan, runStartNanos, lock, allDone,
                    statuses, errors, remainingDeps, executionOrder,
                    startTimesNanos, endTimesNanos, readyQueue,
                    unresolvedCount, inFlight, maxObservedParallelism, halting);
        }
    }

    private void collectDispatchableLocked(
            PriorityQueue<String> readyQueue,
            Map<String, JobStatus> statuses,
            int[] inFlight,
            int[] maxObservedParallelism,
            boolean halting,
            List<Job> out) {
        if (halting) {
            return;
        }
        while (inFlight[0] < maxParallelism && !readyQueue.isEmpty()) {
            String nextId = readyQueue.poll();
            if (statuses.get(nextId) != JobStatus.READY) {
                continue;
            }
            statuses.put(nextId, JobStatus.RUNNING);
            inFlight[0]++;
            maxObservedParallelism[0] = Math.max(maxObservedParallelism[0], inFlight[0]);
            out.add(jobs.get(nextId));
        }
    }

    private void skipTransitiveDependentsLocked(
            String failedJobId,
            GraphPlan plan,
            Map<String, JobStatus> statuses,
            int[] unresolvedCount) {
        Deque<String> queue = new ArrayDeque<>(plan.dependents.get(failedJobId));
        while (!queue.isEmpty()) {
            String id = queue.poll();
            JobStatus st = statuses.get(id);
            if (st == JobStatus.PENDING || st == JobStatus.READY) {
                statuses.put(id, JobStatus.SKIPPED);
                unresolvedCount[0]--;
                queue.addAll(plan.dependents.get(id));
            }
        }
    }

    private void skipAllUnstartedLocked(
            Map<String, JobStatus> statuses,
            PriorityQueue<String> readyQueue,
            int[] unresolvedCount) {
        readyQueue.clear();
        for (Map.Entry<String, JobStatus> entry : statuses.entrySet()) {
            if (entry.getValue() == JobStatus.PENDING || entry.getValue() == JobStatus.READY) {
                entry.setValue(JobStatus.SKIPPED);
                unresolvedCount[0]--;
            }
        }
    }

    private GraphPlan buildGraphPlan() {
        Map<String, List<String>> dependents = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new LinkedHashMap<>();

        for (String jobId : jobs.keySet()) {
            dependents.put(jobId, new ArrayList<>());
            inDegree.put(jobId, 0);
        }

        for (Job job : jobs.values()) {
            for (String depId : job.getDependencies()) {
                if (!jobs.containsKey(depId)) {
                    throw new IllegalArgumentException(
                            "Job '" + job.getId() + "' depends on unknown job '" + depId + "'");
                }
                dependents.get(depId).add(job.getId());
                inDegree.merge(job.getId(), 1, Integer::sum);
            }
        }

        // 3-color DFS detects cycles and reports the exact cycle path, while producing topological order.
        Map<String, Integer> color = new HashMap<>(); // 0=unvisited, 1=visiting, 2=visited
        List<String> stack = new ArrayList<>();
        List<String> reverseTopo = new ArrayList<>(jobs.size());

        for (String jobId : jobs.keySet()) {
            if (color.getOrDefault(jobId, 0) == 0) {
                dfsDetectCycle(jobId, dependents, color, stack, reverseTopo);
            }
        }

        List<String> topologicalOrder = new ArrayList<>(reverseTopo);
        Collections.reverse(topologicalOrder);

        // Compute longest remaining dependency chain (critical-path weight) in reverse topological order.
        Map<String, Long> criticalPathWeight = new HashMap<>();
        for (String jobId : reverseTopo) {
            long selfCost = Math.max(1L, jobs.get(jobId).getEstimatedDurationMs());
            long maxChild = 0L;
            for (String childId : dependents.get(jobId)) {
                maxChild = Math.max(maxChild, criticalPathWeight.get(childId));
            }
            criticalPathWeight.put(jobId, selfCost + maxChild);
        }

        return new GraphPlan(dependents, inDegree, topologicalOrder, criticalPathWeight);
    }

    private void dfsDetectCycle(
            String node,
            Map<String, List<String>> dependents,
            Map<String, Integer> color,
            List<String> stack,
            List<String> reverseTopo) {
        color.put(node, 1);
        stack.add(node);

        for (String next : dependents.get(node)) {
            int nextColor = color.getOrDefault(next, 0);
            if (nextColor == 1) {
                int startIdx = stack.indexOf(next);
                List<String> cycle = new ArrayList<>(stack.subList(startIdx, stack.size()));
                cycle.add(next);
                throw new CycleDetectedException(cycle);
            }
            if (nextColor == 0) {
                dfsDetectCycle(next, dependents, color, stack, reverseTopo);
            }
        }

        stack.remove(stack.size() - 1);
        color.put(node, 2);
        reverseTopo.add(node);
    }

    private record GraphPlan(
            Map<String, List<String>> dependents,
            Map<String, Integer> inDegree,
            List<String> topologicalOrder,
            Map<String, Long> criticalPathWeight) {
    }
}
