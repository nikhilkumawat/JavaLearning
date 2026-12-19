package com.example.degreesofseparation;

import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongFunction;

/**
 * Reference implementation of the core search algorithm behind the
 * 1-billion-user Degrees of Separation HLD: <strong>bidirectional BFS</strong>
 * that always expands the <em>smaller</em> frontier first.
 *
 * <p>On a graph with average branching factor {@code b} and distance {@code d},
 * standard BFS visits {@code O(b^d)} nodes whereas bidirectional BFS visits
 * {@code O(2 * b^(d/2))} nodes. Expanding the smaller frontier also avoids
 * prematurely fanning out celebrity supernodes.
 */
public final class BidirectionalBfsDemo {

    public record SearchResult(int degree, long expandedNodes) {
        public boolean isConnected() {
            return degree >= 0;
        }
    }

    private BidirectionalBfsDemo() {
    }

    public static SearchResult shortestDegree(
            long source,
            long target,
            int maxDepth,
            LongFunction<Collection<Long>> neighborLookup) {
        Objects.requireNonNull(neighborLookup, "neighborLookup must not be null");
        if (maxDepth < 0) {
            throw new IllegalArgumentException("maxDepth must be non-negative, got: " + maxDepth);
        }
        if (source == target) {
            return new SearchResult(0, 0);
        }

        Set<Long> forwardVisited = new HashSet<>();
        Set<Long> backwardVisited = new HashSet<>();
        Set<Long> forwardFrontier = new HashSet<>();
        Set<Long> backwardFrontier = new HashSet<>();

        forwardVisited.add(source);
        forwardFrontier.add(source);
        backwardVisited.add(target);
        backwardFrontier.add(target);

        int depth = 0;
        long expanded = 0;

        while (!forwardFrontier.isEmpty() && !backwardFrontier.isEmpty() && depth < maxDepth) {
            boolean expandForward = forwardFrontier.size() <= backwardFrontier.size();
            Set<Long> current = expandForward ? forwardFrontier : backwardFrontier;
            Set<Long> thisVisited = expandForward ? forwardVisited : backwardVisited;
            Set<Long> otherVisited = expandForward ? backwardVisited : forwardVisited;
            Set<Long> nextFrontier = new HashSet<>();

            depth++;
            for (long node : current) {
                expanded++;
                Collection<Long> neighbors = neighborLookup.apply(node);
                if (neighbors == null) {
                    continue;
                }
                for (long neighbor : neighbors) {
                    if (otherVisited.contains(neighbor)) {
                        return new SearchResult(depth, expanded);
                    }
                    if (thisVisited.add(neighbor)) {
                        nextFrontier.add(neighbor);
                    }
                }
            }

            if (expandForward) {
                forwardFrontier = nextFrontier;
            } else {
                backwardFrontier = nextFrontier;
            }
        }

        return new SearchResult(-1, expanded);
    }

    /**
     * Standard unidirectional BFS included for comparison in tests and benchmarks.
     */
    public static SearchResult standardBfs(
            long source,
            long target,
            int maxDepth,
            LongFunction<Collection<Long>> neighborLookup) {
        Objects.requireNonNull(neighborLookup, "neighborLookup must not be null");
        if (maxDepth < 0) {
            throw new IllegalArgumentException("maxDepth must be non-negative, got: " + maxDepth);
        }
        if (source == target) {
            return new SearchResult(0, 0);
        }

        Set<Long> visited = new HashSet<>();
        Set<Long> frontier = new HashSet<>();
        visited.add(source);
        frontier.add(source);

        int depth = 0;
        long expanded = 0;

        while (!frontier.isEmpty() && depth < maxDepth) {
            Set<Long> nextFrontier = new HashSet<>();
            depth++;
            for (long node : frontier) {
                expanded++;
                Collection<Long> neighbors = neighborLookup.apply(node);
                if (neighbors == null) {
                    continue;
                }
                for (long neighbor : neighbors) {
                    if (neighbor == target) {
                        return new SearchResult(depth, expanded);
                    }
                    if (visited.add(neighbor)) {
                        nextFrontier.add(neighbor);
                    }
                }
            }
            frontier = nextFrontier;
        }

        return new SearchResult(-1, expanded);
    }
}
