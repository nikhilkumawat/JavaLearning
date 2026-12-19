# Algorithmic Coding Rounds Playbook (Rippling SDE-2)

![Algorithmic Coding Rounds Playbook](./algorithm-rounds-infographic.svg)

**Package:** `com.example.algorithmrounds`  
**Code:** `OptimalPatterns.java`  
**Tests:** `src/test/java/com/example/algorithmrounds/OptimalPatternsTest.java`

## Problem
Pass three LeetCode rounds judged on **optimal time/space complexity**, **clean code**, and **complete execution**.

## Round execution checklist
1. **Clarify first (3–5 min):** input size, negatives, duplicates, empty input, overflow, and return format.
2. **State brute force quickly (1 min):** give its complexity, then jump to the optimal approach.
3. **Code cleanly:** validate edge cases early, use clear variable names, and split small helper methods.
4. **Dry-run before running:** trace one normal case and two edge cases by hand.
5. **Prove complexity:** state exact Big-O time and space clearly.

## Included optimal patterns (`OptimalPatterns.java`)
| Pattern | Method | Time | Space |
|---|---|---|---|
| HashMap + Doubly Linked List | `LruCache.get / put` | **O(1)** | **O(capacity)** |
| Sort + Sweep | `mergeIntervals` | **O(n log n)** | **O(n)** |
| Prefix Sum + HashMap | `countSubarraysWithSum` | **O(n)** | **O(n)** |
