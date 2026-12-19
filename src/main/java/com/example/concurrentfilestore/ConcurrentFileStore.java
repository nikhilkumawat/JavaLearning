package com.example.concurrentfilestore;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe concurrent file store supporting positional reads and writes by byte offset.
 *
 * <p>Uses Java NIO {@link FileChannel#read(ByteBuffer, long)} and
 * {@link FileChannel#write(ByteBuffer, long)} (no shared seek pointer) paired with an
 * in-process byte-range lock manager:
 * <ul>
 *   <li>Multiple reads on the same or overlapping ranges run in parallel.</li>
 *   <li>Writes on <strong>non-overlapping</strong> byte ranges run in parallel.</li>
 *   <li>A write excludes overlapping reads and writes so callers never see torn bytes.</li>
 *   <li>Waiting writers block newly arriving overlapping readers to avoid writer starvation.</li>
 * </ul>
 */
public class ConcurrentFileStore implements AutoCloseable {

    private static final class Range {
        final long start;
        final long end;
        final boolean write;

        Range(long start, long end, boolean write) {
            this.start = start;
            this.end = end;
            this.write = write;
        }

        boolean overlaps(long otherStart, long otherEnd) {
            return start < otherEnd && otherStart < end;
        }
    }

    private final FileChannel channel;
    private final ReentrantLock rangeLock = new ReentrantLock();
    private final Condition rangeChanged = rangeLock.newCondition();
    private final List<Range> activeRanges = new ArrayList<>();
    private final List<Range> waitingWriters = new ArrayList<>();
    private volatile boolean closed;

    public ConcurrentFileStore(Path path) throws IOException {
        this(path,
                StandardOpenOption.CREATE,
                StandardOpenOption.READ,
                StandardOpenOption.WRITE);
    }

    public ConcurrentFileStore(Path path, OpenOption... options) throws IOException {
        Objects.requireNonNull(path, "path must not be null");
        this.channel = FileChannel.open(path, options);
    }

    /**
     * Writes all bytes of {@code data} starting at {@code offset}.
     * Handles partial {@link FileChannel} transfers by looping until complete.
     */
    public int write(long offset, byte[] data) throws IOException, InterruptedException {
        Objects.requireNonNull(data, "data must not be null");
        if (offset < 0) {
            throw new IllegalArgumentException("offset must be non-negative, got: " + offset);
        }
        if (data.length == 0) {
            ensureOpen();
            return 0;
        }
        long end = computeEnd(offset, data.length);
        Range lockToken = acquireWrite(offset, end);
        try {
            ensureOpen();
            ByteBuffer buffer = ByteBuffer.wrap(data);
            long pos = offset;
            while (buffer.hasRemaining()) {
                int written = channel.write(buffer, pos);
                pos += written;
            }
            return data.length;
        } finally {
            release(lockToken);
        }
    }

    /**
     * Reads up to {@code length} bytes starting at {@code offset}.
     * Returns fewer bytes (or an empty array) if EOF is reached first.
     */
    public byte[] read(long offset, int length) throws IOException, InterruptedException {
        if (offset < 0) {
            throw new IllegalArgumentException("offset must be non-negative, got: " + offset);
        }
        if (length < 0) {
            throw new IllegalArgumentException("length must be non-negative, got: " + length);
        }
        if (length == 0) {
            ensureOpen();
            return new byte[0];
        }
        long end = computeEnd(offset, length);
        Range lockToken = acquireRead(offset, end);
        try {
            ensureOpen();
            ByteBuffer buffer = ByteBuffer.allocate(length);
            long pos = offset;
            while (buffer.hasRemaining()) {
                int read = channel.read(buffer, pos);
                if (read == -1) {
                    break;
                }
                pos += read;
            }
            int totalRead = buffer.position();
            if (totalRead == length) {
                return buffer.array();
            }
            byte[] slice = new byte[totalRead];
            System.arraycopy(buffer.array(), 0, slice, 0, totalRead);
            return slice;
        } finally {
            release(lockToken);
        }
    }

    /**
     * Truncates the file to {@code newSize} bytes using an exclusive full-file lock.
     */
    public void truncate(long newSize) throws IOException, InterruptedException {
        if (newSize < 0) {
            throw new IllegalArgumentException("newSize must be non-negative, got: " + newSize);
        }
        Range lockToken = acquireWrite(0L, Long.MAX_VALUE);
        try {
            ensureOpen();
            channel.truncate(newSize);
        } finally {
            release(lockToken);
        }
    }

    public long size() throws IOException {
        ensureOpen();
        return channel.size();
    }

    public void flush(boolean metaData) throws IOException {
        ensureOpen();
        channel.force(metaData);
    }

    @Override
    public void close() throws IOException {
        Range lockToken = acquireWriteUninterruptibly(0L, Long.MAX_VALUE);
        try {
            if (!closed) {
                closed = true;
                channel.close();
            }
        } finally {
            release(lockToken);
        }
    }

    private Range acquireRead(long start, long end) throws InterruptedException {
        rangeLock.lockInterruptibly();
        try {
            while (hasOverlappingWriter(start, end) || hasWaitingOverlappingWriter(start, end)) {
                rangeChanged.await();
            }
            Range range = new Range(start, end, false);
            activeRanges.add(range);
            return range;
        } finally {
            rangeLock.unlock();
        }
    }

    private Range acquireWrite(long start, long end) throws InterruptedException {
        rangeLock.lockInterruptibly();
        try {
            Range waiter = new Range(start, end, true);
            waitingWriters.add(waiter);
            try {
                while (hasAnyOverlap(start, end)) {
                    rangeChanged.await();
                }
            } finally {
                waitingWriters.remove(waiter);
                rangeChanged.signalAll();
            }
            Range range = new Range(start, end, true);
            activeRanges.add(range);
            return range;
        } finally {
            rangeLock.unlock();
        }
    }

    private Range acquireWriteUninterruptibly(long start, long end) {
        rangeLock.lock();
        try {
            Range waiter = new Range(start, end, true);
            waitingWriters.add(waiter);
            try {
                while (hasAnyOverlap(start, end)) {
                    rangeChanged.awaitUninterruptibly();
                }
            } finally {
                waitingWriters.remove(waiter);
            }
            Range range = new Range(start, end, true);
            activeRanges.add(range);
            return range;
        } finally {
            rangeLock.unlock();
        }
    }

    private void release(Range range) {
        rangeLock.lock();
        try {
            activeRanges.remove(range);
            rangeChanged.signalAll();
        } finally {
            rangeLock.unlock();
        }
    }

    private boolean hasOverlappingWriter(long start, long end) {
        for (Range active : activeRanges) {
            if (active.write && active.overlaps(start, end)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasWaitingOverlappingWriter(long start, long end) {
        for (Range waiter : waitingWriters) {
            if (waiter.overlaps(start, end)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyOverlap(long start, long end) {
        for (Range active : activeRanges) {
            if (active.overlaps(start, end)) {
                return true;
            }
        }
        return false;
    }

    private void ensureOpen() throws IOException {
        if (closed) {
            throw new IOException("ConcurrentFileStore is closed");
        }
    }

    private static long computeEnd(long offset, int length) {
        try {
            return Math.addExact(offset, length);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(
                    "Range overflows long: offset=" + offset + ", length=" + length, e);
        }
    }
}
