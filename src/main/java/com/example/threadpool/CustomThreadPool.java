package com.example.threadpool;

import com.example.boundedqueue.BoundedBlockingQueue;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * A fixed-size custom thread pool built directly on top of {@link BoundedBlockingQueue}
 * and raw {@link Thread} workers, without using standard {@code java.util.concurrent}
 * executors or {@code FutureTask}.
 */
public class CustomThreadPool {

    private enum PoolState {
        RUNNING,
        SHUTDOWN,
        STOP,
        TERMINATED
    }

    private final int poolSize;
    private final BoundedBlockingQueue<Runnable> taskQueue;
    private final RejectionPolicy rejectionPolicy;
    private final List<Worker> workers;

    private final ReentrantLock mainLock = new ReentrantLock();
    private final Condition terminationCondition = mainLock.newCondition();

    private volatile PoolState state = PoolState.RUNNING;
    private int activeWorkers;
    private final AtomicInteger busyWorkers = new AtomicInteger(0);
    private final AtomicLong completedTasks = new AtomicLong(0);

    public CustomThreadPool(int poolSize, int queueCapacity) {
        this(poolSize, queueCapacity, RejectionPolicy.BLOCK, "custom-pool-worker-");
    }

    public CustomThreadPool(int poolSize, int queueCapacity, RejectionPolicy rejectionPolicy) {
        this(poolSize, queueCapacity, rejectionPolicy, "custom-pool-worker-");
    }

    public CustomThreadPool(int poolSize, int queueCapacity, RejectionPolicy rejectionPolicy, String threadNamePrefix) {
        if (poolSize <= 0) {
            throw new IllegalArgumentException("Pool size must be positive, got: " + poolSize);
        }
        if (queueCapacity <= 0) {
            throw new IllegalArgumentException("Queue capacity must be positive, got: " + queueCapacity);
        }
        Objects.requireNonNull(rejectionPolicy, "rejectionPolicy must not be null");
        Objects.requireNonNull(threadNamePrefix, "threadNamePrefix must not be null");

        this.poolSize = poolSize;
        this.taskQueue = new BoundedBlockingQueue<>(queueCapacity);
        this.rejectionPolicy = rejectionPolicy;
        this.workers = new ArrayList<>(poolSize);

        mainLock.lock();
        try {
            for (int i = 0; i < poolSize; i++) {
                Worker worker = new Worker(threadNamePrefix + (i + 1));
                workers.add(worker);
                activeWorkers++;
                worker.start();
            }
        } finally {
            mainLock.unlock();
        }
    }

    /**
     * Submits a {@link Runnable} task for execution according to the configured {@link RejectionPolicy}.
     */
    public void execute(Runnable task) {
        Objects.requireNonNull(task, "task must not be null");

        if (state != PoolState.RUNNING) {
            throw new RejectedExecutionException("ThreadPool is not running (state=" + state + ")");
        }

        switch (rejectionPolicy) {
            case BLOCK -> executeBlocking(task);
            case ABORT -> {
                if (!offerIfRunning(task)) {
                    throw new RejectedExecutionException("Task queue is full (capacity=" + taskQueue.capacity() + ")");
                }
            }
            case CALLER_RUNS -> {
                if (!offerIfRunning(task)) {
                    if (state != PoolState.RUNNING) {
                        throw new RejectedExecutionException("ThreadPool is not running (state=" + state + ")");
                    }
                    task.run();
                }
            }
            case DISCARD -> offerIfRunning(task);
        }
    }

    /**
     * Submits a value-returning {@link Callable} task and returns a {@link SimpleFuture}
     * representing its pending result.
     */
    public <V> SimpleFuture<V> submit(Callable<V> callable) {
        Objects.requireNonNull(callable, "callable must not be null");
        SimpleFuture<V> future = new SimpleFuture<>();
        execute(() -> {
            if (!future.markRunning()) {
                return;
            }
            try {
                V result = callable.call();
                future.complete(result);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return future;
    }

    /**
     * Initiates an orderly shutdown in which previously submitted tasks are executed,
     * but no new tasks will be accepted.
     */
    public void shutdown() {
        mainLock.lock();
        try {
            if (state == PoolState.RUNNING) {
                state = PoolState.SHUTDOWN;
                interruptIdleWorkers();
                tryTerminateLocked();
            }
        } finally {
            mainLock.unlock();
        }
    }

    /**
     * Attempts to stop all actively executing tasks, halts the processing of waiting tasks,
     * and returns a list of the tasks that were awaiting execution.
     */
    public List<Runnable> shutdownNow() {
        List<Runnable> remainingTasks = new ArrayList<>();
        mainLock.lock();
        try {
            if (state != PoolState.TERMINATED) {
                state = PoolState.STOP;
            }
            taskQueue.drainTo(remainingTasks);
            for (Worker worker : workers) {
                worker.interrupt();
            }
            tryTerminateLocked();
        } finally {
            mainLock.unlock();
        }
        return remainingTasks;
    }

    /**
     * Blocks until all tasks have completed execution after a shutdown request,
     * or the timeout occurs, or the current thread is interrupted.
     */
    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        Objects.requireNonNull(unit, "unit must not be null");
        long nanos = unit.toNanos(timeout);
        mainLock.lockInterruptibly();
        try {
            while (state != PoolState.TERMINATED) {
                if (nanos <= 0L) {
                    return false;
                }
                nanos = terminationCondition.awaitNanos(nanos);
            }
            return true;
        } finally {
            mainLock.unlock();
        }
    }

    public boolean isShutdown() {
        return state != PoolState.RUNNING;
    }

    public boolean isTerminated() {
        return state == PoolState.TERMINATED;
    }

    public int getPoolSize() {
        return poolSize;
    }

    public int getActiveCount() {
        return busyWorkers.get();
    }

    public int getQueuedTaskCount() {
        return taskQueue.size();
    }

    public long getCompletedTaskCount() {
        return completedTasks.get();
    }

    private boolean offerIfRunning(Runnable task) {
        mainLock.lock();
        try {
            if (state != PoolState.RUNNING) {
                throw new RejectedExecutionException("ThreadPool is not running (state=" + state + ")");
            }
            return taskQueue.offer(task);
        } finally {
            mainLock.unlock();
        }
    }

    private void executeBlocking(Runnable task) {
        while (true) {
            if (state != PoolState.RUNNING) {
                throw new RejectedExecutionException("ThreadPool is not running (state=" + state + ")");
            }
            try {
                if (taskQueue.offer(task, 50, TimeUnit.MILLISECONDS)) {
                    mainLock.lock();
                    try {
                        if (state != PoolState.RUNNING) {
                            if (taskQueue.remove(task)) {
                                tryTerminateLocked();
                                throw new RejectedExecutionException(
                                        "ThreadPool is not running (state=" + state + ")");
                            }
                            if (state == PoolState.STOP) {
                                throw new RejectedExecutionException("ThreadPool was stopped");
                            }
                        }
                    } finally {
                        mainLock.unlock();
                    }
                    return;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RejectedExecutionException("Interrupted while waiting to enqueue task", e);
            }
        }
    }

    private void interruptIdleWorkers() {
        for (Worker worker : workers) {
            if (worker.tryLockExecution()) {
                try {
                    worker.interrupt();
                } finally {
                    worker.unlockExecution();
                }
            }
        }
    }

    private void tryTerminateLocked() {
        if (activeWorkers == 0 && (state == PoolState.STOP || (state == PoolState.SHUTDOWN && taskQueue.isEmpty()))) {
            state = PoolState.TERMINATED;
            terminationCondition.signalAll();
        }
    }

    private final class Worker extends Thread {

        private final ReentrantLock executionLock = new ReentrantLock();

        Worker(String name) {
            super(name);
        }

        boolean tryLockExecution() {
            return executionLock.tryLock();
        }

        void unlockExecution() {
            executionLock.unlock();
        }

        @Override
        public void run() {
            try {
                while (true) {
                    if (state == PoolState.STOP) {
                        break;
                    }
                    if (state == PoolState.SHUTDOWN && taskQueue.isEmpty()) {
                        break;
                    }

                    Runnable task;
                    try {
                        task = taskQueue.take();
                    } catch (InterruptedException e) {
                        // Re-evaluate state on interrupt (e.g., shutdown or shutdownNow)
                        continue;
                    }

                    if (state == PoolState.STOP) {
                        break;
                    }

                    executionLock.lock();
                    busyWorkers.incrementAndGet();
                    boolean ran = false;
                    try {
                        // Clear any stale interrupt flag before running a new task unless stopping
                        if (Thread.interrupted() && state == PoolState.STOP) {
                            break;
                        }
                        ran = true;
                        task.run();
                    } catch (Throwable t) {
                        Thread.UncaughtExceptionHandler handler = getUncaughtExceptionHandler();
                        if (handler != null) {
                            handler.uncaughtException(this, t);
                        } else {
                            System.err.println("Uncaught exception in " + getName() + ": " + t);
                        }
                    } finally {
                        if (ran) {
                            completedTasks.incrementAndGet();
                        }
                        busyWorkers.decrementAndGet();
                        executionLock.unlock();
                    }
                }
            } finally {
                mainLock.lock();
                try {
                    activeWorkers--;
                    tryTerminateLocked();
                } finally {
                    mainLock.unlock();
                }
            }
        }
    }

    /**
     * Lightweight future implementation built with a {@link ReentrantLock} and {@link Condition}
     * without using {@code FutureTask} or standard executors.
     */
    public static final class SimpleFuture<V> {

        private enum FutureState {
            PENDING,
            RUNNING,
            COMPLETED,
            FAILED,
            CANCELLED
        }

        private final ReentrantLock lock = new ReentrantLock();
        private final Condition doneCondition = lock.newCondition();

        private FutureState futureState = FutureState.PENDING;
        private V result;
        private Throwable exception;

        boolean markRunning() {
            lock.lock();
            try {
                if (futureState == FutureState.CANCELLED) {
                    return false;
                }
                futureState = FutureState.RUNNING;
                return true;
            } finally {
                lock.unlock();
            }
        }

        void complete(V value) {
            lock.lock();
            try {
                if (futureState == FutureState.CANCELLED) {
                    return;
                }
                this.result = value;
                this.futureState = FutureState.COMPLETED;
                doneCondition.signalAll();
            } finally {
                lock.unlock();
            }
        }

        void completeExceptionally(Throwable t) {
            lock.lock();
            try {
                if (futureState == FutureState.CANCELLED) {
                    return;
                }
                this.exception = t;
                this.futureState = FutureState.FAILED;
                doneCondition.signalAll();
            } finally {
                lock.unlock();
            }
        }

        public boolean cancel() {
            lock.lock();
            try {
                if (futureState != FutureState.PENDING) {
                    return false;
                }
                futureState = FutureState.CANCELLED;
                doneCondition.signalAll();
                return true;
            } finally {
                lock.unlock();
            }
        }

        public boolean isCancelled() {
            lock.lock();
            try {
                return futureState == FutureState.CANCELLED;
            } finally {
                lock.unlock();
            }
        }

        public boolean isDone() {
            lock.lock();
            try {
                return futureState == FutureState.COMPLETED
                        || futureState == FutureState.FAILED
                        || futureState == FutureState.CANCELLED;
            } finally {
                lock.unlock();
            }
        }

        public V get() throws InterruptedException, ExecutionException {
            lock.lockInterruptibly();
            try {
                while (!isDoneLocked()) {
                    doneCondition.await();
                }
                return extractResultLocked();
            } finally {
                lock.unlock();
            }
        }

        public V get(long timeout, TimeUnit unit)
                throws InterruptedException, ExecutionException, TimeoutException {
            Objects.requireNonNull(unit, "unit must not be null");
            long nanos = unit.toNanos(timeout);
            lock.lockInterruptibly();
            try {
                while (!isDoneLocked()) {
                    if (nanos <= 0L) {
                        throw new TimeoutException("Timed out waiting for task result");
                    }
                    nanos = doneCondition.awaitNanos(nanos);
                }
                return extractResultLocked();
            } finally {
                lock.unlock();
            }
        }

        private boolean isDoneLocked() {
            return futureState == FutureState.COMPLETED
                    || futureState == FutureState.FAILED
                    || futureState == FutureState.CANCELLED;
        }

        private V extractResultLocked() throws ExecutionException {
            if (futureState == FutureState.CANCELLED) {
                throw new CancellationException("Task was cancelled");
            }
            if (futureState == FutureState.FAILED) {
                throw new ExecutionException(exception);
            }
            return result;
        }
    }
}
