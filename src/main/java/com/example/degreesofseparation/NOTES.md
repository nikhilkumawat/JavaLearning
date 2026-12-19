# HLD: Shortest Degrees of Separation at 1 Billion Users

![HLD: Degrees of Separation at 1B User Scale](./degrees-of-separation-infographic.jpg)

**Package:** `com.example.degreesofseparation`  
**Reference Algorithm:** `BidirectionalBfsDemo.java`  
**Tests:** `src/test/java/com/example/degreesofseparation/BidirectionalBfsDemoTest.java`

## 1. Problem and scale
Find the shortest number of connection hops between two users `u` and `v`. Cap the search at `maxDepth = 6`.

- **Users (nodes):** `1B` (`10^9`)
- **Average connections per user:** `100–200` (celebrities can have millions)
- **Edges:** `100B–200B` directed edges
- **Storage:** `~800 GB` raw IDs; `~1.5–2 TB` with replication and metadata
- **Latency goal:** `p99 < 100–200 ms`

## 2. Why Bidirectional BFS beats Naive BFS
- **Naive BFS** visits `O(b^d)` nodes. For `b = 100`, `d = 4`: `100^4 = 100M` nodes.
- **Bidirectional BFS** searches from both `u` and `v` until the two searches meet: `O(2 × b^(d/2))`. For `b = 100`, `d = 4`: `2 × 100^2 = 20,000` nodes.
- **Rule:** always expand the **smaller frontier** next. This logic is implemented in `BidirectionalBfsDemo.shortestDegree`.

## 3. System architecture
1. **API Gateway and Query Service**
   - Stateless servers check auth, apply rate limits, enforce timeouts, and cap `maxDepth = 6`.
2. **Pair Cache (Redis / Memcached)**
   - Store results under key `min(u, v) : max(u, v)`.
   - Use a 10–60 minute TTL for hits and a shorter TTL for misses (not connected within `maxDepth`).
3. **Bidirectional BFS Coordinator**
   - Group each frontier's neighbor lookups into batch RPC calls to the right shards.
   - Store visited IDs in compact structures (such as `RoaringBitmap` or primitive `long` sets).
4. **Sharded Graph Store**
   - Shard adjacency lists by `userId` hash or range.
   - Store sorted primitive `int64` or delta-encoded neighbor arrays in RAM/NVMe with replicas.
   - Cache hot adjacency lists close to the query service.
5. **Async Write Pipeline (CDC / Kafka)**
   - Write friendship changes to the primary database first.
   - Stream change events through Kafka to update graph shards asynchronously. Eventual consistency is acceptable for this feature.

## 4. How to handle celebrity supernodes
A user with `10M` connections makes normal expansion too slow.
- **Expand the smaller frontier first.** Delay touching huge nodes until necessary.
- **Use a 2-hop Hub / Landmark Index.** Pick the top-K high-degree hubs and precompute distances from users to nearby hubs. This answers many queries quickly and prunes dead ends.
- **Use edge pagination or degree caps** when a query nears its latency budget.
- **Add read replicas for hot shards** so one celebrity does not overload a single server.

## 5. Edge cases and trade-offs
- **Privacy and blocks:** skip blocked or private edges during expansion.
- **Exact vs approximate:** keep exact results for depths `1–4`. Use bounded expansion or hub shortcuts at depths `5–6` if needed.
- **Timeouts and failures:** enforce strict per-request timeouts and circuit breakers. Return a timeout status instead of slowing down all traffic.
- **Freshness vs cost:** shorter cache TTLs give fresher answers but increase load on graph shards.
