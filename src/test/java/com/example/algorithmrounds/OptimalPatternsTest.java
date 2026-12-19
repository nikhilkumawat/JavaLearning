package com.example.algorithmrounds;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OptimalPatternsTest {

    @Test
    void lruCacheEvictsLeastRecentlyUsedInO1() {
        OptimalPatterns.LruCache<Integer, String> cache = new OptimalPatterns.LruCache<>(2);
        cache.put(1, "A");
        cache.put(2, "B");
        assertEquals("A", cache.get(1)); // 1 becomes MRU, 2 is LRU
        cache.put(3, "C");               // evicts 2
        assertNull(cache.get(2));
        assertEquals("A", cache.get(1));
        assertEquals("C", cache.get(3));
        assertEquals(2, cache.size());
    }

    @Test
    void mergeIntervalsMergesOverlapsAndTouchingBoundaries() {
        int[][] merged = OptimalPatterns.mergeIntervals(new int[][]{{1, 3}, {2, 6}, {8, 10}, {10, 12}, {15, 18}});
        assertArrayEquals(new int[][]{{1, 6}, {8, 12}, {15, 18}}, merged);
        assertEquals(0, OptimalPatterns.mergeIntervals(new int[0][0]).length);
    }

    @Test
    void countSubarraysWithSumHandlesNegativeNumbers() {
        assertEquals(2, OptimalPatterns.countSubarraysWithSum(new int[]{1, 1, 1}, 2));
        assertEquals(3, OptimalPatterns.countSubarraysWithSum(new int[]{1, -1, 0}, 0));
    }
}
