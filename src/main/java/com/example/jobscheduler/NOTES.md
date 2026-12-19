# Dependency-Aware Job Scheduler Notes

![Dependency-Aware DAG Job Scheduler](./dependency-job-scheduler-infographic.jpg)

**Package:** `com.example.jobscheduler`  
**Code:** `DependencyJobScheduler.java`, `Job.java`, `JobStatus.java`, `FailureStrategy.java`, `CycleDetectedException.java`, `ExecutionReport.java`  
**Tests:** `src/test/java/com/example/jobscheduler/DependencyJobSchedulerTest.java`

## Problem
Run a DAG (directed acyclic graph) of jobs with dependencies.
- Do not start a job until all its dependencies succeed.
- Reject missing dependencies and cycles.
- Run as many independent jobs in parallel as possible.
- Handle job failures safely.

## How to solve it
1. **Validate the graph before you start any thread.**
   - Reject duplicate job IDs and unknown dependency IDs.
   - Run **3-color DFS** (`0 = unvisited`, `1 = visiting`, `2 = visited`).
   - If DFS meets a `visiting` node, extract the cycle path from the stack and throw `CycleDetectedException`. This catches self-cycles (`A -> A`) and multi-node cycles (`A -> B -> C -> A`).
   - Reverse the DFS finish order to get a valid topological order.
2. **Start ready jobs right away (no level barriers).**
   - Keep `remainingDeps` (in-degree) for each job.
   - When a job finishes, subtract `1` from `remainingDeps` for each dependent job.
   - When `remainingDeps` reaches `0`, mark the job `READY` and add it to `readyQueue`.
   - Fast branches do not wait for slow unrelated branches.
3. **Run the longest chain first (critical-path priority).**
   - Walk `reverseTopo` order and calculate:
     `criticalPathWeight(j) = max(1, estimatedDurationMs) + max(criticalPathWeight(child))`
   - Keep ready jobs in a max-heap `PriorityQueue` sorted by:
     1. Highest `criticalPathWeight`
     2. Highest `priority`
     3. Earliest insertion order
4. **Prevent worker queue deadlocks.**
   - Keep extra ready jobs in the scheduler's `PriorityQueue`.
   - Submit a job to `CustomThreadPool` only when `inFlight < maxParallelism`.
   - Set `poolSize = queueCapacity = maxParallelism` with `RejectionPolicy.ABORT`.
   - Every in-flight job uses either a worker or a queue slot. So a free queue slot always exists when a worker finishes a job.
5. **Handle failures with `FailureStrategy`.**
   - `SKIP_DEPENDENTS` (default): run BFS over dependents of the failed job and mark them `SKIPPED`. Unrelated branches keep running.
   - `FAIL_FAST`: stop new submissions, clear `readyQueue`, and mark all unstarted jobs as `SKIPPED`.
6. **Keep locking clean and allow reuse.**
   - Release the scheduler lock before you call `pool.execute(...)`.
   - Guard `run()` with `AtomicBoolean` and create new state maps for each run.

## Complexity
- Validation, cycle check, and critical-path calculation: **O(V + E)**
- Queue overhead per job: **O(log V)**
- Lower bound on total runtime: `max(criticalPathDuration, totalWork / maxParallelism)`
