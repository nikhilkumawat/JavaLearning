# Streaming Median Notes

![Streaming Median — Exact Two-Heap vs O(1) P² Algorithm](./streaming-median-infographic.jpg)

**Package:** `com.example.streamingmedian`  
**Code:** `ExactStreamingMedian.java`, `ApproximateStreamingMedian.java`  
**Tests:** `src/test/java/com/example/streamingmedian/StreamingMedianTest.java`

## Problem
Compute the median of a continuous number stream:
1. First, compute the **exact** running median.
2. Then, compute an **approximate** median in **O(1) time and O(1) space**.

## Part 1: Exact median (`ExactStreamingMedian`)
1. **Split the stream into two heaps.**
   - `maxHeap` stores the lower half (largest value on top).
   - `minHeap` stores the upper half (smallest value on top).
2. **Keep the two heaps balanced.**
   `maxHeap.size()` must equal `minHeap.size()` or `minHeap.size() + 1`.
3. **Read the median in O(1).**
   - Odd count: return `maxHeap.peek()`.
   - Even count: return `(maxHeap.peek() + minHeap.peek()) / 2.0`.
- Time: `add()` **O(log n)**, `getMedian()` **O(1)**. Space: **O(n)**.

## Part 2: Approximate median in O(1) time and space (`ApproximateStreamingMedian`)
Uses the **P² (Jain & Chlamtac)** 5-marker algorithm.
1. **Store only 5 fixed markers** (constant memory): `min`, `p25`, `p50 (median)`, `p75`, and `max`.
   - `q[0..4]`: marker heights
   - `n[0..4]`: actual 1-based positions
   - `np[0..4]`: desired positions (`+0, +0.25, +0.5, +0.75, +1.0` per sample)
2. **Sort the first 5 samples once.**
3. **For each new value `x`:**
   - Update `q[0]` or `q[4]` if `x` is a new extreme.
   - Shift `n[k+1..4]` by `+1` and advance `np[i] += dn[i]`.
   - Adjust interior markers `i = 1..3` with parabolic interpolation.
   - If the new height breaks marker order, fall back to a linear step.
4. **Return `q[2]` as the median estimate.**
- Time: `add()` **O(1)**, `getMedian()` **O(1)**. Space: **O(1)**.

## Trade-off
- Use **two heaps** when you need exact answers and memory fits the stream.
- Use **P²** when streams are huge and a small estimation error is acceptable.
