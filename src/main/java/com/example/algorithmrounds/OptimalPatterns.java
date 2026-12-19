package com.example.algorithmrounds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Three optimal-complexity algorithmic solutions representing a typical
 * Rippling SDE-2 three-round coding bar:
 * <ol>
 *   <li>{@link LruCache} — {@code O(1)} {@code get} and {@code put}</li>
 *   <li>{@link #mergeIntervals(int[][])} — {@code O(n log n)} sort and sweep</li>
 *   <li>{@link #countSubarraysWithSum(int[], int)} — {@code O(n)} prefix sum + map</li>
 * </ol>
 */
public final class OptimalPatterns {

    private OptimalPatterns() {
    }

    public static final class LruCache<K, V> {
        private static final class Node<K, V> {
            final K key;
            V value;
            Node<K, V> prev;
            Node<K, V> next;

            Node(K key, V value) {
                this.key = key;
                this.value = value;
            }
        }

        private final int capacity;
        private final Map<K, Node<K, V>> map = new HashMap<>();
        private final Node<K, V> head = new Node<>(null, null); // MRU sentinel
        private final Node<K, V> tail = new Node<>(null, null); // LRU sentinel

        public LruCache(int capacity) {
            if (capacity <= 0) {
                throw new IllegalArgumentException("capacity must be positive, got: " + capacity);
            }
            this.capacity = capacity;
            head.next = tail;
            tail.prev = head;
        }

        public V get(K key) {
            Node<K, V> node = map.get(key);
            if (node == null) {
                return null;
            }
            moveToFront(node);
            return node.value;
        }

        public void put(K key, V value) {
            Objects.requireNonNull(key, "key must not be null");
            Node<K, V> existing = map.get(key);
            if (existing != null) {
                existing.value = value;
                moveToFront(existing);
                return;
            }
            if (map.size() == capacity) {
                Node<K, V> lru = tail.prev;
                remove(lru);
                map.remove(lru.key);
            }
            Node<K, V> fresh = new Node<>(key, value);
            insertFront(fresh);
            map.put(key, fresh);
        }

        public int size() {
            return map.size();
        }

        private void moveToFront(Node<K, V> node) {
            remove(node);
            insertFront(node);
        }

        private void insertFront(Node<K, V> node) {
            node.next = head.next;
            node.prev = head;
            head.next.prev = node;
            head.next = node;
        }

        private void remove(Node<K, V> node) {
            node.prev.next = node.next;
            node.next.prev = node.prev;
        }
    }

    /**
     * Merges overlapping closed intervals {@code [start, end]}.
     * Time: {@code O(n log n)}, Space: {@code O(n)}.
     */
    public static int[][] mergeIntervals(int[][] intervals) {
        Objects.requireNonNull(intervals, "intervals must not be null");
        if (intervals.length == 0) {
            return new int[0][0];
        }
        int[][] copy = new int[intervals.length][2];
        for (int i = 0; i < intervals.length; i++) {
            copy[i][0] = intervals[i][0];
            copy[i][1] = intervals[i][1];
        }
        Arrays.sort(copy, Comparator.<int[]>comparingInt(a -> a[0]).thenComparingInt(a -> a[1]));

        List<int[]> merged = new ArrayList<>();
        int[] current = copy[0];
        merged.add(current);

        for (int i = 1; i < copy.length; i++) {
            int[] next = copy[i];
            if (next[0] <= current[1]) {
                current[1] = Math.max(current[1], next[1]);
            } else {
                current = next;
                merged.add(current);
            }
        }
        return merged.toArray(new int[0][]);
    }

    /**
     * Counts contiguous subarrays whose elements sum to {@code targetSum}.
     * Supports negative numbers. Time: {@code O(n)}, Space: {@code O(n)}.
     */
    public static int countSubarraysWithSum(int[] nums, int targetSum) {
        Objects.requireNonNull(nums, "nums must not be null");
        Map<Integer, Integer> prefixCounts = new HashMap<>();
        prefixCounts.put(0, 1);

        int prefixSum = 0;
        int count = 0;
        for (int num : nums) {
            prefixSum += num;
            count += prefixCounts.getOrDefault(prefixSum - targetSum, 0);
            prefixCounts.merge(prefixSum, 1, Integer::sum);
        }
        return count;
    }
}
