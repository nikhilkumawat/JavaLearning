package com.example.aliendictionary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Derives a valid character ordering from a sorted alien dictionary using
 * Kahn's algorithm (executable topological sort).
 */
public final class AlienDictionary {

    private AlienDictionary() {
    }

    /**
     * Returns a lexicographically smallest valid character ordering from {@code words},
     * or an empty string {@code ""} if the input contains an invalid prefix order or a cycle.
     */
    public static String deriveOrder(String[] words) {
        Objects.requireNonNull(words, "words must not be null");
        if (words.length == 0) {
            return "";
        }

        Map<Character, Set<Character>> graph = new LinkedHashMap<>();
        for (String word : words) {
            Objects.requireNonNull(word, "word must not be null");
            for (int i = 0; i < word.length(); i++) {
                graph.computeIfAbsent(word.charAt(i), k -> new LinkedHashSet<>());
            }
        }

        for (int i = 0; i < words.length - 1; i++) {
            String first = words[i];
            String second = words[i + 1];
            int minLen = Math.min(first.length(), second.length());
            boolean foundDifference = false;

            for (int j = 0; j < minLen; j++) {
                char c1 = first.charAt(j);
                char c2 = second.charAt(j);
                if (c1 != c2) {
                    graph.get(c1).add(c2);
                    foundDifference = true;
                    break;
                }
            }

            if (!foundDifference && first.length() > second.length()) {
                return "";
            }
        }

        List<Character> sorted = topologicalSort(graph);
        if (sorted.size() != graph.size()) {
            return "";
        }

        StringBuilder out = new StringBuilder(sorted.size());
        for (char ch : sorted) {
            out.append(ch);
        }
        return out.toString();
    }

    /**
     * Runs Kahn's topological sort with a min-heap for deterministic ordering.
     * Returns fewer nodes than {@code graph.size()} if a cycle exists.
     */
    public static List<Character> topologicalSort(Map<Character, Set<Character>> graph) {
        Objects.requireNonNull(graph, "graph must not be null");
        Map<Character, Integer> inDegree = new HashMap<>();
        for (Character node : graph.keySet()) {
            inDegree.putIfAbsent(node, 0);
        }
        for (Map.Entry<Character, Set<Character>> entry : graph.entrySet()) {
            for (Character next : entry.getValue()) {
                inDegree.putIfAbsent(next, 0);
                inDegree.merge(next, 1, Integer::sum);
            }
        }

        PriorityQueue<Character> ready = new PriorityQueue<>();
        for (Map.Entry<Character, Integer> entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                ready.offer(entry.getKey());
            }
        }

        List<Character> order = new ArrayList<>(inDegree.size());
        while (!ready.isEmpty()) {
            char curr = ready.poll();
            order.add(curr);
            for (char next : graph.getOrDefault(curr, Set.of())) {
                int updated = inDegree.merge(next, -1, Integer::sum);
                if (updated == 0) {
                    ready.offer(next);
                }
            }
        }
        return order;
    }
}
