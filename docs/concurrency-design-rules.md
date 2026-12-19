# Golden Concurrency Design Rules

![6 Golden Concurrency Design Rules](./concurrency-design-rules-infographic.jpg)

These six rules apply across all packages in this project:

1. **Wait in a `while` loop, not an `if` statement.**  
   A thread can wake up without a signal, or another thread can change the state first.
2. **Unlock in a `finally` block.**  
   An exception must never leave a lock held forever.
3. **Lock multiple locks in one fixed order.**  
   For example, always lock `mainLock` before `taskQueue.lock`. A reversed order can cause a deadlock.
4. **Do not block a worker thread on its own queue.**  
   If all workers wait to add child jobs into a full queue that only they drain, the pool deadlocks. Keep extra work outside the pool queue and bound `inFlight <= poolSize`.
5. **Release internal locks before external calls.**  
   Do not hold state locks when you call `pool.execute(...)` or user callbacks. Short lock scopes prevent lock conflicts.
6. **Check lifecycle state after every wait.**  
   Always re-check `RUNNING`, `SHUTDOWN`, `STOP`, or `TERMINATED` so tasks do not remain stuck after workers exit.
