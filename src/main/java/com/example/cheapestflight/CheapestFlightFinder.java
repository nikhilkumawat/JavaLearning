package com.example.cheapestflight;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;

/**
 * Finds the cheapest flight price and route from {@code src} to {@code dst}
 * using at most {@code maxStops} intermediate stops.
 */
public final class CheapestFlightFinder {

    public record FlightPath(int totalCost, List<Integer> route) {
        public boolean isReachable() {
            return totalCost >= 0 && !route.isEmpty();
        }
    }

    private record Edge(int to, int price) {
    }

    private record State(int node, int cost, int edgesUsed, List<Integer> path) {
    }

    private CheapestFlightFinder() {
    }

    /**
     * Bellman-Ford bounded to {@code maxStops + 1} edge relaxations.
     * Time: {@code O(K * E)}, Space: {@code O(V)}.
     *
     * @return minimum cost, or {@code -1} if unreachable within {@code maxStops}
     */
    public static int findCheapestPrice(int n, int[][] flights, int src, int dst, int maxStops) {
        validateInputs(n, flights, src, dst, maxStops);
        if (src == dst) {
            return 0;
        }

        final int inf = Integer.MAX_VALUE / 4;
        int[] dist = new int[n];
        Arrays.fill(dist, inf);
        dist[src] = 0;

        for (int round = 0; round <= maxStops; round++) {
            int[] next = Arrays.copyOf(dist, n);
            boolean updated = false;
            for (int[] flight : flights) {
                int from = flight[0];
                int to = flight[1];
                int price = flight[2];
                if (dist[from] == inf) {
                    continue;
                }
                int candidate = dist[from] + price;
                if (candidate < next[to]) {
                    next[to] = candidate;
                    updated = true;
                }
            }
            dist = next;
            if (!updated) {
                break;
            }
        }

        return dist[dst] == inf ? -1 : dist[dst];
    }

    /**
     * Modified Dijkstra returning both minimum cost and full route.
     * Prunes any state that reaches a node with equal or more stops at a higher cost.
     */
    public static FlightPath findCheapestPath(int n, int[][] flights, int src, int dst, int maxStops) {
        validateInputs(n, flights, src, dst, maxStops);
        if (src == dst) {
            return new FlightPath(0, List.of(src));
        }

        List<List<Edge>> adj = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            adj.add(new ArrayList<>());
        }
        for (int[] flight : flights) {
            if (flight[2] < 0) {
                throw new IllegalArgumentException("Negative flight price not supported in Dijkstra: " + flight[2]);
            }
            adj.get(flight[0]).add(new Edge(flight[1], flight[2]));
        }

        int[] bestEdgesAtNode = new int[n];
        Arrays.fill(bestEdgesAtNode, Integer.MAX_VALUE);

        PriorityQueue<State> pq = new PriorityQueue<>(Comparator.comparingInt(State::cost));
        pq.offer(new State(src, 0, 0, List.of(src)));

        while (!pq.isEmpty()) {
            State cur = pq.poll();
            if (cur.node == dst) {
                return new FlightPath(cur.cost, cur.path);
            }
            if (cur.edgesUsed > maxStops || cur.edgesUsed >= bestEdgesAtNode[cur.node]) {
                continue;
            }
            bestEdgesAtNode[cur.node] = cur.edgesUsed;

            for (Edge edge : adj.get(cur.node)) {
                List<Integer> nextPath = new ArrayList<>(cur.path);
                nextPath.add(edge.to);
                pq.offer(new State(edge.to, cur.cost + edge.price, cur.edgesUsed + 1, nextPath));
            }
        }

        return new FlightPath(-1, List.of());
    }

    private static void validateInputs(int n, int[][] flights, int src, int dst, int maxStops) {
        if (n <= 0) {
            throw new IllegalArgumentException("n must be positive, got: " + n);
        }
        Objects.requireNonNull(flights, "flights must not be null");
        if (src < 0 || src >= n || dst < 0 || dst >= n) {
            throw new IllegalArgumentException("src/dst out of range [0, " + (n - 1) + "]");
        }
        if (maxStops < 0) {
            throw new IllegalArgumentException("maxStops must be non-negative, got: " + maxStops);
        }
        for (int[] f : flights) {
            if (f == null || f.length != 3) {
                throw new IllegalArgumentException("Each flight must be [from, to, price]");
            }
            if (f[0] < 0 || f[0] >= n || f[1] < 0 || f[1] >= n) {
                throw new IllegalArgumentException("Flight node out of range: " + Arrays.toString(f));
            }
        }
    }
}
