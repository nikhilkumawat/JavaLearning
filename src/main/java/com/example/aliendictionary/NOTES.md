# Alien Dictionary Notes

![Alien Dictionary — Topological Sort](./alien-dictionary-infographic.jpg)

**Package:** `com.example.aliendictionary`  
**Code:** `AlienDictionary.java`  
**Tests:** `src/test/java/com/example/aliendictionary/AlienDictionaryTest.java`

## Problem
You receive a list of words sorted in an unknown alphabet. Find a valid character order using topological sort.
Return `""` if the input has a cycle or an invalid prefix order.

## How to solve it
1. **Add every unique character as a graph node.**
   Even characters with no edges must appear in the final output.
2. **Compare each adjacent pair of words `(first, second)`.**
   - Scan left to right to find the first differing character `c1 != c2`.
   - Add a directed edge `c1 -> c2`.
   - Stop comparing that pair after the first difference.
   - If no character differs and `first.length() > second.length()`, return `""` (for example, `"abc"` before `"ab"`).
3. **Run Kahn's topological sort with a min-heap.**
   - Count `inDegree` for each character (skip duplicate edges).
   - Add all characters with `inDegree == 0` to a `PriorityQueue`.
   - Poll the smallest ready character, append it to the answer, and reduce `inDegree` of its neighbors.
   - Add any neighbor that reaches `inDegree == 0`.
4. **Detect cycles.**
   If `result.length() != totalUniqueChars`, a cycle exists. Return `""`.

## Complexity
- Time: **O(C + V log V)** where `C` is total characters across all words and `V` is unique characters.
- Space: **O(V + E)**.
