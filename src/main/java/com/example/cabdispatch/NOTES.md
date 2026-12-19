# Cab Dispatch Sliding Window Notes

![Cab Dispatch Sliding Window — Two Monotonic Deques](./cab-dispatch-infographic.svg)

**Package:** `com.example.cabdispatch`  
**Code:** `CabDispatchWindow.java`  
**Tests:** `src/test/java/com/example/cabdispatch/CabDispatchWindowTest.java`

## Problem
Given wait times (or surge values) for consecutive cab requests, find the longest contiguous subarray where:
`max(window) - min(window) <= maxSpread`

## How to solve it
1. **Use two monotonic deques storing array indices:**
   - `maxDeque`: values decrease from front to back. The front is always the window **maximum**.
   - `minDeque`: values increase from front to back. The front is always the window **minimum**.
   - Store indices (not raw values) so duplicate values are removed accurately.
2. **Slide `right` from `0` to `n - 1`:**
   - Remove smaller/equal indices from the back of `maxDeque`, then add `right`.
   - Remove larger/equal indices from the back of `minDeque`, then add `right`.
3. **Shrink `left` while the window violates the limit:**
   - While `metrics[maxDeque.peekFirst()] - metrics[minDeque.peekFirst()] > maxSpread`:
     - Remove `left` from the front of either deque if it matches.
     - Increment `left`.
   - Cast the subtraction to `long` to avoid integer overflow.
4. **Update the best window `(bestStart, bestEnd, bestLen)`.**

## Complexity
- Time: **O(n)** (each index enters and leaves each deque at most once).
- Space: **O(n)**.
