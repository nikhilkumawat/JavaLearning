package com.example.concurrentlinkedlist;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ConcurrentLinkedListTest {

    @Test
    void basicInsertSearchDeleteAndSnapshotWork() throws Exception {
        ConcurrentLinkedList<Integer> list = new ConcurrentLinkedList<>();
        list.insert(10);
        list.insert(20);
        list.insert(30);
        list.insertAtHead(5);

        assertEquals(4, list.size());
        assertEquals(List.of(5, 10, 20, 30), list.toList());
        assertTrue(list.contains(20));
        assertFalse(list.contains(99));

        assertTrue(list.delete(5));   // head
        assertTrue(list.delete(30));  // tail
        assertTrue(list.delete(20));  // middle
        assertFalse(list.delete(20)); // missing
        assertTrue(list.delete(10));  // only remaining
        assertEquals(0, list.size());
        assertEquals(List.of(), list.toList());

        list.insert(42);
        assertEquals(List.of(42), list.toList());
    }

    @Test
    void allowsParallelSearchesAlongsideOneInserter() throws Exception {
        ConcurrentLinkedList<Integer> list = new ConcurrentLinkedList<>();
        list.insert(1);

        CountDownLatch allThreeInside = new CountDownLatch(3);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean overlapped = new AtomicBoolean(false);

        Runnable holdInside = () -> {
            allThreeInside.countDown();
            try {
                overlapped.set(allThreeInside.await(2, TimeUnit.SECONDS));
                release.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };

        Thread s1 = new Thread(() -> {
            try {
                assertTrue(list.containsWithHook(1, holdInside));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Thread s2 = new Thread(() -> {
            try {
                assertTrue(list.containsWithHook(1, holdInside));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Thread ins = new Thread(() -> {
            try {
                list.insertWithHook(2, holdInside);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        s1.start();
        s2.start();
        ins.start();

        assertTrue(allThreeInside.await(2, TimeUnit.SECONDS));
        assertEquals(2, list.getActiveSearchers());
        assertEquals(1, list.getActiveInserters());
        assertEquals(0, list.getActiveDeleters());

        release.countDown();
        s1.join(2000);
        s2.join(2000);
        ins.join(2000);
        assertTrue(overlapped.get());
        assertEquals(List.of(1, 2), list.toList());
    }

    @Test
    void serializesMultipleInserters() throws Exception {
        ConcurrentLinkedList<Integer> list = new ConcurrentLinkedList<>();
        AtomicInteger concurrentInserts = new AtomicInteger(0);
        AtomicInteger maxInserts = new AtomicInteger(0);
        CountDownLatch done = new CountDownLatch(6);

        for (int i = 0; i < 6; i++) {
            final int val = i;
            new Thread(() -> {
                try {
                    list.insertWithHook(val, () -> {
                        int now = concurrentInserts.incrementAndGet();
                        maxInserts.accumulateAndGet(now, Math::max);
                        try {
                            Thread.sleep(20);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        } finally {
                            concurrentInserts.decrementAndGet();
                        }
                    });
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            }).start();
        }

        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertEquals(1, maxInserts.get());
        assertEquals(6, list.size());
    }

    @Test
    void deleteIsStrictlyExclusive() throws Exception {
        ConcurrentLinkedList<Integer> list = new ConcurrentLinkedList<>();
        list.insert(1);
        list.insert(2);

        CountDownLatch deleteStarted = new CountDownLatch(1);
        CountDownLatch releaseDelete = new CountDownLatch(1);
        AtomicBoolean searchEnteredDuringDelete = new AtomicBoolean(false);
        AtomicBoolean insertEnteredDuringDelete = new AtomicBoolean(false);
        AtomicBoolean deleteActive = new AtomicBoolean(false);

        Thread deleter = new Thread(() -> {
            try {
                assertTrue(list.deleteWithHook(1, () -> {
                    deleteActive.set(true);
                    deleteStarted.countDown();
                    try {
                        releaseDelete.await(2, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        deleteActive.set(false);
                    }
                }));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        deleter.start();
        assertTrue(deleteStarted.await(1, TimeUnit.SECONDS));

        Thread searcher = new Thread(() -> {
            try {
                list.containsWithHook(2, () -> {
                    if (deleteActive.get()) {
                        searchEnteredDuringDelete.set(true);
                    }
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Thread inserter = new Thread(() -> {
            try {
                list.insertWithHook(3, () -> {
                    if (deleteActive.get()) {
                        insertEnteredDuringDelete.set(true);
                    }
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        searcher.start();
        inserter.start();

        Thread.sleep(40);
        assertEquals(1, list.getActiveDeleters());
        assertEquals(0, list.getActiveSearchers());
        assertEquals(0, list.getActiveInserters());

        releaseDelete.countDown();
        deleter.join(2000);
        searcher.join(2000);
        inserter.join(2000);

        assertFalse(searchEnteredDuringDelete.get());
        assertFalse(insertEnteredDuringDelete.get());
        assertEquals(List.of(2, 3), list.toList());
    }
}
