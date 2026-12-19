# Shared Team Arena Notes

![Shared Team Arena — Capacity 10, No Starvation](./shared-arena-infographic.jpg)

**Package:** `com.example.teamarena`  
**Code:** `SharedArena.java`  
**Tests:** `src/test/java/com/example/teamarena/SharedArenaTest.java`

## Problem
Control access to a shared arena with three rules:
- Only players from **one team** can be inside at a time.
- Up to **10 players** (configurable `capacity`) from that team can be inside at the same time.
- **No team can starve:** continuous arrivals from the active team must not block another team forever.

## How to solve it
1. **Track `activeTeam` and `insideCount` under one `ReentrantLock`.**
2. **Use a FIFO ticket queue (`Deque<WaitingTicket>`).**
   - Give each waiting player its own `Condition` object.
   - Let a player enter only when all three checks are true:
     `waitQueue.peekFirst() == ticket && insideCount < capacity && (activeTeam == null || activeTeam.equals(team))`
   - New arrivals stand at the back of the queue. If a `BLUE` player waits at the head, later `RED` players cannot jump ahead.
3. **Wake consecutive same-team players together.**
   - When a player enters or leaves, call `signalHeadIfEligibleLocked()`.
   - If the next head ticket matches `activeTeam` and `insideCount < capacity`, signal it right away.
   - The arena fills up to 10 in parallel until it hits capacity or a different team.
4. **Clean up tickets on timeout or interrupt.**
   - Remove the ticket from `waitQueue` when a wait times out or throws `InterruptedException`.
   - If that ticket was at the head, signal the new head so the next player does not wait forever.
5. **Skip queue allocation on the fast path.**
   - If `waitQueue.isEmpty()` and `canEnterLocked(team)` is true, admit the player directly without creating a `Condition`.

## Common traps
- Do not use one shared `Condition` with `signal()`. It can wake the wrong team and cause a deadlock.
- Always pair `enter()` with `leave()` in a `try / finally` block. Use `withArena(team, action)` to do this safely.
