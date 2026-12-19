# Bounded Blocking Queue Notes

![Bounded Blocking Queue — Circular Buffer Pattern](./bounded-blocking-queue-infographic.jpg)

**Package:** `com.example.boundedqueue`  
**Code:** `BoundedBlockingQueue.java`  
**Tests:** `src/test/java/com/example/boundedqueue/BoundedBlockingQueueTest.java`

## Problem
Build a fixed-size, thread-safe FIFO queue for multiple producer and consumer threads.
- If the queue is full, producers wait until a consumer removes an item.
- If the queue is empty, consumers wait until a producer adds an item.

## How to solve it
1. **Use a circular array (`Object[] buffer`).**
   - Keep `head` (next read index), `tail` (next write index), and `count`.
   - Wrap indices with `% buffer.length`. Do not shift elements when you remove an item.
   - Track `count` separately. When `head == tail`, the queue can be either empty or full.
2. **Use one `ReentrantLock` and two `Condition` queues.**
   - `notFull`: producers wait here when `count == buffer.length`.
   - `notEmpty`: consumers wait here when `count == 0`.
   - Signal `notEmpty` after you add an item.
   - Signal `notFull` after you remove an item.
3. **Always wait inside a `while` loop. Do not use `if`.**
   ```java
   while (count == 0) {
       notEmpty.await();
   }
   ```
   A thread can wake up without a signal, or another thread can take the item first.
4. **Set removed slots to `null`.**
   This drops old object references and stops memory leaks.
5. **Support thread interrupts.**
   Use `lock.lockInterruptibly()` in blocking methods (`put`, `take`, and timed `offer`/`poll`).
6. **Keep `drainTo()` safe if an exception occurs.**
   - Call `target.add(item)` before you update `head` and `count`.
   - Call `notFull.signalAll()` in `finally` if you moved at least one item.
7. **Handle wrap-around in `removeAt()`.**
   - If you remove the item at `head`, move `head` forward by one.
   - Otherwise, shift items forward around the ring until `next == tail`. Set the last slot to `null` and move `tail` back by one.

## Time and space complexity
- `put`, `offer`, `take`, `poll`, `peek`: **O(1)**
- `remove(item)`: **O(n)**
- `drainTo`, `clear`: **O(n)**
- Space: **O(capacity)**
