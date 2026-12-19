package com.example.threadpool;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class CustomThreadPoolTest {

    @Test
    void validatesConstructorArguments() {
        assertThrows(IllegalArgumentException.class, () -> new CustomThreadPool(0, 4));
        assertThrows(IllegalArgumentException.class, () -> new CustomThreadPool(2, 0));
        assertThrows(NullPointerException.class, () -> new CustomThreadPool(2, 4, null));
        assertThrows(NullPointerException.class, () -> new CustomThreadPool(2, 4, RejectionPolicy.BLOCK, null));
    }

    @Test
    void executesAllSubmittedTasksAndTracksCompletion() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(3, 10);
        int taskCount = 30;
        CountDownLatch latch = new CountDownLatch(taskCount);
        AtomicInteger sum = new AtomicInteger(0);

        for (int i = 1; i <= taskCount; i++) {
            final int val = i;
            pool.execute(() -> {
                sum.addAndGet(val);
                latch.countDown();
            });
        }

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertEquals(465, sum.get());

        pool.shutdown();
        assertTrue(pool.isShutdown());
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        assertTrue(pool.isTerminated());
        assertEquals(taskCount, pool.getCompletedTaskCount());
    }

    @Test
    void submitReturnsFutureWithResultAndSupportsTimeoutAndExceptions() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(2, 4);

        CustomThreadPool.SimpleFuture<Integer> future = pool.submit(() -> 21 * 2);
        assertEquals(42, future.get(2, TimeUnit.SECONDS));
        assertTrue(future.isDone());

        CustomThreadPool.SimpleFuture<String> slowFuture = pool.submit(() -> {
            Thread.sleep(200);
            return "done";
        });
        assertThrows(TimeoutException.class, () -> slowFuture.get(10, TimeUnit.MILLISECONDS));
        assertEquals("done", slowFuture.get(2, TimeUnit.SECONDS));

        CustomThreadPool.SimpleFuture<Void> failingFuture = pool.submit(() -> {
            throw new IllegalStateException("boom");
        });
        ExecutionException ex = assertThrows(ExecutionException.class, failingFuture::get);
        assertInstanceOf(IllegalStateException.class, ex.getCause());

        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
    }

    @Test
    void workerSurvivesUncaughtRuntimeException() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(1, 4);
        CountDownLatch secondTaskRan = new CountDownLatch(1);

        pool.execute(() -> {
            throw new RuntimeException("intentional failure");
        });
        pool.execute(secondTaskRan::countDown);

        assertTrue(secondTaskRan.await(2, TimeUnit.SECONDS));
        pool.shutdown();
        assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
    }

    @Test
    void abortPolicyThrowsWhenQueueIsFull() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(1, 1, RejectionPolicy.ABORT);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        CountDownLatch workerStarted = new CountDownLatch(1);

        pool.execute(() -> {
            workerStarted.countDown();
            try {
                releaseWorker.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(workerStarted.await(1, TimeUnit.SECONDS));

        // Fills the 1-slot queue
        pool.execute(() -> {});

        // Next submission should be rejected immediately
        assertThrows(RejectedExecutionException.class, () -> pool.execute(() -> {}));

        releaseWorker.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
    }

    @Test
    void callerRunsPolicyExecutesOnCallingThreadWhenFull() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(1, 1, RejectionPolicy.CALLER_RUNS);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        CountDownLatch workerStarted = new CountDownLatch(1);

        pool.execute(() -> {
            workerStarted.countDown();
            try {
                releaseWorker.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(workerStarted.await(1, TimeUnit.SECONDS));

        pool.execute(() -> {}); // occupies queue

        Thread caller = Thread.currentThread();
        AtomicBoolean ranOnCaller = new AtomicBoolean(false);
        pool.execute(() -> ranOnCaller.set(Thread.currentThread() == caller));

        assertTrue(ranOnCaller.get());
        releaseWorker.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
    }

    @Test
    void discardPolicySilentlyDropsWhenFull() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(1, 1, RejectionPolicy.DISCARD);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        CountDownLatch workerStarted = new CountDownLatch(1);

        pool.execute(() -> {
            workerStarted.countDown();
            try {
                releaseWorker.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(workerStarted.await(1, TimeUnit.SECONDS));

        pool.execute(() -> {}); // occupies queue
        AtomicBoolean discardedTaskRan = new AtomicBoolean(false);
        assertDoesNotThrow(() -> pool.execute(() -> discardedTaskRan.set(true)));

        releaseWorker.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
        assertFalse(discardedTaskRan.get());
    }

    @Test
    void shutdownNowDrainsPendingTasksAndInterruptsWorkers() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(1, 5);
        CountDownLatch workerStarted = new CountDownLatch(1);
        AtomicBoolean workerInterrupted = new AtomicBoolean(false);

        pool.execute(() -> {
            workerStarted.countDown();
            try {
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                workerInterrupted.set(true);
            }
        });
        assertTrue(workerStarted.await(1, TimeUnit.SECONDS));

        pool.execute(() -> {});
        pool.execute(() -> {});

        List<Runnable> drained = pool.shutdownNow();
        assertEquals(2, drained.size());
        assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
        assertTrue(workerInterrupted.get());
        assertThrows(RejectedExecutionException.class, () -> pool.execute(() -> {}));
    }

    @Test
    void cancelPendingFuturePreventsExecution() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(1, 4);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        CountDownLatch workerStarted = new CountDownLatch(1);

        pool.execute(() -> {
            workerStarted.countDown();
            try {
                releaseWorker.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(workerStarted.await(1, TimeUnit.SECONDS));

        AtomicBoolean secondRan = new AtomicBoolean(false);
        CustomThreadPool.SimpleFuture<String> future = pool.submit(() -> {
            secondRan.set(true);
            return "never";
        });

        assertTrue(future.cancel());
        assertTrue(future.isCancelled());
        assertTrue(future.isDone());
        assertThrows(CancellationException.class, future::get);

        releaseWorker.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
        assertFalse(secondRan.get());
    }

    @Test
    void blockPolicyBlocksWhenFullAndUnblocksWhenSpaceOpens() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(1, 1, RejectionPolicy.BLOCK);
        CountDownLatch workerStarted = new CountDownLatch(1);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        CountDownLatch thirdTaskDone = new CountDownLatch(1);
        AtomicBoolean thirdSubmitted = new AtomicBoolean(false);

        pool.execute(() -> {
            workerStarted.countDown();
            try {
                releaseWorker.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(workerStarted.await(1, TimeUnit.SECONDS));

        pool.execute(() -> {}); // fills queue

        Thread submitter = new Thread(() -> {
            pool.execute(thirdTaskDone::countDown);
            thirdSubmitted.set(true);
        });
        submitter.start();
        Thread.sleep(50);
        assertFalse(thirdSubmitted.get());

        releaseWorker.countDown();
        submitter.join(2000);
        assertTrue(thirdSubmitted.get());
        assertTrue(thirdTaskDone.await(2, TimeUnit.SECONDS));

        pool.shutdown();
        assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
    }

    @Test
    void blockPolicyRejectsCleanlyIfShutdownOccursWhileBlocked() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(1, 1, RejectionPolicy.BLOCK);
        CountDownLatch workerStarted = new CountDownLatch(1);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        AtomicBoolean rejected = new AtomicBoolean(false);

        pool.execute(() -> {
            workerStarted.countDown();
            try {
                releaseWorker.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(workerStarted.await(1, TimeUnit.SECONDS));

        pool.execute(() -> {}); // fills queue

        Thread submitter = new Thread(() -> {
            try {
                pool.execute(() -> {});
            } catch (RejectedExecutionException e) {
                rejected.set(true);
            }
        });
        submitter.start();
        Thread.sleep(50);

        pool.shutdown();
        submitter.join(2000);
        assertTrue(rejected.get());

        releaseWorker.countDown();
        assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
    }

    @Test
    void shutdownWaitsForQueuedTasksAndStaysTerminated() throws Exception {
        CustomThreadPool pool = new CustomThreadPool(1, 4);
        CountDownLatch workerStarted = new CountDownLatch(1);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        AtomicInteger completed = new AtomicInteger(0);

        pool.execute(() -> {
            workerStarted.countDown();
            try {
                releaseWorker.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            completed.incrementAndGet();
        });
        assertTrue(workerStarted.await(1, TimeUnit.SECONDS));

        pool.execute(completed::incrementAndGet);
        pool.execute(completed::incrementAndGet);

        pool.shutdown();
        assertThrows(RejectedExecutionException.class, () -> pool.execute(() -> {}));
        assertFalse(pool.isTerminated());

        releaseWorker.countDown();
        assertTrue(pool.awaitTermination(2, TimeUnit.SECONDS));
        assertTrue(pool.isTerminated());
        assertEquals(3, completed.get());

        assertTrue(pool.shutdownNow().isEmpty());
        assertTrue(pool.isTerminated());
    }
}
