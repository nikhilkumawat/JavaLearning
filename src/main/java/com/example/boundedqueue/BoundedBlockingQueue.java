package com.example.boundedqueue;

import java.util.Collection;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * A thread-safe, bounded FIFO blocking queue backed by a circular array buffer
 * and guarded by a {@link ReentrantLock} with separate {@code notFull} and
 * {@code notEmpty} conditions.
 *
 * @param <T> the type of elements held in this queue
 */
public class BoundedBlockingQueue<T> {

    private final Object[] buffer;
    private int head;
    private int tail;
    private int count;

    private final ReentrantLock lock;
    private final Condition notFull;
    private final Condition notEmpty;

    public BoundedBlockingQueue(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive, got: " + capacity);
        }
        this.buffer = new Object[capacity];
        this.lock = new ReentrantLock();
        this.notFull = lock.newCondition();
        this.notEmpty = lock.newCondition();
    }

    /**
     * Inserts the specified element at the tail of this queue, waiting if necessary
     * for space to become available.
     */
    public void put(T item) throws InterruptedException {
        Objects.requireNonNull(item, "item must not be null");
        lock.lockInterruptibly();
        try {
            while (count == buffer.length) {
                notFull.await();
            }
            enqueue(item);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Inserts the specified element at the tail of this queue if it is possible
     * to do so immediately without exceeding capacity.
     */
    public boolean offer(T item) {
        Objects.requireNonNull(item, "item must not be null");
        lock.lock();
        try {
            if (count == buffer.length) {
                return false;
            }
            enqueue(item);
            return true;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Inserts the specified element at the tail of this queue, waiting up to the
     * specified wait time if necessary for space to become available.
     */
    public boolean offer(T item, long timeout, TimeUnit unit) throws InterruptedException {
        Objects.requireNonNull(item, "item must not be null");
        Objects.requireNonNull(unit, "unit must not be null");
        long nanos = unit.toNanos(timeout);
        lock.lockInterruptibly();
        try {
            while (count == buffer.length) {
                if (nanos <= 0L) {
                    return false;
                }
                nanos = notFull.awaitNanos(nanos);
            }
            enqueue(item);
            return true;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Retrieves and removes the head of this queue, waiting if necessary until
     * an element becomes available.
     */
    public T take() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (count == 0) {
                notEmpty.await();
            }
            return dequeue();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Retrieves and removes the head of this queue, or returns {@code null}
     * if this queue is empty.
     */
    public T poll() {
        lock.lock();
        try {
            if (count == 0) {
                return null;
            }
            return dequeue();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Retrieves and removes the head of this queue, waiting up to the specified
     * wait time if necessary for an element to become available.
     */
    public T poll(long timeout, TimeUnit unit) throws InterruptedException {
        Objects.requireNonNull(unit, "unit must not be null");
        long nanos = unit.toNanos(timeout);
        lock.lockInterruptibly();
        try {
            while (count == 0) {
                if (nanos <= 0L) {
                    return null;
                }
                nanos = notEmpty.awaitNanos(nanos);
            }
            return dequeue();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Retrieves, but does not remove, the head of this queue, or returns {@code null}
     * if this queue is empty.
     */
    public T peek() {
        lock.lock();
        try {
            if (count == 0) {
                return null;
            }
            @SuppressWarnings("unchecked")
            T item = (T) buffer[head];
            return item;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Removes a single instance of the specified element from this queue, if present.
     */
    public boolean remove(Object item) {
        if (item == null) {
            return false;
        }
        lock.lock();
        try {
            if (count == 0) {
                return false;
            }
            int idx = head;
            for (int i = 0; i < count; i++) {
                if (item.equals(buffer[idx])) {
                    removeAt(idx);
                    return true;
                }
                idx = (idx + 1) % buffer.length;
            }
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Removes all available elements from this queue and adds them to the given collection.
     */
    public int drainTo(Collection<? super T> target) {
        Objects.requireNonNull(target, "target must not be null");
        lock.lock();
        try {
            int drained = 0;
            try {
                while (count > 0) {
                    @SuppressWarnings("unchecked")
                    T item = (T) buffer[head];
                    target.add(item);
                    buffer[head] = null;
                    head = (head + 1) % buffer.length;
                    count--;
                    drained++;
                }
            } finally {
                if (drained > 0) {
                    if (count == 0) {
                        head = 0;
                        tail = 0;
                    }
                    notFull.signalAll();
                }
            }
            return drained;
        } finally {
            lock.unlock();
        }
    }

    public void clear() {
        lock.lock();
        try {
            int cleared = count;
            for (int i = 0; i < cleared; i++) {
                int idx = (head + i) % buffer.length;
                buffer[idx] = null;
            }
            head = 0;
            tail = 0;
            count = 0;
            if (cleared > 0) {
                notFull.signalAll();
            }
        } finally {
            lock.unlock();
        }
    }

    public int size() {
        lock.lock();
        try {
            return count;
        } finally {
            lock.unlock();
        }
    }

    public int capacity() {
        return buffer.length;
    }

    public int remainingCapacity() {
        lock.lock();
        try {
            return buffer.length - count;
        } finally {
            lock.unlock();
        }
    }

    public boolean isEmpty() {
        lock.lock();
        try {
            return count == 0;
        } finally {
            lock.unlock();
        }
    }

    public boolean isFull() {
        lock.lock();
        try {
            return count == buffer.length;
        } finally {
            lock.unlock();
        }
    }

    private void enqueue(T item) {
        buffer[tail] = item;
        tail = (tail + 1) % buffer.length;
        count++;
        notEmpty.signal();
    }

    private T dequeue() {
        @SuppressWarnings("unchecked")
        T item = (T) buffer[head];
        buffer[head] = null;
        head = (head + 1) % buffer.length;
        count--;
        notFull.signal();
        return item;
    }

    private void removeAt(int removeIndex) {
        if (removeIndex == head) {
            buffer[head] = null;
            head = (head + 1) % buffer.length;
        } else {
            int cur = removeIndex;
            while (true) {
                int next = (cur + 1) % buffer.length;
                if (next == tail) {
                    buffer[cur] = null;
                    tail = cur;
                    break;
                }
                buffer[cur] = buffer[next];
                cur = next;
            }
        }
        count--;
        notFull.signal();
    }
}
