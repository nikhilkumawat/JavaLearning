# Concurrent Byte-Offset File Store Notes

![Concurrent File Reads & Writes by Byte Offset](./concurrent-file-store-infographic.jpg)

**Package:** `com.example.concurrentfilestore`  
**Code:** `ConcurrentFileStore.java`  
**Tests:** `src/test/java/com/example/concurrentfilestore/ConcurrentFileStoreTest.java`

## Problem
Let multiple threads read and write one file at the same time using byte offsets.
- Parallel reads must return complete, valid bytes.
- Writes to different byte ranges must run in parallel.
- Overlapping reads and writes must not corrupt data or show partial updates.

## How to solve it
1. **Use positional `FileChannel` calls (do not use `seek()`).**
   - `channel.read(buffer, offset)` and `channel.write(buffer, offset)` do not share a file pointer.
   - Loop until `buffer.hasRemaining()` is `false` (for writes) or `read == -1` (for EOF). One OS call can transfer only part of the bytes.
2. **Lock only overlapping byte ranges `[start, end)`.**
   - Two ranges overlap when: `a.start < b.end && b.start < a.end`.
   - **Read:** runs in parallel with other reads and non-overlapping writes. Waits only on overlapping active or waiting writes.
   - **Write:** runs in parallel with non-overlapping reads and writes. Waits on any overlapping active read or write.
   - **Truncate / Close:** takes an exclusive lock on `[0, Long.MAX_VALUE)`.
3. **Prevent writer starvation on hot ranges.**
   - Keep a `waitingWriters` list.
   - A new reader waits if a waiting writer overlaps its byte range.
4. **Check all edge cases.**
   - Reject negative offsets and negative lengths.
   - Use `Math.addExact(offset, length)` to catch `long` overflow.
   - Return an empty array for zero-length reads or reads past EOF.
   - Release every range lock in a `finally` block.

## Common traps
- A `synchronized` wrapper around `RandomAccessFile.seek()` works, but it locks the whole file and stops parallel writes.
- `FileLock` works per OS process, not per thread in the same JVM. Use an in-process range lock for threads.
