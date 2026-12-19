package com.example.teamarena;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class SharedArenaTest {

    @Test
    void defaultsToCapacityTenAndValidatesArguments() {
        SharedArena arena = new SharedArena();
        assertEquals(10, arena.getCapacity());
        assertThrows(IllegalArgumentException.class, () -> new SharedArena(0));
        assertThrows(IllegalArgumentException.class, () -> arena.enter(" "));
        assertThrows(IllegalStateException.class, () -> arena.leave("RED"));
    }

    @Test
    void allowsUpToTenPlayersOfSameTeamSimultaneously() throws Exception {
        SharedArena arena = new SharedArena(10);
        int players = 12;
        AtomicInteger inside = new AtomicInteger(0);
        AtomicInteger peak = new AtomicInteger(0);
        CountDownLatch firstTenInside = new CountDownLatch(10);
        CountDownLatch releaseFirstTen = new CountDownLatch(1);
        CountDownLatch allDone = new CountDownLatch(players);

        for (int i = 0; i < players; i++) {
            new Thread(() -> {
                try {
                    arena.withArena("RED", () -> {
                        int now = inside.incrementAndGet();
                        peak.accumulateAndGet(now, Math::max);
                        firstTenInside.countDown();
                        try {
                            releaseFirstTen.await(2, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        } finally {
                            inside.decrementAndGet();
                        }
                    });
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    allDone.countDown();
                }
            }).start();
        }

        assertTrue(firstTenInside.await(2, TimeUnit.SECONDS));
        Thread.sleep(40);
        assertEquals(10, arena.getInsideCount());
        assertEquals(2, arena.getWaitingCount());
        assertEquals("RED", arena.getActiveTeam());

        releaseFirstTen.countDown();
        assertTrue(allDone.await(5, TimeUnit.SECONDS));
        assertEquals(10, peak.get());
        assertEquals(0, arena.getInsideCount());
        assertNull(arena.getActiveTeam());
    }

    @Test
    void neverMixesTeamsAndPreventsStarvation() throws Exception {
        SharedArena arena = new SharedArena(10);
        AtomicReference<String> violation = new AtomicReference<>();
        List<String> enterOrder = Collections.synchronizedList(new ArrayList<>());

        CountDownLatch red1Inside = new CountDownLatch(1);
        CountDownLatch releaseRed1 = new CountDownLatch(1);
        CountDownLatch blueEntered = new CountDownLatch(1);
        CountDownLatch red2Finished = new CountDownLatch(1);

        Thread red1 = new Thread(() -> {
            try {
                arena.withArena("RED", () -> {
                    enterOrder.add("RED-1");
                    red1Inside.countDown();
                    awaitQuietly(releaseRed1);
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        Thread blue1 = new Thread(() -> {
            try {
                arena.withArena("BLUE", () -> {
                    if ("RED".equals(arena.getActiveTeam())) {
                        violation.set("Team mixed!");
                    }
                    enterOrder.add("BLUE-1");
                    blueEntered.countDown();
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        Thread red2 = new Thread(() -> {
            try {
                arena.withArena("RED", () -> enterOrder.add("RED-2"));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                red2Finished.countDown();
            }
        });

        red1.start();
        assertTrue(red1Inside.await(1, TimeUnit.SECONDS));

        // BLUE arrives while RED-1 is still inside (only 1 of 10 slots used).
        blue1.start();
        while (arena.getWaitingCount() < 1) {
            Thread.yield();
        }

        // RED-2 arrives AFTER BLUE-1; FIFO fairness must stop RED-2 from cutting ahead.
        red2.start();
        while (arena.getWaitingCount() < 2) {
            Thread.yield();
        }

        releaseRed1.countDown();
        assertTrue(blueEntered.await(2, TimeUnit.SECONDS));
        assertTrue(red2Finished.await(2, TimeUnit.SECONDS));
        assertNull(violation.get());
        assertEquals(List.of("RED-1", "BLUE-1", "RED-2"), enterOrder);
    }

    @Test
    void timeoutAndInterruptRemoveTicketWithoutStallingNextWaiter() throws Exception {
        SharedArena arena = new SharedArena(1);
        CountDownLatch holderInside = new CountDownLatch(1);
        CountDownLatch releaseHolder = new CountDownLatch(1);

        Thread holder = new Thread(() -> {
            try {
                arena.withArena("RED", () -> {
                    holderInside.countDown();
                    awaitQuietly(releaseHolder);
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        holder.start();
        assertTrue(holderInside.await(1, TimeUnit.SECONDS));

        // Timeout case
        assertFalse(arena.enter("BLUE", 40, TimeUnit.MILLISECONDS));

        // Interrupted head waiter case
        AtomicBoolean interrupted = new AtomicBoolean(false);
        Thread doomedWaiter = new Thread(() -> {
            try {
                arena.enter("BLUE");
            } catch (InterruptedException e) {
                interrupted.set(true);
            }
        });
        doomedWaiter.start();
        while (arena.getWaitingCount() < 1) {
            Thread.yield();
        }

        CountDownLatch greenEntered = new CountDownLatch(1);
        Thread nextWaiter = new Thread(() -> {
            try {
                arena.withArena("GREEN", greenEntered::countDown);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        nextWaiter.start();
        while (arena.getWaitingCount() < 2) {
            Thread.yield();
        }

        doomedWaiter.interrupt();
        doomedWaiter.join(2000);
        assertTrue(interrupted.get());

        releaseHolder.countDown();
        assertTrue(greenEntered.await(2, TimeUnit.SECONDS));
        assertEquals(0, arena.getInsideCount());
        assertEquals(0, arena.getWaitingCount());
    }

    @Test
    void multiTeamStressTestNeverViolatesTeamOrCapacityInvariants() throws Exception {
        SharedArena arena = new SharedArena(10);
        String[] teams = {"RED", "BLUE", "GREEN"};
        int perTeam = 20;
        AtomicInteger redCount = new AtomicInteger(0);
        AtomicInteger blueCount = new AtomicInteger(0);
        AtomicInteger greenCount = new AtomicInteger(0);
        AtomicBoolean invariantBroken = new AtomicBoolean(false);
        CountDownLatch done = new CountDownLatch(teams.length * perTeam);

        final Object obsLock = new Object();
        for (String team : teams) {
            AtomicInteger own = switch (team) {
                case "RED" -> redCount;
                case "BLUE" -> blueCount;
                default -> greenCount;
            };
            for (int i = 0; i < perTeam; i++) {
                new Thread(() -> {
                    try {
                        arena.withArena(team, () -> {
                            synchronized (obsLock) {
                                int mine = own.incrementAndGet();
                                int total = redCount.get() + blueCount.get() + greenCount.get();
                                if (mine != total || total > 10) {
                                    invariantBroken.set(true);
                                }
                            }
                            try {
                                Thread.sleep(2);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            } finally {
                                synchronized (obsLock) {
                                    own.decrementAndGet();
                                }
                            }
                        });
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                }).start();
            }
        }

        assertTrue(done.await(15, TimeUnit.SECONDS));
        assertFalse(invariantBroken.get());
        assertEquals(0, arena.getInsideCount());
        assertNull(arena.getActiveTeam());
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
