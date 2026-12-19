package com.example.concurrentfilestore;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class ConcurrentFileStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void supportsPositionalReadWriteAndEofHandling() throws Exception {
        Path file = tempDir.resolve("data.bin");
        try (ConcurrentFileStore store = new ConcurrentFileStore(file)) {
            assertEquals(0, store.read(0, 16).length);

            byte[] hello = "HELLO".getBytes(StandardCharsets.UTF_8);
            byte[] world = "WORLD".getBytes(StandardCharsets.UTF_8);
            assertEquals(5, store.write(0, hello));
            assertEquals(5, store.write(10, world));

            assertEquals("HELLO", new String(store.read(0, 5), StandardCharsets.UTF_8));
            assertEquals("WORLD", new String(store.read(10, 20), StandardCharsets.UTF_8));
            assertEquals(0, store.read(100, 10).length);
            assertEquals(15, store.size());

            store.truncate(5);
            assertEquals(5, store.size());
            assertEquals("HELLO", new String(store.read(0, 10), StandardCharsets.UTF_8));
            store.flush(true);
        }
    }

    @Test
    void rejectsInvalidArgumentsAndOverflow() throws Exception {
        Path file = tempDir.resolve("invalid.bin");
        try (ConcurrentFileStore store = new ConcurrentFileStore(file)) {
            assertThrows(IllegalArgumentException.class, () -> store.write(-1, new byte[]{1}));
            assertThrows(IllegalArgumentException.class, () -> store.read(-1, 4));
            assertThrows(IllegalArgumentException.class, () -> store.read(0, -5));
            assertThrows(IllegalArgumentException.class, () -> store.read(Long.MAX_VALUE - 2, 10));
            assertThrows(IllegalArgumentException.class, () -> store.truncate(-1));
        }
    }

    @Test
    void concurrentNonOverlappingWritesPreserveAllBytes() throws Exception {
        Path file = tempDir.resolve("parallel-writes.bin");
        int writers = 8;
        int chunkSize = 256;

        try (ConcurrentFileStore store = new ConcurrentFileStore(file)) {
            CountDownLatch done = new CountDownLatch(writers);
            AtomicBoolean failed = new AtomicBoolean(false);

            for (int w = 0; w < writers; w++) {
                final int id = w;
                new Thread(() -> {
                    try {
                        byte[] payload = new byte[chunkSize];
                        Arrays.fill(payload, (byte) ('A' + id));
                        store.write((long) id * chunkSize, payload);
                    } catch (Exception e) {
                        failed.set(true);
                    } finally {
                        done.countDown();
                    }
                }).start();
            }

            assertTrue(done.await(5, TimeUnit.SECONDS));
            assertFalse(failed.get());
            assertEquals((long) writers * chunkSize, store.size());

            for (int w = 0; w < writers; w++) {
                byte[] expected = new byte[chunkSize];
                Arrays.fill(expected, (byte) ('A' + w));
                byte[] actual = store.read((long) w * chunkSize, chunkSize);
                assertArrayEquals(expected, actual);
            }
        }
    }

    @Test
    void overlappingReadsAndWritesNeverObserveTornData() throws Exception {
        Path file = tempDir.resolve("no-tear.bin");
        int blockSize = 512;
        byte[] patternA = new byte[blockSize];
        byte[] patternB = new byte[blockSize];
        Arrays.fill(patternA, (byte) 0x11);
        Arrays.fill(patternB, (byte) 0x22);

        try (ConcurrentFileStore store = new ConcurrentFileStore(file)) {
            store.write(0, patternA);

            AtomicBoolean tornRead = new AtomicBoolean(false);
            AtomicBoolean error = new AtomicBoolean(false);
            CountDownLatch done = new CountDownLatch(4);

            for (int w = 0; w < 2; w++) {
                final byte[] mine = (w == 0) ? patternA : patternB;
                new Thread(() -> {
                    try {
                        for (int i = 0; i < 40; i++) {
                            store.write(0, mine);
                        }
                    } catch (Exception e) {
                        error.set(true);
                    } finally {
                        done.countDown();
                    }
                }).start();
            }

            for (int r = 0; r < 2; r++) {
                new Thread(() -> {
                    try {
                        for (int i = 0; i < 40; i++) {
                            byte[] data = store.read(0, blockSize);
                            if (!Arrays.equals(data, patternA) && !Arrays.equals(data, patternB)) {
                                tornRead.set(true);
                            }
                        }
                    } catch (Exception e) {
                        error.set(true);
                    } finally {
                        done.countDown();
                    }
                }).start();
            }

            assertTrue(done.await(10, TimeUnit.SECONDS));
            assertFalse(error.get());
            assertFalse(tornRead.get(), "Overlapping reads must never see a partially overwritten block");
        }
    }
}
