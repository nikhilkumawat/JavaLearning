package com.example.boundedqueue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class BoundedBlockingQueueTest {

    @Test
    void rejectsNonPositiveCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new BoundedBlockingQueue<>(0));
        assertThrows(IllegalArgumentException.class, () -> new BoundedBlockingQueue<>(-5));
    }

    @Test
    void rejectsNullItems() {
        BoundedBlockingQueue<String> queue = new BoundedBlockingQueue<>(2);
        assertThrows(NullPointerException.class, () -> queue.put(null));
        assertThrows(NullPointerException.class, () -> queue.offer(null));
        assertThrows(NullPointerException.class, () -> queue.offer(null, 10, TimeUnit.MILLISECONDS));
    }

    @Test
    void fifoOrderAndCircularWrapAround() {
        BoundedBlockingQueue<Integer> queue = new BoundedBlockingQueue<>(3);
        assertTrue(queue.isEmpty());
        assertEquals(3, queue.capacity());
        assertEquals(3, queue.remainingCapacity());

        assertTrue(queue.offer(1));
        assertTrue(queue.offer(2));
        assertTrue(queue.offer(3));
        assertFalse(queue.offer(4));
        assertTrue(queue.isFull());
        assertEquals(0, queue.remainingCapacity());
        assertEquals(1, queue.peek());

        assertEquals(1, queue.poll());
        assertEquals(2, queue.poll());

        // Wrap around tail past end of internal array
        assertTrue(queue.offer(4));
        assertTrue(queue.offer(5));
        assertTrue(queue.isFull());

        assertEquals(3, queue.poll());
        assertEquals(4, queue.poll());
        assertEquals(5, queue.poll());
        assertNull(queue.poll());
        assertNull(queue.peek());
        assertTrue(queue.isEmpty());
    }

    @Test
    void putBlocksWhenFullAndUnblocksOnTake() throws Exception {
        BoundedBlockingQueue<Integer> queue = new BoundedBlockingQueue<>(2);
        queue.put(1);
        queue.put(2);

        AtomicBoolean putCompleted = new AtomicBoolean(false);
        CountDownLatch started = new CountDownLatch(1);

        Thread producer = new Thread(() -> {
            started.countDown();
            try {
                queue.put(3);
                putCompleted.set(true);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        producer.start();
        assertTrue(started.await(1, TimeUnit.SECONDS));
        Thread.sleep(50);
        assertFalse(putCompleted.get());

        assertEquals(1, queue.take());
        producer.join(2000);
        assertTrue(putCompleted.get());
        assertEquals(2, queue.take());
        assertEquals(3, queue.take());
    }

    @Test
    void takeBlocksWhenEmptyAndUnblocksOnPut() throws Exception {
        BoundedBlockingQueue<String> queue = new BoundedBlockingQueue<>(2);
        AtomicBoolean tookItem = new AtomicBoolean(false);
        CountDownLatch started = new CountDownLatch(1);
        List<String> received = Collections.synchronizedList(new ArrayList<>());

        Thread consumer = new Thread(() -> {
            started.countDown();
            try {
                received.add(queue.take());
                tookItem.set(true);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        consumer.start();
        assertTrue(started.await(1, TimeUnit.SECONDS));
        Thread.sleep(50);
        assertFalse(tookItem.get());

        queue.put("hello");
        consumer.join(2000);
        assertTrue(tookItem.get());
        assertEquals(List.of("hello"), received);
    }

    @Test
    void timedOfferAndPollRespectTimeouts() throws Exception {
        BoundedBlockingQueue<Integer> queue = new BoundedBlockingQueue<>(1);
        assertNull(queue.poll(30, TimeUnit.MILLISECONDS));

        assertTrue(queue.offer(10, 30, TimeUnit.MILLISECONDS));
        assertFalse(queue.offer(20, 30, TimeUnit.MILLISECONDS));
        assertEquals(10, queue.poll(30, TimeUnit.MILLISECONDS));
    }

    @Test
    void removeAndDrainToWorkWithWrappedBuffer() {
        BoundedBlockingQueue<String> queue = new BoundedBlockingQueue<>(4);
        assertTrue(queue.offer("a"));
        assertTrue(queue.offer("b"));
        assertEquals("a", queue.poll());
        assertTrue(queue.offer("c"));
        assertTrue(queue.offer("d"));
        assertTrue(queue.offer("e")); // wrapped

        assertTrue(queue.remove("c"));
        assertFalse(queue.remove("missing"));
        assertEquals(3, queue.size());

        List<String> drained = new ArrayList<>();
        assertEquals(3, queue.drainTo(drained));
        assertEquals(List.of("b", "d", "e"), drained);
        assertTrue(queue.isEmpty());
    }

    @Test
    void multiProducerMultiConsumerStressTest() throws Exception {
        final int producers = 4;
        final int consumers = 4;
        final int itemsPerProducer = 500;
        final int totalItems = producers * itemsPerProducer;

        BoundedBlockingQueue<Integer> queue = new BoundedBlockingQueue<>(16);
        Set<Integer> consumed = Collections.synchronizedSet(new HashSet<>());
        AtomicInteger consumedCount = new AtomicInteger(0);
        CountDownLatch producersDone = new CountDownLatch(producers);
        CountDownLatch consumersDone = new CountDownLatch(consumers);

        for (int p = 0; p < producers; p++) {
            final int producerId = p;
            new Thread(() -> {
                try {
                    for (int i = 0; i < itemsPerProducer; i++) {
                        queue.put(producerId * itemsPerProducer + i);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    producersDone.countDown();
                }
            }).start();
        }

        for (int c = 0; c < consumers; c++) {
            new Thread(() -> {
                try {
                    while (true) {
                        int count = consumedCount.get();
                        if (count >= totalItems && queue.isEmpty()) {
                            break;
                        }
                        Integer item = queue.poll(20, TimeUnit.MILLISECONDS);
                        if (item != null) {
                            consumed.add(item);
                            consumedCount.incrementAndGet();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    consumersDone.countDown();
                }
            }).start();
        }

        assertTrue(producersDone.await(10, TimeUnit.SECONDS));
        assertTrue(consumersDone.await(10, TimeUnit.SECONDS));
        assertEquals(totalItems, consumedCount.get());
        assertEquals(totalItems, consumed.size());
        assertTrue(queue.isEmpty());
    }

    @Test
    void drainToKeepsQueueConsistentIfTargetThrows() {
        BoundedBlockingQueue<String> queue = new BoundedBlockingQueue<>(3);
        assertTrue(queue.offer("first"));
        assertTrue(queue.offer("second"));
        assertTrue(queue.offer("third"));

        List<String> failingTarget = new ArrayList<>() {
            @Override
            public boolean add(String s) {
                if ("second".equals(s)) {
                    throw new IllegalStateException("target failed");
                }
                return super.add(s);
            }
        };

        assertThrows(IllegalStateException.class, () -> queue.drainTo(failingTarget));
        assertEquals(List.of("first"), failingTarget);
        assertEquals(2, queue.size());
        assertEquals(1, queue.remainingCapacity());
        assertEquals("second", queue.poll());
        assertEquals("third", queue.poll());
        assertTrue(queue.isEmpty());
    }

    @Test
    void putAndTakePropagateInterrupts() throws Exception {
        BoundedBlockingQueue<Integer> queue = new BoundedBlockingQueue<>(1);
        AtomicBoolean takeInterrupted = new AtomicBoolean(false);
        CountDownLatch takeStarted = new CountDownLatch(1);

        Thread taker = new Thread(() -> {
            takeStarted.countDown();
            try {
                queue.take();
            } catch (InterruptedException e) {
                takeInterrupted.set(true);
            }
        });
        taker.start();
        assertTrue(takeStarted.await(1, TimeUnit.SECONDS));
        Thread.sleep(30);
        taker.interrupt();
        taker.join(2000);
        assertTrue(takeInterrupted.get());

        queue.put(1);
        AtomicBoolean putInterrupted = new AtomicBoolean(false);
        CountDownLatch putStarted = new CountDownLatch(1);

        Thread putter = new Thread(() -> {
            putStarted.countDown();
            try {
                queue.put(2);
            } catch (InterruptedException e) {
                putInterrupted.set(true);
            }
        });
        putter.start();
        assertTrue(putStarted.await(1, TimeUnit.SECONDS));
        Thread.sleep(30);
        putter.interrupt();
        putter.join(2000);
        assertTrue(putInterrupted.get());
        assertEquals(1, queue.size());
    }
}
