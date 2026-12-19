package com.example.concurrentlinkedlist;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe singly linked list implementing the classic <strong>Searcher–Inserter–Deleter</strong>
 * concurrency contract:
 * <ul>
 *   <li><strong>Searches</strong> run in parallel with other searches <em>and</em> alongside a single inserter.</li>
 *   <li><strong>Inserts</strong> allow only one writer at a time, concurrently with searches.</li>
 *   <li><strong>Deletes</strong> are strictly exclusive (no searches, inserts, or other deletes).</li>
 *   <li>Waiting deleters block new searches and inserts so deleters cannot starve.</li>
 * </ul>
 *
 * <p>Because {@link Node#value} is {@code final} and {@link Node#next}, {@code head}, and {@code tail}
 * are {@code volatile}, concurrent searches safely traverse the list while a single inserter
 * attaches a fully initialized node at the head or tail.
 */
public class ConcurrentLinkedList<T> {

    private static final class Node<T> {
        final T value;
        volatile Node<T> next;

        Node(T value, Node<T> next) {
            this.value = value;
            this.next = next;
        }
    }

    private volatile Node<T> head;
    private volatile Node<T> tail;
    private final AtomicInteger size = new AtomicInteger(0);

    private final ReentrantLock lock = new ReentrantLock();
    private final Condition canEnter = lock.newCondition();

    private int activeSearchers;
    private int activeInserters;
    private int activeDeleters;
    private int waitingDeleters;

    /**
     * Searches the list for {@code value}. May run concurrently with other searches
     * and with one active inserter.
     */
    public boolean contains(T value) throws InterruptedException {
        Objects.requireNonNull(value, "value must not be null");
        return containsWithHook(value, null);
    }

    boolean containsWithHook(T value, Runnable insideHook) throws InterruptedException {
        enterSearch();
        try {
            if (insideHook != null) {
                insideHook.run();
            }
            for (Node<T> curr = head; curr != null; curr = curr.next) {
                if (value.equals(curr.value)) {
                    return true;
                }
            }
            return false;
        } finally {
            exitSearch();
        }
    }

    /**
     * Returns a snapshot of the list elements in order.
     */
    public List<T> toList() throws InterruptedException {
        enterSearch();
        try {
            List<T> result = new ArrayList<>();
            for (Node<T> curr = head; curr != null; curr = curr.next) {
                result.add(curr.value);
            }
            return result;
        } finally {
            exitSearch();
        }
    }

    public int size() {
        return size.get();
    }

    /**
     * Appends {@code value} at the tail. Serialized against other inserts and deletes,
     * but allowed to run concurrently with searches.
     */
    public void insert(T value) throws InterruptedException {
        Objects.requireNonNull(value, "value must not be null");
        insertWithHook(value, null);
    }

    void insertWithHook(T value, Runnable insideHook) throws InterruptedException {
        enterInsert();
        try {
            if (insideHook != null) {
                insideHook.run();
            }
            Node<T> newNode = new Node<>(value, null);
            Node<T> currentTail = tail;
            if (currentTail == null) {
                head = newNode;
                tail = newNode;
            } else {
                currentTail.next = newNode;
                tail = newNode;
            }
            size.incrementAndGet();
        } finally {
            exitInsert();
        }
    }

    /**
     * Prepends {@code value} at the head. Serialized against other inserts and deletes,
     * but allowed to run concurrently with searches.
     */
    public void insertAtHead(T value) throws InterruptedException {
        Objects.requireNonNull(value, "value must not be null");
        enterInsert();
        try {
            Node<T> newNode = new Node<>(value, head);
            head = newNode;
            if (tail == null) {
                tail = newNode;
            }
            size.incrementAndGet();
        } finally {
            exitInsert();
        }
    }

    /**
     * Removes the first occurrence of {@code value}. Runs exclusively with no active
     * searchers, inserters, or other deleters.
     */
    public boolean delete(T value) throws InterruptedException {
        Objects.requireNonNull(value, "value must not be null");
        return deleteWithHook(value, null);
    }

    boolean deleteWithHook(T value, Runnable insideHook) throws InterruptedException {
        enterDelete();
        try {
            if (insideHook != null) {
                insideHook.run();
            }
            Node<T> prev = null;
            Node<T> curr = head;
            while (curr != null) {
                if (value.equals(curr.value)) {
                    Node<T> next = curr.next;
                    if (prev == null) {
                        head = next;
                    } else {
                        prev.next = next;
                    }
                    if (curr == tail) {
                        tail = prev;
                    }
                    size.decrementAndGet();
                    return true;
                }
                prev = curr;
                curr = curr.next;
            }
            return false;
        } finally {
            exitDelete();
        }
    }

    public int getActiveSearchers() {
        lock.lock();
        try {
            return activeSearchers;
        } finally {
            lock.unlock();
        }
    }

    public int getActiveInserters() {
        lock.lock();
        try {
            return activeInserters;
        } finally {
            lock.unlock();
        }
    }

    public int getActiveDeleters() {
        lock.lock();
        try {
            return activeDeleters;
        } finally {
            lock.unlock();
        }
    }

    private void enterSearch() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (activeDeleters > 0 || waitingDeleters > 0) {
                canEnter.await();
            }
            activeSearchers++;
        } finally {
            lock.unlock();
        }
    }

    private void exitSearch() {
        lock.lock();
        try {
            activeSearchers--;
            if (activeSearchers == 0) {
                canEnter.signalAll();
            }
        } finally {
            lock.unlock();
        }
    }

    private void enterInsert() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (activeDeleters > 0 || waitingDeleters > 0 || activeInserters > 0) {
                canEnter.await();
            }
            activeInserters++;
        } finally {
            lock.unlock();
        }
    }

    private void exitInsert() {
        lock.lock();
        try {
            activeInserters--;
            canEnter.signalAll();
        } finally {
            lock.unlock();
        }
    }

    private void enterDelete() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            waitingDeleters++;
            try {
                while (activeDeleters > 0 || activeInserters > 0 || activeSearchers > 0) {
                    canEnter.await();
                }
            } finally {
                waitingDeleters--;
            }
            activeDeleters++;
        } finally {
            lock.unlock();
        }
    }

    private void exitDelete() {
        lock.lock();
        try {
            activeDeleters--;
            canEnter.signalAll();
        } finally {
            lock.unlock();
        }
    }
}
