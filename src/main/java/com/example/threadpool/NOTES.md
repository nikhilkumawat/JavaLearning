# Custom Thread Pool Notes

![Custom Thread Pool Architecture](./custom-thread-pool-infographic.jpg)

**Package:** `com.example.threadpool`  
**Code:** `CustomThreadPool.java`, `RejectionPolicy.java`  
**Tests:** `src/test/java/com/example/threadpool/CustomThreadPoolTest.java`

## Problem
Build a fixed-size thread pool on top of `BoundedBlockingQueue` and raw `Thread` workers.
Do not use standard `java.util.concurrent` executors or `FutureTask`.

## How to solve it
1. **Start a fixed number of `Worker` threads in the constructor.**
   Each worker runs this loop:
   1. Stop the loop if `state == PoolState.STOP`.
   2. Stop the loop if `state == PoolState.SHUTDOWN` and `taskQueue.isEmpty()`.
   3. Call `taskQueue.take()` to wait for the next task.
   4. Run `task.run()` inside `try / catch / finally`. An exception in a task must not stop the worker.
   5. When the loop ends, decrease `activeWorkers` under `mainLock` and call `tryTerminateLocked()`.
2. **Use `RejectionPolicy` when the queue is full.**
   - `BLOCK`: call `taskQueue.offer(task, 50, TimeUnit.MILLISECONDS)` in a loop. The timeout lets waiting callers detect `shutdown()`.
   - `ABORT`: throw `RejectedExecutionException` right away.
   - `CALLER_RUNS`: run the task on the calling thread to slow down new submissions.
   - `DISCARD`: drop the task without throwing an error.
3. **Track pool state with `PoolState`.**
   ```
   RUNNING --shutdown()--> SHUTDOWN --(queue empty & workers exit)--> TERMINATED
      |                       |
      +----shutdownNow()------+--> STOP --(drain queue & interrupt all)--> TERMINATED
   ```
4. **Return task results with `SimpleFuture<V>`.**
   - Guard the future with its own `ReentrantLock` and `Condition`.
   - Move through states: `PENDING -> RUNNING -> COMPLETED / FAILED / CANCELLED`.
   - `get()` waits on `doneCondition` until the future finishes. It then returns the value or throws `ExecutionException` or `CancellationException`.

## Key bugs we fixed
- **Name clash:** we named the enum `PoolState` instead of `State` so it does not clash with `Thread.State`.
- **Shutdown deadlock in `executeBlocking()`:** after timed `offer()` succeeds, lock `mainLock` and check `state` again. If the pool is not `RUNNING`, remove the task, call `tryTerminateLocked()`, and throw `RejectedExecutionException`.
- **State regression in `shutdownNow()`:** set `state = PoolState.STOP` only if `state != PoolState.TERMINATED`.
- **Wrong `completedTasks` count:** use a `boolean ran` flag. Do not count a task that was skipped because of `STOP`.
- **Note on `DISCARD` with `submit()`:** if the pool discards a `Callable` task, `SimpleFuture.get()` waits forever. Standard `ThreadPoolExecutor.DiscardPolicy` works the same way.
