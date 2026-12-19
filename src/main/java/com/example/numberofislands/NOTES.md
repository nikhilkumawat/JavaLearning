# Number of Islands Notes

![Number of Islands — BFS, DFS & Union-Find](./number-of-islands-infographic.svg)

**Package:** `com.example.numberofislands`  
**Code:** `NumberOfIslands.java`  
**Tests:** `src/test/java/com/example/numberofislands/NumberOfIslandsTest.java`

## Problem
Given a 2D grid of `'1'` (land) and `'0'` (water), count the number of islands.
Two land cells connect only vertically or horizontally (4 directions).

## How to solve it (strict Java)
1. **Iterative BFS (`countIslandsBfs`) — safest default.**
   - Keep a `boolean[][] visited` matrix so you do not mutate the caller's grid.
   - When you find unvisited `'1'`, add `1` to `islands` and flood-fill with `ArrayDeque`.
   - Avoids `StackOverflowError` on huge grids.
2. **Recursive DFS (`countIslandsDfs`).**
   - Simple textbook solution. Mark `visited[r][c] = true` before recursing to the 4 neighbors.
3. **Union-Find (`countIslandsUnionFind`).**
   - Activate each `'1'` cell (`components++`).
   - Union with top and left land neighbors (`components--` when merging two sets).
   - Best choice when land cells arrive dynamically in a stream (Number of Islands II).

## Complexity
- Time: **O(R × C)** for BFS/DFS; **O(R × C × α(R × C))** for Union-Find.
- Space: **O(R × C)**.
