# Concurrent Linked List Notes

![Concurrent Linked List — 3-Role Access Control](./concurrent-linked-list-infographic.jpg)

**Package:** `com.example.concurrentlinkedlist`  
**Code:** `ConcurrentLinkedList.java`  
**Tests:** `src/test/java/com/example/concurrentlinkedlist/ConcurrentLinkedListTest.java`

## Problem
Build a thread-safe linked list with three access rules:
- **Searches (`contains`, `toList`):** multiple searches run in parallel.
- **Inserts (`insert`, `insertAtHead`):** only **one** inserter runs at a time, and it can run alongside searches.
- **Deletes (`delete`):** only **one** delete runs at a time, with no searches and no inserts.

## How to solve it
1. **Track role counters under one `ReentrantLock` and one `Condition`.**
   Keep `activeSearchers`, `activeInserters`, `activeDeleters`, and `waitingDeleters`.
   - **Search waits while:** `activeDeleters > 0 || waitingDeleters > 0`
   - **Insert waits while:** `activeDeleters > 0 || waitingDeleters > 0 || activeInserters > 0`
   - **Delete waits while:** `activeDeleters > 0 || activeInserters > 0 || activeSearchers > 0`
2. **Prevent deleter starvation.**
   - Add `1` to `waitingDeleters` before the wait loop in `enterDelete()`.
   - Subtract `1` in `finally` after the wait ends.
   - New searches and inserts pause while `waitingDeleters > 0`, so waiting deletes run next.
3. **Keep reads safe during a concurrent insert.**
   - Mark `Node.value` as `final`.
   - Mark `Node.next`, `head`, and `tail` as `volatile`.
   - Build the full `new Node<>(value, null)` before you link it to `tail.next`.
   - For head insert, set `newNode.next = head` before you set `head = newNode`.
   - A concurrent reader either stops before the new node or reads the complete node safely.
4. **Run `delete()` with full exclusivity.**
   No reader or inserter runs during `delete()`, so you can unlink a node and update `head` or `tail` safely.

## Time complexity
- `insert`, `insertAtHead`: **O(1)**
- `contains`, `delete`, `toList`: **O(n)**
- `size`: **O(1)** (`AtomicInteger`)
