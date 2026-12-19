package com.example.degreesofseparation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BidirectionalBfsDemoTest {

    @Test
    void handlesSameUserDirectEdgeAndDisconnected() {
        Map<Long, List<Long>> graph = new HashMap<>();
        addEdge(graph, 1, 2);
        addEdge(graph, 3, 4);

        assertEquals(0, BidirectionalBfsDemo.shortestDegree(1, 1, 6, graph::get).degree());
        assertEquals(1, BidirectionalBfsDemo.shortestDegree(1, 2, 6, graph::get).degree());
        assertEquals(-1, BidirectionalBfsDemo.shortestDegree(1, 4, 6, graph::get).degree());
    }

    @Test
    void respectsMaxDepth() {
        Map<Long, List<Long>> graph = new HashMap<>();
        addEdge(graph, 1, 2);
        addEdge(graph, 2, 3);
        addEdge(graph, 3, 4);
        addEdge(graph, 4, 5);

        assertEquals(4, BidirectionalBfsDemo.shortestDegree(1, 5, 4, graph::get).degree());
        assertEquals(-1, BidirectionalBfsDemo.shortestDegree(1, 5, 3, graph::get).degree());
    }

    @Test
    void matchesStandardBfsAndExpandsFarFewerNodes() {
        // Two dense trees of branching factor 5 meeting at a single bridge node.
        Map<Long, List<Long>> graph = new HashMap<>();
        long nextId = 3;
        long leftLeaf = buildTree(graph, 1, 5, 3, new long[]{nextId});
        long nextForRight = 1000;
        long rightLeaf = buildTree(graph, 2, 5, 3, new long[]{nextForRight});
        addEdge(graph, leftLeaf, rightLeaf);

        BidirectionalBfsDemo.SearchResult standard =
                BidirectionalBfsDemo.standardBfs(1, 2, 8, id -> graph.getOrDefault(id, List.of()));
        BidirectionalBfsDemo.SearchResult bidirectional =
                BidirectionalBfsDemo.shortestDegree(1, 2, 8, id -> graph.getOrDefault(id, List.of()));

        assertEquals(standard.degree(), bidirectional.degree());
        assertTrue(bidirectional.isConnected());
        assertTrue(bidirectional.expandedNodes() < standard.expandedNodes(),
                "Expected bidirectional BFS (" + bidirectional.expandedNodes()
                        + ") to expand fewer nodes than standard BFS (" + standard.expandedNodes() + ")");
    }

    private static long buildTree(Map<Long, List<Long>> graph, long root, int branch, int depth, long[] nextId) {
        List<Long> level = List.of(root);
        for (int d = 0; d < depth; d++) {
            List<Long> next = new ArrayList<>();
            for (long node : level) {
                for (int b = 0; b < branch; b++) {
                    long child = nextId[0]++;
                    addEdge(graph, node, child);
                    next.add(child);
                }
            }
            level = next;
        }
        return level.get(0);
    }

    private static void addEdge(Map<Long, List<Long>> graph, long u, long v) {
        graph.computeIfAbsent(u, k -> new ArrayList<>()).add(v);
        graph.computeIfAbsent(v, k -> new ArrayList<>()).add(u);
    }
}
