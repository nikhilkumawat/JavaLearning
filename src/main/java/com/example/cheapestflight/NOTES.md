# Cheapest Flight Within K Stops Notes

![Cheapest Flight Within K Stops — Bellman-Ford & Dijkstra](./cheapest-flight-infographic.jpg)

**Package:** `com.example.cheapestflight`  
**Code:** `CheapestFlightFinder.java`  
**Tests:** `src/test/java/com/example/cheapestflight/CheapestFlightFinderTest.java`

## Problem
Given `n` cities and directed flights `[from, to, price]`, find the cheapest route from `src` to `dst` with at most `maxStops` intermediate stops.
Return `-1` if no route exists within the stop limit.

## How to solve it
Note that `maxStops` stops means at most `maxStops + 1` edges (flights).

### Option A: Bounded Bellman-Ford (`findCheapestPrice`)
1. Set `dist[src] = 0` and all other cities to `INF`.
2. Repeat `maxStops + 1` rounds:
   - Copy `dist` into a fresh `next` array.
   - Relax every flight `(from, to, price)` reading from `dist` and writing to `next`.
   - Replace `dist = next`. Stop early if no cost improved.
3. Return `dist[dst]` (or `-1` if still `INF`).
- Reading from `dist` stops one round from chaining extra flights beyond the limit.
- Time: **O(K × E)**. Space: **O(V)**.

### Option B: State-Pruned Dijkstra (`findCheapestPath`)
1. Pop the lowest-cost state `(node, cost, edgesUsed, path)` from a min-heap.
2. Return immediately when `node == dst`.
3. Track `bestEdgesAtNode[node]` (fewest edges used to reach `node` so far).
4. Skip any state where `edgesUsed > maxStops` or `edgesUsed >= bestEdgesAtNode[node]`.
   - Because costs come out in increasing order, a later state with more stops cannot beat an earlier cheaper state with fewer stops.
5. Returns both `totalCost` and the full `route`.
