package com.example.teamarena;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Starvation-free shared arena that allows players from only <strong>one team</strong>
 * inside at a time, up to {@code capacity} players (default: 10).
 *
 * <p>Uses a strict FIFO ticket queue with per-waiter {@link Condition} objects:
 * <ul>
 *   <li>A waiting player from another team prevents newly arriving players of the
 *       current team from cutting ahead, eliminating starvation.</li>
 *   <li>When the arena becomes eligible for the team at the head of the queue,
 *       consecutive waiters from that same team wake in a cascade so the arena
 *       fills up to {@code capacity} in parallel.</li>
 * </ul>
 */
public class SharedArena {

    private static final class WaitingTicket {
        final String team;
        final Condition condition;

        WaitingTicket(String team, Condition condition) {
            this.team = team;
            this.condition = condition;
        }
    }

    private final int capacity;
    private final ReentrantLock lock = new ReentrantLock();
    private final Deque<WaitingTicket> waitQueue = new ArrayDeque<>();

    private String activeTeam;
    private int insideCount;

    public SharedArena() {
        this(10);
    }

    public SharedArena(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive, got: " + capacity);
        }
        this.capacity = capacity;
    }

    /**
     * Enters the arena for the specified team, waiting in strict FIFO order if another
     * team occupies the arena or capacity is reached.
     */
    public void enter(String team) throws InterruptedException {
        validateTeam(team);
        lock.lockInterruptibly();
        try {
            if (waitQueue.isEmpty() && canEnterLocked(team)) {
                admitLocked(team);
                return;
            }
            WaitingTicket ticket = new WaitingTicket(team, lock.newCondition());
            waitQueue.addLast(ticket);
            try {
                while (!(waitQueue.peekFirst() == ticket && canEnterLocked(team))) {
                    ticket.condition.await();
                }
                waitQueue.removeFirst();
                admitLocked(team);
                signalHeadIfEligibleLocked();
            } catch (InterruptedException e) {
                removeTicketLocked(ticket);
                throw e;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Attempts to enter the arena within the given timeout.
     *
     * @return {@code true} if the player entered; {@code false} if the timeout elapsed
     */
    public boolean enter(String team, long timeout, TimeUnit unit) throws InterruptedException {
        validateTeam(team);
        Objects.requireNonNull(unit, "unit must not be null");
        long nanos = unit.toNanos(timeout);
        lock.lockInterruptibly();
        try {
            if (waitQueue.isEmpty() && canEnterLocked(team)) {
                admitLocked(team);
                return true;
            }
            if (nanos <= 0L) {
                return false;
            }
            WaitingTicket ticket = new WaitingTicket(team, lock.newCondition());
            waitQueue.addLast(ticket);
            try {
                while (!(waitQueue.peekFirst() == ticket && canEnterLocked(team))) {
                    if (nanos <= 0L) {
                        removeTicketLocked(ticket);
                        return false;
                    }
                    nanos = ticket.condition.awaitNanos(nanos);
                }
                waitQueue.removeFirst();
                admitLocked(team);
                signalHeadIfEligibleLocked();
                return true;
            } catch (InterruptedException e) {
                removeTicketLocked(ticket);
                throw e;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Leaves the arena for the specified team and wakes the next eligible waiter(s).
     */
    public void leave(String team) {
        validateTeam(team);
        lock.lock();
        try {
            if (insideCount == 0 || !team.equals(activeTeam)) {
                throw new IllegalStateException(
                        "Cannot leave for team '" + team + "' (activeTeam=" + activeTeam
                                + ", insideCount=" + insideCount + ")");
            }
            insideCount--;
            if (insideCount == 0) {
                activeTeam = null;
            }
            signalHeadIfEligibleLocked();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Enters the arena for {@code team}, runs {@code action}, and always leaves in {@code finally}.
     */
    public void withArena(String team, Runnable action) throws InterruptedException {
        Objects.requireNonNull(action, "action must not be null");
        enter(team);
        try {
            action.run();
        } finally {
            leave(team);
        }
    }

    public int getCapacity() {
        return capacity;
    }

    public int getInsideCount() {
        lock.lock();
        try {
            return insideCount;
        } finally {
            lock.unlock();
        }
    }

    public String getActiveTeam() {
        lock.lock();
        try {
            return activeTeam;
        } finally {
            lock.unlock();
        }
    }

    public int getWaitingCount() {
        lock.lock();
        try {
            return waitQueue.size();
        } finally {
            lock.unlock();
        }
    }

    private boolean canEnterLocked(String team) {
        return insideCount < capacity && (activeTeam == null || activeTeam.equals(team));
    }

    private void admitLocked(String team) {
        if (activeTeam == null) {
            activeTeam = team;
        }
        insideCount++;
    }

    private void signalHeadIfEligibleLocked() {
        WaitingTicket next = waitQueue.peekFirst();
        if (next != null && canEnterLocked(next.team)) {
            next.condition.signal();
        }
    }

    private void removeTicketLocked(WaitingTicket ticket) {
        boolean wasHead = (waitQueue.peekFirst() == ticket);
        waitQueue.remove(ticket);
        if (wasHead) {
            signalHeadIfEligibleLocked();
        }
    }

    private static void validateTeam(String team) {
        if (team == null || team.isBlank()) {
            throw new IllegalArgumentException("team must not be null or blank");
        }
    }
}
