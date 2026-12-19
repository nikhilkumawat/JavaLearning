# Pull-Based Message Queue Notes

![Pull-Based Message Queue — Offset Log & Consumer Groups](./pull-queue-infographic.svg)

**Package:** `com.example.pullqueue`  
**Code:** `PullMessageQueue.java`  
**Tests:** `src/test/java/com/example/pullqueue/PullMessageQueueTest.java`

## Problem
Build a thread-safe, in-memory **pull-based** message queue supporting multiple publishers and multiple consumers.

## How to solve it
1. **Store each topic as an append-only log (`List<Message>`).**
   - Each message gets a monotonic `offset` (`0, 1, 2, ...`).
   - Publishers append under the topic lock and call `messageAvailable.signalAll()`.
2. **Track one `GroupCursor` per `(topic, consumerGroup)`.**
   - Different consumer groups read **all** messages independently.
   - Consumers inside the **same** group share one cursor, so each message goes to only one consumer in that group (competing consumers).
3. **Support pull operations.**
   - `pull(topic, group)`: returns immediately (`Optional.empty()` if caught up).
   - `pull(topic, group, timeout, unit)`: waits on `Condition` until a message arrives or timeout ends.
   - `pullBatch(topic, group, maxMessages)`: pulls up to `maxMessages` in order.
4. **Support offset control.**
   - `ack(topic, group, offset)`: records progress (`lastAckedOffset`).
   - `seek(topic, group, offset)`: moves cursor to replay or skip messages.
5. **Lock per topic, not globally.**
   - `registryLock` guards topic lookup/creation.
   - Each `TopicLog` has its own `ReentrantLock` and `Condition`, so busy topics do not block other topics.

## Complexity
- `publish`, `pull`, `ack`, `seek`: **O(1)** per message.
- `pullBatch`: **O(k)** where `k` is the batch size.
